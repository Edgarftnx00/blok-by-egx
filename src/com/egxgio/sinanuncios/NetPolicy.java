package com.egxgio.sinanuncios;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Decisiones puras de conectividad (sin Android) para poder probarlas en JVM.
 * Regla central: BLOK nunca debe dejar al teléfono sin internet en silencio.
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
