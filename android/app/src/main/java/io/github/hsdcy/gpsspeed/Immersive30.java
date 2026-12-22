package io.github.hsdcy.gpsspeed;

import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;

/** Android 11+（API 30+）沉浸全屏（Android 15+ 强制 edge-to-edge 时保证全屏，API 23-29 不加载本类） */
final class Immersive30 {
    static void apply(Window w) {
        try {
            w.setDecorFitsSystemWindows(false);
            WindowInsetsController ic = w.getInsetsController();
            if (ic != null) {
                ic.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                ic.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } catch (Throwable ignored) { }
    }
}
