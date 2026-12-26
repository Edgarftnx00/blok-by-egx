package com.egxgio.sinanuncios;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.ProgressBar;
import android.widget.Toast;
import android.net.Uri;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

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
    private static final int REQ_VOICE = 102;
    private static final int REQ_FILE = 103;

    private static final int GOLD = Color.parseColor("#D4AF37");
    private static final int GOLD_LIGHT = Color.parseColor("#F2D57E");
    private static final int GOLD_DARK = Color.parseColor("#A67C1A");
    // v4.0: superficies Material oscuras, suaves y con aire;
    // negro/dorado NavBLOK, dorado solo como acento.
    private static final int BG = Color.parseColor("#0E0E11");
    private static final int DARK_CARD = Color.parseColor("#1C1C20");
    private static final int SURFACE_2 = Color.parseColor("#2A2A30");
    private static final int CARD_STROKE = Color.parseColor("#34343B");
    private static final int GRAY_TEXT = Color.parseColor("#B9B9C0");
    private static final int GOLD_SOFT = Color.parseColor("#3A2F10");
    private static final int GREEN = Color.parseColor("#57D977");
    private static final int AMBER = Color.parseColor("#FFB300");
    private static final int RED = Color.parseColor("#FF6B60");

    private Button toggleButton;
    private View toggleRing;
    private TextView toggleHint;
    private Button pauseButton;
    private LinearLayout statusChip;
    private TextView statusDot;
    private TextView statusText;
    private TextView todayText;
    private TextView totalText;
    private TextView savingsHomeText;
    private LinearLayout warnCard;
    private TextView warnText;
    private Button warnButton;
    private LinearLayout updateCard;
    private TextView updateText;
    private Button updateAppButton;
    private Button updateReleaseButton;
    private ProgressBar updateProgress;
    private TextView settingsUpdateText;
    private Button settingsUpdateButton;
    private Button settingsReleaseButton;
    private ProgressBar settingsUpdateProgress;
    private boolean updateDownloading = false;
    private boolean pendingUpdateAfterPermission = false;
    private String currentPageTitle = "";
    private LinearLayout batteryCard;
    private TextView batteryHint;
    private Button batteryButton;

    private ScrollView mainScroll;
    private LinearLayout homeSection;
    private LinearLayout browserSection;
    private LinearLayout logSection;
    private LinearLayout settingsSection;
    private Button tabHome;
    private Button tabBrowser;
    private Button tabLog;
    private Button tabSettings;
    // v4.0: pestañas de verdad. webView apunta siempre a la activa.
    private static final class BrowserTab {
        WebView view;
        String title = "";
    }
    private final List<BrowserTab> browserTabs = new ArrayList<>();
    private int activeTabIndex = 0;
    private FrameLayout webContainer;
    private Button tabsButtonTop;
    private Button tabsButtonBottom;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private ValueCallback<Uri[]> fileChooserCallback;
    private WebView webView;
    private EditText urlInput;
    private TextView browserCountText;
    private TextView browserLockText;
    private TextView browserShieldText;
    private Button browserStarButton;
    private Button browserBackButton;
    private Button browserForwardButton;
    private ProgressBar browserProgress;
    private int browserBlocked = 0;
    private AlertDialog addonsDialog;
    private boolean privateMode = false;
    private int currentTab = 0;

    private TextView statToday;
    private TextView savingsDataText;
    private TextView savingsTimeText;
    private LinearLayout undoCard;
    private TextView undoText;
    private Runnable undoAction;
    private TextView statWeek;
    private TextView statTotal;
    private LinearLayout topBox;
    private LinearLayout logBox;
    private EditText logSearch;

    private TextView listInfoText;
    private Button updateButton;
    private LinearLayout whitelistBox;
    private LinearLayout discoveredBox;
    private EditText whitelistInput;
    private LinearLayout dnsBox;
    private LinearLayout searchBox;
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
        // Pantalla completa controlada por nosotros: sin esto, en algunos
        // HONOR el contenido queda bajo la barra de estado y el título se corta.
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            getWindow().setStatusBarColor(Color.BLACK);
            getWindow().setNavigationBarColor(Color.BLACK);
        }
        BlockList.get().load(this);
        setContentView(buildUi());
        UpdateJobService.schedule(this);
        if (V3Policy.updateCheckDue(Prefs.lastUpdateCheck(this),
                System.currentTimeMillis())) {
            checkAppUpdate(false);
        }
        if (!Prefs.welcomed(this)) showWelcome();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    @Override
    public void onBackPressed() {
        if (customView != null) {
            hideCustomView();
            return;
        }
        if (currentTab == 1 && webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        EgxWidget.refresh(this);
        lastUiState = "";
        handler.post(refresher);
        for (BrowserTab t : browserTabs) t.view.onResume();
        refreshUpdateCard();
        // Volvió de dar el permiso de instalar: sigue solo, un toque basta.
        if (pendingUpdateAfterPermission && Build.VERSION.SDK_INT >= 26
                && getPackageManager().canRequestPackageInstalls()) {
            pendingUpdateAfterPermission = false;
            downloadAndInstallUpdate();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Guardar contador y registro ya: si HONOR mata la app, nada
        // retrocede ni se pierde.
        Stats.flush(this);
        QueryLog.flush(this);
        EgxWidget.refresh(this);
        handler.removeCallbacks(refresher);
        for (BrowserTab t : browserTabs) t.view.onPause();
    }

    @Override
    protected void onDestroy() {
        // Salir de la app en modo privado: no queda rastro en el navegador.
        if (NetPolicy.clearBrowserDataOnExit(privateMode)) clearBrowserData();
        for (BrowserTab t : browserTabs) {
            try { t.view.destroy(); } catch (Exception ignored) {}
        }
        browserTabs.clear();
        super.onDestroy();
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

    /** Fondo redondeado reutilizable para tarjetas, chips y campos. */
    private GradientDrawable rounded(int fill, int radiusDp, int stroke, int strokeDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) bg.setStroke(dp(strokeDp), stroke);
        return bg;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(20), dp(20), dp(20), dp(20));
        c.setBackground(rounded(DARK_CARD, 24, CARD_STROKE, 1));
        c.setElevation(dp(2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        c.setLayoutParams(lp);
        return c;
    }

    /** Encabezado de tarjeta: ícono en círculo dorado suave + título. */
    private View cardTitle(String icon, String title) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView badge = text(icon, 15, GOLD_LIGHT, true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(rounded(GOLD_SOFT, 999, Color.TRANSPARENT, 0));
        row.addView(badge, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView t = text(title, 17, Color.WHITE, true);
        t.setPadding(dp(12), 0, 0, 0);
        row.addView(t);
        return row;
    }

    private TextView hint(String s) {
        TextView t = text(s, 14, GRAY_TEXT, false);
        t.setPadding(0, dp(6), 0, 0);
        t.setLineSpacing(dp(4), 1.08f);
        return t;
    }

    private void styleInput(EditText input) {
        input.setHintTextColor(Color.parseColor("#8E8E8E"));
        input.setTextColor(Color.WHITE);
        input.setTextSize(15);
        input.setSingleLine(true);
        input.setMinHeight(dp(56));
        input.setPadding(dp(16), dp(10), dp(16), dp(10));
        input.setBackground(rounded(SURFACE_2, 16, CARD_STROKE, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        input.setLayoutParams(lp);
    }

    private void styleSwitch(Switch sw) {
        int[][] states = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(states,
                new int[]{GOLD, Color.parseColor("#9E9E9E")}));
        sw.setTrackTintList(new ColorStateList(states,
                new int[]{Color.parseColor("#6B5716"), Color.parseColor("#3A3A3A")}));
        sw.setMinHeight(dp(52));
    }

    private Button goldButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(16);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(Color.WHITE);
        b.setMinHeight(dp(52));
        b.setPadding(dp(20), dp(10), dp(20), dp(10));
        GradientDrawable bg = rounded(SURFACE_2, 999, CARD_STROKE, 1);
        GradientDrawable mask = rounded(Color.WHITE, 999, Color.WHITE, 0);
        b.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.parseColor("#55D4AF37")), bg, mask));
        b.setStateListAnimator(null);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        b.setLayoutParams(lp);
        return b;
    }

    private String fmt(int n) {
        return String.format(Locale.US, "%,d", n);
    }

    /** Número completo en una línea (v3.9). Sin elipsis y sin depender
     *  del autoSize: el tamaño se elige por la longitud del texto
     *  (NumberFit), así 15,764 y 100,000+ se ven enteros siempre.
     *  El autoSize con ancho wrap_content ponía "15,7…" en el HONOR. */
    private void autoSizeNumber(TextView t, int minSp, int maxSp) {
        t.setSingleLine(true);
        t.setEllipsize(null);
        t.setIncludeFontPadding(false);
        t.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    /** Pone un número con el tamaño que cabe completo en su caja. */
    private void setStatNumber(TextView t, int value) {
        if (t == null) return;
        String txt = fmt(value);
        t.setTextSize(NumberFit.statTextSizeSp(txt.length()));
        t.setText(txt);
    }

    private void setHeroNumber(TextView t, int value) {
        if (t == null) return;
        String txt = fmt(value);
        t.setTextSize(NumberFit.heroTextSizeSp(txt.length()));
        t.setText(txt);
    }

    private View buildUi() {
        // Estructura: contenido con scroll arriba, pestañas discretas abajo.
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(BG);

        ScrollView scroll = new ScrollView(this);
        mainScroll = scroll;
        scroll.setBackgroundColor(Color.TRANSPARENT);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(16), dp(20), dp(32));
        scroll.addView(root);
        outer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // Encabezado: escudo + nombre, como una marca.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(8), 0, 0);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher_foreground);
        logo.setContentDescription("Logo de NavBLOK");
        header.addView(logo, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView title = text("NavBLOK", 26, Color.WHITE, true);
        title.setIncludeFontPadding(true);
        title.setPadding(dp(10), 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView versionChip = text("v" + AppUpdater.currentVersion(this),
                12, GOLD_LIGHT, true);
        versionChip.setGravity(Gravity.CENTER);
        versionChip.setPadding(dp(12), dp(5), dp(12), dp(5));
        versionChip.setBackground(rounded(GOLD_SOFT, 999, Color.TRANSPARENT, 0));
        header.addView(versionChip);
        root.addView(header);

        TextView subtitle = text("Anuncios y rastreadores bloqueados en todo tu teléfono",
                13, GRAY_TEXT, false);
        subtitle.setPadding(dp(54), dp(2), 0, 0);
        root.addView(subtitle);

        homeSection = buildHome();
        logSection = buildLog();
        settingsSection = buildSettings();
        root.addView(homeSection);
        root.addView(logSection);
        root.addView(settingsSection);

        // El navegador va fuera del scroll: la página usa toda la pantalla.
        browserSection = buildBrowser();
        browserSection.setVisibility(View.GONE);
        outer.addView(browserSection, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // Pestañas abajo: acceso secundario, sin competir con Inicio.
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackgroundColor(Color.parseColor("#17171B"));
        tabs.setElevation(dp(8));
        tabs.setPadding(dp(10), dp(8), dp(10), dp(8));
        tabHome = tabButton("⌂\nInicio", 0);
        tabBrowser = tabButton("◎\nNavegador", 1);
        tabLog = tabButton("☰\nRegistro", 2);
        tabSettings = tabButton("⚙\nAjustes", 3);
        tabs.addView(tabHome);
        tabs.addView(tabBrowser);
        tabs.addView(tabLog);
        tabs.addView(tabSettings);
        outer.addView(tabs);

        // Respetar barra de estado y de navegación en pantallas altas:
        // el título nunca queda bajo el reloj ni las pestañas bajo los gestos.
        outer.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars()
                                | WindowInsets.Type.displayCutout());
                top = bars.top; bottom = bars.bottom;
                left = bars.left; right = bars.right;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            root.setPadding(dp(20) + left, dp(16) + top, dp(20) + right, dp(32));
            browserSection.setPadding(left, top, right, 0);
            tabs.setPadding(dp(8) + left, dp(6), dp(8) + right, dp(6) + bottom);
            return Build.VERSION.SDK_INT >= 30
                    ? WindowInsets.CONSUMED : insets.consumeSystemWindowInsets();
        });

        showTab(0);
        refresh();
        return outer;
    }

    private Button tabButton(String label, final int tab) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(12);
        b.setAllCaps(false);
        b.setLineSpacing(dp(3), 1.0f);
        b.setMinHeight(dp(64));
        b.setStateListAnimator(null);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(3);
        lp.rightMargin = dp(3);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> showTab(tab));
        return b;
    }

    private void styleTab(Button b, boolean selected) {
        GradientDrawable bg;
        bg = rounded(selected ? GOLD_SOFT : Color.TRANSPARENT, 999,
                Color.TRANSPARENT, 0);
        GradientDrawable mask = rounded(Color.WHITE, 999, Color.WHITE, 0);
        b.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.parseColor("#44D4AF37")), bg, mask));
        b.setTextColor(selected ? GOLD_LIGHT : GRAY_TEXT);
        b.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    }

    private void showTab(int tab) {
        currentTab = tab;
        mainScroll.setVisibility(tab == 1 ? View.GONE : View.VISIBLE);
        browserSection.setVisibility(tab == 1 ? View.VISIBLE : View.GONE);
        homeSection.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        logSection.setVisibility(tab == 2 ? View.VISIBLE : View.GONE);
        settingsSection.setVisibility(tab == 3 ? View.VISIBLE : View.GONE);
        styleTab(tabHome, tab == 0);
        styleTab(tabBrowser, tab == 1);
        styleTab(tabLog, tab == 2);
        styleTab(tabSettings, tab == 3);
        if (tab == 3 && !appsLoaded) loadApps();
        lastUiState = "";
        refresh();
    }

    // ---------- Inicio: estado, botón grande, pausa y contador. Nada más. ----------
    private LinearLayout buildHome() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // Estado en una píldora con punto de color: verde bloqueando,
        // ámbar en pausa, gris apagado. Se entiende de un vistazo.
        statusChip = new LinearLayout(this);
        statusChip.setOrientation(LinearLayout.HORIZONTAL);
        statusChip.setGravity(Gravity.CENTER_VERTICAL);
        statusChip.setPadding(dp(16), dp(9), dp(16), dp(9));
        statusDot = text("●", 13, GRAY_TEXT, true);
        statusChip.addView(statusDot);
        statusText = text("Apagado", 17, Color.WHITE, true);
        statusText.setPadding(dp(8), 0, 0, 0);
        statusChip.addView(statusText);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setGravity(Gravity.CENTER);
        chipRow.setPadding(0, dp(24), 0, dp(20));
        chipRow.addView(statusChip, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(chipRow);

        // Botón principal con anillo exterior y sombra; se hunde al tocarlo.
        FrameLayout toggleWrap = new FrameLayout(this);
        LinearLayout.LayoutParams wrapLp = new LinearLayout.LayoutParams(dp(252), dp(252));
        wrapLp.gravity = Gravity.CENTER_HORIZONTAL;
        toggleWrap.setLayoutParams(wrapLp);
        toggleRing = new View(this);
        toggleWrap.addView(toggleRing, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        toggleButton = new Button(this);
        toggleButton.setTextSize(23);
        toggleButton.setTypeface(Typeface.DEFAULT_BOLD);
        toggleButton.setAllCaps(false);
        toggleButton.setStateListAnimator(null);
        toggleButton.setElevation(dp(10));
        FrameLayout.LayoutParams btnLp = new FrameLayout.LayoutParams(dp(224), dp(224));
        btnLp.gravity = Gravity.CENTER;
        toggleButton.setLayoutParams(btnLp);
        toggleButton.setOnClickListener(v -> onToggle());
        toggleButton.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start();
            } else if (e.getAction() == MotionEvent.ACTION_UP
                    || e.getAction() == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
            }
            return false;
        });
        toggleWrap.addView(toggleButton);
        root.addView(toggleWrap);

        toggleHint = text("Toca el botón para empezar a bloquear",
                13, GRAY_TEXT, false);
        toggleHint.setGravity(Gravity.CENTER);
        toggleHint.setPadding(0, dp(14), 0, 0);
        root.addView(toggleHint);

        pauseButton = goldButton("⏸  Pausar 5 minutos");
        pauseButton.setVisibility(View.GONE);
        pauseButton.setOnClickListener(v -> {
            sendServiceAction(AdBlockVpnService.paused
                    ? AdBlockVpnService.ACTION_RESUME
                    : AdBlockVpnService.ACTION_PAUSE);
            handler.postDelayed(this::refresh, 400);
        });
        root.addView(pauseButton);

        // Novedad de la app ARRIBA del contador: botón visible sin buscar.
        updateCard = card();
        updateCard.setVisibility(View.GONE);
        updateCard.addView(cardTitle("🚀", "Actualización disponible"));
        updateText = hint("");
        updateCard.addView(updateText);
        updateAppButton = goldButton("⬇  Descargar e instalar");
        updateAppButton.setOnClickListener(v -> downloadAndInstallUpdate());
        updateCard.addView(updateAppButton);
        updateProgress = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        updateProgress.setMax(100);
        updateProgress.setVisibility(View.GONE);
        updateCard.addView(updateProgress);
        updateReleaseButton = goldButton("Ver en GitHub");
        updateReleaseButton.setOnClickListener(v -> openReleasePage());
        updateCard.addView(updateReleaseButton);
        root.addView(updateCard);

        // Estadística principal limpia: escudo, cifra grande completa
        // y etiqueta clara, como un panel de protección profesional.
        LinearLayout counterCard = card();
        LinearLayout.LayoutParams counterLp =
                (LinearLayout.LayoutParams) counterCard.getLayoutParams();
        counterLp.topMargin = dp(22);
        TextView shieldLabel = text("🛡  ANUNCIOS Y RASTREADORES BLOQUEADOS",
                11, GOLD, true);
        shieldLabel.setGravity(Gravity.CENTER);
        shieldLabel.setSingleLine(true);
        shieldLabel.setEllipsize(null);
        counterCard.addView(shieldLabel);
        todayText = text("0", 56, Color.WHITE, true);
        todayText.setGravity(Gravity.CENTER);
        todayText.setPadding(0, dp(8), 0, 0);
        autoSizeNumber(todayText, 28, 56);
        counterCard.addView(todayText);
        TextView todayLabel = text("hoy", 13, GRAY_TEXT, false);
        todayLabel.setGravity(Gravity.CENTER);
        counterCard.addView(todayLabel);
        View divider = new View(this);
        divider.setBackgroundColor(CARD_STROKE);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        divLp.topMargin = dp(14);
        divLp.bottomMargin = dp(10);
        counterCard.addView(divider, divLp);
        totalText = text("En total: 0", 14, GRAY_TEXT, false);
        totalText.setGravity(Gravity.CENTER);
        counterCard.addView(totalText);
        savingsHomeText = text("", 13, GOLD_LIGHT, true);
        savingsHomeText.setGravity(Gravity.CENTER);
        savingsHomeText.setPadding(0, dp(8), 0, 0);
        counterCard.addView(savingsHomeText);
        root.addView(counterCard);

        // Accesos rápidos tipo tienda de apps.
        LinearLayout quick = new LinearLayout(this);
        quick.setOrientation(LinearLayout.HORIZONTAL);
        quick.setPadding(0, dp(14), 0, 0);
        String[][] quickItems = {{"◎", "Navegador", "1"},
                {"☰", "Registro", "2"}, {"🛡", "Seguridad", "3"}};
        for (String[] item : quickItems) {
            Button q = goldButton(item[0] + "\n" + item[1]);
            q.setTextSize(13);
            q.setMinHeight(dp(64));
            LinearLayout.LayoutParams qLp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            qLp.topMargin = 0;
            qLp.leftMargin = dp(4);
            qLp.rightMargin = dp(4);
            q.setLayoutParams(qLp);
            final int target = Integer.parseInt(item[2]);
            q.setOnClickListener(v -> showTab(target));
            quick.addView(q);
        }
        root.addView(quick);

        // Avisos solo cuando importan, en tarjeta ámbar amable con acción.
        warnCard = card();
        warnCard.setBackground(rounded(Color.parseColor("#241B08"), 20,
                Color.parseColor("#8A6D1F"), 1));
        warnCard.setVisibility(View.GONE);
        warnText = text("", 14, Color.parseColor("#FFD54F"), true);
        warnText.setLineSpacing(dp(3), 1.05f);
        warnCard.addView(warnText);
        warnButton = goldButton("Abrir ajustes de red");
        warnButton.setOnClickListener(v -> openVpnOrNetworkSettings());
        warnCard.addView(warnButton);
        root.addView(warnCard);

        batteryCard = card();
        batteryCard.setVisibility(View.GONE);
        batteryCard.addView(cardTitle("🔋", "Que no se cierre sola"));
        batteryHint = hint("Tu teléfono puede cerrar la app sola. "
                + "Permite que siga trabajando para que no deje de bloquear.");
        batteryCard.addView(batteryHint);
        batteryButton = goldButton("Permitir que siga trabajando");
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
        batteryCard.addView(batteryButton);
        root.addView(batteryCard);
        return root;
    }

    // ---------- Navegador integrado: gratis, sin pagos, sin anuncios ----------
    private Button navButton(String label, String description) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(17);
        b.setAllCaps(false);
        b.setTextColor(GOLD_LIGHT);
        b.setContentDescription(description);
        b.setStateListAnimator(null);
        GradientDrawable bg = rounded(SURFACE_2, 12, CARD_STROKE, 1);
        GradientDrawable mask = rounded(Color.WHITE, 12, Color.WHITE, 0);
        b.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.parseColor("#55D4AF37")), bg, mask));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(52), dp(52));
        lp.rightMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    /** Botón icono compacto del navegador (sin botones gigantes). */
    private Button browserIconButton(String label, String description, float sizeSp) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(sizeSp);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setContentDescription(description);
        b.setStateListAnimator(null);
        b.setMinWidth(0);
        b.setMinHeight(0);
        b.setPadding(0, 0, 0, 0);
        GradientDrawable mask = rounded(Color.WHITE, 24, Color.WHITE, 0);
        b.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.parseColor("#44D4AF37")),
                rounded(Color.TRANSPARENT, 24, Color.TRANSPARENT, 0), mask));
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(48)));
        return b;
    }

    private void updateBrowserChrome(String url) {
        String u = url == null ? "" : url;
        if (browserLockText != null) {
            browserLockText.setText(privateMode ? "🕶"
                    : u.startsWith("https://") ? "🔒"
                    : u.startsWith("http://") ? "⚠" : "🔎");
        }
        if (browserShieldText != null) {
            String shieldTxt = "🛡 " + fmt(browserBlocked);
            browserShieldText.setTextSize(
                    NumberFit.shieldTextSizeSp(shieldTxt.length()));
            browserShieldText.setText(shieldTxt);
        }
        if (browserCountText != null) {
            browserCountText.setText("🚫 " + fmt(browserBlocked)
                    + " anuncios bloqueados en el navegador");
        }
        if (browserStarButton != null) {
            boolean fav = !u.isEmpty() && Prefs.favorites(this).contains(u);
            browserStarButton.setText(fav ? "★" : "☆");
            browserStarButton.setTextColor(fav ? GOLD : Color.WHITE);
        }
        if (browserBackButton != null && webView != null) {
            boolean can = webView.canGoBack();
            browserBackButton.setEnabled(can);
            browserBackButton.setAlpha(can ? 1f : 0.35f);
        }
        if (browserForwardButton != null && webView != null) {
            boolean can = webView.canGoForward();
            browserForwardButton.setEnabled(can);
            browserForwardButton.setAlpha(can ? 1f : 0.35f);
        }
        int tabCount = Math.max(1, browserTabs.size());
        String tabLabel = "▢\n" + tabCount;
        String tabDesc = "Pestañas: " + tabCount
                + (tabCount == 1 ? " abierta" : " abiertas");
        if (tabsButtonTop != null) {
            tabsButtonTop.setText(tabLabel);
            tabsButtonTop.setContentDescription(tabDesc);
        }
        if (tabsButtonBottom != null) {
            tabsButtonBottom.setText(tabLabel);
            tabsButtonBottom.setContentDescription(tabDesc);
        }
    }

    private void showBrowserMenu() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(Color.parseColor("#1E1E20"));
        box.setPadding(dp(8), dp(10), dp(8), dp(10));
        browserCountText = text("", 13, GOLD_LIGHT, true);
        browserCountText.setPadding(dp(16), dp(6), dp(16), dp(10));
        box.addView(browserCountText);
        updateBrowserChrome(webView == null ? "" : webView.getUrl());
        AlertDialog dialog = new AlertDialog.Builder(this).setView(box).create();
        String[][] items = {
                {"🧩", "Complementos de NavBLOK"},
                {"🕶", privateMode ? "Modo privado: encendido" : "Modo privado: apagado"},
                {"⭐", "Guardar favorito"},
                {"★", "Favoritos"},
                {"🕘", "Historial"},
                {"⟳", "Recargar"},
                {"🧹", "Borrar datos del navegador"}};
        for (int i = 0; i < items.length; i++) {
            final int which = i;
            Button row = new Button(this);
            row.setText(items[i][0] + "   " + items[i][1]);
            row.setTextSize(16);
            row.setAllCaps(false);
            row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            row.setTextColor(Color.WHITE);
            row.setStateListAnimator(null);
            row.setMinHeight(dp(52));
            row.setPadding(dp(16), 0, dp(16), 0);
            GradientDrawable mask = rounded(Color.WHITE, 12, Color.WHITE, 0);
            row.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(Color.parseColor("#33D4AF37")),
                    rounded(Color.TRANSPARENT, 12, Color.TRANSPARENT, 0), mask));
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));
            row.setOnClickListener(v -> {
                dialog.dismiss();
                if (which == 0) showAddons();
                else if (which == 1) setPrivateMode(!privateMode);
                else if (which == 2) saveFavorite();
                else if (which == 3) showSavedList(true);
                else if (which == 4) showSavedList(false);
                else if (which == 5) { if (webView != null) webView.reload(); }
                else confirmClearBrowserData();
            });
            box.addView(row);
        }
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    rounded(Color.parseColor("#1E1E20"), 20, CARD_STROKE, 1));
            android.view.WindowManager.LayoutParams lp =
                    dialog.getWindow().getAttributes();
            lp.gravity = Gravity.BOTTOM;
            lp.width = android.view.WindowManager.LayoutParams.MATCH_PARENT;
            dialog.getWindow().setAttributes(lp);
        }
    }

    // ---------- Pestañas de verdad (v4.0) ----------

    private BrowserTab activeTab() {
        if (browserTabs.isEmpty()) return null;
        if (activeTabIndex < 0 || activeTabIndex >= browserTabs.size()) {
            activeTabIndex = 0;
        }
        return browserTabs.get(activeTabIndex);
    }

    /** Crea una pestaña nueva y la deja activa. url null = inicio. */
    private BrowserTab newBrowserTab(String url) {
        BrowserTab tab = new BrowserTab();
        tab.view = createWebView(tab);
        browserTabs.add(tab);
        switchToTab(browserTabs.size() - 1);
        if (url == null || url.isEmpty()) loadBrowserHome();
        else tab.view.loadUrl(url);
        return tab;
    }

    private void switchToTab(int index) {
        if (index < 0 || index >= browserTabs.size()) return;
        activeTabIndex = index;
        BrowserTab tab = browserTabs.get(index);
        webView = tab.view;
        currentPageTitle = tab.title;
        if (webContainer != null) {
            webContainer.removeAllViews();
            if (tab.view.getParent() != null) {
                ((ViewGroup) tab.view.getParent()).removeView(tab.view);
            }
            webContainer.addView(tab.view, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
        }
        String url = tab.view.getUrl();
        if (urlInput != null) {
            urlInput.setText(url == null || url.equals("about:blank")
                    ? "" : url);
        }
        updateBrowserChrome(url == null ? "" : url);
    }

    private void closeBrowserTab(int index) {
        if (index < 0 || index >= browserTabs.size()) return;
        BrowserTab removed = browserTabs.remove(index);
        try {
            if (removed.view.getParent() != null) {
                ((ViewGroup) removed.view.getParent())
                        .removeView(removed.view);
            }
            removed.view.stopLoading();
            removed.view.destroy();
        } catch (Exception ignored) {}
        if (browserTabs.isEmpty()) {
            activeTabIndex = 0;
            newBrowserTab(null);
            return;
        }
        if (activeTabIndex >= browserTabs.size()) {
            activeTabIndex = browserTabs.size() - 1;
        } else if (index < activeTabIndex) {
            activeTabIndex--;
        }
        switchToTab(activeTabIndex);
    }

    /** Lista de pestañas bonita: tarjeta por pestaña, cerrar con ✕. */
    private void showBrowserTabs() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(14), dp(18), dp(18));
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(scroll).create();

        Button newTab = goldButton("＋  Nueva pestaña");
        newTab.setTextColor(Color.BLACK);
        newTab.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.parseColor("#55000000")),
                rounded(GOLD, 999, GOLD, 0),
                rounded(Color.WHITE, 999, Color.WHITE, 0)));
        newTab.setOnClickListener(v -> {
            dialog.dismiss();
            newBrowserTab(null);
            showTab(1);
        });
        box.addView(newTab);

        for (int i = 0; i < browserTabs.size(); i++) {
            final int index = i;
            BrowserTab tab = browserTabs.get(i);
            String url = tab.view.getUrl();
            String host = NetPolicy.browserHost(url);
            String title = tab.title == null || tab.title.isEmpty()
                    ? (host == null ? "Página de inicio" : host)
                    : tab.title;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), dp(12), dp(8), dp(12));
            boolean active = index == activeTabIndex;
            row.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(Color.parseColor("#44D4AF37")),
                    rounded(active ? GOLD_SOFT : SURFACE_2, 20,
                            active ? GOLD_DARK : CARD_STROKE, 1),
                    rounded(Color.WHITE, 20, Color.WHITE, 0)));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = dp(10);
            row.setLayoutParams(rowLp);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView titleView = text((active ? "🛡 " : "") + title,
                    15, Color.WHITE, active);
            titleView.setSingleLine(true);
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(titleView);
            TextView urlView = text(host == null
                    ? "NavBLOK" : url, 12, GRAY_TEXT, false);
            urlView.setSingleLine(true);
            urlView.setEllipsize(TextUtils.TruncateAt.END);
            urlView.setPadding(0, dp(3), 0, 0);
            texts.addView(urlView);
            row.addView(texts, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            Button close = browserIconButton("✕", "Cerrar pestaña", 16);
            close.setOnClickListener(v -> {
                dialog.dismiss();
                closeBrowserTab(index);
                showTab(1);
            });
            row.addView(close);
            row.setOnClickListener(v -> {
                dialog.dismiss();
                switchToTab(index);
                showTab(1);
            });
            box.addView(row);
        }
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    rounded(Color.parseColor("#1E1E22"), 28, CARD_STROKE, 1));
            android.view.WindowManager.LayoutParams lp =
                    dialog.getWindow().getAttributes();
            lp.gravity = Gravity.BOTTOM;
            lp.width = android.view.WindowManager.LayoutParams.MATCH_PARENT;
            dialog.getWindow().setAttributes(lp);
        }
    }

    private void startVoiceSearch() {
        try {
            Intent intent = new Intent(
                    android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "es-MX");
            intent.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT,
                    "Di qué quieres buscar");
            startActivityForResult(intent, REQ_VOICE);
        } catch (Exception ignored) {
            Toast.makeText(this, "Tu teléfono no tiene búsqueda por voz",
                    Toast.LENGTH_SHORT).show();
        }
    }

    /** Crea el WebView de una pestaña con todo conectado (v4.0). */
    private WebView createWebView(final BrowserTab tab) {
        WebView view = new WebView(this);
        WebSettings ws = view.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(NetPolicy.browserSavesData(privateMode));
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setBuiltInZoomControls(true);
        ws.setDisplayZoomControls(false);
        ws.setMediaPlaybackRequiresUserGesture(true);
        // Pestañas de verdad: enlaces target="_blank" abren pestaña.
        ws.setSupportMultipleWindows(true);
        ws.setJavaScriptCanOpenWindowsAutomatically(true);
        if (Build.VERSION.SDK_INT >= 26) ws.setSafeBrowsingEnabled(true);
        ws.setAllowFileAccess(false);
        ws.setAllowContentAccess(false);
        if (privateMode) ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
        CookieManager.getInstance().setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= 21) {
            CookieManager.getInstance().setAcceptThirdPartyCookies(view, false);
        }
        view.setBackgroundColor(Color.WHITE);

        view.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onReceivedTitle(WebView v, String title) {
                tab.title = title == null ? "" : title;
                if (tab == activeTab()) currentPageTitle = tab.title;
            }

            @Override
            public void onProgressChanged(WebView v, int progress) {
                if (tab != activeTab() || browserProgress == null) return;
                browserProgress.setProgress(progress);
                browserProgress.setVisibility(
                        progress >= 100 ? View.GONE : View.VISIBLE);
            }

            // Pantalla completa de video (antes el botón no hacía nada).
            @Override
            public void onShowCustomView(View custom,
                    CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customView = custom;
                customViewCallback = callback;
                FrameLayout decor = (FrameLayout) getWindow()
                        .getDecorView();
                decor.addView(customView, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));
                customView.setBackgroundColor(Color.BLACK);
                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }

            @Override
            public void onHideCustomView() {
                hideCustomView();
            }

            // target="_blank" / window.open: pestaña nueva de verdad.
            @Override
            public boolean onCreateWindow(WebView v, boolean isDialog,
                    boolean isUserGesture, android.os.Message resultMsg) {
                BrowserTab newTab = new BrowserTab();
                newTab.view = createWebView(newTab);
                browserTabs.add(newTab);
                switchToTab(browserTabs.size() - 1);
                showTab(1);
                WebView.WebViewTransport transport =
                        (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(newTab.view);
                resultMsg.sendToTarget();
                return true;
            }

            @Override
            public void onCloseWindow(WebView v) {
                int index = browserTabs.indexOf(tab);
                if (index >= 0) closeBrowserTab(index);
            }

            // Subir archivos (antes el botón no hacía nada): selector
            // del sistema, sin pedir permisos de almacenamiento.
            @Override
            public boolean onShowFileChooser(WebView v,
                    ValueCallback<Uri[]> callback,
                    FileChooserParams params) {
                if (fileChooserCallback != null) {
                    fileChooserCallback.onReceiveValue(null);
                }
                fileChooserCallback = callback;
                try {
                    Intent intent = params.createIntent();
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    startActivityForResult(
                            Intent.createChooser(intent, "Elige un archivo"),
                            REQ_FILE);
                    return true;
                } catch (Exception e) {
                    fileChooserCallback = null;
                    Toast.makeText(MainActivity.this,
                            "No se pudo abrir el selector de archivos",
                            Toast.LENGTH_SHORT).show();
                    return false;
                }
            }
        });
        view.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v,
                                                    WebResourceRequest request) {
                String url = request.getUrl().toString();
                String scheme = request.getUrl().getScheme();
                if ("http".equals(scheme) || "https".equals(scheme)) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception ignored) {
                    Toast.makeText(MainActivity.this,
                            "No hay app para abrir ese enlace",
                            Toast.LENGTH_SHORT).show();
                }
                return true;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(
                    WebView v, WebResourceRequest request) {
                String url = request.getUrl().toString();
                String host = NetPolicy.browserHost(url);
                boolean paused = AdBlockVpnService.paused;
                boolean inList = host != null && !paused
                        && BlockList.get().isBlocked(host);
                boolean casino = host != null && !paused
                        && BlockList.get().isCasinoBlocked(host);
                boolean userBlocked = host != null && !paused
                        && BlockList.get().isUserBlocked(host)
                        && !BlockList.get().isUserAllowed(host);
                if (NetPolicy.shouldBlockBrowserRequest(
                        url, request.isForMainFrame(), inList,
                        paused, casino, userBlocked)) {
                    browserBlocked++;
                    if (host != null) {
                        Stats.recordBlocked(MainActivity.this, host);
                        QueryLog.record(MainActivity.this, host, true);
                    }
                    runOnUiThread(() -> updateBrowserChrome(
                            webView == null ? "" : webView.getUrl()));
                    if (request.isForMainFrame() && (casino || userBlocked)) {
                        String heading = casino
                                ? "Sitio de apuestas bloqueado"
                                : "Sitio bloqueado por ti";
                        String page = "<html><head><meta name='viewport' "
                                + "content='width=device-width, initial-scale=1'>"
                                + "</head><body style='background:#0B0B0B;"
                                + "color:#fff;font-family:sans-serif;"
                                + "text-align:center;padding:64px 28px'>"
                                + "<div style='font-size:44px'>🛡</div>"
                                + "<h1 style='color:#F2D57E'>" + heading
                                + "</h1><p style='color:#C9C9C9'>"
                                + "NavBLOK bloqueó este sitio. Si de verdad "
                                + "quieres entrar, pausa el bloqueador "
                                + "5 minutos en Inicio o permítelo desde "
                                + "Registro.</p></body></html>";
                        return new WebResourceResponse("text/html", "utf-8",
                                new java.io.ByteArrayInputStream(
                                        page.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                    }
                    return new WebResourceResponse("text/plain", "utf-8",
                            new java.io.ByteArrayInputStream(new byte[0]));
                }
                return null;
            }

            @Override
            public void onPageStarted(WebView v, String url,
                                      android.graphics.Bitmap favicon) {
                // Avisos de cookies fuera desde el inicio, sin destello.
                try {
                    v.evaluateJavascript(BrowserAddons.cookieConsentScript(
                            Prefs.addonCookieConsent(MainActivity.this)), null);
                } catch (Exception ignored) {}
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                if (url != null && !url.startsWith("data:")
                        && !url.equals("about:blank")) {
                    if (tab == activeTab() && urlInput != null) {
                        urlInput.setText(url);
                    }
                    if (V3Policy.shouldRecordHistory(privateMode, url)) {
                        Prefs.setHistory(MainActivity.this, V3Policy.addEntry(
                                Prefs.history(MainActivity.this),
                                tab.title, url, 100));
                    }
                    applyAddonsToPage(v);
                }
                if (tab == activeTab()) updateBrowserChrome(url);
            }
        });
        view.setDownloadListener((url, userAgent, contentDisposition,
                                     mimeType, contentLength) -> {
            try {
                android.app.DownloadManager dm =
                        getSystemService(android.app.DownloadManager.class);
                android.app.DownloadManager.Request req =
                        new android.app.DownloadManager.Request(Uri.parse(url));
                req.setNotificationVisibility(
                        android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                req.setMimeType(mimeType);
                if (dm != null) {
                    dm.enqueue(req);
                    Toast.makeText(this, "Descargando… revisa tus notificaciones",
                            Toast.LENGTH_LONG).show();
                }
            } catch (Exception ignored) {
                Toast.makeText(this, "No se pudo descargar ese archivo",
                        Toast.LENGTH_SHORT).show();
            }
        });
        return view;
    }

    /** Sale de pantalla completa y devuelve el video a la página. */
    private void hideCustomView() {
        if (customView == null) return;
        FrameLayout decor = (FrameLayout) getWindow().getDecorView();
        decor.removeView(customView);
        customView = null;
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_VISIBLE);
        if (customViewCallback != null) {
            customViewCallback.onCustomViewHidden();
            customViewCallback = null;
        }
    }

    private LinearLayout buildBrowser() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, 0, 0, 0);
        root.setBackgroundColor(BG);

        // Barra superior tipo navegador real: escudo, dirección redondeada
        // con candado y micrófono, contador de pestañas y menú ⋮.
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(8), dp(6), dp(4), dp(6));
        topBar.setBackgroundColor(Color.parseColor("#161617"));

        browserShieldText = text("🛡 0", 13, GOLD_LIGHT, true);
        browserShieldText.setGravity(Gravity.CENTER);
        autoSizeNumber(browserShieldText, 9, 13);
        browserShieldText.setContentDescription(
                "Escudo NavBLOK: anuncios bloqueados en el navegador");
        browserShieldText.setBackground(rounded(
                SURFACE_2, 999, Color.parseColor("#8A6D1F"), 1));
        LinearLayout.LayoutParams shieldLp =
                new LinearLayout.LayoutParams(dp(76), dp(40));
        shieldLp.rightMargin = dp(6);
        browserShieldText.setLayoutParams(shieldLp);
        browserShieldText.setOnClickListener(v -> Toast.makeText(this,
                "🛡 " + fmt(browserBlocked)
                        + " anuncios bloqueados en el navegador",
                Toast.LENGTH_SHORT).show());
        topBar.addView(browserShieldText);

        LinearLayout addressPill = new LinearLayout(this);
        addressPill.setOrientation(LinearLayout.HORIZONTAL);
        addressPill.setGravity(Gravity.CENTER_VERTICAL);
        addressPill.setPadding(dp(12), 0, dp(2), 0);
        addressPill.setBackground(rounded(
                SURFACE_2, 999, CARD_STROKE, 1));
        addressPill.setLayoutParams(new LinearLayout.LayoutParams(
                0, dp(48), 1f));

        browserLockText = text("🔎", 15, GRAY_TEXT, false);
        browserLockText.setContentDescription("Estado de la página");
        addressPill.addView(browserLockText);

        urlInput = new EditText(this);
        urlInput.setHint("Busca o escribe un sitio");
        urlInput.setHintTextColor(Color.parseColor("#9A9A9A"));
        urlInput.setTextColor(Color.WHITE);
        urlInput.setTextSize(15);
        urlInput.setSingleLine(true);
        urlInput.setBackgroundColor(Color.TRANSPARENT);
        urlInput.setPadding(dp(8), 0, dp(4), 0);
        urlInput.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        urlInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        urlInput.setOnEditorActionListener((v, actionId, event) -> {
            openBrowserInput();
            return true;
        });
        urlInput.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) urlInput.selectAll();
        });
        addressPill.addView(urlInput);

        Button mic = browserIconButton("🎤", "Buscar por voz", 17);
        mic.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(48)));
        mic.setOnClickListener(v -> startVoiceSearch());
        addressPill.addView(mic);
        topBar.addView(addressPill);

        tabsButtonTop = browserIconButton("▢\n1", "Pestañas: 1 abierta", 12);
        tabsButtonTop.setLineSpacing(0, 0.85f);
        tabsButtonTop.setOnClickListener(v -> showBrowserTabs());
        topBar.addView(tabsButtonTop);

        Button menuButton = browserIconButton("⋮", "Menú del navegador", 24);
        menuButton.setOnClickListener(v -> showBrowserMenu());
        topBar.addView(menuButton);
        root.addView(topBar);

        browserProgress = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        browserProgress.setMax(100);
        browserProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(3));
        progLp.topMargin = 0;
        browserProgress.setLayoutParams(progLp);
        root.addView(browserProgress);

        // Contenedor de pestañas: solo se ve la activa.
        webContainer = new FrameLayout(this);
        webContainer.setBackgroundColor(Color.WHITE);
        LinearLayout.LayoutParams webLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        webContainer.setLayoutParams(webLp);
        root.addView(webContainer);
        newBrowserTab(null);

        // Barra inferior compacta: atrás, adelante, inicio, favorito,
        // pestañas y menú. La página se queda con casi toda la pantalla.
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER);
        bottomBar.setPadding(dp(8), dp(2), dp(8), dp(2));
        bottomBar.setBackgroundColor(Color.parseColor("#161617"));
        browserBackButton = browserIconButton("‹", "Atrás", 30);
        browserBackButton.setOnClickListener(v -> {
            if (webView.canGoBack()) webView.goBack();
        });
        bottomBar.addView(browserBackButton);
        browserForwardButton = browserIconButton("›", "Adelante", 30);
        browserForwardButton.setOnClickListener(v -> {
            if (webView.canGoForward()) webView.goForward();
        });
        bottomBar.addView(browserForwardButton);
        Button homeButton = browserIconButton("⌂", "Inicio del navegador", 22);
        homeButton.setOnClickListener(v -> loadBrowserHome());
        bottomBar.addView(homeButton);
        browserStarButton = browserIconButton("☆", "Guardar favorito", 24);
        browserStarButton.setOnClickListener(v -> saveFavorite());
        bottomBar.addView(browserStarButton);
        tabsButtonBottom = browserIconButton("▢\n1", "Pestañas: 1 abierta", 12);
        tabsButtonBottom.setLineSpacing(0, 0.85f);
        tabsButtonBottom.setOnClickListener(v -> showBrowserTabs());
        bottomBar.addView(tabsButtonBottom);
        Button bottomMenu = browserIconButton("⋮", "Menú del navegador", 24);
        bottomMenu.setOnClickListener(v -> showBrowserMenu());
        bottomBar.addView(bottomMenu);
        for (int i = 0; i < bottomBar.getChildCount(); i++) {
            bottomBar.getChildAt(i).setLayoutParams(
                    new LinearLayout.LayoutParams(0, dp(52), 1f));
        }
        root.addView(bottomBar);
        updateBrowserChrome("");
        return root;
    }

    private void loadBrowserHome() {
        if (webView == null) return;
        String home = "<html><head><meta name='viewport' "
                + "content='width=device-width, initial-scale=1'></head>"
                + "<body style='background:#0E0E11;color:#fff;"
                + "font-family:sans-serif;text-align:center;"
                + "padding:52px 24px'>"
                + "<div style='width:84px;height:84px;margin:0 auto;"
                + "border-radius:50%;background:#3A2F10;"
                + "line-height:84px;font-size:40px'>🛡</div>"
                + "<div style='font-size:54px;font-weight:700;"
                + "margin:18px 0 2px'>" + fmt(browserBlocked) + "</div>"
                + "<div style='color:#B9B9C0;font-size:14px'>anuncios y "
                + "rastreadores bloqueados en el navegador</div>"
                + "<div style='display:inline-block;margin-top:18px;"
                + "background:#1C1C20;border:1px solid #34343B;"
                + "border-radius:999px;padding:10px 18px;"
                + "color:#F2D57E;font-size:14px'>💾 "
                + SavingsPolicy.formatData(browserBlocked)
                + " · ⏱ " + SavingsPolicy.formatTime(browserBlocked)
                + " ahorrados (estimado)</div>"
                + "<h1 style='color:#fff;font-size:23px;margin:38px 0 6px'>"
                + "Navegador NavBLOK</h1>"
                + "<p style='color:#B9B9C0;line-height:1.5'>Navega sin "
                + "anuncios ni rastreadores.<br>100% gratis, sin pagos.</p>"
                + (privateMode
                    ? "<p style='color:#F2D57E'>🕶 Modo privado encendido: "
                      + "no se guarda historial, cookies ni caché. Al salir "
                      + "se borra todo.</p>"
                    : "")
                + "<p style='color:#8E8E96'>Escribe arriba un sitio o lo que "
                + "quieras buscar.</p></body></html>";
        webView.loadDataWithBaseURL("about:blank", home,
                "text/html", "utf-8", null);
        if (urlInput != null) urlInput.setText("");
        currentPageTitle = "";
        BrowserTab tab = activeTab();
        if (tab != null) tab.title = "";
        updateBrowserChrome("");
    }

    /** Borra cookies, historial, caché, formularios y almacenamiento web. */
    private void clearBrowserData() {
        try {
            for (BrowserTab t : browserTabs) {
                t.view.clearCache(true);
                t.view.clearHistory();
                t.view.clearFormData();
                t.view.clearSslPreferences();
            }
            android.webkit.CookieManager cm =
                    android.webkit.CookieManager.getInstance();
            cm.removeAllCookies(null);
            cm.flush();
            android.webkit.WebStorage.getInstance().deleteAllData();
        } catch (Exception ignored) {}
    }

    private void confirmClearBrowserData() {
        new AlertDialog.Builder(this)
                .setTitle("Borrar datos del navegador")
                .setMessage("Se borran cookies, historial, caché y datos "
                        + "de sitios del navegador NavBLOK. "
                        + "Tu contador y ajustes no se tocan.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Borrar", (d, w) -> {
                    Prefs.clearHistory(this);
                    clearBrowserData();
                    loadBrowserHome();
                    Toast.makeText(this, "Datos del navegador borrados",
                            Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    /**
     * Modo privado: al entrar y al salir se limpia todo; mientras está
     * encendido no se usa caché en disco ni almacenamiento web, así que
     * no queda historial, cookies ni caché guardados.
     */
    private void setPrivateMode(boolean on) {
        privateMode = on;
        clearBrowserData();
        // Cerrar todas las pestañas: nada de la sesión anterior
        // resucita al entrar o salir del modo privado.
        for (BrowserTab t : browserTabs) {
            try {
                if (t.view.getParent() != null) {
                    ((ViewGroup) t.view.getParent()).removeView(t.view);
                }
                t.view.stopLoading();
                t.view.destroy();
            } catch (Exception ignored) {}
        }
        browserTabs.clear();
        activeTabIndex = 0;
        newBrowserTab(null);
        Toast.makeText(this, on
                ? "Modo privado encendido: no se guarda nada"
                : "Modo privado apagado: datos borrados",
                Toast.LENGTH_LONG).show();
    }

    private void openBrowserInput() {
        String url = NetPolicy.normalizeBrowserInput(
                urlInput.getText().toString(), Prefs.searchIndex(this));
        if (url == null) {
            Toast.makeText(this, "Escribe un sitio o una búsqueda",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        webView.loadUrl(url);
    }

    // ---------- Complementos propios: gratis, sin tienda ----------
    private void runPageScript(String script) {
        if (webView == null || script == null) return;
        try {
            webView.evaluateJavascript(script, null);
        } catch (Exception ignored) {
            // Un script que falle nunca debe tumbar la app.
        }
    }

    private void applyAddonsToPage() {
        applyAddonsToPage(webView);
    }

    private void applyAddonsToPage(WebView view) {
        if (view == null) return;
        try {
            view.evaluateJavascript(BrowserAddons.applyOnLoadScript(
                    Prefs.addonDarkMode(this), Prefs.addonHideAdGaps(this),
                    Prefs.addonFastAds(this),
                    Prefs.addonCookieConsent(this)), null);
        } catch (Exception ignored) {}
    }

    private Switch addonSwitch(LinearLayout box, String title, String desc,
                               boolean checked,
                               android.widget.CompoundButton.OnCheckedChangeListener listener) {
        TextView t = text(title, 16, Color.WHITE, true);
        t.setPadding(0, dp(14), 0, 0);
        box.addView(t);
        box.addView(hint(desc));
        Switch sw = new Switch(this);
        sw.setText(checked ? "Encendido" : "Apagado");
        sw.setTextColor(GOLD_LIGHT);
        sw.setChecked(checked);
        styleSwitch(sw);
        sw.setOnCheckedChangeListener((button, isChecked) -> {
            button.setText(isChecked ? "Encendido" : "Apagado");
            listener.onCheckedChanged(button, isChecked);
        });
        box.addView(sw);
        return sw;
    }

    private void showAddons() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(8), dp(22), dp(16));
        box.addView(hint("Poderes extra para el navegador, hechos en "
                + "NavBLOK. Gratis y sin tienda de extensiones."));

        addonSwitch(box, "⚡ Anuncios rapidísimos",
                "En videos web, si sale un anuncio lo silencia, lo pone "
                + "rapidísimo y pulsa Saltar cuando se puede. Al terminar "
                + "vuelve a la velocidad y volumen normales. Solo en el "
                + "navegador de NavBLOK, no en apps oficiales.",
                Prefs.addonFastAds(this), (button, checked) -> {
                    Prefs.setAddonFastAds(this, checked);
                    runPageScript(BrowserAddons.fastAdsScript(checked));
                });

        addonSwitch(box, "🍪 Quitar avisos de cookies",
                "Esconde los avisos de cookies que tapan la página. "
                + "Solo los esconde: no acepta nada por ti.",
                Prefs.addonCookieConsent(this), (button, checked) -> {
                    Prefs.setAddonCookieConsent(this, checked);
                    runPageScript(BrowserAddons.cookieConsentScript(checked));
                });

        addonSwitch(box, "🌙 Modo oscuro en páginas",
                "Oscurece las páginas blancas para cuidar tus ojos. "
                + "Se aplica al cargar y se quita al apagarlo.",
                Prefs.addonDarkMode(this), (button, checked) -> {
                    Prefs.setAddonDarkMode(this, checked);
                    runPageScript(BrowserAddons.darkModeScript(checked));
                });

        addonSwitch(box, "🧹 Quitar huecos de anuncios",
                "Esconde los espacios vacíos donde iban anuncios "
                + "bloqueados, para que la página se vea limpia.",
                Prefs.addonHideAdGaps(this), (button, checked) -> {
                    Prefs.setAddonHideAdGaps(this, checked);
                    runPageScript(BrowserAddons.hideAdGapsScript(checked));
                });

        TextView speedTitle = text("⏩ Velocidad de video", 16, Color.WHITE, true);
        speedTitle.setPadding(0, dp(14), 0, 0);
        box.addView(speedTitle);
        box.addView(hint("Acelera los videos de la página abierta."));
        LinearLayout speedRow = new LinearLayout(this);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        Button[] speedButtons = new Button[BrowserAddons.VIDEO_SPEED_LABELS.length];
        for (int i = 0; i < speedButtons.length; i++) {
            final int idx = i;
            Button b = goldButton(BrowserAddons.VIDEO_SPEED_LABELS[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.topMargin = dp(8);
            if (i > 0) lp.leftMargin = dp(8);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                Prefs.setAddonVideoSpeedIndex(this, idx);
                for (int j = 0; j < speedButtons.length; j++) {
                    speedButtons[j].setText((j == idx ? "● " : "")
                            + BrowserAddons.VIDEO_SPEED_LABELS[j]);
                }
                applyVideoSpeed();
            });
            speedButtons[i] = b;
            speedRow.addView(b);
        }
        int selectedSpeed = Prefs.addonVideoSpeedIndex(this);
        speedButtons[selectedSpeed].setText("● "
                + BrowserAddons.VIDEO_SPEED_LABELS[selectedSpeed]);
        box.addView(speedRow);

        Button translate = goldButton("🌎 Traducir esta página");
        translate.setOnClickListener(v -> {
            // Cerrar primero: si no, el diálogo tapa el resultado.
            if (addonsDialog != null) addonsDialog.dismiss();
            translateCurrentPage();
        });
        box.addView(translate);
        box.addView(hint("Abre la página en el traductor web público de "
                + "Google para leerla en español. La dirección se manda a "
                + "ese traductor; páginas con sesión pueden no traducirse."));

        Button reader = goldButton("📖 Lector limpio");
        reader.setOnClickListener(v -> {
            if (addonsDialog != null) addonsDialog.dismiss();
            openCleanReader();
        });
        box.addView(reader);
        box.addView(hint("Muestra solo el texto del artículo, grande y "
                + "legible, sin menús ni anuncios."));

        scroll.addView(box);
        addonsDialog = new AlertDialog.Builder(this)
                .setTitle("🧩 Complementos de NavBLOK")
                .setView(scroll)
                .setPositiveButton("Listo", null)
                .show();
        if (addonsDialog.getWindow() != null) {
            addonsDialog.getWindow().setBackgroundDrawable(
                    rounded(Color.parseColor("#1E1E22"), 28, CARD_STROKE, 1));
        }
    }

    private void applyVideoSpeed() {
        double rate = BrowserAddons.VIDEO_SPEEDS[
                Prefs.addonVideoSpeedIndex(this)];
        if (webView == null) return;
        try {
            webView.evaluateJavascript(
                    BrowserAddons.videoSpeedScript(rate), result -> {
                        int count = 0;
                        try {
                            count = Integer.parseInt(
                                    BrowserAddons.decodeJsStringResult(result));
                        } catch (Exception ignored) {}
                        Toast.makeText(this, count > 0
                                ? "Video a " + BrowserAddons.VIDEO_SPEED_LABELS[
                                        Prefs.addonVideoSpeedIndex(this)]
                                : "No hay video en esta página",
                                Toast.LENGTH_SHORT).show();
                    });
        } catch (Exception ignored) {}
    }

    private void translateCurrentPage() {
        String current = webView == null ? null : webView.getUrl();
        String translated = BrowserAddons.translateUrl(current);
        if (translated == null) {
            Toast.makeText(this, "Abre primero una página para traducirla",
                    Toast.LENGTH_LONG).show();
            return;
        }
        webView.loadUrl(translated);
    }

    private void openCleanReader() {
        String current = webView == null ? null : webView.getUrl();
        if (NetPolicy.browserHost(current) == null) {
            Toast.makeText(this, "Abre primero un artículo para leerlo limpio",
                    Toast.LENGTH_LONG).show();
            return;
        }
        try {
            webView.evaluateJavascript(
                    BrowserAddons.readerExtractScript(), result -> {
                        String extracted =
                                BrowserAddons.decodeJsStringResult(result);
                        webView.loadDataWithBaseURL("about:blank",
                                BrowserAddons.readerHtml(extracted),
                                "text/html", "utf-8", null);
                    });
        } catch (Exception ignored) {
            Toast.makeText(this, "No se pudo abrir el lector en esta página",
                    Toast.LENGTH_LONG).show();
        }
    }

    /** Descarga si es archivo directo público; si no, avisa en simple. */


    // ---------- Actualización de la app desde GitHub ----------
    private void checkAppUpdate(final boolean manual) {
        if (manual) Toast.makeText(this, "Buscando actualización…",
                Toast.LENGTH_SHORT).show();
        AppUpdater.checkAsync(this, (checked, tag, apk) -> runOnUiThread(() -> {
            refreshUpdateCard();
            if (!manual) return;
            if (!checked) {
                Toast.makeText(this, "No se pudo revisar. Revisa tu internet.",
                        Toast.LENGTH_LONG).show();
            } else if (V3Policy.isNewer(tag,
                    AppUpdater.currentVersion(this))) {
                Toast.makeText(this, "Hay una versión nueva: " + tag
                        + ". Toca Descargar e instalar.",
                        Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "Ya tienes la versión más nueva ("
                        + AppUpdater.currentVersion(this) + ")",
                        Toast.LENGTH_LONG).show();
            }
        }));
    }

    private void refreshUpdateCard() {
        String latest = Prefs.latestVersion(this);
        String current = AppUpdater.currentVersion(this);
        int state = V3Policy.updateUiState(latest, current,
                Prefs.latestApkUrl(this));
        boolean newer = state > 0;
        String msg = newer
                ? "NavBLOK " + latest.replace("v", "")
                        + " ya está lista. Tienes la " + current
                        + ". Un toque y se descarga e instala."
                : "Tienes la versión " + current + ".";
        if (updateCard != null) {
            updateCard.setVisibility(newer ? View.VISIBLE : View.GONE);
            if (newer) updateText.setText(msg);
            if (!updateDownloading) {
                updateAppButton.setText(state == 1
                        ? "⬇  Descargar e instalar"
                        : "⬇  Abrir página de descarga");
            }
        }
        if (settingsUpdateText != null) {
            settingsUpdateText.setText(msg);
            settingsUpdateButton.setVisibility(newer ? View.VISIBLE : View.GONE);
            settingsReleaseButton.setVisibility(newer ? View.VISIBLE : View.GONE);
            if (!updateDownloading) {
                settingsUpdateButton.setText(state == 1
                        ? "⬇  Descargar e instalar"
                        : "⬇  Abrir página de descarga");
            }
        }
    }

    private void openReleasePage() {
        String url = V3Policy.releasePageUrl(Prefs.latestVersion(this));
        if (url == null) {
            url = "https://github.com/Edgarftnx00/navblok/releases";
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo abrir. Entra a tu GitHub.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void setUpdateUiDownloading(boolean downloading, int percent) {
        updateDownloading = downloading;
        Button[] buttons = {updateAppButton, settingsUpdateButton};
        for (Button b : buttons) {
            if (b == null) continue;
            b.setEnabled(!downloading);
            b.setText(downloading
                    ? (percent >= 0 ? "Descargando… " + percent + "%"
                            : "Descargando…")
                    : "⬇  Descargar e instalar");
        }
        ProgressBar[] bars = {updateProgress, settingsUpdateProgress};
        for (ProgressBar bar : bars) {
            if (bar == null) continue;
            bar.setVisibility(downloading ? View.VISIBLE : View.GONE);
            bar.setIndeterminate(downloading && percent < 0);
            if (percent >= 0) bar.setProgress(percent);
        }
    }

    private void downloadAndInstallUpdate() {
        if (updateDownloading) return;
        String apkUrl = Prefs.latestApkUrl(this);
        int state = V3Policy.updateUiState(Prefs.latestVersion(this),
                AppUpdater.currentVersion(this), apkUrl);
        if (state == 0) {
            Toast.makeText(this, "Primero toca Buscar actualización",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (state == 2) { openReleasePage(); return; }
        // Android pide permiso para instalar desde NavBLOK, una sola vez.
        if (Build.VERSION.SDK_INT >= 26
                && !getPackageManager().canRequestPackageInstalls()) {
            pendingUpdateAfterPermission = true;
            new AlertDialog.Builder(this)
                    .setTitle("Permiso para instalar")
                    .setMessage("Android te va a pedir permitir que NavBLOK "
                            + "instale su actualización. Actívalo y al volver "
                            + "la descarga sigue sola.")
                    .setNegativeButton("Ahora no",
                            (d, w) -> pendingUpdateAfterPermission = false)
                    .setPositiveButton("Abrir ajustes", (d, w) -> {
                        try {
                            startActivity(new Intent(
                                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception ignored) {}
                    })
                    .show();
            return;
        }
        setUpdateUiDownloading(true, -1);
        new Thread(() -> {
            String error = null;
            try {
                java.io.File dest = new java.io.File(getCacheDir(), "NavBLOK.apk");
                java.net.HttpURLConnection conn = (java.net.HttpURLConnection)
                        new java.net.URL(apkUrl).openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(60000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "NavBLOK/4.0 (Android)");
                if (conn.getResponseCode() != 200) {
                    throw new Exception("HTTP " + conn.getResponseCode());
                }
                long total = conn.getContentLengthLong();
                long done = 0;
                int lastPercent = -1;
                try (java.io.InputStream in = conn.getInputStream();
                     java.io.FileOutputStream out =
                             new java.io.FileOutputStream(dest)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        done += n;
                        int percent = V3Policy.downloadPercent(done, total);
                        if (percent != lastPercent) {
                            lastPercent = percent;
                            final int fp = percent;
                            runOnUiThread(() -> setUpdateUiDownloading(true, fp));
                        }
                    }
                }
                if (dest.length() < 100000) throw new Exception("incompleta");
            } catch (Exception e) {
                error = "No se pudo descargar. Revisa tu internet.";
            }
            final String err = error;
            runOnUiThread(() -> {
                setUpdateUiDownloading(false, -1);
                refreshUpdateCard();
                if (err != null) {
                    new AlertDialog.Builder(this)
                            .setTitle("No se descargó")
                            .setMessage(err)
                            .setNegativeButton("Ver en GitHub",
                                    (d, w) -> openReleasePage())
                            .setPositiveButton("Reintentar",
                                    (d, w) -> downloadAndInstallUpdate())
                            .show();
                    return;
                }
                try {
                    Uri uri = Uri.parse("content://" + ApkProvider.AUTHORITY
                            + "/NavBLOK.apk");
                    Intent install = new Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri,
                                    "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    | Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(install);
                } catch (Exception e) {
                    new AlertDialog.Builder(this)
                            .setTitle("Descargada")
                            .setMessage("Android no abrió el instalador. "
                                    + "Bájala de tu GitHub.")
                            .setNegativeButton("Cerrar", null)
                            .setPositiveButton("Ver en GitHub",
                                    (d, w) -> openReleasePage())
                            .show();
                }
            });
        }, "navblok-download-update").start();
    }

    // ---------- Favoritos e historial ----------
    private void saveFavorite() {
        String url = webView == null ? null : webView.getUrl();
        if (!V3Policy.isSavableUrl(url)) {
            Toast.makeText(this, "Abre primero una página para guardarla",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (privateMode) {
            Toast.makeText(this, "En modo privado no se guarda nada",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        Prefs.setFavorites(this, V3Policy.addEntry(
                Prefs.favorites(this), currentPageTitle, url, 100));
        Toast.makeText(this, "⭐ Guardado en favoritos", Toast.LENGTH_SHORT).show();
        updateBrowserChrome(url);
    }

    private void showSavedList(final boolean favorites) {
        final java.util.List<String[]> entries = V3Policy.parseEntries(
                favorites ? Prefs.favorites(this) : Prefs.history(this));
        if (entries.isEmpty()) {
            Toast.makeText(this, favorites
                    ? "Todavía no tienes favoritos. Toca ☆ en una página."
                    : "Sin historial todavía.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        String[] labels = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            labels[i] = entries.get(i)[0] + "\n" + entries.get(i)[1];
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(favorites ? "⭐ Favoritos" : "🕘 Historial")
                .setItems(labels, (d, which) -> {
                    showTab(1);
                    webView.loadUrl(entries.get(which)[1]);
                })
                .setNegativeButton("Cerrar", null);
        if (!favorites) {
            builder.setNeutralButton("Borrar historial", (d, w) -> {
                Prefs.clearHistory(this);
                Toast.makeText(this, "Historial borrado", Toast.LENGTH_SHORT).show();
            });
        } else {
            builder.setNeutralButton("Quitar uno…", (d, w) -> {
                String[] urls = new String[entries.size()];
                for (int i = 0; i < entries.size(); i++) urls[i] = entries.get(i)[0];
                new AlertDialog.Builder(this)
                        .setTitle("Quitar de favoritos")
                        .setItems(urls, (d2, which) -> {
                            Prefs.setFavorites(this, V3Policy.removeEntry(
                                    Prefs.favorites(this), entries.get(which)[1]));
                            Toast.makeText(this, "Quitado de favoritos",
                                    Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Cancelar", null)
                        .show();
            });
        }
        builder.show();
    }


    /** Columna de estadística limpia: cifra blanca completa arriba,
     *  etiqueta chica abajo. Sin cajita interior que robe ancho:
     *  cada columna usa todo su tercio y el tamaño sale de
     *  NumberFit, así nunca se corta ni se parte. */
    private TextView statBox(LinearLayout row, String label) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(2), dp(10), dp(2), dp(6));
        TextView value = text("0", 22, Color.WHITE, true);
        value.setGravity(Gravity.CENTER);
        autoSizeNumber(value, 13, 22);
        box.addView(value);
        TextView name = text(label.toUpperCase(Locale.US), 11, GRAY_TEXT, true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(4), 0, 0);
        name.setSingleLine(true);
        name.setEllipsize(null);
        box.addView(name);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(box, lp);
        return value;
    }

    private TextView savingsBox(LinearLayout row, String label) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(6), dp(14), dp(6), dp(14));
        box.setBackground(rounded(SURFACE_2, 20, CARD_STROKE, 1));
        TextView value = text("0", 24, GOLD_LIGHT, true);
        value.setGravity(Gravity.CENTER);
        value.setSingleLine(true);
        value.setEllipsize(null);
        box.addView(value);
        TextView name = text(label, 12, GRAY_TEXT, true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(5), 0, 0);
        box.addView(name);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(5);
        lp.rightMargin = dp(5);
        row.addView(box, lp);
        return value;
    }

    // ---------- Registro y estadísticas ----------
    private LinearLayout buildLog() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout statsCard = card();
        statsCard.addView(cardTitle("🛡", "Estadísticas"));
        LinearLayout statRow = new LinearLayout(this);
        statRow.setOrientation(LinearLayout.HORIZONTAL);
        statRow.setPadding(0, dp(10), 0, 0);
        statToday = statBox(statRow, "Hoy");
        statWeek = statBox(statRow, "Semana");
        statTotal = statBox(statRow, "Total");
        statsCard.addView(statRow);
        root.addView(statsCard);

        // Datos y tiempo ahorrados (estimado honesto, v4.0).
        LinearLayout savingsCard = card();
        savingsCard.addView(cardTitle("💾", "Lo que te has ahorrado"));
        LinearLayout savingsRow = new LinearLayout(this);
        savingsRow.setOrientation(LinearLayout.HORIZONTAL);
        savingsRow.setPadding(0, dp(12), 0, 0);
        savingsDataText = savingsBox(savingsRow, "💾 Datos (estimado)");
        savingsTimeText = savingsBox(savingsRow, "⏱ Tiempo (estimado)");
        savingsCard.addView(savingsRow);
        savingsCard.addView(hint("Estimado: cada anuncio o rastreador "
                + "bloqueado cuenta como unos 30 KB y un cuarto de "
                + "segundo que no bajaste ni esperaste."));
        root.addView(savingsCard);

        // Deshacer tras bloquear/permitir un dominio tocándolo.
        undoCard = card();
        undoCard.setBackground(rounded(GOLD_SOFT, 20, GOLD_DARK, 1));
        undoCard.setVisibility(View.GONE);
        undoText = text("", 14, Color.WHITE, true);
        undoCard.addView(undoText);
        Button undoButton = goldButton("↩  Deshacer");
        undoButton.setOnClickListener(v -> {
            if (undoAction != null) undoAction.run();
            undoAction = null;
            undoCard.setVisibility(View.GONE);
            lastUiState = "";
            refresh();
        });
        undoCard.addView(undoButton);
        root.addView(undoCard);

        LinearLayout topCard = card();
        topCard.addView(cardTitle("🏆", "Lo que más se bloquea (en total)"));
        topBox = new LinearLayout(this);
        topBox.setOrientation(LinearLayout.VERTICAL);
        topBox.setPadding(0, dp(8), 0, 0);
        topCard.addView(topBox);
        root.addView(topCard);

        LinearLayout logCard = card();
        logCard.addView(cardTitle("🕘", "Actividad reciente"));
        logCard.addView(hint("🚫 bloqueado   ·   ✓ permitido   ·   toca un sitio para bloquearlo o permitirlo"));
        logSearch = new EditText(this);
        logSearch.setHint("🔍  Buscar un sitio…");
        styleInput(logSearch);
        logSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                lastUiState = "";
                refresh();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        logCard.addView(logSearch);
        logBox = new LinearLayout(this);
        logBox.setOrientation(LinearLayout.VERTICAL);
        logBox.setPadding(0, dp(8), 0, 0);
        logCard.addView(logBox);
        root.addView(logCard);
        return root;
    }

    private String logFilter() {
        return logSearch == null ? "" : logSearch.getText().toString().trim();
    }

    private String logString() {
        List<QueryLog.Entry> entries = QueryLog.snapshot(this, logFilter());
        StringBuilder sb = new StringBuilder();
        for (QueryLog.Entry e : entries) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(e.blocked ? "🚫 " : "✓  ")
                    .append(e.time).append("  ").append(e.domain);
        }
        return sb.toString();
    }

    /** Fila alineada de Registro: izquierda flexible, derecha fija. */
    private LinearLayout logRow(String left, String middle, String right) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(7), dp(10), dp(7));
        row.setMinimumHeight(dp(48));
        if (left != null) {
            TextView l = text(left, 13, GRAY_TEXT, false);
            l.setSingleLine(true);
            row.addView(l);
        }
        TextView m = text(middle, 13, Color.WHITE, false);
        m.setSingleLine(true);
        m.setEllipsize(TextUtils.TruncateAt.END);
        m.setPadding(dp(8), 0, dp(8), 0);
        row.addView(m, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (right != null) {
            TextView r = text(right, 13, GOLD_LIGHT, true);
            r.setSingleLine(true);
            r.setGravity(Gravity.END);
            row.addView(r);
        }
        return row;
    }

    private void buildTopRows() {
        if (topBox == null) return;
        topBox.removeAllViews();
        List<String[]> pairs = Stats.topBlockedPairs(this, 10);
        if (pairs.isEmpty()) {
            topBox.addView(hint("Todavía nada."));
            return;
        }
        for (int i = 0; i < pairs.size(); i++) {
            int count = 0;
            try { count = Integer.parseInt(pairs.get(i)[1]); }
            catch (Exception ignored) {}
            LinearLayout row = logRow((i + 1) + ".", pairs.get(i)[0],
                    "×" + fmt(count) + "  ›");
            makeDomainRowClickable(row, pairs.get(i)[0]);
            topBox.addView(row);
        }
    }

    private void buildLogRows() {
        if (logBox == null) return;
        logBox.removeAllViews();
        List<QueryLog.Entry> entries = QueryLog.snapshot(this, logFilter());
        if (entries.isEmpty()) {
            if (!logFilter().isEmpty()) {
                logBox.addView(hint("Ningún sitio coincide con tu búsqueda."));
                return;
            }
            // Respaldo tras actualizar de v3.6: el registro nuevo aún
            // no tiene entradas, pero Stats sí guardó los últimos
            // bloqueados. Mostrarlos en vez de "nada" con conteo > 0.
            String last = Stats.lastBlocked(this);
            if (last != null && !last.trim().isEmpty()) {
                for (String line : last.split("\n")) {
                    String t = line.trim();
                    int sp = t.indexOf("  ");
                    if (sp > 0) {
                        String domain = t.substring(sp).trim();
                        LinearLayout row = logRow(
                                "🚫 " + t.substring(0, sp), domain, "›");
                        makeDomainRowClickable(row, domain);
                        logBox.addView(row);
                    } else if (!t.isEmpty()) {
                        LinearLayout row = logRow("🚫", t, "›");
                        makeDomainRowClickable(row, t);
                        logBox.addView(row);
                    }
                }
                return;
            }
            logBox.addView(hint("Nada por aquí todavía. Enciende el bloqueador."));
            return;
        }
        for (QueryLog.Entry e : entries) {
            LinearLayout row = logRow(
                    (e.blocked ? "🚫 " : "✓  ") + e.time, e.domain, "›");
            makeDomainRowClickable(row, e.domain);
            logBox.addView(row);
        }
    }

    /** Fila del Registro tocable: bloquear/permitir al instante. */
    private void makeDomainRowClickable(LinearLayout row, String domain) {
        row.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.parseColor("#44D4AF37")),
                rounded(Color.TRANSPARENT, 14, Color.TRANSPARENT, 0),
                rounded(Color.WHITE, 14, Color.WHITE, 0)));
        row.setContentDescription(domain
                + ". Toca para bloquearlo o permitirlo");
        row.setOnClickListener(v -> showDomainAction(domain));
    }

    private void showDomainAction(String rawDomain) {
        String domain = Prefs.normalize(rawDomain);
        if (domain == null) return;
        BlockList.reloadWhitelist(this);
        boolean blocked = BlockList.get().isBlocked(domain)
                || BlockList.get().isCasinoBlocked(domain);
        boolean protectedRoot = V3Policy.isProtectedDomain(domain);
        // Un subdominio de anuncios de una raíz protegida (p. ej. los
        // anuncios de Draftea) sí se puede permitir; el núcleo no se
        // puede bloquear.
        boolean protectedForAction = protectedRoot && !blocked;
        boolean userBlocked = BlockList.get().isUserBlocked(domain);
        boolean userAllowed = BlockList.get().isUserAllowed(domain);
        int offer = DomainActionPolicy.offer(blocked, protectedForAction);
        String message = DomainActionPolicy.stateLabel(
                blocked, protectedForAction, userBlocked, userAllowed);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(domain)
                .setMessage(message)
                .setNegativeButton("Cancelar", null);
        if (offer == DomainActionPolicy.OFFER_BLOCK) {
            builder.setMessage(message + "\n\nSi lo bloqueas, este sitio "
                    + "y sus subdominios dejarán de cargar en tus apps "
                    + "y en el navegador NavBLOK.");
            builder.setPositiveButton("Bloquear", (d, w) -> {
                boolean wasAllowed = Prefs.whitelist(this).contains(domain);
                if (wasAllowed) Prefs.removeWhitelist(this, domain);
                Prefs.addUserBlocked(this, domain);
                showUndo("🚫 Bloqueado: " + domain, () -> {
                    Prefs.removeUserBlocked(this, domain);
                    if (wasAllowed) Prefs.addWhitelist(this, domain);
                });
            });
        } else if (offer == DomainActionPolicy.OFFER_ALLOW) {
            builder.setMessage(message + "\n\nSi lo permites, este sitio "
                    + "y sus subdominios pasarán aunque estén en las listas.");
            builder.setPositiveButton("Permitir", (d, w) -> {
                boolean wasBlocked = Prefs.userBlocked(this).contains(domain);
                boolean wasAllowed = Prefs.whitelist(this).contains(domain);
                if (wasBlocked) Prefs.removeUserBlocked(this, domain);
                Prefs.addWhitelist(this, domain);
                showUndo("✓ Permitido: " + domain, () -> {
                    if (!wasAllowed) Prefs.removeWhitelist(this, domain);
                    if (wasBlocked) Prefs.addUserBlocked(this, domain);
                });
            });
        } else {
            builder.setPositiveButton("Entendido", null);
        }
        AlertDialog dialog = builder.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    rounded(Color.parseColor("#1E1E22"), 28, CARD_STROKE, 1));
        }
    }

    private void showUndo(String message, Runnable undo) {
        undoAction = undo;
        if (undoCard != null && undoText != null) {
            undoText.setText(message);
            undoCard.setVisibility(View.VISIBLE);
            final Runnable mine = undo;
            handler.postDelayed(() -> {
                if (undoAction == mine) {
                    undoAction = null;
                    undoCard.setVisibility(View.GONE);
                }
            }, 12000);
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        lastUiState = "";
        refresh();
    }

    // ---------- Ajustes ----------
    private LinearLayout buildSettings() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // App: versión y actualización desde GitHub
        LinearLayout appCard = card();
        appCard.addView(cardTitle("🚀", "NavBLOK "
                + AppUpdater.currentVersion(this)));
        appCard.addView(hint("Actualización desde la app: un toque descarga "
                + "la versión nueva de tu GitHub y abre el instalador de "
                + "Android. Nunca se instala en silencio."));
        settingsUpdateText = hint("");
        appCard.addView(settingsUpdateText);
        settingsUpdateButton = goldButton("⬇  Descargar e instalar");
        settingsUpdateButton.setVisibility(View.GONE);
        settingsUpdateButton.setOnClickListener(v -> downloadAndInstallUpdate());
        appCard.addView(settingsUpdateButton);
        settingsUpdateProgress = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        settingsUpdateProgress.setMax(100);
        settingsUpdateProgress.setVisibility(View.GONE);
        appCard.addView(settingsUpdateProgress);
        Button checkUpdate = goldButton("Buscar actualización");
        checkUpdate.setOnClickListener(v -> checkAppUpdate(true));
        appCard.addView(checkUpdate);
        settingsReleaseButton = goldButton("Ver en GitHub");
        settingsReleaseButton.setVisibility(View.GONE);
        settingsReleaseButton.setOnClickListener(v -> openReleasePage());
        appCard.addView(settingsReleaseButton);
        root.addView(appCard);

        // Seguridad anti-phishing/minería
        LinearLayout secCard = card();
        LinearLayout secRow = new LinearLayout(this);
        secRow.setOrientation(LinearLayout.HORIZONTAL);
        secRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView secLabel = text("🛡  Anti-phishing y anti-minería", 16, Color.WHITE, true);
        secRow.addView(secLabel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Switch secSwitch = new Switch(this);
        styleSwitch(secSwitch);
        secSwitch.setChecked(Prefs.securityOn(this));
        secSwitch.setOnCheckedChangeListener((b, checked) -> {
            Prefs.setSecurityOn(this, checked);
            Toast.makeText(this, checked
                    ? "Seguridad encendida: sitios falsos y minería bloqueados"
                    : "Seguridad apagada", Toast.LENGTH_LONG).show();
        });
        secRow.addView(secSwitch);
        secCard.addView(secRow);
        secCard.addView(hint("Bloquea sitios falsos que roban contraseñas y "
                + "páginas que minan con tu teléfono. Bancos y redes nunca "
                + "se bloquean por esta lista."));
        root.addView(secCard);

        // Listas
        LinearLayout listCard = card();
        listCard.addView(cardTitle("📋", "Listas"));
        listCard.addView(hint("Los sitios de anuncios que se bloquean. Se actualizan solas cada semana."));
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
        // Bloqueo completo + aprendizaje local (v3.4)
        LinearLayout fullRow = new LinearLayout(this);
        fullRow.setOrientation(LinearLayout.HORIZONTAL);
        fullRow.setGravity(Gravity.CENTER_VERTICAL);
        fullRow.setPadding(0, dp(10), 0, 0);
        TextView fullLabel = text("🛡️  Bloqueo completo", 16, Color.WHITE, true);
        fullRow.addView(fullLabel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Switch fullSwitch = new Switch(this);
        styleSwitch(fullSwitch);
        fullSwitch.setChecked(Prefs.fullBlockOn(this));
        fullSwitch.setOnCheckedChangeListener((b, checked) -> {
            Prefs.setFullBlockOn(this, checked);
            // v3.7: el cambio aplica al instante. Apagar baja a la
            // lista ligera ya (antes no hacía nada); encender usa la
            // grande guardada mientras se actualiza en línea.
            new Thread(() -> {
                BlockList.get().reload(this);
                runOnUiThread(() -> {
                    lastUiState = "";
                    refresh();
                    Toast.makeText(this, checked
                            ? "Bloqueo completo encendido: "
                                    + fmt(BlockList.get().size())
                                    + " sitios. Actualizando listas grandes…"
                            : "Bloqueo normal: lista ligera de "
                                    + fmt(BlockList.get().size()) + " sitios.",
                            Toast.LENGTH_LONG).show();
                });
            }, "egx-list-reload").start();
            if (checked) ListUpdater.updateAsync(this, (ok, msg) ->
                    runOnUiThread(() -> { lastUiState = ""; refresh(); }));
        });
        fullRow.addView(fullSwitch);
        listCard.addView(fullRow);
        listCard.addView(hint("Usa las listas públicas más grandes (cientos de miles de sitios de anuncios, casinos y apuestas). Se descargan en tu teléfono; bancos, redes y gobierno nunca se bloquean."));
        LinearLayout learnRow = new LinearLayout(this);
        learnRow.setOrientation(LinearLayout.HORIZONTAL);
        learnRow.setGravity(Gravity.CENTER_VERTICAL);
        learnRow.setPadding(0, dp(10), 0, 0);
        TextView learnLabel = text("🧠  Aprender solo", 16, Color.WHITE, true);
        learnRow.addView(learnLabel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Switch learnSwitch = new Switch(this);
        styleSwitch(learnSwitch);
        learnSwitch.setChecked(Prefs.learnOn(this));
        learnSwitch.setOnCheckedChangeListener((b, checked) -> {
            Prefs.setLearnOn(this, checked);
            Toast.makeText(this, checked
                    ? "NavBLOK aprende en tu teléfono. Nada se manda a internet."
                    : "Aprendizaje apagado.", Toast.LENGTH_LONG).show();
        });
        learnRow.addView(learnSwitch);
        listCard.addView(learnRow);
        listCard.addView(hint("Descubre sitios con pinta de anuncio que se repiten. Solo bloquea solo lo obvio; lo demás te lo pregunta aquí abajo. Todo queda en tu teléfono y se puede borrar."));
        listCard.addView(cardTitle("🔎", "Descubiertos"));
        discoveredBox = new LinearLayout(this);
        discoveredBox.setOrientation(LinearLayout.VERTICAL);
        listCard.addView(discoveredBox);
        buildDiscovered();
        Button clearLearned = goldButton("Borrar lo aprendido");
        clearLearned.setOnClickListener(v -> {
            Prefs.clearLearned(this);
            buildDiscovered();
            Toast.makeText(this, "Listo, se borró lo aprendido", Toast.LENGTH_SHORT).show();
        });
        listCard.addView(clearLearned);
        root.addView(listCard);

        // Lista blanca
        LinearLayout whiteCard = card();
        whiteCard.addView(cardTitle("✅", "Lista blanca"));
        whiteCard.addView(hint("Sitios que nunca se bloquean, por si alguno deja de cargar."));
        whitelistInput = new EditText(this);
        whitelistInput.setHint("Escribe un sitio, ej. ejemplo.com");
        styleInput(whitelistInput);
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
        appsCard.addView(cardTitle("📱", "Apps excluidas"));
        appsCard.addView(hint("Enciende las apps que no quieres que se filtren, por si alguna deja de funcionar. Quitarle internet a una app (firewall total) es la siguiente fase: exige otro túnel y no se finge aquí para no arriesgar tu internet."));
        appsBox = new LinearLayout(this);
        appsBox.setOrientation(LinearLayout.VERTICAL);
        appsCard.addView(appsBox);
        root.addView(appsCard);

        // DNS upstream
        LinearLayout dnsCard = card();
        dnsCard.addView(cardTitle("🌐", "Servidor DNS"));
        dnsCard.addView(hint("Quién responde cuando una app busca un sitio. Si no sabes, deja Cloudflare."));
        dnsBox = new LinearLayout(this);
        dnsBox.setOrientation(LinearLayout.VERTICAL);
        dnsCard.addView(dnsBox);
        buildDnsOptions();
        LinearLayout dohRow = new LinearLayout(this);
        dohRow.setOrientation(LinearLayout.HORIZONTAL);
        dohRow.setGravity(Gravity.CENTER_VERTICAL);
        dohRow.setPadding(0, dp(10), 0, 0);
        TextView dohLabel = text("🔒  DNS cifrado", 16, Color.WHITE, true);
        dohRow.addView(dohLabel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Switch dohSwitch = new Switch(this);
        styleSwitch(dohSwitch);
        dohSwitch.setChecked(Prefs.dohOn(this));
        dohSwitch.setOnCheckedChangeListener((b, checked) -> {
            Prefs.setDohOn(this, checked);
            Toast.makeText(this, checked
                    ? "DNS cifrado encendido. Si falla, usa el normal solo."
                    : "DNS cifrado apagado", Toast.LENGTH_LONG).show();
        });
        dohRow.addView(dohSwitch);
        dnsCard.addView(dohRow);
        dnsCard.addView(hint("Tus consultas viajan cifradas y ni tu compañía "
                + "ve qué sitios buscas. Apagado por defecto; si el cifrado "
                + "falla, NavBLOK usa el DNS normal para no dejarte sin internet."));
        LinearLayout antiRow = new LinearLayout(this);
        antiRow.setOrientation(LinearLayout.HORIZONTAL);
        antiRow.setGravity(Gravity.CENTER_VERTICAL);
        antiRow.setPadding(0, dp(10), 0, 0);
        TextView antiLabel = text("🛡  Anti-salto de navegadores", 16, Color.WHITE, true);
        antiRow.addView(antiLabel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Switch antiSwitch = new Switch(this);
        styleSwitch(antiSwitch);
        antiSwitch.setChecked(Prefs.antiBypassOn(this));
        antiSwitch.setOnCheckedChangeListener((b, checked) -> {
            Prefs.setAntiBypassOn(this, checked);
            if (AdBlockVpnService.running) {
                sendServiceAction(AdBlockVpnService.ACTION_RESTART);
            }
            Toast.makeText(this, checked
                    ? "Anti-salto encendido: el navegador ya no se brinca el filtro"
                    : "Anti-salto apagado", Toast.LENGTH_LONG).show();
        });
        antiRow.addView(antiSwitch);
        dnsCard.addView(antiRow);
        dnsCard.addView(hint("Algunos navegadores con DNS seguro se "
                + "brincaban el bloqueo. Esto frena solo los nombres e IPs "
                + "de ese DNS cifrado para que caigan al filtro de NavBLOK, "
                + "sin tocar tu internet normal. Si una prueba sigue baja: "
                + "en tu navegador abre Ajustes → Privacidad y seguridad → "
                + "Usar DNS seguro → Desactivado, cierra y abre el navegador "
                + "y repite la prueba. También prueba en el navegador de "
                + "NavBLOK, donde el escudo cuenta los bloqueados."));
        Button browserSettings = goldButton("Abrir ajustes de red");
        browserSettings.setOnClickListener(v -> openVpnOrNetworkSettings());
        dnsCard.addView(browserSettings);
        root.addView(dnsCard);

        // Navegador: buscador, anti-rastreo y borrado de datos
        LinearLayout browserCard = card();
        browserCard.addView(cardTitle("🧭", "Navegador"));
        browserCard.addView(hint("Buscador cuando escribes texto en el "
                + "navegador. El anti-rastreo ya viene encendido: la lista "
                + "de bloqueo frena rastreadores y las cookies de terceros "
                + "están apagadas. En la pestaña Navegador está el modo "
                + "privado, que no guarda historial, cookies ni caché."));
        searchBox = new LinearLayout(this);
        searchBox.setOrientation(LinearLayout.VERTICAL);
        browserCard.addView(searchBox);
        buildSearchOptions();
        Button clearBrowser = goldButton("🧹 Borrar datos del navegador");
        clearBrowser.setOnClickListener(v -> confirmClearBrowserData());
        browserCard.addView(clearBrowser);
        root.addView(browserCard);

        // Arranque automático
        LinearLayout bootCard = card();
        LinearLayout bootRow = new LinearLayout(this);
        bootRow.setOrientation(LinearLayout.HORIZONTAL);
        bootRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView bootLabel = text("⏻  Encender al reiniciar", 16, Color.WHITE, true);
        bootRow.addView(bootLabel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        autoStartSwitch = new Switch(this);
        styleSwitch(autoStartSwitch);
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
        bootCard.addView(hint("Al prender tu teléfono, el bloqueador se enciende solo."));
        root.addView(bootCard);

        // Aviso: bloqueo sin VPN corta el internet al apagar NavBLOK
        LinearLayout netCard = card();
        netCard.addView(cardTitle("📶", "Si se va el internet"));
        TextView netHint = text("En Ajustes del teléfono \u2192 VPN \u2192 NavBLOK, "
                + "NO actives \u201cBloquear conexiones sin VPN\u201d: si está activo, "
                + "al apagar NavBLOK tu teléfono se queda sin internet. "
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
        counterCard.addView(cardTitle("🔢", "Contador"));
        counterCard.addView(hint("Pone en cero los contadores de anuncios bloqueados."));
        Button resetCounter = goldButton("Reiniciar contador");
        resetCounter.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Reiniciar contador")
                .setMessage("¿Poner el contador en cero? No se puede deshacer.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Reiniciar", (d, w) -> {
                    Stats.reset(this);
                    QueryLog.clear(this);
                    browserBlocked = 0;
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
        ImageView aboutLogo = new ImageView(this);
        aboutLogo.setImageResource(R.drawable.ic_launcher_foreground);
        aboutLogo.setContentDescription("Logo de NavBLOK");
        LinearLayout.LayoutParams aboutLogoLp =
                new LinearLayout.LayoutParams(dp(64), dp(64));
        aboutLogoLp.gravity = Gravity.CENTER_HORIZONTAL;
        aboutLogo.setLayoutParams(aboutLogoLp);
        aboutCard.addView(aboutLogo);
        TextView aboutTitle = text("Acerca de", 13, GOLD, true);
        aboutTitle.setGravity(Gravity.CENTER);
        aboutCard.addView(aboutTitle);
        TextView about = text(
                "NavBLOK" + "\n" + "Navegador sin anuncios y bloqueador para todo el teléfono, gratis" + "\n"
                + "Bloqueador de anuncios para todo el teléfono" + "\n"
                + "Creador: Edgar Giovani Escamilla" + "\n"
                + "Proyecto personal en desarrollo." + "\n"
                + "Desarrollado en Java para Android" + "\n"
                + "(Android SDK \u00b7 VpnService)" + "\n"
                + "Versi\u00f3n " + AppUpdater.currentVersion(this),
                12, GRAY_TEXT, false);
        about.setGravity(Gravity.CENTER);
        about.setPadding(0, dp(8), 0, 0);
        about.setLineSpacing(dp(2), 1.0f);
        aboutCard.addView(about);
        root.addView(aboutCard);
        return root;
    }

    private void buildSearchOptions() {
        searchBox.removeAllViews();
        int selected = Prefs.searchIndex(this);
        for (int i = 0; i < Prefs.SEARCH_NAMES.length; i++) {
            final int idx = i;
            Button b = goldButton((i == selected ? "● " : "○ ")
                    + Prefs.SEARCH_NAMES[i]);
            if (i == selected) {
                b.setTextColor(Color.BLACK);
                GradientDrawable bg = rounded(GOLD, 12, GOLD, 0);
                b.setBackground(bg);
            }
            b.setOnClickListener(v -> {
                Prefs.setSearchIndex(this, idx);
                buildSearchOptions();
                Toast.makeText(this, "Buscador: " + Prefs.SEARCH_NAMES[idx],
                        Toast.LENGTH_SHORT).show();
            });
            searchBox.addView(b);
        }
    }

    private void buildDnsOptions() {
        dnsBox.removeAllViews();
        int selected = Prefs.dnsIndex(this);
        for (int i = 0; i < Prefs.DNS_NAMES.length; i++) {
            final int idx = i;
            Button b = goldButton((i == selected ? "● " : "○ ") + Prefs.DNS_NAMES[i]
                    + "  (" + Prefs.DNS_SERVERS[i][0] + ")");
            if (i == selected) {
                // El elegido se ve lleno de dorado, imposible confundirlo.
                GradientDrawable sel = rounded(GOLD, 12, GOLD, 0);
                GradientDrawable mask = rounded(Color.WHITE, 12, Color.WHITE, 0);
                b.setBackground(new RippleDrawable(
                        ColorStateList.valueOf(Color.parseColor("#55000000")), sel, mask));
                b.setTextColor(Color.BLACK);
            }
            b.setOnClickListener(v -> {
                Prefs.setDnsIndex(this, idx);
                buildDnsOptions();
                Toast.makeText(this, "Servidor DNS: " + Prefs.DNS_NAMES[idx],
                        Toast.LENGTH_SHORT).show();
            });
            dnsBox.addView(b);
        }
    }

    private void buildDiscovered() {
        if (discoveredBox == null) return;
        discoveredBox.removeAllViews();
        java.util.Map<String,Integer> cand = Prefs.candidates(this);
        List<String> show = new ArrayList<>();
        for (java.util.Map.Entry<String,Integer> e : cand.entrySet()) {
            if (LearnPolicy.isCandidate(e.getKey(), e.getValue())) show.add(e.getKey());
        }
        Collections.sort(show);
        List<String> learned = new ArrayList<>(Prefs.learned(this));
        Collections.sort(learned);
        if (show.isEmpty() && learned.isEmpty()) {
            TextView empty = text("Todavía nada. Conforme uses tus apps, aquí aparecerán los sitios sospechosos que se repitan.", 12, GRAY_TEXT, false);
            empty.setPadding(0, dp(8), 0, 0);
            discoveredBox.addView(empty);
            return;
        }
        for (String domain : show) {
            discoveredBox.addView(discoveredRow(domain, false));
        }
        for (String domain : learned) {
            discoveredBox.addView(discoveredRow(domain, true));
        }
    }

    private LinearLayout discoveredRow(String domain, boolean alreadyBlocked) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, 0);
        TextView label = text((alreadyBlocked ? "🚫 " : "❓ ") + domain, 12, Color.WHITE, false);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(label, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (alreadyBlocked) {
            Button remove = new Button(this);
            remove.setText("Quitar");
            remove.setOnClickListener(v -> {
                Prefs.removeLearned(this, domain);
                buildDiscovered();
            });
            row.addView(remove);
        } else {
            Button block = new Button(this);
            block.setText("Bloquear");
            block.setOnClickListener(v -> {
                Prefs.addLearned(this, domain);
                Prefs.forgetCandidate(this, domain);
                buildDiscovered();
                Toast.makeText(this, "Bloqueado: " + domain, Toast.LENGTH_SHORT).show();
            });
            row.addView(block);
            Button allow = new Button(this);
            allow.setText("Permitir");
            allow.setOnClickListener(v -> {
                Prefs.dismissCandidate(this, domain);
                Prefs.forgetCandidate(this, domain);
                buildDiscovered();
            });
            row.addView(allow);
        }
        return row;
    }

    private void buildWhitelist() {
        if (whitelistBox == null) return;
        whitelistBox.removeAllViews();
        List<String> items = new ArrayList<>(Prefs.whitelist(this));
        Collections.sort(items);
        if (items.isEmpty()) {
            TextView empty = text("Todavía no agregas ninguno.", 13, GRAY_TEXT, false);
            empty.setPadding(0, dp(8), 0, 0);
            whitelistBox.addView(empty);
        }
        for (String domain : items) {
            whitelistBox.addView(userDomainRow("✓ " + domain, () -> {
                Prefs.removeWhitelist(this, domain);
                buildWhitelist();
                lastUiState = "";
                refresh();
            }));
        }
        // v4.0: sitios que el usuario bloqueó tocando el Registro.
        List<String> blocked = new ArrayList<>(Prefs.userBlocked(this));
        Collections.sort(blocked);
        if (!blocked.isEmpty()) {
            TextView heading = text("🚫 Bloqueados por ti", 15, Color.WHITE, true);
            heading.setPadding(0, dp(16), 0, dp(4));
            whitelistBox.addView(heading);
            whitelistBox.addView(hint("Los bloqueaste desde el Registro. "
                    + "Quita uno para que vuelva a cargar."));
            for (String domain : blocked) {
                whitelistBox.addView(userDomainRow("🚫 " + domain, () -> {
                    Prefs.removeUserBlocked(this, domain);
                    buildWhitelist();
                    lastUiState = "";
                    refresh();
                }));
            }
        }
    }

    private LinearLayout userDomainRow(String label, Runnable onRemove) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(4), dp(4), dp(4));
        row.setMinimumHeight(dp(52));
        row.setBackground(rounded(SURFACE_2, 16, CARD_STROKE, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        row.setLayoutParams(lp);
        TextView text = text(label, 14, Color.WHITE, false);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(text, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button remove = new Button(this);
        remove.setText("Quitar");
        remove.setTextSize(13);
        remove.setMinHeight(dp(48));
        remove.setAllCaps(false);
        remove.setTextColor(RED);
        remove.setBackgroundColor(Color.TRANSPARENT);
        remove.setStateListAnimator(null);
        remove.setOnClickListener(v -> onRemove.run());
        row.addView(remove);
        return row;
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
                    row.setPadding(dp(4), dp(2), 0, dp(2));
                    row.setMinimumHeight(dp(52));
                    TextView label = text(app[0], 15, Color.WHITE, false);
                    row.addView(label, new LinearLayout.LayoutParams(
                            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                    Switch sw = new Switch(this);
                    styleSwitch(sw);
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
        box.setBackground(rounded(BG, 24, Color.parseColor("#8A6D1F"), 1));
        box.setPadding(dp(24), dp(24), dp(24), dp(20));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher_foreground);
        logo.setContentDescription("Logo de NavBLOK");
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(110), dp(110));
        logoLp.gravity = Gravity.CENTER_HORIZONTAL;
        logo.setLayoutParams(logoLp);
        box.addView(logo);

        TextView title = text("Bienvenido a NavBLOK", 24, GOLD, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(10), 0, 0);
        box.addView(title);

        TextView body = text(
                "Hola, soy Edgar. Este proyecto surgió porque no me gustaban "
                + "los anuncios que me salían en el teléfono, así que decidí "
                + "hacer mi propia app para bloquearlos. Hoy es navegador "
                + "sin anuncios, gratis, y bloquea "
                + "anuncios en todo el teléfono.\n\n"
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
        GradientDrawable startBg = rounded(GOLD, 12, GOLD, 0);
        GradientDrawable startMask = rounded(Color.WHITE, 12, Color.WHITE, 0);
        start.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.parseColor("#55000000")),
                startBg, startMask));
        start.setTypeface(Typeface.DEFAULT_BOLD);
        start.setOnClickListener(v -> {
            Prefs.setWelcomed(this);
            dialog.dismiss();
        });
        box.addView(start);

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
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
        if (requestCode == REQ_FILE) {
            Uri[] results = null;
            if (resultCode == RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int count = data.getClipData().getItemCount();
                    results = new Uri[count];
                    for (int i = 0; i < count; i++) {
                        results[i] = data.getClipData().getItemAt(i).getUri();
                    }
                } else if (data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
            }
            if (fileChooserCallback != null) {
                fileChooserCallback.onReceiveValue(results);
                fileChooserCallback = null;
            }
        } else if (requestCode == REQ_VOICE && resultCode == RESULT_OK && data != null) {
            java.util.ArrayList<String> heard = data.getStringArrayListExtra(
                    android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (heard != null && !heard.isEmpty() && urlInput != null) {
                urlInput.setText(heard.get(0));
                openBrowserInput();
            }
        } else if (requestCode == REQ_VPN && resultCode == RESULT_OK) {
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

    /**
     * true solo si el DNS privado está en modo servidor especificado
     * (hostname/estricto), que sí se salta el filtro. En Automático
     * isPrivateDnsActive() puede dar true por DoT oportunista, pero las
     * consultas siguen cayendo al DNS de la VPN local: no avisar.
     */
    private boolean privateDnsBypasses() {
        if (Build.VERSION.SDK_INT < 28) return false;
        try {
            String mode = Settings.Global.getString(
                    getContentResolver(), "private_dns_mode");
            String serverName = null;
            ConnectivityManager cm = getSystemService(ConnectivityManager.class);
            if (cm != null) {
                Network net = cm.getActiveNetwork();
                if (net != null) {
                    LinkProperties lp = cm.getLinkProperties(net);
                    if (lp != null) serverName = lp.getPrivateDnsServerName();
                }
            }
            return NetPolicy.shouldWarnPrivateDns(mode, serverName);
        } catch (Exception ignored) {
            return false;
        }
    }

    private String listInfo() {
        BlockList.get().load(this);
        int count = BlockList.get().size();
        long when = Prefs.lastListUpdate(this);
        String fecha = when == 0
                ? "Todavía no se actualiza en línea"
                : "Actualizada el " + new SimpleDateFormat(
                        "dd MMM yyyy HH:mm", new Locale("es", "MX")).format(new Date(when));
        String mode = "";
        try {
            mode = Settings.Global.getString(getContentResolver(), "private_dns_mode");
        } catch (Exception ignored) {}
        String dnsPrivado = "hostname".equals(mode) ? "servidor especificado (se salta el filtro)"
                : "off".equals(mode) ? "desactivado" : "automático";
        Set<String> excl = Prefs.excludedApps(this);
        return "Diagnóstico\n"
                + String.format(Locale.US, "%,d", count)
                + " sitios en la lista activa (" + BlockList.get().source() + ")\n"
                + String.format(Locale.US, "%,d", BlockList.get().securitySize())
                + " sitios de seguridad · "
                + String.format(Locale.US, "%,d", BlockList.get().casinoSize())
                + " casinos · " + BlockList.get().learnedSize() + " aprendidos\n" + fecha + "\n"
                + "DNS privado: " + dnsPrivado + "\n"
                + "Apps excluidas: " + excl.size()
                + (excl.isEmpty() ? "" : " " + excl) + "\n"
                + "Anti-salto: " + (Prefs.antiBypassOn(this) ? "encendido" : "apagado")
                + " · DNS cifrado: " + (Prefs.dohOn(this) ? "encendido" : "apagado");
    }

    private void refresh() {
        refreshUpdateCard();
        boolean on = AdBlockVpnService.running;
        boolean paused = AdBlockVpnService.paused;
        int today = Stats.todayCount(this);
        int week = Stats.weekCount(this);
        int total = Stats.totalCount(this);
        String top = Stats.topBlocked(this, 10);
        String log = currentTab == 2 ? logString() : "";
        String info = currentTab == 3 ? listInfo() : "";
        boolean privDns = on && privateDnsBypasses();
        boolean lockdown = AdBlockVpnService.lockdownEnabled;
        PowerManager pm = getSystemService(PowerManager.class);
        boolean battOk = pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());
        String state = on + "|" + paused + "|" + today + "|" + week + "|" + total
                + "|" + top + "|" + log + "|" + info
                + "|" + Prefs.whitelist(this).hashCode()
                + "|" + Prefs.userBlocked(this).hashCode()
                + "|" + privDns + "|" + lockdown + "|" + battOk + "|" + currentTab;
        if (state.equals(lastUiState)) return;
        lastUiState = state;

        // Estado con color claro: verde bloqueando, ámbar pausa, gris apagado.
        int stateColor = paused ? AMBER : (on ? GREEN : GRAY_TEXT);
        statusText.setText(paused ? "En pausa · vuelve solo en 5 minutos"
                : (on ? "Bloqueando" : "Apagado"));
        statusText.setTextColor(Color.WHITE);
        statusDot.setTextColor(stateColor);
        statusChip.setBackground(rounded(SURFACE_2, 999, CARD_STROKE, 1));
        statusChip.setContentDescription(statusText.getText());

        // Botón principal: dorado brillante encendido, ámbar en pausa,
        // oscuro con anillo dorado apagado.
        toggleButton.setText(on || paused ? "APAGAR" : "ENCENDER");
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(paused ? AMBER : (on ? GOLD : SURFACE_2));
        bg.setShape(GradientDrawable.OVAL);
        bg.setStroke(dp(2), on || paused ? GOLD_LIGHT : GOLD);
        GradientDrawable toggleMask = new GradientDrawable();
        toggleMask.setShape(GradientDrawable.OVAL);
        toggleMask.setColor(Color.WHITE);
        toggleButton.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.parseColor("#44000000")), bg, toggleMask));
        toggleButton.setTextColor(on || paused ? Color.BLACK : GOLD_LIGHT);
        toggleButton.setContentDescription(on || paused
                ? "Apagar el bloqueador" : "Encender el bloqueador");
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(Color.TRANSPARENT);
        ring.setStroke(dp(2), paused ? AMBER
                : (on ? Color.parseColor("#7A5F14")
                      : Color.parseColor("#4A3F1D")));
        toggleRing.setBackground(ring);
        toggleHint.setText(paused
                ? "Está en pausa, se reanuda solo en 5 minutos"
                : (on ? "Tus apps están protegidas de anuncios"
                      : "Toca el botón para empezar a bloquear"));
        pauseButton.setVisibility(on || paused ? View.VISIBLE : View.GONE);
        pauseButton.setText(paused ? "▶  Reanudar" : "⏸  Pausar 5 minutos");
        setHeroNumber(todayText, today);
        totalText.setText("En total: " + fmt(total));
        if (savingsHomeText != null) {
            savingsHomeText.setText("💾 " + SavingsPolicy.formatData(total)
                    + " y ⏱ " + SavingsPolicy.formatTime(total)
                    + " ahorrados (estimado)");
        }
        if (savingsDataText != null) {
            savingsDataText.setText(SavingsPolicy.formatData(total));
            savingsTimeText.setText(SavingsPolicy.formatTime(total));
        }
        if (lockdown) {
            warnText.setText("⚠ Tienes activo \u201cBloquear conexiones sin VPN\u201d. "
                    + "Apágalo en Ajustes \u2192 VPN \u2192 NavBLOK, "
                    + "o te quedas sin internet al apagar NavBLOK.");
            warnButton.setText("Abrir ajustes de VPN");
            warnCard.setVisibility(View.VISIBLE);
        } else if (privDns) {
            warnText.setText("⚠ Tienes un servidor puesto en DNS privado "
                    + "y se salta el bloqueo. Ponlo en Automático.");
            warnButton.setText("Abrir ajustes de red");
            warnCard.setVisibility(View.VISIBLE);
        } else {
            warnCard.setVisibility(View.GONE);
        }
        batteryCard.setVisibility(battOk ? View.GONE : View.VISIBLE);

        setStatNumber(statToday, today);
        setStatNumber(statWeek, week);
        setStatNumber(statTotal, total);
        buildTopRows();
        if (currentTab == 2) buildLogRows();
        if (currentTab == 3) listInfoText.setText(info);
    }
}
