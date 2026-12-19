package pl.nyorbee.bluepill;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Kroki kreatora pierwszego uruchomienia. Część da się sprawdzić automatycznie,
 * a ustawień typowych dla HyperOS (autostart, okna w tle, oszczędzanie baterii
 * HyperOS, kłódka) system nie zdradza, więc potwierdza je użytkownik.
 */
public final class Perms {
    private Perms() {}

    /** Producent telefonu: od niego zależą dodatkowe kroki kreatora. */
    public static String vendor() {
        String m = (android.os.Build.MANUFACTURER + " " + android.os.Build.BRAND).toLowerCase(java.util.Locale.ROOT);
        if (m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")) return "xiaomi";
        if (m.contains("samsung")) return "samsung";
        return "other";
    }

    public static String[] ids() {
        switch (vendor()) {
            case "xiaomi":
                return new String[]{"notif", "access", "overlay", "battery", "hyperbat", "autostart", "popup", "lock"};
            case "samsung":
                return new String[]{"notif", "access", "overlay", "battery", "samsleep", "lock"};
            default:
                return new String[]{"notif", "access", "overlay", "battery", "vendor"};
        }
    }

    public static boolean notifGranted(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        return nm.isNotificationListenerAccessGranted(new ComponentName(c, MediaWatcher.class));
    }

    public static boolean accessGranted(Context c) {
        String on = Settings.Secure.getString(c.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (on == null) return false;
        ComponentName cn = new ComponentName(c, IslandAccess.class);
        for (String s : on.split(":")) {
            ComponentName x = ComponentName.unflattenFromString(s);
            if (cn.equals(x)) return true;
        }
        return false;
    }

    public static boolean overlayGranted(Context c) {
        return Settings.canDrawOverlays(c);
    }

    public static boolean batteryGranted(Context c) {
        PowerManager pm = c.getSystemService(PowerManager.class);
        return pm.isIgnoringBatteryOptimizations(c.getPackageName());
    }

    static boolean isAuto(String id) {
        return id.equals("notif") || id.equals("access") || id.equals("overlay") || id.equals("battery");
    }

    public static boolean done(Context c, String id) {
        switch (id) {
            case "notif": return notifGranted(c);
            case "access": return accessGranted(c);
            case "overlay": return overlayGranted(c);
            case "battery":
                // na części telefonów (np. Motorola) ustawienia nie da się znaleźć; wtedy można krok pominąć
                return batteryGranted(c) || Cfg.p(c).getBoolean("done_battery", false);
        }
        return Cfg.p(c).getBoolean("done_" + id, false);
    }

    public static void markDone(Context c, String id, boolean v) {
        Cfg.p(c).edit().putBoolean("done_" + id, v).apply();
    }

    public static boolean requiredOk(Context c) {
        // ułatwienia dostępu są zalecane (wyspa nad paskiem stanu, wokół aparatu); bez nich
        // wystarczy wyświetlanie nad innymi aplikacjami i wyspa wisi tuż pod paskiem stanu
        return notifGranted(c) && (accessGranted(c) || overlayGranted(c));
    }

    public static JSONObject status(Context c) {
        JSONObject o = new JSONObject();
        try {
            JSONArray a = new JSONArray();
            int n = 0;
            String[] ids = ids();
            for (String id : ids) {
                boolean d = done(c, id);
                if (d) n++;
                JSONObject s = new JSONObject();
                s.put("id", id);
                s.put("done", d);
                s.put("auto", isAuto(id));
                if (id.equals("battery")) s.put("skip", !batteryGranted(c) && d);
                a.put(s);
            }
            o.put("steps", a);
            o.put("done", n);
            o.put("total", ids.length);
            o.put("vendor", vendor());
            o.put("brand", android.os.Build.MANUFACTURER);
            o.put("required", requiredOk(c));
            o.put("service", MediaWatcher.connected);
            o.put("accessOn", IslandAccess.connected);
            o.put("setupDone", Cfg.b(c, Cfg.SETUP_DONE));
        } catch (Exception ignored) {
        }
        return o;
    }

    private static Intent appDetails(Context c) {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + c.getPackageName()));
    }

