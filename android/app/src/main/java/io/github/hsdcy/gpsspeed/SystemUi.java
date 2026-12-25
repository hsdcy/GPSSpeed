package io.github.hsdcy.gpsspeed;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

/** 动态系统栏：横屏保持沉浸全屏；竖屏显示手机顶部状态栏（内容通过 SafeInsets 自动避让） */
final class SystemUi {
    private SystemUi() { }

    static boolean isPortrait(Activity a) {
        int o = a.getResources().getConfiguration().orientation;
        if (o == Configuration.ORIENTATION_LANDSCAPE) return false;
        if (o == Configuration.ORIENTATION_PORTRAIT) return true;
        DisplayMetrics dm = a.getResources().getDisplayMetrics();
        return dm.heightPixels >= dm.widthPixels;
    }

    static void apply(Activity a) {
        Window w = a.getWindow();
        boolean portrait = isPortrait(a);
        if (portrait) w.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        else w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (Build.VERSION.SDK_INT >= 30) {
            Immersive30.apply(w, portrait);
        } else {
            int flags = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (!portrait) flags |= View.SYSTEM_UI_FLAG_FULLSCREEN;
            w.getDecorView().setSystemUiVisibility(flags);
        }
    }
}
