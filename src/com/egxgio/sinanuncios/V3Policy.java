package com.egxgio.sinanuncios;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Decisiones puras de v3.0 (sin Android) para probarlas en JVM. */
final class V3Policy {
    private V3Policy() {}

    // ---------- Actualización desde GitHub ----------
    static int[] parseVersion(String v) {
        if (v == null) return new int[0];
        String s = v.trim().toLowerCase(Locale.US);
        if (s.startsWith("v")) s = s.substring(1);
        int cut = s.length();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!(Character.isDigit(c) || c == '.')) { cut = i; break; }
        }
        s = s.substring(0, cut);
        if (s.isEmpty()) return new int[0];
        String[] parts = s.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try { out[i] = Integer.parseInt(parts[i]); }
            catch (Exception e) { return new int[0]; }
        }
        return out;
    }

    /** >0 si a es más nueva que b, 0 iguales, <0 si a es más vieja. */
    static int compareVersions(String a, String b) {
        int[] x = parseVersion(a), y = parseVersion(b);
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            int xi = i < x.length ? x[i] : 0;
            int yi = i < y.length ? y[i] : 0;
            if (xi != yi) return xi > yi ? 1 : -1;
        }
        return 0;
    }

    static boolean isNewer(String latest, String current) {
        return parseVersion(latest).length > 0
                && compareVersions(latest, current) > 0;
    }

    /** tag_name del JSON de GitHub Releases, o null. */
    static String releaseTag(String json) {
        if (json == null) return null;
        Matcher m = Pattern.compile("\"tag_name\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        return m.find() ? m.group(1) : null;
    }

    /** Primera URL de descarga de un .apk en el JSON del release, o null. */
    static String releaseApkUrl(String json) {
        if (json == null) return null;
        Matcher m = Pattern.compile(
                "\"browser_download_url\"\\s*:\\s*\"([^\"]+\\.apk)\"",
                Pattern.CASE_INSENSITIVE).matcher(json);
        while (m.find()) {
            String url = m.group(1).replace("\\/", "/");
            if (url.startsWith("https://github.com/")) return url;
        }
        return null;
    }

    /** Estado UI: 0 sin novedad, 1 descargar APK, 2 abrir release. */
    static int updateUiState(String latest, String current, String apkUrl) {
        if (!isNewer(latest, current)) return 0;
        return apkUrl != null && apkUrl.startsWith("https://github.com/")
                && apkUrl.toLowerCase(Locale.US).endsWith(".apk") ? 1 : 2;
    }

    /** URL pública del release, solo con tag de versión válido. */
    static String releasePageUrl(String tag) {
        if (parseVersion(tag).length == 0) return null;
        String t = tag.trim().toLowerCase(Locale.US);
        if (!t.startsWith("v")) t = "v" + t;
        return "https://github.com/Edgarftnx00/navblok/releases/tag/" + t;
    }

    /** Porcentaje de descarga 0-100, -1 si no se sabe el tamaño. */
    static int downloadPercent(long done, long total) {
        if (total <= 0) return -1;
        if (done <= 0) return 0;
        return (int) Math.min(100, done * 100 / total);
    }

    /** Revisar actualizaciones como máximo una vez al día en automático. */
    static boolean updateCheckDue(long lastCheckMs, long nowMs) {
        return lastCheckMs <= 0 || nowMs - lastCheckMs >= 24L * 60 * 60 * 1000;
    }

    // ---------- DNS cifrado (DoH) ----------
    /** Endpoint DoH según el servidor elegido; null si índice raro. */
    static String dohUrl(int dnsIndex) {
        switch (dnsIndex) {
            case 0: return "https://1.1.1.1/dns-query";
            case 1: return "https://8.8.8.8/dns-query";
            case 2: return "https://9.9.9.9/dns-query";
            default: return null;
        }
    }

    /** Respuesta DoH válida solo si es DNS, trae el mismo ID y es respuesta. */
    static boolean validDnsResponse(byte[] resp, int wantId) {
        if (resp == null || resp.length < 12) return false;
        if (wantId >= 0 && (((resp[0] & 0xFF) << 8) | (resp[1] & 0xFF)) != wantId) {
            return false;
        }
        return (resp[2] & 0x80) != 0;
    }

    // ---------- Anti-phishing / anti-minería ----------
    // Raíces que jamás se bloquean aunque una lista externa las traiga:
    // bancos, redes, correo, gobierno y servicios que Edgar usa.
    private static final String[] PROTECTED = {
            "google.com", "youtube.com", "whatsapp.com", "whatsapp.net",
            "instagram.com", "facebook.com", "fbcdn.net", "tiktok.com",
            "bbva.mx", "banamex.com", "banorte.com", "santander.com.mx",
            "hsbc.com.mx", "scotiabank.com.mx", "mercadolibre.com.mx",
            "mercadopago.com.mx", "github.com", "microsoft.com", "apple.com",
            "amazon.com", "amazon.com.mx", "paypal.com", "netflix.com",
            "spotify.com", "x.com", "twitter.com", "telegram.org",
            "gob.mx", "unam.mx", "live.com", "outlook.com", "yahoo.com",
            "wikipedia.org", "duckduckgo.com", "bing.com", "cloudflare.com",
            "temu.com", "coppel.com", "walmart.com.mx", "telcel.com",
            "steampowered.com", "epicgames.com", "roblox.com", "honor.com",
            "scdn.co", "ytimg.com", "gstatic.com", "googleapis.com",
            "nu.com.mx", "citibanamex.com", "banxico.org.mx", "sat.gob.mx",
            // v3.7: CDN/servicios reales que faltaban.
            // v3.8: Draftea abre (Edgar pidió quitar SUS ANUNCIOS, no
            // tumbarla): el núcleo sigue protegido contra la lista de
            // casinos, pero sus subdominios de anuncios/rastreo caen
            // por isDrafteaAdDomain() antes que este candado.
            "googlevideo.com", "cdninstagram.com", "google.com.mx",
            "bbva.com", "banorte.com.mx",
            "draftea.mx", "draftea.com", "draftea.me"};

    static String[] protectedRoots() { return PROTECTED.clone(); }

    // v3.8: subdominios de anuncios/rastreo de Draftea. El núcleo
    // (draftea.mx, www., api., app.) abre; estos caen igual que
    // cualquier dominio de anuncios. Los anuncios de terceros que
    // use (AppLovin, DoubleClick, Unity Ads, etc.) ya caen por la
    // lista principal. Anuncios propios servidos desde el dominio
    // principal no se pueden quitar por DNS sin tumbar la app.
    private static final String[] DRAFTEA_ROOTS = {
            "draftea.mx", "draftea.com", "draftea.me"};
    private static final String[] AD_LABELS = {
            "ads", "ad", "adserver", "adservice", "tracking", "track",
            "analytics", "metrics", "banner", "banners", "marketing",
            "promo-ads", "adtech"};

    static boolean isDrafteaAdDomain(String domain) {
        if (domain == null) return false;
        String d = domain.toLowerCase(Locale.US);
        if (d.endsWith(".")) d = d.substring(0, d.length() - 1);
        for (String root : DRAFTEA_ROOTS) {
            if (!d.endsWith("." + root)) continue;
            String sub = d.substring(0, d.length() - root.length() - 1);
            for (String label : sub.split("\\.")) {
                for (String ad : AD_LABELS) {
                    if (label.equals(ad) || label.startsWith(ad + "-")
                            || label.endsWith("-" + ad)) return true;
                }
            }
        }
        return false;
    }

    static boolean isProtectedDomain(String domain) {
        if (domain == null) return false;
        String d = domain.toLowerCase(Locale.US);
        if (d.endsWith(".")) d = d.substring(0, d.length() - 1);
        for (String root : PROTECTED) {
            if (d.equals(root) || d.endsWith("." + root)) return true;
        }
        return false;
    }

    /**
     * ¿Bloquear por seguridad? Solo con el interruptor encendido, dominio
     * en la lista de seguridad y nunca una raíz protegida. La lista blanca
     * del usuario se revisa antes en BlockList.
     */
    static boolean shouldBlockSecurity(boolean enabled, String domain,
                                       boolean inSecurityList) {
        return enabled && inSecurityList && !isProtectedDomain(domain);
    }

    // ---------- Favoritos e historial ----------
    // Formato guardado: una línea por entrada "titulo\turl", reciente primero.
    static String cleanField(String s, int max) {
        if (s == null) return "";
        String out = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
        return out.length() > max ? out.substring(0, max) : out;
    }

    static boolean isSavableUrl(String url) {
        return NetPolicy.browserHost(url) != null;
    }

    /** Agrega al frente sin duplicar URL; recorta al máximo. Devuelve texto guardado. */
    static String addEntry(String stored, String title, String url, int max) {
        if (!isSavableUrl(url)) return stored == null ? "" : stored;
        String cleanUrl = cleanField(url, 500);
        String cleanTitle = cleanField(
                title == null || title.trim().isEmpty()
                        ? NetPolicy.browserHost(url) : title, 80);
        List<String> lines = new ArrayList<>();
        lines.add(cleanTitle + "\t" + cleanUrl);
        for (String[] e : parseEntries(stored)) {
            if (!e[1].equals(cleanUrl) && lines.size() < max) {
                lines.add(e[0] + "\t" + e[1]);
            }
        }
        return join(lines);
    }

    static String removeEntry(String stored, String url) {
        List<String> lines = new ArrayList<>();
        for (String[] e : parseEntries(stored)) {
            if (!e[1].equals(url)) lines.add(e[0] + "\t" + e[1]);
        }
        return join(lines);
    }

    /** Entradas [titulo,url] válidas; líneas corruptas se ignoran. */
    static List<String[]> parseEntries(String stored) {
        List<String[]> out = new ArrayList<>();
        if (stored == null || stored.isEmpty()) return out;
        for (String line : stored.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab <= 0 || tab >= line.length() - 1) continue;
            String title = line.substring(0, tab).trim();
            String url = line.substring(tab + 1).trim();
            if (isSavableUrl(url)) out.add(new String[]{title, url});
        }
        return out;
    }

    private static String join(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(l);
        }
        return sb.toString();
    }

    /** En modo privado no se guarda historial ni favoritos nuevos. */
    static boolean shouldRecordHistory(boolean privateMode, String url) {
        return !privateMode && isSavableUrl(url);
    }
}
