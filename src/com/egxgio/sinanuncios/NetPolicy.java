package com.egxgio.sinanuncios;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Decisiones puras de conectividad (sin Android) para poder probarlas en JVM.
 * Regla central: NavBLOK nunca debe dejar al teléfono sin internet en silencio.
 */
final class NetPolicy {
    static final int DESIRED_OFF = 0;
    static final int DESIRED_ON = 1;
    static final int DESIRED_PAUSED = 2;

    private NetPolicy() {}

    /**
     * Qué hacer cuando el sistema reinicia el servicio sin acción (proceso
     * matado por el fabricante): respetar lo último que pidió el usuario.
     * Devuelve DESIRED_ON, DESIRED_PAUSED o DESIRED_OFF.
     */
    static int restoreAction(int desired, long pauseUntilMs, long nowMs) {
        if (desired == DESIRED_ON) return DESIRED_ON;
        if (desired == DESIRED_PAUSED) {
            return pauseUntilMs > nowMs ? DESIRED_PAUSED : DESIRED_ON;
        }
        return DESIRED_OFF;
    }

    /** Reconstruir el túnel solo si hay cambio real de red con el filtro activo. */
    static boolean shouldRebuildTunnel(boolean active, long oldNetwork, long newNetwork) {
        return active && newNetwork != 0 && oldNetwork != 0 && oldNetwork != newNetwork;
    }

