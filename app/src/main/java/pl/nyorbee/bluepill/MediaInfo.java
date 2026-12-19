package pl.nyorbee.bluepill;

import android.graphics.Bitmap;
import android.os.SystemClock;

/** To, co gra w tej chwili (z MediaSession albo z trybu demo). */
public class MediaInfo {
    public String pkg = "";
    public String title = "";
    public String sub = "";
    public Bitmap cover;
    public long durationMs;      // 0 = nieznana
    public long basePosMs;       // pozycja w chwili baseTime
    public long baseTime;        // SystemClock.elapsedRealtime()
    public float speed = 1f;
    public boolean playing;

    public long position() {
        long p = basePosMs;
        if (playing) p += (long) ((SystemClock.elapsedRealtime() - baseTime) * speed);
        if (p < 0) p = 0;
        if (durationMs > 0 && p > durationMs) p = durationMs;
        return p;
    }

    /** Ile naprawdę zostało słuchania przy obecnej prędkości (np. 1.5x skraca czas). */
    public long remainingMs() {
        if (durationMs <= 0) return 0;
        float sp = speed > 0 ? speed : 1f;
        return (long) (Math.max(0, durationMs - position()) / sp);
    }

    /** Ten sam utwór/odcinek? */
    public boolean sameTrack(MediaInfo o) {
        return o != null && pkg.equals(o.pkg) && title.equals(o.title) && sub.equals(o.sub);
    }
}
