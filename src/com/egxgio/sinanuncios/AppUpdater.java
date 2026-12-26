package com.egxgio.sinanuncios;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Revisa si hay una versión nueva de NavBLOK en GitHub Releases
 * (Edgarftnx00/navblok, API pública, sin cuenta). Nunca instala solo:
 * avisa y el usuario decide descargar e instalar.
 */
public final class AppUpdater {
    static final String CURRENT_VERSION = "4.0";
    private static final String API_URL =
            "https://api.github.com/repos/Edgarftnx00/navblok/releases/latest";
    private static final AtomicBoolean BUSY = new AtomicBoolean(false);

    public interface Callback {
        /** latestTag/apkUrl nulos si no hay novedad o falló la revisión. */
        void done(boolean checked, String latestTag, String apkUrl);
    }

    private AppUpdater() {}

    /** Versión real instalada (versionName), nunca una constante vieja. */
    public static String currentVersion(Context ctx) {
        try {
            String v = ctx.getPackageManager()
                    .getPackageInfo(ctx.getPackageName(), 0).versionName;
            if (v != null && !v.trim().isEmpty()) return v.trim();
        } catch (Exception ignored) {}
        return CURRENT_VERSION;
    }

    /** Revisión en segundo plano; callback en hilo de trabajo. */
    public static void checkAsync(final Context ctx, final Callback cb) {
        if (!BUSY.compareAndSet(false, true)) {
            if (cb != null) cb.done(false, null, null);
            return;
        }
        final Context app = ctx.getApplicationContext();
        Thread t = new Thread(() -> {
            String tag = null, apk = null;
            boolean checked = false;
            try {
                String json = fetch(API_URL);
                tag = V3Policy.releaseTag(json);
                apk = V3Policy.releaseApkUrl(json);
                checked = tag != null;
                if (checked) {
                    Prefs.setUpdateInfo(app, System.currentTimeMillis(),
                            tag, apk == null ? "" : apk);
                }
            } catch (Exception ignored) {
                // Sin red o GitHub caído: se avisa simple, nada se rompe.
            } finally {
                BUSY.set(false);
            }
            if (cb != null) cb.done(checked, tag, apk);
        }, "navblok-update-check");
        t.setDaemon(true);
        t.start();
    }

    private static String fetch(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("User-Agent", "NavBLOK/4.0 (Android)");
        if (conn.getResponseCode() != 200) {
            throw new Exception("HTTP " + conn.getResponseCode());
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(
                conn.getInputStream(), StandardCharsets.UTF_8))) {
            char[] buf = new char[8192];
            int n;
            while ((n = br.read(buf)) > 0) {
                sb.append(buf, 0, n);
                if (sb.length() > 512 * 1024) break;
            }
        }
        return sb.toString();
    }
}
