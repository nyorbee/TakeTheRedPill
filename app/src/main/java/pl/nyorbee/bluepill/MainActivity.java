package pl.nyorbee.bluepill;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.util.DisplayMetrics;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Ustawienia i kreator uprawnień (strona assets/index.html w stylu DOS). */
public class MainActivity extends Activity {

    private WebView web;
    private FrameLayout root;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Cfg.initDefaults(this);
        // kolor pasków systemu i tła: BluePill niebieski DOS, RedPill ustawia go sam ze strony
        int barColor = getColor(R.color.bars);
        getWindow().setStatusBarColor(barColor);
        getWindow().setNavigationBarColor(barColor);

        root = new FrameLayout(this);
        root.setBackgroundColor(barColor);
        web = new WebView(this);
        web.setBackgroundColor(barColor);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            });
        } else {
            root.setFitsSystemWindows(true);
        }

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setTextZoom(100);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if ("file".equals(u.getScheme())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (Exception ignored) {
                }
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "A");
        setContentView(root);
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onResume() {
        super.onResume();
        // HyperOS potrafi odpiąć usługę, prosimy o ponowne podpięcie
        if (Perms.notifGranted(this) && !MediaWatcher.connected) {
            NotificationListenerService.requestRebind(new ComponentName(this, MediaWatcher.class));
        }
        web.evaluateJavascript("window.onResume && onResume()", null);
    }

    // Wstecz najpierw zamyka okienka i ekran profilu na stronie, dopiero potem wychodzi.
    // Strona sama mówi (backTrap), kiedy ma przejąć wstecz. Od Androida 13 przez
    // OnBackInvokedCallback (przy targetSdk 36 onBackPressed nie jest już wywoływane).
    private volatile boolean backTrap;
    private Object backCb;
    private boolean backRegistered;

    private void onPageBack() {
        web.evaluateJavascript("window.onBack && onBack()", null);
    }

    private void setBackTrap(boolean on) {
        backTrap = on;
        if (Build.VERSION.SDK_INT < 33) return;
        android.window.OnBackInvokedDispatcher d = getOnBackInvokedDispatcher();
        if (backCb == null) backCb = (android.window.OnBackInvokedCallback) this::onPageBack;
        android.window.OnBackInvokedCallback cb = (android.window.OnBackInvokedCallback) backCb;
        if (on == backRegistered) return;
        if (on) d.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
        else d.unregisterOnBackInvokedCallback(cb);
        backRegistered = on;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (backTrap) onPageBack();
        else super.onBackPressed();
    }

    @Override
    protected void onStop() {
        super.onStop();
        IslandManager im = IslandManager.get(this);
        if (im.isDemo()) {
            im.setDemo(false, false);
            web.evaluateJavascript("window.onDemoOff && onDemoOff()", null);
        }
    }

    private static final int REQ_EXPORT = 41, REQ_IMPORT = 42;
    private volatile JSONObject pendingImport;

    private void js(String code) {
        runOnUiThread(() -> web.evaluateJavascript(code, null));
    }

    /** Ustawienia dla strony: główne (pkg = null) albo tak, jak obowiązują w profilu aplikacji. */
    private JSONObject configFor(String pkg) {
        JSONObject o = new JSONObject();
        try {
            for (String k : Cfg.INT_KEYS) o.put(k, Cfg.iFor(this, pkg, k, false));
            for (String k : Cfg.BOOL_KEYS) o.put(k, Cfg.bFor(this, pkg, k, false));
            for (String k : Cfg.STR_KEYS) o.put(k, Cfg.sFor(this, pkg, k, false));
            DisplayMetrics m = new DisplayMetrics();
            getWindowManager().getDefaultDisplay().getRealMetrics(m);
            o.put("screenDp", Math.round(Math.min(m.widthPixels, m.heightPixels) / m.density));
        } catch (Exception ignored) {
        }
        return o;
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        Uri uri = data != null ? data.getData() : null;
        if (req == REQ_EXPORT) {
            if (res != RESULT_OK || uri == null) return;
            boolean ok = false;
            try (java.io.OutputStream os = getContentResolver().openOutputStream(uri, "wt")) {
                os.write(Backup.build(this, version()).toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                ok = true;
            } catch (Exception ignored) {
            }
            js("window.onExportDone && onExportDone(" + ok + ")");
        } else if (req == REQ_IMPORT) {
            if (res != RESULT_OK || uri == null) return;
            JSONObject o = null;
            try (java.io.InputStream is = getContentResolver().openInputStream(uri)) {
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n, total = 0;
                while ((n = is.read(buf)) > 0) {
                    total += n;
                    if (total > 1_000_000) throw new java.io.IOException("too big");
                    bo.write(buf, 0, n);
                }
                o = new JSONObject(bo.toString("UTF-8"));
            } catch (Exception ignored) {
            }
            JSONObject sum = o != null ? Backup.summary(this, o) : null;
            pendingImport = sum != null ? o : null;
            js("window.onImportPreview && onImportPreview(" + (sum != null ? sum.toString() : "null") + ")");
        }
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /** Most JavaScript ↔ Java. */
    class Bridge {
        /** Czy telefon jest w trybie ciemnym. */
        @JavascriptInterface
        public boolean night() {
            return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                    == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        }

        /** Kolor pasków systemu i tła pod stroną (RedPill: jasny albo ciemny wygląd). */
        @JavascriptInterface
        public void setBars(String hex, boolean lightBg) {
            runOnUiThread(() -> {
                try {
                    int c = android.graphics.Color.parseColor(hex);
                    getWindow().setStatusBarColor(c);
                    getWindow().setNavigationBarColor(c);
                    root.setBackgroundColor(c);
                    web.setBackgroundColor(c);
                    if (Build.VERSION.SDK_INT >= 30) {
                        android.view.WindowInsetsController ic = getWindow().getInsetsController();
                        if (ic != null) {
                            int m = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                    | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                            ic.setSystemBarsAppearance(lightBg ? m : 0, m);
                        }
                    }
                } catch (Exception ignored) {
                }
            });
        }


        /** Ustawienia główne. */
        @JavascriptInterface
        public String config() {
            return configFor(null).toString();
        }

        @JavascriptInterface
        public void set(String key, String value) {
            Activity c = MainActivity.this;
            android.content.SharedPreferences.Editor e = Cfg.p(c).edit();
            if (!Cfg.put(e, key, key, value)) return;
            e.apply();
            IslandManager.get(c).applyConfig();
        }

        // ---------- profile aplikacji ----------

        /** Ustawienia, jakie obowiązują dla aplikacji (profil + reszta z głównych), i lista własnych. */
        @JavascriptInterface
        public String pconfig(String pkg) {
            JSONObject o = configFor(pkg);
            try {
                JSONArray own = new JSONArray();
                for (String k : Cfg.profileOwn(MainActivity.this, pkg)) own.put(k);
                o.put("own", own);
                o.put("enabled", Cfg.profileOn(MainActivity.this, pkg));
            } catch (Exception ignored) {
            }
            return o.toString();
        }

        /** Zmiana w profilu: zapisuje własną wartość i włącza profil. */
        @JavascriptInterface
        public void pset(String pkg, String key, String value) {
            Activity c = MainActivity.this;
            if (!Cfg.PROFILED_SET.contains(key)) return;
            android.content.SharedPreferences.Editor e = Cfg.p(c).edit();
            if (!Cfg.put(e, Cfg.pkey(pkg, key), key, value)) return;
            e.apply();
            Set<String> ps = Cfg.set(c, Cfg.PROFILES);
            if (ps.add(pkg)) Cfg.putSet(c, Cfg.PROFILES, ps);
            IslandManager.get(c).applyConfig();
        }

        /** Klucze rozdzielone przecinkami wracają do "jak w głównych". */
        @JavascriptInterface
        public void punset(String pkg, String keys) {
            Activity c = MainActivity.this;
            android.content.SharedPreferences.Editor e = Cfg.p(c).edit();
            for (String k : keys.split(",")) if (!k.isEmpty()) e.remove(Cfg.pkey(pkg, k));
            e.apply();
            IslandManager.get(c).applyConfig();
        }

        @JavascriptInterface
        public void penable(String pkg, boolean on) {
            Activity c = MainActivity.this;
            Set<String> ps = Cfg.set(c, Cfg.PROFILES);
            if (on) ps.add(pkg);
            else ps.remove(pkg);
            Cfg.putSet(c, Cfg.PROFILES, ps);
            IslandManager.get(c).applyConfig();
        }

        @JavascriptInterface
        public void backTrap(boolean on) {
            runOnUiThread(() -> setBackTrap(on));
        }

        /** Demo pokazuje wyspę w ustawieniach profilu (pusty = główne). */
        @JavascriptInterface
        public void demoProfile(String pkg) {
            IslandManager.get(MainActivity.this).setDemoProfile(pkg == null || pkg.isEmpty() ? null : pkg);
        }

        // ---------- kopia ustawień ----------

        @JavascriptInterface
        public void exportCfg() {
            runOnUiThread(() -> {
                String day = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json").putExtra(Intent.EXTRA_TITLE, getString(R.string.app_name) + "-" + day + ".json");
                try {
                    startActivityForResult(i, REQ_EXPORT);
                } catch (Exception ex) {
                    js("window.onExportDone && onExportDone(false)");
                }
            });
        }

        @JavascriptInterface
        public void importCfg() {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "application/octet-stream"});
                try {
                    startActivityForResult(i, REQ_IMPORT);
                } catch (Exception ex) {
                    js("window.onImportPreview && onImportPreview(null)");
                }
            });
        }

        /** Wczytuje plik pokazany wcześniej w podglądzie. */
        @JavascriptInterface
        public boolean importApply() {
            JSONObject o = pendingImport;
            pendingImport = null;
            if (o == null) return false;
            boolean ok = Backup.apply(MainActivity.this, o);
            IslandManager.get(MainActivity.this).applyConfig();
            MediaWatcher.refresh();
            return ok;
        }

        @JavascriptInterface
        public void importCancel() {
            pendingImport = null;
        }

        @JavascriptInterface
        public String status() {
            return Perms.status(MainActivity.this).toString();
        }

        @JavascriptInterface
        public void open(String id) {
            runOnUiThread(() -> Perms.open(MainActivity.this, id));
        }

        @JavascriptInterface
        public void markDone(String id, boolean v) {
            Perms.markDone(MainActivity.this, id, v);
        }

        @JavascriptInterface
        public void setupFinished() {
            Cfg.p(MainActivity.this).edit().putBoolean(Cfg.SETUP_DONE, true).apply();
        }

        /** Popularne odtwarzacze: w oknie wyboru są na górze, nawet zanim cokolwiek odtworzą. */
        private final Set<String> PLAYERS = new HashSet<>(java.util.Arrays.asList(
                "com.spotify.music", "com.google.android.apps.youtube.music", "au.com.shiftyjelly.pocketcasts",
                "com.bambuna.podcastaddict", "de.danoeh.antennapod", "com.maxmpz.audioplayer", "org.videolan.vlc",
                "com.aspiro.tidal", "deezer.android.app", "com.audible.application", "grit.storytel.app",
                "com.apple.android.music", "com.soundcloud.android", "com.amazon.mp3",
                "fm.castbox.audiobook.radio.podcast", "in.krosbits.musicolet", "code.name.monkey.retromusic",
                "com.sec.android.app.music", "com.miui.player", "com.google.android.apps.podcasts"));

        @JavascriptInterface
        /**
         * all = false: tylko zaznaczone aplikacje (lista w ustawieniach sama się nie wydłuża).
         * all = true: okno wyboru – wykryte odtwarzacze na górze, potem wszystkie zainstalowane.
         */
        public String apps(boolean all) {
            Activity c = MainActivity.this;
            PackageManager pm = getPackageManager();
            Set<String> allowed = Cfg.set(c, Cfg.APPS);
            Set<String> seen = Cfg.set(c, Cfg.SEEN);
            Set<String> pk = new HashSet<>(allowed);
            if (all) {
                pk.addAll(seen);
                Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for (ResolveInfo r : pm.queryIntentActivities(i, 0)) pk.add(r.activityInfo.packageName);
            }
            pk.remove(getPackageName());
            List<JSONObject> list = new ArrayList<>();
            for (String p : pk) {
                try {
                    String label;
                    try {
                        label = pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString();
                    } catch (PackageManager.NameNotFoundException ex) {
                        continue;   // odinstalowana
                    }
                    JSONObject o = new JSONObject();
                    o.put("pkg", p);
                    o.put("label", label);
                    o.put("on", allowed.contains(p));
                    o.put("seen", seen.contains(p));
                    o.put("player", PLAYERS.contains(p));
                    o.put("prof", Cfg.profileOn(c, p) && !Cfg.profileOwn(c, p).isEmpty());
                    list.add(o);
                } catch (Exception ignored) {
                }
            }
            list.sort((a, b2) -> {
                boolean x = a.optBoolean("on"), y = b2.optBoolean("on");
                if (x != y) return x ? -1 : 1;
                boolean sx = a.optBoolean("seen"), sy = b2.optBoolean("seen");
                if (sx != sy) return sx ? -1 : 1;
                return a.optString("label").compareToIgnoreCase(b2.optString("label"));
            });
            JSONArray arr = new JSONArray();
            for (JSONObject o : list) arr.put(o);
            return arr.toString();
        }

        @JavascriptInterface
        public void setApp(String pkg, boolean on) {
            Activity c = MainActivity.this;
            Set<String> s = Cfg.set(c, Cfg.APPS);
            if (on) s.add(pkg);
            else s.remove(pkg);
            Cfg.putSet(c, Cfg.APPS, s);
            MediaWatcher.refresh();
        }

        @JavascriptInterface
        public boolean demo(boolean on, boolean expanded) {
            if (on && !IslandAccess.connected && !Perms.overlayGranted(MainActivity.this)) return false;
            IslandManager.get(MainActivity.this).setDemo(on, expanded);
            return true;
        }

        @JavascriptInterface
        public boolean fitCamera() {
            boolean ok = Cfg.fitToCamera(MainActivity.this);
            IslandManager.get(MainActivity.this).applyConfig();
            return ok;
        }

        /** "pl" na telefonach z polskim językiem, "en" na każdym innym. */
        @JavascriptInterface
        public String lang() {
            return "pl".equals(java.util.Locale.getDefault().getLanguage()) ? "pl" : "en";
        }

        @JavascriptInterface
        public String version() {
            try {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            } catch (Exception e) {
                return "?";
            }
        }
    }
}
