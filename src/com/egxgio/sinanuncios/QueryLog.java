package com.egxgio.sinanuncios;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Registro de consultas DNS (últimas 100), guardado en el teléfono.
 * v3.7: antes vivía solo en memoria y "Actividad reciente" amanecía
 * vacía aunque hubiera cientos de bloqueos hoy (al matar el proceso
 * o instalar encima se perdía). Ahora se carga al arrancar y se
 * guarda espaciado, igual que Stats, sin escribir disco por consulta.
 */
public final class QueryLog {
    public static final class Entry {
        public final String time;
        public final String domain;
        public final boolean blocked;
        Entry(String time, String domain, boolean blocked) {
            this.time = time;
            this.domain = domain;
            this.blocked = blocked;
        }
    }

    private static final String PREFS = "querylog";
    private static final int MAX = 100;
    private static final long FLUSH_MS = 2000;
    private static final Deque<Entry> ENTRIES = new ArrayDeque<>();
    private static String lastKey = "";
    private static boolean loaded = false;
    private static boolean dirty = false;
    private static long lastFlush = 0;

    private QueryLog() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static synchronized void ensureLoaded(Context ctx) {
        if (loaded || ctx == null) return;
        for (Entry e : decode(prefs(ctx).getString("entries", ""))) {
            ENTRIES.addLast(e);
            if (ENTRIES.size() >= MAX) break;
        }
        if (!ENTRIES.isEmpty()) {
            Entry first = ENTRIES.peekFirst();
            lastKey = first.domain + "|" + first.blocked;
        }
        loaded = true;
    }

    /** Texto guardado: una línea "HH:mm:ss|1|dominio" por entrada. */
    static String encode(List<Entry> entries) {
        StringBuilder sb = new StringBuilder();
        for (Entry e : entries) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(e.time).append('|').append(e.blocked ? '1' : '0')
                    .append('|').append(e.domain);
        }
        return sb.toString();
    }

    /** Lee el texto guardado; líneas corruptas se ignoran. */
    static List<Entry> decode(String stored) {
        List<Entry> out = new ArrayList<>();
        if (stored == null || stored.isEmpty()) return out;
        for (String line : stored.split("\n")) {
            String[] parts = line.split("\\|", 3);
            if (parts.length != 3 || parts[2].trim().isEmpty()) continue;
            out.add(new Entry(parts[0].trim(), parts[2].trim(),
                    "1".equals(parts[1].trim())));
            if (out.size() >= MAX) break;
        }
        return out;
    }

    public static synchronized void record(Context ctx, String domain,
                                           boolean blocked) {
        if (domain == null) return;
        ensureLoaded(ctx);
        String key = domain + "|" + blocked;
        // Evita inundar el registro con la misma consulta repetida seguida.
        if (key.equals(lastKey) && !ENTRIES.isEmpty()) return;
        lastKey = key;
        String time = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        ENTRIES.addFirst(new Entry(time, domain, blocked));
        while (ENTRIES.size() > MAX) ENTRIES.removeLast();
        dirty = true;
        long now = System.currentTimeMillis();
        if (ctx != null && now - lastFlush >= FLUSH_MS) flush(ctx);
    }

    public static synchronized void flush(Context ctx) {
        if (ctx == null || !loaded || !dirty) return;
        // commit (no apply): si el fabricante mata el proceso justo
        // después, el registro ya quedó en disco.
        prefs(ctx).edit().putString("entries",
                encode(new ArrayList<>(ENTRIES))).commit();
        dirty = false;
        lastFlush = System.currentTimeMillis();
    }

    public static synchronized List<Entry> snapshot(Context ctx, String filter) {
        ensureLoaded(ctx);
        List<Entry> out = new ArrayList<>();
        String f = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
        for (Entry e : ENTRIES) {
            if (f.isEmpty() || e.domain.toLowerCase(Locale.ROOT).contains(f)) out.add(e);
        }
        return out;
    }

    /** Borra memoria y disco (Reiniciar contador). */
    public static synchronized void clear(Context ctx) {
        ENTRIES.clear();
        lastKey = "";
        dirty = false;
        loaded = true;
        if (ctx != null) prefs(ctx).edit().remove("entries").commit();
    }

    public static synchronized int size() {
        return ENTRIES.size();
    }
}