    /** Otwiera ekran ustawień dla danego kroku. Zwraca false, gdy nic się nie dało otworzyć. */
    public static boolean open(Activity a, String id) {
        String pkg = a.getPackageName();
        Intent[] tries;
        switch (id) {
            case "notif": {
                Intent d = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS);
                d.putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        new ComponentName(a, MediaWatcher.class).flattenToString());
                tries = new Intent[]{d, new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)};
                break;
            }
            case "access": {
                Intent d = new Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS");
                d.putExtra(Intent.EXTRA_COMPONENT_NAME,
                        new ComponentName(a, IslandAccess.class).flattenToString());
                tries = new Intent[]{d, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)};
                break;
            }
            case "restricted":
                tries = new Intent[]{appDetails(a)};
                break;
            case "overlay":
                tries = new Intent[]{
                        new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + pkg)),
                        new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)};
                break;
            case "battery":
                // bez uprawnienia REQUEST_IGNORE_BATTERY_OPTIMIZATIONS (Google Play go nie lubi):
                // informacje o aplikacji → Bateria → Bez ograniczeń, a w razie czego lista optymalizacji
                tries = new Intent[]{appDetails(a), new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)};
                break;
            case "hyperbat": {
                Intent i = new Intent();
                i.setComponent(new ComponentName("com.miui.powerkeeper",
                        "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"));
                i.putExtra("package_name", pkg);
                i.putExtra("package_label", a.getString(R.string.app_name));
                tries = new Intent[]{i, appDetails(a)};
                break;
            }
            case "samsleep": {
                // Samsung: Pielęgnacja urządzenia → Bateria → Limity użycia w tle
                Intent i = new Intent();
                i.setComponent(new ComponentName("com.samsung.android.lool",
                        "com.samsung.android.sm.battery.ui.BatteryActivity"));
                Intent j = new Intent();
                j.setComponent(new ComponentName("com.samsung.android.lool",
                        "com.samsung.android.sm.ui.battery.BatteryActivity"));
                tries = new Intent[]{i, j, appDetails(a)};
                break;
            }
            case "vendor": {
                // poradnik dla danego producenta: jak nie dać zabijać aplikacji w tle
                String brand = android.os.Build.MANUFACTURER.toLowerCase(java.util.Locale.ROOT).replace(' ', '-');
                // nazwy stron na dontkillmyapp.com dla marek, które mają je pod inną nazwą
                if (brand.contains("honor")) brand = "huawei";
                else if (brand.contains("iqoo")) brand = "vivo";
                else if (brand.contains("redmi") || brand.contains("poco")) brand = "xiaomi";
                else if (brand.contains("moto")) brand = "motorola";
                tries = new Intent[]{new Intent(Intent.ACTION_VIEW, Uri.parse("https://dontkillmyapp.com/" + brand)),
                        appDetails(a)};
                break;
            }
            case "autostart": {
                Intent i = new Intent();
                i.setComponent(new ComponentName("com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity"));
                tries = new Intent[]{i, appDetails(a)};
                break;
            }
            case "popup": {
                Intent i = new Intent("miui.intent.action.APP_PERM_EDITOR");
                i.setClassName("com.miui.securitycenter",
                        "com.miui.permcenter.permissions.PermissionsEditorActivity");
                i.putExtra("extra_pkgname", pkg);
                Intent j = new Intent("miui.intent.action.APP_PERM_EDITOR");
                j.putExtra("extra_pkgname", pkg);
                tries = new Intent[]{i, j, appDetails(a)};
                break;
            }
            default:
                tries = new Intent[]{appDetails(a)};
        }
        for (Intent t : tries) {
            try {
                a.startActivity(t);
                return true;
            } catch (Exception ignored) {
            }
        }
        return false;
    }
}
