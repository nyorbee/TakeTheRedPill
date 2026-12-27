package pl.nyorbee.bluepill;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

/**
 * Wyspa RedPill (nowoczesna):
 *  - zwinięta: cienki pierścień postępu wokół aparatu, obok etykieta z equalizerem
 *    i etykieta z pozostałym czasem; reszta okna jest przezroczysta,
 *  - rozwinięta: "płytka" – okładka w lewym górnym rogu, tytuł obok, duży czas,
 *    pasek postępu i rząd klawiszy.
 * Kolory: jasny, ciemny, według okładki albo automatycznie (jak telefon).
 * API takie samo jak w wersji DOS (IslandManager go używa).
 */
@SuppressLint("ViewConstructor")
public class IslandView extends View {

    /** Kolory jednego trybu. */
    private static final class Pal {
        int bg, tx, mu, track, played, key, keyTx, play, playTx, ring, tagBg, tagTx, eq;
    }

    private static Pal light() {
        Pal p = new Pal();
        p.bg = 0xFFECE9E2; p.tx = 0xFF1D1B26; p.mu = 0xFF6B6878; p.track = 0xFFD6D2C8; p.played = 0xFF1D1B26;
        p.key = 0xFFDEDAD1; p.keyTx = 0xFF1D1B26; p.play = 0xFF1D1B26; p.playTx = 0xFFECE9E2;
        p.ring = 0xFFECE9E2; p.tagBg = 0xFFECE9E2; p.tagTx = 0xFF1D1B26; p.eq = 0xFF1D1B26;
        return p;
    }

    private static Pal dark() {
        Pal p = new Pal();
        p.bg = 0xFF17161C; p.tx = 0xFFF2F0EA; p.mu = 0xFF9C98A8; p.track = 0xFF33313B; p.played = 0xFFF2F0EA;
        p.key = 0xFF26242D; p.keyTx = 0xFFF2F0EA; p.play = 0xFFF2F0EA; p.playTx = 0xFF17161C;
        p.ring = 0xFFF2F0EA; p.tagBg = 0xFF17161C; p.tagTx = 0xFFF2F0EA; p.eq = 0xFFF2F0EA;
        return p;
    }

    /** Paleta z okładki: ten sam algorytm co tryb "Kolor z okładki" w BluePill. */
    private static Pal fromTheme(Theme t) {
        Pal p = new Pal();
        p.bg = t.bg; p.tx = t.title; p.mu = t.sub; p.track = t.dim; p.played = t.accent;
        p.key = mix(t.bg, t.title, lum(t.bg) < 0.18 ? 0.12f : 0.08f); p.keyTx = t.title;
        p.play = t.btnFace; p.playTx = t.btnText;
        p.ring = t.accent; p.tagBg = liftDark(t.bg, t.accent); p.tagTx = t.title; p.eq = t.accent;
        return p;
    }

    /**
     * Zwinięta pastylka przy ciemnej okładce: prawie czarny kolor zlewa się z ciemną tapetą
     * i z samą okładką, więc podnosimy go do minimalnej jasności, w odcieniu koloru okładki.
     */
    private static int liftDark(int bg, int accent) {
        float[] b = new float[3], a = new float[3];
        Color.colorToHSV(bg, b);
        if (b[2] >= 0.20f) return bg;
        Color.colorToHSV(accent, a);
        a[1] = Math.min(a[1], 0.45f);
        a[2] = 0.20f;
        return Color.HSVToColor(a);
    }

    private Pal pal = dark();

