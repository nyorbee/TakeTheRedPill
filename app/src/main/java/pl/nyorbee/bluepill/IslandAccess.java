package pl.nyorbee.bluepill;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/**
 * Usługa ułatwień dostępu tylko po to, żeby wyspa mogła leżeć NAD paskiem stanu
 * (okno typu TYPE_ACCESSIBILITY_OVERLAY). Zwykła nakładka jest pod paskiem stanu
 * i stuknięcie w nią ściągałoby zasłonę powiadomień. Nie czyta zawartości ekranu.
 */
public class IslandAccess extends AccessibilityService {

    public static volatile boolean connected;

    @Override
    protected void onServiceConnected() {
        connected = true;
        IslandManager.get(this).setHost(this);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        connected = false;
        IslandManager.get(this).setHost(null);
        super.onDestroy();
    }
}
