package com.egxgio.sinanuncios;

/**
 * Tamaño de letra para cifras que deben verse COMPLETAS en una línea.
 *
 * v3.9: el autoSize de Android con ancho wrap_content no encogía la
 * cifra en el HONOR de Edgar y, con elipsis activada, mostraba
 * "15,7…" en Semana/Total. La solución es determinista: el tamaño
 * se elige por la longitud del texto ya formateado (con comas) y
 * nunca se usa elipsis en números.
 *
 * Anchos de referencia (dp): columna de estadística ≈ 96 dp libres
 * en una pantalla de 360 dp; cifra héroe ≈ 300 dp; escudo del
 * navegador 76 dp. Una cifra en negrita mide ≈ 0.58 × tamaño por
 * carácter (la coma, menos), así que estos tamaños caben con margen.
 */
public final class NumberFit {
    private NumberFit() {}

    /** Columnas Hoy/Semana/Total de Registro. */
    public static int statTextSizeSp(int textLength) {
        if (textLength <= 3) return 26;   // 301
        if (textLength <= 5) return 23;   // 9,999
        if (textLength <= 6) return 21;   // 15,764
        if (textLength <= 7) return 19;   // 100,000
        if (textLength <= 9) return 16;   // 1,000,000
        if (textLength <= 11) return 14;  // 100,000,000
        return 12;
    }

    /** Cifra grande de Inicio (ancho completo de la tarjeta). */
    public static int heroTextSizeSp(int textLength) {
        if (textLength <= 5) return 56;
        if (textLength <= 7) return 48;   // 100,000
        if (textLength <= 9) return 40;   // 1,000,000
        if (textLength <= 11) return 34;
        return 28;
    }

    /** Escudo del navegador: "🛡 1,234" en una píldora de 76 dp. */
    public static int shieldTextSizeSp(int textLength) {
        if (textLength <= 6) return 13;   // 🛡 999
        if (textLength <= 8) return 12;   // 🛡 15,764
        if (textLength <= 10) return 11;  // 🛡 100,000
        return 10;
    }
}
