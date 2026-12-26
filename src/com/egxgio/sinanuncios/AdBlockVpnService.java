package com.egxgio.sinanuncios;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.VpnService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * VPN local que solo intercepta consultas DNS (UDP 53).
 * - Dominios de anuncios/rastreadores: respuesta NXDOMAIN inmediata.
 * - El resto: se reenvía a 1.1.1.1 (respaldo 8.8.8.8) por un socket
 *   protegido con protect() para que no entre de nuevo a la VPN.
 * El resto del tráfico del teléfono NO pasa por esta VPN.
 */
public class AdBlockVpnService extends VpnService {
    public static final String ACTION_START = "com.egxgio.sinanuncios.START";
    public static final String ACTION_STOP = "com.egxgio.sinanuncios.STOP";
    public static final String ACTION_PAUSE = "com.egxgio.sinanuncios.PAUSE";
    public static final String ACTION_RESUME = "com.egxgio.sinanuncios.RESUME";
    public static final String ACTION_RESTART = "com.egxgio.sinanuncios.RESTART";
    public static volatile boolean running = false;
    public static volatile boolean paused = false;
    /** true si Android tiene "Bloquear conexiones sin VPN" para NavBLOK. */
    public static volatile boolean lockdownEnabled = false;
    public static final long PAUSE_MS = 5L * 60 * 1000;

    private static final String CHANNEL_ID = "egx_vpn";
    private static final int NOTIF_ID = 1;

    private ParcelFileDescriptor tun;
    private Thread loopThread;
    private ExecutorService workers;
    private BlockList blockList;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable resumeRunnable = this::resumeFromPause;

    private void resumeFromPause() {
        paused = false;
        Prefs.setDesiredState(this, NetPolicy.DESIRED_ON, 0);
        if (!active && !startVpn()) { enterWaitingForNetwork(); return; }
        updateNotification();
        EgxWidget.refresh(this);
    }
    private volatile boolean active = false;
    private volatile long currentNetworkHandle = 0;
    private volatile boolean hasUnderlyingNetwork = false;
    private ConnectivityManager.NetworkCallback networkCallback;
    private final Runnable rebuildRunnable = this::rebuildTunnel;
    private final Runnable watchdogRunnable = this::watchdog;
    private volatile long lastWidgetRefresh = 0;
    // Salud DNS por tiempo sostenido sin éxito (v3.7, ver NetPolicy).
    private volatile long dnsFailureSince = 0;
    private volatile boolean healthRebuilt = false;
    // Esperando red: túnel suelto (internet normal, fail-open) pero el
    // servicio sigue vivo y el bloqueador vuelve solo al regresar la red.
    private volatile boolean waitingForNetwork = false;
    private volatile boolean networkWasLost = false;
    private volatile boolean loopDead = false;
    private final Runnable retryRunnable = this::retryFromWaiting;
    private volatile FileOutputStream tunOut;
    private final Object writeLock = new Object();
    private final Set<DatagramSocket> openSockets =
            Collections.newSetFromMap(new ConcurrentHashMap<>());
    // DNS públicos conocidos: si una app los usa directo, también pasan por el filtro.
    private static final String[] KNOWN_DNS_V4 = {
            "8.8.8.8", "8.8.4.4", "1.1.1.1", "1.0.0.1", "9.9.9.9", "149.112.112.112"};
    private static final String[] KNOWN_DNS_V6 = {
            "2001:4860:4860::8888", "2001:4860:4860::8844",
            "2606:4700:4700::1111", "2606:4700:4700::1001"};

    @Override
    public void onCreate() {
        super.onCreate();
        blockList = BlockList.get();
        blockList.load(this);
        registerNetworkCallback();
    }

