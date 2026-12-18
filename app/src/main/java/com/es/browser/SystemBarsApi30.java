package com.es.browser;

import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;

/** The Android 11 and newer way of driving the system bars. */
final class SystemBarsApi30 {

    private SystemBarsApi30() {}

    static void hide(Window window) {
        window.setDecorFitsSystemWindows(false);
        WindowInsetsController controller = window.getInsetsController();
        if (controller == null) return;
        controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
        controller.setSystemBarsBehavior(
                WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    }

    static void show(Window window) {
        window.setDecorFitsSystemWindows(true);
        WindowInsetsController controller = window.getInsetsController();
        if (controller == null) return;
        controller.show(WindowInsets.Type.navigationBars());
        controller.hide(WindowInsets.Type.statusBars());
    }
}
