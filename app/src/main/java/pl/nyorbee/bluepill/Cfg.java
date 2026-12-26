package pl.nyorbee.bluepill;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Rect;
import android.util.DisplayMetrics;
import android.view.DisplayCutout;
import android.view.WindowManager;

import java.util.HashSet;
import java.util.Set;

/** Wszystkie ustawienia w jednym miejscu (SharedPreferences "cfg"). */
public final class Cfg {
    private Cfg() {}

    public static final String ANTENNAPOD = "de.danoeh.antennapod";

    // klucze
    public static final String COLOR_MODE = "colorMode";   // "theme" / "coverTheme" / "custom" / "cover"
    public static final String THEME = "theme";             // indeks w Theme.ALL
    public static final String COLOR = "color";             // "#0000AA"
    public static final String SCALE = "scale";             // 1..4 (piksel VGA = tyle px)
    public static final String CW = "cw";                   // szerokość zwiniętej, dp
    public static final String CH = "ch";                   // wysokość zwiniętej, dp
    public static final String EW = "ew";                   // szerokość rozwiniętej, dp
    public static final String POSX = "posX";               // przesunięcie od środka, dp
    public static final String POSY = "posY";               // od góry ekranu, dp
    public static final String CAM_GAP = "camGap";          // dodatkowy odstęp treści od aparatu, dp
    public static final String REW_BACK = "rewBack";        // s
    public static final String REW_FWD = "rewFwd";          // s
    public static final String SEEKBAR = "seekBar";         // pasek przewijalny
    public static final String EXP_TIMEOUT = "expTimeout";  // s, 0 = nigdy
    public static final String COL_TIMEOUT = "colTimeout";  // s
    public static final String NEVER_HIDE = "neverHide";    // zwinięta nie znika podczas grania
    public static final String PAUSE_HIDE = "pauseHide";    // s po pauzie
    public static final String COL_TIME = "colTime";        // pozostały czas na zwiniętej
    public static final String COL_JOIN = "colJoin";        // RedPill: zwinięta w jednej pastylce
    public static final String EXP_BLUR = "expBlur";        // RedPill: rozmyta okładka w tle kompaktowej
    public static final String SHOW_EQ = "showEq";          // equalizer na zwiniętej
    public static final String EQ_STYLE = "eqStyle";        // 0..6
    public static final String SWIPE_L = "swipeL";          // akcja przesunięcia w lewo (IslandManager.ACT_*)
    public static final String SWIPE_R = "swipeR";          // akcja przesunięcia w prawo
    public static final String TAP_C = "tapC";              // gesty na zwiniętej (IslandManager.ACT_*)
    public static final String DTAP_C = "dtapC";
    public static final String HOLD_C = "holdC";
    public static final String TAP_E = "tapE";              // gesty na rozwiniętej (poza przyciskami)
    public static final String DTAP_E = "dtapE";
    public static final String HOLD_E = "holdE";
    public static final String BTN_MODE = "btnMode";        // przyciski rozwiniętej: 0 wszystkie, 1 przewijanie, 2 poprzedni/następny
    public static final String HAPTIC = "haptic";           // wibracja przy przyciskach i gestach
    public static final String HIDE_PAUSED_ONLY = "hidePausedOnly"; // gest "schowaj" tylko przy pauzie
    public static final String HIDE_LAND = "hideLand";      // chowaj w poziomie
    public static final String EXP_SIZE = "expSize";        // RedPill: rozwinięta 0 kompaktowa, 1 duża
    public static final String APPS = "apps";               // Set<String> dozwolone
    public static final String SEEN = "seen";               // Set<String> wykryte odtwarzacze
    public static final String SHOW_ALL = "showAll";
    public static final String SETUP_DONE = "setupDone";
    public static final String INIT = "init";

    public static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    // ---------- profile aplikacji (dziedziczenie) ----------
    // Profil trzyma tylko ustawienia zmienione dla danej aplikacji ("p:<pakiet>:<klucz>").
    // Wszystko, czego profil nie ma, bierze się na bieżąco z ustawień głównych.
    public static final String PROFILES = "profiles";       // Set<String> pakiety z włączonym profilem

    /** Ustawienia, które może zmienić profil. Rozmiar, położenie i lista aplikacji są wspólne. */
    public static final String[] PROFILED = {COLOR_MODE, THEME, COLOR, SHOW_EQ, EQ_STYLE, COL_TIME,
            BTN_MODE, REW_BACK, REW_FWD, SEEKBAR, EXP_TIMEOUT, COL_TIMEOUT, NEVER_HIDE, PAUSE_HIDE,
            HAPTIC, HIDE_PAUSED_ONLY, TAP_C, DTAP_C, HOLD_C, SWIPE_L, SWIPE_R, TAP_E, DTAP_E, HOLD_E};
    static final Set<String> PROFILED_SET = new HashSet<>(java.util.Arrays.asList(PROFILED));