    /**
     * Orden de servidores DNS a intentar: primero los elegidos por el
     * usuario y, si todos fallan, respaldos conocidos. Así un DNS caído
     * no deja al teléfono sin resolver nombres.
     */
    static List<String> upstreamOrder(String[] chosen, String[] fallbacks) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (chosen != null) {
            for (String s : chosen) if (s != null && !s.isEmpty()) out.add(s);
        }
        if (fallbacks != null) {
            for (String s : fallbacks) if (s != null && !s.isEmpty()) out.add(s);
        }
        return new ArrayList<>(out);
    }

    /**
     * ¿Avisar por DNS privado? Solo el modo estricto (servidor/hostname
     * especificado) se salta el filtro: Android manda las consultas cifradas
     * a ese servidor en vez de al DNS de la VPN local. En Automático
     * (opportunistic) isPrivateDnsActive() puede ser true, pero Android
     * intenta DoT contra el DNS de la propia VPN y si no responde cae a
     * DNS normal dentro del túnel, así que el bloqueo sigue funcionando
     * y NO se debe avisar. Desactivado tampoco avisa.
     * mode: valor de Settings.Global "private_dns_mode"
     * ("off"/"opportunistic"/"hostname", puede ser null en Android viejo).
     * serverName: LinkProperties.getPrivateDnsServerName() (no nulo = estricto).
     */
    static boolean shouldWarnPrivateDns(String mode, String serverName) {
        if (mode != null) {
            String m = mode.trim().toLowerCase(java.util.Locale.US);
            if (m.equals("hostname")) return true;
            if (m.equals("opportunistic") || m.equals("off")) return false;
        }
        return serverName != null && !serverName.trim().isEmpty();
    }

    // ---------- Anti-salto DoH (Chrome DNS seguro) ----------
    // Chrome/Brave con "DNS seguro" en automático pueden resolver por
    // DNS-over-HTTPS contra estos nombres y saltarse el filtro local
    // (la prueba de Edgar salió 6% en Chrome). Bloquear SOLO el nombre
    // del endpoint DoH hace que el navegador caiga al DNS del sistema,
    // que sí pasa por NavBLOK. No se bloquean los servicios raíz:
    // google.com, cloudflare.com, quad9.net u opendns.com siguen vivos.
    static final String[] DOH_DOMAINS = {
            "dns.google",
            "cloudflare-dns.com",
            "dns.quad9.net",
            "doh.opendns.com",
            "dns.nextdns.io",
            "doh.cleanbrowsing.org",
            "dns.adguard-dns.com",
            "doh.mullvad.net",
            "dns.controld.com",
            "doh.dns.sb",
            "dns.alidns.com",
            "doh.pub",
            "one.one.one.one"};

    static boolean isDohDomain(String domain) {
        if (domain == null) return false;
        String d = domain.trim().toLowerCase(java.util.Locale.US);
        if (d.endsWith(".")) d = d.substring(0, d.length() - 1);
        for (String doh : DOH_DOMAINS) {
            if (d.equals(doh) || d.endsWith("." + doh)) return true;
        }
        return false;
    }

    /** Anti-salto activo y sin lista blanca del usuario = bloquear DoH. */
    static boolean shouldBlockDohBypass(boolean enabled, String domain,
                                        boolean userWhitelisted) {
        return enabled && !userWhitelisted && isDohDomain(domain);
    }

    // ---------- Navegador integrado (gratuito, sin pagos) ----------

    /**
     * Convierte lo que escribe el usuario en una URL: si parece dirección
     * (sin espacios y con punto) se abre como sitio con https; si no, se
     * busca. Devuelve null si no escribió nada.
     */
    static String normalizeBrowserInput(String raw) {
        return normalizeBrowserInput(raw, 0);
    }

    /** Buscadores: 0 DuckDuckGo, 1 Google, 2 Bing. Otro valor = DuckDuckGo. */
    static int clampSearchEngine(int index) {
        return (index >= 0 && index <= 2) ? index : 0;
    }

    static String searchUrl(int engineIndex, String query) {
        String base;
        switch (clampSearchEngine(engineIndex)) {
            case 1: base = "https://www.google.com/search?q="; break;
            case 2: base = "https://www.bing.com/search?q="; break;
            default: base = "https://duckduckgo.com/?q="; break;
        }
        try {
            return base + java.net.URLEncoder.encode(
                    query == null ? "" : query.trim(), "UTF-8");
        } catch (Exception e) {
            return base;
        }
    }

    static String normalizeBrowserInput(String raw, int engineIndex) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.isEmpty()) return null;
        String lower = s.toLowerCase(java.util.Locale.US);
        if (lower.startsWith("http://") || lower.startsWith("https://")) return s;
        boolean looksLikeHost = !s.contains(" ") && s.contains(".")
                && !s.startsWith(".") && !s.endsWith(".");
        if (looksLikeHost) return "https://" + s;
        return searchUrl(engineIndex, s);
    }

    // ---- Modo privado del navegador ----
    // En privado no se guarda nada: sin caché en disco ni almacenamiento
    // web, y al salir se borran cookies, historial, caché y formularios.
    static boolean browserSavesData(boolean privateMode) {
        return !privateMode;
    }

    static boolean clearBrowserDataOnExit(boolean privateMode) {
        return privateMode;
    }

    /** Host de una URL en minúsculas, o null si no es http/https. */
    static String browserHost(String url) {
        if (url == null) return null;
        try {
            java.net.URI uri = new java.net.URI(url.trim());
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("http")
                    || scheme.equalsIgnoreCase("https"))) return null;
            String host = uri.getHost();
            return host == null ? null : host.toLowerCase(java.util.Locale.US);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Decisión de bloqueo dentro del navegador: se bloquean subrecursos
     * (anuncios/rastreo) cuyo dominio está en la lista, pero nunca la
     * página principal que el usuario pidió abrir ni esquemas internos
     * (data:, blob:, about:), para no romper la navegación.
     */
    static boolean shouldBlockBrowserRequest(String url, boolean isMainFrame,
                                             boolean hostInBlocklist) {
        if (isMainFrame || !hostInBlocklist) return false;
        return browserHost(url) != null;
    }

    // ---------- Descargas: solo archivo directo y público ----------

    static final int DOWNLOAD_DIRECT = 0;   // mp4/webm directo: se descarga
    static final int DOWNLOAD_SOCIAL = 1;   // red social sin archivo directo
    static final int DOWNLOAD_INVALID = 2;  // no es enlace válido de video

    /**
     * Qué hacer con un enlace pegado en Descargar. Solo se descarga cuando
     * la URL apunta directo a un archivo mp4/webm público. Enlaces de
     * Instagram/TikTok/Facebook/X sin archivo directo NO se raspan ni se
     * saltan protecciones: se le avisa al usuario en simple.
     */
    static int downloadDecision(String url) {
        if (directVideoFileName(url) != null) return DOWNLOAD_DIRECT;
        String host = browserHost(url);
        if (host == null) return DOWNLOAD_INVALID;
        String[] social = {"instagram.com", "tiktok.com", "facebook.com",
                "fb.watch", "twitter.com", "x.com", "youtube.com", "youtu.be"};
        for (String domain : social) {
            if (host.equals(domain) || host.endsWith("." + domain)) {
                return DOWNLOAD_SOCIAL;
            }
        }
        return DOWNLOAD_INVALID;
    }

    /**
     * Nombre limpio para guardar un video directo, o null si la URL no es
     * http/https con ruta terminada en .mp4 o .webm. Sin rutas, sin
     * caracteres raros, con la extensión correcta.
     */
    static String directVideoFileName(String url) {
        if (url == null || browserHost(url) == null) return null;
        String path;
        try {
            path = new java.net.URI(url.trim()).getPath();
        } catch (Exception e) {
            return null;
        }
        if (path == null) return null;
        String lower = path.toLowerCase(java.util.Locale.US);
        String ext = lower.endsWith(".mp4") ? ".mp4"
                : (lower.endsWith(".webm") ? ".webm" : null);
        if (ext == null) return null;
        String name = path.substring(path.lastIndexOf('/') + 1,
                path.length() - ext.length());
        try {
            name = java.net.URLDecoder.decode(name, "UTF-8");
        } catch (Exception ignored) {}
        name = name.replaceAll("[^A-Za-z0-9._-]", "-")
                .replaceAll("-+", "-")
                .replaceAll("^[-.]+|[-.]+$", "");
        if (name.isEmpty()) name = "navblok-video";
        if (name.length() > 60) name = name.substring(0, 60);
        return name + ext;
    }

    /**
     * Primera URL http/https dentro de un texto compartido desde otra app
     * (suele venir con título y hashtags alrededor). Limpia puntuación
     * final típica. Devuelve null si no hay enlace.
     */
    static String extractFirstUrl(String text) {
        if (text == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("https?://[^\\s<>\"']+", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(text);
        if (!m.find()) return null;
        String url = m.group();
        while (!url.isEmpty() && ".,;:!?)]}\u00bb".indexOf(url.charAt(url.length() - 1)) >= 0) {
            url = url.substring(0, url.length() - 1);
        }
        return url.isEmpty() ? null : url;
    }

    /** Respuesta de error DNS (SERVFAIL=2) en vez de dejar la consulta colgada. */
    static byte[] buildErrorResponse(byte[] query, int rcode) {
        if (query == null || query.length < 12) return new byte[0];
        int pos = 12;
        while (pos < query.length && query[pos] != 0) {
            int step = (query[pos] & 0xFF) + 1;
            if (step > 64 || pos + step > query.length) break;
            pos += step;
        }
        int questionEnd = Math.min(query.length, pos + 1 + 4);
        byte[] resp = new byte[questionEnd];
        System.arraycopy(query, 0, resp, 0, questionEnd);
        resp[2] = (byte) 0x81;                       // respuesta + recursión deseada
        resp[3] = (byte) (0x80 | (rcode & 0x0F));    // recursión disponible + rcode
        resp[4] = 0; resp[5] = 1;                    // QDCOUNT = 1
        resp[6] = 0; resp[7] = 0;                    // ANCOUNT = 0
        resp[8] = 0; resp[9] = 0;                    // NSCOUNT = 0
        resp[10] = 0; resp[11] = 0;                  // ARCOUNT = 0
        return resp;
    }
}
