package com.egxgio.sinanuncios;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;

/** Enciende el bloqueador al reiniciar, si Edgar lo activó y el permiso VPN ya existe. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        if (!Prefs.autoStart(context)) return;
        // Sin permiso VPN concedido no se puede arrancar en silencio.
        if (VpnService.prepare(context) != null) return;
        Intent start = new Intent(context, AdBlockVpnService.class)
                .setAction(AdBlockVpnService.ACTION_START);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(start);
            } else {
                context.startService(start);
            }
        } catch (Exception ignored) {
            // Algunos fabricantes restringen el arranque; la app sigue usable a mano.
        }
    }
}
