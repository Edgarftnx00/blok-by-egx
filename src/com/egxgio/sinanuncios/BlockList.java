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
    public static final String SECURITY_FILE = "security-updated.txt";

    private volatile Set<String> domains = Collections.emptySet();
    private volatile Set<String> securityDomains = Collections.emptySet();
    private volatile boolean securityEnabled = true;
    private volatile boolean antiBypassEnabled = true;
    private volatile Set<String> userWhitelist = Collections.emptySet();
    private volatile Set<String> learned = Collections.emptySet();
    private volatile boolean loaded = false;
    private volatile String source = "embebida";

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
        loadSecurity(ctx);
        if (loaded && !domains.isEmpty()) return;
        domains = loadMerged(ctx);
        loaded = true;
    }

    /** Lista anti-phishing/minería: actualizada si existe, si no la embebida. */
    public synchronized void loadSecurity(Context ctx) {
        Set<String> set = readFile(ctx, SECURITY_FILE);
        if (set.size() < 100) set = readAsset(ctx, "security-blocklist.txt");
        securityDomains = set;
    }

    public int learnedSize() { return learned.size(); }

    public int securitySize() {
        return securityDomains.size();
    }

    /** Recarga tras actualizar listas en línea. */
    public synchronized void reload(Context ctx) {
        domains = loadMerged(ctx);
        loadSecurity(ctx);
        loaded = true;
    }

    /**
     * Regresión 97% -> 15%: una lista actualizada chica/corrupta jamás
     * debe reemplazar la embebida que ya daba 97%. La activa es la unión
     * embebida + actualizada útil + suplementaria, nunca menor.
     */
    private Set<String> loadMerged(Context ctx) {
        Set<String> embedded = readAsset(ctx, "blocklist.txt");
        Set<String> updated = readUpdated(ctx);
        Set<String> merged = new HashSet<>(embedded);
        merged.addAll(readAsset(ctx, "extra-blocklist.txt"));
        merged.addAll(readAsset(ctx, "navblok-blocklist.txt"));
        if (NetPolicy.updatedListUsable(updated.size(), embedded.size())) {
            merged.addAll(updated);
            source = "embebida + actualizada";
        } else {
            source = updated.isEmpty() ? "embebida"
                    : "embebida (actualizada descartada por chica)";
        }
        return merged;
    }

    public String source() { return source; }

    public static void reloadWhitelist(Context ctx) {
        INSTANCE.userWhitelist = Prefs.whitelist(ctx);
        INSTANCE.securityEnabled = Prefs.securityOn(ctx);
        INSTANCE.antiBypassEnabled = Prefs.antiBypassOn(ctx);
        INSTANCE.learned = Prefs.learned(ctx);
    }

    private Set<String> readUpdated(Context ctx) {
        return readFile(ctx, UPDATED_FILE);
    }

    private Set<String> readFile(Context ctx, String name) {
        File f = new File(ctx.getFilesDir(), name);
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
        if (domain == null) return false;
        String d = domain.toLowerCase(Locale.ROOT);
        if (d.endsWith(".")) d = d.substring(0, d.length() - 1);
        boolean userOk = matchesSuffix(d, userWhitelist);
        // Anti-salto DoH: gana a la lista blanca del sistema (dns.google,
        // one.one.one.one) pero nunca a la lista blanca del usuario.
        if (NetPolicy.shouldBlockDohBypass(antiBypassEnabled, d, userOk)) return true;
        if (matchesSuffix(d, WHITELIST) || userOk) return false;
        if (matchesSuffix(d, set)) return true;
        if (!V3Policy.isProtectedDomain(d) && matchesSuffix(d, learned)) return true;
        return V3Policy.shouldBlockSecurity(securityEnabled, d,
                matchesSuffix(d, securityDomains));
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
