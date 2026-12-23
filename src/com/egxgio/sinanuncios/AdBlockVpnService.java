package com.egxgio.sinanuncios;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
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
        if (!active) startVpn();
        updateNotification();
        EgxWidget.refresh(this);
    }
    private volatile boolean active = false;
    private volatile long lastWidgetRefresh = 0;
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
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            handler.removeCallbacks(resumeRunnable);
            paused = false;
            stopVpn();
            stopSelf();
            EgxWidget.refresh(this);
            return START_NOT_STICKY;
        }
        startForeground(NOTIF_ID, buildNotification());
        if (ACTION_PAUSE.equals(action)) {
            // Pausar sin estar encendido no debe encenderlo al reanudar.
            if (active || paused) pauseVpn(); else { stopForeground(true); stopSelf(); return START_NOT_STICKY; }
        } else if (ACTION_RESUME.equals(action)) {
            if (!paused) { if (!active) { stopForeground(true); stopSelf(); return START_NOT_STICKY; } }
            else { handler.removeCallbacks(resumeRunnable); resumeRunnable.run(); }
        } else if (ACTION_RESTART.equals(action)) {
            // Aplicar cambios (apps excluidas) sin perder el servicio.
            handler.removeCallbacks(resumeRunnable);
            paused = false;
            stopTunOnly();
            startVpn();
        } else if (!active && !paused) {
            startVpn();
        }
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
        stopVpn();
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stopVpn();
        super.onDestroy();
    }

    private synchronized void startVpn() {
        if (active) return;
        Builder builder = new Builder();
        builder.setSession("BLOK by EGX");
        builder.setMtu(8192); // respuestas DNS grandes sin fragmentar
        // IPv4: el DNS falso es 10.0.0.1 y solo esa ruta entra a la VPN.
        builder.addAddress("10.0.0.2", 32);
        builder.addDnsServer("10.0.0.1");
        builder.addRoute("10.0.0.1", 32);
        for (String ip : KNOWN_DNS_V4) {
            try { builder.addRoute(ip, 32); } catch (Exception ignored) {}
        }
        // IPv6: equivalente, para que el DNS v6 no se escape.
        try {
            builder.addAddress("fd00::2", 128);
            builder.addDnsServer("fd00::1");
            builder.addRoute("fd00::1", 128);
            for (String ip : KNOWN_DNS_V6) {
                try { builder.addRoute(ip, 128); } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {
        }
        builder.setBlocking(true);
        // Apps excluidas del filtro: su DNS no entra a la VPN.
        for (String pkg : Prefs.excludedApps(this)) {
            try { builder.addDisallowedApplication(pkg); } catch (Exception ignored) {}
        }
        try { builder.addDisallowedApplication(getPackageName()); } catch (Exception ignored) {}
        tun = builder.establish();
        if (tun == null) {
            stopSelf();
            return;
        }
        active = true;
        running = true;
        // Pool acotado: una avalancha de consultas no crea miles de hilos/sockets.
        workers = new ThreadPoolExecutor(4, 24, 30, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(128),
                r -> { Thread t = new Thread(r, "egx-dns-worker"); t.setDaemon(true); return t; });
        tunOut = new FileOutputStream(tun.getFileDescriptor());
        final ParcelFileDescriptor myTun = tun;
        loopThread = new Thread(() -> readLoop(myTun), "egx-dns-loop");
        loopThread.start();
    }

    private synchronized void stopTunOnly() {
        active = false;
        running = false;
        if (workers != null) { workers.shutdownNow(); workers = null; }
        for (DatagramSocket sk : openSockets) sk.close();
        openSockets.clear();
        tunOut = null;
        if (tun != null) {
            try { tun.close(); } catch (IOException ignored) {}
            tun = null;
        }
        Stats.flush(this);
    }

    private synchronized void stopVpn() {
        handler.removeCallbacks(resumeRunnable);
        paused = false;
        stopTunOnly();
        stopForeground(true);
    }

    private Notification buildNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm != null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "BLOK bloqueador de anuncios", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Aviso mientras el bloqueador está encendido");
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, AdBlockVpnService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent pause = new Intent(this, AdBlockVpnService.class)
                .setAction(paused ? ACTION_RESUME : ACTION_PAUSE);
        PendingIntent pausePi = PendingIntent.getService(this, 2, pause,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return b.setContentTitle(paused
                        ? "BLOK en pausa"
                        : "BLOK bloqueando")
                .setContentText(paused
                        ? "Vuelve solo en 5 minutos"
                        : "Quitando anuncios de tus apps")
                .setSmallIcon(R.drawable.ic_stat_blok)
                .setContentIntent(openPi)
                .addAction(android.R.drawable.ic_media_pause,
                        paused ? "Seguir" : "Pausar 5 min", pausePi)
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
                handlePacket(packet);
            }
        } catch (IOException ignored) {
            // TUN cerrado al apagar: salida normal.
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
        if (proto == 6) { handleTcpRst4(p, ihl); return; }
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
        if (nh == 6) { handleTcpRst6(p); return; }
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
            QueryLog.record(domain, true);
            Stats.recordBlocked(this, domain);
            long nowMs = System.currentTimeMillis();
            if (nowMs - lastWidgetRefresh >= 60000) {
                lastWidgetRefresh = nowMs;
                EgxWidget.refresh(this);
            }
            responder.respond(buildNxDomain(dns));
            return;
        }
        if (domain != null) QueryLog.record(domain, false);
        // Permitido: reenviar en un hilo aparte para no frenar el loop.
        ExecutorService w = workers;
        if (w == null || w.isShutdown()) return;
        try {
            w.execute(() -> {
                byte[] response = forwardDns(dns);
                if (response != null && active) responder.respond(response);
            });
        } catch (RejectedExecutionException ignored) {
            // Saturado: se descarta; el cliente reintenta solo.
        }
    }

    private byte[] forwardDns(byte[] dns) {
        int wantId = dns.length >= 2 ? u16(dns, 0) : -1;
        for (String upstream : Prefs.dnsServers(this)) {
            DatagramSocket socket = null;
            try {
                socket = new DatagramSocket();
                if (!protect(socket)) continue;
                openSockets.add(socket);
                socket.setSoTimeout(2500);
                InetAddress addr = InetAddress.getByName(upstream);
                socket.send(new DatagramPacket(dns, dns.length, addr, 53));
                long deadline = System.currentTimeMillis() + 2500;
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

    private byte[] forwardDnsTcp(byte[] dns, String upstream) {
        Socket socket = null;
        try {
            socket = new Socket();
            if (!protect(socket)) return null;
            socket.connect(new InetSocketAddress(upstream, 53), 2500);
            socket.setSoTimeout(2500);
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
        int pos = 12;
        while (pos < query.length && query[pos] != 0) {
            int step = (query[pos] & 0xFF) + 1;
            if (step > 64 || pos + step > query.length) break;
            pos += step;
        }
        int questionEnd = Math.min(query.length, pos + 1 + 4); // raíz + QTYPE + QCLASS
        byte[] resp = new byte[questionEnd];
        System.arraycopy(query, 0, resp, 0, questionEnd);
        // Flags: respuesta, recursión disponible, NXDOMAIN (rcode 3)
        resp[2] = (byte) 0x81;
        resp[3] = (byte) 0x83;
        resp[4] = 0; resp[5] = 1;   // QDCOUNT = 1
        resp[6] = 0; resp[7] = 0;   // ANCOUNT = 0
        resp[8] = 0; resp[9] = 0;   // NSCOUNT = 0
        resp[10] = 0; resp[11] = 0; // ARCOUNT = 0
        return resp;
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
