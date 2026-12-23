package io.github.hsdcy.gpsspeed;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import java.util.ArrayList;

public class MainActivity extends Activity implements MainView.Listener {
    private static final int REQ = 100;
    private MainView view;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            getWindow().setAttributes(lp);
        } else if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        hideSystemUi();
        GpsState.init(this);
        applyNightDim();
        view = new MainView(this);
        view.setListener(this);
        setContentView(view);
        requestPermsIfNeeded();
    }

    /** 应用夜间柔和亮度设置：开启时窗口亮度约 35%，关闭恢复系统默认 */
    private void applyNightDim() {
        try {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = GpsState.nightDim ? 0.35f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
            getWindow().setAttributes(lp);
        } catch (Throwable ignored) { }
    }

    private void hideSystemUi() {
        if (Build.VERSION.SDK_INT >= 30) {
            Immersive30.apply(getWindow());
        }
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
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
        hideSystemUi();
        applyNightDim();
        view.requestApplyInsets();
        view.resume();
        if (hasFine()) startGpsIfNeeded();
    }

    @Override
    protected void onPause() {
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