package com.egxgio.sinanuncios;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Widget simple: estado del bloqueador y bloqueados de hoy. Tocar abre la app. */
public class EgxWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            manager.updateAppWidget(id, buildViews(context));
        }
    }

    private static RemoteViews buildViews(Context ctx) {
        RemoteViews views = new RemoteViews(ctx.getPackageName(), R.layout.widget_egx);
        boolean on = AdBlockVpnService.running && !AdBlockVpnService.paused;
        views.setTextViewText(R.id.widget_estado,
                AdBlockVpnService.paused ? "En pausa" : (on ? "Bloqueando" : "Apagado"));
        // v3.9: solo la cifra, grande y completa (sin elipsis).
        views.setTextViewText(R.id.widget_contador,
                String.format(java.util.Locale.US, "%,d",
                        Stats.todayCount(ctx)));
        Intent open = new Intent(ctx, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, pi);
        return views;
    }

    public static void refresh(Context ctx) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(ctx);
            int[] ids = manager.getAppWidgetIds(new ComponentName(ctx, EgxWidget.class));
            for (int id : ids) manager.updateAppWidget(id, buildViews(ctx));
        } catch (Exception ignored) {}
    }
}
