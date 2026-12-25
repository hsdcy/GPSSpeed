package io.github.hsdcy.gpsspeed;

import android.app.Activity;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

public class EntryActivity extends Activity implements EntryView.Listener {
    private EntryView view;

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
        view = new EntryView(this);
        view.setListener(this);
        setContentView(view);
        applySystemUi();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if ((requestCode == 200 || requestCode == 203) && view != null) {
            view.refreshFilesFromRoot();
        } else if ((requestCode == 201 || requestCode == 202) && view != null) {
            view.onPermsUpdated();
        }
    }

    @Override
    public void onRequestPerms(String[] perms, int requestCode) {
        if (perms == null || perms.length == 0) return;
        java.util.ArrayList<String> need = new java.util.ArrayList<>();
        for (String perm : perms) {
            if (perm != null && checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) need.add(perm);
        }
        if (need.isEmpty()) {
            if (view != null) view.onPermsUpdated();
            return;
        }
        requestPermissions(need.toArray(new String[0]), requestCode);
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

    @Override
    protected void onResume() {
        super.onResume();
        applySystemUi();
        view.onStorageMaybeChanged();
        view.requestApplyInsets();
        view.resume();
    }

    @Override
    protected void onPause() {
        view.pause();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (!view.goHome()) finish();
    }

    @Override
    public void onGoHomeDesktop() {
        try {
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            home.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(home);
        } catch (Throwable ignored) { }
        finish();
    }

    @Override
    public void onExitSettings() {
        finish();
    }

    @Override
    public void onToast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}