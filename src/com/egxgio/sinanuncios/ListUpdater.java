package com.egxgio.sinanuncios;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Actualiza las listas de bloqueo desde internet: OISD small + StevenBlack,
 * fusionadas con la lista suplementaria propia embebida. Si la descarga
 * falla, se conserva la lista anterior (embebida o última buena).
 */
public final class ListUpdater {
    private static final String URL_OISD = "https://small.oisd.nl/domainswild";
    // Bloqueo completo (v3.4): listas públicas grandes, descarga directa
    // del proyecto de cada una en el teléfono del usuario.
    private static final String URL_OISD_BIG = "https://big.oisd.nl/domainswild";
    private static final String URL_HAGEZI =
            "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/ultimate.txt";
    private static final String URL_ADGUARD =
            "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt";
    private static final String URL_STEVENBLACK =
            "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts";
    // Casinos y apuestas (v3.6): HaGeZi Ultimate NO incluye la lista
    // Gambling (es aparte); sin esto bet365/1xbet/codere.mx pasaban.
    // Medium = dominios de casino/apuestas conocidos (Top 1M/10M),
    // no la completa de 734k que pesaría demasiado en el teléfono.
    private static final String URL_GAMBLING =
            "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/gambling.medium.txt";
    // Anti-phishing (Phishing Army) y anti-minería (NoCoin), gratis.
    private static final String URL_PHISHING =
            "https://phishing.army/download/phishing_army_blocklist.txt";
    private static final String URL_NOCOIN =
            "https://raw.githubusercontent.com/hoshsadiq/adblock-nocoin-list/master/hosts.txt";
    public static final long WEEK_MS = 7L * 24 * 60 * 60 * 1000;
    private static final AtomicBoolean BUSY = new AtomicBoolean(false);

    public interface Callback {
        void done(boolean ok, String message);
    }

    private ListUpdater() {}

    public static boolean isBusy() {
        return BUSY.get();
    }

    /** ¿Toca actualización automática semanal? Con espera de 24 h entre
     *  intentos automáticos para no descargar en cada encendido si falla. */
    public static boolean dueWeekly(Context ctx) {
        long now = System.currentTimeMillis();
        long last = Prefs.lastListUpdate(ctx);
        if (last != 0 && now - last < WEEK_MS) return false;
        return now - Prefs.lastListAttempt(ctx) >= 24L * 60 * 60 * 1000;
    }

    /** Actualiza en segundo plano; el callback llega en el hilo de trabajo. */
    public static void updateAsync(final Context ctx, final Callback cb) {
        if (!BUSY.compareAndSet(false, true)) {
            if (cb != null) cb.done(false, "Ya se está actualizando…");
            return;
        }
        final Context app = ctx.getApplicationContext();
        Prefs.setListAttempt(app, System.currentTimeMillis());
        Thread t = new Thread(() -> {
            String msg;
            boolean ok;
            try {
                int count = updateNow(app);
                ok = true;
                msg = "Listo: " + count + " sitios de anuncios en la lista.";
            } catch (Exception e) {
                ok = false;
                msg = "No se pudo actualizar. Revisa tu internet; la lista anterior sigue funcionando.";
            } finally {
                BUSY.set(false);
            }
            if (cb != null) cb.done(ok, msg);
        }, "egx-list-update");
        t.setDaemon(true);
        t.start();
    }

