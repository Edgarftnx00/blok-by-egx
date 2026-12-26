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
    public static final String CASINO_FILE = "casino-updated.txt";

    private volatile Set<String> domains = Collections.emptySet();
    private volatile Set<String> securityDomains = Collections.emptySet();
    private volatile Set<String> casinoDomains = Collections.emptySet();
    private volatile boolean securityLoaded = false;
    private volatile boolean securityEnabled = true;
    private volatile boolean antiBypassEnabled = true;
    private volatile Set<String> userWhitelist = Collections.emptySet();
    private volatile Set<String> userBlocked = Collections.emptySet();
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
        loadCasino(ctx);
        if (loaded && !domains.isEmpty()) return;
        domains = loadMerged(ctx);
        loaded = true;
    }

    /** Lista anti-phishing/minería: actualizada si existe, si no la embebida.
     *  Se lee una sola vez por proceso (antes Ajustes la releía cada
     *  segundo y se trababa); reload() la refresca tras actualizar. */
    public synchronized void loadSecurity(Context ctx) {
        if (securityLoaded) return;
        Set<String> set = readFile(ctx, SECURITY_FILE);
        if (set.size() < 100) set = readAsset(ctx, "security-blocklist.txt");
        securityDomains = set;
        securityLoaded = true;
    }

    /** Casinos conocidos: semilla embebida + lista descargada si existe. */
    public synchronized void loadCasino(Context ctx) {
        Set<String> set = new HashSet<>(readAsset(ctx, "casino-blocklist.txt"));
        set.addAll(readFile(ctx, CASINO_FILE));
        casinoDomains = set;
    }

    public int casinoSize() { return casinoDomains.size(); }

    public int learnedSize() { return learned.size(); }

    public int securitySize() {
        return securityDomains.size();
    }

    /** Recarga tras actualizar listas en línea. */
    public synchronized void reload(Context ctx) {
        domains = loadMerged(ctx);
        securityLoaded = false;
        loadSecurity(ctx);
        loadCasino(ctx);
        loaded = true;
    }

    /**
     * Regresión 97% -> 15%: una lista actualizada chica/corrupta jamás
     * debe reemplazar la embebida que ya daba 97%. La activa es la unión
     * embebida + actualizada útil + suplementaria, nunca menor.
     */
    private Set<String> loadMerged(Context ctx) {
        Set<String> embedded = readAsset(ctx, "blocklist.txt");
        Set<String> merged = new HashSet<>(embedded);
        merged.addAll(readAsset(ctx, "extra-blocklist.txt"));
        merged.addAll(readAsset(ctx, "navblok-blocklist.txt"));
        // v3.7: con Bloqueo completo apagado se usa SOLO la lista
        // ligera embebida, al instante. Antes apagarlo no hacía nada
        // porque la lista grande descargada seguía cargándose igual.
        if (!Prefs.fullBlockOn(ctx)) {
            source = "ligera embebida (bloqueo completo apagado)";
            return merged;
        }
        Set<String> updated = readUpdated(ctx);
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
        INSTANCE.userBlocked = Prefs.userBlocked(ctx);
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
        // v3.8: anuncios/rastreo de Draftea caen aunque su núcleo
        // esté protegido (Edgar: quitar sus anuncios, que abra).
        if (V3Policy.isDrafteaAdDomain(d)) return true;
        // v3.7 candado total: una raíz protegida (bancos, redes,
        // gobierno, núcleo de Draftea) jamás se bloquea, aunque la
        // lista grande descargada la trajera.
        if (V3Policy.isProtectedDomain(d)) return false;
        // v4.0: lo que el usuario bloqueó tocando el Registro cae
        // igual que la lista (la lista blanca de arriba ya ganó si
        // después lo permitió).
        if (matchesSuffix(d, userBlocked)) return true;
        if (matchesSuffix(d, set)) return true;
        if (matchesSuffix(d, learned)) return true;
        return V3Policy.shouldBlockSecurity(securityEnabled, d,
                matchesSuffix(d, securityDomains));
    }

    /** ¿Es un casino/apuestas conocido? Para bloquear también la
     *  página principal en el navegador. Respeta lista blanca del
     *  usuario y raíces protegidas (Draftea abre, no cae aquí). */
    public boolean isCasinoBlocked(String domain) {
        if (domain == null) return false;
        String d = domain.toLowerCase(Locale.ROOT);
        if (d.endsWith(".")) d = d.substring(0, d.length() - 1);
        if (matchesSuffix(d, userWhitelist)) return false;
        if (V3Policy.isProtectedDomain(d)) return false;
        return matchesSuffix(d, casinoDomains);
    }

    /** ¿El usuario bloqueó este dominio desde el Registro? (v4.0) */
    public boolean isUserBlocked(String domain) {
        if (domain == null) return false;
        return matchesSuffix(domain.toLowerCase(Locale.ROOT), userBlocked);
    }

    /** ¿El usuario permitió este dominio (lista blanca)? (v4.0) */
    public boolean isUserAllowed(String domain) {
        if (domain == null) return false;
        return matchesSuffix(domain.toLowerCase(Locale.ROOT), userWhitelist);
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
