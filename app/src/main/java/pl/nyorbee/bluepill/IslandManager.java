package pl.nyorbee.bluepill;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.ActivityOptions;
import android.app.KeyguardManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.media.session.MediaController;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;

/**
 * Pilnuje okna wyspy: kiedy ją pokazać, zwinąć, rozwinąć, schować,
 * przekazuje gesty do odtwarzacza i obsługuje tryb demo.
 */
public class IslandManager {

    public static final int R_AUTO = 0, R_GONE = 1;
    public static final int HIDDEN = 0, COLLAPSED = 1, EXPANDED = 2;
    public static final int BTN_BACK = 1, BTN_PLAY = 2, BTN_FWD = 3, BTN_PREV = 4, BTN_NEXT = 5;
    // akcje dla przesunięć palcem po zwiniętej wyspie
    public static final int ACT_NONE = 0, ACT_BACK = 1, ACT_FWD = 2, ACT_PREV = 3, ACT_NEXT = 4,
            ACT_PLAY = 5, ACT_OPEN = 6, ACT_HIDE = 7, ACT_EXPAND = 8, ACT_COLLAPSE = 9, ACT_TOGGLE = 10;

    @SuppressLint("StaticFieldLeak")
    private static IslandManager inst;

    public static synchronized IslandManager get(Context c) {
        if (inst == null) inst = new IslandManager(c.getApplicationContext());
        return inst;
    }

    private final Context ctx;
    private final WindowManager wm;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final IslandView view;
    private WindowManager.LayoutParams lp;
    private boolean added;
    private int mode = HIDDEN;
    private boolean tucked;          // schowana po czasie, choć gra
    private boolean locked;
    private MediaInfo real;
    private MediaInfo demoInfo;
    private boolean demo;
    private MediaController ctrl;
    private ValueAnimator anim;
    private android.content.Context host;      // IslandAccess, gdy włączona
    private WindowManager addedWm;             // WindowManager, do którego dodano okno
    private boolean landscape;                 // telefon w poziomie (i włączone chowanie)