    /** Descarga, fusiona y guarda. Devuelve total de dominios. */
    static int updateNow(Context ctx) throws Exception {
        Set<String> domains = new HashSet<>();
        int sourcesOk = 0;
        int mainOk = 0;
        int mainTotal = 0;
        boolean full = Prefs.fullBlockOn(ctx);
        if (full) {
            // Fuentes principales del modo completo (v3.7): si la red
            // está mala y solo responde una, no se acepta el resultado
            // porque encogería la lista buena de ~645 mil.
            mainTotal = 3;
            try { domains.addAll(downloadWildcard(URL_OISD_BIG)); sourcesOk++; mainOk++; } catch (Exception ignored) {}
            try { domains.addAll(downloadWildcard(URL_HAGEZI)); sourcesOk++; mainOk++; } catch (Exception ignored) {}
            try { domains.addAll(downloadAdguard()); sourcesOk++; mainOk++; } catch (Exception ignored) {}
        } else {
            mainTotal = 1;
            try { domains.addAll(downloadWildcard(URL_OISD)); sourcesOk++; mainOk++; } catch (Exception ignored) {}
        }
        try { domains.addAll(downloadStevenBlack()); sourcesOk++; } catch (Exception ignored) {}
        if (sourcesOk == 0) throw new Exception("sin fuentes disponibles");
        // Casinos/apuestas siempre (también en modo normal), pero no
        // cuenta como fuente de anuncios: si solo esta responde, no
        // debe reemplazar la lista buena anterior. Se guarda aparte
        // para bloquear también la página principal en el navegador.
        Set<String> gambling = new HashSet<>();
        try { gambling = downloadWildcard(URL_GAMBLING); } catch (Exception ignored) {}
        domains.addAll(gambling);
        domains.addAll(BlockList.readAsset(ctx, "extra-blocklist.txt"));
        domains.addAll(BlockList.readAsset(ctx, "navblok-blocklist.txt"));
        // Ninguna lista externa puede tumbar bancos/redes/gobierno:
        // fuera entradas que sean raíz protegida o padre de una.
        domains.removeIf(LearnPolicy::breaksProtectedRoot);
        Set<String> pruned = prune(domains);
        // v3.7: actualización parcial no encoge la lista buena. Se
        // compara contra la anterior solo si era del mismo modo.
        int previous = Prefs.listWasFull(ctx) == full
                ? Prefs.listDomainCount(ctx) : 0;
        if (!NetPolicy.shouldAcceptUpdatedList(full, pruned.size(),
                previous, mainOk, mainTotal)) {
            throw new Exception("descarga parcial (" + pruned.size()
                    + "), se conserva la lista anterior");
        }
        List<String> sorted = new ArrayList<>(pruned);
        Collections.sort(sorted);

        File tmp = new File(ctx.getFilesDir(), BlockList.UPDATED_FILE + ".tmp");
        File dest = new File(ctx.getFilesDir(), BlockList.UPDATED_FILE);
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            for (String d : sorted) {
                out.write(d.getBytes(StandardCharsets.UTF_8));
                out.write('\n');
            }
            out.flush();
        }
        if (!tmp.renameTo(dest)) {
            // rename puede fallar entre sistemas de archivos; copiar a mano.
            try (java.io.InputStream in = new java.io.FileInputStream(tmp);
                 FileOutputStream out = new FileOutputStream(dest)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
        Prefs.setListInfo(ctx, System.currentTimeMillis(), sorted.size(), full);
        // Casinos aparte, solo si la descarga vino completa; si falló,
        // se conserva el archivo anterior (o la semilla embebida).
        if (gambling.size() >= 1000) {
            try {
                Set<String> casinos = prune(gambling);
                casinos.removeIf(LearnPolicy::breaksProtectedRoot);
                List<String> casinoSorted = new ArrayList<>(casinos);
                Collections.sort(casinoSorted);
                File casinoTmp = new File(ctx.getFilesDir(),
                        BlockList.CASINO_FILE + ".tmp");
                File casinoDest = new File(ctx.getFilesDir(),
                        BlockList.CASINO_FILE);
                try (FileOutputStream out = new FileOutputStream(casinoTmp)) {
                    for (String d : casinoSorted) {
                        out.write(d.getBytes(StandardCharsets.UTF_8));
                        out.write('\n');
                    }
                    out.flush();
                }
                if (!casinoTmp.renameTo(casinoDest)) casinoTmp.delete();
            } catch (Exception ignored) {}
        }
        // Seguridad aparte: si esta descarga falla, se conserva la anterior
        // y la lista de anuncios ya quedó actualizada igual.
        try { updateSecurity(ctx); } catch (Exception ignored) {}
        BlockList.get().reload(ctx);
        return sorted.size();
    }

    /** Descarga anti-phishing + anti-minería, sin raíces protegidas. */
    static int updateSecurity(Context ctx) throws Exception {
        Set<String> domains = new HashSet<>();
        int ok = 0;
        try {
            try (BufferedReader br = open(URL_PHISHING)) {
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim().toLowerCase(Locale.ROOT);
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    String d = Prefs.normalize(line);
                    if (d != null && !V3Policy.isProtectedDomain(d)) domains.add(d);
                }
            }
            ok++;
        } catch (Exception ignored) {}
        try {
            try (BufferedReader br = open(URL_NOCOIN)) {
                String line;
                while ((line = br.readLine()) != null) {
                    String[] parts = line.trim().toLowerCase(Locale.ROOT).split("\\s+");
                    if (parts.length >= 2 && (parts[0].equals("0.0.0.0")
                            || parts[0].equals("127.0.0.1"))) {
                        String d = Prefs.normalize(parts[1]);
                        if (d != null && !V3Policy.isProtectedDomain(d)) domains.add(d);
                    }
                }
            }
            ok++;
        } catch (Exception ignored) {}
        // Umbral: una descarga truncada no reemplaza la lista buena.
        if (ok == 0 || domains.size() < 5000) {
            throw new Exception("seguridad incompleta: " + domains.size());
        }
        List<String> sorted = new ArrayList<>(prune(domains));
        Collections.sort(sorted);
        File tmp = new File(ctx.getFilesDir(), BlockList.SECURITY_FILE + ".tmp");
        File dest = new File(ctx.getFilesDir(), BlockList.SECURITY_FILE);
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            for (String d : sorted) {
                out.write(d.getBytes(StandardCharsets.UTF_8));
                out.write('\n');
            }
            out.flush();
        }
        if (!tmp.renameTo(dest)) {
            try (java.io.InputStream in = new java.io.FileInputStream(tmp);
                 FileOutputStream out = new FileOutputStream(dest)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
        return sorted.size();
    }

    private static BufferedReader open(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "NavBLOK/3.9 (Android)");
        if (conn.getResponseCode() != 200) {
            throw new Exception("HTTP " + conn.getResponseCode() + " en " + url);
        }
        return new BufferedReader(new InputStreamReader(
                conn.getInputStream(), StandardCharsets.UTF_8));
    }

