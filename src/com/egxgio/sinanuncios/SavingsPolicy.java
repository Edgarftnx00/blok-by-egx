package com.egxgio.sinanuncios;

import java.util.Locale;

/**
 * Estimación honesta de datos y tiempo ahorrados (v4.0).
 *
 * No se mide el tamaño real de cada anuncio (eso exigiría bajarlo,
 * justo lo que se evita). Se estima con valores conservadores por
 * petición bloqueada y la interfaz lo marca siempre como estimado:
 * 30 KB y 0.25 s por anuncio/rastreador bloqueado. Clase pura para
 * probarla en JVM.
 */
final class SavingsPolicy {
    static final long BYTES_PER_BLOCK = 30L * 1024L;
    static final double SECONDS_PER_BLOCK = 0.25;

    private SavingsPolicy() {}

    static long estimatedBytes(long blocked) {
        if (blocked <= 0) return 0;
        return blocked * BYTES_PER_BLOCK;
    }

    static long estimatedSeconds(long blocked) {
        if (blocked <= 0) return 0;
        return Math.round(blocked * SECONDS_PER_BLOCK);
    }

    /** "0 MB", "12 MB", "473 MB", "1.4 GB" (una decimal solo en GB). */
    static String formatData(long blocked) {
        long bytes = estimatedBytes(blocked);
        double mb = bytes / (1024.0 * 1024.0);
        if (mb < 1024.0) {
            return String.format(Locale.US, "%,d MB", Math.round(mb));
        }
        return String.format(Locale.US, "%.1f GB", mb / 1024.0);
    }

    /** "0 min", "8 min", "1 h 5 min", "2 h". */
    static String formatTime(long blocked) {
        long minutes = Math.round(estimatedSeconds(blocked) / 60.0);
        if (minutes < 60) return minutes + " min";
        long hours = minutes / 60;
        long rest = minutes % 60;
        return rest == 0 ? hours + " h" : hours + " h " + rest + " min";
    }
}
