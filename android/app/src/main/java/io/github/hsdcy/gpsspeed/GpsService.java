package io.github.hsdcy.gpsspeed;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.GpsStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;

/** 前台定位服务：车机/手机内置 GNSS（Location + NMEA + GnssStatus），Android 6–17 通用 */
public class GpsService extends Service {
    private LocationManager lm;
    private GnssApi24 gnss24;          // API 24+ 使用
    private GpsStatus.NmeaListener legacyNmea; // Android 6（API 23）回退
    private LocationListener locListener;
    private HandlerThread gnssThread;
    private boolean started = false;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        GpsState.init(this);
        if (Build.VERSION.SDK_INT >= 26) createChannel26();
    }

    /** API 26+ 通知渠道 */
    private void createChannel26() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel("gps", Lang.tr("GPS测速"), NotificationManager.IMPORTANCE_LOW);
            ch.setDescription(Lang.tr("GPS 测速后台定位服务"));
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        } catch (Throwable ignored) { }
    }

    @SuppressWarnings("deprecation")
    private Notification buildNotification() {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(this, "gps");
        else b = new Notification.Builder(this);
        return b.setSmallIcon(R.drawable.ic_stat_gps)
                .setContentTitle(Lang.tr("GPS测速"))
                .setContentText(Lang.tr("正在使用内置 GNSS 定位"))
                .setOngoing(true)
                .build();
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // B3：Android 14+ 以 location 类型启动前台服务必须持有定位权限；权限被回收/系统重建服务时直接停服，避免 SecurityException
        if (!hasLocationPermission()) {
            GpsState.permissionOk = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        if (Build.VERSION.SDK_INT >= 26) createChannel26(); // 语言切换后重进服务可刷新渠道名/描述
        Notification n = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(1, n, 8); // 8 = FOREGROUND_SERVICE_TYPE_LOCATION（API 29+ 方法，避免旧系统解析新常量）
            } else {
                startForeground(1, n);
            }
        } catch (Throwable e) {
            GpsState.permissionOk = false;
            try { stopSelf(); } catch (Throwable ignored) { }
            return START_NOT_STICKY;
        }
        startGps();
        return START_STICKY;
    }

    private void startGps() {
        if (started) return;
        if (!hasLocationPermission()) {
            GpsState.permissionOk = false;
            return;
        }
        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm == null) return;
        GpsState.permissionOk = true;
        locListener = new LocationListener() {
            @Override public void onLocationChanged(Location loc) { onLoc(loc); }
            @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
            @Override public void onProviderEnabled(String provider) {
                if (LocationManager.GPS_PROVIDER.equals(provider)) GpsState.locationEnabled = true;
            }
            @Override public void onProviderDisabled(String provider) {
                if (LocationManager.GPS_PROVIDER.equals(provider)) {
                    GpsState.locationEnabled = false;
                    GpsState.fix = false;
                    GpsState.speedDisp = 0;
                }
            }
        };
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, locListener, Looper.getMainLooper());
            started = true;
        } catch (Throwable e) {
            return;
        }
        try { GpsState.locationEnabled = lm.isProviderEnabled(LocationManager.GPS_PROVIDER); } catch (Throwable ignored) { }
        try {
            Location last = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (last != null) onLoc(last);
        } catch (Throwable ignored) { }

        // NMEA / GnssStatus 回调放到独立后台线程：解析与统计计算不再占用主线程，避免车机慢存储上界面卡顿
        if (gnssThread == null) {
            gnssThread = new HandlerThread("gpsspeed-gnss");
            gnssThread.start();
        }
        Handler h = new Handler(gnssThread.getLooper());
        if (Build.VERSION.SDK_INT >= 24) {
            // Android 7.0+：NMEA + GnssStatus 多系统卫星（北斗/GLONASS/Galileo/QZSS）
            try {
                gnss24 = new GnssApi24(lm);
                gnss24.start(h);
            } catch (Throwable ignored) { }
        } else {
            // Android 6.0（API 23）：旧版 NMEA 监听，搜星列表/数量由 GSV + GGA + GnssStatus 替代方案 NMEA 解析获得
            try {
                final Handler nmeaH = h;
                legacyNmea = new GpsStatus.NmeaListener() {
                    @Override public void onNmeaReceived(long timestamp, final String nmea) {
                        nmeaH.post(new Runnable() {
                            @Override public void run() { GpsState.parseNMEA(nmea); }
                        });
                    }
                };
                lm.addNmeaListener(legacyNmea);
            } catch (Throwable ignored) { }
        }
    }

    private void onLoc(Location loc) {
        double spd = loc.hasSpeed() ? loc.getSpeed() * 3.6 : 0;
        double alt = loc.hasAltitude() ? loc.getAltitude() : GpsState.alt;
        double crs = loc.hasBearing() ? loc.getBearing() : Double.NaN;
        GpsState.updateFromLocation(loc.getLatitude(), loc.getLongitude(), alt, spd, crs);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onDestroy() {
        try {
            if (lm != null) {
                if (locListener != null) lm.removeUpdates(locListener);
                if (gnss24 != null) gnss24.stop();
                if (legacyNmea != null) lm.removeNmeaListener(legacyNmea);
            }
        } catch (Throwable ignored) { }
        gnss24 = null;
        legacyNmea = null;
        if (gnssThread != null) {
            try { gnssThread.quitSafely(); } catch (Throwable ignored) { }
            gnssThread = null;
        }
        started = false;
        try { stopForeground(true); } catch (Throwable ignored) { }
        super.onDestroy();
    }
}
