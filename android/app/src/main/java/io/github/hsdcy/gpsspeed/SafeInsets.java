package io.github.hsdcy.gpsspeed;

import android.graphics.Insets;
import android.os.Build;
import android.view.DisplayCutout;
import android.view.WindowInsets;

/** 读取 Android 挖孔/刘海、系统栏与手势区安全边距（API 23–36 兼容）。 */
final class SafeInsets {
    private SafeInsets() { }

    static int[] read(WindowInsets insets) {
        if (insets == null) return new int[]{0, 0, 0, 0};
        if (Build.VERSION.SDK_INT >= 30) return Api30.read(insets);
        if (Build.VERSION.SDK_INT >= 28) return Api28.read(insets);
        return new int[]{insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom()};
    }

    private static final class Api30 {
        static int[] read(WindowInsets insets) {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets tap = insets.getInsets(WindowInsets.Type.tappableElement());
            return new int[]{i.left, i.top, i.right, Math.max(i.bottom, tap.bottom)};
        }
    }

    private static final class Api28 {
        static int[] read(WindowInsets insets) {
            int l = insets.getSystemWindowInsetLeft(), t = insets.getSystemWindowInsetTop();
            int r = insets.getSystemWindowInsetRight(), b = insets.getSystemWindowInsetBottom();
            DisplayCutout dc = insets.getDisplayCutout();
            if (dc != null) {
                l = Math.max(l, dc.getSafeInsetLeft());
                t = Math.max(t, dc.getSafeInsetTop());
                r = Math.max(r, dc.getSafeInsetRight());
                b = Math.max(b, dc.getSafeInsetBottom());
            }
            return new int[]{l, t, r, b};
        }
    }
}
