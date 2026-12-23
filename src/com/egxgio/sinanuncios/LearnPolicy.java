package com.egxgio.sinanuncios;

import java.util.Locale;

/**
 * Aprendizaje local seguro (v3.4): detecta subdominios con pinta de
 * anuncio/rastreo vistos repetidos. Todo queda en el teléfono, nada se
 * manda a ningún servidor. Nunca raíces ni servicios conocidos: solo
 * subdominios obvios, y todo lo aprendido se puede borrar.
 */
final class LearnPolicy {
    private LearnPolicy() {}

    // Marcas/servicios conocidos: jamás candidatos aunque digan "metrics".
    private static final String[] KNOWN = {
            "google.", "youtube.", "whatsapp.", "instagram.", "facebook.",
            "tiktok.", "spotify.", "apple.", "icloud.", "microsoft.",
            "amazon.", "netflix.", "hicloud.", "honor.", "xiaomi.",
            "samsung.", "huawei.", "bbva.", "banamex.", "banorte.",
            "mercadolibre.", "mercadopago.", "github.", "gob.mx",
            "telcel.", "cloudflare.", "akamai", "cloudfront.", "fastly.",
            "gstatic.", "googleapis.", "ytimg.", "fbcdn.", "scdn."};

    private static final String[] STRONG = {
            "adserver", "adservice", "adservices", "popunder", "bannerads",
            "doubleclick", "adnetwork", "adtrack", "clickads", "adsystem"};
    private static final String[] WEAK = {
            "ads", "ad", "analytics", "tracking", "tracker", "telemetry",
            "metrics", "banner", "click", "cpc", "pixel", "beacon"};

    /** 0 = nada, 1 = candidato (preguntar), 2 = obvio (auto si se repite). */
    static int score(String domain) {
        if (domain == null) return 0;
        String d = domain.toLowerCase(Locale.US);
        if (d.endsWith(".")) d = d.substring(0, d.length() - 1);
        String[] labels = d.split("\\.");
        if (labels.length < 3) return 0; // nunca raíces (ejemplo.com)
        if (V3Policy.isProtectedDomain(d)) return 0;
        for (String k : KNOWN) if (d.contains(k)) return 0;
        // Solo se juzga el subdominio (etiquetas antes de la raíz aprox.)
        String sub = labels[0];
        for (String s : STRONG) if (sub.contains(s)) return 2;
        for (String w : WEAK) {
            if (sub.equals(w) || sub.startsWith(w + "-") || sub.endsWith("-" + w)
                    || sub.startsWith(w) && sub.length() <= w.length() + 2) return 1;
        }
        // "ads" pegado en cualquier etiqueta del subdominio: candidato.
        for (int i = 0; i < labels.length - 2; i++) {
            if (labels[i].contains("ads") || labels[i].contains("track")) return 1;
        }
        return 0;
    }

    /** Auto-bloqueo: patrón fuerte y visto al menos 5 veces. */
    static boolean shouldAutoBlock(String domain, int seen) {
        return score(domain) == 2 && seen >= 5;
    }

    /** Candidato para mostrar en "Descubiertos": patrón y visto 3+ veces. */
    static boolean isCandidate(String domain, int seen) {
        return score(domain) >= 1 && seen >= 3;
    }

    /** ¿Una entrada de lista externa rompería una raíz protegida?
     *  True si la entrada ES una raíz protegida o un padre de ella
     *  (bloquearla tumbaría el servicio). Subdominios de telemetría
     *  de esos servicios sí se permiten. */
    static boolean breaksProtectedRoot(String entry) {
        if (entry == null) return true;
        String e = entry.toLowerCase(Locale.US);
        for (String root : V3Policy.protectedRoots()) {
            if (root.equals(e) || root.endsWith("." + e)) return true;
        }
        return false;
    }
}