    public static final String[] BOOL_KEYS = {SEEKBAR, NEVER_HIDE, SHOW_ALL, COL_TIME, COL_JOIN, EXP_BLUR, SHOW_EQ, HAPTIC,
            HIDE_LAND, HIDE_PAUSED_ONLY};
    public static final String[] STR_KEYS = {COLOR_MODE, COLOR};
    public static final String[] INT_KEYS = {SCALE, CW, CH, EW, POSX, POSY, CAM_GAP, REW_BACK, REW_FWD,
            EXP_TIMEOUT, COL_TIMEOUT, PAUSE_HIDE, EQ_STYLE, THEME, BTN_MODE, SWIPE_L, SWIPE_R, TAP_C, DTAP_C,
            HOLD_C, TAP_E, DTAP_E, HOLD_E, EXP_SIZE};

    /** Pakiet odtwarzacza, którego profil teraz obowiązuje na wyspie (null = główne). */
    static volatile String active;

    static String pkey(String pkg, String k) {
        return "p:" + pkg + ":" + k;
    }

    public static boolean profileOn(Context c, String pkg) {
        return pkg != null && set(c, PROFILES).contains(pkg);
    }

    /** Klucz, pod którym leży wartość: z profilu (gdy ją zmienia), inaczej główny. */
    static String eff(Context c, String pkg, String k, boolean needOn) {
        if (pkg == null || !PROFILED_SET.contains(k)) return k;
        String pk = pkey(pkg, k);
        if (!p(c).contains(pk)) return k;
        if (needOn && !profileOn(c, pkg)) return k;
        return pk;
    }

    static boolean isBool(String k) {
        for (String x : BOOL_KEYS) if (x.equals(k)) return true;
        return false;
    }

    static boolean isStr(String k) {
        for (String x : STR_KEYS) if (x.equals(k)) return true;
        return false;
    }

    /** Zapisuje wartość z ustawień (tekst) pod kluczem prefs z właściwym typem. */
    static boolean put(SharedPreferences.Editor e, String prefKey, String k, String v) {
        if (isBool(k)) e.putBoolean(prefKey, "true".equals(v));
        else if (isStr(k)) e.putString(prefKey, v);
        else {
            try {
                e.putInt(prefKey, Integer.parseInt(v));
            } catch (NumberFormatException ex) {
                return false;
            }
        }
        return true;
    }

    public static int iFor(Context c, String pkg, String k, boolean needOn) {
        return p(c).getInt(eff(c, pkg, k, needOn), defInt(k));
    }

    public static boolean bFor(Context c, String pkg, String k, boolean needOn) {
        return p(c).getBoolean(eff(c, pkg, k, needOn), defBool(k));
    }

    public static String sFor(Context c, String pkg, String k, boolean needOn) {
        return p(c).getString(eff(c, pkg, k, needOn), defStr(k));
    }

    /** Klucze, które profil zmienia. */
    public static Set<String> profileOwn(Context c, String pkg) {
        Set<String> r = new HashSet<>();
        for (String k : PROFILED) if (p(c).contains(pkey(pkg, k))) r.add(k);
        return r;
    }

    // odczyt dla wyspy: z profilu odtwarzacza, który teraz gra (gdy ma własną wartość)
    public static int i(Context c, String k) {
        return iFor(c, active, k, true);
    }

    public static boolean b(Context c, String k) {
        return bFor(c, active, k, true);
    }

    public static String s(Context c, String k) {
        return sFor(c, active, k, true);
    }

    // odczyt ustawień głównych (ekran ustawień, eksport)
    public static int gi(Context c, String k) {
        return p(c).getInt(k, defInt(k));
    }

    public static boolean gb(Context c, String k) {
        return p(c).getBoolean(k, defBool(k));
    }

    public static String gs(Context c, String k) {
        return p(c).getString(k, defStr(k));
    }

