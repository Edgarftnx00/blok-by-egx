package com.egxgio.sinanuncios;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.Uri;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int REQ_VPN = 100;
    private static final int REQ_NOTIF = 101;

    private static final int GOLD = Color.parseColor("#D4AF37");
    private static final int DARK_CARD = Color.parseColor("#161616");
    private static final int GRAY_TEXT = Color.parseColor("#BDBDBD");
    private static final int GREEN = Color.parseColor("#4CAF50");
    private static final int RED = Color.parseColor("#E53935");

    private Button toggleButton;
    private Button pauseButton;
    private TextView statusText;
    private TextView todayText;
    private TextView totalText;
    private TextView warnText;
    private Button warnButton;
    private TextView batteryHint;
    private Button batteryButton;

    private LinearLayout homeSection;
    private LinearLayout logSection;
    private LinearLayout settingsSection;
    private Button tabHome;
    private Button tabLog;
    private Button tabSettings;
    private int currentTab = 0;

    private TextView weekText;
    private TextView topText;
    private TextView logText;
    private EditText logSearch;

    private TextView listInfoText;
    private Button updateButton;
    private LinearLayout whitelistBox;
    private EditText whitelistInput;
    private LinearLayout dnsBox;
    private Switch autoStartSwitch;
    private LinearLayout appsBox;
    private boolean appsLoaded = false;

    private String lastUiState = "";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresher = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        BlockList.get().load(this);
        setContentView(buildUi());
        UpdateJobService.schedule(this);
        if (!Prefs.welcomed(this)) showWelcome();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        lastUiState = "";
        handler.post(refresher);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresher);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, float sizeSp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(DARK_CARD);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), Color.parseColor("#333333"));
        c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        c.setLayoutParams(lp);
        return c;
    }

    private Button goldButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(16);
        b.setAllCaps(false);
        b.setTextColor(GOLD);
        b.setMinHeight(dp(52));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(DARK_CARD);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), GOLD);
        b.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    private View buildUi() {
        // Estructura: contenido con scroll arriba, pestañas discretas abajo.
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(Color.BLACK);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(36), dp(22), dp(28));
        scroll.addView(root);
        outer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView title = text("BLOK by EGX", 32, GOLD, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView subtitle = text("Sin anuncios en tus apps",
                14, GRAY_TEXT, false);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, dp(6), 0, 0);
        root.addView(subtitle);

        homeSection = buildHome();
        logSection = buildLog();
        settingsSection = buildSettings();
        root.addView(homeSection);
        root.addView(logSection);
        root.addView(settingsSection);

        // Pestañas abajo: acceso secundario, sin competir con Inicio.
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackgroundColor(Color.parseColor("#111111"));
        tabs.setPadding(dp(8), dp(6), dp(8), dp(10));
        tabHome = tabButton("Inicio", 0);
        tabLog = tabButton("Registro", 1);
        tabSettings = tabButton("Ajustes", 2);
        tabs.addView(tabHome);
        tabs.addView(tabLog);
        tabs.addView(tabSettings);
        outer.addView(tabs);

        showTab(0);
        refresh();
        return outer;
    }

    private Button tabButton(String label, final int tab) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setMinHeight(dp(44));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(3);
        lp.rightMargin = dp(3);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> showTab(tab));
        return b;
    }

    private void styleTab(Button b, boolean selected) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(selected ? Color.parseColor("#262626") : Color.TRANSPARENT);
        bg.setCornerRadius(dp(10));
        b.setBackground(bg);
        b.setTextColor(selected ? GOLD : GRAY_TEXT);
        b.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    }

    private void showTab(int tab) {
        currentTab = tab;
        homeSection.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        logSection.setVisibility(tab == 1 ? View.VISIBLE : View.GONE);
        settingsSection.setVisibility(tab == 2 ? View.VISIBLE : View.GONE);
        styleTab(tabHome, tab == 0);
        styleTab(tabLog, tab == 1);
        styleTab(tabSettings, tab == 2);
        if (tab == 2 && !appsLoaded) loadApps();
        lastUiState = "";
        refresh();
    }

    // ---------- Inicio: estado, botón grande, pausa y contador. Nada más. ----------
    private LinearLayout buildHome() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        statusText = text("Apagado", 20, Color.WHITE, true);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, dp(28), 0, dp(16));
        root.addView(statusText);

        toggleButton = new Button(this);
        toggleButton.setTextSize(22);
        toggleButton.setTypeface(Typeface.DEFAULT_BOLD);
        toggleButton.setAllCaps(false);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(dp(230), dp(230));
        btnLp.gravity = Gravity.CENTER_HORIZONTAL;
        toggleButton.setLayoutParams(btnLp);
        toggleButton.setOnClickListener(v -> onToggle());
        root.addView(toggleButton);

        pauseButton = goldButton("Pausar 5 minutos");
        pauseButton.setVisibility(View.GONE);
        pauseButton.setOnClickListener(v -> {
            sendServiceAction(AdBlockVpnService.paused
                    ? AdBlockVpnService.ACTION_RESUME
                    : AdBlockVpnService.ACTION_PAUSE);
            handler.postDelayed(this::refresh, 400);
        });
        root.addView(pauseButton);

        // Contador: número grande de hoy, total chico.
        todayText = text("0", 48, Color.WHITE, true);
        todayText.setGravity(Gravity.CENTER);
        todayText.setPadding(0, dp(28), 0, 0);
        root.addView(todayText);
        TextView todayLabel = text("anuncios bloqueados hoy", 14, GRAY_TEXT, false);
        todayLabel.setGravity(Gravity.CENTER);
        root.addView(todayLabel);
        totalText = text("En total: 0", 13, GRAY_TEXT, false);
        totalText.setGravity(Gravity.CENTER);
        totalText.setPadding(0, dp(4), 0, 0);
        root.addView(totalText);

        // Avisos solo cuando importan, con acción clara.
        warnText = text("", 14, Color.parseColor("#FFB300"), true);
        warnText.setGravity(Gravity.CENTER);
        warnText.setPadding(dp(8), dp(22), dp(8), 0);
        warnText.setVisibility(View.GONE);
        root.addView(warnText);
        warnButton = goldButton("Abrir ajustes de red");
        warnButton.setVisibility(View.GONE);
        warnButton.setOnClickListener(v -> openVpnOrNetworkSettings());
        root.addView(warnButton);

        batteryHint = text("Tu teléfono puede cerrar la app sola. "
                + "Permite que siga trabajando para que no deje de bloquear.",
                13, GRAY_TEXT, false);
        batteryHint.setGravity(Gravity.CENTER);
        batteryHint.setPadding(dp(8), dp(22), dp(8), 0);
        batteryHint.setVisibility(View.GONE);
        root.addView(batteryHint);
        batteryButton = goldButton("Permitir que siga trabajando");
        batteryButton.setVisibility(View.GONE);
        batteryButton.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {
                try {
                    startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                } catch (Exception ignored2) {}
            }
        });
        root.addView(batteryButton);
        return root;
    }

    // ---------- Registro y estadísticas ----------
    private LinearLayout buildLog() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout statsCard = card();
        statsCard.addView(text("Cuánto ha bloqueado", 16, GOLD, true));
        weekText = text("", 15, Color.WHITE, false);
        weekText.setPadding(0, dp(8), 0, 0);
        weekText.setLineSpacing(dp(3), 1.0f);
        statsCard.addView(weekText);
        root.addView(statsCard);

        LinearLayout topCard = card();
        topCard.addView(text("Lo que más se bloquea", 16, GOLD, true));
        topText = text("Todavía nada.", 13, GRAY_TEXT, false);
        topText.setTypeface(Typeface.MONOSPACE);
        topText.setPadding(0, dp(8), 0, 0);
        topCard.addView(topText);
        root.addView(topCard);

        LinearLayout logCard = card();
        logCard.addView(text("Actividad reciente", 16, GOLD, true));
        TextView logHint = text("🚫 bloqueado   ·   ✓ permitido", 12, GRAY_TEXT, false);
        logHint.setPadding(0, dp(4), 0, 0);
        logCard.addView(logHint);
        logSearch = new EditText(this);
        logSearch.setHint("Buscar un sitio…");
        logSearch.setHintTextColor(GRAY_TEXT);
        logSearch.setTextColor(Color.WHITE);
        logSearch.setTextSize(14);
        logSearch.setSingleLine(true);
        logSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                lastUiState = "";
                refresh();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        logCard.addView(logSearch);
        logText = text("Sin consultas todavía. Enciende el bloqueador.",
                12, GRAY_TEXT, false);
        logText.setTypeface(Typeface.MONOSPACE);
        logText.setPadding(0, dp(8), 0, 0);
        logText.setLineSpacing(dp(3), 1.0f);
        logCard.addView(logText);
        root.addView(logCard);
        return root;
    }

    private String logString() {
        List<QueryLog.Entry> entries = QueryLog.snapshot(
                logSearch == null ? "" : logSearch.getText().toString());
        if (entries.isEmpty()) return "Nada por aquí todavía.";
        StringBuilder sb = new StringBuilder();
        for (QueryLog.Entry e : entries) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(e.blocked ? "🚫 " : "✓  ")
                    .append(e.time).append("  ").append(e.domain);
        }
        return sb.toString();
    }

    // ---------- Ajustes ----------
    private LinearLayout buildSettings() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // Listas
        LinearLayout listCard = card();
        listCard.addView(text("Listas", 16, GOLD, true));
        TextView listHint = text("Los sitios de anuncios que se bloquean. Se actualizan solas cada semana.", 12, GRAY_TEXT, false);
        listHint.setPadding(0, dp(4), 0, 0);
        listCard.addView(listHint);
        listInfoText = text("", 13, GRAY_TEXT, false);
        listInfoText.setPadding(0, dp(8), 0, 0);
        listInfoText.setLineSpacing(dp(3), 1.0f);
        listCard.addView(listInfoText);
        updateButton = goldButton("Actualizar ahora");
        updateButton.setOnClickListener(v -> {
            updateButton.setEnabled(false);
            updateButton.setText("Actualizando…");
            ListUpdater.updateAsync(this, (ok, msg) -> runOnUiThread(() -> {
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                updateButton.setEnabled(true);
                updateButton.setText("Actualizar ahora");
                lastUiState = "";
                refresh();
            }));
        });
        listCard.addView(updateButton);
        root.addView(listCard);

        // Lista blanca
        LinearLayout whiteCard = card();
        whiteCard.addView(text("Lista blanca", 16, GOLD, true));
        TextView whiteHint = text("Sitios que nunca se bloquean, por si alguno deja de cargar.", 12, GRAY_TEXT, false);
        whiteHint.setPadding(0, dp(4), 0, 0);
        whiteCard.addView(whiteHint);
        whitelistInput = new EditText(this);
        whitelistInput.setHint("Escribe un sitio, ej. ejemplo.com");
        whitelistInput.setHintTextColor(GRAY_TEXT);
        whitelistInput.setTextColor(Color.WHITE);
        whitelistInput.setTextSize(14);
        whitelistInput.setSingleLine(true);
        whiteCard.addView(whitelistInput);
        Button addWhite = goldButton("Agregar");
        addWhite.setOnClickListener(v -> {
            String raw = whitelistInput.getText().toString();
            if (Prefs.addWhitelist(this, raw)) {
                whitelistInput.setText("");
                buildWhitelist();
                Toast.makeText(this, "Listo, ese sitio ya no se bloquea", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Escribe un sitio válido, ej. ejemplo.com",
                        Toast.LENGTH_SHORT).show();
            }
        });
        whiteCard.addView(addWhite);
        whitelistBox = new LinearLayout(this);
        whitelistBox.setOrientation(LinearLayout.VERTICAL);
        whiteCard.addView(whitelistBox);
        buildWhitelist();
        root.addView(whiteCard);

        // Apps excluidas
        LinearLayout appsCard = card();
        appsCard.addView(text("Apps excluidas", 16, GOLD, true));
        TextView appsHint = text("Enciende las apps que no quieres que se filtren, por si alguna deja de funcionar.",
                12, GRAY_TEXT, false);
        appsHint.setPadding(0, dp(4), 0, 0);
        appsCard.addView(appsHint);
        appsBox = new LinearLayout(this);
        appsBox.setOrientation(LinearLayout.VERTICAL);
        appsCard.addView(appsBox);
        root.addView(appsCard);

        // DNS upstream
        LinearLayout dnsCard = card();
        dnsCard.addView(text("Servidor DNS", 16, GOLD, true));
        TextView dnsHint = text("Quién responde cuando una app busca un sitio. Si no sabes, deja Cloudflare.", 12, GRAY_TEXT, false);
        dnsHint.setPadding(0, dp(4), 0, 0);
        dnsCard.addView(dnsHint);
        dnsBox = new LinearLayout(this);
        dnsBox.setOrientation(LinearLayout.VERTICAL);
        dnsCard.addView(dnsBox);
        buildDnsOptions();
        root.addView(dnsCard);

        // Arranque automático
        LinearLayout bootCard = card();
        LinearLayout bootRow = new LinearLayout(this);
        bootRow.setOrientation(LinearLayout.HORIZONTAL);
        bootRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView bootLabel = text("Encender al reiniciar", 15, Color.WHITE, false);
        bootRow.addView(bootLabel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        autoStartSwitch = new Switch(this);
        autoStartSwitch.setChecked(Prefs.autoStart(this));
        autoStartSwitch.setOnCheckedChangeListener((b, checked) -> {
            Prefs.setAutoStart(this, checked);
            if (checked && VpnService.prepare(this) != null) {
                Toast.makeText(this,
                        "Primero enciende el bloqueador una vez y acepta el permiso",
                        Toast.LENGTH_LONG).show();
            }
        });
        bootRow.addView(autoStartSwitch);
        bootCard.addView(bootRow);
        TextView bootHint = text("Al prender tu teléfono, el bloqueador se enciende solo.", 12, GRAY_TEXT, false);
        bootHint.setPadding(0, dp(4), 0, 0);
        bootCard.addView(bootHint);
        root.addView(bootCard);

        // Aviso: bloqueo sin VPN corta el internet al apagar BLOK
        LinearLayout netCard = card();
        netCard.addView(text("Si se va el internet", 16, GOLD, true));
        TextView netHint = text("En Ajustes del teléfono \u2192 VPN \u2192 BLOK by EGX, "
                + "NO actives \u201cBloquear conexiones sin VPN\u201d: si está activo, "
                + "al apagar BLOK tu teléfono se queda sin internet. "
                + "Déjalo apagado.", 12, GRAY_TEXT, false);
        netHint.setPadding(0, dp(4), 0, 0);
        netHint.setLineSpacing(dp(3), 1.0f);
        netCard.addView(netHint);
        Button netButton = goldButton("Revisar ajustes de VPN");
        netButton.setOnClickListener(v -> openVpnOrNetworkSettings());
        netCard.addView(netButton);
        root.addView(netCard);

        // Reinicio de contador
        LinearLayout counterCard = card();
        counterCard.addView(text("Contador", 16, GOLD, true));
        TextView counterHint = text("Pone en cero los contadores de anuncios bloqueados.",
                12, GRAY_TEXT, false);
        counterHint.setPadding(0, dp(4), 0, 0);
        counterCard.addView(counterHint);
        Button resetCounter = goldButton("Reiniciar contador");
        resetCounter.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Reiniciar contador")
                .setMessage("¿Poner el contador en cero? No se puede deshacer.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Reiniciar", (d, w) -> {
                    Stats.reset(this);
                    QueryLog.clear();
                    EgxWidget.refresh(this);
                    lastUiState = "";
                    refresh();
                    Toast.makeText(this, "Contador en cero", Toast.LENGTH_SHORT).show();
                })
                .show());
        counterCard.addView(resetCounter);
        root.addView(counterCard);

        // Acerca de / Creador, al final de Ajustes.
        LinearLayout aboutCard = card();
        TextView aboutTitle = text("Acerca de", 13, GOLD, true);
        aboutTitle.setGravity(Gravity.CENTER);
        aboutCard.addView(aboutTitle);
        TextView about = text(
                "BLOK by EGX" + "\n" + "Creador: Edgar Giovani Escamilla" + "\n"
                + "Proyecto personal en desarrollo." + "\n"
                + "Desarrollado en Java para Android" + "\n"
                + "(Android SDK \u00b7 VpnService)" + "\n"
                + "Versi\u00f3n 2.5",
                12, GRAY_TEXT, false);
        about.setGravity(Gravity.CENTER);
        about.setPadding(0, dp(8), 0, 0);
        about.setLineSpacing(dp(2), 1.0f);
        aboutCard.addView(about);
        root.addView(aboutCard);
        return root;
    }

    private void buildDnsOptions() {
        dnsBox.removeAllViews();
        int selected = Prefs.dnsIndex(this);
        for (int i = 0; i < Prefs.DNS_NAMES.length; i++) {
            final int idx = i;
            Button b = goldButton((i == selected ? "● " : "○ ") + Prefs.DNS_NAMES[i]
                    + "  (" + Prefs.DNS_SERVERS[i][0] + ")");
            b.setOnClickListener(v -> {
                Prefs.setDnsIndex(this, idx);
                buildDnsOptions();
                Toast.makeText(this, "Servidor DNS: " + Prefs.DNS_NAMES[idx],
                        Toast.LENGTH_SHORT).show();
            });
            dnsBox.addView(b);
        }
    }

    private void buildWhitelist() {
        whitelistBox.removeAllViews();
        List<String> items = new ArrayList<>(Prefs.whitelist(this));
        Collections.sort(items);
        if (items.isEmpty()) {
            TextView empty = text("Todavía no agregas ninguno.", 12, GRAY_TEXT, false);
            empty.setPadding(0, dp(8), 0, 0);
            whitelistBox.addView(empty);
            return;
        }
        for (String domain : items) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(6), 0, 0);
            TextView label = text(domain, 13, Color.WHITE, false);
            label.setTypeface(Typeface.MONOSPACE);
            row.addView(label, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            Button remove = new Button(this);
            remove.setText("Quitar");
            remove.setTextSize(12);
            remove.setAllCaps(false);
            remove.setTextColor(RED);
            remove.setBackgroundColor(Color.TRANSPARENT);
            remove.setOnClickListener(v -> {
                Prefs.removeWhitelist(this, domain);
                buildWhitelist();
            });
            row.addView(remove);
            whitelistBox.addView(row);
        }
    }

    /** Apps con lanzador (sin QUERY_ALL_PACKAGES) para excluir del filtro. */
    private void loadApps() {
        appsLoaded = true;
        TextView loading = text("Cargando apps…", 13, GRAY_TEXT, false);
        loading.setPadding(0, dp(8), 0, 0);
        appsBox.addView(loading);
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> resolved = pm.queryIntentActivities(main, 0);
            List<String[]> apps = new ArrayList<>(); // [nombre, paquete]
            Set<String> seen = new java.util.HashSet<>();
            for (ResolveInfo ri : resolved) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
                CharSequence label = ri.loadLabel(pm);
                apps.add(new String[]{label == null ? pkg : label.toString(), pkg});
            }
            Collections.sort(apps, (a, b) -> a[0].compareToIgnoreCase(b[0]));
            runOnUiThread(() -> {
                appsBox.removeAllViews();
                Set<String> excluded = Prefs.excludedApps(this);
                for (String[] app : apps) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(0, dp(4), 0, 0);
                    TextView label = text(app[0], 13, Color.WHITE, false);
                    row.addView(label, new LinearLayout.LayoutParams(
                            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                    Switch sw = new Switch(this);
                    sw.setChecked(excluded.contains(app[1]));
                    final String pkg = app[1];
                    sw.setOnCheckedChangeListener((b, checked) -> {
                        Prefs.setExcluded(this, pkg, checked);
                        if (AdBlockVpnService.running) {
                            sendServiceAction(AdBlockVpnService.ACTION_RESTART);
                            Toast.makeText(this, "Aplicando cambio…", Toast.LENGTH_SHORT).show();
                        }
                    });
                    row.addView(sw);
                    appsBox.addView(row);
                }
                if (apps.isEmpty()) {
                    appsBox.addView(text("No se pudieron listar las apps.", 13, GRAY_TEXT, false));
                }
            });
        }, "egx-apps").start();
    }

    // ---------- Primera vez: bienvenida con la historia del proyecto ----------
    private void showWelcome() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(Color.BLACK);
        box.setPadding(dp(24), dp(24), dp(24), dp(20));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher_foreground);
        logo.setContentDescription("Logo de BLOK by EGX");
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(110), dp(110));
        logoLp.gravity = Gravity.CENTER_HORIZONTAL;
        logo.setLayoutParams(logoLp);
        box.addView(logo);

        TextView title = text("Bienvenido a BLOK by EGX", 24, GOLD, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(10), 0, 0);
        box.addView(title);

        TextView body = text(
                "Hola, soy Edgar. Este proyecto surgió porque no me gustaban "
                + "los anuncios que me salían en el teléfono, así que decidí "
                + "hacer mi propia app para bloquearlos.\n\n"
                + "Es un proyecto personal en desarrollo, hecho por "
                + "Edgar Giovani Escamilla. Desarrollada en Java para Android "
                + "(Android SDK · VpnService). Agradezco tu apoyo probándola; "
                + "tu opinión me ayuda a mejorarla.\n\n"
                + "Así de fácil:\n"
                + "1. Toca el botón grande ENCENDER.\n"
                + "2. Tu teléfono te pedirá un permiso: acéptalo. "
                + "Es para poder filtrar los anuncios, nada sale de tu teléfono.\n"
                + "3. ¡Listo! Déjala encendida y usa tus apps normal.\n\n"
                + "Si algo deja de cargar, usa Pausar 5 minutos.\n\n"
                + "Sígueme en Instagram: @_egxgio",
                15, Color.WHITE, false);
        body.setPadding(0, dp(14), 0, 0);
        body.setLineSpacing(dp(3), 1.0f);
        box.addView(body);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(new ScrollView(this) {{ addView(box); }})
                .setCancelable(true)
                .setOnCancelListener(d -> Prefs.setWelcomed(this))
                .create();

        Button instagram = goldButton("Sígueme en Instagram  @_egxgio");
        instagram.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://www.instagram.com/_egxgio")));
            } catch (Exception ignored) {
                Toast.makeText(this, "Instagram: @_egxgio", Toast.LENGTH_LONG).show();
            }
        });
        box.addView(instagram);

        Button start = goldButton("Empezar");
        start.setTextColor(Color.BLACK);
        GradientDrawable startBg = new GradientDrawable();
        startBg.setColor(GOLD);
        startBg.setCornerRadius(dp(12));
        start.setBackground(startBg);
        start.setTypeface(Typeface.DEFAULT_BOLD);
        start.setOnClickListener(v -> {
            Prefs.setWelcomed(this);
            dialog.dismiss();
        });
        box.addView(start);

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.black);
        }
    }

    private void explainVpnThenStart(final Intent prepare) {
        new AlertDialog.Builder(this)
                .setTitle("Un permiso y listo")
                .setMessage("Tu teléfono te va a pedir permiso para filtrar los anuncios. "
                        + "Toca Aceptar en la siguiente pantalla.\n\n"
                        + "No es una VPN de otro país ni manda tus datos a ningún servidor: "
                        + "el filtro trabaja dentro de tu teléfono.")
                .setPositiveButton("Continuar", (d, w) -> {
                    Prefs.setVpnExplained(this);
                    startActivityForResult(prepare, REQ_VPN);
                })
                .setNegativeButton("Ahora no", null)
                .show();
    }

    // ---------- Encendido / apagado ----------
    private void onToggle() {
        if (AdBlockVpnService.running || AdBlockVpnService.paused) {
            sendServiceAction(AdBlockVpnService.ACTION_STOP);
            handler.postDelayed(this::refresh, 400);
        } else {
            Intent prepare = VpnService.prepare(this);
            if (prepare != null) {
                if (Prefs.vpnExplained(this)) {
                    startActivityForResult(prepare, REQ_VPN);
                } else {
                    explainVpnThenStart(prepare);
                }
            } else {
                startVpn();
            }
        }
    }

    private void sendServiceAction(String action) {
        Intent i = new Intent(this, AdBlockVpnService.class).setAction(action);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    && !AdBlockVpnService.ACTION_STOP.equals(action)) {
                startForegroundService(i);
            } else {
                startService(i);
            }
        } catch (Exception ignored) {}
        handler.postDelayed(this::refresh, 500);
    }

    private void startVpn() {
        sendServiceAction(AdBlockVpnService.ACTION_START);
        handler.postDelayed(this::refresh, 600);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VPN && resultCode == RESULT_OK) {
            startVpn();
            Toast.makeText(this, "¡Listo! Ya está bloqueando anuncios.",
                    Toast.LENGTH_LONG).show();
        } else if (requestCode == REQ_VPN) {
            Toast.makeText(this,
                    "Sin ese permiso no puede bloquear. Toca ENCENDER cuando quieras intentarlo.",
                    Toast.LENGTH_LONG).show();
        }
        refresh();
    }

    /** Abre Ajustes \u2192 VPN (o red) para revisar el bloqueo sin VPN. */
    private void openVpnOrNetworkSettings() {
        try {
            startActivity(new Intent("android.net.vpn.SETTINGS"));
            return;
        } catch (Exception ignored) {}
        try {
            startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS));
        } catch (Exception ignored) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored2) {}
        }
    }

    private boolean privateDnsActive() {
        if (Build.VERSION.SDK_INT < 28) return false;
        try {
            ConnectivityManager cm = getSystemService(ConnectivityManager.class);
            if (cm == null) return false;
            Network net = cm.getActiveNetwork();
            if (net == null) return false;
            LinkProperties lp = cm.getLinkProperties(net);
            return lp != null && lp.isPrivateDnsActive();
        } catch (Exception ignored) {
            return false;
        }
    }

    private String listInfo() {
        int count = BlockList.get().size();
        if (count == 0) count = Prefs.listDomainCount(this);
        long when = Prefs.lastListUpdate(this);
        String fecha = when == 0
                ? "Todavía no se actualiza en línea"
                : "Actualizada el " + new SimpleDateFormat(
                        "dd MMM yyyy", new Locale("es", "MX")).format(new Date(when));
        return String.format(Locale.US, "%,d", count)
                + " sitios de anuncios en la lista\n" + fecha;
    }

    private void refresh() {
        boolean on = AdBlockVpnService.running;
        boolean paused = AdBlockVpnService.paused;
        int today = Stats.todayCount(this);
        int week = Stats.weekCount(this);
        int total = Stats.totalCount(this);
        String top = Stats.topBlocked(this, 10);
        String log = currentTab == 1 ? logString() : "";
        String info = currentTab == 2 ? listInfo() : "";
        boolean privDns = on && privateDnsActive();
        boolean lockdown = AdBlockVpnService.lockdownEnabled;
        PowerManager pm = getSystemService(PowerManager.class);
        boolean battOk = pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());
        String state = on + "|" + paused + "|" + today + "|" + week + "|" + total
                + "|" + top + "|" + log + "|" + info
                + "|" + privDns + "|" + lockdown + "|" + battOk + "|" + currentTab;
        if (state.equals(lastUiState)) return;
        lastUiState = state;

        statusText.setText(paused ? "En pausa · vuelve solo en 5 minutos"
                : (on ? "Bloqueando" : "Apagado"));
        statusText.setTextColor(on || paused ? GOLD : Color.WHITE);
        toggleButton.setText(on || paused ? "APAGAR" : "ENCENDER");
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(on ? GOLD : Color.parseColor("#1E1E1E"));
        bg.setStroke(dp(3), GOLD);
        toggleButton.setBackground(bg);
        toggleButton.setTextColor(on ? Color.BLACK : GOLD);
        pauseButton.setVisibility(on || paused ? View.VISIBLE : View.GONE);
        pauseButton.setText(paused ? "Seguir bloqueando" : "Pausar 5 minutos");
        todayText.setText(String.valueOf(today));
        totalText.setText("En total: " + total);
        if (lockdown) {
            warnText.setText("⚠ Tienes activo \u201cBloquear conexiones sin VPN\u201d. "
                    + "Apágalo en Ajustes \u2192 VPN \u2192 BLOK by EGX, "
                    + "o te quedas sin internet al apagar BLOK.");
            warnText.setVisibility(View.VISIBLE);
            warnButton.setText("Abrir ajustes de VPN");
            warnButton.setVisibility(View.VISIBLE);
        } else if (privDns) {
            warnText.setText("⚠ El DNS privado de tu teléfono está activo "
                    + "y se salta el bloqueo. Ponlo en Automático.");
            warnText.setVisibility(View.VISIBLE);
            warnButton.setText("Abrir ajustes de red");
            warnButton.setVisibility(View.VISIBLE);
        } else {
            warnText.setVisibility(View.GONE);
            warnButton.setVisibility(View.GONE);
        }
        batteryHint.setVisibility(battOk ? View.GONE : View.VISIBLE);
        batteryButton.setVisibility(battOk ? View.GONE : View.VISIBLE);

        weekText.setText("Hoy: " + today + "\nEsta semana: " + week
                + "\nEn total: " + total);
        topText.setText(top.isEmpty() ? "Todavía nada." : top);
        logText.setText(log.isEmpty() ? "Nada por aquí todavía. Enciende el bloqueador." : log);
        if (currentTab == 2) listInfoText.setText(info);
    }
}
