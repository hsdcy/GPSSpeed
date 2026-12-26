package io.github.hsdcy.gpsspeed;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import java.util.ArrayList;

public class MainActivity extends Activity implements MainView.Listener {
    private static final int REQ = 100;
    private MainView view;
    private final Handler nightHandler = new Handler(Looper.getMainLooper());
    private final Runnable nightTicker = new Runnable() {
        @Override public void run() {
            applyNightDim();
            nightHandler.postDelayed(this, 60000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            getWindow().setAttributes(lp);
        } else if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        GpsState.init(this);
        applyNightDim();
        view = new MainView(this);
        view.setListener(this);
        setContentView(view);
        applySystemUi();
        requestPermsIfNeeded();
    }

    /** 应用夜间柔和亮度设置：开启时窗口亮度约 35%，关闭恢复系统默认 */
    private void applyNightDim() {
        try {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = GpsState.effectiveNightDim() ? 0.35f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
            getWindow().setAttributes(lp);
        } catch (Throwable ignored) { }
    }

    private void applySystemUi() {
        SystemUi.apply(this);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applySystemUi();
        if (view != null) view.requestApplyInsets();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applySystemUi();
    }

    private boolean hasFine() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasNotif() {
        return Build.VERSION.SDK_INT < 33
                || checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED;
    }

    private void requestPermsIfNeeded() {
        ArrayList<String> list = new ArrayList<>();
        if (!hasFine()) {
            list.add(Manifest.permission.ACCESS_FINE_LOCATION);
            list.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 33 && !hasNotif()) list.add("android.permission.POST_NOTIFICATIONS");
        if (!list.isEmpty()) {
            requestPermissions(list.toArray(new String[0]), REQ);
        } else {
            startGpsIfNeeded();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ) {
            if (hasFine()) startGpsIfNeeded();
            else {
                GpsState.permissionOk = false;
                Toast.makeText(this, Lang.tr("需要定位权限才能读取车机内置 GNSS"), Toast.LENGTH_LONG).show();
            }
        }
    }

    private void startGpsIfNeeded() {
        if (!hasFine()) return;
        try {
            Intent i = new Intent(this, GpsService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        } catch (Throwable ignored) { }
    }

    @Override
    protected void onResume() {
        super.onResume();
        applySystemUi();
        applyNightDim();
        view.requestApplyInsets();
        view.resume();
        nightHandler.removeCallbacks(nightTicker);
        nightHandler.postDelayed(nightTicker, 60000L);
        if (hasFine()) startGpsIfNeeded();
    }

    @Override
    protected void onPause() {
        nightHandler.removeCallbacks(nightTicker);
        view.pause();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        // 安卓车机习惯：返回键退回桌面而不退出测速服务
        moveTaskToBack(true);
    }

    @Override
    public void onOpenSettings() {
        startActivity(new Intent(this, EntryActivity.class));
    }

    @Override
    public void onExit() {
        GpsState.saveStats();
        try { stopService(new Intent(this, GpsService.class)); } catch (Throwable ignored) { }
        if (Build.VERSION.SDK_INT >= 21) finishAndRemoveTask();
        else finish();
    }
}