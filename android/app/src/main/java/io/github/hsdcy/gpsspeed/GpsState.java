package io.github.hsdcy.gpsspeed;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.GregorianCalendar;
import java.util.TimeZone;

/** 全局定位/统计状态（GpsState + TripStats） */
public class GpsState {
    public static class Sat {
        public char sys;
        public int prn, snr;
        public long tick;
    }

    public static final Object LOCK = new Object();

    public static volatile boolean permissionOk = false;
    public static volatile boolean locationEnabled = false;
    public static volatile boolean fix = false;
    public static volatile boolean hasTime = false;
    public static volatile int satsView = 0, satsUsed = 0;
    public static volatile double lat = 0, lon = 0, alt = 0;
    public static volatile double speedKmh = 0, speedDisp = 0, course = 0;
    public static volatile double hdop = 0;
    public static volatile boolean clearStatsOnBoot = true;   // 默认开启：断电/重启后自动清零统计
    public static volatile long utcEpoch = 0, timeMono = 0, lastFixMono = 0, lastNmeaMono = 0;
    public static volatile String lastNmea = "";

    public static volatile double maxSpeed = 0, tripM = 0, movingS = 0;

    public static int speedCompensation = 0;
    public static int timezone = 8;
    public static int timezoneOffsetSeconds = 8 * 3600;

    private static final ArrayList<Sat> satRaw = new ArrayList<>();
    private static final ArrayDeque<String> nmeaLog = new ArrayDeque<>();
    private static boolean emaValid = false, statValid = false;
    private static double ema = 0;
    private static long lastStatMono = 0;
    private static long lastGsvMono = 0, lastUsedMono = 0, lastGgaMono = 0;
    private static long lastPosMono = 0, lastCourseMono = 0;
    private static final int[] gsvView = new int[5];
    private static final long[] gsvTick = new long[5];
    private static boolean gnssStatusActive = false;
    private static SharedPreferences prefs;
    private static File statsDir;

    private static final int STATS_MAGIC = 0x54524950; // "TRIP"
    private static final int STATS_VER = 2;
    private static final int STATS_LEN = 24;

    private static long now() { return SystemClock.elapsedRealtime(); }

    public static void init(Context ctx) {
        if (prefs != null) return;
        Context app = ctx.getApplicationContext();
        prefs = app.getSharedPreferences("gpsspeed", Context.MODE_PRIVATE);
        statsDir = app.getFilesDir();
        timezoneOffsetSeconds = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 1000;
        timezone = timezoneOffsetSeconds / 3600;
        clearStatsOnBoot = prefs.getBoolean("clear_stats_on_boot", true);
        long bootNow = System.currentTimeMillis() - SystemClock.elapsedRealtime();
        long bootSaved = prefs.getLong("boot_epoch_ms", 0L);
        boolean rebooted = bootSaved != 0L && Math.abs(bootNow - bootSaved) > 120000L;
        try { prefs.edit().putLong("boot_epoch_ms", bootNow).apply(); } catch (Throwable ignored) { }
        synchronized (LOCK) {
            if (clearStatsOnBoot && rebooted) {
                // 断电/重启后自动清零：不加载旧统计，直接写回全 0
                maxSpeed = 0; tripM = 0; movingS = 0;
                emaValid = false; statValid = false; lastStatMono = 0;
                speedDisp = 0; speedKmh = 0;
                saveStatsLocked();
            } else if (!loadStatsLocked()) {
                maxSpeed = prefs.getFloat("max_speed", 0f);
                tripM = prefs.getFloat("trip_m", 0f);
                movingS = prefs.getFloat("moving_s", 0f);
                if (Float.isNaN((float) maxSpeed) || maxSpeed < 0 || maxSpeed > 400) maxSpeed = 0;
                if (Float.isNaN((float) tripM) || tripM < 0 || tripM > 1e9) tripM = 0;
                if (Float.isNaN((float) movingS) || movingS < 0 || movingS > 1e9) movingS = 0;
                saveStatsLocked();
            }
        }
    }