    private final IslandManager mgr;
    private final GestureDetector gd;
    private final Random rnd = new Random();
    private final float dp;
    private final Typeface f400, f600, f700;
    private final Paint fp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);       // linie (pierścień, fala)
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint shp = new Paint(Paint.ANTI_ALIAS_FLAG);      // cień pod okładką
    private final Paint bp = new Paint(Paint.FILTER_BITMAP_FLAG);       // rozmyte tło
    private final Paint gp = new Paint();                                // przejście do koloru tła
    private Bitmap blurSrc, blurBmp;
    private final Path path = new Path();
    private final RectF rf = new RectF();

    private float s = 1f;              // skala tekstu (suwak "Wielkość tekstu", 3 = 1.0)
    private MediaInfo info;
    private int mode = IslandManager.COLLAPSED;
    private boolean morphing;

    private Bitmap colorSrc;
    private Pal coverPal;

    // equalizer
    private final float[] viz = new float[6];
    private final float[] vizT = new float[6];
    private final float[] peak = new float[4];
    private float phase;

    // klawisze i pasek
    private final Rect rBar = new Rect();
    private final Rect[] rBtn = {new Rect(), new Rect(), new Rect(), new Rect(), new Rect()};
    private int[] btnIds = {};
    private int hot;
    private boolean seeking;
    private float downX, downY;
    private boolean swiped;
    private float seekFrac = -1;

    // tytuł (łamany na wiersze)
    private StaticLayout titleLayout;
    private String titleKey = "";

    public IslandView(Context c, IslandManager m) {
        super(c);
        mgr = m;
        dp = c.getResources().getDisplayMetrics().density;
        f400 = font(c, "onest400.ttf", Typeface.NORMAL);
        f600 = font(c, "onest600.ttf", Typeface.BOLD);
        f700 = font(c, "onest700.ttf", Typeface.BOLD);
        sp.setStyle(Paint.Style.STROKE);
        sp.setStrokeCap(Paint.Cap.ROUND);
        tp.setFontFeatureSettings("'tnum'");
        reloadCfg();
        gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                firstTapMode = mode;
                if (onBtn(e) || dtapKey() == null) {
                    tapHandled = true;
                    tap(e.getX(), e.getY());
                }
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (tapHandled) {
                    tapHandled = false;
                    return true;
                }
                tap(e.getX(), e.getY());
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                tapHandled = false;
                noLong = true;
                if (mode != firstTapMode) return true;
                String k = dtapKey();
                if (onBtn(e) || k == null) tap(e.getX(), e.getY());
                else mgr.onGesture(k);
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                if (noLong || !isAttachedToWindow() || !mgr.isVisible()) return;
                hot = 0;
                invalidate();
                mgr.onGesture(mode == IslandManager.EXPANDED ? Cfg.HOLD_E : Cfg.HOLD_C);
            }
        });
    }

    private static Typeface font(Context c, String name, int fallback) {
        try {
            return Typeface.createFromAsset(c.getAssets(), name);
        } catch (Exception e) {
            return Typeface.create(Typeface.SANS_SERIF, fallback);
        }
    }

    private boolean tapHandled;
    private int firstTapMode = -1;
    private boolean noLong;

    private boolean onBtn(MotionEvent e) {
        return mode == IslandManager.EXPANDED && buttonAt(e.getX(), e.getY()) != 0;
    }

    private String dtapKey() {
        String k = mode == IslandManager.EXPANDED ? Cfg.DTAP_E : Cfg.DTAP_C;
        return Cfg.i(getContext(), k) == IslandManager.ACT_NONE ? null : k;
    }

    // ===================== konfiguracja =====================

    void reloadCfg() {
        Context c = getContext();
        // suwak 1..4 jak w BluePill; 3 to zwykła wielkość
        s = 0.7f + 0.1f * Math.max(1, Math.min(4, Cfg.i(c, Cfg.SCALE)));
        colorSrc = null;
        titleKey = "";
        updatePal();
        requestLayout();
        invalidate();
    }

    private float d(float v) {
        return v * dp;
    }

    /** dp przeskalowane suwakiem wielkości tekstu */
    private float ds(float v) {
        return v * dp * s;
    }

    private int coverSide(int w) {
        return Math.round(Math.max(ds(96), Math.min(ds(150), w * 0.34f)));
    }

    private int expW() {
        return Math.max((int) Cfg.dp(getContext(), Cfg.i(getContext(), Cfg.EW)), minExpandedWidth());
    }

    // pionowy rozkład rozwiniętej (od góry okna)
    private float timeTop(int cover) { return cover + ds(12); }
    private float timeH() { return ds(40); }
    private float barY(int cover) { return timeTop(cover) + timeH() + ds(10); }
    private float keysTop(int cover) { return barY(cover) + ds(20); }
    private float keyH() { return ds(40); }

    private boolean compact() {
        return Cfg.i(getContext(), Cfg.EXP_SIZE) == 0;
    }

    // kompaktowa: mała okładka z tytułem obok, czasy po bokach paska, klawisze
    private float cPad() { return ds(14); }
    /** Okładka kompaktowej sięga od góry treści do rzędu przycisków (pasek jest obok niej). */
    private float cCover() { return cKeysTop() - ds(12) - cTop(); }
    /** Góra treści kompaktowej: pod aparatem, gdy wyspa leży na nim (aparat nie zasłania tytułu). */
    private float cTop() { return Math.max(cPad(), camInset()); }
    private float cRowY() { return cTop() + cCover() + ds(20); }       // środek wiersza z paskiem

    /** Dolna krawędź aparatu od góry okna (+ odstęp), 0 gdy wyspa nie leży na aparacie. */
    private float camInset() {
        if (topCut == null) topCut = Cfg.hasTopCutout(getContext());
        if (!mgr.overStatusBar() || !topCut) return 0;
        float ch = Cfg.dp(getContext(), Cfg.i(getContext(), Cfg.CH));
        return ch / 2 + cameraHalf((int) ch) + d(5);
    }
    private float cKeysTop() { return cTop() + ds(64 + 20 + 18); }   // wysokość okna jak dawniej
    private float cKeyH() { return ds(38); }

    int expandedHeight() {
        if (compact()) return Math.round(cKeysTop() + cKeyH() + cPad());
        int cover = coverSide(expW());
        return Math.round(keysTop(cover) + keyH() + ds(16));
    }

    int minExpandedWidth() {
        int n = buttonIds().length;
        return Math.round(n * ds(48) + (n - 1) * ds(6) + 2 * ds(16));
    }

    private int[] buttonIds() {
        switch (Cfg.i(getContext(), Cfg.BTN_MODE)) {
            case 1:
                return new int[]{IslandManager.BTN_BACK, IslandManager.BTN_PLAY, IslandManager.BTN_FWD};
            case 2:
                return new int[]{IslandManager.BTN_PREV, IslandManager.BTN_PLAY, IslandManager.BTN_NEXT};
            default:
                return new int[]{IslandManager.BTN_PREV, IslandManager.BTN_BACK, IslandManager.BTN_PLAY,
                        IslandManager.BTN_FWD, IslandManager.BTN_NEXT};
        }
    }

    void setInfo(MediaInfo m) {
        info = m;
        updatePal();
        restartTick();
        invalidate();
    }

    void setMode(int m) {
        if (mode != m) {
            mode = m;
            seeking = false;
            hot = 0;
        }
        restartTick();
        invalidate();
    }

    void setMorphing(boolean on) {
        morphing = on;
        invalidate();
    }

    /** Tryb kolorów: "light", "dark", "cover", "auto" (inne wartości, np. z BluePill = auto). */
    private void updatePal() {
        Context c = getContext();
        String m = Cfg.s(c, Cfg.COLOR_MODE);
        Bitmap cov = info != null ? info.cover : null;
        if ("cover".equals(m) && cov != null) {
            if (colorSrc != cov) {
                colorSrc = cov;
                coverPal = fromTheme(Theme.forCoverColors(cov));
            }
            pal = coverPal;
        } else if ("light".equals(m)) {
            pal = light();
        } else if ("dark".equals(m)) {
            pal = dark();
        } else {
            boolean night = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            pal = night ? dark() : light();
        }
    }

    @Override
    protected void onConfigurationChanged(Configuration nc) {
        super.onConfigurationChanged(nc);
        updatePal();
        invalidate();
    }

    // ===================== rysowanie =====================

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (morphing || info == null) {
            // w trakcie zmiany rozmiaru: zaokrąglony kształt w kolorze tła
            fp.setColor(pal.bg);
            float r = Math.min(h / 2f, d(18));
            rf.set(0, 0, w, h);
            c.drawRoundRect(rf, r, r, fp);
            return;
        }
        if (mode == IslandManager.EXPANDED) drawExpanded(c, w, h);
        else drawCollapsed(c, w, h);
    }

    // ---------- zwinięta ----------

    static final class CLayout {
        int width;
        int camX;
        int ringR;        // promień pierścienia (środek kreski)
        int eqL = -1, eqR = -1;
        int timeL = -1, timeR = -1;
        int coverL = -1, coverR = -1;   // okładka obok pierścienia (gdy w środku jest aparat)
        boolean combo;                  // okładka i equalizer w jednej pigułce (eqL..eqR)
        boolean join;                   // wszystko w jednej pastylce (pillL..pillR, wysokość th)
        int pillL, pillR;
        float th;                       // wysokość pigułek
    }

    private Boolean topCut;
    int laidCells = -1;
    Runnable relayout;

    private float ringStroke() {
        return d(3);
    }

    private float tagH(int h) {
        return Math.min(h * 0.78f, ds(28));
    }

    private float tagGap() {
        return d(6);
    }

    private void timePaint() {
        tp.setTypeface(f700);
        tp.setTextSize(ds(15.5f));
    }

    private int timeTagW(String t) {
        timePaint();
        // szerokość z cyframi tabelarycznymi: liczymy jak dla zer, żeby etykieta nie skakała
        String z = t.replaceAll("[0-9]", "0");
        return Math.round(tp.measureText(z) + 2 * ds(9));
    }

    private int eqTagW() {
        return Math.round(4 * ds(3.5f) + 3 * ds(2.5f) + 2 * ds(8));
    }

    private String remText() {
        return "\u2212" + fmt(info != null ? info.remainingMs() : 0);
    }

    CLayout collapsedLayout(int h, int baseW) {
        Context ctx = getContext();
        boolean eq = Cfg.b(ctx, Cfg.SHOW_EQ);
        boolean time = Cfg.b(ctx, Cfg.COL_TIME) && (info == null || info.durationMs > 0);
        if (topCut == null) topCut = Cfg.hasTopCutout(ctx);
        boolean cam = mgr.overStatusBar() && topCut;
        int camHalf = cam ? cameraHalf(h) : 0;
        int gapCfg = (int) Cfg.dp(ctx, Cfg.i(ctx, Cfg.CAM_GAP));
        // bez aparatu w środku pierścienia jest mała okładka
        int ringR = cam ? Math.round(camHalf + d(3) + gapCfg / 2f + ringStroke() / 2)
                : Math.round(h / 2f - ringStroke());
        ringR = Math.max(Math.round(d(6)), Math.min(ringR, Math.round(h / 2f - ringStroke() / 2)));
        String rem = remText();
        laidCells = rem.length();
        int tw = time ? timeTagW(rem) : 0;
        int ew = eq ? eqTagW() : 0;
        int core = Math.round(ringR + ringStroke() / 2 + tagGap());
        CLayout L = new CLayout();
        L.ringR = ringR;
        L.join = Cfg.b(ctx, Cfg.COL_JOIN);
        // pastylka ma wysokość tagów, a pierścień przy aparacie wystaje lekko ponad jej obrys
        L.th = tagH(h);
        if (!cam) {
            // okładka jest w środku pierścienia: equalizer po lewej, czas po prawej
            int half = Math.max(core + ew, core + tw) + Math.round(d(2));
            L.width = 2 * half;
            L.camX = half;
            if (eq) { L.eqR = half - core; L.eqL = L.eqR - ew; }
            if (time) { L.timeL = half + core; L.timeR = L.timeL + tw; }
            return pill(L, half, core);
        }
        // w środku pierścienia jest aparat: okładka idzie na bok, jak w BluePill
        // z czasem:  [okładka][equalizer] (aparat) [czas]
        // bez czasu: [okładka] (aparat) [equalizer]
        int cw = Math.round(L.th);
        if (eq && time) {
            // [okładka + equalizer] (aparat) [czas] – dwie pigułki tej samej szerokości
            int in = Math.round(ds(2));
            int cd = cw - 2 * in;
            int eqw = Math.round(4 * ds(3.5f) + 3 * ds(2.5f));
            int pw = in + cd + Math.round(ds(7)) + eqw + Math.round(ds(10));
            int side = Math.max(pw, tw);
            int half = core + side + Math.round(d(2));
            L.width = 2 * half;
            L.camX = half;
            L.combo = true;
            L.eqR = half - core; L.eqL = L.eqR - side;
            L.coverL = L.eqL + in; L.coverR = L.coverL + cd;
            L.timeL = half + core; L.timeR = L.timeL + side;
            return pill(L, half, core);
        }
        // [okładka] (aparat) [czas albo equalizer]
        int rw = time ? tw : (eq ? ew : 0);
        int half = core + Math.max(cw, rw) + Math.round(d(2));
        L.width = 2 * half;
        L.camX = half;
        L.coverR = half - core; L.coverL = L.coverR - cw;
        if (time) { L.timeL = half + core; L.timeR = L.timeL + tw; }
        else if (eq) { L.eqL = half + core; L.eqR = L.eqL + ew; }
        return pill(L, half, core);
    }

    /** Wspólna pastylka: od skrajnego lewego do skrajnego prawego elementu, symetrycznie wokół aparatu. */
    private CLayout pill(CLayout L, int half, int core) {
        if (!L.join) return L;
        int side = Math.round(L.ringR + ringStroke() / 2 + d(2.5f));
        if (L.eqL >= 0) side = Math.max(side, half - L.eqL);
        if (L.coverL >= 0) side = Math.max(side, half - L.coverL);
        if (L.timeR >= 0) side = Math.max(side, L.timeR - half);
        if (L.eqR >= 0) side = Math.max(side, L.eqR - half);
        L.pillL = half - side;
        L.pillR = half + side;
        return L;
    }

    /** Kolor pierścienia, który na pewno odróżnia się od tła pod nim (także w kolorach z okładki). */
    private int ringOn(int want, int bg) {
        if (contrast(want, bg) >= 2.2) return want;
        if (contrast(pal.tagTx, bg) >= 2.2) return pal.tagTx;
        return lum(bg) < 0.18 ? 0xFFFFFFFF : 0xFF111111;
    }

    private static double contrast(int a, int b) {
        double la = lum(a), lb = lum(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private void drawCollapsed(Canvas c, int w, int h) {
        CLayout L = collapsedLayout(h, (int) Cfg.dp(getContext(), Cfg.i(getContext(), Cfg.CW)));
        if (L.width != w && !morphing && relayout != null) post(relayout);
        float cy = h / 2f, cx = L.camX;
        boolean cam = mgr.overStatusBar() && topCut != null && topCut;
        // pierścień: ślad + postęp
        float frac = progress();
        float th = L.th, tr = th / 2;
        if (L.join) {
            fp.setColor(pal.tagBg);
            rf.set(L.pillL, cy - th / 2, L.pillR, cy + th / 2);
            c.drawRoundRect(rf, tr, tr, fp);
            // wybrzuszenie wokół pierścienia w kolorze pastylki
            c.drawCircle(cx, cy, Math.min(h / 2f, L.ringR + ringStroke() / 2 + d(2.5f)), fp);
        }
        // pierścień zawsze odcina się od tła: na pastylce od jej koloru, osobno od czarnego paska stanu
        int under = L.join ? pal.tagBg : (cam ? 0xFF000000 : pal.tagBg);
        int ringCol = ringOn(L.join ? pal.eq : pal.ring, under);
        // ślad pierścienia: na jasnym tle mocniejszy, żeby szary nie znikał na białym
        int ringTrack = (ringCol & 0x00FFFFFF) | (lum(under) > 0.4 ? 0x80000000 : 0x55000000);
        sp.setStrokeWidth(ringStroke());
        sp.setColor(ringTrack);
        c.drawCircle(cx, cy, L.ringR, sp);
        if (!cam) {
            // brak aparatu: tło i okładka w środku pierścienia
            fp.setColor(pal.tagBg);
            c.drawCircle(cx, cy, L.ringR + ringStroke() / 2, fp);
            drawCoverCircle(c, cx, cy, L.ringR - ringStroke());
            sp.setColor(ringTrack);
            c.drawCircle(cx, cy, L.ringR, sp);
        } else {
            // osobno: czarne kółko pod aparatem, żeby szczelina między aparatem a pierścieniem była równa;
            // w pastylce szczelina ma jej kolor – ciemny pierścień nie zlewa się wtedy z czarnym aparatem
            if (!L.join) {
                fp.setColor(0xFF000000);
                c.drawCircle(cx, cy, L.ringR - ringStroke() / 2, fp);
            }
        }
        sp.setColor(ringCol);
        rf.set(cx - L.ringR, cy - L.ringR, cx + L.ringR, cy + L.ringR);
        if (frac > 0) c.drawArc(rf, -90, Math.max(2f, 360f * frac), false, sp);

        if (L.eqL >= 0) {
            if (!L.join) {
                fp.setColor(pal.tagBg);
                rf.set(L.eqL, cy - th / 2, L.eqR, cy + th / 2);
                c.drawRoundRect(rf, tr, tr, fp);
            }
            float eqw = 4 * ds(3.5f) + 3 * ds(2.5f);
            float a = L.combo ? L.coverR : L.eqL, b = L.eqR;
            drawEq(c, (a + b - eqw) / 2f, cy, Math.min(th, ds(28)) - ds(10));
        }
        if (L.combo) {
            float r = (L.coverR - L.coverL) / 2f;
            drawCoverCircle(c, L.coverL + r, cy, r);
        } else if (L.coverL >= 0) {
            float r = (L.coverR - L.coverL) / 2f;
            float ccx = (L.coverL + L.coverR) / 2f;
            fp.setColor(pal.tagBg);
            c.drawCircle(ccx, cy, r, fp);
            drawCoverCircle(c, ccx, cy, r - (L.join ? ds(3) : d(1.5f)));
        }
        if (L.timeL >= 0) {
            if (!L.join) {
                fp.setColor(pal.tagBg);
                rf.set(L.timeL, cy - th / 2, L.timeR, cy + th / 2);
                c.drawRoundRect(rf, tr, tr, fp);
            }
            timePaint();
            tp.setColor(pal.tagTx);
            tp.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = tp.getFontMetrics();
            c.drawText(remText(), (L.timeL + L.timeR) / 2f, cy - (fm.ascent + fm.descent) / 2, tp);
            tp.setTextAlign(Paint.Align.LEFT);
        }
    }

    private float progress() {
        if (info == null || info.durationMs <= 0) return 0;
        long pos = info.position();
        if (seeking && seekFrac >= 0) return seekFrac;
        return Math.max(0f, Math.min(1f, pos / (float) info.durationMs));
    }

    private void drawCoverCircle(Canvas c, float cx, float cy, float r) {
        if (r <= 0) return;
        c.save();
        path.reset();
        path.addCircle(cx, cy, r, Path.Direction.CW);
        c.clipPath(path);
        if (!drawCover(c, Math.round(cx - r), Math.round(cy - r), Math.round(2 * r))) {
            fp.setColor(pal.played);
            c.drawCircle(cx, cy, r, fp);
        }
        c.restore();
    }

    /** Equalizer w etykiecie: style 0 słupki, 1 fala, 2 kropki. */
    private void drawEq(Canvas c, float left, float cy, float maxH) {
        int style = Cfg.i(getContext(), Cfg.EQ_STYLE);
        boolean playing = info.playing;
        float bw = ds(3.5f), gap = ds(2.5f);
        fp.setColor(pal.eq);
        if (style == 1) {
            float w = 4 * bw + 3 * gap;
            sp.setStrokeWidth(d(1.6f));
            sp.setColor(pal.eq);
            path.reset();
            for (int i = 0; i <= 24; i++) {
                float x = left + w * i / 24f;
                float a = playing ? (float) Math.sin(i / 24f * Math.PI * 3 + phase) * (0.25f + 0.75f * viz[i % 4]) : 0;
                float y = cy + a * maxH / 2f;
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            c.drawPath(path, sp);
        } else if (style == 2) {
            for (int i = 0; i < 4; i++) {
                float x = left + i * (bw + gap) + bw / 2;
                int dots = playing ? 1 + Math.round(viz[i] * 2) : 1;
                for (int k = 0; k < dots; k++) {
                    float y = cy + maxH / 2 - bw / 2 - k * (bw + gap);
                    c.drawCircle(x, y, bw / 2, fp);
                }
            }
        } else if (style == 3) {
            // Lustro: słupki rosną od środka w górę i w dół
            for (int i = 0; i < 4; i++) {
                float x = left + i * (bw + gap);
                float bh = playing ? Math.max(bw, viz[i] * maxH) : bw;
                rf.set(x, cy - bh / 2, x + bw, cy + bh / 2);
                c.drawRoundRect(rf, bw / 2, bw / 2, fp);
            }
        } else if (style == 4) {
            // Kapsle: przygaszone słupki i jasny szczyt, który opada wolniej
            float capH = ds(2.2f), room = maxH - capH - ds(1.5f);
            for (int i = 0; i < 4; i++) {
                float x = left + i * (bw + gap);
                float bh = playing ? Math.max(bw, viz[i] * room) : bw;
                fp.setColor(dim(pal.eq));
                rf.set(x, cy + maxH / 2 - bh, x + bw, cy + maxH / 2);
                c.drawRoundRect(rf, bw / 2, bw / 2, fp);
                float pk = playing ? Math.max(viz[i], peak[i]) * room : bw;
                float top = cy + maxH / 2 - Math.max(bh, pk) - ds(1.5f) - capH;
                fp.setColor(pal.eq);
                rf.set(x, top, x + bw, top + capH);
                c.drawRoundRect(rf, capH / 2, capH / 2, fp);
            }
        } else if (style == 5) {
            // Oscyloskop: gęsta, drgająca linia sygnału, wygaszona na brzegach
            float w = 4 * bw + 3 * gap;
            sp.setStrokeWidth(d(1.3f));
            sp.setColor(pal.eq);
            path.reset();
            for (int i = 0; i <= 40; i++) {
                float t = i / 40f;
                float env = (float) Math.sin(t * Math.PI);
                float a = playing ? env * (float) Math.sin(t * Math.PI * 8 + phase * 1.6f) * (0.35f + 0.65f * viz[i % 6]) : 0;
                float x = left + w * t, y = cy + a * maxH / 2f;
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            c.drawPath(path, sp);
        } else if (style == 6) {
            // Kreski: siedem cienkich kresek od środka
            float w = 4 * bw + 3 * gap, lw = ds(1.8f), lg = (w - 7 * lw) / 6;
            for (int i = 0; i < 7; i++) {
                float x = left + i * (lw + lg);
                float v = (viz[i % 6] + viz[(i + 2) % 6]) / 2f;
                float bh = playing ? Math.max(lw, v * maxH) : lw;
                rf.set(x, cy - bh / 2, x + lw, cy + bh / 2);
                c.drawRoundRect(rf, lw / 2, lw / 2, fp);
            }
        } else if (style == 7) {
            // Puls: trzy koła pulsujące w rytm muzyki
            float w = 4 * bw + 3 * gap, cx = left + w / 2;
            float v = playing ? (viz[0] + viz[1] + viz[2] + viz[3]) / 4f : 0.3f;
            float r = maxH / 2;
            fp.setColor(dim(dim(pal.eq)));
            c.drawCircle(cx, cy, r * (0.70f + 0.30f * v), fp);
            fp.setColor(dim(pal.eq));
            c.drawCircle(cx, cy, r * (0.45f + 0.25f * v), fp);
            fp.setColor(pal.eq);
            c.drawCircle(cx, cy, r * 0.30f, fp);
        } else if (style == 8) {
            // Schody: słupki z czterech klocków, jak diody korektora
            float sg = ds(1.2f), sh = (maxH - 3 * sg) / 4;
            for (int i = 0; i < 4; i++) {
                float x = left + i * (bw + gap);
                int n = playing ? Math.max(1, Math.round(viz[i] * 4)) : 1;
                for (int k = 0; k < n; k++) {
                    float y1 = cy + maxH / 2 - k * (sh + sg);
                    rf.set(x, y1 - sh, x + bw, y1);
                    c.drawRoundRect(rf, ds(0.8f), ds(0.8f), fp);
                }
            }
        } else {
            for (int i = 0; i < 4; i++) {
                float x = left + i * (bw + gap);
                float bh = playing ? Math.max(bw, viz[i] * maxH) : bw;
                rf.set(x, cy + maxH / 2 - bh, x + bw, cy + maxH / 2);
                c.drawRoundRect(rf, bw / 2, bw / 2, fp);
            }
        }
        fp.setColor(pal.eq);
    }

    /** Kolor przygaszony o połowę (przezroczystość) – do drugiego planu equalizera. */
    private static int dim(int c) {
        return (c & 0x00FFFFFF) | ((((c >>> 24) * 45) / 100) << 24);
    }

    // ---------- rozwinięta ----------

    private void drawExpanded(Canvas c, int w, int h) {
        float rad = d(18);
        c.save();
        path.reset();
        rf.set(0, 0, w, h);
        path.addRoundRect(rf, rad, rad, Path.Direction.CW);
        c.clipPath(path);
        fp.setColor(pal.bg);
        c.drawRect(0, 0, w, h, fp);
        if (compact()) drawCompact(c, w);
        else drawLarge(c, w);
        c.restore();
    }

    private StaticLayout titleFor(String title, float avail, float size, int maxLines) {
        String key = title + "|" + (int) avail + "|" + size + "|" + maxLines + "|" + pal.tx;
        if (!key.equals(titleKey)) {
            titleKey = key;
            TextPaint ttp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            ttp.setTypeface(f700);
            ttp.setTextSize(size);
            ttp.setLetterSpacing(-0.02f);
            ttp.setColor(pal.tx);
            titleLayout = StaticLayout.Builder.obtain(title, 0, title.length(), ttp, Math.max(1, (int) avail))
                    .setMaxLines(Math.max(1, maxLines)).setEllipsize(TextUtils.TruncateAt.END)
                    .setLineSpacing(0, 0.95f).setIncludePad(false).build();
        }
        return titleLayout;
    }

    private String titleText() {
        return info.title.isEmpty() ? getContext().getString(R.string.no_title) : info.title;
    }

    private void drawCompact(Canvas c, int w) {
        float pad = cPad(), cov = cCover(), top = cTop();
        if (Cfg.b(getContext(), Cfg.EXP_BLUR)) drawBlurBackdrop(c, w, expandedHeight());

        // okładka z cieniem i cienką obwódką – nie zlewa się z tłem ani na jasnym, ani na ciemnym
        float cr = ds(14);
        rf.set(pad, top, pad + cov, top + cov);
        coverShadow(pal.bg);
        c.drawRoundRect(rf, cr, cr, shp);
        c.save();
        path.reset();
        path.addRoundRect(rf, cr, cr, Path.Direction.CW);
        c.clipPath(path);
        if (!drawCover(c, Math.round(pad), Math.round(top), Math.round(cov))) {
            fp.setColor(pal.key);
            c.drawRect(rf, fp);
        }
        c.restore();

        // prawa kolumna: tytuł, pod nim wykonawca i pogrubiony czas „zostało”, na dole mały czas „minęło”
        // i gruby pasek. Cały blok stoi na środku wysokości okładki, więc przy krótkim tytule nie ma dziury.
        float tx = pad + cov + ds(14), right = w - pad, tAvail = right - tx;
        long dur = info.durationMs, pos = info.position();
        if (seeking && seekFrac >= 0 && dur > 0) pos = (long) (seekFrac * dur);
        float bh = ds(7);

        tp.setTypeface(f600);
        tp.setTextSize(ds(14.5f));
        Paint.FontMetrics am = tp.getFontMetrics();
        float below = ds(3) - am.ascent + ds(11) + am.descent + ds(6.5f);   // od dołu tytułu do dołu kropki paska
        float room = cov - below - ds(1);

        // tytuł: krótki w jednej linii dostaje 24 sp; inaczej 2 linie po 20 / 18 / 16,5 sp, w ostateczności 1 linia
        StaticLayout tl = titleFor(titleText(), tAvail, ds(24), 1);
        if (tl.getEllipsisCount(0) > 0 || tl.getHeight() > room) {
            tl = titleFor(titleText(), tAvail, ds(20), 2);
            if (tl.getHeight() > room) tl = titleFor(titleText(), tAvail, ds(18), 2);
            if (tl.getHeight() > room) tl = titleFor(titleText(), tAvail, ds(16.5f), 2);
            if (tl.getHeight() > room) tl = titleFor(titleText(), tAvail, ds(18), 1);
        }
        float block = tl.getHeight() + below;
        float ty = top + Math.max(0, (cov - block) / 2);
        c.save();
        c.translate(tx, ty);
        tl.draw(c);
        c.restore();

        float rowBase = ty + tl.getHeight() + ds(3) - am.ascent;
        float barMid = rowBase + am.descent + ds(11);

        // czas „zostało”, pogrubiony, po prawej
        String rem = dur > 0 ? "\u2212" + fmt((long) (Math.max(0, dur - pos) / (info.speed > 0 ? info.speed : 1f))) : "--:--";
        if (dur > 0 && Math.abs(info.speed - 1f) > 0.01f) rem = speedLabel(info.speed) + " " + rem;
        tp.setTypeface(f700);
        tp.setTextSize(ds(15.5f));
        tp.setColor(pal.tx);
        tp.setTextAlign(Paint.Align.RIGHT);
        c.drawText(rem, right, rowBase, tp);
        float used = tp.measureText(rem) + ds(12);
        tp.setTextAlign(Paint.Align.LEFT);

        // wykonawca (bez nazwy aplikacji)
        String artist = info.sub;
        int dot = info.sub.lastIndexOf(" \u00B7 ");
        if (dot >= 0) artist = info.sub.substring(0, dot);
        tp.setTypeface(f600);
        tp.setTextSize(ds(14.5f));
        tp.setColor(pal.mu);
        c.drawText(TextUtils.ellipsize(artist, tp, Math.max(0, tAvail - used), TextUtils.TruncateAt.END).toString(), tx, rowBase, tp);

        // mały czas „minęło” i pasek
        String now = fmt(pos);
        tp.setTextSize(ds(12.5f));
        tp.setColor((pal.tx & 0x00FFFFFF) | 0xAA000000);
        Paint.FontMetrics nm = tp.getFontMetrics();
        c.drawText(now, tx, barMid - (nm.ascent + nm.descent) / 2, tp);
        float bl = tx + tp.measureText(now.length() > 5 ? now : "00:00") + ds(8);
        drawBar(c, bl, right, barMid - bh / 2, bh, dur, pos);
        if (!seeking) {
            float frac = dur > 0 ? Math.max(0f, Math.min(1f, pos / (float) dur)) : 0;
            fp.setColor(pal.played);
            c.drawCircle(bl + (right - bl) * frac, barMid, ds(6.5f), fp);
        }

        drawKeys(c, w, pad, cKeysTop(), cKeyH());
    }

    /**
     * Cień pod okładką rozwiniętej wyspy, dobrany do tła: na ciemnym jasna, neutralna poświata
     * lekko przesunięta w dół (ciemny cień byłby niewidoczny), na jasnym zwykły ciemny cień – efekt 3D.
     */
    private void coverShadow(int bg) {
        shp.setColor(bg);
        if (lum(bg) < 0.18) shp.setShadowLayer(ds(5.5f), 0, ds(1.5f), 0x82E1E1E6);
        else shp.setShadowLayer(ds(6), 0, ds(2.5f), 0xAA000000);
    }

    /** Rozmyta okładka w tle: wyraźna przy okładce, w prawo przechodzi w kolor tła. */
    private void drawBlurBackdrop(Canvas c, int w, int h) {
        if (info == null || info.cover == null) return;
        if (blurSrc != info.cover || blurBmp == null) {
            blurSrc = info.cover;
            try {
                Bitmap b = info.cover;
                int m = Math.min(b.getWidth(), b.getHeight());
                Bitmap sq = Bitmap.createBitmap(b, (b.getWidth() - m) / 2, (b.getHeight() - m) / 2, m, m);
                Bitmap tiny = Bitmap.createScaledBitmap(sq, 10, 10, true);
                Bitmap mid = Bitmap.createScaledBitmap(tiny, 40, 40, true);
                blurBmp = Bitmap.createScaledBitmap(mid, 160, 160, true);
            } catch (Exception e) {
                blurBmp = null;
                return;
            }
        }
        // kadr środka okładki rozciągnięty na całe okno, 45% krycia
        int bw = blurBmp.getWidth(), bh = blurBmp.getHeight();
        float ar = w / (float) h;
        int sh = Math.round(bw / ar);
        Rect src = sh <= bh ? new Rect(0, (bh - sh) / 2, bw, (bh - sh) / 2 + sh) : new Rect(0, 0, bw, bh);
        bp.setAlpha(115);
        c.drawBitmap(blurBmp, src, new Rect(0, 0, w, h), bp);
        // w prawo coraz bardziej zwykłe tło
        gp.setShader(new LinearGradient(0, 0, w * 0.8f, 0, pal.bg & 0x00FFFFFF, pal.bg, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, gp);
        gp.setShader(null);
    }

    private void drawBar(Canvas c, float l, float r, float top, float bh, long dur, long pos) {
        fp.setColor(pal.track);
        rf.set(l, top, r, top + bh);
        c.drawRoundRect(rf, bh / 2, bh / 2, fp);
        float frac = dur > 0 ? Math.max(0f, Math.min(1f, pos / (float) dur)) : 0;
        if (frac > 0) {
            fp.setColor(pal.played);
            rf.set(l, top, l + (r - l) * frac, top + bh);
            c.drawRoundRect(rf, bh / 2, bh / 2, fp);
        }
        if (seeking) {
            fp.setColor(pal.played);
            c.drawCircle(l + (r - l) * frac, top + bh / 2, ds(8), fp);
        }
        rBar.set((int) l, (int) (top - ds(14)), (int) r, (int) (top + bh + ds(12)));
    }

    private void drawLarge(Canvas c, int w) {
        int cov = coverSide(w);
        if (Cfg.b(getContext(), Cfg.EXP_BLUR)) drawBlurBackdrop(c, w, expandedHeight());

        // okładka w rogu: cień w stronę tła i cienka linia na krawędziach, żeby się nie zlewała
        rf.set(0, 0, cov, cov);
        coverShadow(pal.bg);
        c.drawRect(rf, shp);
        if (!drawCover(c, 0, 0, cov)) {
            fp.setColor(pal.key);
            c.drawRect(0, 0, cov, cov, fp);
            tp.setTypeface(f700);
            tp.setTextSize(cov * 0.4f);
            tp.setColor(pal.mu);
            tp.setTextAlign(Paint.Align.CENTER);
            c.drawText("\u266B", cov / 2f, cov * 0.64f, tp);
            tp.setTextAlign(Paint.Align.LEFT);
        }

        // tytuł i wykonawca razem, wyśrodkowane obok okładki
        float pad = ds(16);
        float tx = cov + pad, tAvail = w - tx - pad;
        float top = Math.max(ds(14), camInset()), bottom = cov - ds(10);
        tp.setTypeface(f600);
        tp.setTextSize(ds(15f));
        Paint.FontMetrics am = tp.getFontMetrics();
        float artH = am.descent - am.ascent;
        float room = bottom - top - ds(4) - artH;
        StaticLayout tl = titleFor(titleText(), tAvail, ds(24), 1);
        if (tl.getEllipsisCount(0) > 0 || tl.getHeight() > room) {
            tl = null;
            for (float sz : new float[]{21, 19, 17}) {
                StaticLayout t = titleFor(titleText(), tAvail, ds(sz), 1);
                int n = Math.max(1, (int) (room / (t.getHeight())));
                t = titleFor(titleText(), tAvail, ds(sz), n);
                tl = t;
                if (t.getEllipsisCount(t.getLineCount() - 1) == 0 && t.getHeight() <= room) break;
            }
        }
        float block = tl.getHeight() + ds(4) + artH;
        float ty = top + Math.max(0, (bottom - top - block) / 2);
        c.save();
        c.translate(tx, ty);
        tl.draw(c);
        c.restore();
        String artist = info.sub;
        int dot = info.sub.lastIndexOf(" \u00B7 ");
        if (dot >= 0) artist = info.sub.substring(0, dot);
        tp.setTypeface(f600);
        tp.setTextSize(ds(15f));
        tp.setColor(pal.mu);
        c.drawText(TextUtils.ellipsize(artist, tp, tAvail, TextUtils.TruncateAt.END).toString(),
                tx, ty + tl.getHeight() + ds(4) - am.ascent, tp);

        // czasy jak w kompaktowej: mały „minęło z całości” po lewej, duży pogrubiony „zostało” po prawej
        long dur = info.durationMs, pos = info.position();
        if (seeking && seekFrac >= 0 && dur > 0) pos = (long) (seekFrac * dur);
        float base = timeTop(cov) + ds(32);
        if (dur > 0) {
            long remMs = (long) (Math.max(0, dur - pos) / (info.speed > 0 ? info.speed : 1f));
            tp.setTypeface(f700);
            tp.setTextSize(ds(34));
            tp.setLetterSpacing(-0.03f);
            tp.setColor(pal.tx);
            tp.setTextAlign(Paint.Align.RIGHT);
            c.drawText("\u2212" + fmt(remMs), w - pad, base, tp);
            tp.setTextAlign(Paint.Align.LEFT);
            tp.setLetterSpacing(0);
        }
        String small = fmt(pos) + (dur > 0 ? "  " + (lang() ? "z " : "of ") + fmt(dur) : "");
        if (dur > 0 && Math.abs(info.speed - 1f) > 0.01f) small += "  \u00B7  " + speedLabel(info.speed);
        tp.setTypeface(f600);
        tp.setTextSize(ds(14f));
        tp.setColor((pal.tx & 0x00FFFFFF) | 0xAA000000);
        c.drawText(small, pad, base, tp);

        // gruby pasek z kropką
        float bh = ds(7), bt = barY(cov) - ds(1);
        drawBar(c, pad, w - pad, bt, bh, dur, pos);
        if (!seeking) {
            float frac = dur > 0 ? Math.max(0f, Math.min(1f, pos / (float) dur)) : 0;
            fp.setColor(pal.played);
            c.drawCircle(pad + (w - 2 * pad) * frac, bt + bh / 2, ds(6.5f), fp);
        }

        drawKeys(c, w, pad, keysTop(cov), keyH());
    }

    private void drawKeys(Canvas c, int w, float pad, float kt, float kh) {
        // klawisze
        int[] ids = buttonIds();
        btnIds = ids;
        int nb = ids.length;
        float gap = ds(6);
        // klawisz play szerszy (1,6 zwykłego)
        float units = nb - 1 + 1.6f;
        float kw = (w - 2 * pad - (nb - 1) * gap) / units;
        float x = pad;
        for (int i = 0; i < 5; i++) rBtn[i].setEmpty();
        for (int i = 0; i < nb; i++) {
            boolean play = ids[i] == IslandManager.BTN_PLAY;
            float bw = play ? kw * 1.6f : kw;
            boolean pressed = hot == ids[i];
            int face = play ? pal.play : pal.key, ink = play ? pal.playTx : pal.keyTx;
            if (pressed) { face = pal.played; ink = pal.bg; }
            fp.setColor(face);
            rf.set(x, kt, x + bw, kt + kh);
            c.drawRoundRect(rf, ds(10), ds(10), fp);
            float cx = x + bw / 2, cy = kt + kh / 2;
            switch (ids[i]) {
                case IslandManager.BTN_PLAY:
                    playIcon(c, cx, cy, info.playing, ink);
                    break;
                case IslandManager.BTN_PREV:
                    skipIcon(c, cx, cy, false, ink);
                    break;
                case IslandManager.BTN_NEXT:
                    skipIcon(c, cx, cy, true, ink);
                    break;
                default: {
                    String lb = ids[i] == IslandManager.BTN_BACK
                            ? "\u2212" + Cfg.i(getContext(), Cfg.REW_BACK)
                            : "+" + Cfg.i(getContext(), Cfg.REW_FWD);
                    tp.setTypeface(f600);
                    tp.setTextSize(ds(14));
                    tp.setColor(ink);
                    tp.setTextAlign(Paint.Align.CENTER);
                    Paint.FontMetrics fm = tp.getFontMetrics();
                    c.drawText(lb, cx, cy - (fm.ascent + fm.descent) / 2, tp);
                    tp.setTextAlign(Paint.Align.LEFT);
                }
            }
            int p = (int) (gap / 2);
            rBtn[i].set((int) x - p, (int) kt - p, (int) (x + bw) + p, (int) (kt + kh) + p);
            x += bw + gap;
        }
    }

    private boolean lang() {
        return "pl".equals(getResources().getConfiguration().getLocales().get(0).getLanguage());
    }

    private void skipIcon(Canvas c, float cx, float cy, boolean next, int color) {
        fp.setColor(color);
        float hgt = ds(12), tw = ds(9), barW = ds(2.2f);
        float total = tw + barW + ds(1);
        float l = cx - total / 2;
        path.reset();
        if (next) {
            path.moveTo(l, cy - hgt / 2);
            path.lineTo(l + tw, cy);
            path.lineTo(l, cy + hgt / 2);
            path.close();
            rf.set(l + tw + ds(1), cy - hgt / 2, l + total, cy + hgt / 2);
        } else {
            rf.set(l, cy - hgt / 2, l + barW, cy + hgt / 2);
            path.moveTo(l + total, cy - hgt / 2);
            path.lineTo(l + barW + ds(1), cy);
            path.lineTo(l + total, cy + hgt / 2);
            path.close();
        }
        c.drawPath(path, fp);
        c.drawRoundRect(rf, barW / 2, barW / 2, fp);
    }

    private void playIcon(Canvas c, float cx, float cy, boolean playing, int color) {
        fp.setColor(color);
        float hgt = ds(14);
        if (playing) {
            float bw = ds(4), g = ds(4);
            rf.set(cx - g / 2 - bw, cy - hgt / 2, cx - g / 2, cy + hgt / 2);
            c.drawRoundRect(rf, ds(1.2f), ds(1.2f), fp);
            rf.set(cx + g / 2, cy - hgt / 2, cx + g / 2 + bw, cy + hgt / 2);
            c.drawRoundRect(rf, ds(1.2f), ds(1.2f), fp);
        } else {
            float tw = ds(12);
            float l = cx - tw / 2 + ds(1);
            path.reset();
            path.moveTo(l, cy - hgt / 2);
            path.lineTo(l + tw, cy);
            path.lineTo(l, cy + hgt / 2);
            path.close();
            c.drawPath(path, fp);
        }
    }

    /** Okładka przycięta do kwadratu. */
    private boolean drawCover(Canvas c, int l, int t, int size) {
        if (info == null || info.cover == null) return false;
        Bitmap b = info.cover;
        int sw = b.getWidth(), sh = b.getHeight(), m = Math.min(sw, sh);
        Rect src = new Rect((sw - m) / 2, (sh - m) / 2, (sw - m) / 2 + m, (sh - m) / 2 + m);
        try {
            c.drawBitmap(b, src, new Rect(l, t, l + size, t + size), cp);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private int cameraHalf(int h) {
        try {
            android.view.WindowManager wm = getContext().getSystemService(android.view.WindowManager.class);
            android.view.DisplayCutout cut = wm.getDefaultDisplay().getCutout();
            if (cut != null && !cut.getBoundingRects().isEmpty()) {
                Rect r = cut.getBoundingRects().get(0);
                return Math.min(r.width(), r.height()) / 2;
            }
        } catch (Exception ignored) {
        }
        return (int) (h * 0.35f);
    }

    private static int mix(int a, int b, float t) {
        return Color.rgb(Math.round(Color.red(a) * (1 - t) + Color.red(b) * t),
                Math.round(Color.green(a) * (1 - t) + Color.green(b) * t),
                Math.round(Color.blue(a) * (1 - t) + Color.blue(b) * t));
    }

    private static double lum(int c) {
        return (0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)) / 255.0;
    }

    static String speedLabel(float sp) {
        String v = String.format(java.util.Locale.ROOT, "%.2f", sp);
        while (v.endsWith("0")) v = v.substring(0, v.length() - 1);
        if (v.endsWith(".")) v = v.substring(0, v.length() - 1);
        return v + "x";
    }

    static String fmt(long ms) {
        long t = ms / 1000;
        long hh = t / 3600, mm = (t % 3600) / 60, ss = t % 60;
        if (hh > 0) return String.format(java.util.Locale.ROOT, "%d:%02d:%02d", hh, mm, ss);
        return String.format(java.util.Locale.ROOT, "%d:%02d", mm, ss);
    }

    // ===================== odświeżanie =====================

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!isAttachedToWindow() || info == null) return;
            long next;
            if (mode == IslandManager.COLLAPSED) {
                if (!info.playing) return;
                phase += 0.5f;
                for (int i = 0; i < viz.length; i++) {
                    if (rnd.nextFloat() < 0.4f) vizT[i] = 0.2f + rnd.nextFloat() * 0.8f;
                    viz[i] += (vizT[i] - viz[i]) * 0.45f;
                }
                // szczyty opadają wolniej niż słupki (styl „Kapsle”)
                for (int i = 0; i < peak.length; i++) peak[i] = Math.max(viz[i], peak[i] - 0.035f);
                next = 60;
            } else {
                next = 250;
            }
            invalidate();
            postDelayed(this, next);
        }
    };

    private void restartTick() {
        removeCallbacks(tick);
        if (isAttachedToWindow()) post(tick);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        restartTick();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        long t = SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(t, t, MotionEvent.ACTION_CANCEL, 0, 0, 0);
        gd.onTouchEvent(cancel);
        cancel.recycle();
        tapHandled = false;
        super.onDetachedFromWindow();
    }

    // ===================== dotyk =====================

    private void tap(float x, float y) {
        if (mode == IslandManager.COLLAPSED) {
            mgr.onGesture(Cfg.TAP_C);
            return;
        }
        int b = buttonAt(x, y);
        if (b != 0) mgr.onButton(b);
        else mgr.onGesture(Cfg.TAP_E);
    }

    private int buttonAt(float x, float y) {
        int xi = (int) x, yi = (int) y;
        for (int i = 0; i < btnIds.length && i < rBtn.length; i++)
            if (rBtn[i].contains(xi, yi)) return btnIds[i];
        return 0;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        boolean expanded = mode == IslandManager.EXPANDED && !morphing && info != null;
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) noLong = false;
        if (a == MotionEvent.ACTION_OUTSIDE) {
            if (expanded) mgr.onTapExpandedOutside();
            return false;
        }
        if (expanded && Cfg.b(getContext(), Cfg.SEEKBAR)) {
            if (a == MotionEvent.ACTION_DOWN && rBar.contains((int) e.getX(), (int) e.getY())
                    && info.durationMs > 0) {
                seeking = true;
            }
            if (seeking) {
                seekFrac = Math.max(0f, Math.min(1f, (e.getX() - rBar.left) / (float) rBar.width()));
                if (a == MotionEvent.ACTION_UP) {
                    seeking = false;
                    mgr.seekTo((long) (seekFrac * info.durationMs));
                    seekFrac = -1;
                } else if (a == MotionEvent.ACTION_CANCEL) {
                    seeking = false;
                    seekFrac = -1;
                }
                invalidate();
                return true;
            }
        }
        if (mode == IslandManager.COLLAPSED && !morphing && info != null) {
            if (a == MotionEvent.ACTION_DOWN) {
                downX = e.getX();
                downY = e.getY();
                swiped = false;
            } else if (a == MotionEvent.ACTION_MOVE && !swiped) {
                float dx = e.getX() - downX, dy = e.getY() - downY;
                float min = 24 * dp;
                if (Math.abs(dx) > min && Math.abs(dx) > 1.5f * Math.abs(dy)) {
                    swiped = true;
                    mgr.onSwipe(dx < 0);
                    MotionEvent cancel = MotionEvent.obtain(e);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    gd.onTouchEvent(cancel);
                    cancel.recycle();
                    return true;
                }
            }
            if (swiped) return true;
        }
        if (expanded) {
            if (a == MotionEvent.ACTION_DOWN) hot = buttonAt(e.getX(), e.getY());
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) hot = 0;
            invalidate();
        }
        return gd.onTouchEvent(e) || super.onTouchEvent(e);
    }
}
