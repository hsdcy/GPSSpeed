package io.github.hsdcy.gpsspeed;

import android.location.GnssStatus;
import android.location.LocationManager;
import android.location.OnNmeaMessageListener;
import android.os.Handler;

/** Android 7.0+（API 24+）GNSS 接口封装：NMEA 监听 + GnssStatus 多系统卫星（API 23 不加载本类） */
final class GnssApi24 {
    private final LocationManager lm;
    private OnNmeaMessageListener nmea;
    private GnssStatus.Callback cb;

    GnssApi24(LocationManager lm) {
        this.lm = lm;
    }

    void start(Handler h) {
        try {
            nmea = new OnNmeaMessageListener() {
                @Override public void onNmeaMessage(String message, long timestamp) {
                    GpsState.parseNMEA(message);
                }
            };
            lm.addNmeaListener(nmea, h);
        } catch (Throwable ignored) { }
        try {
            cb = new GnssStatus.Callback() {
                @Override public void onSatelliteStatusChanged(GnssStatus status) {
                    int n = status.getSatelliteCount();
                    char[] sys = new char[n];
                    int[] prn = new int[n];
                    int[] snr = new int[n];
                    boolean[] used = new boolean[n];
                    for (int i = 0; i < n; i++) {
                        prn[i] = status.getSvid(i);
                        snr[i] = Math.round(status.getCn0DbHz(i));
                        used[i] = status.usedInFix(i);
                        switch (status.getConstellationType(i)) {
                            case GnssStatus.CONSTELLATION_GLONASS: sys[i] = 'R'; break;
                            case GnssStatus.CONSTELLATION_BEIDOU: sys[i] = 'B'; break;
                            case GnssStatus.CONSTELLATION_GALILEO: sys[i] = 'E'; break;
                            case GnssStatus.CONSTELLATION_QZSS: sys[i] = 'Q'; break;
                            case GnssStatus.CONSTELLATION_SBAS: sys[i] = 'S'; break;
                            case GnssStatus.CONSTELLATION_IRNSS: sys[i] = 'I'; break;
                            default: sys[i] = 'G'; break;
                        }
                    }
                    GpsState.updateGnssSats(sys, prn, snr, used);
                }
            };
            lm.registerGnssStatusCallback(cb, h);
        } catch (Throwable ignored) { }
    }

    void stop() {
        try { if (nmea != null) lm.removeNmeaListener(nmea); } catch (Throwable ignored) { }
        try { if (cb != null) lm.unregisterGnssStatusCallback(cb); } catch (Throwable ignored) { }
        nmea = null;
        cb = null;
    }
}
