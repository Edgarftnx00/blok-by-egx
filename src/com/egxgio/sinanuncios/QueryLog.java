package com.egxgio.sinanuncios;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/** Registro en vivo de consultas DNS (en memoria, últimas 100). */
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

    private static final int MAX = 100;
    private static final Deque<Entry> ENTRIES = new ArrayDeque<>();
    private static String lastKey = "";

    private QueryLog() {}

    public static synchronized void record(String domain, boolean blocked) {
        if (domain == null) return;
        String key = domain + "|" + blocked;
        // Evita inundar el registro con la misma consulta repetida seguida.
        if (key.equals(lastKey) && !ENTRIES.isEmpty()) return;
        lastKey = key;
        String time = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        ENTRIES.addFirst(new Entry(time, domain, blocked));
        while (ENTRIES.size() > MAX) ENTRIES.removeLast();
    }

    public static synchronized List<Entry> snapshot(String filter) {
        List<Entry> out = new ArrayList<>();
        String f = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
        for (Entry e : ENTRIES) {
            if (f.isEmpty() || e.domain.toLowerCase(Locale.ROOT).contains(f)) out.add(e);
        }
        return out;
    }

    public static synchronized void clear() {
        ENTRIES.clear();
        lastKey = "";
    }

    public static synchronized int size() {
        return ENTRIES.size();
    }
}
