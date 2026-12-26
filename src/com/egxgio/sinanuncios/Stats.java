package com.egxgio.sinanuncios;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Contadores en memoria con guardado espaciado (no escribir disco en cada bloqueo). */
public final class Stats {
    private static final String PREFS = "stats";
    private static final int MAX_LAST = 30;
    private static final long FLUSH_MS = 2000;

    private static boolean loaded = false;
    private static String day = "";
    private static int today = 0;
    private static int total = 0;
    private static String last = "";
    private static String lastDomain = "";
    private static long lastFlush = 0;
    private static boolean dirty = false;
    /** Conteo por día "yyyy-MM-dd" -> bloqueados, últimos 7 días. */
    private static final Map<String, Integer> BY_DAY = new HashMap<>();
    /** Conteo por dominio bloqueado, para el top. */
    private static final Map<String, Integer> BY_DOMAIN = new HashMap<>();

    private Stats() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String dayStr(Date d) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d);
    }

    private static synchronized void ensureLoaded(Context ctx) {
        if (loaded) return;
        SharedPreferences p = prefs(ctx);
        day = p.getString("day", "");
        today = p.getInt("today", 0);
        total = p.getInt("total", 0);
        last = p.getString("last", "");
        parseMap(p.getString("by_day", ""), BY_DAY);
        parseMap(p.getString("by_domain", ""), BY_DOMAIN);
        loaded = true;
    }

    private static void parseMap(String s, Map<String, Integer> out) {
        if (s == null || s.isEmpty()) return;
        for (String part : s.split(";")) {
            int eq = part.lastIndexOf('=');
            if (eq <= 0) continue;
            try {
                out.put(part.substring(0, eq), Integer.parseInt(part.substring(eq + 1)));
            } catch (NumberFormatException ignored) {}
        }
    }

    private static String serializeMap(Map<String, Integer> map) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    public static synchronized void recordBlocked(Context ctx, String domain) {
        if (domain == null) return;
        domain = domain.replace(';', '_').replace('=', '_').replace('\n', '_');
        ensureLoaded(ctx);
        String t = dayStr(new Date());
        if (!t.equals(day)) { day = t; today = 0; }
        today++;
        total++;
        Integer dc = BY_DAY.get(t);
        BY_DAY.put(t, dc == null ? 1 : dc + 1);
        pruneDays();
        Integer c = BY_DOMAIN.get(domain);
        BY_DOMAIN.put(domain, c == null ? 1 : c + 1);
        if (BY_DOMAIN.size() > 400) pruneDomains();
        if (!domain.equals(lastDomain)) {
            lastDomain = domain;
            String time = new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
            StringBuilder sb = new StringBuilder(time + "  " + domain);
            if (!last.isEmpty()) {
                String[] lines = last.split("\n");
                for (int i = 0; i < lines.length && i < MAX_LAST - 1; i++) {
                    sb.append('\n').append(lines[i]);
                }
            }
            last = sb.toString();
        }
        dirty = true;
        long now = System.currentTimeMillis();
        if (now - lastFlush >= FLUSH_MS) flush(ctx);
    }

    private static void pruneDays() {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -7);
        String cutoff = dayStr(cal.getTime());
        BY_DAY.keySet().removeIf(d -> d.compareTo(cutoff) <= 0);
    }

    private static void pruneDomains() {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(BY_DOMAIN.entrySet());
        list.sort((a, b) -> b.getValue() - a.getValue());
        BY_DOMAIN.clear();
        for (int i = 0; i < Math.min(100, list.size()); i++) {
            BY_DOMAIN.put(list.get(i).getKey(), list.get(i).getValue());
        }
    }

    public static synchronized void flush(Context ctx) {
        if (!loaded || !dirty) return;
        prefs(ctx).edit()
                .putString("day", day)
                .putInt("today", today)
                .putInt("total", total)
                .putString("last", last)
                .putString("by_day", serializeMap(BY_DAY))
                .putString("by_domain", serializeMap(BY_DOMAIN))
                // commit (no apply), v3.7: si HONOR mata el proceso, el
                // contador ya quedó en disco y no retrocede al abrir.
                .commit();
        dirty = false;
        lastFlush = System.currentTimeMillis();
    }

    /** Pone en cero contadores y estadísticas. No toca ajustes ni listas. */
    public static synchronized void reset(Context ctx) {
        ensureLoaded(ctx);
        day = dayStr(new Date());
        today = 0;
        total = 0;
        last = "";
        lastDomain = "";
        BY_DAY.clear();
        BY_DOMAIN.clear();
        dirty = true;
        flush(ctx);
    }

    public static synchronized int todayCount(Context ctx) {
        ensureLoaded(ctx);
        return dayStr(new Date()).equals(day) ? today : 0;
    }

    public static synchronized int weekCount(Context ctx) {
        ensureLoaded(ctx);
        pruneDays();
        int sum = 0;
        for (int v : BY_DAY.values()) sum += v;
        return sum;
    }

    public static synchronized int totalCount(Context ctx) {
        ensureLoaded(ctx);
        return total;
    }

    public static synchronized String lastBlocked(Context ctx) {
        ensureLoaded(ctx);
        return last;
    }

    /** Top dominios bloqueados, "dominio ×N" por línea. */
    public static synchronized String topBlocked(Context ctx, int max) {
        StringBuilder sb = new StringBuilder();
        for (String[] pair : topBlockedPairs(ctx, max)) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(pair[0]).append("  ×").append(pair[1]);
        }
        return sb.toString();
    }

    /** Top en pares [dominio, conteo] para filas alineadas (v3.7). */
    public static synchronized List<String[]> topBlockedPairs(Context ctx, int max) {
        ensureLoaded(ctx);
        List<Map.Entry<String, Integer>> list = new ArrayList<>(BY_DOMAIN.entrySet());
        list.sort((a, b) -> b.getValue() - a.getValue());
        List<String[]> out = new ArrayList<>();
        for (int i = 0; i < Math.min(max, list.size()); i++) {
            out.add(new String[]{list.get(i).getKey(),
                    String.valueOf(list.get(i).getValue())});
        }
        return out;
    }
}