    /**
     * Vigila cambios de red real (WiFi/datos, sin contar la propia VPN).
     * Al cambiar de red se reconstruye el túnel: en varios fabricantes el
     * túnel viejo queda apuntando a la red anterior y el DNS muere, lo que
     * se siente como "me quedé sin señal/internet".
     */
    private void registerNetworkCallback() {
        try {
            ConnectivityManager cm = getSystemService(ConnectivityManager.class);
            if (cm == null) return;
            NetworkRequest req = new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    .build();
            networkCallback = new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network network) {
                    long handle = network.getNetworkHandle();
                    // Si la red se había perdido, reconstruir aunque
                    // vuelva la misma: el túnel viejo puede estar muerto.
                    boolean rebuild = networkWasLost
                            || NetPolicy.shouldRebuildTunnel(
                                    active, currentNetworkHandle, handle);
                    networkWasLost = false;
                    currentNetworkHandle = handle;
                    hasUnderlyingNetwork = true;
                    try { setUnderlyingNetworks(new Network[]{network}); }
                    catch (Exception ignored) {}
                    if (waitingForNetwork) {
                        handler.removeCallbacks(retryRunnable);
                        handler.postDelayed(retryRunnable, 700);
                    } else if (rebuild && active) {
                        handler.removeCallbacks(rebuildRunnable);
                        handler.postDelayed(rebuildRunnable, 700);
                    }
                }
                @Override public void onLost(Network network) {
                    // Recomputar: otra red (WiFi/datos) puede seguir viva
                    // aunque esta se haya perdido. Marcar "sin red" con
                    // red viva dejaba todo el DNS en SERVFAIL: sin internet.
                    if (!refreshUnderlyingNetwork()) networkWasLost = true;
                }
            };
            // Estado inicial sin esperar al primer aviso del sistema.
            try {
                for (Network n : cm.getAllNetworks()) {
                    NetworkCapabilities caps = cm.getNetworkCapabilities(n);
                    if (caps != null
                            && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                            && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) {
                        currentNetworkHandle = n.getNetworkHandle();
                        hasUnderlyingNetwork = true;
                        break;
                    }
                }
            } catch (Exception ignored) {}
            cm.registerNetworkCallback(req, networkCallback, handler);
        } catch (Exception ignored) {
            networkCallback = null;
        }
    }

    /** ¿Hay red real (no VPN) ahora mismo? Se pregunta en vivo. */
    private boolean refreshUnderlyingNetwork() {
        try {
            ConnectivityManager cm = getSystemService(ConnectivityManager.class);
            if (cm != null) {
                for (Network n : cm.getAllNetworks()) {
                    NetworkCapabilities caps = cm.getNetworkCapabilities(n);
                    if (caps != null
                            && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                            && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) {
                        currentNetworkHandle = n.getNetworkHandle();
                        hasUnderlyingNetwork = true;
                        try { setUnderlyingNetworks(new Network[]{n}); }
                        catch (Exception ignored) {}
                        return true;
                    }
                }
            }
        } catch (Exception ignored) {}
        hasUnderlyingNetwork = false;
        return false;
    }

    private void unregisterNetworkCallback() {
        if (networkCallback == null) return;
        try {
            ConnectivityManager cm = getSystemService(ConnectivityManager.class);
            if (cm != null) cm.unregisterNetworkCallback(networkCallback);
        } catch (Exception ignored) {}
        networkCallback = null;
    }

    /** Reconstruye el túnel tras un cambio de red, sin apagar el servicio. */
    private synchronized void rebuildTunnel() {
        if (!active || paused) return;
        stopTunOnly();
        if (!startVpn()) enterWaitingForNetwork();
    }

    /**
     * Falla transitoria (señal débil, cambio de red): soltar el túnel
     * para no dejar sin internet, pero NO guardar apagado ni morir.
     * El servicio sigue en primer plano, avisa y reintenta solo cada
     * 30 s y en cuanto vuelva una red. Antes se apagaba en automático
     * y ya no volvía hasta que Edgar lo encendía a mano.
     */
    private void enterWaitingForNetwork() {
        if (paused) return;
        waitingForNetwork = true;
        stopTunOnly();
        updateNotification();
        EgxWidget.refresh(this);
        handler.removeCallbacks(retryRunnable);
        handler.postDelayed(retryRunnable, 30000);
        handler.removeCallbacks(watchdogRunnable);
        handler.postDelayed(watchdogRunnable, 15000);
    }

    /** Reintento desde espera: primero probar que el DNS responde de
     *  verdad; solo entonces levantar el túnel otra vez. */
    private void retryFromWaiting() {
        if (!waitingForNetwork || paused) return;
        if (Prefs.desiredState(this) != NetPolicy.DESIRED_ON) {
            waitingForNetwork = false;
            return;
        }
        new Thread(() -> {
            boolean dnsOk = hasUnderlyingNetwork || refreshUnderlyingNetwork();
            if (dnsOk) dnsOk = probeUpstreamDns();
            final boolean ok = dnsOk;
            handler.post(() -> {
                if (!waitingForNetwork || paused) return;
                if (ok) {
                    synchronized (AdBlockVpnService.this) {
                        if (startVpn()) {
                            waitingForNetwork = false;
                            dnsFailureSince = 0;
                            healthRebuilt = false;
                            updateNotification();
                            EgxWidget.refresh(this);
                            return;
                        }
                    }
                }
                handler.removeCallbacks(retryRunnable);
                handler.postDelayed(retryRunnable, 30000);
            });
        }, "egx-dns-probe").start();
    }

    /** Pregunta directa (fuera del túnel) a los DNS de respaldo. */
    private boolean probeUpstreamDns() {
        byte[] query = buildProbeQuery();
        java.util.List<String> upstreams = NetPolicy.upstreamOrder(
                Prefs.dnsServers(this),
                new String[]{"1.1.1.1", "8.8.8.8", "9.9.9.9"});
        for (String upstream : upstreams) {
            DatagramSocket socket = null;
            try {
                socket = new DatagramSocket();
                if (!protect(socket)) continue;
                socket.setSoTimeout(900);
                InetAddress addr = InetAddress.getByName(upstream);
                socket.send(new DatagramPacket(query, query.length, addr, 53));
                byte[] buf = new byte[512];
                DatagramPacket resp = new DatagramPacket(buf, buf.length);
                socket.receive(resp);
                if (resp.getLength() >= 12 && u16(buf, 0) == 0x4E42) return true;
            } catch (Exception ignored) {
            } finally {
                if (socket != null) socket.close();
            }
        }
        return false;
    }

    private static byte[] buildProbeQuery() {
        // Consulta A de example.com con ID fijo 0x4E42 ("NB").
        String[] labels = {"example", "com"};
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        out.write(0x4E); out.write(0x42);
        out.write(0x01); out.write(0x00);
        out.write(0); out.write(1);
        out.write(0); out.write(0); out.write(0); out.write(0);
        out.write(0); out.write(0);
        for (String label : labels) {
            out.write(label.length());
            for (char c : label.toCharArray()) out.write(c);
        }
        out.write(0); out.write(0); out.write(1); out.write(0); out.write(1);
        return out.toByteArray();
    }

    /** Si el túnel murió en silencio, reiniciarlo o esperar red avisando.
     *  Revisa cada 15 s (antes 60: el DNS podía quedar muerto un minuto). */
    private void watchdog() {
        if (active && (loopDead || loopThread == null || !loopThread.isAlive())) {
            synchronized (this) {
                if (active && (loopDead || loopThread == null
                        || !loopThread.isAlive())) {
                    stopTunOnly();
                    if (!paused && Prefs.desiredState(this) == NetPolicy.DESIRED_ON) {
                        if (!startVpn()) { enterWaitingForNetwork(); return; }
                    }
                }
            }
        }
        if (active || paused || waitingForNetwork) {
            handler.postDelayed(watchdogRunnable, 15000);
        }
    }

    /**
     * No se pudo levantar el túnel: apagar limpio y avisar, para que el
     * teléfono siga con su internet normal en vez de quedar sin DNS.
     */
    private void failOpenStop() {
        Prefs.setDesiredState(this, NetPolicy.DESIRED_OFF, 0);
        waitingForNetwork = false;
        handler.removeCallbacks(retryRunnable);
        handler.removeCallbacks(resumeRunnable);
        handler.removeCallbacks(rebuildRunnable);
        handler.removeCallbacks(watchdogRunnable);
        paused = false;
        stopTunOnly();
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                Notification n = new Notification.Builder(this, CHANNEL_ID)
                        .setContentTitle("NavBLOK se apagó solo")
                        .setContentText("No pudo filtrar y se apagó para no dejarte sin internet. Toca ENCENDER para reintentar.")
                        .setSmallIcon(R.drawable.ic_stat_blok)
                        .setAutoCancel(true)
                        .build();
                nm.notify(NOTIF_ID + 1, n);
            }
        } catch (Exception ignored) {}
        stopForeground(true);
        stopSelf();
        EgxWidget.refresh(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        try { lockdownEnabled = Build.VERSION.SDK_INT >= 29 && isLockdownEnabled(); } catch (Throwable ignored) {}
        if (ACTION_STOP.equals(action)) {
            Prefs.setDesiredState(this, NetPolicy.DESIRED_OFF, 0);
            waitingForNetwork = false;
            dnsFailureSince = 0;
            handler.removeCallbacks(retryRunnable);
            handler.removeCallbacks(resumeRunnable);
            handler.removeCallbacks(rebuildRunnable);
            handler.removeCallbacks(watchdogRunnable);
            paused = false;
            stopVpn();
            stopSelf();
            EgxWidget.refresh(this);
            return START_NOT_STICKY;
        }
        // Sin acción: el sistema reinició el servicio tras matar el proceso.
        // Respetar lo último que pidió el usuario, nunca encender de la nada.
        if (action == null) {
            int restore = NetPolicy.restoreAction(
                    Prefs.desiredState(this), Prefs.pauseUntil(this),
                    System.currentTimeMillis());
            if (restore == NetPolicy.DESIRED_OFF) {
                stopVpn();
                stopSelf();
                return START_NOT_STICKY;
            }
            if (restore == NetPolicy.DESIRED_PAUSED) {
                startForeground(NOTIF_ID, buildNotification());
                paused = true;
                long remaining = Prefs.pauseUntil(this) - System.currentTimeMillis();
                handler.removeCallbacks(resumeRunnable);
                handler.postDelayed(resumeRunnable, Math.max(1000, remaining));
                updateNotification();
                EgxWidget.refresh(this);
                return START_STICKY;
            }
            action = ACTION_START;
        }
        startForeground(NOTIF_ID, buildNotification());
        if (ACTION_PAUSE.equals(action)) {
            // Pausar sin estar encendido no debe encenderlo al reanudar.
            if (active || paused || waitingForNetwork) { waitingForNetwork = false; handler.removeCallbacks(retryRunnable); pauseVpn(); } else { stopForeground(true); stopSelf(); return START_NOT_STICKY; }
        } else if (ACTION_RESUME.equals(action)) {
            if (!paused) { if (!active) { stopForeground(true); stopSelf(); return START_NOT_STICKY; } }
            else { handler.removeCallbacks(resumeRunnable); resumeRunnable.run(); }
        } else if (ACTION_RESTART.equals(action)) {
            // Aplicar cambios (apps excluidas). Si está en pausa, sigue en pausa.
            if (active) {
                stopTunOnly();
                if (!startVpn()) { enterWaitingForNetwork(); return START_STICKY; }
            }
        } else if (!active && !paused) {
            Prefs.setDesiredState(this, NetPolicy.DESIRED_ON, 0);
            if (!startVpn()) { failOpenStop(); return START_NOT_STICKY; }
        }
        handler.removeCallbacks(watchdogRunnable);
        handler.postDelayed(watchdogRunnable, 15000);
        UpdateJobService.schedule(this);
        if (ListUpdater.dueWeekly(this)) {
            ListUpdater.updateAsync(this, null);
        }
        updateNotification();
        EgxWidget.refresh(this);
        return START_STICKY;
    }

    /** Pausa 5 minutos: suelta el túnel y se reanuda solo. */
    private void pauseVpn() {
        paused = true;
        Prefs.setDesiredState(this, NetPolicy.DESIRED_PAUSED,
                System.currentTimeMillis() + PAUSE_MS);
        stopTunOnly();
        handler.removeCallbacks(resumeRunnable);
        handler.postDelayed(resumeRunnable, PAUSE_MS);
        updateNotification();
        EgxWidget.refresh(this);
    }

    private void updateNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(NOTIF_ID, buildNotification());
    }

    @Override
    public void onRevoke() {
        Prefs.setDesiredState(this, NetPolicy.DESIRED_OFF, 0);
        waitingForNetwork = false;
        handler.removeCallbacks(retryRunnable);
        handler.removeCallbacks(resumeRunnable);
        handler.removeCallbacks(rebuildRunnable);
        handler.removeCallbacks(watchdogRunnable);
        paused = false;
        stopVpn();
        stopSelf();
        EgxWidget.refresh(this);
    }

    @Override
    public void onDestroy() {
        waitingForNetwork = false;
        handler.removeCallbacks(retryRunnable);
        handler.removeCallbacks(resumeRunnable);
        handler.removeCallbacks(rebuildRunnable);
        handler.removeCallbacks(watchdogRunnable);
        unregisterNetworkCallback();
        stopVpn();
        // El widget no debe quedarse diciendo "Bloqueando" apagado.
        EgxWidget.refresh(this);
        super.onDestroy();
    }

    private synchronized boolean startVpn() {
        if (active) return true;
        Builder builder = new Builder();
        builder.setSession("NavBLOK");
        builder.setMtu(8192); // respuestas DNS grandes sin fragmentar
        // IPv4: el DNS falso es 10.0.0.1 y solo esa ruta entra a la VPN.
        builder.addAddress("10.0.0.2", 32);
        builder.addDnsServer("10.0.0.1");
        builder.addRoute("10.0.0.1", 32);
        for (String ip : KNOWN_DNS_V4) {
            try { builder.addRoute(ip, 32); } catch (Exception ignored) {}
        }
        // Anti-salto v2: rutear solo IPs DoH conocidas para cortar su 443.
        if (Prefs.antiBypassOn(this)) {
            for (String ip : NetPolicy.DOH_IPS_V4) {
                try { builder.addRoute(ip, 32); } catch (Exception ignored) {}
            }
        }
        // IPv6: equivalente, para que el DNS v6 no se escape.
        try {
            builder.addAddress("fd00::2", 128);
            builder.addDnsServer("fd00::1");
            builder.addRoute("fd00::1", 128);
            for (String ip : KNOWN_DNS_V6) {
                try { builder.addRoute(ip, 128); } catch (Exception ignored) {}
            }
            if (Prefs.antiBypassOn(this)) {
                for (String ip : NetPolicy.DOH_IPS_V6) {
                    try { builder.addRoute(ip, 128); } catch (Exception ignored) {}
                }
            }
        } catch (Exception ignored) {
        }
        builder.setBlocking(true);
        // Apps excluidas del filtro: su DNS no entra a la VPN.
        for (String pkg : Prefs.excludedApps(this)) {
            try { builder.addDisallowedApplication(pkg); } catch (Exception ignored) {}
        }
        try { builder.addDisallowedApplication(getPackageName()); } catch (Exception ignored) {}
        try {
            tun = builder.establish();
        } catch (Exception e) {
            tun = null;
        }
        if (tun == null) {
            active = false;
            running = false;
            return false;
        }
        active = true;
        running = true;
        loopDead = false;
        // Pool acotado: una avalancha de consultas no crea miles de hilos/sockets.
        workers = new ThreadPoolExecutor(8, 32, 30, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(256),
                r -> { Thread t = new Thread(r, "egx-dns-worker"); t.setDaemon(true); return t; });
        tunOut = new FileOutputStream(tun.getFileDescriptor());
        final ParcelFileDescriptor myTun = tun;
        loopThread = new Thread(() -> readLoop(myTun), "egx-dns-loop");
        loopThread.start();
        return true;
    }

    private synchronized void stopTunOnly() {
        active = false;
        running = false;
        if (workers != null) { workers.shutdownNow(); workers = null; }
        for (DatagramSocket sk : openSockets) sk.close();
        openSockets.clear();
        tunOut = null;
        ParcelFileDescriptor old = tun;
        tun = null;
        if (old != null) {
            try { old.close(); } catch (IOException ignored) {}
        }
        Stats.flush(this);
        QueryLog.flush(this);
    }

    private synchronized void stopVpn() {
        handler.removeCallbacks(resumeRunnable);
        handler.removeCallbacks(rebuildRunnable);
        handler.removeCallbacks(watchdogRunnable);
        paused = false;
        stopTunOnly();
        stopForeground(true);
    }

    private Notification buildNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm != null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "NavBLOK bloqueador de anuncios", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Aviso mientras el bloqueador está encendido");
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        // v4.0: pausa/reanudar desde la notificación permanente.
        // getForegroundService (no getService): con la app en segundo
        // plano, un PendingIntent de servicio normal puede no llegar
        // en Android nuevo y el botón parecía muerto.
        Intent stop = new Intent(this, AdBlockVpnService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getForegroundService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent pause = new Intent(this, AdBlockVpnService.class)
                .setAction(NetPolicy.notificationPauseAction(paused));
        PendingIntent pausePi = PendingIntent.getForegroundService(this, 2, pause,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        int pauseLeft = NetPolicy.pauseRemainingMinutes(
                Prefs.pauseUntil(this), System.currentTimeMillis());
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return b.setContentTitle(paused
                        ? "NavBLOK en pausa"
                        : waitingForNetwork
                        ? "NavBLOK esperando red"
                        : "NavBLOK bloqueando")
                .setContentText(lockdownEnabled
                        ? "Ojo: apaga \u201cBloquear conexiones sin VPN\u201d en Ajustes \u2192 VPN o te quedas sin internet al apagar NavBLOK"
                        : paused
                        ? "Vuelve solo en " + Math.max(1, pauseLeft)
                                + (pauseLeft == 1 ? " minuto" : " minutos")
                                + " · toca Reanudar para seguir ya"
                        : waitingForNetwork
                        ? "La señal falló: tu internet sigue normal y el bloqueador vuelve solo"
                        : "Quitando anuncios de tus apps")
                .setSmallIcon(R.drawable.ic_stat_blok)
                .setContentIntent(openPi)
                .addAction(paused
                                ? android.R.drawable.ic_media_play
                                : android.R.drawable.ic_media_pause,
                        NetPolicy.notificationPauseLabel(paused), pausePi)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Apagar", stopPi)
                .setOngoing(true)
                .build();
    }

    // ---------- Loop de lectura del TUN ----------

    private void readLoop(ParcelFileDescriptor myTun) {
        byte[] buffer = new byte[32767];
        try (FileInputStream in = new FileInputStream(myTun.getFileDescriptor())) {
            while (active) {
                int len = in.read(buffer);
                if (len <= 0) {
                    if (len < 0) break;
                    continue;
                }
                byte[] packet = new byte[len];
                System.arraycopy(buffer, 0, packet, 0, len);
                try { handlePacket(packet); }
                catch (Throwable ignored) { /* un paquete raro no mata el DNS */ }
            }
        } catch (IOException ignored) {
            // TUN cerrado al apagar: salida normal.
        } finally {
            // Si el loop murió con el túnel supuestamente activo, es un
            // túnel zombie: el DNS quedaría muerto. El watchdog lo revive
            // o apaga limpio; nunca dejarlo así en silencio.
            if (active && tun == myTun) {
                loopDead = true;
                handler.removeCallbacks(watchdogRunnable);
                handler.post(watchdogRunnable);
            }
        }
    }

    private void handlePacket(byte[] packet) {
        if (packet.length < 1) return;
        int version = (packet[0] >> 4) & 0xF;
        if (version == 4) handleIpv4(packet);
        else if (version == 6) handleIpv6(packet);
    }

    private void handleIpv4(byte[] p) {
        if (p.length < 28) return;
        int ihl = (p[0] & 0xF) * 4;
        if (ihl < 20 || p.length < ihl + 8) return;
        int proto = p[9] & 0xFF;
        if (proto == 6) {
            if (p.length >= ihl + 4 && NetPolicy.shouldRstTcp(
                    ipv4String(p, 16), u16(p, ihl + 2), Prefs.antiBypassOn(this))) {
                handleTcpRst4(p, ihl);
            }
            return;
        }
        if (proto != 17) return; // solo UDP
        int totalLen = u16(p, 2);
        if (totalLen > p.length) totalLen = p.length;
        int srcPort = u16(p, ihl);
        int dstPort = u16(p, ihl + 2);
        if (dstPort != 53) return;
        int dnsOff = ihl + 8;
        int dnsLen = totalLen - dnsOff;
        if (dnsLen < 12) return;
        byte[] dns = new byte[dnsLen];
        System.arraycopy(p, dnsOff, dns, 0, dnsLen);
        byte[] srcIp = new byte[4];
        byte[] dstIp = new byte[4];
        System.arraycopy(p, 12, srcIp, 0, 4);
        System.arraycopy(p, 16, dstIp, 0, 4);
        processDns(dns, (responseDns) -> {
            byte[] out = buildIpv4Udp(dstIp, srcIp, 53, srcPort, responseDns);
            writeTun(out);
        });
    }

    private void handleIpv6(byte[] p) {
        if (p.length < 48) return;
        int nh = p[6] & 0xFF;
        if (nh == 6) {
            if (p.length >= 44 && NetPolicy.shouldRstTcp(
                    ipv6String(p, 24), u16(p, 42), Prefs.antiBypassOn(this))) {
                handleTcpRst6(p);
            }
            return;
        }
        if (nh != 17) return; // next header UDP (sin extensiones)
        int payloadLen = u16(p, 4);
        int totalLen = Math.min(p.length, 40 + payloadLen);
        if (totalLen < 48) return;
        int srcPort = u16(p, 40);
        int dstPort = u16(p, 42);
        if (dstPort != 53) return;
        int dnsOff = 48;
        int dnsLen = totalLen - dnsOff;
        if (dnsLen < 12) return;
        byte[] dns = new byte[dnsLen];
        System.arraycopy(p, dnsOff, dns, 0, dnsLen);
        byte[] srcIp = new byte[16];
        byte[] dstIp = new byte[16];
        System.arraycopy(p, 8, srcIp, 0, 16);
        System.arraycopy(p, 24, dstIp, 0, 16);
        processDns(dns, (responseDns) -> {
            byte[] out = buildIpv6Udp(dstIp, srcIp, 53, srcPort, responseDns);
            writeTun(out);
        });
    }

    private interface DnsResponder {
        void respond(byte[] dnsResponse);
    }

    private void processDns(byte[] dns, DnsResponder responder) {
        String domain = parseQuestionName(dns);
        if (domain != null && blockList.isBlocked(domain)) {
            QueryLog.record(this, domain, true);
            Stats.recordBlocked(this, domain);
            long nowMs = System.currentTimeMillis();
            if (nowMs - lastWidgetRefresh >= 60000) {
                lastWidgetRefresh = nowMs;
                EgxWidget.refresh(this);
            }
            responder.respond(buildNxDomain(dns));
            return;
        }
        if (domain != null) { QueryLog.record(this, domain, false); try { Prefs.observeAllowed(this, domain); } catch (Throwable ignored) {} }
        // Sin red real no hay a quién preguntar: responder error rápido
        // en vez de dejar cada app esperando hasta agotar su timeout.
        if (!hasUnderlyingNetwork && !refreshUnderlyingNetwork()) {
            responder.respond(NetPolicy.buildErrorResponse(dns, 2));
            return;
        }
        // Permitido: reenviar en un hilo aparte para no frenar el loop.
        ExecutorService w = workers;
        if (w == null || w.isShutdown()) {
            responder.respond(NetPolicy.buildErrorResponse(dns, 2));
            return;
        }
        try {
            w.execute(() -> {
                byte[] response = forwardDns(dns);
                if (response != null) {
                    dnsFailureSince = 0;
                    healthRebuilt = false;
                } else if (hasUnderlyingNetwork) {
                    // Tiempo sostenido sin éxito, no ráfaga de consultas:
                    // con señal débil unas cuantas fallas seguidas ya no
                    // apagan el bloqueador en automático.
                    long nowMs = System.currentTimeMillis();
                    if (dnsFailureSince == 0) dnsFailureSince = nowMs;
                    int action = NetPolicy.dnsHealthAction(
                            dnsFailureSince, nowMs, healthRebuilt, true);
                    if (action == 1) {
                        healthRebuilt = true;
                        handler.removeCallbacks(rebuildRunnable);
                        handler.post(rebuildRunnable);
                    } else if (action == 2) {
                        // Fail-open sin guardar apagado: suelta el túnel
                        // y vuelve solo cuando la red responda.
                        handler.post(this::enterWaitingForNetwork);
                    }
                }
                if (!active) return;
                // Fail-open: si ningún DNS respondió, error inmediato para
                // que la app reintente, nunca una consulta colgada.
                responder.respond(response != null
                        ? response : NetPolicy.buildErrorResponse(dns, 2));
            });
        } catch (RejectedExecutionException ignored) {
            responder.respond(NetPolicy.buildErrorResponse(dns, 2));
        }
    }

    private byte[] forwardDns(byte[] dns) {
        int wantId = dns.length >= 2 ? u16(dns, 0) : -1;
        // DNS cifrado (DoH) solo si el usuario lo encendió; si falla por
        // lo que sea, se sigue con DNS normal: nunca sin internet.
        if (Prefs.dohOn(this)) {
            byte[] doh = forwardDoh(dns, wantId);
            if (doh != null) return doh;
        }
        java.util.List<String> upstreams = NetPolicy.upstreamOrder(
                Prefs.dnsServers(this),
                new String[]{"1.1.1.1", "8.8.8.8", "9.9.9.9"});
        for (String upstream : upstreams) {
            DatagramSocket socket = null;
            try {
                socket = new DatagramSocket();
                if (!protect(socket)) continue;
                openSockets.add(socket);
                socket.setSoTimeout(900);
                InetAddress addr = InetAddress.getByName(upstream);
                socket.send(new DatagramPacket(dns, dns.length, addr, 53));
                long deadline = System.currentTimeMillis() + 900;
                while (System.currentTimeMillis() < deadline) {
                    byte[] buf = new byte[8192];
                    DatagramPacket resp = new DatagramPacket(buf, buf.length);
                    socket.receive(resp);
                    if (resp.getLength() < 12) continue;
                    if (wantId >= 0 && u16(buf, 0) != wantId) continue; // no es nuestra respuesta
                    byte[] out = new byte[resp.getLength()];
                    System.arraycopy(buf, 0, out, 0, resp.getLength());
                    // Respuesta truncada (TC): repetir por TCP, el cliente no puede
                    // hacer DNS/TCP contra el DNS falso porque solo interceptamos UDP.
                    if ((out[2] & 0x02) != 0) {
                        byte[] tcp = forwardDnsTcp(dns, upstream);
                        if (tcp != null) return tcp;
                    }
                    return out;
                }
            } catch (Exception ignored) {
                // probar el siguiente DNS
            } finally {
                if (socket != null) { openSockets.remove(socket); socket.close(); }
            }
        }
        return null;
    }

    /** DoH: la consulta viaja cifrada por HTTPS al servidor elegido. */
    private byte[] forwardDoh(byte[] dns, int wantId) {
        String url = V3Policy.dohUrl(Prefs.dnsIndex(this));
        if (url == null) return null;
        java.net.HttpURLConnection conn = null;
        try {
            conn = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            conn.setConnectTimeout(2000);
            conn.setReadTimeout(2000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/dns-message");
            conn.setRequestProperty("Accept", "application/dns-message");
            try (java.io.OutputStream out = conn.getOutputStream()) {
                out.write(dns);
                out.flush();
            }
            if (conn.getResponseCode() != 200) return null;
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            try (java.io.InputStream in = conn.getInputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bos.write(buf, 0, n);
                    if (bos.size() > 65535) return null;
                }
            }
            byte[] resp = bos.toByteArray();
            return V3Policy.validDnsResponse(resp, wantId) ? resp : null;
        } catch (Exception ignored) {
            return null; // respaldo: DNS normal en forwardDns
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private byte[] forwardDnsTcp(byte[] dns, String upstream) {
        Socket socket = null;
        try {
            socket = new Socket();
            if (!protect(socket)) return null;
            socket.connect(new InetSocketAddress(upstream, 53), 2500);
            socket.setSoTimeout(900);
            java.io.OutputStream out = socket.getOutputStream();
            out.write((dns.length >> 8) & 0xFF);
            out.write(dns.length & 0xFF);
            out.write(dns);
            out.flush();
            java.io.InputStream in = socket.getInputStream();
            int hi = in.read(), lo = in.read();
            if (hi < 0 || lo < 0) return null;
            int len = (hi << 8) | lo;
            if (len < 12 || len > 65535) return null;
            byte[] resp = new byte[len];
            int off = 0;
            while (off < len) {
                int n = in.read(resp, off, len - off);
                if (n < 0) return null;
                off += n;
            }
            return resp;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (socket != null) {
                try { socket.close(); } catch (IOException ignored) {}
            }
        }
    }

    // RST para TCP hacia DNS conocidos (DoH 443 / DNS-TCP 53): falla rápido y
    // la app cae al DNS del sistema, que sí pasa por el filtro.
    private void handleTcpRst4(byte[] p, int ihl) {
        if (p.length < ihl + 20) return;
        int srcPort = u16(p, ihl), dstPort = u16(p, ihl + 2);
        long seq = ((long) u16(p, ihl + 4) << 16) | u16(p, ihl + 6);
        int flags = p[ihl + 13] & 0xFF;
        if ((flags & 0x04) != 0) return; // ya es RST
        byte[] srcIp = new byte[4], dstIp = new byte[4];
        System.arraycopy(p, 12, srcIp, 0, 4);
        System.arraycopy(p, 16, dstIp, 0, 4);
        byte[] out = new byte[40];
        out[0] = 0x45;
        put16(out, 2, 40);
        out[8] = 64;
        out[9] = 6;
        System.arraycopy(dstIp, 0, out, 12, 4);
        System.arraycopy(srcIp, 0, out, 16, 4);
        put16(out, 10, checksum(out, 0, 20));
        put16(out, 20, dstPort);
        put16(out, 22, srcPort);
        long ack = seq + 1;
        out[24] = (byte) (ack >> 24); out[25] = (byte) (ack >> 16);
        out[26] = (byte) (ack >> 8); out[27] = (byte) ack;
        out[32] = 0x50; // data offset 5
        out[33] = 0x14; // RST + ACK
        put16(out, 36, tcpChecksum4(dstIp, srcIp, out, 20, 20));
        writeTun(out);
    }

    private void handleTcpRst6(byte[] p) {
        if (p.length < 60) return;
        int srcPort = u16(p, 40), dstPort = u16(p, 42);
        long seq = ((long) u16(p, 44) << 16) | u16(p, 46);
        int flags = p[53] & 0xFF;
        if ((flags & 0x04) != 0) return;
        byte[] srcIp = new byte[16], dstIp = new byte[16];
        System.arraycopy(p, 8, srcIp, 0, 16);
        System.arraycopy(p, 24, dstIp, 0, 16);
        byte[] out = new byte[60];
        out[0] = 0x60;
        put16(out, 4, 20);
        out[6] = 6;
        out[7] = 64;
        System.arraycopy(dstIp, 0, out, 8, 16);
        System.arraycopy(srcIp, 0, out, 24, 16);
        put16(out, 40, dstPort);
        put16(out, 42, srcPort);
        long ack = seq + 1;
        out[48] = (byte) (ack >> 24); out[49] = (byte) (ack >> 16);
        out[50] = (byte) (ack >> 8); out[51] = (byte) ack;
        out[52] = 0x50;
        out[53] = 0x14;
        long sum = 0;
        for (int i = 0; i < 16; i += 2) sum += u16(dstIp, i) + u16(srcIp, i);
        sum += 20 + 6;
        for (int i = 40; i < 60; i += 2) sum += u16(out, i);
        while ((sum >> 16) != 0) sum = (sum & 0xFFFF) + (sum >> 16);
        put16(out, 56, (int) (~sum & 0xFFFF));
        writeTun(out);
    }

    private static int tcpChecksum4(byte[] srcIp, byte[] dstIp, byte[] seg, int off, int len) {
        long sum = 0;
        for (int i = 0; i < 4; i += 2) sum += u16(srcIp, i) + u16(dstIp, i);
        sum += 6 + len;
        for (int i = off; i < off + len; i += 2) {
            int v = (seg[i] & 0xFF) << 8;
            if (i + 1 < off + len) v |= seg[i + 1] & 0xFF;
            sum += v;
        }
        while ((sum >> 16) != 0) sum = (sum & 0xFFFF) + (sum >> 16);
        return (int) (~sum & 0xFFFF);
    }

    private static String ipv4String(byte[] p, int off) {
        return (p[off] & 0xFF) + "." + (p[off + 1] & 0xFF) + "."
                + (p[off + 2] & 0xFF) + "." + (p[off + 3] & 0xFF);
    }

    private static String ipv6String(byte[] p, int off) {
        try {
            byte[] ip = new byte[16];
            System.arraycopy(p, off, ip, 0, 16);
            return InetAddress.getByAddress(ip).getHostAddress()
                    .toLowerCase(java.util.Locale.US);
        } catch (Exception e) {
            return "";
        }
    }

    private void writeTun(byte[] packet) {
        FileOutputStream out = tunOut;
        if (out == null || !active) return;
        synchronized (writeLock) {
            try {
                out.write(packet);
                out.flush();
            } catch (IOException ignored) {
            }
        }
    }

    // ---------- DNS ----------

    /** Lee el nombre de la primera pregunta DNS. Devuelve null si no parsea. */
    static String parseQuestionName(byte[] dns) {
        if (dns.length < 13) return null;
        int qd = u16(dns, 4);
        if (qd < 1) return null;
        StringBuilder sb = new StringBuilder();
        int pos = 12;
        while (pos < dns.length) {
            int labelLen = dns[pos] & 0xFF;
            if (labelLen == 0) break;
            if ((labelLen & 0xC0) != 0) return null; // compresión no válida en pregunta
            pos++;
            if (pos + labelLen > dns.length) return null;
            if (sb.length() > 0) sb.append('.');
            for (int i = 0; i < labelLen; i++) {
                sb.append((char) (dns[pos + i] & 0xFF));
            }
            pos += labelLen;
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    /** Respuesta NXDOMAIN conservando ID y pregunta original. */
    static byte[] buildNxDomain(byte[] query) {
        return NetPolicy.buildErrorResponse(query, 3);
    }

    // ---------- Construcción de paquetes ----------

    private static byte[] buildIpv4Udp(byte[] srcIp, byte[] dstIp, int srcPort, int dstPort, byte[] payload) {
        int udpLen = 8 + payload.length;
        int totalLen = 20 + udpLen;
        byte[] p = new byte[totalLen];
        p[0] = 0x45;
        put16(p, 2, totalLen);
        p[8] = 64;              // TTL
        p[9] = 17;              // UDP
        System.arraycopy(srcIp, 0, p, 12, 4);
        System.arraycopy(dstIp, 0, p, 16, 4);
        put16(p, 10, checksum(p, 0, 20));
        put16(p, 20, srcPort);
        put16(p, 22, dstPort);
        put16(p, 24, udpLen);
        put16(p, 26, 0);        // checksum UDP opcional en IPv4
        System.arraycopy(payload, 0, p, 28, payload.length);
        return p;
    }

    private static byte[] buildIpv6Udp(byte[] srcIp, byte[] dstIp, int srcPort, int dstPort, byte[] payload) {
        int udpLen = 8 + payload.length;
        byte[] p = new byte[40 + udpLen];
        p[0] = 0x60;
        put16(p, 4, udpLen);
        p[6] = 17;              // UDP
        p[7] = 64;              // hop limit
        System.arraycopy(srcIp, 0, p, 8, 16);
        System.arraycopy(dstIp, 0, p, 24, 16);
        put16(p, 40, srcPort);
        put16(p, 42, dstPort);
        put16(p, 44, udpLen);
        System.arraycopy(payload, 0, p, 48, payload.length);
        // Checksum UDP obligatorio en IPv6 (pseudo-header + UDP)
        long sum = 0;
        for (int i = 0; i < 16; i += 2) sum += u16(srcIp, i) + u16(dstIp, i);
        sum += udpLen + 17;
        for (int i = 40; i < p.length; i += 2) {
            int v = (p[i] & 0xFF) << 8;
            if (i + 1 < p.length) v |= p[i + 1] & 0xFF;
            sum += v;
        }
        while ((sum >> 16) != 0) sum = (sum & 0xFFFF) + (sum >> 16);
        int csum = (int) (~sum & 0xFFFF);
        if (csum == 0) csum = 0xFFFF;
        put16(p, 46, csum);
        return p;
    }

    private static int checksum(byte[] data, int off, int len) {
        long sum = 0;
        for (int i = off; i < off + len; i += 2) {
            int v = (data[i] & 0xFF) << 8;
            if (i + 1 < off + len) v |= data[i + 1] & 0xFF;
            sum += v;
        }
        while ((sum >> 16) != 0) sum = (sum & 0xFFFF) + (sum >> 16);
        return (int) (~sum & 0xFFFF);
    }

    private static int u16(byte[] b, int off) {
        return ((b[off] & 0xFF) << 8) | (b[off + 1] & 0xFF);
    }

    private static void put16(byte[] b, int off, int v) {
        b[off] = (byte) (v >> 8);
        b[off + 1] = (byte) v;
    }
}
