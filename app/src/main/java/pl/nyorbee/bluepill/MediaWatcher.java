package pl.nyorbee.bluepill;

import android.content.ComponentName;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Usługa nasłuchu powiadomień. Nie czyta treści powiadomień,
 * potrzebna jest tylko po to, żeby system dał dostęp do MediaSession
 * (co gra, okładka, pozycja, sterowanie).
 */
public class MediaWatcher extends NotificationListenerService {

    public static volatile boolean connected;
    private static MediaWatcher instance;

    private final Handler h = new Handler(Looper.getMainLooper());
    private MediaSessionManager msm;
    private final Map<MediaController, MediaController.Callback> cbs = new HashMap<>();
    private MediaController current;

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsListener =
            controllers -> h.post(() -> setControllers(controllers));

    @Override
    public void onListenerConnected() {
        connected = true;
        instance = this;
        IslandManager.get(this);
        msm = getSystemService(MediaSessionManager.class);
        ComponentName cn = new ComponentName(this, MediaWatcher.class);
        try {
            msm.addOnActiveSessionsChangedListener(sessionsListener, cn, h);
            setControllers(msm.getActiveSessions(cn));
        } catch (SecurityException e) {
            // brak dostępu do powiadomień
        }
    }

    @Override
    public void onListenerDisconnected() {
        connected = false;
        instance = null;
        try {
            if (msm != null) msm.removeOnActiveSessionsChangedListener(sessionsListener);
        } catch (Exception ignored) {
        }
        clearCallbacks();
        current = null;
        IslandManager.get(this).onMedia(null, IslandManager.R_GONE, null);
        // HyperOS lubi rozłączać, prosimy system o ponowne podpięcie
        requestRebind(new ComponentName(this, MediaWatcher.class));
    }

    /** Wywoływane z ustawień, gdy zmieni się lista aplikacji. */
    public static void refresh() {
        MediaWatcher w = instance;
        if (w == null || w.msm == null) return;
        w.h.post(() -> {
            try {
                w.setControllers(w.msm.getActiveSessions(new ComponentName(w, MediaWatcher.class)));
            } catch (Exception ignored) {
            }
        });
    }

    private void clearCallbacks() {
        for (Map.Entry<MediaController, MediaController.Callback> e : cbs.entrySet()) {
            try {
                e.getKey().unregisterCallback(e.getValue());
            } catch (Exception ignored) {
            }
        }
        cbs.clear();
    }

    private void setControllers(List<MediaController> list) {
        clearCallbacks();
        List<MediaController> allowed = new ArrayList<>();
        if (list != null) {
            for (MediaController mc : list) {
                Cfg.markSeen(this, mc.getPackageName());
                if (!Cfg.appAllowed(this, mc.getPackageName())) continue;
                allowed.add(mc);
                MediaController.Callback cb = new MediaController.Callback() {
                    @Override
                    public void onPlaybackStateChanged(PlaybackState state) {
                        pick(allowed);
                    }

                    @Override
                    public void onMetadataChanged(MediaMetadata metadata) {
                        pick(allowed);
                    }

                    @Override
                    public void onSessionDestroyed() {
                        refresh();
                    }
                };
                mc.registerCallback(cb, h);
                cbs.put(mc, cb);
            }
        }
        pick(allowed);
    }

    private static boolean isPlaying(MediaController mc) {
        PlaybackState s = mc.getPlaybackState();
        if (s == null) return false;
        int st = s.getState();
        return st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
                || st == PlaybackState.STATE_FAST_FORWARDING || st == PlaybackState.STATE_REWINDING;
    }

    /** Wybiera sesję do pokazania: grającą, a jak nic nie gra, ostatnią pokazywaną. */
    private void pick(List<MediaController> list) {
        MediaController chosen = null;
        for (MediaController mc : list) {
            if (isPlaying(mc)) { chosen = mc; break; }
        }
        if (chosen == null && current != null) {
            for (MediaController mc : list) {
                if (mc.getSessionToken().equals(current.getSessionToken())) { chosen = mc; break; }
            }
        }
        current = chosen;
        IslandManager im = IslandManager.get(this);
        if (chosen == null || chosen.getMetadata() == null) {
            im.onMedia(null, IslandManager.R_GONE, null);
            return;
        }
        PlaybackState st = chosen.getPlaybackState();
        if (st != null && (st.getState() == PlaybackState.STATE_STOPPED
                || st.getState() == PlaybackState.STATE_NONE
                || st.getState() == PlaybackState.STATE_ERROR)) {
            im.onMedia(null, IslandManager.R_GONE, null);
            return;
        }
        im.onMedia(build(chosen), IslandManager.R_AUTO, chosen);
    }

    private MediaInfo build(MediaController mc) {
        MediaInfo m = new MediaInfo();
        m.pkg = mc.getPackageName();
        MediaMetadata md = mc.getMetadata();
        String title = md.getString(MediaMetadata.METADATA_KEY_TITLE);
        if (title == null) title = md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        m.title = title != null ? title : "";
        String sub = md.getString(MediaMetadata.METADATA_KEY_ARTIST);
        if (sub == null || sub.isEmpty()) sub = md.getString(MediaMetadata.METADATA_KEY_ALBUM);
        if (sub == null || sub.isEmpty()) sub = md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
        String app = appLabel(m.pkg);
        m.sub = (sub != null && !sub.isEmpty()) ? sub + " · " + app : app;
        Bitmap b = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (b == null) b = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (b == null) b = md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        m.cover = b;
        m.durationMs = Math.max(0, md.getLong(MediaMetadata.METADATA_KEY_DURATION));
        PlaybackState st = mc.getPlaybackState();
        m.playing = isPlaying(mc);
        if (st != null) {
            m.basePosMs = st.getPosition();
            m.baseTime = st.getLastPositionUpdateTime() > 0 ? st.getLastPositionUpdateTime() : SystemClock.elapsedRealtime();
            // przy pauzie część odtwarzaczy podaje prędkość 0, wtedy bierzemy ostatnią znaną
            float sp = st.getPlaybackSpeed();
            if (sp > 0) lastSpeed.put(m.pkg, sp);
            Float last = lastSpeed.get(m.pkg);
            m.speed = sp > 0 ? sp : (last != null ? last : 1f);
        } else {
            m.baseTime = SystemClock.elapsedRealtime();
        }
        return m;
    }

    private final Map<String, String> labels = new HashMap<>();
    private final Map<String, Float> lastSpeed = new HashMap<>();

    private String appLabel(String pkg) {
        String l = labels.get(pkg);
        if (l != null) return l;
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            l = pm.getApplicationLabel(ai).toString();
        } catch (Exception e) {
            l = pkg;
        }
        labels.put(pkg, l);
        return l;
    }
}
