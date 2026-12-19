package pl.nyorbee.bluepill;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

/**
 * Eksport i import ustawień do pliku JSON: ustawienia główne, lista aplikacji i profile.
 * Stan kreatora uprawnień nie jest zapisywany (na innym telefonie i tak trzeba je nadać).
 */
final class Backup {
    private Backup() {}

    static final int FORMAT = 1;

    static JSONObject build(Context c, String version) throws Exception {
        JSONObject o = new JSONObject();
        o.put("app", c.getString(R.string.app_name));
        o.put("format", FORMAT);
        o.put("version", version);
        JSONObject st = new JSONObject();
        for (String k : Cfg.INT_KEYS) st.put(k, Cfg.gi(c, k));
        for (String k : Cfg.BOOL_KEYS) st.put(k, Cfg.gb(c, k));
        for (String k : Cfg.STR_KEYS) st.put(k, Cfg.gs(c, k));
        st.remove(Cfg.SHOW_ALL);
        o.put("settings", st);
        o.put("apps", new JSONArray(Cfg.set(c, Cfg.APPS)));
        JSONObject pr = new JSONObject();
        Set<String> on = Cfg.set(c, Cfg.PROFILES);
        Set<String> pkgs = new HashSet<>(on);
        for (String key : Cfg.p(c).getAll().keySet()) {
            if (!key.startsWith("p:")) continue;
            int i = key.lastIndexOf(':');
            if (i > 2) pkgs.add(key.substring(2, i));
        }
        for (String pkg : pkgs) {
            JSONObject vals = new JSONObject();
            for (String k : Cfg.profileOwn(c, pkg)) {
                if (Cfg.isBool(k)) vals.put(k, Cfg.bFor(c, pkg, k, false));
                else if (Cfg.isStr(k)) vals.put(k, Cfg.sFor(c, pkg, k, false));
                else vals.put(k, Cfg.iFor(c, pkg, k, false));
            }
            if (vals.length() == 0 && !on.contains(pkg)) continue;
            JSONObject p = new JSONObject();
            p.put("enabled", on.contains(pkg));
            p.put("values", vals);
            pr.put(pkg, p);
        }
        o.put("profiles", pr);
        return o;
    }

    /** Podsumowanie do okienka potwierdzenia albo null, gdy to nie jest plik ustawień tej aplikacji. */
    static JSONObject summary(Context c, JSONObject o) {
        if (!c.getString(R.string.app_name).equals(o.optString("app")) || o.optInt("format", 0) < 1) return null;
        JSONObject st = o.optJSONObject("settings");
        if (st == null) return null;
        try {
            JSONObject s = new JSONObject();
            s.put("version", o.optString("version", "?"));
            s.put("settings", st.length());
            JSONArray apps = o.optJSONArray("apps");
            s.put("apps", apps != null ? apps.length() : 0);
            JSONObject pr = o.optJSONObject("profiles");
            s.put("profiles", pr != null ? pr.length() : 0);
            return s;
        } catch (Exception e) {
            return null;
        }
    }

    /** Zastępuje obecne ustawienia ustawieniami z pliku. Nieznane klucze i złe typy są pomijane. */
    static boolean apply(Context c, JSONObject o) {
        if (summary(c, o) == null) return false;
        SharedPreferences sp = Cfg.p(c);
        SharedPreferences.Editor e = sp.edit();
        // stare profile i ustawienia znikają, zostaje stan kreatora i wykryte odtwarzacze
        for (String key : sp.getAll().keySet()) if (key.startsWith("p:")) e.remove(key);
        for (String k : Cfg.INT_KEYS) e.remove(k);
        for (String k : Cfg.BOOL_KEYS) e.remove(k);
        for (String k : Cfg.STR_KEYS) e.remove(k);
        JSONObject st = o.optJSONObject("settings");
        put(e, st, null);
        Set<String> apps = new HashSet<>();
        JSONArray a = o.optJSONArray("apps");
        if (a != null) for (int i = 0; i < a.length(); i++) apps.add(a.optString(i));
        apps.remove("");
        e.putStringSet(Cfg.APPS, apps);
        Set<String> on = new HashSet<>();
        JSONObject pr = o.optJSONObject("profiles");
        if (pr != null) {
            for (Iterator<String> it = pr.keys(); it.hasNext(); ) {
                String pkg = it.next();
                JSONObject p = pr.optJSONObject(pkg);
                if (p == null || pkg.isEmpty() || pkg.contains(":")) continue;
                if (p.optBoolean("enabled")) on.add(pkg);
                put(e, p.optJSONObject("values"), pkg);
            }
        }
        e.putStringSet(Cfg.PROFILES, on);
        e.putBoolean(Cfg.INIT, true);
        return e.commit();
    }

    private static void put(SharedPreferences.Editor e, JSONObject vals, String pkg) {
        if (vals == null) return;
        for (Iterator<String> it = vals.keys(); it.hasNext(); ) {
            String k = it.next();
            if (pkg != null && !Cfg.PROFILED_SET.contains(k)) continue;
            String pref = pkg == null ? k : Cfg.pkey(pkg, k);
            Object v = vals.opt(k);
            if (Cfg.isBool(k)) {
                if (v instanceof Boolean) e.putBoolean(pref, (Boolean) v);
            } else if (Cfg.isStr(k)) {
                if (v instanceof String) e.putString(pref, (String) v);
            } else if (known(k) && v instanceof Number) {
                e.putInt(pref, ((Number) v).intValue());
            }
        }
    }

    private static boolean known(String k) {
        for (String x : Cfg.INT_KEYS) if (x.equals(k)) return true;
        return false;
    }
}
