package com.egxgio.sinanuncios;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Ajustes del usuario: DNS, lista blanca, apps excluidas, arranque. */
public final class Prefs {
    private static final String NAME = "ajustes";

    public static final String[] DNS_NAMES = {"Cloudflare", "Google", "Quad9"};
    public static final String[][] DNS_SERVERS = {
            {"1.1.1.1", "1.0.0.1"},
            {"8.8.8.8", "8.8.4.4"},
            {"9.9.9.9", "149.112.112.112"}};

    private Prefs() {}

    private static SharedPreferences p(Context ctx) {
        return ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public static int dnsIndex(Context ctx) {
        int i = p(ctx).getInt("dns", 0);
        return (i >= 0 && i < DNS_NAMES.length) ? i : 0;
    }

    public static void setDnsIndex(Context ctx, int i) {
        p(ctx).edit().putInt("dns", i).apply();
    }

    public static String[] dnsServers(Context ctx) {
        return DNS_SERVERS[dnsIndex(ctx)];
    }

    // ---- Buscador del navegador integrado ----
    public static final String[] SEARCH_NAMES = {"DuckDuckGo", "Google", "Bing"};

    public static int searchIndex(Context ctx) {
        return NetPolicy.clampSearchEngine(p(ctx).getInt("search_engine", 0));
    }

    public static void setSearchIndex(Context ctx, int i) {
        p(ctx).edit().putInt("search_engine",
                NetPolicy.clampSearchEngine(i)).apply();
    }

    // ---- Complementos propios del navegador (interruptores) ----
    public static boolean addonDarkMode(Context ctx) {
        return p(ctx).getBoolean("addon_dark", false);
    }

    public static void setAddonDarkMode(Context ctx, boolean on) {
        p(ctx).edit().putBoolean("addon_dark", on).apply();
    }

    public static boolean addonHideAdGaps(Context ctx) {
        return p(ctx).getBoolean("addon_hide_gaps", false);
    }

    public static void setAddonHideAdGaps(Context ctx, boolean on) {
        p(ctx).edit().putBoolean("addon_hide_gaps", on).apply();
    }

    // Anuncios rapidísimos en el navegador (encendido por defecto)
    public static boolean addonFastAds(Context ctx) {
        return p(ctx).getBoolean("addon_fast_ads", true);
    }

    public static void setAddonFastAds(Context ctx, boolean on) {
        p(ctx).edit().putBoolean("addon_fast_ads", on).apply();
    }

    // Quitar avisos de cookies en el navegador (encendido por defecto)
    public static boolean addonCookieConsent(Context ctx) {
        return p(ctx).getBoolean("addon_cookie_consent", true);
    }

    public static void setAddonCookieConsent(Context ctx, boolean on) {
        p(ctx).edit().putBoolean("addon_cookie_consent", on).apply();
    }

    public static int addonVideoSpeedIndex(Context ctx) {
        return BrowserAddons.clampVideoSpeedIndex(
                p(ctx).getInt("addon_video_speed", 0));
    }

    public static void setAddonVideoSpeedIndex(Context ctx, int i) {
        p(ctx).edit().putInt("addon_video_speed",
                BrowserAddons.clampVideoSpeedIndex(i)).apply();
    }

    // ---- Seguridad: anti-phishing y anti-minería (encendido por defecto) ----
    public static boolean securityOn(Context ctx) {
        return p(ctx).getBoolean("security_on", true);
    }

    public static void setSecurityOn(Context ctx, boolean on) {
        p(ctx).edit().putBoolean("security_on", on).apply();
        BlockList.reloadWhitelist(ctx);
    }

    // ---- Anti-salto DoH de navegadores (encendido por defecto) ----
    public static boolean antiBypassOn(Context ctx) {
        return p(ctx).getBoolean("anti_bypass_on", true);
    }

    public static void setAntiBypassOn(Context ctx, boolean on) {
        p(ctx).edit().putBoolean("anti_bypass_on", on).apply();
        BlockList.reloadWhitelist(ctx);
    }

    // ---- Bloqueo completo: listas grandes en línea (encendido) ----
    public static boolean fullBlockOn(Context ctx) {
        return p(ctx).getBoolean("full_block_on", true);
    }
    public static void setFullBlockOn(Context ctx, boolean on) {
        p(ctx).edit().putBoolean("full_block_on", on).apply();
    }

    // ---- Aprendizaje local (encendido; todo queda en el teléfono) ----
    public static boolean learnOn(Context ctx) {
        return p(ctx).getBoolean("learn_on", true);
    }
    public static void setLearnOn(Context ctx, boolean on) {
        p(ctx).edit().putBoolean("learn_on", on).apply();
    }

    /** Dominios aprendidos/auto-bloqueados o confirmados por el usuario. */
    public static java.util.Set<String> learned(Context ctx) {
        return new HashSet<>(p(ctx).getStringSet("learned", new HashSet<>()));
    }
    public static void addLearned(Context ctx, String domain) {
        String d = normalize(domain); if (d == null) return;
        java.util.Set<String> s = learned(ctx); s.add(d);
        p(ctx).edit().putStringSet("learned", s).apply();
        BlockList.reloadWhitelist(ctx);
    }
    public static void removeLearned(Context ctx, String domain) {
        java.util.Set<String> s = learned(ctx); s.remove(domain);
        p(ctx).edit().putStringSet("learned", s).apply();
        BlockList.reloadWhitelist(ctx);
    }
    public static void clearLearned(Context ctx) {
        p(ctx).edit().remove("learned").remove("candidates").apply();
        BlockList.reloadWhitelist(ctx);
    }
    /** Candidatos descartados por el usuario ("Permitir"): no reaparecen. */
    public static java.util.Set<String> dismissed(Context ctx) {
        return new HashSet<>(p(ctx).getStringSet("dismissed", new HashSet<>()));
    }
    public static void dismissCandidate(Context ctx, String domain) {
        java.util.Set<String> s = dismissed(ctx); s.add(domain);
        p(ctx).edit().putStringSet("dismissed", s).apply();
    }
    /** Conteo de candidatos "dominio=veces" separados por coma, tope 200. */
    public static java.util.Map<String,Integer> candidates(Context ctx) {
        java.util.Map<String,Integer> m = new java.util.HashMap<>();
        String raw = p(ctx).getString("candidates", "");
        for (String e : raw.split(",")) {
            int i = e.lastIndexOf('=');
            if (i > 0) try { m.put(e.substring(0,i), Integer.parseInt(e.substring(i+1))); }
            catch (Exception ignored) {}
        }
        return m;
    }
    /** Observa un dominio permitido; auto-bloquea solo lo obvio repetido. */
    public static void observeAllowed(Context ctx, String domain) {
        if (!learnOn(ctx) || domain == null) return;
        if (LearnPolicy.score(domain) == 0) return;
        String d = domain.toLowerCase(java.util.Locale.US);
        if (learned(ctx).contains(d) || dismissed(ctx).contains(d)) return;
        java.util.Map<String,Integer> m = candidates(ctx);
        int seen = m.containsKey(d) ? m.get(d) + 1 : 1;
        if (LearnPolicy.shouldAutoBlock(d, seen)) {
            m.remove(d); saveCandidates(ctx, m); addLearned(ctx, d); return;
        }
        if (m.size() >= 200 && !m.containsKey(d)) return;
        m.put(d, Math.min(seen, 999));
        // No escribir en disco en cada consulta (batería): solo al
        // cruzar umbrales o cada 10 repeticiones.
        if (seen <= 5 || seen % 10 == 0) saveCandidates(ctx, m);
    }
    private static void saveCandidates(Context ctx, java.util.Map<String,Integer> m) {
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String,Integer> e : m.entrySet()) {
            if (sb.length() > 0) sb.append(',');
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        p(ctx).edit().putString("candidates", sb.toString()).apply();
    }
    public static void forgetCandidate(Context ctx, String domain) {
        java.util.Map<String,Integer> m = candidates(ctx); m.remove(domain);
        saveCandidates(ctx, m);
    }

    // ---- DNS cifrado DoH (apagado por defecto: lo nuevo no arriesga internet) ----
    public static boolean dohOn(Context ctx) {
        return p(ctx).getBoolean("doh_on", false);
    }

    public static void setDohOn(Context ctx, boolean on) {
        p(ctx).edit().putBoolean("doh_on", on).apply();
    }

    // ---- Favoritos e historial del navegador ----
    public static String favorites(Context ctx) {
        return p(ctx).getString("favorites", "");
    }

    public static void setFavorites(Context ctx, String stored) {
        p(ctx).edit().putString("favorites", stored).apply();
    }

    public static String history(Context ctx) {
        return p(ctx).getString("history", "");
    }

    public static void setHistory(Context ctx, String stored) {
        p(ctx).edit().putString("history", stored).apply();
    }

    public static void clearHistory(Context ctx) {
        p(ctx).edit().remove("history").apply();
    }

    // ---- Actualización de la app desde GitHub ----
    public static long lastUpdateCheck(Context ctx) {
        return p(ctx).getLong("update_checked", 0);
    }

    public static String latestVersion(Context ctx) {
        return p(ctx).getString("latest_version", "");
    }

    public static String latestApkUrl(Context ctx) {
        return p(ctx).getString("latest_apk", "");
    }

    public static void setUpdateInfo(Context ctx, long when, String tag, String apk) {
        p(ctx).edit().putLong("update_checked", when)
                .putString("latest_version", tag == null ? "" : tag)
                .putString("latest_apk", apk == null ? "" : apk).apply();
    }

    // ---- Lista blanca del usuario ----
    public static Set<String> whitelist(Context ctx) {
        return new HashSet<>(p(ctx).getStringSet("whitelist", new HashSet<>()));
    }

    public static boolean addWhitelist(Context ctx, String domain) {
        String d = normalize(domain);
        if (d == null) return false;
        Set<String> s = whitelist(ctx);
        s.add(d);
        p(ctx).edit().putStringSet("whitelist", s).apply();
        BlockList.reloadWhitelist(ctx);
        return true;
    }

    public static void removeWhitelist(Context ctx, String domain) {
        Set<String> s = whitelist(ctx);
        s.remove(domain);
        p(ctx).edit().putStringSet("whitelist", s).apply();
        BlockList.reloadWhitelist(ctx);
    }

    // ---- Dominios bloqueados por el usuario desde el Registro (v4.0) ----
    public static Set<String> userBlocked(Context ctx) {
        return new HashSet<>(p(ctx).getStringSet("user_blocked", new HashSet<>()));
    }

    public static boolean addUserBlocked(Context ctx, String domain) {
        String d = normalize(domain);
        if (d == null) return false;
        Set<String> s = userBlocked(ctx);
        s.add(d);
        p(ctx).edit().putStringSet("user_blocked", s).apply();
        BlockList.reloadWhitelist(ctx);
        return true;
    }

    public static void removeUserBlocked(Context ctx, String domain) {
        Set<String> s = userBlocked(ctx);
        s.remove(domain);
        p(ctx).edit().putStringSet("user_blocked", s).apply();
        BlockList.reloadWhitelist(ctx);
    }

    /** Normaliza un dominio escrito por el usuario; null si no parece dominio. */
    public static String normalize(String raw) {
        if (raw == null) return null;
        String d = raw.trim().toLowerCase(Locale.ROOT);
        if (d.startsWith("http://")) d = d.substring(7);
        if (d.startsWith("https://")) d = d.substring(8);
        int slash = d.indexOf('/');
        if (slash >= 0) d = d.substring(0, slash);
        if (d.startsWith("*.")) d = d.substring(2);
        if (d.endsWith(".")) d = d.substring(0, d.length() - 1);
        if (!d.contains(".") || d.contains(" ") || d.length() < 4) return null;
        for (char c : d.toCharArray()) {
            if (!(Character.isLetterOrDigit(c) || c == '.' || c == '-' || c == '_')) return null;
        }
        return d;
    }

    // ---- Apps excluidas del filtro ----
    public static Set<String> excludedApps(Context ctx) {
        return new HashSet<>(p(ctx).getStringSet("excluded", new HashSet<>()));
    }

    public static void setExcluded(Context ctx, String pkg, boolean excluded) {
        Set<String> s = excludedApps(ctx);
        if (excluded) s.add(pkg); else s.remove(pkg);
        p(ctx).edit().putStringSet("excluded", s).apply();
    }

    // ---- Estado deseado del bloqueador (sobrevive a que maten el proceso) ----
    public static int desiredState(Context ctx) {
        return p(ctx).getInt("desired_state", NetPolicy.DESIRED_OFF);
    }

    public static long pauseUntil(Context ctx) {
        return p(ctx).getLong("pause_until", 0);
    }

    public static void setDesiredState(Context ctx, int state, long pauseUntilMs) {
        p(ctx).edit()
                .putInt("desired_state", state)
                .putLong("pause_until", pauseUntilMs)
                .commit();
    }

    // ---- Arranque automático ----
    public static boolean autoStart(Context ctx) {
        return p(ctx).getBoolean("autostart", false);
    }

    public static void setAutoStart(Context ctx, boolean on) {
        p(ctx).edit().putBoolean("autostart", on).apply();
    }

    // ---- Primera vez (guía corta para usuario nuevo) ----
    public static boolean welcomed(Context ctx) {
        return p(ctx).getBoolean("welcomed", false);
    }

    public static void setWelcomed(Context ctx) {
        p(ctx).edit().putBoolean("welcomed", true).apply();
    }

    public static boolean vpnExplained(Context ctx) {
        return p(ctx).getBoolean("vpn_explained", false);
    }

    public static void setVpnExplained(Context ctx) {
        p(ctx).edit().putBoolean("vpn_explained", true).apply();
    }

    // ---- Actualización de listas ----
    public static long lastListUpdate(Context ctx) {
        return p(ctx).getLong("list_updated", 0);
    }

    public static int listDomainCount(Context ctx) {
        return p(ctx).getInt("list_count", 0);
    }

    public static long lastListAttempt(Context ctx) {
        return p(ctx).getLong("list_attempt", 0);
    }

    public static void setListAttempt(Context ctx, long when) {
        p(ctx).edit().putLong("list_attempt", when).apply();
    }

    public static void setListInfo(Context ctx, long when, int count) {
        setListInfo(ctx, when, count, fullBlockOn(ctx));
    }

    /** Guarda también el modo: comparar tamaños solo dentro del mismo
     *  modo, para que bajar a lista ligera a propósito no se rechace. */
    public static void setListInfo(Context ctx, long when, int count, boolean full) {
        p(ctx).edit().putLong("list_updated", when).putInt("list_count", count)
                .putBoolean("list_full", full).apply();
    }

    public static boolean listWasFull(Context ctx) {
        return p(ctx).getBoolean("list_full", true);
    }
}
