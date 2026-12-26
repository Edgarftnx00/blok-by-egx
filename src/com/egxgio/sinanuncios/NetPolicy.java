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

    // ---------- Anti-salto DoH de navegadores ----------
    // Un navegador con "DNS seguro" en automático puede resolver por
    // DNS-over-HTTPS contra estos nombres y saltarse el filtro local.
    // Bloquear SOLO el nombre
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

    // Anti-salto v2 por IP: un navegador puede llegar al DoH por IP en
    // caché sin preguntar el nombre. Solo IPs públicas y estables de
    // servicios DNS conocidos; el túnel rutea únicamente estas /32 y
    // /128 y corta TCP/UDP 443 hacia ellas. Nunca tráfico general y
    // nunca el DNS 53 protegido que usa NavBLOK para reenviar.
    static final String[] DOH_IPS_V4 = {
            "8.8.8.8", "8.8.4.4",                 // Google
            "1.1.1.1", "1.0.0.1",                 // Cloudflare
            "9.9.9.9", "149.112.112.112", "9.9.9.10", // Quad9
            "208.67.222.222", "208.67.220.220",   // OpenDNS
            "45.90.28.0", "45.90.30.0",           // NextDNS anycast
            "94.140.14.14", "94.140.15.15",       // AdGuard
            "185.228.168.9", "185.228.169.9",     // CleanBrowsing
            "194.242.2.2",                        // Mullvad
            "76.76.2.0", "76.76.10.0",            // Control D
            "223.5.5.5", "223.6.6.6",             // AliDNS
            "185.222.222.222", "45.11.45.11",     // DNS.SB
            "1.12.12.12", "120.53.53.53"};        // Tencent
    static final String[] DOH_IPS_V6 = {
            "2001:4860:4860::8888", "2001:4860:4860::8844",
            "2606:4700:4700::1111", "2606:4700:4700::1001",
            "2620:fe::fe", "2620:fe::9",
            "2620:119:35::35", "2620:119:53::53",
            "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff"};

    static boolean isDohIp(String ip) {
        if (ip == null) return false;
        String v = ip.trim().toLowerCase(java.util.Locale.US);
        for (String x : DOH_IPS_V4) if (x.equals(v)) return true;
        for (String x : DOH_IPS_V6) if (expandV6(x).equals(expandV6(v))) return true;
        return false;
    }

    static String expandV6(String ip) {
        if (ip == null || !ip.contains(":")) return ip == null ? "" : ip;
        String[] halves = ip.split("::", -1);
        java.util.List<String> groups = new java.util.ArrayList<>();
        if (halves.length == 2) {
            String[] left = halves[0].isEmpty() ? new String[0] : halves[0].split(":");
            String[] right = halves[1].isEmpty() ? new String[0] : halves[1].split(":");
            for (String g : left) groups.add(g);
            for (int i = groups.size() + right.length; i < 8; i++) groups.add("0");
            for (String g : right) groups.add(g);
        } else {
            for (String g : ip.split(":")) groups.add(g);
        }
        StringBuilder out = new StringBuilder();
        for (String g : groups) {
            if (out.length() > 0) out.append(':');
            try { out.append(Integer.toHexString(Integer.parseInt(g, 16))); }
            catch (Exception e) { out.append(g); }
        }
        return out.toString();
    }

    /** RST solo: DNS-TCP 53 a DNS conocido, o HTTPS 443 a IP DoH con anti-salto. */
    static boolean shouldRstTcp(String dstIp, int dstPort, boolean antiBypass) {
        // DNS falso de NavBLOK: cualquier TCP (53/853) se rechaza rápido
        // para que el sistema caiga a DNS normal en el túnel, sin colgar.
        if ("10.0.0.1".equals(dstIp) || "fd00::1".equalsIgnoreCase(dstIp)) return true;
        if (dstPort == 53 || dstPort == 853) return isDohIp(dstIp);
        return antiBypass && dstPort == 443 && isDohIp(dstIp);
    }

    // Salud DNS por TIEMPO sostenido sin un solo éxito (v3.7): antes
    // bastaban 15 consultas fallidas en ráfaga (segundos con señal
    // débil) para reconstruir y luego apagar el bloqueador solo, y ya
    // no volvía. Ahora: reconstruir a los 30 s seguidos sin éxito y
    // apagar limpio (fail-open) recién a los 60 s seguidos. Un solo
    // éxito reinicia la cuenta; sin red real nunca se apaga por esto,
    // porque al volver la red el filtro sigue vivo.
    static final long DNS_REBUILD_AFTER_MS = 30000;
    static final long DNS_FAILOPEN_AFTER_MS = 60000;

    /** 0 = seguir, 1 = reconstruir túnel, 2 = apagar limpio (fail-open). */
    static int dnsHealthAction(long failureSinceMs, long nowMs,
                               boolean alreadyRebuilt, boolean hasNetwork) {
        if (!hasNetwork || failureSinceMs <= 0) return 0;
        long sustained = nowMs - failureSinceMs;
        if (sustained >= DNS_FAILOPEN_AFTER_MS) return 2;
        if (sustained >= DNS_REBUILD_AFTER_MS && !alreadyRebuilt) return 1;
        return 0;
    }

    /** Descartar QUIC/DoH UDP 443 solo hacia IP DoH conocida. */
    static boolean shouldDropUdp443(String dstIp, int dstPort, boolean antiBypass) {
        return antiBypass && dstPort == 443 && isDohIp(dstIp);
    }

    /** La lista activa nunca debe quedar por debajo de la embebida buena. */
    static boolean updatedListUsable(int updatedSize, int embeddedSize) {
        return updatedSize >= 50000 && updatedSize >= embeddedSize / 2;
    }

    /**
     * ¿Aceptar la lista recién descargada? (v3.7) Una actualización
     * parcial con mala red no debe encoger la lista buena: en modo
     * completo se exigen al menos 2 de las 3 fuentes principales y,
     * si la anterior era del mismo modo, la nueva no puede bajar del
     * 90% de la anterior. previousComparableSize = 0 si no hay anterior
     * comparable (primera vez o cambio de modo a propósito).
     */
    static boolean shouldAcceptUpdatedList(boolean full, int newSize,
                                           int previousComparableSize,
                                           int mainSourcesOk,
                                           int mainSourcesTotal) {
        if (newSize < 50000) return false;
        if (full && mainSourcesTotal > 0
                && mainSourcesOk < Math.min(2, mainSourcesTotal)) return false;
        if (previousComparableSize > 0
                && newSize < previousComparableSize * 9L / 10L) return false;
        return true;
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
     * (anuncios/rastreo) cuyo dominio está en la lista, pero no la
     * página principal que el usuario pidió abrir (salvo casinos
     * conocidos, v3.7) ni esquemas internos
     * (data:, blob:, about:), para no romper la navegación.
     */
    static boolean shouldBlockBrowserRequest(String url, boolean isMainFrame,
                                             boolean hostInBlocklist) {
        return shouldBlockBrowserRequest(url, isMainFrame, hostInBlocklist,
                false, false);
    }

    /**
     * v3.7: en pausa el navegador tampoco bloquea (la pausa es para
     * que el sitio roto cargue). La página principal solo se bloquea
     * si es un casino/apuestas conocido; cualquier otro sitio que el
     * usuario pidió abrir carga, y solo caen sus anuncios/rastreo.
     */
    static boolean shouldBlockBrowserRequest(String url, boolean isMainFrame,
                                             boolean hostInBlocklist,
                                             boolean paused, boolean casinoHost) {
        return shouldBlockBrowserRequest(url, isMainFrame, hostInBlocklist,
                paused, casinoHost, false);
    }

    /**
     * v4.0: un sitio que el usuario bloqueó tocando el Registro
     * también se bloquea como página principal en el navegador,
     * igual que un casino conocido. En pausa nada se bloquea.
     */
    static boolean shouldBlockBrowserRequest(String url, boolean isMainFrame,
                                             boolean hostInBlocklist,
                                             boolean paused, boolean casinoHost,
                                             boolean userBlockedHost) {
        if (paused || browserHost(url) == null) return false;
        if (isMainFrame) return casinoHost || userBlockedHost;
        return hostInBlocklist;
    }

    // ---------- Pausa desde la notificación (v4.0) ----------

    /** Botón de la notificación permanente según el estado. */
    static String notificationPauseLabel(boolean paused) {
        return paused ? "Reanudar" : "Pausar 5 min";
    }

    /** Acción que dispara ese botón. */
    static String notificationPauseAction(boolean paused) {
        return paused ? "com.egxgio.sinanuncios.RESUME"
                : "com.egxgio.sinanuncios.PAUSE";
    }

    /** Minutos que faltan de pausa, redondeado hacia arriba (mínimo 1). */
    static int pauseRemainingMinutes(long pauseUntilMs, long nowMs) {
        long left = pauseUntilMs - nowMs;
        if (left <= 0) return 0;
        return (int) Math.max(1, (left + 59999) / 60000);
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