    /** Wildcard "*.dominio" (OISD small/big, HaGeZi Ultimate). */
    static Set<String> downloadWildcard(String url) throws Exception {
        Set<String> out = new HashSet<>();
        try (BufferedReader br = open(url)) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim().toLowerCase(Locale.ROOT);
                if (line.startsWith("*.")) {
                    String d = Prefs.normalize(line.substring(2));
                    if (d != null) out.add(d);
                }
            }
        }
        return out;
    }

    /** StevenBlack hosts: líneas "0.0.0.0 dominio". */
    static Set<String> downloadStevenBlack() throws Exception {
        Set<String> out = new HashSet<>();
        try (BufferedReader br = open(URL_STEVENBLACK)) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim().toLowerCase(Locale.ROOT);
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] parts = line.split("\\s+");
                if (parts.length >= 2
                        && (parts[0].equals("0.0.0.0") || parts[0].equals("127.0.0.1"))) {
                    String d = Prefs.normalize(parts[1]);
                    if (d != null && !d.equals("localhost")) out.add(d);
                }
            }
        }
        return out;
    }

    /** AdGuard DNS filter: reglas "||dominio^" (solo dominios). */
    static Set<String> downloadAdguard() throws Exception {
        Set<String> out = new HashSet<>();
        try (BufferedReader br = open(URL_ADGUARD)) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim().toLowerCase(Locale.ROOT);
                if (!line.startsWith("||")) continue;
                int cut = line.indexOf('^');
                if (cut < 3) continue;
                String d = Prefs.normalize(line.substring(2, cut));
                if (d != null && d.contains(".")) out.add(d);
            }
        }
        return out;
    }

    /** Quita subdominios redundantes: si el padre ya bloquea, el hijo sobra. */
    static Set<String> prune(Set<String> domains) {
        Set<String> keep = new HashSet<>();
        for (String d : domains) {
            String cur = d;
            boolean redundant = false;
            while (true) {
                int dot = cur.indexOf('.');
                if (dot < 0) break;
                cur = cur.substring(dot + 1);
                if (!cur.contains(".")) break;
                if (domains.contains(cur)) { redundant = true; break; }
            }
            if (!redundant) keep.add(d);
        }
        return keep;
    }
}
