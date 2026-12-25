package io.github.hsdcy.gpsspeed;

import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;

/** Android 11+（API 30+）系统栏控制：横屏沉浸全屏；竖屏保留顶部状态栏、仅隐藏导航栏 */
final class Immersive30 {
    static void apply(Window w, boolean showStatusBar) {
        try {
            w.setDecorFitsSystemWindows(false);
            WindowInsetsController ic = w.getInsetsController();
            if (ic != null) {
                ic.hide(WindowInsets.Type.navigationBars());
                if (showStatusBar) ic.show(WindowInsets.Type.statusBars());
                else ic.hide(WindowInsets.Type.statusBars());
                ic.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } catch (Throwable ignored) { }
    }
}