    static int defInt(String k) {
        switch (k) {
            case SCALE: return 3;
            case CW: return 150;
            case CH: return 34;
            case EW: return 380;
            case POSX: return 0;
            case POSY: return 6;
            case REW_BACK: return 10;
            case SWIPE_L: return 1;
            case TAP_C: return 8;     // rozwiń
            case HOLD_C: return 6;    // otwórz odtwarzacz
            case TAP_E: return 9;     // zwiń
            case HOLD_E: return 6;
            case SWIPE_R: return 2;
            case REW_FWD: return 30;
            case EXP_TIMEOUT: return 6;
            case COL_TIMEOUT: return 10;
            case PAUSE_HIDE: return 3;
        }
        return 0;
    }

    static boolean defBool(String k) {
        switch (k) {
            case NEVER_HIDE: return true;
            case SHOW_EQ: return true;
            case COL_JOIN: return true;
            case EXP_BLUR: return true;
            case HAPTIC: return true;
            case HIDE_LAND: return true;
        }
        return false;
    }

    static String defStr(String k) {
        switch (k) {
            case COLOR_MODE: return "theme";
            case COLOR: return "#0000AA";
        }
        return "";
    }

    public static Set<String> set(Context c, String k) {
        return new HashSet<>(p(c).getStringSet(k, new HashSet<>()));
    }

    public static void putSet(Context c, String k, Set<String> v) {
        p(c).edit().putStringSet(k, new HashSet<>(v)).apply();
    }

    public static boolean appAllowed(Context c, String pkg) {
        return set(c, APPS).contains(pkg);
    }

    public static void markSeen(Context c, String pkg) {
        Set<String> s = set(c, SEEN);
        if (s.add(pkg)) putSet(c, SEEN, s);
    }

    public static int color(Context c) {
        try {
            return Color.parseColor(s(c, COLOR));
        } catch (Exception e) {
            return 0xFF0000AA;
        }
    }

    public static float dp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    /**
     * Pierwsze uruchomienie: AntennaPod na liście aplikacji, wielkość
     * i położenie wyspy dopasowane do otworu aparatu.
     */
    public static void initDefaults(Context c) {
        SharedPreferences sp = p(c);
        if (sp.getBoolean(INIT, false)) return;
        SharedPreferences.Editor e = sp.edit();
        Set<String> apps = new HashSet<>();
        try {
            c.getPackageManager().getPackageInfo(ANTENNAPOD, 0);
            apps.add(ANTENNAPOD);
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        e.putStringSet(APPS, apps);
        float d = c.getResources().getDisplayMetrics().density;
        e.putInt(SCALE, Math.max(1, Math.min(4, Math.round(d))));
        DisplayMetrics m = new DisplayMetrics();
        WindowManager wm = c.getSystemService(WindowManager.class);
        wm.getDefaultDisplay().getRealMetrics(m);
        int screenDp = Math.round(Math.min(m.widthPixels, m.heightPixels) / d);
        e.putInt(EW, Math.max(260, Math.min(480, screenDp - 20)));   // suwak kończy się na 480
        // tablet (najkrótszy bok od 600 dp) bywa trzymany poziomo: tam wyspa ma się nie chować
        if (screenDp >= 600) e.putBoolean(HIDE_LAND, false);
        e.apply();
        fitToCamera(c);
        sp.edit().putBoolean(INIT, true).apply();
    }

    /** Czy telefon ma wycięcie (otwór aparatu / notch) u góry ekranu. */
    public static boolean hasTopCutout(Context c) {
        try {
            WindowManager wm = c.getSystemService(WindowManager.class);
            DisplayCutout cut = wm.getDefaultDisplay().getCutout();
            if (cut == null) return false;
            DisplayMetrics m = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(m);
            for (Rect x : cut.getBoundingRects()) {
                if (x.top < m.heightPixels / 4) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /** Ustawia wyspę na otworze aparatu. Zwraca false, gdy telefon nie podaje wycięcia. */
    public static boolean fitToCamera(Context c) {
        WindowManager wm = c.getSystemService(WindowManager.class);
        DisplayCutout cut = wm.getDefaultDisplay().getCutout();
        if (cut == null || cut.getBoundingRects().isEmpty()) return false;
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        float d = m.density;
        Rect r = null;
        for (Rect x : cut.getBoundingRects()) {
            if (x.top <= 0 || x.top < m.heightPixels / 4) { r = x; break; }
        }
        if (r == null) return false;
        int h = Math.max(28, Math.round(r.height() / d) + 8);
        float cy = r.exactCenterY() / d;
        float cx = (r.exactCenterX() - m.widthPixels / 2f) / d;
        p(c).edit()
                .putInt(CH, h)
                .putInt(POSY, Math.max(0, Math.round(cy - h / 2f)))
                .putInt(POSX, Math.round(cx))
                .apply();
        return true;
    }
}