    /** 设置“断电/重启后清零统计”，并记录当前启动时刻用于下次重启检测 */
    public static void setClearStatsOnBoot(boolean on) {
        clearStatsOnBoot = on;
        if (prefs != null) {
            long bootNow = System.currentTimeMillis() - SystemClock.elapsedRealtime();
            prefs.edit().putBoolean("clear_stats_on_boot", on).putLong("boot_epoch_ms", bootNow).apply();
        }
    }

    private static int fnv1a(byte[] d, int len) {
        int h = 0x811c9dc5;
        for (int i = 0; i < len; i++) {
            h ^= (d[i] & 0xFF);
            h *= 0x01000193;
        }
        return h;
    }

    /** 校验并读取一个统计文件；成功返回 true */
    private static boolean readStatsFile(File f) {
        if (f == null || !f.isFile() || f.length() != STATS_LEN) return false;
        byte[] buf = new byte[STATS_LEN];
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            int off = 0, n;
            while (off < STATS_LEN && (n = in.read(buf, off, STATS_LEN - off)) > 0) off += n;
            if (off != STATS_LEN) return false;
        } catch (Throwable e) {
            return false;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) { }
        }
        ByteBuffer bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
        int magic = bb.getInt(0);
        int ver = bb.getInt(4);
        float mx = bb.getFloat(8), tm = bb.getFloat(12), ms = bb.getFloat(16);
        int sum = bb.getInt(20);
        if (magic != STATS_MAGIC || ver != STATS_VER) return false;
        if (sum != fnv1a(buf, 20)) return false;
        if (Float.isNaN(mx) || Float.isNaN(tm) || Float.isNaN(ms)) return false;
        if (Float.isInfinite(mx) || Float.isInfinite(tm) || Float.isInfinite(ms)) return false;
        if (mx < 0 || mx > 400 || tm < 0 || tm > 1e9f || ms < 0 || ms > 1e9f) return false;
        maxSpeed = mx;
        tripM = tm;
        movingS = ms;
        return true;
    }

    /** 优先 stats.dat，损坏/断电截断则回退 stats.bak，并立刻重建 stats.dat */
    private static boolean loadStatsLocked() {
        if (statsDir == null) return false;
        File dat = new File(statsDir, "stats.dat");
        File bak = new File(statsDir, "stats.bak");
        if (readStatsFile(dat)) return true;
        if (readStatsFile(bak)) {
            try { dat.delete(); } catch (Throwable ignored) { }
            saveStatsLocked();
            return true;
        }
        return false;
    }

    private static void writeStatsFile(File f, byte[] data) throws IOException {
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(f);
            out.write(data);
            out.flush();
            try { out.getFD().sync(); } catch (Throwable ignored) { }
        } finally {
            try { if (out != null) out.close(); } catch (Throwable ignored) { }
        }
    }

    /** 断电安全保存：stats.tmp 写入并 fsync → 删除旧 bak → dat 改名 bak → tmp 改名 dat */
    private static void saveStatsLocked() {
        if (statsDir == null) return;
        try {
            byte[] buf = new byte[STATS_LEN];
            ByteBuffer bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
            bb.putInt(0, STATS_MAGIC);
            bb.putInt(4, STATS_VER);
            bb.putFloat(8, (float) maxSpeed);
            bb.putFloat(12, (float) tripM);
            bb.putFloat(16, (float) movingS);
            bb.putInt(20, fnv1a(buf, 20));
            File dat = new File(statsDir, "stats.dat");
            File bak = new File(statsDir, "stats.bak");
            File tmp = new File(statsDir, "stats.tmp");
            writeStatsFile(tmp, buf);
            if (bak.exists()) bak.delete();
            if (dat.exists() && !dat.renameTo(bak)) {
                // 个别文件系统 rename 失败时退回复制，确保至少保留有效备份
                copyFile(dat, bak);
                dat.delete();
            }
            if (!tmp.renameTo(dat)) {
                writeStatsFile(dat, buf);
                tmp.delete();
            }
        } catch (Throwable ignored) { }
    }

    private static void copyFile(File src, File dst) {
        FileInputStream in = null;
        FileOutputStream out = null;
        try {
            in = new FileInputStream(src);
            out = new FileOutputStream(dst);
            byte[] b = new byte[1024];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            out.flush();
            try { out.getFD().sync(); } catch (Throwable ignored) { }
        } catch (Throwable ignored) { }
        finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) { }
            try { if (out != null) out.close(); } catch (Throwable ignored) { }
        }
    }

    public static void saveStats() {
        if (prefs == null) return;
        synchronized (LOCK) {
            saveStatsLocked();
            // 同时写入旧键，兼容早期版本读取
            try {
                prefs.edit()
                    .putFloat("max_speed", (float) maxSpeed)
                    .putFloat("trip_m", (float) tripM)
                    .putFloat("moving_s", (float) movingS)
                    .apply();
            } catch (Throwable ignored) { }
        }
    }

    public static void resetStats() {
        synchronized (LOCK) {
            maxSpeed = 0;
            tripM = 0;
            movingS = 0;
            emaValid = false;
            statValid = false;
            lastStatMono = 0;
            speedDisp = 0;
            speedKmh = 0;
            saveStatsLocked();
        }
    }

    private static double nmeaCoord(String s, String hemi) {
        if (s == null || s.isEmpty()) return 0;
        double v;
        try { v = Double.parseDouble(s); } catch (Exception e) { return 0; }
        int deg = (int) (v / 100.0);
        double min = v - deg * 100.0;
        double r = deg + min / 60.0;
        if (hemi != null && (hemi.startsWith("S") || hemi.startsWith("W"))) r = -r;
        return r;
    }

    private static int atoi(String s) {
        if (s == null || s.isEmpty()) return 0;
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; }
    }

    private static double atof(String s) {
        if (s == null || s.isEmpty()) return 0;
        try {
            double v = Double.parseDouble(s.trim());
            return Double.isNaN(v) || Double.isInfinite(v) ? 0 : v;
        } catch (Exception e) { return 0; }
    }

    private static void clearMotion() {
        fix = false;
        speedDisp = 0;
        speedKmh = 0;
        emaValid = false;
        statValid = false;
    }

    private static void satUpdate(char sys, int prn, int snr, long t) {
        if (prn <= 0) return;
        if (snr < 0) snr = 0;
        if (snr > 99) snr = 99;
        for (int i = 0; i < satRaw.size(); i++) {
            Sat s = satRaw.get(i);
            if (s.sys == sys && s.prn == prn) {
                s.snr = snr;
                s.tick = t;
                return;
            }
        }
        if (satRaw.size() >= 128) return;
        Sat s = new Sat();
        s.sys = sys;
        s.prn = prn;
        s.snr = snr;
        s.tick = t;
        satRaw.add(s);
    }

    /** 更新速度统计：显示/最高/里程/均速统一采用同一补偿口径，避免最高与平均不一致 */
    private static void updateSpeedStats(double kmh, long t) {
        if (kmh < 0) kmh = 0;
        if (!emaValid) { ema = kmh; emaValid = true; }
        else ema = ema * 0.55 + kmh * 0.45;

        double disp = (ema >= 1.0) ? (ema + (double) speedCompensation) : 0.0;
        if (disp < 0) disp = 0;

        if (statValid) {
            double dt = (double) (t - lastStatMono) / 1000.0;
            if (dt > 0.05 && dt < 5.0) {
                tripM += disp * dt / 3.6;
                if (disp >= 1.0) movingS += dt;
            }
        }
        lastStatMono = t;
        statValid = true;

        if (disp > maxSpeed) maxSpeed = disp;
        speedKmh = kmh;
        speedDisp = disp;
        lastFixMono = t;
        fix = true;
    }

    private static void logNmea(String line) {
        lastNmea = line;
        if (line.isEmpty()) return;
        nmeaLog.addLast(line);
        while (nmeaLog.size() > 40) nmeaLog.removeFirst();
    }

    /** 最近 NMEA 语句快照（最新在后） */
    public static ArrayList<String> getNmeaLog() {
        synchronized (LOCK) {
            return new ArrayList<>(nmeaLog);
        }
    }

    public static void clearNmeaLog() {
        synchronized (LOCK) {
            nmeaLog.clear();
            lastNmea = "";
        }
    }

    private static int gsvSysIndex(char sys) {
        if (sys == 'B') return 1;
        if (sys == 'R') return 2;
        if (sys == 'E') return 3;
        if (sys == 'Q') return 4;
        return 0;
    }

    /** 各系统可见星数分别缓存并按 8 秒有效期求和，避免多系统 talker 互相覆盖（Android 6 NMEA 路径） */
    private static void gsvRefresh(long t) {
        int total = 0;
        for (int k = 0; k < 5; k++) {
            if (gsvView[k] > 0 && t - gsvTick[k] > 8000) gsvView[k] = 0;
            total += gsvView[k];
        }
        if (total > 999) total = 999;
        if (!gnssStatusActive) satsView = total;
    }

    /** NMEA0183 语句解析（支持 GP/BD/GL/GA/GQ 多系统 GSV） */
    public static void parseNMEA(String rawLine) {
        if (rawLine == null) return;
        String line = rawLine.trim();
        long t = now();
        synchronized (LOCK) {
            logNmea(line);
            lastNmeaMono = t;
        }
        if (line.isEmpty() || line.charAt(0) != '$') return;
        int star = line.indexOf('*');
        if (star >= 0) {
            if (star + 2 >= line.length()) return;
            int cs = 0;
            for (int i = 1; i < star; i++) cs ^= (line.charAt(i) & 0xFF);
            int got;
            try {
                got = Integer.parseInt(line.substring(star + 1, star + 3), 16);
            } catch (Exception e) {
                return; // 校验和字段不是合法十六进制：整句丢弃
            }
            if ((cs & 0xFF) != got) return;
            line = line.substring(0, star);
        }
        String[] tok = line.split(",", -1);
        int nt = tok.length;
        if (nt < 2 || tok[0].length() < 6) return;
        String type = tok[0].substring(3);
        synchronized (LOCK) {
            if (type.equals("RMC") && nt >= 10) {
                if (tok[2].startsWith("A")) {
                    double la = nmeaCoord(tok[3], tok[4]);
                    double lo = nmeaCoord(tok[5], tok[6]);
                    double kmh = atof(tok[7]) * 1.852;
                    if (!tok[3].isEmpty() && !tok[5].isEmpty()) { lat = la; lon = lo; lastPosMono = t; }
                    if (!tok[8].isEmpty()) { course = atof(tok[8]); lastCourseMono = t; }
                    if (tok[1].length() >= 6 && tok[9].length() >= 6) {
                        try {
                            int hh = Integer.parseInt(tok[1].substring(0, 2));
                            int mi = Integer.parseInt(tok[1].substring(2, 4));
                            double secD = Double.parseDouble(tok[1].substring(4));
                            int ss = (int) secD;
                            int dd = Integer.parseInt(tok[9].substring(0, 2));
                            int mo = Integer.parseInt(tok[9].substring(2, 4));
                            int yy = Integer.parseInt(tok[9].substring(4, 6));
                            int year = (yy >= 80) ? (1900 + yy) : (2000 + yy);
                            if (hh >= 0 && hh < 24 && mi >= 0 && mi < 60 && ss >= 0 && ss < 60
                                    && mo >= 1 && mo <= 12 && dd >= 1 && dd <= 31) {
                                utcEpoch = Astro.epochFromCivil(year, mo, dd, hh, mi, ss);
                                timeMono = t;
                                hasTime = true;
                            }
                        } catch (Exception ignored) { }
                    }
                    updateSpeedStats(kmh, t);
                } else {
                    clearMotion();
                }
            } else if (type.equals("GGA") && nt >= 10) {
                int q = atoi(tok[6]);
                if (q > 0) {
                    if (!tok[2].isEmpty() && !tok[4].isEmpty()) {
                        lat = nmeaCoord(tok[2], tok[3]);
                        lon = nmeaCoord(tok[4], tok[5]);
                        lastPosMono = t;
                    }
                    satsUsed = atoi(tok[7]);
                    lastUsedMono = t;
                    lastGgaMono = t;
                    if (!tok[9].isEmpty()) alt = atof(tok[9]);
                    hdop = atof(tok[8]);
                    if (!fix) { lastFixMono = t; fix = true; }
                } else {
                    fix = false;
                    speedDisp = 0;
                    speedKmh = 0;
                    satsUsed = 0;
                    emaValid = false;
                    statValid = false;
                }
            } else if (type.equals("VTG") && nt >= 8) {
                if (fix) {
                    double kmh = 0;
                    boolean spdOk = false;
                    if (!tok[5].isEmpty()) { kmh = atof(tok[5]); spdOk = true; } // 字段 5 已是 km/h
                    else if (!tok[3].isEmpty()) { kmh = atof(tok[3]) * 1.852; spdOk = true; } // 字段 3 为 knots
                    if (!tok[1].isEmpty()) { course = atof(tok[1]); lastCourseMono = t; }
                    if (spdOk) speedKmh = kmh;
                }
            } else if (type.equals("GSV") && nt >= 4) {
                int view = atoi(tok[3]);
                String tk = tok[0].substring(1); // 去掉 '$'
                char sys;
                if (tk.startsWith("GB") || tk.startsWith("BD") || tk.startsWith("B")) sys = 'B';
                else if (tk.startsWith("GL")) sys = 'R';
                else if (tk.startsWith("GA")) sys = 'E';
                else if (tk.startsWith("GQ")) sys = 'Q';
                else sys = 'G';
                if (view >= 0) {
                    int si = gsvSysIndex(sys);
                    gsvView[si] = view;
                    gsvTick[si] = t;
                    gsvRefresh(t);
                }
                lastGsvMono = t;
                for (int k = 0; k < 4; k++) {
                    int idx = 4 + k * 4;
                    if (idx + 3 < nt && !tok[idx].isEmpty()) {
                        int prn = atoi(tok[idx]);
                        int snr = atoi(tok[idx + 3]);
                        if (prn > 0) satUpdate(sys, prn, snr, t);
                    }
                }
            } else if (type.equals("GSA") && nt >= 3) {
                if (tok[2].startsWith("1")) fix = false;
                else if (tok[2].startsWith("2") || tok[2].startsWith("3")) {
                    if (!fix) { fix = true; lastFixMono = t; }
                }
            } else if (type.equals("ZDA") && nt >= 5) {
                // $GPZDA,hhmmss.ss,dd,mm,yyyy,ll,ll
                try {
                    String ts = tok[1];
                    if (ts.length() >= 6) {
                        int hh = Integer.parseInt(ts.substring(0, 2));
                        int mi = Integer.parseInt(ts.substring(2, 4));
                        int ss = (int) Double.parseDouble(ts.substring(4));
                        int dd = atoi(tok[2]);
                        int mo = atoi(tok[3]);
                        int yy = atoi(tok[4]);
                        if (hh >= 0 && hh < 24 && mi >= 0 && mi < 60 && ss >= 0 && ss < 60
                                && yy >= 1980 && yy <= 2200 && mo >= 1 && mo <= 12 && dd >= 1 && dd <= 31) {
                            utcEpoch = Astro.epochFromCivil(yy, mo, dd, hh, mi, ss);
                            timeMono = t;
                            hasTime = true;
                        }
                    }
                } catch (Exception ignored) { }
            }
        }
    }

    /** 来自 GnssStatus 回调的卫星列表（ConstellationType→系统字母），优先于 GSV 源 */
    public static void updateGnssSats(char[] sys, int[] prn, int[] snr, boolean[] used) {
        if (sys == null || prn == null || snr == null || used == null || prn.length == 0) return;
        long t = now();
        synchronized (LOCK) {
            gnssStatusActive = true;
            satRaw.clear();
            int u = 0;
            for (int i = 0; i < prn.length && i < sys.length && i < snr.length && i < used.length; i++) {
                satUpdate(sys[i], prn[i], snr[i], t);
                if (used[i]) u++;
            }
            satsView = prn.length;
            lastGsvMono = t;
            // GGA 刚更新过参与定位卫星数时优先采用 GGA，否则采用 GnssStatus 的 usedInFix
            if (t - lastGgaMono > 2500) {
                satsUsed = u;
                lastUsedMono = t;
            }
        }
    }

    /** GnssStatus 回调里拿不到卫星列表（或 Location 回退）时：由 Location 更新定位/速度。
     *  海拔/经纬度/航向按 NMEA 各字段刷新时间分别保护，避免 GGA 正高与 Location 椭球高来回跳变。 */
    public static void updateFromLocation(double la, double lo, double al, double spdKmh, double crs) {
        long t = now();
        synchronized (LOCK) {
            boolean nmeaFresh = (t - lastNmeaMono) <= 1500;
            if (lastPosMono == 0 || t - lastPosMono > 3000) {
                lat = la;
                lon = lo;
            }
            if (lastGgaMono == 0 || t - lastGgaMono > 3000) {
                alt = al;
            }
            if (lastCourseMono == 0 || t - lastCourseMono > 3000) {
                if (!Double.isNaN(crs)) course = crs;
            }
            if (nmeaFresh) {
                // NMEA 正在实时刷新：只补全定位状态，速度统计仍由 RMC 驱动，避免重复累计里程
                if (!fix) { fix = true; lastFixMono = t; }
            } else {
                updateSpeedStats(spdKmh < 0 ? 0 : spdKmh, t);
            }
        }
    }

    /** 每 100ms 由界面调用：维护 fix 4 秒超时、卫星数据 8 秒过期 */
    public static void tick() {
        long t = now();
        synchronized (LOCK) {
            if (fix && (t - lastFixMono) > 4000) clearMotion();
            if (gnssStatusActive) {
                if (lastGsvMono != 0 && (t - lastGsvMono) > 8000) satsView = 0;
            } else {
                gsvRefresh(t);
            }
            if (lastUsedMono != 0 && (t - lastUsedMono) > 8000) satsUsed = 0;
        }
    }

    public static ArrayList<Sat> getSats(int max) {
        long t = now();
        ArrayList<Sat> out = new ArrayList<>();
        synchronized (LOCK) {
            for (int i = 0; i < satRaw.size(); i++) {
                Sat s = satRaw.get(i);
                if (t - s.tick > 8000) continue;
                Sat c = new Sat();
                c.sys = s.sys; c.prn = s.prn; c.snr = s.snr; c.tick = s.tick;
                out.add(c);
            }
        }
        Collections.sort(out, new Comparator<Sat>() {
            @Override public int compare(Sat a, Sat b) {
                if (b.snr != a.snr) return b.snr - a.snr;
                if (a.sys != b.sys) return a.sys - b.sys;
                return a.prn - b.prn;
            }
        });
        if (out.size() > max) return new ArrayList<>(out.subList(0, max));
        return out;
    }

    /** 当前未过期的实时卫星总数（不截断） */
    public static int getSatCount() {
        long t = now();
        int n = 0;
        synchronized (LOCK) {
            for (int i = 0; i < satRaw.size(); i++) {
                if (t - satRaw.get(i).tick <= 8000) n++;
            }
        }
        return n;
    }

    public static int getFixAgeSec() {
        long t = now();
        long lf = lastFixMono;
        if (lf <= 0) return -1;
        long age = (t - lf) / 1000;
        return age < 0 ? 0 : (int) age;
    }

    /** 当前显示时间（优先 GPS UTC + 时区；否则本机时间）：{y,m,d,dow(0=周日),hh,mm,ss} */
    public static int[] displayTime() {
        long t = now();
        if (fix && hasTime) {
            long elapsed = (t - timeMono) / 1000;
            long e = utcEpoch + elapsed + (long) timezoneOffsetSeconds;
            int days = (int) Math.floor(e / 86400.0);
            long sec = e - (long) days * 86400;
            if (sec < 0) { sec += 86400; days--; }
            int[] ymd = Astro.civilFromDays(days);
            int dow = Astro.weekday(ymd[0], ymd[1], ymd[2]);
            return new int[]{ymd[0], ymd[1], ymd[2], dow, (int) (sec / 3600), (int) ((sec % 3600) / 60), (int) (sec % 60)};
        }
        Calendar c = GregorianCalendar.getInstance();
        int dow = c.get(Calendar.DAY_OF_WEEK) - 1; // Calendar 周日=1 → 0
        return new int[]{c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
                dow, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), c.get(Calendar.SECOND)};
    }
}