    private IslandManager(Context c) {
        ctx = c;
        wm = c.getSystemService(WindowManager.class);
        view = new IslandView(c, this);
        view.relayout = this::relayoutCollapsed;
        KeyguardManager km = c.getSystemService(KeyguardManager.class);
        locked = km != null && km.isKeyguardLocked();
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_SCREEN_ON);
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String a = intent.getAction();
                if (Intent.ACTION_SCREEN_OFF.equals(a)) {
                    locked = true;
                    detach();
                } else if (Intent.ACTION_USER_PRESENT.equals(a)
                        || (Intent.ACTION_SCREEN_ON.equals(a) && !km.isKeyguardLocked())) {
                    locked = false;
                    if (mode != HIDDEN) attach(mode, false);
                }
            }
        };
        if (Build.VERSION.SDK_INT >= 33) c.registerReceiver(r, f, Context.RECEIVER_EXPORTED);
        else c.registerReceiver(r, f);

        // obrót ekranu: w poziomie wyspa się chowa (opcja), po powrocie do pionu wraca
        android.hardware.display.DisplayManager dm = c.getSystemService(android.hardware.display.DisplayManager.class);
        landscape = isLandscape();
        dm.registerDisplayListener(new android.hardware.display.DisplayManager.DisplayListener() {
            @Override
            public void onDisplayAdded(int displayId) {
            }

            @Override
            public void onDisplayRemoved(int displayId) {
            }

            @Override
            public void onDisplayChanged(int displayId) {
                checkRotation();
            }
        }, h);
    }

    private boolean isLandscape() {
        try {
            int r = wm.getDefaultDisplay().getRotation();
            return r == android.view.Surface.ROTATION_90 || r == android.view.Surface.ROTATION_270;
        } catch (Exception e) {
            return false;
        }
    }

    private void checkRotation() {
        boolean l = isLandscape();
        if (l == landscape) return;
        landscape = l;
        if (landscape && Cfg.b(ctx, Cfg.HIDE_LAND)) detach();
        else if (mode != HIDDEN) attach(mode, false);
    }

    // ===================== dane z odtwarzacza =====================

    public void onMedia(MediaInfo info, int reason, MediaController c) {
        ctrl = c;
        MediaInfo prev = real;
        real = (reason == R_GONE) ? null : info;
        if (demo) return;
        updateActive();
        apply(prev, real);
    }

    private void apply(MediaInfo prev, MediaInfo info) {
        if (info == null) {
            cancelTimers();
            tucked = false;
            hide();
            return;
        }
        boolean newTrack = !info.sameTrack(prev);
        boolean playChanged = prev != null && prev.playing != info.playing;
        view.setInfo(info);
        if (info.playing) {
            h.removeCallbacks(pauseHide);
            if (mode == HIDDEN) {
                if (!tucked || newTrack || playChanged) {
                    tucked = false;
                    show(COLLAPSED);
                }
            }
            if (mode == COLLAPSED) scheduleTuck(false);
        } else {
            h.removeCallbacks(tuck);
            if (mode == HIDDEN) {
                if (playChanged || (newTrack && prev != null)) {
                    tucked = false;
                    show(COLLAPSED);
                }
            }
            if (mode == COLLAPSED) schedulePauseHide(false);
        }
    }

    // ===================== zegary =====================

    private final Runnable expTimer = () -> {
        if (mode == EXPANDED && !demo) collapse();
    };

    private final Runnable tuck = () -> {
        MediaInfo m = cur();
        if (mode == COLLAPSED && m != null && m.playing && !demo) {
            tucked = true;
            hide();
        }
    };

    private final Runnable pauseHide = () -> {
        MediaInfo m = cur();
        if (mode == COLLAPSED && (m == null || !m.playing) && !demo) hide();
    };

    private void cancelTimers() {
        h.removeCallbacks(expTimer);
        h.removeCallbacks(tuck);
        h.removeCallbacks(pauseHide);
    }

    private void scheduleTuck(boolean restart) {
        if (demo) return;
        if (Cfg.b(ctx, Cfg.NEVER_HIDE)) return;
        int s = Cfg.i(ctx, Cfg.COL_TIMEOUT);
        if (s <= 0) return;
        if (!restart && h.hasCallbacks(tuck)) return;
        h.removeCallbacks(tuck);
        h.postDelayed(tuck, s * 1000L);
    }

    private void schedulePauseHide(boolean restart) {
        if (demo) return;
        int s = Cfg.i(ctx, Cfg.PAUSE_HIDE);
        if (s <= 0) {                         // 0 = "nigdy" (jak przy rozwiniętej): pauza nie chowa wyspy
            h.removeCallbacks(pauseHide);
            return;
        }
        if (!restart && h.hasCallbacks(pauseHide)) return;
        h.removeCallbacks(pauseHide);
        h.postDelayed(pauseHide, s * 1000L);
    }

    private void restartExpTimer() {
        h.removeCallbacks(expTimer);
        if (demo) return;
        int s = Cfg.i(ctx, Cfg.EXP_TIMEOUT);
        if (s > 0) h.postDelayed(expTimer, s * 1000L);
    }

    MediaInfo cur() {
        return demo ? demoInfo : real;
    }

    // ===================== gesty z widoku =====================

    /** Dotknięcie poza rozwiniętą wyspą zawsze ją zwija. */
    void onTapExpandedOutside() {
        collapse();
    }

    void onButton(int id) {
        onButton(id, true);
    }

    void onButton(int id, boolean buzz) {
        if (buzz) haptic();
        restartExpTimer();
        MediaInfo m = cur();
        if (m == null) return;
        if (id == BTN_PLAY) {
            if (demo) {
                demoInfo.basePosMs = demoInfo.position();
                demoInfo.baseTime = SystemClock.elapsedRealtime();
                demoInfo.playing = !demoInfo.playing;
                view.setInfo(demoInfo);
            } else if (ctrl != null) {
                if (m.playing) ctrl.getTransportControls().pause();
                else ctrl.getTransportControls().play();
            }
        } else if (id == BTN_PREV || id == BTN_NEXT) {
            if (demo) seekTo(id == BTN_PREV ? 0 : m.durationMs);   // w demo tylko pokazuje skok
            else if (ctrl != null) {
                if (id == BTN_PREV) ctrl.getTransportControls().skipToPrevious();
                else ctrl.getTransportControls().skipToNext();
            }
        } else {
            long d = (id == BTN_BACK ? -Cfg.i(ctx, Cfg.REW_BACK) : Cfg.i(ctx, Cfg.REW_FWD)) * 1000L;
            seekTo(m.position() + d);
        }
    }

    void seekTo(long pos) {
        MediaInfo m = cur();
        if (m == null) return;
        if (pos < 0) pos = 0;
        if (m.durationMs > 0 && pos > m.durationMs) pos = m.durationMs;
        if (demo) {
            demoInfo.basePosMs = pos;
            demoInfo.baseTime = SystemClock.elapsedRealtime();
            view.invalidate();
        } else if (ctrl != null) {
            ctrl.getTransportControls().seekTo(pos);
            // od razu pokaż nową pozycję, zanim odtwarzacz potwierdzi
            m.basePosMs = pos;
            m.baseTime = SystemClock.elapsedRealtime();
            view.invalidate();
        }
        restartExpTimer();
    }

    /** Krótka wibracja przy przycisku lub geście (opcja). */
    void haptic() {
        if (!Cfg.b(ctx, Cfg.HAPTIC)) return;
        try {
            android.os.Vibrator v;
            if (Build.VERSION.SDK_INT >= 31) {
                v = ctx.getSystemService(android.os.VibratorManager.class).getDefaultVibrator();
            } else {
                v = ctx.getSystemService(android.os.Vibrator.class);
            }
            if (v != null && v.hasVibrator()) {
                v.vibrate(android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_CLICK));
            }
        } catch (Exception ignored) {
        }
    }

    /** Przesunięcie palcem po zwiniętej wyspie: left = w lewo. */
    /** Przesunięcie palcem po zwiniętej wyspie: left = w lewo. */
    void onSwipe(boolean left) {
        doAction(Cfg.i(ctx, left ? Cfg.SWIPE_L : Cfg.SWIPE_R), true);
    }

    /** Stuknięcie (poza przyciskami), podwójne stuknięcie albo przytrzymanie, wg ustawień. */
    void onGesture(String key) {
        doAction(Cfg.i(ctx, key), !key.equals(Cfg.TAP_C) && !key.equals(Cfg.TAP_E));
    }

    /** Wykonuje akcję gestu. buzz: wibracja (przy zwykłym stuknięciu niepotrzebna). */
    void doAction(int act, boolean buzz) {
        if (act == ACT_NONE) return;
        // opcja: przypadkowy gest nie schowa wyspy, gdy coś gra
        if (act == ACT_HIDE && Cfg.b(ctx, Cfg.HIDE_PAUSED_ONLY)) {
            MediaInfo cm = cur();
            if (cm != null && cm.playing) return;
        }
        if (buzz && act != ACT_PLAY) haptic();   // play/pauza wibruje w onButton
        boolean wasExpanded = mode == EXPANDED;
        MediaInfo m = cur();
        switch (act) {
            case ACT_BACK:
                if (m != null) seekTo(m.position() - Cfg.i(ctx, Cfg.REW_BACK) * 1000L);
                break;
            case ACT_FWD:
                if (m != null) seekTo(m.position() + Cfg.i(ctx, Cfg.REW_FWD) * 1000L);
                break;
            case ACT_PREV:
                if (!demo && ctrl != null) ctrl.getTransportControls().skipToPrevious();
                break;
            case ACT_NEXT:
                if (!demo && ctrl != null) ctrl.getTransportControls().skipToNext();
                break;
            case ACT_PLAY:
                onButton(BTN_PLAY, buzz);
                break;
            case ACT_OPEN:
                if (!demo) openApp();
                if (wasExpanded) collapse();
                break;
            case ACT_HIDE:
                if (!demo) {
                    cancelTimers();
                    tucked = true;
                    hide();
                }
                break;
            case ACT_EXPAND:
                if (mode == COLLAPSED) expand();
                break;
            case ACT_COLLAPSE:
                if (mode == EXPANDED) collapse();
                break;
            case ACT_TOGGLE:
                if (mode == EXPANDED) collapse();
                else if (mode == COLLAPSED) expand();
                break;
        }
        // akcja z gestu na zwiniętej nie zostawia zegara rozwiniętej wyspy
        if (mode == COLLAPSED) h.removeCallbacks(expTimer);
    }

    private void openApp() {
        MediaInfo m = real;
        try {
            PendingIntent pi = ctrl != null ? ctrl.getSessionActivity() : null;
            if (pi != null) {
                ActivityOptions o = ActivityOptions.makeBasic();
                if (Build.VERSION.SDK_INT >= 34) {
                    o.setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                }
                pi.send(ctx, 0, null, null, null, null, o.toBundle());
                return;
            }
        } catch (Exception ignored) {
        }
        if (m == null) return;
        Intent i = ctx.getPackageManager().getLaunchIntentForPackage(m.pkg);
        if (i != null) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                ctx.startActivity(i);
            } catch (Exception ignored) {
            }
        }
    }

    // ===================== zmiana stanu =====================

    private void expand() {
        h.removeCallbacks(tuck);
        h.removeCallbacks(pauseHide);
        setMode(EXPANDED);
        restartExpTimer();
    }

    private void collapse() {
        h.removeCallbacks(expTimer);
        setMode(COLLAPSED);
        MediaInfo m = cur();
        if (m != null && m.playing) scheduleTuck(true);
        else schedulePauseHide(true);
    }

    boolean isVisible() {
        return mode != HIDDEN;
    }

    private void show(int m) {
        setMode(m);
    }

    private void hide() {
        setMode(HIDDEN);
    }

    private void setMode(int m) {
        int old = mode;
        mode = m;
        view.setMode(m == EXPANDED ? EXPANDED : COLLAPSED);
        if (m == HIDDEN) {
            if (added) animateOut();
            return;
        }
        attach(m, old == HIDDEN);
    }

    private int[] sizeFor(int m) {
        if (m == EXPANDED) {
            int w = Math.max((int) Cfg.dp(ctx, Cfg.i(ctx, Cfg.EW)), view.minExpandedWidth());
            // rozwinięta zawsze na środku ekranu, nawet gdy aparat jest z boku
            return new int[]{w, view.expandedHeight(), -posX()};
        }
        // zwinięta: układ liczy IslandView (symetrycznie albo jednostronnie przy aparacie z boku)
        int h = (int) Cfg.dp(ctx, Cfg.i(ctx, Cfg.CH));
        IslandView.CLayout L = view.collapsedLayout(h, (int) Cfg.dp(ctx, Cfg.i(ctx, Cfg.CW)));
        // przesunięcie środka okna tak, żeby aparat wypadł dokładnie w L.camX
        return new int[]{L.width, h, L.width / 2 - L.camX};
    }

    /** Usługa ułatwień dostępu podpięta/odpięta: przenieś okno nad pasek stanu albo z powrotem. */
    public void setHost(android.content.Context svc) {
        h.post(() -> {
            boolean was = added;
            detach();
            host = svc;
            if (was && mode != HIDDEN) attach(mode, false);
        });
    }

    private WindowManager curWm() {
        return host != null ? host.getSystemService(WindowManager.class) : wm;
    }

    private boolean canShow() {
        if (locked) return false;
        if (landscape && Cfg.b(ctx, Cfg.HIDE_LAND)) return false;
        if (host != null) return true;
        try {
            return Settings.canDrawOverlays(ctx);
        } catch (Exception e) {
            return false;
        }
    }

    private void attach(int m, boolean fromHidden) {
        if (!canShow()) return;
        int[] target = sizeFor(m);
        if (!added) {
            lp = new WindowManager.LayoutParams(
                    target[0], target[1],
                    host != null ? WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                            : WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                            | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            lp.setTitle(ctx.getString(R.string.app_name));
            placeLp(target[2]);
            if (fromHidden) {
                lp.width = Math.max(1, target[0] / 3);
                view.setAlpha(0f);
            }
            try {
                addedWm = curWm();
                addedWm.addView(view, lp);
                added = true;
            } catch (Exception e) {
                added = false;
                return;
            }
        }
        if (anim != null) anim.cancel();
        lp.y = posY();
        animateTo(target[0], target[1], posX() + target[2], view.getAlpha(), 1f, null);
    }

    /** Wyspa jest nad paskiem stanu (przez ułatwienia dostępu), czyli może otaczać aparat. */
    boolean overStatusBar() {
        return host != null;
    }

    /**
     * Bez ułatwień dostępu okno zwykłej nakładki leży pod paskiem stanu i stuknięcie w nie
     * ściągałoby zasłonę powiadomień, więc wyspa schodzi tuż pod pasek stanu.
     */
    private int posY() {
        int y = (int) Cfg.dp(ctx, Cfg.i(ctx, Cfg.POSY));
        if (host != null) return y;
        int sb = 0;
        int id = ctx.getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (id > 0) sb = ctx.getResources().getDimensionPixelSize(id);
        return Math.max(y, sb + (int) Cfg.dp(ctx, 4));
    }

    private int posX() {
        return (int) Cfg.dp(ctx, Cfg.i(ctx, Cfg.POSX));
    }

    /** shift: przesunięcie środka okna względem aparatu (wyspa szersza tylko z prawej). */
    private void placeLp(int shift) {
        lp.x = posX() + shift;
        lp.y = posY();
    }

    private void animateOut() {
        if (anim != null) anim.cancel();
        animateTo(Math.max(1, lp.width / 3), lp.height, lp.x, view.getAlpha(), 0f, () -> detach());
    }

    private void animateTo(int w1, int h1, int x1, float a0, float a1, Runnable end) {
        final int w0 = lp.width, h0 = lp.height, x0 = lp.x;
        final float alphaFrom = (a1 > 0 && view.getAlpha() == 0f) ? 0f : a0;
        view.setMorphing(true);
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(200);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(va -> {
            if (!added) return;
            float t = (float) va.getAnimatedValue();
            lp.width = Math.round(w0 + (w1 - w0) * t);
            lp.height = Math.round(h0 + (h1 - h0) * t);
            lp.x = Math.round(x0 + (x1 - x0) * t);
            view.setAlpha(alphaFrom + (a1 - alphaFrom) * t);
            try {
                addedWm.updateViewLayout(view, lp);
            } catch (Exception ignored) {
            }
        });
        anim.addListener(new AnimatorListenerAdapter() {
            boolean cancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                view.setMorphing(false);
                if (!cancelled && end != null) end.run();
            }
        });
        anim.start();
    }

    private void detach() {
        if (anim != null) anim.cancel();
        if (added) {
            try {
                addedWm.removeViewImmediate(view);
            } catch (Exception ignored) {
            }
        }
        added = false;
    }

    /** Zmieniła się szerokość czasu na zwiniętej: dopasuj okno bez przeładowania ustawień. */
    private void relayoutCollapsed() {
        if (!added || mode != COLLAPSED || lp == null) return;
        int[] sz = sizeFor(mode);
        if (sz[0] == lp.width) return;
        if (anim != null && anim.isRunning()) return;
        lp.width = sz[0];
        placeLp(sz[2]);
        try {
            addedWm.updateViewLayout(view, lp);
        } catch (Exception ignored) {
        }
    }

    /** Ustawienia się zmieniły: przerysuj i przestaw okno od razu. */
    public void applyConfig() {
        h.post(() -> {
            view.reloadCfg();
            // zmienione czasy chowania / "nie znika" działają od razu, a nie dopiero po następnym zdarzeniu
            if (mode == COLLAPSED && !demo) {
                h.removeCallbacks(tuck);
                h.removeCallbacks(pauseHide);
                MediaInfo m = cur();
                if (m != null && m.playing) scheduleTuck(true);
                else schedulePauseHide(true);
            }
            // przełączone chowanie w poziomie, gdy telefon leży poziomo
            if (landscape) {
                if (Cfg.b(ctx, Cfg.HIDE_LAND)) detach();
                else if (!added && mode != HIDDEN) attach(mode, false);
            }
            if (added && mode != HIDDEN) {
                if (anim != null) anim.cancel();
                int[] s = sizeFor(mode);
                lp.width = s[0];
                lp.height = s[1];
                placeLp(s[2]);
                view.setAlpha(1f);
                try {
                    addedWm.updateViewLayout(view, lp);
                } catch (Exception ignored) {
                }
            }
        });
    }

    // ===================== tryb demo =====================

    private String demoProfile;

    /** Demo na ekranie profilu pokazuje wyspę z ustawieniami tego profilu. */
    public void setDemoProfile(String pkg) {
        h.post(() -> {
            demoProfile = pkg;
            updateActive();
        });
    }

    /** Profil obowiązuje dla odtwarzacza, który teraz gra (w demo: dla edytowanego profilu). */
    private void updateActive() {
        String a = demo ? demoProfile : (real != null ? real.pkg : null);
        if (a != null && a.isEmpty()) a = null;
        if (!java.util.Objects.equals(a, Cfg.active)) {
            Cfg.active = a;
            applyConfig();
        }
    }

    public boolean isDemo() {
        return demo;
    }

    public void setDemo(boolean on, boolean expanded) {
        h.post(() -> {
            if (on) {
                if (!demo) {
                    demo = true;
                    cancelTimers();
                    demoInfo = makeDemo();
                }
                updateActive();
                view.setInfo(demoInfo);
                setMode(expanded ? EXPANDED : COLLAPSED);
            } else if (demo) {
                demo = false;
                updateActive();
                detach();
                mode = HIDDEN;
                tucked = false;
                if (real != null) {
                    view.setInfo(real);
                    if (real.playing) show(COLLAPSED);
                }
            }
        });
    }

    public int demoMode() {
        return demo ? mode : HIDDEN;
    }

    private MediaInfo makeDemo() {
        MediaInfo m = new MediaInfo();
        m.pkg = ctx.getPackageName();
        m.title = ctx.getString(R.string.demo_title);
        m.sub = ctx.getString(R.string.demo_sub);
        m.durationMs = (35 * 60 + 45) * 1000L;
        m.basePosMs = (12 * 60 + 30) * 1000L;
        m.baseTime = SystemClock.elapsedRealtime();
        m.playing = true;
        Bitmap b = null;
        try (java.io.InputStream in = ctx.getAssets().open(ctx.getString(R.string.demo_cover))) {
            b = android.graphics.BitmapFactory.decodeStream(in);
        } catch (Exception ignored) {
        }
        if (b == null) {
            b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            Paint p = new Paint();
            p.setShader(new LinearGradient(0, 0, 256, 256, 0xFFE65A3C, 0xFF6E96D2, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, 256, 256, p);
        }
        m.cover = b;
        return m;
    }
}
