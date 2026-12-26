package io.github.hsdcy.gpsspeed;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;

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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
    public static volatile boolean clearStatsOnBoot = false;  // 旧选项：默认关闭；关闭时累计跨重启保留、本次行程自动归档
    public static volatile boolean autoArchive = false;       // F2：停车 10 分钟自动归档本次行程（默认关）
    public static volatile long utcEpoch = 0, timeMono = 0, lastFixMono = 0, lastNmeaMono = 0;
    private static volatile double utcEpochF = 0;
    public static volatile String lastNmea = "";

    // 本次行程
    public static volatile double maxSpeed = 0, tripM = 0, movingS = 0, gpsGapS = 0, tripWallS = 0;
    public static volatile int gpsGapCount = 0;
    // 累计（跨重启保留）
    public static volatile double totalM = 0, totalMovingS = 0;
    public static volatile int tripCount = 0;
    // 上次行程摘要
    public static volatile double lastTripM = 0, lastTripMovingS = 0, lastTripMaxSpeed = 0, lastTripGapS = 0, lastTripWallS = 0;
    public static volatile long lastTripEpoch = 0;
    private static boolean gapActive = false;
    private static long gapTickMono = 0, lastStatsSaveMono = 0;
    private static int statsSeq = 0;

    public static volatile int speedCompensation = 0;  // 固定偏移补偿 -5..+5 km/h
    public static volatile int speedScalePermille = 1000; // 比例补偿千分比 900..1100（1000=100.0% 不缩放）
    public static volatile int speedLimitKmh = 0;   // 0=关闭；超速提醒阈值 km/h
    public static volatile int alarmSound = 0;       // 超速报警音：0=蜂鸣脉冲（默认） / 1=语音播报 / 2=关闭
    public static volatile int filterMode = 0;      // 0 标准 / 1 平稳 / 2 灵敏
    public static volatile boolean nightDim = false; // 夜间柔和亮度
    public static volatile boolean autoNightDim = false; // F4：19:00–07:00 自动夜间亮度
    public static volatile int unitMode = 0;        // 0 km/h+km / 1 mph+mi / 2 knots+nmi
    public static volatile boolean hudMirror = false; // HUD 镜像（挡风玻璃反射）
    public static volatile int themeEffect = 0;        // 主题效果：0 标准玻璃 / 1 霓虹辉光 / 2 极简哑光
    public static volatile int language = 0;          // 0 中文 / 1 English
    public static volatile boolean overSpeed = false;
    public static int timezone = 8;
    public static int timezoneOffsetSeconds = 8 * 3600;

    private static final ArrayList<Sat> satRaw = new ArrayList<>();
    private static final ArrayDeque<String> nmeaLog = new ArrayDeque<>();
    private static boolean emaValid = false, statValid = false;
    private static double ema = 0;
    private static long lastStatMono = 0, lastSpeedMono = 0, lastRmcSpeedMono = 0, lastSpeedNmeaMono = 0;
    private static long overSpeedPendingSince = 0, parkedSinceMono = 0;
    private static long lastGsvMono = 0, lastUsedMono = 0, lastGgaMono = 0;
    private static final ExecutorService STATS_WRITER = Executors.newSingleThreadExecutor();
    private static long lastPosMono = 0, lastCourseMono = 0;
    private static final int[] gsvView = new int[5];
    private static final long[] gsvTick = new long[5];
    private static boolean gnssStatusActive = false;
    private static SharedPreferences prefs;
    private static File statsDir;

    private static final int STATS_MAGIC = 0x54524950; // "TRIP"
    private static final int STATS_VER = 3;
    private static final int STATS_LEN = 124;
    private static final int HIST_MAGIC = 0x54534948; // "HIST"
    private static final int HIST_VER = 1;
    private static final int HIST_MAX = 5;
    private static final int HIST_LEN = 176; // 12 字节头 + 5×32 字节记录 + 4 字节 FNV-1a
    /* 行驶/静止落盘间隔（v2.2.1 起由 2s/10s 放宽，配合"无变化不写"降低闪存写入量） */
    private static final long FLUSH_MOVING_MS = 5000L;
    private static final long FLUSH_IDLE_MS = 15000L;
    /* 双槽交替：0 = stats.dat，1 = stats.bak；只在另一槽原地覆写，避免删除+两次改名 */
    private static int lastSlot = 0;
    private static byte[] lastBuf = null;
    private static final ArrayList<HistEntry> hist = new ArrayList<>();

    /** 最近行程摘要（history.dat，最多 5 条，最新在前） */
    public static class HistEntry {
        public double maxSpeed, m, movingS, epoch;
    }

    private static long now() { return SystemClock.elapsedRealtime(); }

    public static void init(Context ctx) {
        if (prefs != null) return;
        Context app = ctx.getApplicationContext();
        prefs = app.getSharedPreferences("gpsspeed", Context.MODE_PRIVATE);
        statsDir = app.getFilesDir();
        timezoneOffsetSeconds = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 1000;
        timezone = timezoneOffsetSeconds / 3600;
        speedLimitKmh = prefs.getInt("speed_limit_kmh", 0);
        if (speedLimitKmh < 0 || speedLimitKmh > 200) speedLimitKmh = 0;
        alarmSound = prefs.getInt("alarm_sound", 0);
        if (alarmSound < 0 || alarmSound > 2) alarmSound = 0;
        filterMode = prefs.getInt("filter_mode", 0);
        if (filterMode < 0 || filterMode > 2) filterMode = 0;
        speedCompensation = prefs.getInt("speed_compensation", 0);
        if (speedCompensation < -5) speedCompensation = -5;
        if (speedCompensation > 5) speedCompensation = 5;
        speedScalePermille = prefs.getInt("speed_scale_permille", 1000);
        if (speedScalePermille < 900 || speedScalePermille > 1100) speedScalePermille = 1000;
        nightDim = prefs.getBoolean("night_dim", false);
        autoNightDim = prefs.getBoolean("auto_night_dim", false);
        autoArchive = prefs.getBoolean("auto_archive", false);
        unitMode = prefs.getInt("unit_mode", 0);
        if (unitMode < 0 || unitMode > 2) unitMode = 0;
        hudMirror = prefs.getBoolean("hud_mirror", false);
        themeEffect = prefs.getInt("theme_effect", 0);
        if (themeEffect < 0 || themeEffect > 2) themeEffect = 0;
        language = prefs.getInt("language", 0);
        if (language != 0 && language != 1) language = 0;
        // v3 迁移：默认改为跨重启保留累计统计，仅本次行程自动归档
        try {
            if (!prefs.getBoolean("stats_v3_migrated", false)) {
                prefs.edit().putBoolean("clear_stats_on_boot", false).putBoolean("stats_v3_migrated", true).apply();
            }
        } catch (Throwable ignored) { }
        clearStatsOnBoot = prefs.getBoolean("clear_stats_on_boot", false);
        // B6：优先用 BOOT_COUNT 判定重启（手动校时不会误触发）；API<24 用 elapsedRealtime 回退
        int bootCount = -1;
        try { bootCount = Settings.Global.getInt(app.getContentResolver(), Settings.Global.BOOT_COUNT, -1); } catch (Throwable ignored) { }
        int savedBootCount = prefs.getInt("boot_count", -1);
        long elapsedNow = SystemClock.elapsedRealtime();
        long savedElapsed = prefs.getLong("boot_elapsed_ms", 0L);
        boolean rebooted;
        if (savedBootCount > 0 && bootCount > 0) rebooted = (bootCount != savedBootCount);
        else rebooted = (savedElapsed > 0 && elapsedNow + 30000L < savedElapsed);
        try { prefs.edit().putInt("boot_count", bootCount).putLong("boot_elapsed_ms", elapsedNow).apply(); } catch (Throwable ignored) { }
        synchronized (LOCK) {
            StatsRec rec = loadBestLocked();
            if (rec == null) {
                // 兼容极早期 SharedPreferences 数据
                maxSpeed = prefs.getFloat("max_speed", 0f);
                tripM = prefs.getFloat("trip_m", 0f);
                movingS = prefs.getFloat("moving_s", 0f);
                if (Float.isNaN((float) maxSpeed) || maxSpeed < 0 || maxSpeed > 400) maxSpeed = 0;
                if (Float.isNaN((float) tripM) || tripM < 0 || tripM > 1e9) tripM = 0;
                if (Float.isNaN((float) movingS) || movingS < 0 || movingS > 1e9) movingS = 0;
                totalM = tripM; totalMovingS = movingS; statsSeq = 0;
                saveStatsLocked();
            }
            loadHistoryLocked();
            if (rebooted) {
                if (clearStatsOnBoot) {
                    // 旧选项：断电/重启后全部清零
                    resetAllLocked();
                } else {
                    archiveTripLocked(true);   // 上次行程归档，然后开始新行程
                }
                saveStatsLocked();
                mirrorLegacyLocked();
            }
            lastStatsSaveMono = now();
        }
    }

    private static class StatsRec {
        int seq, tripCount, gpsGapCount;
        double maxSpeed, tripM, movingS, gpsGapS, tripWallS;
        double totalM, totalMovingS;
        double lastTripM, lastTripMovingS, lastTripMaxSpeed, lastTripGapS, lastTripWallS;
        long lastTripEpoch;
    }

    private static StatsRec captureLocked() {
        StatsRec r = new StatsRec();
        r.seq = statsSeq;
        r.tripCount = tripCount;
        r.maxSpeed = maxSpeed; r.tripM = tripM; r.movingS = movingS;
        r.gpsGapS = gpsGapS; r.tripWallS = tripWallS; r.gpsGapCount = gpsGapCount;
        r.totalM = totalM; r.totalMovingS = totalMovingS;
        r.lastTripM = lastTripM; r.lastTripMovingS = lastTripMovingS; r.lastTripMaxSpeed = lastTripMaxSpeed;
        r.lastTripGapS = lastTripGapS; r.lastTripWallS = lastTripWallS; r.lastTripEpoch = lastTripEpoch;
        return r;
    }

    private static void applyLocked(StatsRec r) {
        statsSeq = r.seq; tripCount = r.tripCount; maxSpeed = r.maxSpeed; tripM = r.tripM; movingS = r.movingS;
        gpsGapS = r.gpsGapS; tripWallS = r.tripWallS; gpsGapCount = r.gpsGapCount;
        totalM = r.totalM; totalMovingS = r.totalMovingS;
        lastTripM = r.lastTripM; lastTripMovingS = r.lastTripMovingS; lastTripMaxSpeed = r.lastTripMaxSpeed;
        lastTripGapS = r.lastTripGapS; lastTripWallS = r.lastTripWallS; lastTripEpoch = r.lastTripEpoch;
    }

    public static void setSpeedLimitKmh(int v) {
        if (v < 0 || v > 200) v = 0;
        speedLimitKmh = v;
        if (prefs != null) prefs.edit().putInt("speed_limit_kmh", v).apply();
    }

    public static void setAlarmSound(int v) {
        if (v < 0 || v > 2) v = 0;
        alarmSound = v;
        if (prefs != null) prefs.edit().putInt("alarm_sound", v).apply();
    }

    public static void setFilterMode(int v) {
        if (v < 0 || v > 2) v = 0;
        filterMode = v;
        if (prefs != null) prefs.edit().putInt("filter_mode", v).apply();
    }

    public static void setSpeedCompensation(int v) {
        if (v < -5) v = -5;
        if (v > 5) v = 5;
        speedCompensation = v;
        if (prefs != null) prefs.edit().putInt("speed_compensation", v).apply();
    }

    /** 比例补偿：千分比 900..1100，例如 1005 = +0.5%，995 = -0.5% */
    public static void setSpeedScalePermille(int v) {
        if (v < 900) v = 900;
        if (v > 1100) v = 1100;
        speedScalePermille = v;
        if (prefs != null) prefs.edit().putInt("speed_scale_permille", v).apply();
    }

    public static void setNightDim(boolean on) {
        nightDim = on;
        if (prefs != null) prefs.edit().putBoolean("night_dim", on).apply();
    }

    public static void setAutoNightDim(boolean on) {
        autoNightDim = on;
        if (prefs != null) prefs.edit().putBoolean("auto_night_dim", on).apply();
    }

    /** 当前本地时间是否在自动夜间时段（19:00–07:00） */
    public static boolean isAutoNightNow() {
        int h = GregorianCalendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return h >= 19 || h < 7;
    }

    /** 实际生效的夜间亮度：手动开启优先；否则自动时段且开关开启时生效 */
    public static boolean effectiveNightDim() {
        return nightDim || (autoNightDim && isAutoNightNow());
    }

    public static void setAutoArchive(boolean on) {
        autoArchive = on;
        if (prefs != null) prefs.edit().putBoolean("auto_archive", on).apply();
    }

    public static void setUnitMode(int v) {
        if (v < 0 || v > 2) v = 0;
        unitMode = v;
        if (prefs != null) prefs.edit().putInt("unit_mode", v).apply();
    }

    public static void setHudMirror(boolean on) {
        hudMirror = on;
        if (prefs != null) prefs.edit().putBoolean("hud_mirror", on).apply();
    }

    /** 主题效果：0 标准玻璃 / 1 霓虹辉光 / 2 极简哑光 */
    public static void setThemeEffect(int v) {
        if (v < 0 || v > 2) v = 0;
        themeEffect = v;
        if (prefs != null) prefs.edit().putInt("theme_effect", v).apply();
    }

    public static void setLanguage(int v) {
        language = (v == 1) ? 1 : 0;
        if (prefs != null) prefs.edit().putInt("language", language).apply();
    }

    /** 按当前语言返回中文或英文 */
    public static String t(String zh, String en) {
        return language == 1 ? en : zh;
    }

    public static double convSpeed(double kmh) {
        return unitMode == 1 ? kmh * 0.621371192 : (unitMode == 2 ? kmh / 1.852 : kmh);
    }
    public static double convDistKm(double km) {
        return unitMode == 1 ? km * 0.621371192 : (unitMode == 2 ? km * 0.539956803 : km);
    }
    public static String speedUnitLabel() {
        return unitMode == 1 ? "MPH" : (unitMode == 2 ? "KN" : "KM/H");
    }
    public static String distUnitLabel() {
        return unitMode == 1 ? "MI" : (unitMode == 2 ? "NM" : "KM");
    }

    /** 设置“断电/重启后清零累计统计”（旧选项），并记录当前启动时刻用于下次重启检测 */
    public static void setClearStatsOnBoot(boolean on) {
        clearStatsOnBoot = on;
        if (prefs != null) prefs.edit().putBoolean("clear_stats_on_boot", on).apply();
    }

    private static int fnv1a(byte[] d, int len) {
        int h = 0x811c9dc5;
        for (int i = 0; i < len; i++) {
            h ^= (d[i] & 0xFF);
            h *= 0x01000193;
        }
        return h;
    }

    private static boolean badNum(double v, double max) {
        return Double.isNaN(v) || Double.isInfinite(v) || v < 0 || v > max;
    }

    private static StatsRec readStatsFile(File f) {
        if (f == null || !f.isFile()) return null;
        long len = f.length();
        if (len != STATS_LEN && len != 24) return null;
        byte[] buf = new byte[(int) len];
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            int off = 0, n;
            while (off < buf.length && (n = in.read(buf, off, buf.length - off)) > 0) off += n;
            if (off != buf.length) return null;
        } catch (Throwable e) {
            return null;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) { }
        }
        ByteBuffer bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
        int magic = bb.getInt(0), ver = bb.getInt(4);
        if (magic != STATS_MAGIC) return null;
        if (len == 24 && ver == 2) {
            // 旧版 v2 24 字节：仅本次最高/里程/时间
            int sum = bb.getInt(20);
            if (sum != fnv1a(buf, 20)) return null;
            float mx = bb.getFloat(8), tm = bb.getFloat(12), ms = bb.getFloat(16);
            if (Float.isNaN(mx) || Float.isNaN(tm) || Float.isNaN(ms) || Float.isInfinite(mx) || Float.isInfinite(tm) || Float.isInfinite(ms)) return null;
            if (mx < 0 || mx > 400 || tm < 0 || tm > 1e9f || ms < 0 || ms > 1e9f) return null;
            StatsRec r = new StatsRec();
            r.seq = 0; r.maxSpeed = mx; r.tripM = tm; r.movingS = ms;
            r.totalM = tm; r.totalMovingS = ms;
            return r;
        }
        if (len != STATS_LEN || ver != STATS_VER) return null;
        int sum = bb.getInt(120);
        if (sum != fnv1a(buf, 120)) return null;
        StatsRec r = new StatsRec();
        r.seq = bb.getInt(8); r.tripCount = bb.getInt(12);
        float mx = bb.getFloat(16), lmx = bb.getFloat(20);
        r.gpsGapCount = bb.getInt(24);
        r.maxSpeed = mx; r.lastTripMaxSpeed = lmx;
        r.tripM = bb.getDouble(32); r.movingS = bb.getDouble(40); r.gpsGapS = bb.getDouble(48); r.tripWallS = bb.getDouble(56);
        r.totalM = bb.getDouble(64); r.totalMovingS = bb.getDouble(72);
        r.lastTripM = bb.getDouble(80); r.lastTripMovingS = bb.getDouble(88); r.lastTripWallS = bb.getDouble(96); r.lastTripGapS = bb.getDouble(104);
        r.lastTripEpoch = bb.getLong(112);
        if (Float.isNaN(mx) || Float.isNaN(lmx) || Float.isInfinite(mx) || Float.isInfinite(lmx)) return null;
        if (mx < 0 || mx > 400 || lmx < 0 || lmx > 400 || r.tripCount < 0 || r.gpsGapCount < 0 || r.seq < 0) return null;
        if (badNum(r.tripM, 1e12) || badNum(r.movingS, 1e12) || badNum(r.gpsGapS, 1e12) || badNum(r.tripWallS, 1e12)
                || badNum(r.totalM, 1e15) || badNum(r.totalMovingS, 1e15) || badNum(r.lastTripM, 1e12)
                || badNum(r.lastTripMovingS, 1e12) || badNum(r.lastTripWallS, 1e12) || badNum(r.lastTripGapS, 1e12)) return null;
        return r;
    }

    /** 读取 stats.dat / stats.bak / stats.tmp 中序号最大且校验通过的一份；损坏自动回退并重建 */
    private static StatsRec loadBestLocked() {
        if (statsDir == null) return null;
        File dat = new File(statsDir, "stats.dat");
        File bak = new File(statsDir, "stats.bak");
        File tmp = new File(statsDir, "stats.tmp");
        StatsRec best = null, r;
        File bestFile = null;
        for (File f : new File[]{dat, bak, tmp}) {
            r = readStatsFile(f);
            if (r != null && (best == null || r.seq > best.seq)) { best = r; bestFile = f; }
        }
        if (best == null) return null;
        applyLocked(best);
        lastSlot = (bestFile == bak) ? 1 : (bestFile == dat ? 0 : 1);
        lastBuf = null;
        if (bestFile != dat) saveStatsLocked(); // 用最新恢复数据重建主文件（写入另一槽）
        return best;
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

    /** 两份数据除序号外是否完全一致（一致即无需落盘，静止/怠速时写入量归零） */
    private static boolean sameExceptSeq(byte[] a, byte[] b) {
        if (a == null || b == null || a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) {
            if (i >= 8 && i < 12) continue;         // 跳过 seq
            if (i >= 120 && i < 124) continue;      // 跳过随 seq 变化的 FNV 校验
            if (a[i] != b[i]) return false;
        }
        return true;
    }

    /**
     * 断电安全保存 v3（v2.2.1 起双槽原地覆写）：
     * 数据无变化直接返回；否则把带新序号的 124 字节写进"另一个槽"（stats.dat / stats.bak 交替）并 fsync。
     * 任一时刻两份中至少一份是新的，断电最坏只丢最近一次未写的数据；不再删除文件、也不再改名。
     */
    private static void saveStatsLocked() {
        if (statsDir == null) return;
        try {
            int seq = statsSeq + 1;
            byte[] buf = new byte[STATS_LEN];
            ByteBuffer bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
            bb.putInt(0, STATS_MAGIC);
            bb.putInt(4, STATS_VER);
            bb.putInt(8, seq);
            bb.putInt(12, tripCount);
            bb.putFloat(16, (float) maxSpeed);
            bb.putFloat(20, (float) lastTripMaxSpeed);
            bb.putInt(24, gpsGapCount);
            bb.putInt(28, 0);
            bb.putDouble(32, tripM);
            bb.putDouble(40, movingS);
            bb.putDouble(48, gpsGapS);
            bb.putDouble(56, tripWallS);
            bb.putDouble(64, totalM);
            bb.putDouble(72, totalMovingS);
            bb.putDouble(80, lastTripM);
            bb.putDouble(88, lastTripMovingS);
            bb.putDouble(96, lastTripWallS);
            bb.putDouble(104, lastTripGapS);
            bb.putLong(112, lastTripEpoch);
            bb.putInt(120, fnv1a(buf, 120));
            if (sameExceptSeq(buf, lastBuf)) return;          // 无变化：不落盘
            int slot = (lastSlot == 0) ? 1 : 0;
            final File target = new File(statsDir, slot == 0 ? "stats.dat" : "stats.bak");
            final byte[] data = buf;
            if (STATS_WRITER.isShutdown()) return;
            statsSeq = seq;
            lastSlot = slot;
            lastBuf = buf;
            // 写文件 + fsync 放到独立单线程执行器，避免在 LOCK 内阻塞界面刷新与 NMEA 回调
            STATS_WRITER.execute(new Runnable() {
                @Override public void run() {
                    try { writeStatsFile(target, data); } catch (Throwable ignored) { }
                }
            });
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

    /** 运动时每 5 秒、静止时每 15 秒落盘一次；数据无变化直接跳过（不产生空写） */
    private static void maybeSaveLocked(long t) {
        if (statsDir == null) return;
        boolean moving = fix && speedDisp >= 1.0;
        long interval = moving ? FLUSH_MOVING_MS : FLUSH_IDLE_MS;
        if (lastStatsSaveMono == 0 || t - lastStatsSaveMono >= interval) {
            saveStatsLocked();
            lastStatsSaveMono = t;
        }
    }

    public static void saveStats() {
        if (prefs == null) return;
        synchronized (LOCK) {
            saveStatsLocked();
            lastStatsSaveMono = now();
        }
    }

    /** 仅归档/清零等低频事件才镜像旧键（v2.2.1 起不再每次落盘都重写 SharedPreferences） */
    private static void mirrorLegacyLocked() {
        if (prefs == null) return;
        try {
            prefs.edit()
                .putFloat("max_speed", (float) maxSpeed)
                .putFloat("trip_m", (float) tripM)
                .putFloat("moving_s", (float) movingS)
                .apply();
        } catch (Throwable ignored) { }
    }

    private static void resetTripFieldsLocked() {
        maxSpeed = 0; tripM = 0; movingS = 0; gpsGapS = 0; gpsGapCount = 0; tripWallS = 0;
        emaValid = false; statValid = false; lastStatMono = 0; lastSpeedMono = 0; lastRmcSpeedMono = 0;
        lastSpeedNmeaMono = 0; gapActive = false; speedDisp = 0; speedKmh = 0;
        overSpeed = false; overSpeedPendingSince = 0; parkedSinceMono = 0;
    }

    private static void resetAllLocked() {
        resetTripFieldsLocked();
        totalM = 0; totalMovingS = 0; tripCount = 0;
        lastTripM = 0; lastTripMovingS = 0; lastTripMaxSpeed = 0; lastTripGapS = 0; lastTripWallS = 0; lastTripEpoch = 0;
        hist.clear(); saveHistoryLocked();
    }

    /** 把本次行程归档为“上次行程”，然后开启新行程；累计里程/时间保留 */
    private static void archiveTripLocked(boolean onlyIfMeaningful) {
        boolean meaningful = tripM > 5.0 || movingS > 2.0 || maxSpeed > 1.0;
        if (!onlyIfMeaningful || meaningful) {
            if (meaningful) {
                lastTripM = tripM; lastTripMovingS = movingS; lastTripMaxSpeed = maxSpeed;
                lastTripGapS = gpsGapS; lastTripWallS = tripWallS;
                lastTripEpoch = System.currentTimeMillis();
                tripCount++;
                pushHistoryLocked(maxSpeed, tripM, movingS, lastTripEpoch);
                saveHistoryLocked();
            }
        }
        resetTripFieldsLocked();
    }

    public static void archiveTripNow() {
        synchronized (LOCK) { archiveTripLocked(false); saveStatsLocked(); mirrorLegacyLocked(); lastStatsSaveMono = now(); }
    }

    /** 清零本次行程（保留累计） */
    public static void resetTrip() {
        synchronized (LOCK) { resetTripFieldsLocked(); saveStatsLocked(); mirrorLegacyLocked(); lastStatsSaveMono = now(); }
    }

    /** 清零累计里程/累计时间/行程次数/上次行程（保留正在进行的本次行程） */
    public static void resetTotal() {
        synchronized (LOCK) {
            totalM = 0; totalMovingS = 0; tripCount = 0;
            lastTripM = 0; lastTripMovingS = 0; lastTripMaxSpeed = 0; lastTripGapS = 0; lastTripWallS = 0; lastTripEpoch = 0;
            hist.clear(); saveHistoryLocked();
            saveStatsLocked(); mirrorLegacyLocked(); lastStatsSaveMono = now();
        }
    }

    /** 兼容旧调用：清零全部统计 */
    public static void resetStats() {
        synchronized (LOCK) { resetAllLocked(); saveStatsLocked(); lastStatsSaveMono = now(); }
    }

    // ---------------- 最近 5 次行程 history.dat（独立文件，不改动 stats.dat v3 结构） ----------------
    private static void pushHistoryLocked(double max, double m, double moving, double epoch) {
        HistEntry h = new HistEntry();
        h.maxSpeed = max; h.m = m; h.movingS = moving; h.epoch = epoch;
        hist.add(0, h);
        while (hist.size() > HIST_MAX) hist.remove(hist.size() - 1);
    }

    private static boolean badHistNum(double v, double max) {
        return Double.isNaN(v) || Double.isInfinite(v) || v < 0 || v > max;
    }

    /** 最近行程快照（最新在前）；拷贝返回避免 UI 与后台线程竞争 */
    public static ArrayList<HistEntry> getHistory() {
        ArrayList<HistEntry> out = new ArrayList<>();
        synchronized (LOCK) {
            for (int i = 0; i < hist.size(); i++) {
                HistEntry s = hist.get(i), c = new HistEntry();
                c.maxSpeed = s.maxSpeed; c.m = s.m; c.movingS = s.movingS; c.epoch = s.epoch;
                out.add(c);
            }
        }
        return out;
    }

    private static void saveHistoryLocked() {
        if (statsDir == null) return;
        try {
            byte[] buf = new byte[HIST_LEN];
            ByteBuffer bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
            int n = Math.min(hist.size(), HIST_MAX);
            bb.putInt(0, HIST_MAGIC); bb.putInt(4, HIST_VER); bb.putInt(8, n);
            for (int i = 0; i < n; i++) {
                HistEntry h = hist.get(i);
                int off = 12 + i * 32;
                bb.putDouble(off, h.maxSpeed); bb.putDouble(off + 8, h.m);
                bb.putDouble(off + 16, h.movingS); bb.putDouble(off + 24, h.epoch);
            }
            bb.putInt(172, fnv1a(buf, 172));
            File f = new File(statsDir, "history.dat");
            if (STATS_WRITER.isShutdown()) return;
            final byte[] data = buf;
            STATS_WRITER.execute(new Runnable() {
                @Override public void run() {
                    try { writeStatsFile(f, data); } catch (Throwable ignored) { }
                }
            });
        } catch (Throwable ignored) { }
    }

    private static void loadHistoryLocked() {
        hist.clear();
        File f = statsDir == null ? null : new File(statsDir, "history.dat");
        if (f != null && f.isFile() && f.length() == HIST_LEN) {
            byte[] buf = new byte[HIST_LEN];
            FileInputStream in = null;
            try {
                in = new FileInputStream(f);
                int off = 0, n;
                while (off < buf.length && (n = in.read(buf, off, buf.length - off)) > 0) off += n;
                if (off == buf.length) {
                    ByteBuffer bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
                    int magic = bb.getInt(0), ver = bb.getInt(4), cnt = bb.getInt(8), sum = bb.getInt(172);
                    if (magic == HIST_MAGIC && ver == HIST_VER && cnt >= 0 && cnt <= HIST_MAX && sum == fnv1a(buf, 172)) {
                        for (int i = 0; i < cnt; i++) {
                            int o = 12 + i * 32;
                            double mx = bb.getDouble(o), m = bb.getDouble(o + 8), mv = bb.getDouble(o + 16), ep = bb.getDouble(o + 24);
                            if (badHistNum(mx, 400) || badHistNum(m, 1e12) || badHistNum(mv, 1e12) || badHistNum(ep, 4e9)) break;
                            HistEntry h = new HistEntry();
                            h.maxSpeed = mx; h.m = m; h.movingS = mv; h.epoch = ep;
                            hist.add(h);
                        }
                    }
                }
            } catch (Throwable ignored) { }
            finally { try { if (in != null) in.close(); } catch (Throwable ignored) { } }
        }
        // 首次从 v2.3.3 升级：若已有“上次行程”但还没有 history.dat，则补一条历史
        if (hist.isEmpty() && (lastTripM > 0.5 || lastTripMovingS > 0.5 || lastTripMaxSpeed > 0.5)) {
            pushHistoryLocked(lastTripMaxSpeed, lastTripM, lastTripMovingS, lastTripEpoch > 0 ? lastTripEpoch : System.currentTimeMillis());
            saveHistoryLocked();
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
        overSpeed = false;
        overSpeedPendingSince = 0;
        emaValid = false;
        statValid = false;
        lastSpeedMono = 0;
        lastRmcSpeedMono = 0;
        lastSpeedNmeaMono = 0;
    }

    /** 瞬态无定位：只结束当前显示，保留 EMA，避免速度归零后从 0 重新爬升造成迟滞 */
    private static void clearFixTransient() {
        fix = false;
        speedDisp = 0;
        speedKmh = 0;
        overSpeed = false;
        overSpeedPendingSince = 0;
        statValid = false;
        lastSpeedMono = 0;
        lastRmcSpeedMono = 0;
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
        // 合理性过滤：NaN / 负值 / 明显不可能的 GPS 跳点（>400 km/h）不进入速度、最高与里程统计
        if (Double.isNaN(kmh) || Double.isInfinite(kmh) || kmh < 0 || kmh > 400.0) return;
        if (!emaValid) { ema = kmh; emaValid = true; }
        else if (filterMode == 2) {
            ema = kmh;   // 灵敏：直接使用最新样本
        } else {
            // 与 WinCE 同步：1Hz 低采样率下标准模式直接采用最新速度，不叠加约 1 秒的滤波迟滞；
            // 高采样率（10Hz）下标准模式仅保留约 0.05s 极轻滤波，平稳模式 0.35s
            double dt = lastSpeedMono > 0 ? (double) (t - lastSpeedMono) / 1000.0 : 1.0;
            if (dt < 0.05) dt = 0.05;
            if (dt > 1.5) dt = 1.5;
            if (filterMode != 1 && dt >= 0.45) {
                ema = kmh;
            } else {
                double tau = (filterMode == 1) ? 0.35 : 0.05;
                double snap = (filterMode == 1) ? 8.0 : 4.0;
                double alpha = dt / (dt + tau);
                double diff = kmh - ema;
                if (diff >= snap || diff <= -snap) alpha = (filterMode == 1) ? 0.92 : 1.0;
                ema += diff * alpha;
            }
        }
        lastSpeedMono = t;

        double disp = (ema >= 1.0) ? (ema * (speedScalePermille / 1000.0) + (double) speedCompensation) : 0.0;
        if (disp < 0) disp = 0;
        if (disp > 400.0) disp = 400.0;   // 与 stats.dat 读取校验上限一致，避免整份统计被判无效
        // 超速提醒：持续超过限速+2 ≥1 秒才触发；低于限速-2 才解除（±2 滞回 + 1s 去抖）
        if (speedLimitKmh > 0) {
            if (disp > speedLimitKmh + 2.0) {
                if (!overSpeed) {
                    if (overSpeedPendingSince == 0) overSpeedPendingSince = t;
                    else if (t - overSpeedPendingSince >= 1000L) overSpeed = true;
                }
            } else if (disp < speedLimitKmh - 2.0) {
                overSpeed = false; overSpeedPendingSince = 0;
            } else if (!overSpeed) {
                overSpeedPendingSince = 0;
            }
        } else {
            overSpeed = false; overSpeedPendingSince = 0;
        }

        if (statValid) {
            double dt = (double) (t - lastStatMono) / 1000.0;
            if (dt > 0.05 && dt < 5.0) {
                double dm = disp * dt / 3.6;
                tripM += dm; totalM += dm; tripWallS += dt;
                if (disp >= 1.0) { movingS += dt; totalMovingS += dt; }
            }
        }
        lastStatMono = t;
        statValid = true;

        if (disp > maxSpeed) maxSpeed = disp;
        speedKmh = kmh;
        speedDisp = disp;
        lastFixMono = t;
        fix = true;
        maybeSaveLocked(t);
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
                    boolean hasSpd = !tok[7].isEmpty();
                    double kmh = hasSpd ? atof(tok[7]) * 1.852 : 0;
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
                            if (hh >= 0 && hh < 24 && mi >= 0 && mi < 60 && ss >= 0 && ss <= 60
                                    && mo >= 1 && mo <= 12 && dd >= 1 && dd <= 31) {
                                long ep = Astro.epochFromCivil(year, mo, dd, hh, mi, ss);
                                utcEpoch = ep;
                                utcEpochF = (double) ep + (secD - (double) ss);
                                timeMono = t;
                                hasTime = true;
                            }
                        } catch (Exception ignored) { }
                    }
                    if (hasSpd) {
                        updateSpeedStats(kmh, t);
                        lastRmcSpeedMono = t;
                        lastSpeedNmeaMono = t;
                    } else {
                        lastFixMono = t;
                        fix = true;
                    }
                } else {
                    clearFixTransient();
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
                    lastFixMono = t;
                    fix = true;
                } else {
                    clearFixTransient();
                    satsUsed = 0;
                }
                // GGA 时间兜底：只要已有过日期（RMC/ZDA），即使 RMC 缺失或延迟也用 GGA 每秒刷新 GPS 时间
                try {
                    String ts = tok[1];
                    if (ts.length() >= 6 && hasTime && utcEpoch > 0) {
                        int hh = Integer.parseInt(ts.substring(0, 2));
                        int mi = Integer.parseInt(ts.substring(2, 4));
                        double secD = Double.parseDouble(ts.substring(4));
                        int ss = (int) secD;
                        if (hh >= 0 && hh < 24 && mi >= 0 && mi < 60 && ss >= 0 && ss <= 60) {
                            long day = utcEpoch / 86400L;
                            long oldTod = utcEpoch % 86400L;
                            long newTod = (long) hh * 3600L + mi * 60L + ss;
                            if (oldTod - newTod > 43200L) day += 1;
                            else if (newTod - oldTod > 43200L) day -= 1;
                            long ep = day * 86400L + newTod;
                            utcEpoch = ep;
                            utcEpochF = (double) ep + (secD - (double) ss);
                            timeMono = t;
                            hasTime = true;
                        }
                    }
                } catch (Exception ignored) { }
            } else if (type.equals("VTG") && nt >= 8) {
                if (fix) {
                    double kmh = 0;
                    boolean spdOk = false;
                    if (!tok[5].isEmpty()) { kmh = atof(tok[5]); spdOk = true; } // 字段 5 已是 km/h
                    else if (!tok[3].isEmpty()) { kmh = atof(tok[3]) * 1.852; spdOk = true; } // 字段 3 为 knots
                    if (!tok[1].isEmpty()) { course = atof(tok[1]); lastCourseMono = t; }
                    if (spdOk && !(kmh >= 0.0 && kmh <= 400.0)) spdOk = false;
                    if (spdOk && (lastRmcSpeedMono == 0 || t - lastRmcSpeedMono > 300)) {
                        updateSpeedStats(kmh, t);
                        lastSpeedNmeaMono = t;
                    } else if (spdOk) {
                        // 同 burst 内 VTG km/h 精度高于 RMC knots：直接刷新显示，不重复累计里程
                        speedKmh = kmh;
                        double d = (kmh >= 1.0) ? (kmh * (speedScalePermille / 1000.0) + (double) speedCompensation) : 0.0;
                        if (d < 0) d = 0;
                        if (d > 400.0) d = 400.0;
                        speedDisp = d;
                        lastSpeedNmeaMono = t;
                    }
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
                // GSA 每条仅描述单一星座（多系统接收机可能各发一条）：不用它清/置全局 fix，
                // 避免某星座 mode=1 时误清另一系统的有效定位；失效交给 RMC V / GGA 0 / 3 秒超时
            } else if (type.equals("ZDA") && nt >= 5) {
                // $GPZDA,hhmmss.ss,dd,mm,yyyy,ll,ll
                try {
                    String ts = tok[1];
                    if (ts.length() >= 6) {
                        int hh = Integer.parseInt(ts.substring(0, 2));
                        int mi = Integer.parseInt(ts.substring(2, 4));
                        double secD = Double.parseDouble(ts.substring(4));
                        int ss = (int) secD;
                        int dd = atoi(tok[2]);
                        int mo = atoi(tok[3]);
                        int yy = atoi(tok[4]);
                        if (hh >= 0 && hh < 24 && mi >= 0 && mi < 60 && ss >= 0 && ss <= 60
                                && yy >= 1980 && yy <= 2200 && mo >= 1 && mo <= 12 && dd >= 1 && dd <= 31) {
                            long ep = Astro.epochFromCivil(yy, mo, dd, hh, mi, ss);
                            utcEpoch = ep;
                            utcEpochF = (double) ep + (secD - (double) ss);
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
            boolean nmeaSpeedFresh = lastSpeedNmeaMono != 0 && (t - lastSpeedNmeaMono) <= 1500;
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
            if (nmeaSpeedFresh) {
                // NMEA 速度语句（RMC 有速度 / VTG）正在刷新：只补全定位状态，避免重复累计里程
                if (!fix) { fix = true; lastFixMono = t; }
            } else {
                // 仅 GGA/GSV 或 NMEA 无速度字段时，使用 Location 速度兜底
                updateSpeedStats(spdKmh < 0 ? 0 : spdKmh, t);
            }
        }
    }

    /** 每 100ms 由界面调用：维护 fix 3 秒超时、GPS 丢失统计、卫星数据 8 秒过期、周期落盘 */
    public static void tick() {
        long t = now();
        synchronized (LOCK) {
            if (fix && (t - lastFixMono) > 3000) clearMotion();
            // GPS 丢失：冻结里程/移动时间，单独累计丢失次数与秒数
            if (lastFixMono > 0 && !fix && (tripM > 1.0 || movingS > 0.5)) {
                if ((t - lastFixMono) > 3000) {
                    if (!gapActive) {
                        gapActive = true;
                        gpsGapCount++;
                        gapTickMono = t;
                    } else {
                        double dg = (double) (t - gapTickMono) / 1000.0;
                        if (dg > 0.0 && dg < 2.0) gpsGapS += dg;
                        gapTickMono = t;
                    }
                    maybeSaveLocked(t);
                }
            } else if (fix) {
                gapActive = false;
            }
            if (gnssStatusActive) {
                if (lastGsvMono != 0 && (t - lastGsvMono) > 8000) satsView = 0;
            } else {
                gsvRefresh(t);
            }
            if (lastUsedMono != 0 && (t - lastUsedMono) > 8000) satsUsed = 0;
            // F2：可选“停车 10 分钟自动归档本次行程”（默认关闭；只在有有效行程时触发一次）
            if (autoArchive && (tripM > 5.0 || movingS > 2.0 || maxSpeed > 1.0)) {
                if (fix && speedDisp >= 1.0) {
                    parkedSinceMono = 0;
                } else if (parkedSinceMono == 0) {
                    parkedSinceMono = t;
                } else if (t - parkedSinceMono >= 10L * 60L * 1000L) {
                    archiveTripLocked(false);
                    saveStatsLocked();
                    mirrorLegacyLocked();
                    lastStatsSaveMono = t;
                }
            } else {
                parkedSinceMono = 0;
            }
            maybeSaveLocked(t);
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
        boolean ht;
        long ue, tm;
        double uef;
        synchronized (LOCK) {
            ht = hasTime; ue = utcEpoch; uef = utcEpochF; tm = timeMono;
        }
        if (ht && ue > 0) {
            double base = uef > 0 ? uef : (double) ue;
            double e = base + (double) (t - tm) / 1000.0 + (double) timezoneOffsetSeconds;
            long total = (long) Math.floor(e);   // 小数秒锚点向下取整：秒位与真实整秒对齐，不偏移 0.5s
            int days = (int) Math.floor(total / 86400.0);
            long sec = total - (long) days * 86400;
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