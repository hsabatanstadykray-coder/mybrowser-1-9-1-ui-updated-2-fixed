package com.es.browser;

import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

/**
 * The system bars of the screen: the status bar on top and the navigation
 * bar with the Android back, home and recents buttons at the bottom.
 *
 * <p>The full screen mode hides both of them, so the page owns the whole
 * display. The modern calls live in {@link SystemBarsApi30} so old devices
 * never load code they cannot verify.
 */
final class SystemBars {

    private SystemBars() {}

    /** Hides the status bar and the navigation bar. */
    static void hide(Window window) {
        if (window == null) return;
        if (Build.VERSION.SDK_INT >= 30) {
            SystemBarsApi30.hide(window);
            return;
        }
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    /** Brings the navigation bar back and keeps the status bar hidden. */
    static void show(Window window) {
        if (window == null) return;
        if (Build.VERSION.SDK_INT >= 30) {
            SystemBarsApi30.show(window);
            return;
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
}
