package com.egxgio.sinanuncios;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Lista de bloqueo con bloqueo por sufijo: "ads.doubleclick.net" cae si
 * "doubleclick.net" está en la lista. Carga la lista actualizada de
 * almacenamiento interno si existe; si no, la embebida en assets.
 */
public final class BlockList {
    private static final BlockList INSTANCE = new BlockList();
    public static final String UPDATED_FILE = "blocklist-updated.txt";

    private volatile Set<String> domains = Collections.emptySet();
    private volatile Set<String> userWhitelist = Collections.emptySet();
    private volatile boolean loaded = false;

    // Dominios que nunca se bloquean (conectividad del sistema).
    private static final Set<String> WHITELIST = new HashSet<>();
    static {
        WHITELIST.add("connectivitycheck.gstatic.com");
        WHITELIST.add("clients3.google.com");
        WHITELIST.add("dns.google");
        WHITELIST.add("one.one.one.one");
    }

    private BlockList() {}

    public static BlockList get() {
        return INSTANCE;
    }

    public synchronized void load(Context ctx) {
        reloadWhitelist(ctx);
        if (loaded && !domains.isEmpty()) return;
        Set<String> set = readUpdated(ctx);
        if (set.size() < 1000) set = readAsset(ctx, "blocklist.txt");
        domains = set;
        loaded = true;
    }

    /** Recarga tras actualizar listas en línea. */
    public synchronized void reload(Context ctx) {
        Set<String> set = readUpdated(ctx);
        if (set.size() >= 1000) domains = set;
        loaded = true;
    }

    public static void reloadWhitelist(Context ctx) {
        INSTANCE.userWhitelist = Prefs.whitelist(ctx);
    }

    private Set<String> readUpdated(Context ctx) {
        File f = new File(ctx.getFilesDir(), UPDATED_FILE);
        if (!f.exists()) return Collections.emptySet();
        try (InputStream in = new FileInputStream(f)) {
            return readLines(in);
        } catch (Exception ignored) {
            return Collections.emptySet();
        }
    }

    static Set<String> readAsset(Context ctx, String name) {
        try (InputStream in = ctx.getAssets().open(name)) {
            return readLines(in);
        } catch (Exception ignored) {
            return Collections.emptySet();
        }
    }

    private static Set<String> readLines(InputStream in) throws Exception {
        Set<String> set = new HashSet<>();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) set.add(line);
            }
        }
        return set;
    }

    public int size() {
        return domains.size();
    }

    public boolean isBlocked(String domain) {
        Set<String> set = domains;
        if (domain == null || set.isEmpty()) return false;
        String d = domain.toLowerCase(Locale.ROOT);
        if (d.endsWith(".")) d = d.substring(0, d.length() - 1);
        if (matchesSuffix(d, WHITELIST) || matchesSuffix(d, userWhitelist)) return false;
        return matchesSuffix(d, set);
    }

    /** ¿El dominio o alguno de sus padres está en el conjunto? */
    static boolean matchesSuffix(String d, Set<String> set) {
        String cur = d;
        while (true) {
            if (set.contains(cur)) return true;
            int dot = cur.indexOf('.');
            if (dot < 0) return false;
            cur = cur.substring(dot + 1);
            if (!cur.contains(".")) return set.contains(cur);
        }
    }
}
