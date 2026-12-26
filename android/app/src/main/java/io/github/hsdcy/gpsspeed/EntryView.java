package io.github.hsdcy.gpsspeed;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.LinearGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.SoundPool;
import android.media.ToneGenerator;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.net.DhcpInfo;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.SupplicantState;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.Settings;
import android.telephony.CellSignalStrength;
import android.telephony.SignalStrength;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.MotionEvent;
import android.view.WindowInsets;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.io.FileFilter;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** 设置页：硬件信息 / 文件管理+文本查看 / GNSS检测(含在轨卫星与NMEA) / WiFi检测 / SIM卡检测 / 关于详情 */
public class EntryView extends View {
    public static final int W = 800, H = 480;
    public interface Listener {
        void onGoHomeDesktop();
        void onExitSettings();
        void onToast(String msg);
        void onRequestPerms(String[] perms, int requestCode);
    }

    static final int HOME = 0, HW = 1, FILES = 2, TEXT = 3, GNSS = 4, SAT = 5, NMEA = 6;
    static final int WIFI = 7, SIM = 8, ABOUT = 9, STATS = 10, ADV = 11;
    private static final int[] LIMIT_PRESETS = {0, 30, 40, 50, 60, 70, 80, 100, 120};
    private String advExportMsg = "";
    private boolean calibOpen = false;
    private boolean dispOpen = false;
    // 报警音试听（与主界面同一套闹钟通道 / raw 素材）
    private SoundPool auditionPool;
    private int auditionBeepId = 0, auditionVoiceId = 0, auditionVoiceEnId = 0, auditionStreamId = 0;
    private ToneGenerator auditionTone;
    private String fileQuery = "";
    private boolean fileMulti = false;
    private boolean longPressFired = false;
    private final ArrayList<FItem> fileSel = new ArrayList<>();
    private Runnable longPressRunnable;

    // 配色（深色设置页风格）
    static final int C_BG = 0xFF050B15, C_PANEL = 0xFF0A1626, C_ROW = 0xFF091321, C_BTN = 0xFF0D1B2C, C_BTNHI = 0xFF112A40;
    static final int C_FRAME = 0xFF2A5478, C_FRAME_D = 0xFF1A3046, C_ACCENT = 0xFF00C8DB, C_ACC_DIM = 0xFF007686;
    static final int C_TEXT = 0xFFE8F0F8, C_SUB = 0xFF96B0D6, C_LABEL = 0xFF547EA2, C_YEL = 0xFFF4CA40, C_GREEN = 0xFF48D080;
    static final int C_RED = 0xFFF05454, C_LINE = 0xFF182C40, C_TOPBAR = 0xFF070F1C;

    static final int F_TITLE = 0, F_BIG = 1, F_HEAD = 2, F_BODY = 3, F_SMALL = 4, F_CLOCK = 5, F_NUM24 = 6, F_NUM22 = 7, F_NUM18 = 8, F_TEXT = 9, F_TINY = 10;

    private Canvas fc;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint();
    private final Paint polyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private AAFont font;
    private Listener listener;
    // 系统矢量字体：用于任意文件名/路径/文本查看内容（AAFN 字库只覆盖界面固定文案）
    private final Paint sysBody = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sysSmall = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sysText = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int page = HOME;
    private int mode = Design.MODE_LEGACY, dw = 800, dh = 480;
    private Bitmap entryBg;
    private String entryBgKey = "";
    private final Paint bgPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint safeBgPaint = new Paint();
    private final RectF bgDst = new RectF();
    private float scale = 1f, offX = 0, offY = 0;
    private int insetL = 0, insetT = 0, insetR = 0, insetB = 0;
    private int entryBgTop = 0xFF081426, entryBgMid = 0xFF07111F, entryBgBot = 0xFF040912;
    private float downX = 0, downY = 0;
    private long lastTapT = 0;
    private boolean running = false;
    private int statsConfirm = 0;   // 0 无，1 清零本次，2 清零累计
    private int histIdx = 0;        // 上次行程卡片当前查看的历史行程索引
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (running) {
                if (page == HW) updateUptime();
                if (page == WIFI) loadWifi();
                if (page == SIM) loadSim();
                invalidate();
                handler.postDelayed(this, 1000);
            }
        }
    };

    // 硬件信息（丰富详情，12 项/页 × 3 页，2 列 × 6 行）
    private final ArrayList<String[]> hwItems = new ArrayList<>();
    private int hwPage = 0;
    private static final int HW_PER_PAGE = 12;

    // WiFi 检测（状态横幅 + 9 行）
    private final String[] wifiLab = {"无线状态", "网络名称", "信号质量", "频段协议", "链路速率",
            "IP / 网关", "DNS / 掩码", "MAC / 接口", "无线能力"};
    private final String[] wifiVal = new String[wifiLab.length];
    private String wifiStatus = "", wifiStatusRight = "";
    private int wifiStatusCol = C_LABEL;

    // SIM 卡检测（状态横幅 + 9 行）
    private final String[] simLab = {"SIM 卡状态", "SIM 运营商", "网络注册", "网络制式", "信号强度",
            "移动数据", "多卡订阅", "电话类型", "硬件特性"};
    private final String[] simVal = new String[simLab.length];
    private String simStatus = "", simStatusRight = "";
    private int simStatusCol = C_LABEL;

    // 关于详情（状态横幅 + 9 行）
    private final String[] aboutLab = {"应用名称", "当前版本", "应用包名", "适配平台", "界面主题", "核心功能", "隐私说明", "制作信息", "GitHub 仓库"};
    private final String[] aboutVal = new String[aboutLab.length];
    private String aboutStatus = "", aboutStatusRight = "";

    // 文件管理
    private static class FItem { String name; boolean isDir; long sizeBytes; File file; }
    private final ArrayList<FItem> files = new ArrayList<>();
    private File curDir;
    private boolean hadPublicAccess = false;
    private int fSel = -1, fTop = 0;
    private int sortMode = 0;
    private boolean showHidden = false;
    private String fileMsg = "";
    private static final int FILE_ROWS = 5, ROW_Y0 = 150, ROW_H = 42;
    private static final String[] SORT_LABEL = {"名称 ↑", "类型 ↑", "大小 ↓"};

    // 文本查看器
    private String textName = "", textEnc = "", textError = "", textRaw = "";
    private final ArrayList<String> textLines = new ArrayList<>();
    private int textTop = 0;
    private static final int TEXT_Y0 = 104, TEXT_LINE_H = 22;
    private long textBytes = 0;

    // NMEA 日志
    private int nmeaPage = 0; // 0 = 最新一页，越大越旧

    public EntryView(Context ctx) {
        super(ctx);
        setFocusable(true);
        fill.setStyle(Paint.Style.FILL);
        sysBody.setTypeface(Typeface.DEFAULT); sysBody.setTextSize(21);
        sysSmall.setTypeface(Typeface.DEFAULT); sysSmall.setTextSize(17);
        sysText.setTypeface(Typeface.MONOSPACE); sysText.setTextSize(20);
        GpsState.init(ctx);
        font = AAFont.load(ctx.getAssets(), "entry_font.dat");
        hadPublicAccess = canReadPublicStorage();
        curDir = safeDefaultDir();
        loadHw();
        loadWifi();
        loadSim();
        loadAbout();
        loadFiles(curDir);
    }

    public void setListener(Listener l) { listener = l; }

    /** 存储权限结果返回后刷新文件列表 */
    public void refreshFilesFromRoot() {
        hadPublicAccess = canReadPublicStorage();
        loadFiles(safeDefaultDir());
        invalidate();
    }

    /** 从系统「所有文件访问」设置返回时检查授权状态变化并自动切换目录 */
    public void onStorageMaybeChanged() {
        boolean now = canReadPublicStorage();
        if (now == hadPublicAccess) return;
        hadPublicAccess = now;
        if (page == FILES || page == TEXT) loadFiles(safeDefaultDir());
        else curDir = safeDefaultDir();
        invalidate();
    }

    /** Android 11+ 需「所有文件访问权限」才能浏览共享存储；旧版本走运行时读写权限 */
    private boolean canReadPublicStorage() {
        try {
            if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
            return getContext().checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable e) { return false; }
    }

    private void requestPublicStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent it = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getContext().getPackageName()));
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(it);
            } catch (Throwable e) {
                try {
                    Intent it = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    getContext().startActivity(it);
                } catch (Throwable ignored) { toast("无法打开所有文件访问权限设置"); }
            }
            toast("请开启「所有文件访问权限」，返回后自动显示存储卡文件");
        } else if (listener != null) {
            if (Build.VERSION.SDK_INT >= 29)
                listener.onRequestPerms(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 203);
            else
                listener.onRequestPerms(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE}, 203);
        }
    }

    public void resume() {
        if (!running) {
            running = true;
            handler.post(ticker);
        }
    }
    public void pause() { running = false; handler.removeCallbacks(ticker); }

    /** 返回键/页头返回：文本→文件列表，NMEA→GNSS，其余子页→首页；首页返回 false 由 Activity 关闭 */
    public boolean goBack() {
        if (page == ADV && dispOpen) { dispOpen = false; invalidate(); return true; }
        if (page == ADV && calibOpen) { calibOpen = false; invalidate(); return true; }
        if (page == TEXT) { page = FILES; invalidate(); return true; }
        if (page == NMEA || page == SAT) { page = GNSS; invalidate(); return true; }
        if (page == FILES && fileMulti) {
            fileMulti = false; fileSel.clear(); invalidate(); return true;
        }
        if (page == FILES && curDir != null && curDir.getParentFile() != null) {
            if (!goUp()) page = HOME;
            invalidate(); return true;
        }
        if (page != HOME) { if (page == ADV) stopAudition(); page = HOME; invalidate(); return true; }
        return false;
    }

    private void openWifiPage() {
        loadWifi();
        page = WIFI;
        invalidate();
        ArrayList<String> need = new ArrayList<>();
        try {
            if (getContext().checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
                need.add(Manifest.permission.ACCESS_FINE_LOCATION);
            if (Build.VERSION.SDK_INT >= 33
                    && getContext().checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED)
                need.add(Manifest.permission.NEARBY_WIFI_DEVICES);
        } catch (Throwable ignored) { }
        if (!need.isEmpty() && listener != null) listener.onRequestPerms(need.toArray(new String[0]), 201);
    }

    private void openSimPage() {
        loadSim();
        page = SIM;
        invalidate();
        try {
            boolean hasTel = getContext().getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
            if (hasTel && getContext().checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED
                    && listener != null)
                listener.onRequestPerms(new String[]{Manifest.permission.READ_PHONE_STATE}, 202);
        } catch (Throwable ignored) { }
    }

    private void openSettingsAction(String action) {
        try {
            Intent it = new Intent(action);
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(it);
        } catch (Throwable e) {
            if (listener != null) toast("无法打开系统设置页面");
        }
    }

    /** 兼容旧调用 */
    public boolean goHome() { return goBack(); }

    private File safeDefaultDir() {
        if (canReadPublicStorage()) {
            try {
                File ext = Environment.getExternalStorageDirectory();
                if (ext != null && ext.isDirectory()) return ext;
            } catch (Throwable ignored) { }
        }
        File app = getContext().getExternalFilesDir(null);
        if (app != null) { try { if (!app.exists()) app.mkdirs(); } catch (Throwable ignored) { } return app; }
        return getContext().getFilesDir();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        mode = Design.entryModeFor(w, h);
        dw = Design.width(mode);
        dh = Design.height(mode);
        updateTransform();
        ensureEntryBg();
        if (page == TEXT && !textRaw.isEmpty()) {
            textLines.clear();
            wrapText(textRaw, F_BODY, dw - 40);
            if (textTop >= textLines.size()) textTop = 0;
        }
        requestApplyInsets();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        requestApplyInsets();
    }

    @Override protected void onDetachedFromWindow() {
        releaseAudition();
        super.onDetachedFromWindow();
    }

    @Override public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        int[] v = SafeInsets.read(insets);
        if (v[0] != insetL || v[1] != insetT || v[2] != insetR || v[3] != insetB) {
            insetL = v[0]; insetT = v[1]; insetR = v[2]; insetB = v[3];
            updateTransform();
            invalidate();
        }
        return insets;
    }

    /** 手机设置页画布（横屏）避让挖孔/刘海/大 R 角/手势区；车机等固定画布保持原 contain。 */
    private void updateTransform() {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0 || dw <= 0 || dh <= 0) {
            scale = 1f; offX = 0; offY = 0;
            return;
        }
        if (useSafeLayout()) {
            float d = getResources().getDisplayMetrics().density;
            float l = insetL + 10f * d;
            float r = w - insetR - 10f * d;
            float t = Math.max(insetT, 12f * d) + 8f * d;
            float b = h - Math.max(insetB, 12f * d) - 8f * d;
            if (r - l < dw * 0.5f || b - t < dh * 0.5f) {
                l = 0; r = w; t = 0; b = h;
            }
            scale = Math.min((r - l) / dw, (b - t) / dh);
            if (scale <= 0) scale = 1f;
            offX = l + ((r - l) - dw * scale) / 2f;
            offY = t + ((b - t) - dh * scale) / 2f;
        } else {
            scale = Math.min((float) w / dw, (float) h / dh);
            if (scale <= 0) scale = 1f;
            offX = (w - dw * scale) / 2f;
            offY = (h - dh * scale) / 2f;
        }
    }

    private boolean useSafeLayout() {
        return Design.isPhoneMode(mode) || insetL > 0 || insetT > 0 || insetR > 0 || insetB > 0;
    }

    private static int sampleEdgeColor(Bitmap bm, int y) {
        int w = bm.getWidth(), h = bm.getHeight();
        if (w <= 0 || h <= 0) return 0xFF050B15;
        y = Math.max(0, Math.min(h - 1, y));
        int[] xs = {0, Math.min(w - 1, 1), Math.max(0, w - 2), w - 1};
        long r = 0, g = 0, b = 0;
        for (int x : xs) {
            int c = bm.getPixel(x, y);
            r += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255;
        }
        int n = xs.length;
        return 0xFF000000 | ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (b / n);
    }

    private String entryBgAsset() {
        if (mode == Design.MODE_CAR) return "entry_car.webp";
        if (mode == Design.MODE_WIDE) return "entry_wide.webp";
        if (mode == Design.MODE_MID) return "entry_mid.webp";
        if (por()) {
            // 竖屏手机设置页背景：与画布比例一致，避免横屏底图被拉伸
            switch (mode) {
                case Design.MODE_PORTRAIT_16_9: return "entry_p169.webp";
                case Design.MODE_PORTRAIT_18_9: return "entry_p189.webp";
                case Design.MODE_PORTRAIT_19_9: return "entry_p199.webp";
                case Design.MODE_PORTRAIT_19_5_9: return "entry_p195.webp";
                case Design.MODE_PORTRAIT_20_9: return "entry_p209.webp";
                default: return "entry_p219.webp";
            }
        }
        int mw = Math.max(getWidth(), getHeight());
        if (mw >= 3000) return "entry_phone_3200.webp";
        if (mw >= 2600) return "entry_phone_2800.webp";
        return "entry_phone_2400.webp";
    }

    private void ensureEntryBg() {
        if (mode == Design.MODE_LEGACY) { entryBg = null; entryBgKey = ""; return; }
        String want = entryBgAsset();
        if (want.equals(entryBgKey) && entryBg != null) return;
        entryBgKey = want;
        entryBg = null;
        InputStream is = null;
        try {
            is = getResources().getAssets().open(want);
            entryBg = BitmapFactory.decodeStream(is);
            if (entryBg != null) {
                entryBgTop = sampleEdgeColor(entryBg, 0);
                entryBgMid = sampleEdgeColor(entryBg, entryBg.getHeight() / 2);
                entryBgBot = sampleEdgeColor(entryBg, entryBg.getHeight() - 1);
            }
        } catch (Throwable ignored) { }
        finally { if (is != null) try { is.close(); } catch (Throwable ignored) { } }
    }

    // ---------------- 响应式布局辅助（20:9 1000×450 / 16:9 960×540 / 8:3 1200×450 / 128:75 1024×600 / 旧 800×480 / 竖屏 450×800..1050） ----------------
    /** 竖屏手机设置页：450×800..1050 单列画布 */
    private boolean por() { return Design.isPortraitMode(mode); }
    private int detBtnTop() { return dh - 72; }
    private int detBannerBot() { return por() ? 118 : 100; }
    private int detRowTop() { return por() ? 126 : 104; }
    private int detRowGap() { return por() ? 4 : 2; }
    private int detRowH(int count) {
        int h = (detBtnTop() - 8 - detRowTop() - (count - 1) * detRowGap()) / count;
        return Math.max(por() ? 46 : 24, h);
    }
    private int hwBtnTop() { return dh - 62; }
    private int hwCols() { return por() ? 1 : 2; }
    private int hwPageRows() { return HW_PER_PAGE / hwCols(); }
    private int hwListTop() { return 68; }
    private int hwRowH() {
        int gapY = por() ? 6 : (dh >= 500 ? 7 : 4);
        return Math.max(por() ? 40 : 40, (hwBtnTop() - 20 - hwListTop() - gapY * (hwPageRows() - 1)) / hwPageRows());
    }
    private int hwGapY() { return por() ? 6 : (dh >= 500 ? 7 : 4); }
    private int[] hwPrevBtn() { int bw = por() ? 118 : (dw >= 1000 ? 160 : 140); return new int[]{16, 16 + bw}; }
    private int[] hwNextBtn() { int bw = por() ? 118 : (dw >= 1000 ? 160 : 140); return new int[]{dw - 16 - bw, dw - 16}; }
    private int rowH() { return por() ? 44 : ROW_H; }
    private int rowY0() { return por() ? 202 : ROW_Y0; }
    private int chipTop(int i) { return por() ? 98 + (i / 2) * 44 : 86; }
    private int chipBot(int i) { return chipTop(i) + 38; }
    private int fileMetaY() { return por() ? 192 : 139; }
    private int fileBtnTop() { return dh >= 520 ? dh - 80 : (dh <= 450 ? 372 : 370); }
    private int fileRows() {
        if (por()) return Math.max(5, (fileBtnTop() - 8 - rowY0()) / rowH());
        return dh >= 580 ? 8 : (dh >= 520 ? 7 : 5);
    }
    private int textStartY() { return por() ? 124 : TEXT_Y0; }
    private int textLineH() { return por() ? 24 : TEXT_LINE_H; }
    private int textBtnTop() { return dh - 82; }
    private int textPageLines() {
        int bottomPad = por() ? 34 : 20;
        return Math.max(1, (textBtnTop() - bottomPad - textStartY()) / textLineH() + 1);
    }
    private int gnssBtnTop() { return dh - 72; }
    private int gnssRowTop() { return por() ? 126 : 104; }
    private int gnssRowGap() { return por() ? 6 : 2; }
    private int gnssRowH() {
        int h = (gnssBtnTop() - 8 - gnssRowTop() - 7 * gnssRowGap()) / 8;
        return Math.max(por() ? 52 : 28, h);
    }
    private int gnssRowY(int idx) { return gnssRowTop() + idx * (gnssRowH() + gnssRowGap()); }
    private int nmeaBtnTop() { return por() ? dh - 124 : dh - 76; }
    private int nmeaStartY() { return por() ? 108 : 102; }
    private int nmeaLineH() { return por() ? 24 : 21; }
    private int nmeaPageLines() { return Math.max(1, (nmeaBtnTop() - 8 - nmeaStartY()) / nmeaLineH()); }

    private int[] quickBtn(int i) {
        if (por()) {
            int gap = 8, x0 = 16, bw = (dw - 32 - gap) / 2;
            int l = x0 + (i % 2) * (bw + gap);
            return new int[]{l, l + bw};
        }
        int gap = 8, x0 = 16;
        int bw = (dw - 32 - gap * 3) / 4;
        int l = x0 + i * (bw + gap);
        return new int[]{l, l + bw};
    }
    private int[] fileBottomBtn(int i) {
        int gap = 10, x0 = 16;
        int bw = (dw - 32 - gap * 2) / 3;
        int l = x0 + i * (bw + gap);
        return new int[]{l, l + bw};
    }
    private int[] textBtn(int i) {
        int gap = 8, x0 = 16;
        if (por()) {
            int bw = (dw - 32 - gap * 2) / 3;
            int l = x0 + i * (bw + gap);
            return new int[]{l, l + bw};
        }
        int pageW = 140;
        int bw = (dw - 32 - pageW - gap * 2) / 3;
        int l = x0 + i * (bw + gap);
        return new int[]{l, l + bw};
    }
    private int[] gnssBottomBtn(int i) {
        int mid = dw / 2;
        return i == 0 ? new int[]{16, mid - 4} : new int[]{mid + 4, dw - 16};
    }
    /** NMEA 页底部按钮：横屏一行四个；竖屏改 2×2，避免"返回 GNSS"等长文案挤压按钮。 */
    private int[] nmeaBtn(int i) {
        int gap = 8, x0 = 16;
        if (por()) {
            int bw = (dw - 32 - gap) / 2, bh = 52;
            int top = nmeaBtnTop() + (i / 2) * (bh + gap);
            int l = x0 + (i % 2) * (bw + gap);
            return new int[]{l, l + bw, top, top + bh};
        }
        int bw = (dw - 32 - gap * 3) / 4;
        int l = x0 + i * (bw + gap);
        int top = nmeaBtnTop();
        return new int[]{l, l + bw, top, top + 54};
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.drawColor(0xFF000000);
        if (useSafeLayout()) {
            safeBgPaint.setShader(new LinearGradient(0, 0, 0, getHeight(),
                    new int[]{entryBgTop, entryBgMid, entryBgBot},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, getWidth(), getHeight(), safeBgPaint);
        }
        fc = canvas;
        canvas.save();
        canvas.translate(offX, offY);
        canvas.scale(scale, scale);
        compose();
        canvas.restore();
        fc = null;
    }

    // ---------------- 基础绘制辅助 ----------------
    private void rect(int l, int t, int r, int b, int color) { fill.setColor(color); fc.drawRect(l, t, r, b, fill); }
    private void hline(int x0, int x1, int y, int color) { rect(x0, y, x1, y + 1, color); }
    private void line(float x1, float y1, float x2, float y2, float w, int color) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); p.setColor(color); fc.drawLine(x1, y1, x2, y2, p);
    }
    private void circle(float cx, float cy, float r, float w, int color) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); p.setColor(color); fc.drawCircle(cx, cy, r, p);
    }
    private void dot(float cx, float cy, float r, int color) {
        p.setStyle(Paint.Style.FILL); p.setColor(color); fc.drawCircle(cx, cy, r, p);
    }
    private void roundBox(int l, int t, int r, int b, int rad, int fillC, int frameC, float fw) {
        fill.setColor(fillC);
        fc.drawRoundRect(new RectF(l, t, r, b), rad, rad, fill);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(fw); p.setColor(frameC);
        fc.drawRoundRect(new RectF(l, t, r, b), rad, rad, p);
    }
    private static int clampAlpha(int a) { return a < 0 ? 0 : (a > 255 ? 255 : a); }

    /** 设置页统一的胶囊玻璃底框：圆角 = 高度的一半；三档主题效果（0 标准 / 1 霓虹 / 2 哑光）共用本入口。 */
    private void drawGlassCapsule(float l, float t, float r, float b, int accent, int fillA, int glowA, int borderA, int innerA, int hiA) {
        float rad = (b - t) / 2f;
        float emp = Math.min(22f, Math.max(4f, (r - l) * 0.28f));
        int eff = GpsState.themeEffect;
        boolean muted = borderA <= 140;   // 禁用态/弱化开关保持低饱和，不叠加霓虹
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND);
        if (eff == 1 && !muted) {
            p.setStrokeWidth(8.6f); p.setColor(withAlpha(accent, clampAlpha(glowA + 12)));
            fc.drawRoundRect(new RectF(l, t, r, b), rad, rad, p);
            p.setStrokeWidth(4.5f); p.setColor(withAlpha(accent, clampAlpha(glowA * 2 + 18)));
            fc.drawRoundRect(new RectF(l, t, r, b), rad, rad, p);
            fill.setStyle(Paint.Style.FILL); fill.setColor(withAlpha(accent, clampAlpha(fillA + 12)));
            fc.drawRoundRect(new RectF(l, t, r, b), rad, rad, fill);
            p.setStrokeWidth(1.8f); p.setColor(withAlpha(accent, clampAlpha(borderA + 35)));
            fc.drawRoundRect(new RectF(l, t, r, b), rad, rad, p);
            p.setStrokeWidth(1.0f); p.setColor(withAlpha(accent, clampAlpha(innerA + 68)));
            float ir = Math.max(2f, rad - 3.5f);
            fc.drawRoundRect(new RectF(l + 3.5f, t + 3.5f, r - 3.5f, b - 3.5f), ir, ir, p);
            p.setStrokeWidth(1.4f); p.setColor(withAlpha(accent, clampAlpha(hiA + 80)));
            fc.drawLine(l + emp, t + 1.8f, r - emp, t + 1.8f, p);
            p.setStrokeWidth(0.7f); p.setColor(withAlpha(accent, clampAlpha(hiA + 30)));
            fc.drawLine(l + emp + 6f, t + 4.2f, r - emp - 6f, t + 4.2f, p);
        } else if (eff == 2 && !muted) {
            fill.setStyle(Paint.Style.FILL); fill.setColor(withAlpha(accent, clampAlpha(fillA + 26)));
            fc.drawRoundRect(new RectF(l, t, r, b), rad, rad, fill);
            p.setStrokeWidth(1.3f); p.setColor(withAlpha(accent, Math.min(borderA, 170)));
            fc.drawRoundRect(new RectF(l, t, r, b), rad, rad, p);
        } else {
            p.setStrokeWidth(4.5f); p.setColor(withAlpha(accent, glowA));
            fc.drawRoundRect(new RectF(l, t, r, b), rad, rad, p);
            fill.setStyle(Paint.Style.FILL); fill.setColor(withAlpha(accent, fillA));
            fc.drawRoundRect(new RectF(l, t, r, b), rad, rad, fill);
            p.setStrokeWidth(1.2f); p.setColor(withAlpha(accent, borderA));
            fc.drawRoundRect(new RectF(l, t, r, b), rad, rad, p);
            p.setStrokeWidth(0.8f); p.setColor(withAlpha(accent, innerA));
            float ir = Math.max(2f, rad - 3.5f);
            fc.drawRoundRect(new RectF(l + 3.5f, t + 3.5f, r - 3.5f, b - 3.5f), ir, ir, p);
            p.setStrokeWidth(0.8f); p.setColor(withAlpha(accent, hiA));
            fc.drawLine(l + emp, t + 1.8f, r - emp, t + 1.8f, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    private void drawBtn(int l, int t, int r, int b, String txt, int fid, boolean enabled) {
        // 胶囊玻璃按钮：与主界面顶栏 / 换肤胶囊同一套玻璃语言；禁用态用低饱和灰蓝，不再用实心圆角矩形
        if (enabled) drawGlassCapsule(l, t, r, b, C_ACCENT, 34, 26, 205, 62, 92);
        else drawGlassCapsule(l, t, r, b, C_SUB, 22, 10, 110, 30, 40);
        font.drawCentered(fc, fid, txt, (l + r) / 2, (t + b) / 2, enabled ? C_TEXT : C_LABEL);
    }

    private void drawChip(int l, int t, int r, int b, String txt, boolean active) {
        if (active) drawGlassCapsule(l, t, r, b, C_ACCENT, 70, 46, 235, 92, 130);
        else drawGlassCapsule(l, t, r, b, C_ACCENT, 30, 22, 190, 56, 82);
        font.drawCentered(fc, F_SMALL, txt, (l + r) / 2, (t + b) / 2, active ? C_ACCENT : C_SUB);
    }

    /** 设置页顶栏胶囊玻璃图标按钮（返回 / 刷新 / 搜索）：与主界面顶栏胶囊同形同光。 */
    private void drawGlassIcon(float cx, float cy, float w, float h, int accent, int kind) {
        drawGlassCapsule(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f, accent, 34, 26, 205, 62, 92);
        if (kind == 0) drawBackArrow(cx, cy, accent);
        else if (kind == 1) drawRefreshIcon(cx, cy, accent);
        else drawSearchIcon(cx, cy, accent);
    }

    private void drawSearchIcon(float cx, float cy, int c) {
        circle(cx - 1.5f, cy - 1.5f, 6.0f, 2.2f, c);
        line(cx + 3.2f, cy + 3.2f, cx + 8.2f, cy + 8.2f, 2.2f, c);
    }

    private int withAlpha(int color, int alpha) { return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24); }

    private void drawRefreshIcon(float cx, float cy, int c) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.2f); p.setColor(c);
        p.setStrokeCap(Paint.Cap.ROUND);
        fc.drawArc(new RectF(cx - 7.5f, cy - 7.5f, cx + 7.5f, cy + 7.5f), -55f, 285f, false, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        line(cx + 5.2f, cy - 8.4f, cx + 8.4f, cy - 3.0f, 2.2f, c);
        line(cx + 8.4f, cy - 3.0f, cx + 2.6f, cy - 3.4f, 2.2f, c);
    }
    private void poly(float[] pts, int color) {
        path.reset(); path.moveTo(pts[0], pts[1]);
        for (int i = 2; i + 1 < pts.length; i += 2) path.lineTo(pts[i], pts[i + 1]);
        path.close(); polyPaint.setColor(color); fc.drawPath(path, polyPaint);
    }

    // ---------------- 系统矢量字体（任意 Unicode 文本，不依赖 AAFont 字库覆盖） ----------------
    private float sysBaseline(Paint pt, float cy) {
        Paint.FontMetrics fm = pt.getFontMetrics();
        return cy - (fm.ascent + fm.descent) / 2f;
    }
    private void sysDrawLeft(Paint pt, String s, float x, float cy, int color) {
        if (s == null || s.isEmpty()) return;
        sysDrawLeftRaw(pt, Lang.tr(s), x, cy, color);
    }
    private void sysDrawLeftRaw(Paint pt, String s, float x, float cy, int color) {
        if (s == null || s.isEmpty()) return;
        pt.setColor(color);
        fc.drawText(s, x, sysBaseline(pt, cy), pt);
    }
    private String sysEllipsize(Paint pt, String s, float maxW) {
        if (s == null) return "";
        if (pt.measureText(s) <= maxW) return s;
        String ell = "…";
        float ew = pt.measureText(ell);
        if (pt.measureText(ell) > maxW) return "";
        int lo = 0, hi = s.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) >> 1;
            if (pt.measureText(s.substring(0, mid)) + ew <= maxW) lo = mid; else hi = mid - 1;
        }
        return s.substring(0, lo) + ell;
    }
    private void sysDrawLeftTrunc(Paint pt, String s, float x, float cy, float maxW, int color) {
        if (s == null || s.isEmpty()) return;
        s = Lang.tr(s);
        sysDrawLeftRaw(pt, sysEllipsize(pt, s, maxW), x, cy, color);
    }
    private void sysDrawLeftTruncRaw(Paint pt, String s, float x, float cy, float maxW, int color) {
        if (s == null || s.isEmpty()) return;
        sysDrawLeftRaw(pt, sysEllipsize(pt, s, maxW), x, cy, color);
    }
    private void sysDrawRight(Paint pt, String s, float xr, float cy, int color) {
        if (s == null || s.isEmpty()) return;
        s = Lang.tr(s);
        float w = pt.measureText(s);
        sysDrawLeftRaw(pt, s, xr - w, cy, color);
    }
    private void sysDrawCentered(Paint pt, String s, float cx, float cy, int color) {
        if (s == null || s.isEmpty()) return;
        sysDrawCenteredRaw(pt, Lang.tr(s), cx, cy, color);
    }
    private void sysDrawCenteredRaw(Paint pt, String s, float cx, float cy, int color) {
        if (s == null || s.isEmpty()) return;
        float w = pt.measureText(s);
        sysDrawLeftRaw(pt, s, cx - w / 2f, cy, color);
    }
    /** 按宽度贪心折行：CJK 逐字断行，英文/数字尽量不断词 */
    private java.util.ArrayList<String> sysWrapLines(Paint pt, String s, float maxW) {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        int n = s.length(), i = 0;
        while (i < n) {
            if (s.charAt(i) == ' ') { i++; continue; }
            int len = 1;
            while (i + len <= n && pt.measureText(s.substring(i, i + len)) <= maxW) len++;
            len--;
            if (len < 1) len = 1;
            if (i + len < n) {
                char last = s.charAt(i + len - 1), next = s.charAt(i + len);
                if (Character.isLetterOrDigit(last) && Character.isLetterOrDigit(next)) {
                    int k = len - 1;
                    while (k > len / 2) {
                        char pc = s.charAt(i + k);
                        if (pc == ' ' || pc == '/' || pc == '\u00b7' || pc == ',' || pc == '\u3001') { k++; break; }
                        k--;
                    }
                    if (k > len / 2) len = k;
                }
            }
            // 中文避头尾：行首不出现收尾标点，行尾不留开启标点
            while (i + len < n && isClosingPunct(s.charAt(i + len)) && len < n) len++;
            while (len > 1 && isOpeningPunct(s.charAt(i + len - 1))) len--;
            out.add(s.substring(i, i + len).trim());
            i += len;
        }
        return out;
    }
    private boolean isClosingPunct(char c) {
        return "）〕｝］〉」』】、，。．！？；：…％,.)]}:;!?%".indexOf(c) >= 0;
    }
    private boolean isOpeningPunct(char c) {
        return "（〔｛［〈「『【《".indexOf(c) >= 0;
    }

    /** 多行居中绘制（带可选底板），返回实际占用高度 */
    private float sysDrawCenteredBlock(Paint pt, String s, float cx, float cy, float maxW, float lineH, int color) {
        java.util.ArrayList<String> lines = sysWrapLines(pt, Lang.tr(s), maxW);
        if (lines.isEmpty()) return 0;
        float y = cy - (lines.size() - 1) * lineH / 2f;
        for (String ln : lines) { sysDrawCenteredRaw(pt, ln, cx, y, color); y += lineH; }
        return lines.size() * lineH;
    }
    private void toast(String s) {
        if (listener != null) listener.onToast(Lang.tr(s));
    }

    private void composeHeader(String title) {
        composeHeader(title, false);
    }
    private void composeHeader(String title, boolean showRefresh) {
        // 透明渐变顶栏 + 胶囊玻璃图标按钮（返回 / 刷新 / 搜索）
        p.setShader(new LinearGradient(0, 0, 0, 56, 0xF5070F1C, 0x99070F1C, Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.FILL); p.setColor(C_TOPBAR);
        fc.drawRect(0, 0, dw, 56, p);
        p.setShader(null);
        drawGlassIcon(30, 28, 44, 36, C_ACCENT, 0);
        font.drawLeft(fc, F_TITLE, title, 62, 28, C_TEXT);
        if (showRefresh) drawGlassIcon(dw - 30, 28, 44, 36, C_ACCENT, 1);
        hline(0, dw, 56, C_FRAME_D);
    }

    // ---------------- 首页图标 ----------------
    private void iconChip(float cx, float cy, int c) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2); p.setColor(c);
        fc.drawRoundRect(new RectF(cx - 20, cy - 20, cx + 20, cy + 20), 6, 6, p);
        fc.drawRect(cx - 8, cy - 8, cx + 8, cy + 8, p);
        for (int k = -2; k <= 2; k++) {
            float o = k * 8f;
            line(cx + o, cy - 28, cx + o, cy - 20, 2, c);
            line(cx + o, cy + 20, cx + o, cy + 28, 2, c);
            line(cx - 28, cy + o, cx - 20, cy + o, 2, c);
            line(cx + 20, cy + o, cx + 28, cy + o, 2, c);
        }
    }
    private void iconFolder(float cx, float cy, int c) {
        // 2.4px 黄色线框文件夹：与其余 7 个线框图标统一，不再使用唯一的实心块
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.4f); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(c);
        fc.drawRoundRect(new RectF(cx - 25, cy - 11, cx + 25, cy + 18), 5, 5, p);
        path.reset();
        path.moveTo(cx - 25, cy - 11); path.lineTo(cx - 25, cy - 19); path.lineTo(cx - 11, cy - 19); path.lineTo(cx - 5, cy - 11);
        fc.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }
    private void iconSignal(float cx, float cy, int c) {
        fill.setColor(c);
        for (int k = 0; k < 4; k++) {
            float bw = 9, gap = 3;
            float x = cx - 22 + k * (bw + gap);
            float bh = 10 + k * 9;
            fc.drawRoundRect(new RectF(x, cy + 22 - bh, x + bw, cy + 22), 2, 2, fill);
        }
    }
    private void iconWifi(float cx, float cy, int c) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); p.setColor(c);
        for (int k = 0; k < 3; k++) {
            float r = 10 + k * 9f;
            fc.drawArc(new RectF(cx - r, cy - r + 8, cx + r, cy + r + 8), -132, 84, false, p);
        }
        dot(cx, cy + 6, 3.2f, c);
    }
    private void iconSim(float cx, float cy, int c) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.4f); p.setColor(c);
        path.reset();
        path.moveTo(cx - 18, cy - 24);
        path.lineTo(cx + 8, cy - 24);
        path.lineTo(cx + 20, cy - 12);
        path.lineTo(cx + 20, cy + 24);
        path.lineTo(cx - 18, cy + 24);
        path.close();
        fc.drawPath(path, p);
        fc.drawRect(cx - 8, cy - 6, cx + 10, cy + 14, p);
        line(cx - 8, cy + 2, cx + 10, cy + 2, 2, c);
        line(cx + 1, cy - 6, cx + 1, cy + 14, 2, c);
    }
    private void iconStats(float cx, float cy, int c) {
        // 统计设置图标：圆环仪表 + 指针
        circle(cx, cy, 23, 2.6f, c);
        line(cx, cy, cx - 7, cy - 9, 2.8f, c);
        dot(cx, cy, 3.2f, c);
        line(cx - 13, cy + 15, cx - 5, cy + 10, 2.2f, c);
        line(cx + 13, cy + 15, cx + 5, cy + 10, 2.2f, c);
    }
    private void iconTune(float cx, float cy, int c) {
        // 高级设置：三条滑杆
        for (int k = -1; k <= 1; k++) {
            float y = cy + k * 14f;
            line(cx - 23, y, cx + 23, y, 2.2f, c);
            float kx = cx + (k == -1 ? -9 : (k == 0 ? 6 : -2));
            dot(kx, y, 4.2f, c);
        }
    }
    private void iconInfo(float cx, float cy, int c) {
        circle(cx, cy, 24, 2.6f, c);
        dot(cx, cy - 11, 3.0f, c);
        line(cx, cy - 3, cx, cy + 13, 3.2f, c);
    }

    // ---------------- 硬件信息 ----------------
    private String readTextFile(String path) {
        FileInputStream in = null;
        try {
            in = new FileInputStream(path);
            byte[] buf = new byte[16384];
            int n = in.read(buf);
            if (n <= 0) return null;
            return new String(buf, 0, n, "UTF-8");
        } catch (Throwable e) { return null; }
        finally { try { if (in != null) in.close(); } catch (Throwable ignored) { } }
    }

    private static String fmtBytes(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", b / 1024.0);
        if (b < 1024L * 1024L * 1024L) return String.format(Locale.US, "%.1f MB", b / 1048576.0);
        return String.format(Locale.US, "%.2f GB", b / 1073741824.0);
    }

    // ---------------- 系统属性 / 通用格式化 ----------------
    private String prop(String key, String def) {
        try {
            Class<?> c = Class.forName("android.os.SystemProperties");
            Method m = c.getMethod("get", String.class, String.class);
            Object v = m.invoke(null, key, def);
            String s = v == null ? null : String.valueOf(v).trim();
            return (s == null || s.isEmpty()) ? def : s;
        } catch (Throwable e) { return def; }
    }

    private static String nz(String s) {
        if (s == null) return "未知";
        s = s.trim();
        if (s.isEmpty() || s.equalsIgnoreCase("unknown") || s.equalsIgnoreCase("null")) return "未知";
        return s;
    }

    private static String fmtFreqKhz(long khz) {
        if (khz <= 0) return "--";
        if (khz >= 1000000L) return String.format(Locale.US, "%.2f GHz", khz / 1000000.0);
        return String.format(Locale.US, "%.0f MHz", khz / 1000.0);
    }

    private static String fmtCap(long bytes) {
        if (bytes <= 0) return "--";
        if (bytes >= 1073741824L) return String.format(Locale.US, "%.1f GB", bytes / 1073741824.0);
        return String.format(Locale.US, "%.0f MB", bytes / 1048576.0);
    }

    private void addHw(String label, String value) {
        hwItems.add(new String[]{label, (value == null || value.trim().isEmpty()) ? "未知" : value.trim()});
    }

    private String cpuClusterSummary(int cores) {
        java.util.TreeMap<Long, Integer> map = new java.util.TreeMap<>(java.util.Collections.reverseOrder());
        long maxKhz = 0;
        for (int i = 0; i < cores; i++) {
            try {
                String t = readTextFile("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq");
                if (t == null) continue;
                long khz = Long.parseLong(t.trim());
                if (khz > 0) {
                    map.put(khz, (map.get(khz) == null ? 0 : map.get(khz)) + 1);
                    if (khz > maxKhz) maxKhz = khz;
                }
            } catch (Throwable ignored) { }
        }
        if (map.isEmpty()) {
            try {
                String f = readTextFile("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq");
                if (f != null) {
                    long khz = Long.parseLong(f.trim());
                    if (khz > 0) { map.put(khz, cores); maxKhz = khz; }
                }
            } catch (Throwable ignored) { }
        }
        if (map.isEmpty()) return "未知（内核未开放频率节点）";
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (java.util.Map.Entry<Long, Integer> e : map.entrySet()) {
            if (shown > 0) sb.append(" + ");
            int cnt = e.getValue();
            if (cnt >= cores) sb.append(fmtFreqKhz(e.getKey()));
            else sb.append(cnt).append("×").append(fmtFreqKhz(e.getKey()));
            shown++;
            if (shown >= 4) break;
        }
        if (sb.indexOf("×") < 0) return cores + " 核 · 最高 " + fmtFreqKhz(maxKhz);
        return cores + " 核（" + sb + "）";
    }

    private String cpuModelName() {
        String p = prop("ro.soc.model", "");
        if (!p.isEmpty() && !p.equalsIgnoreCase("unknown")) return p;
        if (Build.VERSION.SDK_INT >= 31) {
            String s = nz(Build.SOC_MODEL);
            if (!"未知".equals(s)) return s;
        }
        try {
            String proc = readTextFile("/proc/cpuinfo");
            if (proc != null) {
                String hw = null, mn = null, procLine = null;
                for (String ln : proc.split("\n")) {
                    int c = ln.indexOf(':');
                    if (c <= 0) continue;
                    String k = ln.substring(0, c).trim().toLowerCase(Locale.US);
                    String v = ln.substring(c + 1).trim();
                    if (v.isEmpty()) continue;
                    if (k.equals("hardware")) hw = v;
                    else if (k.equals("model name")) mn = v;
                    else if (k.equals("processor") && procLine == null) procLine = v;
                }
                if (hw != null) return hw;
                if (mn != null) return mn;
                if (procLine != null) return procLine;
            }
        } catch (Throwable ignored) { }
        String b = prop("ro.board.platform", "");
        if (!b.isEmpty() && !b.equalsIgnoreCase("unknown")) return b;
        return nz(Build.HARDWARE);
    }

    private String batteryDesignMah() {
        try {
            String u = readTextFile("/sys/class/power_supply/battery/uevent");
            if (u != null) {
                for (String ln : u.split("\n")) {
                    if (ln.startsWith("POWER_SUPPLY_CHARGE_FULL_DESIGN=")) {
                        long uah = Long.parseLong(ln.substring(ln.indexOf('=') + 1).trim());
                        long mah = uah / 1000;
                        if (mah >= 500 && mah <= 30000) return mah + " mAh";
                    }
                }
            }
        } catch (Throwable ignored) { }
        try {
            String f = readTextFile("/sys/class/power_supply/battery/charge_full_design");
            if (f != null) {
                long uah = Long.parseLong(f.trim());
                long mah = uah / 1000;
                if (mah >= 500 && mah <= 30000) return mah + " mAh";
            }
        } catch (Throwable ignored) { }
        return null;
    }

    private void loadHw() {
        hwItems.clear();
        Context ctx = getContext();
        PackageManager pm = ctx.getPackageManager();

        // 1. 设备与系统
        String brand = nz(prop("ro.product.brand", Build.BRAND));
        String model = nz(Build.MODEL);
        String manu = nz(Build.MANUFACTURER);
        addHw("设备品牌", brand.equalsIgnoreCase(manu) ? brand : (brand + " / " + manu));
        addHw("设备型号", model);
        addHw("设备代号", nz(Build.DEVICE) + " / " + nz(prop("ro.product.name", Build.PRODUCT)));
        addHw("主板", nz(Build.BOARD) + " / " + nz(Build.HARDWARE));
        addHw("硬件平台", nz(prop("ro.board.platform", prop("ro.boot.hardware", Build.HARDWARE))));
        String rel = Build.VERSION.RELEASE;
        addHw("Android 版本", "Android " + nz(rel) + "（API " + Build.VERSION.SDK_INT + "）");
        String sp = "";
        try { sp = Build.VERSION.SECURITY_PATCH; } catch (Throwable ignored) { }
        if (sp == null || sp.isEmpty()) sp = prop("ro.build.version.security_patch", "");
        addHw("安全补丁", nz(sp));
        addHw("构建编号", nz(prop("ro.build.display.id", Build.DISPLAY)) + " · " + nz(Build.ID));
        addHw("构建指纹", nz(Build.FINGERPRINT));
        String osv = System.getProperty("os.version", "");
        addHw("内核版本", nz(osv));
        int sw = 0, sh = 0; float refresh = 0f, xdpi = 0f, ydpi = 0f; int dpi = 0; float dens = 0f;
        try {
            WindowManager wmgr = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            Display disp = wmgr.getDefaultDisplay();
            DisplayMetrics rdm = new DisplayMetrics();
            disp.getRealMetrics(rdm);
            sw = rdm.widthPixels; sh = rdm.heightPixels; dpi = rdm.densityDpi; dens = rdm.density;
            xdpi = rdm.xdpi; ydpi = rdm.ydpi;
            refresh = disp.getRefreshRate();
        } catch (Throwable ignored) { }
        if (sw <= 0) {
            try {
                DisplayMetrics dm = getResources().getDisplayMetrics();
                sw = dm.widthPixels; sh = dm.heightPixels; dpi = dm.densityDpi; dens = dm.density;
            } catch (Throwable ignored) { }
        }
        addHw("屏幕分辨率", (sw > 0 ? sw + " × " + sh + " px" : "未知") + (refresh > 0 ? String.format(Locale.US, " · %.0f Hz", refresh) : ""));
        String sizeIn = "";
        if (xdpi > 1f && ydpi > 1f && sw > 0 && sh > 0) {
            double in = Math.sqrt((sw / (double) xdpi) * (sw / (double) xdpi) + (sh / (double) ydpi) * (sh / (double) ydpi));
            if (in > 2.0 && in < 30.0) sizeIn = String.format(Locale.US, " · %.1f 英寸", in);
        }
        addHw("屏幕密度", dpi + " dpi · " + String.format(Locale.US, "%.2fx", dens) + sizeIn);

        // 2. SoC / CPU / 内存 / 存储 / GPU
        String soc = "";
        if (Build.VERSION.SDK_INT >= 31) {
            String sm = nz(Build.SOC_MANUFACTURER), sd = nz(Build.SOC_MODEL);
            if (!"未知".equals(sm) || !"未知".equals(sd)) soc = (sm + " " + sd).replace("未知", "").trim();
        }
        if (soc.isEmpty() || soc.equalsIgnoreCase("unknown")) soc = prop("ro.soc.model", "");
        if (soc.isEmpty() || soc.equalsIgnoreCase("unknown")) soc = prop("ro.board.platform", "");
        if (soc.isEmpty() || soc.equalsIgnoreCase("unknown")) soc = nz(Build.HARDWARE);
        addHw("SoC 平台", soc);
        String socMan = "";
        if (Build.VERSION.SDK_INT >= 31) socMan = nz(Build.SOC_MANUFACTURER);
        if (socMan.isEmpty() || "未知".equals(socMan)) socMan = prop("ro.soc.manufacturer", "");
        addHw("处理器厂商", (socMan.isEmpty() || "未知".equals(socMan)) ? "未知（系统未提供）" : socMan);
        addHw("CPU 型号", cpuModelName());
        int cores = Runtime.getRuntime().availableProcessors();
        addHw("CPU 核心数", cores + " 核");
        addHw("CPU 频率簇", cpuClusterSummary(cores));
        String abi0 = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0) ? Build.SUPPORTED_ABIS[0] : Build.CPU_ABI;
        addHw("系统主 ABI", nz(abi0));
        try {
            StringBuilder sb = new StringBuilder();
            if (Build.SUPPORTED_ABIS != null) {
                for (int i = 0; i < Build.SUPPORTED_ABIS.length; i++) {
                    if (i > 0) sb.append(" / ");
                    sb.append(Build.SUPPORTED_ABIS[i]);
                }
            }
            addHw("支持 ABI", sb.length() == 0 ? "未知" : sb.toString());
        } catch (Throwable e) { addHw("支持 ABI", "未知"); }
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            long used = Math.max(0, mi.totalMem - mi.availMem);
            addHw("运行内存", fmtCap(mi.totalMem) + "（已用 " + fmtCap(used) + " / 可用 " + fmtCap(mi.availMem) + "）");
        } catch (Throwable e) { addHw("运行内存", "未知"); }
        try {
            StatFs st = new StatFs(Environment.getDataDirectory().getPath());
            addHw("内部存储", fmtCap(st.getTotalBytes()) + "（可用 " + fmtCap(st.getAvailableBytes()) + "）");
        } catch (Throwable e) { addHw("内部存储", "未知"); }
        try {
            File ext = ctx.getExternalFilesDir(null);
            if (ext == null) ext = Environment.getExternalStorageDirectory();
            if (ext != null) {
                StatFs st = new StatFs(ext.getPath());
                addHw("外部存储", fmtCap(st.getTotalBytes()) + "（可用 " + fmtCap(st.getAvailableBytes()) + "）");
            } else addHw("外部存储", "未挂载");
        } catch (Throwable e) { addHw("外部存储", "未知"); }
        String egl = prop("ro.hardware.egl", "");
        String glv = prop("ro.opengles.version", "");
        String glTxt = "";
        try {
            if (!glv.isEmpty()) {
                int v = Integer.decode(glv);
                glTxt = "OpenGL ES " + (v >> 16) + "." + (v & 0xFFFF);
            }
        } catch (Throwable ignored) { }
        String gpu = (egl.isEmpty() ? "" : egl) + (glTxt.isEmpty() ? "" : ((egl.isEmpty() ? "" : " · ") + glTxt));
        addHw("GPU / 图形", gpu.isEmpty() ? "OpenGL ES 未知" : gpu);
        addHw("已运行时间", "--");
        updateUptime();

        // 3. 电池 / 摄像头 / 传感器 / 无线与外设特性
        try {
            Intent bi = null;
            try { bi = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); } catch (Throwable ignored) { }
            if (bi != null) {
                int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                int pct = (lv >= 0 && sc > 0) ? (lv * 100 / sc) : -1;
                int stat = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                String statStr = stat == BatteryManager.BATTERY_STATUS_CHARGING ? "充电中"
                        : stat == BatteryManager.BATTERY_STATUS_FULL ? "已充满"
                        : stat == BatteryManager.BATTERY_STATUS_DISCHARGING ? "放电中"
                        : stat == BatteryManager.BATTERY_STATUS_NOT_CHARGING ? "未充电" : "状态未知";
                int plug = bi.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
                String plugStr = plug == BatteryManager.BATTERY_PLUGGED_AC ? "AC"
                        : plug == BatteryManager.BATTERY_PLUGGED_USB ? "USB"
                        : (Build.VERSION.SDK_INT >= 23 && plug == BatteryManager.BATTERY_PLUGGED_WIRELESS) ? "无线" : "";
                addHw("电池电量", (pct >= 0 ? pct + "% · " : "") + statStr + (plugStr.isEmpty() ? "" : "（" + plugStr + "）"));
                int mv = bi.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
                int temp = bi.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
                addHw("电池温度/电压", (temp != Integer.MIN_VALUE ? String.format(Locale.US, "%.1f°C", temp / 10.0) : "--") + " · " + (mv > 0 ? mv + " mV" : "--"));
                int health = bi.getIntExtra(BatteryManager.EXTRA_HEALTH, -1);
                String hStr = health == BatteryManager.BATTERY_HEALTH_GOOD ? "良好"
                        : health == BatteryManager.BATTERY_HEALTH_OVERHEAT ? "过热"
                        : health == BatteryManager.BATTERY_HEALTH_DEAD ? "损坏"
                        : health == BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE ? "过压"
                        : health == BatteryManager.BATTERY_HEALTH_COLD ? "过冷" : "未知";
                String tech = bi.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
                String cap = batteryDesignMah();
                addHw("电池健康/容量", hStr + " · " + nz(tech) + (cap == null ? "" : " · 设计 " + cap));
            } else {
                int pct = -1; boolean chg = false;
                try {
                    BatteryManager bm = (BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE);
                    if (bm != null) {
                        pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                        chg = Build.VERSION.SDK_INT >= 23 && bm.isCharging();
                    }
                } catch (Throwable ignored) { }
                addHw("电池电量", pct >= 0 ? (pct + "% · " + (chg ? "充电中" : "未充电")) : "未知");
                addHw("电池温度/电压", "不可读（系统限制）");
                addHw("电池健康/容量", "容量 " + (batteryDesignMah() == null ? "未知" : batteryDesignMah()));
            }
        } catch (Throwable e) {
            addHw("电池电量", "未知"); addHw("电池温度/电压", "未知"); addHw("电池健康/容量", "未知");
        }
        try {
            CameraManager cam = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
            int camN = cam == null ? 0 : cam.getCameraIdList().length;
            boolean flash = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH);
            addHw("摄像头", (camN > 0 ? camN + " 个" : (pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) ? "支持" : "未检测到")) + " · 闪光灯：" + (flash ? "支持" : "无"));
        } catch (Throwable e) {
            addHw("摄像头", (pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) ? "支持" : "未检测到") + " · 闪光灯：" + (pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) ? "支持" : "无"));
        }
        try {
            SensorManager sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
            List<Sensor> list = sm == null ? null : sm.getSensorList(Sensor.TYPE_ALL);
            addHw("传感器数量", list == null ? "未知" : list.size() + " 个");
            if (sm != null) {
                StringBuilder sb = new StringBuilder();
                int[][] types = {
                        {Sensor.TYPE_ACCELEROMETER, 0}, {Sensor.TYPE_GYROSCOPE, 1}, {Sensor.TYPE_MAGNETIC_FIELD, 2},
                        {Sensor.TYPE_LIGHT, 3}, {Sensor.TYPE_PROXIMITY, 4}, {Sensor.TYPE_STEP_COUNTER, 5},
                        {Sensor.TYPE_PRESSURE, 6}, {Sensor.TYPE_HEART_RATE, 7}
                };
                String[] names = {"加速度", "陀螺仪", "磁力", "光线", "距离", "计步", "气压", "心率"};
                for (int[] t : types) {
                    if (sm.getDefaultSensor(t[0]) != null) {
                        if (sb.length() > 0) sb.append(" / ");
                        sb.append(names[t[1]]);
                    }
                }
                addHw("主要传感器", sb.length() == 0 ? "未检测到常用传感器" : sb.toString());
            } else addHw("主要传感器", "未知");
        } catch (Throwable e) { addHw("传感器数量", "未知"); addHw("主要传感器", "未知"); }
        addHw("GPS / GNSS", pm.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS) ? "支持 · 内置 GNSS 硬件" : "未检测到 GPS 硬件");
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            boolean has5 = false, has6 = false;
            if (wm != null) {
                try { has5 = wm.is5GHzBandSupported(); } catch (Throwable ignored) { }
                try { if (Build.VERSION.SDK_INT >= 30) has6 = wm.is6GHzBandSupported(); } catch (Throwable ignored) { }
            }
            boolean hasWifi = pm.hasSystemFeature(PackageManager.FEATURE_WIFI);
            addHw("WiFi 硬件", (hasWifi ? "支持" : "未检测到") + " · 2.4G" + (has5 ? "/5G" : "") + (has6 ? "/6G" : ""));
        } catch (Throwable e) { addHw("WiFi 硬件", pm.hasSystemFeature(PackageManager.FEATURE_WIFI) ? "支持" : "未检测到"); }
        boolean bt = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH);
        boolean ble = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE);
        addHw("蓝牙", bt ? ("支持" + (ble ? " · 支持 BLE" : "")) : "未检测到");
        boolean nfc = pm.hasSystemFeature(PackageManager.FEATURE_NFC);
        boolean finger = pm.hasSystemFeature("android.hardware.fingerprint");
        addHw("NFC / 指纹", (nfc ? "NFC 支持" : "NFC 无") + " · " + (finger ? "指纹支持" : "指纹无"));
        try {
            boolean vib = pm.hasSystemFeature("android.hardware.vibrator");
            boolean mic = pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE);
            boolean multi = pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN_MULTITOUCH);
            addHw("振动/麦克风/触控", (vib ? "振动 有" : "振动 无") + " · " + (mic ? "麦克风 有" : "麦克风 无") + " · " + (multi ? "多点触控 支持" : "单点触控"));
        } catch (Throwable e) { addHw("振动/麦克风/触控", "未知"); }
        try {
            File[] vols = ctx.getExternalFilesDirs(null);
            int volN = 0;
            if (vols != null) for (File f : vols) if (f != null) volN++;
            addHw("外置存储卷", volN + " 个挂载点（含外置扩展）");
        } catch (Throwable e) { addHw("外置存储卷", "未知"); }

        int pages = (hwItems.size() + HW_PER_PAGE - 1) / HW_PER_PAGE;
        if (pages < 1) pages = 1;
        if (hwPage >= pages) hwPage = pages - 1;
        if (hwPage < 0) hwPage = 0;
    }

    private void updateUptime() {
        long up = SystemClock.elapsedRealtime() / 1000;
        long d = up / 86400, hh = (up % 86400) / 3600, mm = (up % 3600) / 60, ss = up % 60;
        String val = (d > 0 ? d + " 天 " : "") + String.format(Locale.US, "%02d:%02d:%02d", hh, mm, ss);
        for (int i = 0; i < hwItems.size(); i++) {
            if ("已运行时间".equals(hwItems.get(i)[0])) { hwItems.set(i, new String[]{"已运行时间", val}); return; }
        }
    }

    // ---------------- WiFi 检测 ----------------
    private void loadWifi() {
        Context ctx = getContext();
        WifiManager wm = null;
        WifiInfo wi = null;
        try { wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE); } catch (Throwable ignored) { }
        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        Network active = null; NetworkCapabilities nc = null; LinkProperties lp = null;
        try {
            if (cm != null) {
                active = cm.getActiveNetwork();
                if (active != null) {
                    nc = cm.getNetworkCapabilities(active);
                    lp = cm.getLinkProperties(active);
                }
            }
        } catch (Throwable ignored) { }
        boolean wifiTransport = nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        boolean enabled = false;
        try { enabled = wm != null && wm.isWifiEnabled(); } catch (Throwable ignored) { }
        try { if (wm != null) wi = wm.getConnectionInfo(); } catch (Throwable ignored) { }
        boolean connected = wifiTransport;
        if (!connected && wi != null) {
            try { connected = wi.getSupplicantState() == SupplicantState.COMPLETED && wi.getNetworkId() != -1; }
            catch (Throwable ignored) { }
        }

        boolean fine = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean near = Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED;
        boolean permAll = fine && near;

        if (!enabled && !connected) {
            wifiStatus = "WLAN 已关闭"; wifiStatusRight = "打开系统 WLAN 后可检测"; wifiStatusCol = C_RED;
        } else if (!connected) {
            wifiStatus = "WLAN 已开启 · 未连接"; wifiStatusRight = "当前未连接热点"; wifiStatusCol = C_YEL;
        } else if (!permAll) {
            wifiStatus = "已连接 · 权限受限"; wifiStatusRight = "授权后显示 SSID/信号"; wifiStatusCol = C_YEL;
        } else {
            wifiStatus = "已连接 WLAN"; wifiStatusCol = C_GREEN;
            int r = 0;
            try { if (wi != null) r = wi.getRssi(); } catch (Throwable ignored) { }
            wifiStatusRight = (wi != null && r > -150 && r < 0 ? r + " dBm" : "已连接");
        }

        wifiVal[0] = (wm == null ? "未知" : (enabled ? "已开启" : "已关闭")) + " · " + (connected ? "已连接" : "未连接")
                + (permAll ? "" : " · 部分权限未授权");
        String ssid = null;
        if (wi != null) {
            try { ssid = wi.getSSID(); } catch (Throwable ignored) { }
            if (ssid != null) ssid = ssid.trim();
            if (ssid != null && ssid.length() >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")) ssid = ssid.substring(1, ssid.length() - 1);
        }
        if (ssid == null || ssid.isEmpty() || ssid.equalsIgnoreCase("unknown ssid") || ssid.startsWith("0x"))
            wifiVal[1] = connected ? "无法读取（需定位/附近设备权限，且开启系统定位）" : "未连接";
        else wifiVal[1] = ssid;

        int rssi = Integer.MIN_VALUE;
        try { if (wi != null) rssi = wi.getRssi(); } catch (Throwable ignored) { }
        if (connected && rssi > -150 && rssi < 0) {
            int lvl = rssi >= -55 ? 4 : rssi >= -67 ? 3 : rssi >= -75 ? 2 : rssi >= -85 ? 1 : 0;
            String qual = lvl == 4 ? "极佳" : lvl == 3 ? "优秀" : lvl == 2 ? "良好" : lvl == 1 ? "一般" : "较弱";
            wifiVal[2] = rssi + " dBm · 等级 " + lvl + "/4 · " + qual;
        } else wifiVal[2] = connected ? "不可读取（需定位权限）" : "未连接";

        int freq = 0;
        try { if (wi != null) freq = wi.getFrequency(); } catch (Throwable ignored) { }
        if (connected && freq > 0) {
            String band = freq >= 5925 ? "6 GHz" : (freq >= 4900 ? "5 GHz" : "2.4 GHz");
            int ch = -1;
            if (freq == 2484) ch = 14;
            else if (freq >= 2412 && freq <= 2472) ch = (freq - 2407) / 5;
            else if (freq >= 5000 && freq < 5900) ch = (freq - 5000) / 5;
            else if (freq >= 5955) ch = (freq - 5950) / 5;
            String std = "802.11";
            if (Build.VERSION.SDK_INT >= 30) {
                try {
                    int ws = wi.getWifiStandard();
                    if (ws == 4) std = "Wi-Fi 4 (802.11n)";
                    else if (ws == 5) std = "Wi-Fi 5 (802.11ac)";
                    else if (ws == 6) std = "Wi-Fi 6 (802.11ax)";
                    else if (ws == 7) std = "Wi-Fi 7 (802.11be)";
                    else if (ws == 1) std = "802.11a/b/g";
                    else if (ws != 0) std = "标准代码 " + ws;
                } catch (Throwable ignored) { }
            }
            wifiVal[3] = band + " · 信道 " + (ch > 0 ? String.valueOf(ch) : "?") + " · " + freq + " MHz · " + std;
        } else wifiVal[3] = connected ? "不可读取" : "未连接";

        int link = -1;
        try { if (wi != null) link = wi.getLinkSpeed(); } catch (Throwable ignored) { }
        try {
            if (Build.VERSION.SDK_INT >= 29 && wi != null) {
                int tx = wi.getMaxSupportedTxLinkSpeedMbps();
                int rx = wi.getMaxSupportedRxLinkSpeedMbps();
                if (tx > 0 || rx > 0) {
                    wifiVal[4] = (link > 0 ? link + " Mbps（当前）" : "当前未知") + " · 最大 " + Math.max(tx, rx) + " Mbps";
                } else if (link > 0) wifiVal[4] = link + " Mbps";
                else wifiVal[4] = connected ? "未知" : "未连接";
            } else wifiVal[4] = link > 0 ? link + " Mbps" : (connected ? "未知" : "未连接");
        } catch (Throwable e) { wifiVal[4] = link > 0 ? link + " Mbps" : "未知"; }

        // IP / 网关 / DNS / 掩码
        String ip = null, gw = null, dns = null, mask = null;
        try {
            if (lp != null) {
                for (android.net.LinkAddress la : lp.getLinkAddresses()) {
                    InetAddress a = la.getAddress();
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) {
                        ip = a.getHostAddress();
                        int prefix = la.getPrefixLength();
                        long m = prefix <= 0 ? 0 : (0xFFFFFFFFL << (32 - Math.min(32, prefix))) & 0xFFFFFFFFL;
                        mask = ((m >> 24) & 255) + "." + ((m >> 16) & 255) + "." + ((m >> 8) & 255) + "." + (m & 255);
                        break;
                    }
                }
                List<InetAddress> ds = lp.getDnsServers();
                if (ds != null && !ds.isEmpty()) {
                    StringBuilder sb = new StringBuilder();
                    for (InetAddress a : ds) {
                        if (sb.length() > 0) sb.append(", ");
                        sb.append(a.getHostAddress());
                        if (sb.length() > 44) break;
                    }
                    dns = sb.toString();
                }
                if (lp.getRoutes() != null) {
                    for (android.net.RouteInfo r : lp.getRoutes()) {
                        if (r.isDefaultRoute() && r.getGateway() instanceof Inet4Address) {
                            gw = r.getGateway().getHostAddress(); break;
                        }
                    }
                }
            }
        } catch (Throwable ignored) { }
        try {
            if ((ip == null || gw == null) && wm != null) {
                DhcpInfo dh = wm.getDhcpInfo();
                if (dh != null) {
                    if (ip == null && dh.ipAddress != 0) ip = intToIp(dh.ipAddress);
                    if (gw == null && dh.gateway != 0) gw = intToIp(dh.gateway);
                    if (dns == null && dh.dns1 != 0) dns = intToIp(dh.dns1) + (dh.dns2 != 0 ? ", " + intToIp(dh.dns2) : "");
                    if (mask == null && dh.netmask != 0) mask = intToIp(dh.netmask);
                }
            }
        } catch (Throwable ignored) { }
        wifiVal[5] = connected ? ((ip == null ? "IP 未知" : ip) + " / " + (gw == null ? "网关未知" : gw)) : "未连接";
        wifiVal[6] = connected ? ((dns == null ? "DNS 未知" : dns) + " / " + (mask == null ? "掩码未知" : mask)) : "未连接";

        // MAC / 接口
        String mac = null;
        try { if (wi != null) mac = wi.getMacAddress(); } catch (Throwable ignored) { }
        if (mac == null || mac.isEmpty() || "02:00:00:00:00:00".equals(mac) || "00:00:00:00:00:00".equals(mac)) {
            mac = null;
            try {
                String f = readTextFile("/sys/class/net/wlan0/address");
                if (f != null) {
                    String t = f.trim();
                    if (t.matches("([0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}")) mac = t;
                }
            } catch (Throwable ignored) { }
            if (mac == null) {
                try {
                    NetworkInterface ni = NetworkInterface.getByName("wlan0");
                    if (ni != null && ni.getHardwareAddress() != null) {
                        byte[] b = ni.getHardwareAddress();
                        StringBuilder sb = new StringBuilder();
                        for (int i = 0; i < b.length; i++) {
                            if (i > 0) sb.append(":");
                            sb.append(String.format(Locale.US, "%02X", b[i] & 0xFF));
                        }
                        if (sb.length() == 17) mac = sb.toString();
                    }
                } catch (Throwable ignored) { }
            }
        }
        wifiVal[7] = "wlan0 · " + (mac != null ? mac : "已隐藏（系统隐私限制）");

        // 频段/协议能力
        boolean has5 = false, has6 = false, direct = false;
        try { if (wm != null) has5 = wm.is5GHzBandSupported(); } catch (Throwable ignored) { }
        try { if (wm != null && Build.VERSION.SDK_INT >= 30) has6 = wm.is6GHzBandSupported(); } catch (Throwable ignored) { }
        try { direct = ctx.getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT); } catch (Throwable ignored) { }
        wifiVal[8] = "2.4G" + (has5 ? " / 5G" : " · 无5G") + (Build.VERSION.SDK_INT >= 30 ? (has6 ? " / 6G" : " · 无6G") : "") + (direct ? " · 支持直连" : " · 无直连");
    }

    private static String intToIp(int v) {
        return (v & 0xFF) + "." + ((v >> 8) & 0xFF) + "." + ((v >> 16) & 0xFF) + "." + ((v >> 24) & 0xFF);
    }

    // ---------------- SIM 卡检测 ----------------
    private static String netTypeName(int t) {
        switch (t) {
            case TelephonyManager.NETWORK_TYPE_NR: return "5G NR";
            case TelephonyManager.NETWORK_TYPE_LTE: return "4G LTE";
            case 19: return "4G LTE-CA";
            case TelephonyManager.NETWORK_TYPE_HSPAP: return "HSPA+";
            case TelephonyManager.NETWORK_TYPE_HSPA: return "HSPA";
            case TelephonyManager.NETWORK_TYPE_HSDPA: return "HSDPA";
            case TelephonyManager.NETWORK_TYPE_HSUPA: return "HSUPA";
            case TelephonyManager.NETWORK_TYPE_UMTS: return "3G UMTS";
            case TelephonyManager.NETWORK_TYPE_EDGE: return "2G EDGE";
            case TelephonyManager.NETWORK_TYPE_GPRS: return "2G GPRS";
            case TelephonyManager.NETWORK_TYPE_GSM: return "2G GSM";
            case TelephonyManager.NETWORK_TYPE_CDMA: return "CDMA";
            case TelephonyManager.NETWORK_TYPE_EVDO_0: return "EVDO 0";
            case TelephonyManager.NETWORK_TYPE_EVDO_A: return "EVDO A";
            case TelephonyManager.NETWORK_TYPE_EVDO_B: return "EVDO B";
            case TelephonyManager.NETWORK_TYPE_1xRTT: return "1xRTT";
            case TelephonyManager.NETWORK_TYPE_EHRPD: return "eHRPD";
            case TelephonyManager.NETWORK_TYPE_IDEN: return "iDEN";
            case TelephonyManager.NETWORK_TYPE_TD_SCDMA: return "TD-SCDMA";
            case TelephonyManager.NETWORK_TYPE_IWLAN: return "IWLAN";
            case TelephonyManager.NETWORK_TYPE_UNKNOWN: return "未知";
            default: return "类型 " + t;
        }
    }

    private static String simStateName(int st) {
        switch (st) {
            case TelephonyManager.SIM_STATE_ABSENT: return "无 SIM 卡";
            case TelephonyManager.SIM_STATE_PIN_REQUIRED: return "需要 PIN 码";
            case TelephonyManager.SIM_STATE_PUK_REQUIRED: return "需要 PUK 码";
            case TelephonyManager.SIM_STATE_NETWORK_LOCKED: return "网络锁定";
            case TelephonyManager.SIM_STATE_READY: return "就绪";
            case TelephonyManager.SIM_STATE_NOT_READY: return "未就绪";
            case TelephonyManager.SIM_STATE_PERM_DISABLED: return "永久停用";
            case TelephonyManager.SIM_STATE_CARD_IO_ERROR: return "卡 IO 错误";
            case TelephonyManager.SIM_STATE_CARD_RESTRICTED: return "卡受限";
            default: return "未知";
        }
    }

    private void loadSim() {
        Context ctx = getContext();
        PackageManager pm = ctx.getPackageManager();
        boolean hasTel = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
        if (!hasTel) {
            simStatus = "本机无蜂窝/SIM 硬件"; simStatusRight = "无基带模块（如纯 WiFi 车机/平板）"; simStatusCol = C_LABEL;
            for (int i = 0; i < simVal.length; i++) simVal[i] = "不支持（本机无电话模块）";
            return;
        }
        boolean perm = ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED;
        TelephonyManager tm = null;
        try { tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE); } catch (Throwable ignored) { }
        int simState = TelephonyManager.SIM_STATE_UNKNOWN;
        try { if (tm != null) simState = tm.getSimState(); } catch (Throwable ignored) { }
        String stateName = simStateName(simState);
        boolean ready = simState == TelephonyManager.SIM_STATE_READY;

        String simOp = "", simName = "", simCountry = "";
        try {
            if (tm != null) {
                simOp = nz(tm.getSimOperator());
                simName = nz(tm.getSimOperatorName());
                simCountry = nz(tm.getSimCountryIso()).toUpperCase(Locale.US);
            }
        } catch (Throwable ignored) { }
        if (simOp.isEmpty() || "未知".equals(simOp)) simOp = "未知";
        String mcc = "", mnc = "";
        if (simOp.matches("\\d{5,6}")) { mcc = simOp.substring(0, 3); mnc = simOp.substring(3); }

        String netOp = "", netName = "", netCountry = "";
        boolean roaming = false;
        try {
            if (tm != null) {
                netOp = nz(tm.getNetworkOperator());
                netName = nz(tm.getNetworkOperatorName());
                netCountry = nz(tm.getNetworkCountryIso()).toUpperCase(Locale.US);
                roaming = tm.isNetworkRoaming();
            }
        } catch (Throwable ignored) { }

        SignalStrength ss = null;
        try { if (tm != null && Build.VERSION.SDK_INT >= 28) ss = tm.getSignalStrength(); } catch (Throwable ignored) { }
        int level = -1, dbm = Integer.MIN_VALUE, asu = -1;
        if (ss != null) {
            try { level = ss.getLevel(); } catch (Throwable ignored) { }
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    List<CellSignalStrength> list = ss.getCellSignalStrengths();
                    if (list != null) {
                        for (CellSignalStrength css : list) {
                            int d = css.getDbm();
                            if (d > -150 && d < 0 && d > dbm) {
                                dbm = d;
                                try { asu = css.getAsuLevel(); } catch (Throwable ignored) { }
                            }
                        }
                    }
                }
            } catch (Throwable ignored) { }
            if (dbm == Integer.MIN_VALUE) {
                try {
                    int a = ss.getGsmSignalStrength();
                    if (a >= 0 && a <= 31) { asu = a; dbm = -113 + 2 * a; }
                } catch (Throwable ignored) { }
            }
        }
        // API < 28 或无 CellSignalStrength 时尝试 ASU 换算
        if (dbm == Integer.MIN_VALUE && tm != null) {
            try {
                @SuppressWarnings("deprecation")
                android.telephony.CellLocation loc = tm.getCellLocation();
                if (loc instanceof android.telephony.gsm.GsmCellLocation) {
                    int a = ((android.telephony.gsm.GsmCellLocation) loc).getPsc();
                    if (a >= 0 && a <= 31) { asu = a; dbm = -113 + 2 * a; }
                }
            } catch (Throwable ignored) { }
        }

        // 状态横幅
        if (!perm) {
            simStatus = "SIM " + stateName + " · 未授权"; simStatusRight = "仅授权读取 SIM 状态/信号"; simStatusCol = C_YEL;
        } else if (simState == TelephonyManager.SIM_STATE_ABSENT) {
            simStatus = "未检测到 SIM 卡"; simStatusRight = "卡槽为空或未插卡"; simStatusCol = C_YEL;
        } else if (ready) {
            simStatus = "SIM " + stateName; simStatusCol = C_GREEN;
            simStatusRight = (simName.equals("未知") ? "" : simName + " · ") + (level >= 0 ? "信号等级 " + level + "/4" : "已注册");
        } else {
            simStatus = "SIM " + stateName; simStatusRight = "SIM 未就绪"; simStatusCol = C_YEL;
        }

        simVal[0] = stateName + (perm ? "" : " · 受限（未授权电话权限）");
        simVal[1] = (simName.equals("未知") ? "运营商未知" : simName) + (mcc.isEmpty() ? "" : " · MCC/MNC " + mcc + "/" + mnc) + ("未知".equals(simCountry) ? "" : " · 国家 " + simCountry);
        String nOp = netOp.matches("\\d{5,6}") ? (" · " + netOp.substring(0, 3) + "/" + netOp.substring(3)) : "";
        simVal[2] = (netName.equals("未知") ? "未注册" : netName) + nOp + ("未知".equals(netCountry) ? "" : " · " + netCountry) + " · " + (roaming ? "漫游中" : "非漫游");
        int dataType = TelephonyManager.NETWORK_TYPE_UNKNOWN, voiceType = TelephonyManager.NETWORK_TYPE_UNKNOWN;
        try {
            if (tm != null) {
                if (Build.VERSION.SDK_INT >= 24) dataType = tm.getDataNetworkType(); else dataType = tm.getNetworkType();
                if (Build.VERSION.SDK_INT >= 24) voiceType = tm.getVoiceNetworkType();
            }
        } catch (Throwable ignored) { }
        simVal[3] = "数据 " + netTypeName(dataType) + " · 语音 " + netTypeName(voiceType);
        if (dbm != Integer.MIN_VALUE) {
            simVal[4] = dbm + " dBm" + (asu >= 0 ? " · ASU " + asu : "") + (level >= 0 ? " · 等级 " + level + "/4" : "");
        } else if (level >= 0) {
            simVal[4] = "信号等级 " + level + "/4 · dBm 不可读";
        } else {
            simVal[4] = perm ? "无信号 / 未注册网络" : "需电话权限读取信号强度";
        }
        boolean dataOn = false, dataKnown = false;
        try {
            if (tm != null && Build.VERSION.SDK_INT >= 26) { dataOn = tm.isDataEnabled(); dataKnown = true; }
        } catch (Throwable ignored) { }
        int airplane = 0;
        try { airplane = Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0); } catch (Throwable ignored) { }
        simVal[5] = (dataKnown ? (dataOn ? "开" : "关") : "未知") + " · 飞行模式：" + (airplane != 0 ? "开" : "关");

        int subCount = -1;
        StringBuilder subSb = new StringBuilder();
        try {
            SubscriptionManager sm = (SubscriptionManager) ctx.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            if (sm != null) {
                List<SubscriptionInfo> subs = sm.getActiveSubscriptionInfoList();
                if (subs != null) {
                    subCount = subs.size();
                    for (SubscriptionInfo si : subs) {
                        if (subSb.length() > 0) subSb.append(" / ");
                        int slot = si.getSimSlotIndex();
                        subSb.append("卡").append(slot >= 0 ? (slot + 1) : "?").append("：")
                                .append(nz(si.getCarrierName() == null ? null : si.getCarrierName().toString()));
                        if (subSb.length() > 48) break;
                    }
                }
            }
        } catch (Throwable ignored) { }
        if (subCount >= 0) {
            simVal[6] = "活跃订阅 " + subCount + " 张" + (subSb.length() > 0 ? " · " + subSb : "");
        } else {
            int pc = -1;
            try { if (Build.VERSION.SDK_INT >= 23 && tm != null) pc = tm.getPhoneCount(); } catch (Throwable ignored) { }
            simVal[6] = (perm ? "订阅数量不可读" : "需电话权限读取多卡信息") + (pc > 0 ? " · 逻辑卡槽 " + pc : "");
        }
        String pt = "未知";
        try {
            if (tm != null) {
                int t = tm.getPhoneType();
                pt = t == TelephonyManager.PHONE_TYPE_GSM ? "GSM"
                        : t == TelephonyManager.PHONE_TYPE_CDMA ? "CDMA"
                        : t == TelephonyManager.PHONE_TYPE_SIP ? "SIP" : (t == TelephonyManager.PHONE_TYPE_NONE ? "无" : "类型 " + t);
            }
        } catch (Throwable ignored) { }
        simVal[7] = pt + " · " + (ready ? "SIM 已就绪" : ("SIM " + stateName));

        StringBuilder feat = new StringBuilder();
        String[][] tf = {
                {"android.hardware.telephony.gsm", "GSM"},
                {"android.hardware.telephony.cdma", "CDMA"},
                {"android.hardware.telephony.lte", "LTE"},
                {"android.hardware.telephony.euicc", "eSIM"}
        };
        for (String[] f : tf) {
            try {
                if (pm.hasSystemFeature(f[0])) {
                    if (feat.length() > 0) feat.append(" / ");
                    feat.append(f[1]);
                }
            } catch (Throwable ignored) { }
        }
        if (feat.length() == 0) feat.append("仅基础蜂窝电话");
        simVal[8] = "硬件支持：" + feat;
    }

    // ---------------- 关于详情 ----------------
    private void loadAbout() {
        Context ctx = getContext();
        String ver = "未知", code = "";
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            ver = pi.versionName == null ? "未知" : pi.versionName;
            long vc = (Build.VERSION.SDK_INT >= 28) ? pi.getLongVersionCode() : pi.versionCode;
            code = "Build " + vc;
        } catch (Throwable ignored) { }
        aboutStatus = "安卓版"; aboutStatusRight = "v" + ver + " · 无联网上传";
        aboutVal[0] = "GPS测速（GPSSpeed）";
        aboutVal[1] = "v" + ver + " · " + code;
        aboutVal[2] = ctx.getPackageName();
        // 横竖屏展示同一套完整事实；竖屏长行由 detRow 自动折成两行（不再按方向删减信息）
        aboutVal[3] = "Android 6.0 – 17（minSdk 23 / targetSdk 36）";
        aboutVal[4] = "8 套主题 · 手机 16:9–21:9 横竖屏（含 720p/1.5K/2K）· 车机 16:9 / 8:3 / 5:3";
        aboutVal[5] = "GPS 测速 · 统计 · 硬件/WiFi/SIM · GNSS与卫星 · 文件管理";
        aboutVal[6] = "不联网、不上传；不读 IMEI/IMSI/短信/通讯录；电话权限仅读 SIM 状态/信号";
        aboutVal[7] = "GPS测速 · Java 原生 · 3.2× 抗锯齿字库 · 离线渲染校验";
        aboutVal[8] = "https://github.com/hsdcy/GPSSpeed";
    }

    public void onPermsUpdated() {
        loadWifi();
        loadSim();
        invalidate();
    }

    // ---------------- 文件管理 ----------------
    private void loadFiles() { loadFiles(curDir); }

    private void loadFiles(File dir) {
        if (dir == null) return;
        if (!dir.exists() || !dir.isDirectory()) {
            curDir = dir;
            files.clear(); fileSel.clear(); fileMulti = false;
            fSel = -1; fTop = 0;
            fileMsg = "目录不存在或无权访问";
            return;
        }
        curDir = dir;
        files.clear();
        fileMsg = "";
        File[] list;
        try {
            list = dir.listFiles(new FileFilter() {
                @Override public boolean accept(File f) { return showHidden || !f.isHidden(); }
            });
        } catch (Throwable e) { list = null; }
        if (list == null) {
            fileMsg = "无权限读取该目录（请用「应用目录」或授予存储权限）";
        } else {
            final int mode = sortMode;
            try {
                Arrays.sort(list, new Comparator<File>() {
                    @Override public int compare(File a, File b) {
                        if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
                        if (mode == 1) {
                            String ea = a.isDirectory() ? "" : extOf(a.getName());
                            String eb = b.isDirectory() ? "" : extOf(b.getName());
                            int c = ea.compareToIgnoreCase(eb);
                            if (c != 0) return c;
                        } else if (mode == 2) {
                            int c = Long.compare(b.length(), a.length());
                            if (c != 0) return c;
                        }
                        return a.getName().compareToIgnoreCase(b.getName());
                    }
                });
            } catch (Throwable ignored) { }
            String q = fileQuery == null ? "" : fileQuery.trim().toLowerCase(Locale.US);
            for (File f : list) {
                if (!q.isEmpty() && !f.getName().toLowerCase(Locale.US).contains(q)) continue;
                FItem it = new FItem();
                it.name = f.getName();
                it.isDir = f.isDirectory();
                it.sizeBytes = it.isDir ? 0 : f.length();
                it.file = f;
                files.add(it);
                if (files.size() >= 300) break;
            }
            if (files.isEmpty()) {
                if (!q.isEmpty()) { fileMsg = "没有匹配 \"" + fileQuery + "\" 的文件"; fSel = -1; fTop = 0; return; }
                if (!canReadPublicStorage()) {
                    fileMsg = "当前为应用目录（无需权限）；点上方「内部存储」并开启「所有文件访问权限」即可浏览存储卡";
                } else {
                    try {
                        if (dir.getCanonicalPath().equals(Environment.getExternalStorageDirectory().getCanonicalPath())) {
                            fileMsg = "存储卡根目录为空或受系统限制，可点「应用目录」查看本应用文件";
                        } else fileMsg = "空文件夹";
                    } catch (Throwable e) { fileMsg = "空文件夹"; }
                }
            }
        }
        fSel = files.isEmpty() ? -1 : 0;
        fTop = 0;
    }

    private static String extOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot + 1).toLowerCase(Locale.US) : "";
    }

    private void openSelected() {
        if (fSel < 0 || fSel >= files.size()) return;
        FItem it = files.get(fSel);
        if (it.isDir) {
            fileQuery = "";
            fileMulti = false; fileSel.clear();
            loadFiles(it.file);
            invalidate();
        } else {
            openTextFile(it.file);
        }
    }

    private byte[] readFileLimited(File f, int limit) {
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] tmp = new byte[8192];
            int n, total = 0;
            while ((n = in.read(tmp)) > 0) {
                int take = Math.min(n, limit - total);
                bo.write(tmp, 0, take);
                total += take;
                if (total >= limit) break;
            }
            return bo.toByteArray();
        } catch (Throwable e) { return null; }
        finally { try { if (in != null) in.close(); } catch (Throwable ignored) { } }
    }

    private static String decodeText(byte[] data, String[] encOut) {
        try {
            if (data.length >= 3 && (data[0] & 0xFF) == 0xEF && (data[1] & 0xFF) == 0xBB && (data[2] & 0xFF) == 0xBF) {
                encOut[0] = "UTF-8 (BOM)";
                return new String(data, 3, data.length - 3, Charset.forName("UTF-8"));
            }
            if (data.length >= 2 && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xFE) {
                encOut[0] = "UTF-16LE";
                return new String(data, 2, data.length - 2, Charset.forName("UTF-16LE"));
            }
            if (data.length >= 2 && (data[0] & 0xFF) == 0xFE && (data[1] & 0xFF) == 0xFF) {
                encOut[0] = "UTF-16BE";
                return new String(data, 2, data.length - 2, Charset.forName("UTF-16BE"));
            }
        } catch (Throwable ignored) { }
        try {
            CharsetDecoder dec = Charset.forName("UTF-8").newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            encOut[0] = "UTF-8";
            return dec.decode(ByteBuffer.wrap(data)).toString();
        } catch (CharacterCodingException e) {
            encOut[0] = "GB18030";
            try { return new String(data, Charset.forName("GB18030")); }
            catch (Throwable t) { return new String(data); }
        } catch (Throwable e) {
            encOut[0] = "UTF-8";
            return new String(data);
        }
    }

    private void openTextFile(File f) {
        textError = "";
        long size = f.length();
        if (size > 512 * 1024) {
            if (listener != null) toast("文件超过 512 KB，仅支持查看 512 KB 以内文本");
            return;
        }
        byte[] data = readFileLimited(f, 512 * 1024);
        if (data == null) {
            if (listener != null) toast("无法读取文件：" + f.getName());
            return;
        }
        int check = Math.min(data.length, 4096);
        for (int i = 0; i < check; i++) if (data[i] == 0) {
            if (listener != null) toast("二进制文件，无法以文本方式查看");
            return;
        }
        String[] enc = new String[1];
        String txt = decodeText(data, enc);
        textName = f.getName();
        textEnc = enc[0];
        textBytes = size;
        textRaw = txt;
        textLines.clear();
        wrapText(txt, F_BODY, Math.max(300, dw - 40));
        textTop = 0;
        if (textLines.isEmpty()) textLines.add("");
        page = TEXT;
        invalidate();
    }

    private void wrapText(String txt, int fid, int maxW) {
        float maxPx = maxW;
        String[] paras = txt.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        for (String para : paras) {
            if (para.isEmpty()) { textLines.add(""); continue; }
            // 制表符按 4 空格展开，其他控制字符剔除
            StringBuilder cleaned = new StringBuilder(para.length());
            for (int i = 0; i < para.length(); i++) {
                char ch = para.charAt(i);
                if (ch == '\t') cleaned.append("    ");
                else if (ch >= 32 || ch > 127) cleaned.append(ch);
            }
            String line = cleaned.toString();
            int start = 0, n = line.length();
            while (start < n) {
                float w = 0;
                int end = start;
                while (end < n) {
                    float cw = sysText.measureText(line, end, end + 1);
                    if (w + cw > maxPx && end > start) break;
                    w += cw;
                    end++;
                }
                if (end == start) end++;
                textLines.add(line.substring(start, end));
                start = end;
                if (textLines.size() >= 4000) return;
            }
        }
    }

    // ---------------- 卫星状态：星座静态资料 ----------------
    private static final String[] SAT_SYS = {"GPS", "北斗", "GLONASS", "Galileo", "QZSS"};
    /* 国家单独成列，右边缘统一，避免各系统名长短不一导致"美国/中国/俄罗斯"参差不齐 */
    private static final String[] SAT_CTRY = {"美国", "中国", "俄罗斯", "欧盟", "日本"};
    private static final String[] SAT_CNT = {"31 颗", "48 颗", "24 颗", "28 颗", "5 颗"};
    private static final String[] SAT_BAND = {
        "L1 1575.42 · L2 1227.60 · L5 1176.45",
        "B1I 1561.10 · B1C 1575.42 · B2 1176.45 · B3 1268.52",
        "L1 1602.00 · L2 1246.00",
        "E1 1575.42 · E5 1176.45 · E6 1278.75",
        "L1 1575.42 · L2 1227.60 · L5 1176.45"
    };
    private static final int[] SAT_COL = {C_ACCENT, C_YEL, C_GREEN, C_SUB, C_SUB};
    private static final String[] TICK = {"1176", "1227", "1269", "1561", "1575.42", "1602"};
    private static final int[] TICKF = {1176, 1228, 1269, 1561, 1575, 1602};
    private static final int[] TICKUP = {1, 1, 1, 0, 1, 0};

    private static int satSysCol(char sys) {
        if (sys == 'B') return C_YEL;
        if (sys == 'R') return C_GREEN;
        if (sys == 'E' || sys == 'Q') return C_SUB;
        return C_ACCENT;
    }
    private static String satBandW(char sys) {
        if (sys == 'B') return "B1";
        if (sys == 'R') return "G1";
        if (sys == 'E') return "E1";
        return "L1";
    }
    private static int satSysIndex(char sys) {
        if (sys == 'B') return 1;
        if (sys == 'R') return 2;
        if (sys == 'E') return 3;
        if (sys == 'Q') return 4;
        return 0;
    }

    // ---------------- 合成页面 ----------------
    private void drawPageBg() {
        if (entryBg != null) {
            bgDst.set(0, 0, dw, dh);
            fc.drawBitmap(entryBg, null, bgDst, bgPaint);
            return;
        }
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0, 0, 0, dh, 0xFF081426, 0xFF040912, Shader.TileMode.CLAMP));
        p.setColor(0xFF050B15);
        fc.drawRect(0, 0, dw, dh, p);
        p.setShader(null);
    }

    private void compose() {
        drawPageBg();
        if (font == null) return;
        switch (page) {
            case HOME: composeHome(); break;
            case HW: composeHw(); break;
            case FILES: composeFiles(); break;
            case TEXT: composeText(); break;
            case GNSS: composeGnss(); break;
            case SAT: composeSat(); break;
            case NMEA: composeNmea(); break;
            case WIFI: composeWifi(); break;
            case SIM: composeSim(); break;
            case ABOUT: composeAbout(); break;
            case STATS: composeStats(); break;
            case ADV: composeAdv(); break;
            default: composeHome(); break;
        }
    }

    /** 卡片排列顺序 = 使用频率 + 语义成对：行车记录/定位 → 设置/数据 → 设备 → 网络/信息 */
    private static final int[] CARD_PAGE = {STATS, GNSS, ADV, FILES, HW, WIFI, SIM, ABOUT};
    private static final String[] CARD_TITLE = {"统计设置", "GNSS 检测", "高级设置", "文件管理", "硬件信息", "WiFi 检测", "SIM 卡检测", "关于详情"};
    private static final String[] CARD_DESC = {
            "本次行程 · 累计统计",
            "定位 · NMEA · 卫星状态",
            "超速 · 滤波 · 校准 · 显示 · 语言",
            "浏览存储 · 文本查看 · 搜索",
            "系统 · SoC · 电池 · 传感器",
            "WLAN · 信号 · IP · MAC",
            "SIM 状态 · 运营商 · 信号",
            "版本 · 功能 · 隐私说明"
    };
    private static final int CARD_COUNT = 8;

    /** 顶栏返回上一级箭头（设置首页左侧）：点击退出设置返回测速主界面 */
    private void drawBackArrow(float cx, float cy, int c) {
        line(cx + 9, cy, cx - 9, cy, 2.5f, c);
        line(cx - 9, cy, cx - 1, cy - 8, 2.5f, c);
        line(cx - 9, cy, cx - 1, cy + 8, 2.5f, c);
    }

    /** 卡片右侧统一描边箭头：与左上返回箭头同笔触（1.9~2.0px 圆头描边），替代字库字符 '>'。 */
    private void drawChevronRight(float cx, float cy, int c) { drawChevronRight(cx, cy, c, 6.5f, 3.6f, 1.9f); }
    private void drawChevronRight(float cx, float cy, int c, float half, float halfw, float w) {
        line(cx - halfw, cy - half, cx + halfw, cy, w, c);
        line(cx + halfw, cy, cx - halfw, cy + half, w, c);
    }

    private int homeCardW() { return por() ? dw - 40 : (dw - 60) / 2; }
    private int homeGapY() { return por() ? 10 : (dh >= 500 ? 10 : 8); }
    private int homeRows() { return por() ? 8 : 4; }
    private int homeCardH() {
        int rows = homeRows();
        return Math.min(por() ? 96 : 92, (dh - 72 - (por() ? 26 : 12) - homeGapY() * (rows - 1)) / rows);
    }
    private int homeTop() {
        int rows = homeRows();
        int total = homeCardH() * rows + homeGapY() * (rows - 1);
        return 72 + Math.max(6, (dh - 72 - (por() ? 26 : 0) - total) / 2);
    }
    private int[] homeCard(int i) {
        int cw = homeCardW(), x0 = 20, y0 = homeTop();
        int col = por() ? 0 : (i % 2), row = por() ? i : (i / 2);
        int l = x0 + col * (cw + 20);
        int t = y0 + row * (homeCardH() + homeGapY());
        return new int[]{l, t, l + cw, t + homeCardH()};
    }

    private void drawHomeCardBg(int l, int t, int r, int b) {
        p.setShader(new LinearGradient(0, t, 0, b, 0xFF0F263C, 0xFF0A1829, Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.FILL);
        fc.drawRoundRect(new RectF(l, t, r, b), 14, 14, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1f); p.setColor(C_FRAME);
        fc.drawRoundRect(new RectF(l, t, r, b), 14, 14, p);
        hline(l + 18, r - 18, t + 1, 0x4430A6C4);
    }

    private void composeHome() {
        p.setShader(new LinearGradient(0, 0, 0, 72, 0xF5070F1C, 0x88070F1C, Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.FILL); p.setColor(C_TOPBAR);
        fc.drawRect(0, 0, dw, 72, p);
        p.setShader(null);
        drawGlassIcon(34, 36, 44, 36, C_ACCENT, 0);
        font.drawLeft(fc, F_TITLE, "设置", 68, 36, C_TEXT);
        font.drawRight(fc, F_SMALL, "GPSSpeed · 系统与设备", dw - 24, 36, C_LABEL);
        hline(0, dw, 72, C_FRAME_D);
        int[] colors = {C_GREEN, C_ACCENT, C_ACCENT, C_YEL, C_ACCENT, C_ACCENT, C_YEL, C_ACCENT};
        for (int i = 0; i < CARD_COUNT; i++) {
            int[] r = homeCard(i);
            int l = r[0], t = r[1], rr = r[2], b = r[3];
            int icx = l + 46, icy = (t + b) / 2;
            int hh = b - t;
            drawHomeCardBg(l, t, rr, b);
            switch (CARD_PAGE[i]) {
                case HW: iconChip(icx, icy, colors[i]); break;
                case FILES: iconFolder(icx, icy, colors[i]); break;
                case GNSS: iconSignal(icx, icy, colors[i]); break;
                case WIFI: iconWifi(icx, icy, colors[i]); break;
                case SIM: iconSim(icx, icy, colors[i]); break;
                case STATS: iconStats(icx, icy, colors[i]); break;
                case ADV: iconTune(icx, icy, colors[i]); break;
                default: iconInfo(icx, icy, colors[i]); break;
            }
            font.drawLeft(fc, F_TITLE, CARD_TITLE[i], l + 88, t + hh * 40 / 100, C_TEXT);
            font.drawLeftTrunc(fc, F_SMALL, CARD_DESC[i], l + 88, t + hh * 69 / 100, rr - l - 108, C_SUB);
            drawChevronRight(rr - 20, icy, C_FRAME);
        }
    }

    private static String durShort(double secD) {
        int sec = Math.max(0, (int) secD);
        int h = sec / 3600, m = (sec % 3600) / 60;
        return h >= 100 ? String.format(Locale.US, "%d:%02d", h, m) : String.format(Locale.US, "%02d:%02d", h, m);
    }

    /** 统计设置页响应式布局：返回 {y0,h0,y1,h1,y2,h2,y3,toggleH,btnTop}，绘制与触摸共用 */
    private int[] statsMetrics() {
        if (por()) {
            // 竖屏：本次行程 2×2 瓦片 / 累计统计竖排两行 / 上次行程竖排三行
            // 行高按 8 个"行权重"分配（tile 行 1.5、strip 行 1.0），再多出的高度并入上次行程卡
            int top = 64, bt = dh - 62, tgH = 74, gap = 12;
            int room = (bt - 10 - top) - tgH - gap * 3;
            int u = (room - 174) / 8;
            if (u < 40) u = 40;
            int tileH = Math.min(104, u * 3 / 2);
            int stripH = Math.min(62, u);
            if (tileH < 60) tileH = 60;
            if (stripH < 38) stripH = 38;
            int h0 = 38 + tileH * 2 + 8 + 14;
            int h1 = 38 + stripH * 2 + 6 + 10;
            int h2 = 38 + stripH * 3 + 12 + 10;
            int spare = room - (h0 + h1 + h2);
            if (spare > 0) {
                int add = Math.min(spare, 36) / 3;
                gap += add;
                spare -= add * 3;
            }
            if (spare > 0) h2 += spare;
            int y0 = top, y1 = y0 + h0 + gap, y2 = y1 + h1 + gap, y3 = y2 + h2 + gap;
            return new int[]{y0, h0, y1, h1, y2, h2, y3, tgH, bt};
        }
        int top = 64, bt = dh - 62;
        int tgH = 48;
        int gap = dh >= 520 ? 10 : 8;
        int avail = bt - 10 - top;
        int cards = Math.max(228, avail - tgH - gap * 3);
        int extra = Math.max(0, cards - 252);
        int h0 = 114 + extra * 48 / 100;
        int h1 = 70 + extra * 24 / 100;
        int h2 = Math.max(68, cards - h0 - h1);
        int y0 = top, y1 = y0 + h0 + gap, y2 = y1 + h1 + gap, y3 = y2 + h2 + gap;
        return new int[]{y0, h0, y1, h1, y2, h2, y3, tgH, bt};
    }

    /** 统计页两个开关区域：0=停车 10 分钟自动归档，1=重启清零全部统计 */
    private int[] statsToggleRect(int idx) {
        int[] g = statsMetrics();
        int y3 = g[6], h = g[7];
        if (por()) {
            int hh = (h - 6) / 2, y = y3 + idx * (hh + 6);
            return new int[]{16, y, dw - 16, y + hh};
        }
        int gap = 8, w = (dw - 32 - gap) / 2;
        int x = 16 + idx * (w + gap);
        return new int[]{x, y3, x + w, y3 + h};
    }

    /** 统计页底部三按钮（归档本次 / 清零本次 / 清零累计），绘制与触摸共用 */
    private int[] statsBtn(int i) {
        int gap = 6, x0 = 16, x3 = dw - 16;
        int w = (x3 - x0 - gap * 2) / 3;
        int l = x0 + i * (w + gap);
        return new int[]{l, l + w};
    }

    private void statsCardTitle(int y, String title, String right) {
        rect(28, y + 11, 31, y + 29, C_ACCENT);
        font.drawLeft(fc, F_TITLE, title, 40, y + 20, C_TEXT);
        if (right != null && !right.isEmpty()) font.drawRight(fc, F_SMALL, right, dw - 30, y + 20, C_SUB);
    }

    private void statsTile(int l, int t, int r, int b, String label, String value, String unit, int valColor, boolean accent) {        roundBox(l, t, r, b, 7, C_ROW, C_FRAME_D, 1);
        rect(l + 12, t + 10, l + 15, b - 10, accent ? C_ACCENT : C_ACC_DIM);
        int th = b - t;
        int labCy = t + Math.max(13, th * 26 / 100);
        int valCy = t + th - Math.max(17, th * 30 / 100);
        font.drawLeft(fc, F_SMALL, label, l + 22, labCy, C_SUB);
        font.drawLeft(fc, F_NUM24, value, l + 22, valCy, valColor);
        if (unit != null && !unit.isEmpty()) {
            font.drawLeft(fc, F_SMALL, unit, l + 22 + font.width(F_NUM24, value) + 5, valCy, C_LABEL);
        }
    }

    /** 竖屏统计页的横向指标条：左侧标签、右侧数值（累计 / 上次行程共用） */
    private void statsStrip(int l, int t, int r, int b, String label, String value, int vf, int valColor, boolean accent) {
        roundBox(l, t, r, b, 7, C_ROW, C_FRAME_D, 1);
        rect(l + 12, t + 8, l + 15, b - 8, accent ? C_ACCENT : C_ACC_DIM);
        int cy = (t + b) / 2;
        font.drawLeft(fc, F_SMALL, label, l + 22, cy, C_SUB);
        font.drawRight(fc, vf, value, r - 14, cy, valColor);
    }

    private void composeStats() {
        composeHeader("统计设置");
        int[] g = statsMetrics();
        int y0 = g[0], h0 = g[1], y1 = g[2], h1 = g[3], y2 = g[4], h2 = g[5], y3 = g[6], tgH = g[7], bt = g[8];
        int gap = por() ? 8 : (dh >= 520 ? 10 : 8);
        int innerL = 26, innerR = dw - 26;

        // 1) 本次行程：横屏 1×4 瓦片（最高 / 平均 / 里程 / 时间），竖屏 2×2 瓦片
        roundBox(16, y0, dw - 16, y0 + h0, 14, C_PANEL, C_FRAME, 1);
        statsCardTitle(y0, "本次行程", null);
        int areaTop = y0 + (por() ? 34 : 32), areaBot = y0 + h0 - (por() ? 26 : 28);
        int tileH = por() ? Math.max(56, Math.min(104, (areaBot - areaTop - 8) / 2))
                : Math.max(40, Math.min(74, areaBot - areaTop));
        int tt = areaTop + (areaBot - areaTop - tileH * (por() ? 2 : 1) - (por() ? 8 : 0)) / 2;
        int tw4 = (innerR - innerL - gap * 3) / 4;
        int maxI = (int) (GpsState.convSpeed(GpsState.maxSpeed) + 0.5);
        boolean avgValid = GpsState.movingS >= 3.0 && GpsState.tripM > 5.0;
        int avgI = 0;
        if (avgValid) avgI = (int) (GpsState.convSpeed((GpsState.tripM / 1000.0) / (GpsState.movingS / 3600.0)) + 0.5);
        String[] labels = {"最高时速", "平均时速", "本次里程", "行驶时间"};
        String[] values = {
                String.valueOf(maxI),
                avgValid ? String.valueOf(avgI) : "--",
                String.format(Locale.US, "%.1f", GpsState.convDistKm(GpsState.tripM / 1000.0)),
                durShort(GpsState.movingS)
        };
        String[] units = {GpsState.speedUnitLabel(), GpsState.speedUnitLabel(), GpsState.distUnitLabel(), ""};
        int[] colors = {C_ACCENT, C_TEXT, C_TEXT, C_TEXT};
        int tw2 = (innerR - innerL - 8) / 2;
        for (int i = 0; i < 4; i++) {
            int l, t, w;
            if (por()) {
                l = innerL + (i % 2) * (tw2 + 8);
                t = tt + (i / 2) * (tileH + 8);
                w = tw2;
            } else {
                l = innerL + i * (tw4 + gap);
                t = tt;
                w = tw4;
            }
            statsTile(l, t, l + w, t + tileH, labels[i], values[i], units[i], colors[i], i == 0);
        }
        String gapLine = GpsState.gpsGapCount > 0
                ? (por() ? String.format(Locale.US, "GPS 丢失 %d 次 · 累计 %d 秒（里程/计时已冻结）", GpsState.gpsGapCount, (int) GpsState.gpsGapS)
                         : String.format(Locale.US, "GPS 丢失 %d 次 · 累计 %d 秒（丢失期间已冻结里程/计时）", GpsState.gpsGapCount, (int) GpsState.gpsGapS))
                : "GPS 信号正常 · 无丢失记录";
        font.drawLeftTrunc(fc, F_SMALL, gapLine, 30, y0 + h0 - 11, dw - 60, GpsState.gpsGapCount > 0 ? C_YEL : C_LABEL);

        // 2) 累计统计：总里程 / 总行驶时间 两个横向指标格
        roundBox(16, y1, dw - 16, y1 + h1, 14, C_PANEL, C_FRAME, 1);
        statsCardTitle(y1, "累计统计", "共 " + GpsState.tripCount + " 次行程");
        int ctop = y1 + 30, cbot = y1 + h1 - 8;
        int ch = Math.max(24, Math.min(42, cbot - ctop));
        int ct = ctop + (cbot - ctop - ch) / 2;
        int cw2 = (innerR - innerL - gap) / 2;
        String[] totLabels = {"总里程", "总行驶时间"};
        String[] totVals = {
                String.format(Locale.US, "%.1f %s", GpsState.convDistKm(GpsState.totalM / 1000.0), GpsState.distUnitLabel()),
                durShort(GpsState.totalMovingS)
        };
        for (int i = 0; i < 2; i++) {
            if (por()) {
                int ph = Math.max(30, Math.min(62, (cbot - ctop - 6) / 2));
                int pt = ctop + (cbot - ctop - (ph * 2 + 6)) / 2;
                int t = pt + i * (ph + 6);
                statsStrip(innerL, t, innerR, t + ph, totLabels[i], totVals[i], F_NUM22, C_ACCENT, false);
            } else {
                int l = innerL + i * (cw2 + gap), r = l + cw2, cy = ct + ch / 2;
                roundBox(l, ct, r, ct + ch, 7, C_ROW, C_FRAME_D, 1);
                rect(l + 12, ct + 8, l + 15, ct + ch - 8, C_ACC_DIM);
                font.drawLeft(fc, F_SMALL, totLabels[i], l + 22, cy, C_SUB);
                font.drawRight(fc, F_NUM24, totVals[i], r - 14, cy, C_ACCENT);
            }
        }

        // 3) 最近行程（最多 5 条，点按卡片切换）；无记录时显示说明
        roundBox(16, y2, dw - 16, y2 + h2, 14, C_PANEL, C_FRAME, 1);
        java.util.ArrayList<GpsState.HistEntry> hist = GpsState.getHistory();
        if (hist.isEmpty() && (GpsState.lastTripM > 0.5 || GpsState.lastTripMovingS > 0.5 || GpsState.lastTripMaxSpeed > 0.5)) {
            GpsState.HistEntry he = new GpsState.HistEntry();
            he.maxSpeed = GpsState.lastTripMaxSpeed; he.m = GpsState.lastTripM; he.movingS = GpsState.lastTripMovingS; he.epoch = GpsState.lastTripEpoch;
            hist.add(he);
        }
        if (histIdx >= hist.size()) histIdx = 0;
        String histRight = hist.size() > 1 ? GpsState.t("第 " + (histIdx + 1) + "/" + hist.size() + " 次 · 点按切换", (histIdx + 1) + "/" + hist.size() + " · tap to switch") : null;
        statsCardTitle(y2, hist.size() > 1 ? "最近行程" : "上次行程", histRight);
        boolean hasLast = !hist.isEmpty();
        if (!hasLast) {
            font.drawLeftTrunc(fc, F_SMALL, "暂无已归档行程（设备重启/断电后自动归档上次行程）", 30,
                    y2 + 30 + (h2 - 30) / 2, dw - 60, C_LABEL);
        } else {
            GpsState.HistEntry he = hist.get(histIdx);
            double hm = he.m, hmv = he.movingS, hmx = he.maxSpeed;
            int ltop = y2 + 30, lbot = y2 + h2 - 5;
            int lh = Math.max(24, Math.min(40, lbot - ltop));
            int lt = ltop + (lbot - ltop - lh) / 2;
            int cw3 = (innerR - innerL - gap * 2) / 3;
            String[] lastLabels = {"里程", "行驶", "最高"};
            String[] lastVals = {
                    String.format(Locale.US, "%.1f %s", GpsState.convDistKm(hm / 1000.0), GpsState.distUnitLabel()),
                    durShort(hmv),
                    String.format(Locale.US, "%d %s", (int) (GpsState.convSpeed(hmx) + 0.5), GpsState.speedUnitLabel())
            };
            for (int i = 0; i < 3; i++) {
                if (por()) {
                    int ph = Math.max(32, Math.min(78, (lbot - ltop - 12) / 3));
                    int pt = ltop + (lbot - ltop - (ph * 3 + 12)) / 2;
                    int t = pt + i * (ph + 6);
                    statsStrip(innerL, t, innerR, t + ph, lastLabels[i], lastVals[i], F_NUM22, C_TEXT, false);
                } else {
                    int l = innerL + i * (cw3 + gap), r = l + cw3, cy = lt + lh / 2;
                    roundBox(l, lt, r, lt + lh, 7, C_ROW, C_FRAME_D, 1);
                    rect(l + 12, lt + 8, l + 15, lt + lh - 8, C_ACC_DIM);
                    font.drawLeft(fc, F_SMALL, lastLabels[i], l + 22, cy, C_SUB);
                    font.drawRight(fc, F_NUM22, lastVals[i], r - 14, cy, C_TEXT);
                }
            }
        }

        // 4) 两个开关：停车 10 分钟自动归档本次 / 断电重启清零全部统计
        for (int ti = 0; ti < 2; ti++) {
            int[] tr = statsToggleRect(ti);
            boolean on = ti == 0 ? GpsState.autoArchive : GpsState.clearStatsOnBoot;
            String lab = ti == 0 ? "停车 10 分钟自动归档" : "重启清零全部统计";
            roundBox(tr[0], tr[1], tr[2], tr[3], 10, C_ROW, C_FRAME_D, 1);
            rect(tr[0] + 12, tr[1] + 9, tr[0] + 15, tr[3] - 9, C_ACC_DIM);
            font.drawLeft(fc, F_SMALL, lab, tr[0] + 24, (tr[1] + tr[3]) / 2, C_SUB);
            int tw = 46, th = 24, tx = tr[2] - 14 - tw, ty = (tr[1] + tr[3] - th) / 2;
            if (on) drawGlassCapsule(tx, ty, tx + tw, ty + th, C_GREEN, 70, 44, 230, 90, 120);
            else drawGlassCapsule(tx, ty, tx + tw, ty + th, C_SUB, 24, 12, 120, 34, 44);
            dot(tx + (on ? tw - 13 : 13), ty + th / 2, 7, on ? C_GREEN : C_SUB);
            font.drawRight(fc, F_SMALL, on ? "已开启" : "已关闭", tx - 8, (tr[1] + tr[3]) / 2, on ? C_GREEN : C_SUB);
        }

        // 5) 三按钮：归档本次（直接归档并开始新行程）/ 清零本次 / 清零累计（均二次确认）
        int[] b0 = statsBtn(0), b1 = statsBtn(1), b2 = statsBtn(2);
        drawBtn(b0[0], bt, b0[1], bt + 50, "归档本次", F_HEAD, true);
        drawBtn(b1[0], bt, b1[1], bt + 50, statsConfirm == 1 ? "再点确认清本次" : "清零本次", F_HEAD, true);
        drawBtn(b2[0], bt, b2[1], bt + 50, statsConfirm == 2 ? "再点确认清累计" : "清零累计", F_HEAD, true);
    }

    private static String filterLabel(int m) {
        return m == 1 ? "平稳" : (m == 2 ? "灵敏" : "标准");
    }

    private void applyNightDimFromSettings() {
        try {
            Activity act = (Activity) getContext();
            WindowManager.LayoutParams lp = act.getWindow().getAttributes();
            lp.screenBrightness = GpsState.effectiveNightDim() ? 0.35f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
            act.getWindow().setAttributes(lp);
        } catch (Throwable ignored) { }
    }

    private void openSearchDialog() {
        try {
            final EditText ed = new EditText(getContext());
            ed.setSingleLine(true);
            ed.setHint(Lang.tr("输入文件名关键字"));
            ed.setInputType(InputType.TYPE_CLASS_TEXT);
            ed.setText(fileQuery);
            new AlertDialog.Builder(getContext())
                    .setTitle(Lang.tr("搜索当前目录"))
                    .setView(ed)
                    .setPositiveButton(Lang.tr("搜索"), (d, w) -> {
                        fileQuery = ed.getText() == null ? "" : ed.getText().toString().trim();
                        loadFiles(curDir);
                        invalidate();
                    })
                    .setNeutralButton(Lang.tr("清除搜索"), (d, w) -> {
                        fileQuery = "";
                        loadFiles(curDir);
                        invalidate();
                    })
                    .setNegativeButton(Lang.tr("取消"), null)
                    .show();
        } catch (Throwable e) {
            toast("无法打开搜索输入框");
        }
    }

    private void exportStatsCsv() {
        try {
            File dir = getContext().getExternalFilesDir(null);
            if (dir == null) dir = getContext().getFilesDir();
            File f = new File(dir, "stats.csv");
            StringBuilder sb = new StringBuilder();
            sb.append("\uFEFFsection,metric,value,unit\n");
            sb.append("trip,max_kmh,").append(String.format(Locale.US, "%.1f", GpsState.maxSpeed)).append(",km/h\n");
            sb.append("trip,distance_km,").append(String.format(Locale.US, "%.3f", GpsState.tripM / 1000.0)).append(",km\n");
            sb.append("trip,moving_s,").append(String.format(Locale.US, "%.1f", GpsState.movingS)).append(",s\n");
            sb.append("trip,gps_gap_count,").append(GpsState.gpsGapCount).append(",count\n");
            sb.append("trip,gps_gap_s,").append(String.format(Locale.US, "%.1f", GpsState.gpsGapS)).append(",s\n");
            sb.append("total,distance_km,").append(String.format(Locale.US, "%.3f", GpsState.totalM / 1000.0)).append(",km\n");
            sb.append("total,moving_s,").append(String.format(Locale.US, "%.1f", GpsState.totalMovingS)).append(",s\n");
            sb.append("total,trip_count,").append(GpsState.tripCount).append(",count\n");
            sb.append("last,distance_km,").append(String.format(Locale.US, "%.3f", GpsState.lastTripM / 1000.0)).append(",km\n");
            sb.append("last,moving_s,").append(String.format(Locale.US, "%.1f", GpsState.lastTripMovingS)).append(",s\n");
            sb.append("last,max_kmh,").append(String.format(Locale.US, "%.1f", GpsState.lastTripMaxSpeed)).append(",km/h\n");
            java.util.ArrayList<GpsState.HistEntry> hist = GpsState.getHistory();
            for (int i = 0; i < hist.size(); i++) {
                GpsState.HistEntry h = hist.get(i);
                String sec = "history_" + (i + 1);
                sb.append(sec).append(",distance_km,").append(String.format(Locale.US, "%.3f", h.m / 1000.0)).append(",km\n");
                sb.append(sec).append(",moving_s,").append(String.format(Locale.US, "%.1f", h.movingS)).append(",s\n");
                sb.append(sec).append(",max_kmh,").append(String.format(Locale.US, "%.1f", h.maxSpeed)).append(",km/h\n");
            }
            FileOutputStream out = new FileOutputStream(f);
            try {
                out.write(sb.toString().getBytes("UTF-8"));
                out.flush();
                try { out.getFD().sync(); } catch (Throwable ignored) { }
            } finally { out.close(); }
            advExportMsg = "已导出 " + f.getName() + "（点此重导）";
            if (listener != null) toast("统计已导出：" + f.getAbsolutePath());
        } catch (Throwable e) {
            if (listener != null) toast("导出失败：" + e.getClass().getSimpleName());
        }
        invalidate();
    }

    private static String unitLabel(int u) {
        return u == 1 ? "MPH" : (u == 2 ? "KNOTS" : "KM/H");
    }

    private boolean advTwoCol() { return !por() && dw >= 760; }

    /** 高级设置页右上角「报警音」胶囊按钮区域（竖屏/横屏统一宽度，避免挤压标题） */
    private int[] advAlarmPill() {
        int r = dw - 10;
        return new int[]{r - 158, 9, r, 47};
    }

    /** 高级设置页右上角「试听」胶囊按钮区域（位于报警音胶囊左侧，间隔 10） */
    private int[] advAuditionPill() {
        int ar = advAlarmPill()[0] - 10;
        return new int[]{ar - 86, 9, ar, 47};
    }

    private void ensureAuditionPool() {
        if (auditionPool != null) return;
        try {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            auditionPool = new SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attrs).build();
            auditionBeepId = auditionPool.load(getContext(), R.raw.alarm_beep, 1);
            auditionVoiceId = auditionPool.load(getContext(), R.raw.alarm_voice, 1);
            auditionVoiceEnId = auditionPool.load(getContext(), R.raw.alarm_voice_en, 1);
        } catch (Throwable ignored) { }
    }

    private void stopAudition() {
        if (auditionPool != null && auditionStreamId != 0) {
            try { auditionPool.stop(auditionStreamId); } catch (Throwable ignored) { }
        }
        auditionStreamId = 0;
    }

    private void releaseAudition() {
        stopAudition();
        try { if (auditionPool != null) { auditionPool.release(); auditionPool = null; } } catch (Throwable ignored) { }
        auditionBeepId = auditionVoiceId = auditionVoiceEnId = 0;
        try { if (auditionTone != null) { auditionTone.release(); auditionTone = null; } } catch (Throwable ignored) { }
    }

    /** 试听当前报警音模式：0=蜂鸣脉冲，1=语音播报（随语言选中文/English）；失败退回闹钟通道蜂鸣。 */
    private void playAlarmAudition() {
        int mode = GpsState.alarmSound;
        if (mode == 2) {
            toast("报警音已关闭，先点右侧切换开启");
            return;
        }
        stopAudition();
        try {
            ensureAuditionPool();
            int sid = (mode == 1)
                    ? (GpsState.language == 1 && auditionVoiceEnId != 0 ? auditionVoiceEnId : auditionVoiceId)
                    : auditionBeepId;
            if (auditionPool != null && sid != 0) {
                int ret = auditionPool.play(sid, 1f, 1f, 1, 0, 1f);
                if (ret != 0) {
                    auditionStreamId = ret;
                    toast(mode == 1 ? "正在试听：语音播报" : "正在试听：蜂鸣脉冲");
                    return;
                }
            }
        } catch (Throwable ignored) { }
        try {
            if (auditionTone == null) auditionTone = new ToneGenerator(AudioManager.STREAM_ALARM, 90);
            auditionTone.startTone(ToneGenerator.TONE_PROP_BEEP2, 350);
            toast("正在试听：蜂鸣脉冲");
        } catch (Throwable ignored) { }
    }

    private static String alarmModeLabel(int m) {
        return m == 1 ? "语音" : (m == 2 ? "关闭·仅振动" : "蜂鸣");
    }

    private static String calibPctLabel(int permille) {
        return String.format(Locale.US, "%+.1f%%", (permille - 1000) / 10.0);
    }

    private static String calibOffLabel(int kmh) {
        return String.format(Locale.US, "%+d km/h", kmh);
    }

    private static String calibSummary() {
        return calibPctLabel(GpsState.speedScalePermille) + " · " + calibOffLabel(GpsState.speedCompensation);
    }

    private int[] calibPanel() {
        int mw = Math.min(dw - 40, 560);
        int mh = 372;
        int l = (dw - mw) / 2, t = (dh - mh) / 2;
        return new int[]{l, t, l + mw, t + mh};
    }

    private int[] calibRowRect(int row) {
        int[] pn = calibPanel();
        int l = pn[0] + 16, r = pn[2] - 16;
        int top = pn[1] + 72 + row * 96;
        return new int[]{l, top, r, top + 88};
    }

    private int[] calibStepBtn(int row, int dir) {
        int[] rc = calibRowRect(row);
        int innerL = rc[0] + 14, innerR = rc[2] - 14;
        int bw = Math.min(112, (innerR - innerL) * 28 / 100);
        int y = rc[1] + 42;
        if (dir < 0) return new int[]{innerL, y, innerL + bw, y + 36};
        return new int[]{innerR - bw, y, innerR, y + 36};
    }

    private int[] calibFooterBtn(int idx) {
        int[] pn = calibPanel();
        int l = pn[0] + 16, r = pn[2] - 16, y = pn[1] + 272;
        int mid = (l + r) / 2;
        if (idx == 0) return new int[]{l, y, mid - 6, y + 48};
        return new int[]{mid + 6, y, r, y + 48};
    }

    /** 速度校准弹窗：比例补偿（±10%，步进 0.5%）+ 固定偏移（±5 km/h，步进 1） */
    private void composeCalibModal() {
        int[] pn = calibPanel();
        int l = pn[0], t = pn[1], r = pn[2], b = pn[3];
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xCC03070D);
        fc.drawRect(0, 0, dw, dh, p);
        roundBox(l, t, r, b, 16, C_PANEL, C_ACCENT, 2);
        font.drawLeft(fc, F_TITLE, "速度校准", l + 24, t + 28, C_TEXT);
        font.drawRight(fc, F_SMALL, "点按调整", r - 24, t + 28, C_LABEL);
        font.drawLeftTrunc(fc, F_SMALL, "显示速度 = GPS 速度 × (1 + 比例) + 固定偏移", l + 24, t + 58, r - l - 48, C_SUB);
        for (int row = 0; row < 2; row++) {
            int[] rc = calibRowRect(row);
            int rl = rc[0], rt = rc[1], rr = rc[2], rb = rc[3];
            roundBox(rl, rt, rr, rb, 10, C_ROW, C_FRAME_D, 1);
            String label = row == 0 ? "比例补偿" : "固定偏移";
            String desc = row == 0 ? "步进 0.5% · 范围 ±10%" : "步进 1 km/h · 范围 ±5 km/h";
            font.drawLeft(fc, F_HEAD, label, rl + 14, rt + 22, C_TEXT);
            font.drawRight(fc, F_SMALL, desc, rr - 14, rt + 22, C_LABEL);
            int[] mb = calibStepBtn(row, -1), pb = calibStepBtn(row, 1);
            drawBtn(mb[0], mb[1], mb[2], mb[3], row == 0 ? "-0.5%" : "-1 km/h", F_SMALL, true);
            drawBtn(pb[0], pb[1], pb[2], pb[3], row == 0 ? "+0.5%" : "+1 km/h", F_SMALL, true);
            String val = row == 0 ? calibPctLabel(GpsState.speedScalePermille) : calibOffLabel(GpsState.speedCompensation);
            font.drawCentered(fc, F_TITLE, val, (mb[2] + pb[0]) / 2, mb[1] + (mb[3] - mb[1]) / 2, C_ACCENT);
        }
        int[] rb = calibFooterBtn(0), db = calibFooterBtn(1);
        drawBtn(rb[0], rb[1], rb[2], rb[3], "重置为 0", F_HEAD, true);
        drawBtn(db[0], db[1], db[2], db[3], "完成", F_HEAD, true);
        font.drawLeftTrunc(fc, F_SMALL, "建议先保持默认 100.0% / 0；有稳定偏差再微调", l + 24, t + 340, r - l - 48, C_SUB);
    }

    private void handleCalibTap(float x, float y) {
        if (in(x, y, 6, 6, 56, 50)) { calibOpen = false; invalidate(); return; }
        int[] rb = calibFooterBtn(0), db = calibFooterBtn(1);
        if (in(x, y, rb[0], rb[1], rb[2], rb[3])) {
            GpsState.setSpeedScalePermille(1000);
            GpsState.setSpeedCompensation(0);
            invalidate();
            return;
        }
        if (in(x, y, db[0], db[1], db[2], db[3])) {
            calibOpen = false;
            toast("速度校准：" + calibSummary());
            invalidate();
            return;
        }
        for (int row = 0; row < 2; row++) {
            int[] mb = calibStepBtn(row, -1), pb = calibStepBtn(row, 1);
            int dir = 0;
            if (in(x, y, mb[0], mb[1], mb[2], mb[3])) dir = -1;
            else if (in(x, y, pb[0], pb[1], pb[2], pb[3])) dir = 1;
            if (dir != 0) {
                if (row == 0) GpsState.setSpeedScalePermille(GpsState.speedScalePermille + dir * 5);
                else GpsState.setSpeedCompensation(GpsState.speedCompensation + dir);
                invalidate();
                return;
            }
        }
    }
    /** 竖屏或宽画布使用「标签 / 数值 / 说明」三层堆叠瓦片，横屏窄画布用左右平铺 */
    private boolean advStacked() { return por() || dw >= 760; }

    private int advTileH() {
        int areaH = (dh - 60) - 10 - 66;
        int gap = 8;
        int h;
        if (por()) {
            h = (areaH - gap * 5) / 6;
            if (h > 118) h = 118;
            if (h < 56) h = 56;
            return h;
        }
        if (advTwoCol()) {
            h = (areaH - gap * 2) / 3;
            if (h > 136) h = 136;
            if (h < 78) h = 78;
        } else {
            h = (areaH - gap * 5) / 6;
            if (h > 76) h = 76;
            if (h < 42) h = 42;
        }
        return h;
    }

    /** 瓦片间距：竖屏按剩余高度放大（上限 28），避免整页重心偏上、底部留白 */
    private int advGapY() {
        if (!por()) return 8;
        int areaH = (dh - 60) - 10 - 66;
        int g = (areaH - 6 * advTileH()) / 5;
        return Math.max(8, Math.min(28, g));
    }

    private int[] advTileRect(int idx) {
        int gap = advGapY(), h = advTileH();
        int areaH = (dh - 60) - 10 - 66;
        boolean two = advTwoCol();
        int rows = two ? 3 : 6;
        int total = rows * h + (rows - 1) * gap;
        int top = 66 + Math.max(0, (areaH - total) / 2);
        int row = two ? idx / 2 : idx;
        int col = two ? idx % 2 : 0;
        if (two) {
            int cw = (dw - 32 - gap) / 2;
            int l = 16 + col * (cw + gap);
            int y = top + row * (h + gap);
            return new int[]{l, y, l + cw, y + h};
        }
        int y = top + row * (h + gap);
        return new int[]{16, y, dw - 16, y + h};
    }

    private static String themeEffectLabel(int e) {
        return e == 1 ? "霓虹辉光" : (e == 2 ? "极简哑光" : "标准玻璃");
    }

    private static String themeEffectDesc(int e) {
        return e == 1 ? "加强外圈辉光与描边，适合深色皮肤"
                : (e == 2 ? "去外发光与高光，扁平哑光更省性能" : "均衡：柔光 + 双层描边 + 顶部高光");
    }

    private static String displayModeLabel(int dm) {
        return dm == 2 ? "HUD 镜像" : (dm == 1 ? "开启（35%）" : "标准");
    }

    /** 显示与主题弹窗：显示模式三档 + 主题效果三档（含胶囊预览），高度 350 适配横竖屏与 800×480。 */
    private int[] dispPanel() {
        int mw = Math.min(dw - 40, 560);
        int mh = 350;
        int l = (dw - mw) / 2, t = (dh - mh) / 2;
        return new int[]{l, t, l + mw, t + mh};
    }

    /** 显示与主题弹窗右上角「自动夜间」开关 */
    private int[] dispAutoRect() {
        int[] pn = dispPanel();
        return new int[]{pn[2] - 154, pn[1] + 8, pn[2] - 12, pn[1] + 46};
    }

    private int[] dispOptRect(int row, int idx) {
        int[] pn = dispPanel();
        int l = pn[0] + 16, r = pn[2] - 16, gap = 8;
        int bw = (r - l - gap * 2) / 3;
        int x = l + idx * (bw + gap);
        int y = row == 0 ? pn[1] + 70 : pn[1] + 198;
        return new int[]{x, y, x + bw, y + 42};
    }

    private int[] dispPreviewRect() {
        int[] pn = dispPanel();
        int w = Math.min(220, pn[2] - pn[0] - 100);
        int l = (dw - w) / 2;
        return new int[]{l, pn[1] + 144, l + w, pn[1] + 186};
    }

    private int[] dispFooterBtn() {
        int[] pn = dispPanel();
        return new int[]{pn[0] + 16, pn[1] + 270, pn[2] - 16, pn[1] + 314};
    }

    private void composeDispModal() {
        int[] pn = dispPanel();
        int l = pn[0], t = pn[1], r = pn[2], b = pn[3];
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xCC03070D);
        fc.drawRect(0, 0, dw, dh, p);
        roundBox(l, t, r, b, 16, C_PANEL, C_ACCENT, 2);
        font.drawLeft(fc, F_TITLE, "显示与主题", l + 24, t + 28, C_TEXT);
        int[] ar = dispAutoRect();
        drawGlassCapsule(ar[0], ar[1], ar[2], ar[3], C_ACCENT, 34, 26, 205, 62, 92);
        font.drawCentered(fc, F_SMALL, "自动夜间：" + (GpsState.autoNightDim ? "开" : "关"), (ar[0] + ar[2]) / 2, (ar[1] + ar[3]) / 2, GpsState.autoNightDim ? C_ACCENT : C_SUB);
        int dm = GpsState.hudMirror ? 2 : (GpsState.effectiveNightDim() ? 1 : 0);
        String[] modes = {"标准", "夜间 35%", "HUD 镜像"};
        font.drawLeft(fc, F_SMALL, "显示模式", l + 20, t + 56, C_SUB);
        for (int i = 0; i < 3; i++) {
            int[] rc = dispOptRect(0, i);
            drawChip(rc[0], rc[1], rc[2], rc[3], modes[i], dm == i);
        }
        String[] effs = {"标准玻璃", "霓虹辉光", "极简哑光"};
        font.drawLeft(fc, F_SMALL, "主题效果", l + 20, t + 130, C_SUB);
        int[] pr = dispPreviewRect();
        drawGlassCapsule(pr[0], pr[1], pr[2], pr[3], C_ACCENT, 34, 26, 205, 62, 92);
        font.drawCentered(fc, F_SMALL, "胶囊玻璃预览", (pr[0] + pr[2]) / 2, (pr[1] + pr[3]) / 2, C_ACCENT);
        for (int i = 0; i < 3; i++) {
            int[] rc = dispOptRect(1, i);
            drawChip(rc[0], rc[1], rc[2], rc[3], effs[i], GpsState.themeEffect == i);
        }
        font.drawCentered(fc, F_SMALL, themeEffectDesc(GpsState.themeEffect), dw / 2, t + 258, C_SUB);
        int[] fb = dispFooterBtn();
        drawBtn(fb[0], fb[1], fb[2], fb[3], "完成", F_HEAD, true);
    }

    private void handleDispTap(float x, float y) {
        if (in(x, y, 6, 6, 56, 50)) { dispOpen = false; invalidate(); return; }
        int[] ft = dispFooterBtn();
        if (in(x, y, ft[0], ft[1], ft[2], ft[3])) { dispOpen = false; invalidate(); return; }
        int[] ar = dispAutoRect();
        if (in(x, y, ar[0], ar[1], ar[2], ar[3])) {
            GpsState.setAutoNightDim(!GpsState.autoNightDim);
            applyNightDimFromSettings();
            toast("自动夜间亮度：" + (GpsState.autoNightDim ? "开启（19:00–07:00）" : "关闭"));
            invalidate();
            return;
        }
        for (int i = 0; i < 3; i++) {
            int[] rc = dispOptRect(0, i);
            if (in(x, y, rc[0], rc[1], rc[2], rc[3])) {
                GpsState.setAutoNightDim(false);
                GpsState.setNightDim(i == 1);
                GpsState.setHudMirror(i == 2);
                applyNightDimFromSettings();
                toast("显示模式：" + displayModeLabel(i));
                invalidate();
                return;
            }
        }
        for (int i = 0; i < 3; i++) {
            int[] rc = dispOptRect(1, i);
            if (in(x, y, rc[0], rc[1], rc[2], rc[3])) {
                GpsState.setThemeEffect(i);
                toast("主题效果：" + themeEffectLabel(i));
                invalidate();
                return;
            }
        }
    }

    private void composeAdv() {
        composeHeader("高级设置");
        int[] ap = advAlarmPill();
        int[] ab = advAuditionPill();
        boolean audOn = GpsState.alarmSound != 2;
        if (!por()) font.drawRight(fc, F_SMALL, "点按切换", ab[0] - 12, 28, C_LABEL);
        drawBtn(ab[0], ab[1], ab[2], ab[3], "试听", F_SMALL, audOn);
        drawBtn(ap[0], ap[1], ap[2], ap[3], "报警音：" + alarmModeLabel(GpsState.alarmSound), F_SMALL, audOn);
        int dm = GpsState.hudMirror ? 2 : (GpsState.effectiveNightDim() ? 1 : 0);
        String[] names = {"超速提醒", "GPS 滤波", "速度校准", "速度单位", "显示模式", "语言 / Language"};
        String[] valStr = {
                GpsState.speedLimitKmh <= 0 ? "关闭" : GpsState.speedLimitKmh + " km/h",
                filterLabel(GpsState.filterMode),
                calibSummary(),
                unitLabel(GpsState.unitMode),
                displayModeLabel(dm),
                GpsState.language == 1 ? "English" : "中文"
        };
        String[] desc = {
                "关 / 30 / 40 / 50 / 60 / 70 / 80 / 100 / 120 km/h",
                "标准推荐 · 平稳更稳 · 灵敏更跟手",
                "点按打开比例 / 固定偏移校准",
                "KM/H · MPH · KNOTS 同步换算",
                "主题效果：" + themeEffectLabel(GpsState.themeEffect) + " · 点按设置",
                "中文 / English 即时切换"
        };
        int[] barCols = {C_RED, C_GREEN, C_ACCENT, C_ACCENT, C_ACCENT, C_ACCENT};
        int[] valCols = {
                GpsState.speedLimitKmh <= 0 ? C_LABEL : C_RED,
                C_GREEN, C_ACCENT, C_ACCENT,
                dm == 0 ? C_ACCENT : C_YEL,
                C_ACCENT
        };
        boolean two = advTwoCol();
        boolean stacked = advStacked();
        for (int i = 0; i < 6; i++) {
            int[] rc = advTileRect(i);
            int l = rc[0], y = rc[1], r = rc[2], b = rc[3], h = b - y;
            boolean offTile = (i == 0 && GpsState.speedLimitKmh <= 0);
            roundBox(l, y, r, b, 12, C_PANEL, C_FRAME, 1);
            rect(l + 14, y + 14, l + 17, b - 14, offTile ? C_ACC_DIM : barCols[i]);
            if (stacked) {
                int labCy = y + Math.max(por() ? 18 : 20, h * 21 / 100);
                int valCy = y + h * 50 / 100;
                int descCy = y + h - Math.max(por() ? 16 : 18, h * 16 / 100);
                font.drawLeft(fc, F_SMALL, names[i], l + 28, labCy, C_SUB);
                font.drawLeft(fc, F_TITLE, valStr[i], l + 28, valCy, valCols[i]);
                font.drawLeftTrunc(fc, F_SMALL, desc[i], l + 28, descCy, r - l - 56, C_LABEL);
            } else {
                int topCy = y + Math.max(16, h * 32 / 100);
                int descCy = y + h - Math.max(12, h * 20 / 100);
                font.drawLeft(fc, F_HEAD, names[i], l + 28, topCy, C_TEXT);
                font.drawRight(fc, F_TITLE, valStr[i], r - 24, topCy, valCols[i]);
                font.drawLeftTrunc(fc, F_TINY, desc[i], l + 28, descCy, r - l - 56, C_LABEL);
            }
        }
        int bt = dh - 60;
        drawBtn(16, bt, dw - 16, bt + 48, advExportMsg.isEmpty() ? "导出统计 CSV（本次 / 累计 / 上次行程）" : advExportMsg, F_HEAD, true);
        if (dispOpen) composeDispModal();
        else if (calibOpen) composeCalibModal();
    }

    private void composeHw() {
        composeHeader("硬件信息", true);
        int bt = hwBtnTop();
        int top = hwListTop(), gapY = hwGapY();
        int rowH = hwRowH();
        int cols = hwCols();
        int colW = cols == 1 ? dw - 32 : (dw - 40 - 16) / 2;
        int pages = (hwItems.size() + HW_PER_PAGE - 1) / HW_PER_PAGE;
        if (pages < 1) pages = 1;
        if (hwPage >= pages) hwPage = pages - 1;
        if (hwPage < 0) hwPage = 0;
        int start = hwPage * HW_PER_PAGE;
        for (int i = 0; i < HW_PER_PAGE; i++) {
            int idx = start + i;
            if (idx >= hwItems.size()) break;
            int col = i % cols, row = i / cols;
            int l = cols == 1 ? 16 : 20 + col * (colW + 16);
            int r = l + colW;
            int y = top + row * (rowH + gapY);
            roundBox(l, y, r, y + rowH, 9, C_ROW, C_FRAME_D, 1);
            rect(l + 8, y + 10, l + 11, y + rowH - 10, (i % 2 == 0) ? C_ACCENT : C_ACC_DIM);
            int ly = y + Math.max(14, rowH * 29 / 100);
            int vy = y + Math.max(34, rowH * 70 / 100);
            String[] item = hwItems.get(idx);
            font.drawLeft(fc, F_SMALL, item[0], l + 22, ly, C_SUB);
            sysDrawLeftTrunc(sysBody, item[1], l + 22, vy, r - l - 34, C_TEXT);
        }
        int[] pb = hwPrevBtn(), nb = hwNextBtn();
        drawBtn(pb[0], bt, pb[1], bt + 46, "上一页", F_HEAD, hwPage > 0);
        drawBtn(nb[0], bt, nb[1], bt + 46, "下一页", F_HEAD, hwPage + 1 < pages);
        font.drawCentered(fc, F_SMALL, por()
                ? "第 " + (hwPage + 1) + "/" + pages + " 页 · " + hwItems.size() + " 项"
                : "第 " + (hwPage + 1) + " / " + pages + " 页 · 共 " + hwItems.size() + " 项", dw / 2, bt + 23, C_SUB);
    }

    /** 页头状态卡：横屏单行左右分区，竖屏拆两行（状态在上、明细在下），避免 450 宽挤压 */
    private void banner(String st, int col, String right) {
        roundBox(16, 64, dw - 16, detBannerBot(), 12, C_PANEL, C_FRAME, 1);
        if (por()) {
            dot(36, 86, 5, col);
            font.drawLeft(fc, F_HEAD, st, 50, 86, col);
            if (right != null && !right.isEmpty()) sysDrawLeftTrunc(sysSmall, right, 50, 108, dw - 66, C_SUB);
        } else {
            dot(36, 82, 5, col);
            font.drawLeft(fc, F_HEAD, st, 50, 82, col);
            sysDrawRight(sysSmall, right, dw - 32, 82, C_SUB);
        }
    }

    private void detBanner(String st, String right, int col) { banner(st, col, right); }

    private int rowValX(String label) {
        int lw = (font.width8(F_SMALL, label) + 255) >> 8;
        int x = Math.max(158, 38 + lw + 14);
        return Math.min(x, Math.max(158, dw / 3));
    }

    private void detRow(int idx, int count, String label, String value, int col, int fid) {
        detRow(idx, count, label, value, col, fid, false);
    }

    /** 详情行：wrap=true 用于关于页，竖屏长文本折成最多两行、横屏自动降一档字号，保证事实完整不被截断 */
    private void detRow(int idx, int count, String label, String value, int col, int fid, boolean wrap) {
        int h = detRowH(count);
        int y = detRowTop() + idx * (h + detRowGap());
        String v = value == null ? "--" : value;
        roundBox(16, y, dw - 16, y + h, 8, C_ROW, C_FRAME_D, 1);
        if (por()) {
            rect(24, y + 9, 27, y + h - 9, (idx % 2 == 0) ? C_ACCENT : C_ACC_DIM);
            if (wrap) {
                String text = Lang.tr(v);
                float maxW = dw - 72;
                java.util.ArrayList<String> lines = sysWrapLines(sysSmall, text, maxW);
                if (lines.size() > 2) {
                    String rest = lines.get(1);
                    for (int k = 2; k < lines.size(); k++) rest += lines.get(k);
                    lines = new java.util.ArrayList<>();
                    lines.add(sysWrapLines(sysSmall, text, maxW).get(0));
                    lines.add(sysEllipsize(sysSmall, rest, maxW));
                }
                boolean tight = lines.size() > 1 && h < 75;
                float fs = tight ? 15f : 17f;
                float labelOff = tight ? 9f : Math.max(10f, Math.min(17f, h * 0.18f));
                float labelCy = y + labelOff;
                font.drawLeft(fc, F_SMALL, label, 38, (int) labelCy, C_SUB);
                float lineH = tight ? 18f : 21f;
                float cy0;
                if (tight) {
                    cy0 = y + 31f;
                } else {
                    float blockCy = (labelOff + 9f + h - 6f) / 2f;
                    cy0 = y + blockCy - (lines.size() - 1) * lineH / 2f;
                }
                float oldSize = sysSmall.getTextSize();
                if (fs != oldSize) sysSmall.setTextSize(fs);
                for (int k = 0; k < lines.size(); k++) sysDrawLeftRaw(sysSmall, lines.get(k), 38, cy0 + k * lineH, col);
                if (fs != oldSize) sysSmall.setTextSize(oldSize);
                return;
            }
            font.drawLeft(fc, F_SMALL, label, 38, y + h / 2 - 20, C_SUB);
            sysDrawLeftTrunc(sysBody, v, 38, y + h / 2 + 11, dw - 72, col);
            return;
        }
        int cy = y + h / 2;
        int vx = rowValX(label);
        rect(24, y + 6, 27, y + h - 6, (idx % 2 == 0) ? C_ACCENT : C_ACC_DIM);
        font.drawLeft(fc, F_SMALL, label, 38, cy, C_SUB);
        float maxW = dw - vx - 34;
        String tr = Lang.tr(v);
        if (wrap && sysBody.measureText(tr) > maxW && sysSmall.measureText(tr) <= maxW) {
            sysDrawLeftTruncRaw(sysSmall, tr, vx, cy, maxW, col);
        } else {
            sysDrawLeftTrunc(sysBody, v, vx, cy, maxW, col);
        }
    }

    private void composeWifi() {
        composeHeader("WiFi 检测");
        detBanner(wifiStatus, wifiStatusRight, wifiStatusCol);
        for (int i = 0; i < wifiLab.length; i++) {
            int col = (i == 1 || i == 2 || i == 5) ? C_ACCENT : (i == 7 ? C_SUB : C_TEXT);
            detRow(i, wifiLab.length, wifiLab[i], wifiVal[i] == null ? "--" : wifiVal[i], col, F_BODY);
        }
        int bt = detBtnTop();
        int[] b0 = gnssBottomBtn(0), b1 = gnssBottomBtn(1);
        drawBtn(b0[0], bt, b0[1], bt + 52, "打开 WLAN 设置", F_HEAD, true);
        drawBtn(b1[0], bt, b1[1], bt + 52, "刷新检测", F_HEAD, true);
    }

    private void composeSim() {
        composeHeader("SIM 卡检测");
        detBanner(simStatus, simStatusRight, simStatusCol);
        for (int i = 0; i < simLab.length; i++) {
            int col = (i == 1 || i == 2 || i == 4) ? C_ACCENT : ((i == 7 || i == 8) ? C_SUB : C_TEXT);
            detRow(i, simLab.length, simLab[i], simVal[i] == null ? "--" : simVal[i], col, F_BODY);
        }
        int bt = detBtnTop();
        int[] b0 = gnssBottomBtn(0), b1 = gnssBottomBtn(1);
        drawBtn(b0[0], bt, b0[1], bt + 52, "打开网络设置", F_HEAD, true);
        drawBtn(b1[0], bt, b1[1], bt + 52, "刷新检测", F_HEAD, true);
    }

    private static final String FEEDBACK_NEW_ISSUE = "https://github.com/hsdcy/GPSSpeed/issues/new?template=bug_report.yml";
    private static final String ABOUT_REPO_URL = "https://github.com/hsdcy/GPSSpeed";

    private int[] aboutBtn(int i) {
        int gap = 8, bw = (dw - 32 - gap * 2) / 3;
        int l = 16 + i * (bw + gap);
        return new int[]{l, i == 2 ? dw - 16 : l + bw};
    }

    private boolean openExternalUrl(String url) {
        try {
            Intent it = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(it);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    /** 问题反馈：把版本/机型/分辨率预填进 GitHub Issue 表单，并把诊断模板复制到剪贴板；应用本身不联网 */
    private void openAboutFeedback() {
        Context ctx = getContext();
        String ver = "未知", code = "";
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            ver = pi.versionName == null ? "未知" : pi.versionName;
            long vc = (Build.VERSION.SDK_INT >= 28) ? pi.getLongVersionCode() : pi.versionCode;
            code = String.valueOf(vc);
        } catch (Throwable ignored) { }
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        int wpx = Math.max(dm.widthPixels, dm.heightPixels), hpx = Math.min(dm.widthPixels, dm.heightPixels);
        String dev = Build.MANUFACTURER + " " + Build.MODEL + " · " + wpx + "×" + hpx + " · Android " + Build.VERSION.RELEASE;
        Configuration cfg = ctx.getResources().getConfiguration();
        boolean car = (cfg.uiMode & Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_CAR;
        String platform = (car || cfg.smallestScreenWidthDp >= 600) ? "Android 车机 / 平板" : "Android 手机";
        String vstr = "v" + ver + " · Build " + code;
        String diag;
        if (GpsState.language == 1) {
            diag = "[GPSSpeed Bug Report]\n"
                    + "Platform: " + Lang.tr(platform) + "\n"
                    + "Version: " + vstr + "\n"
                    + "Device & screen: " + dev + "\n"
                    + "Language: English\n"
                    + "Steps to reproduce:\n1. \n2. \n3. \n"
                    + "Expected result: \nActual result: \n"
                    + "Extra info: (log excerpt, stats.csv or feedback.txt)\n";
        } else {
            diag = "【GPS测速 Bug 反馈】\n"
                    + "平台：" + platform + "\n"
                    + "版本：" + vstr + "\n"
                    + "设备与屏幕：" + dev + "\n"
                    + "界面语言：中文\n"
                    + "复现步骤：\n1. \n2. \n3. \n"
                    + "期望结果：\n实际结果：\n"
                    + "附加信息：（日志片段、stats.csv 或 feedback.txt）\n";
        }
        boolean fileOk = false;
        try {
            File dir = ctx.getExternalFilesDir(null);
            if (dir == null) dir = ctx.getFilesDir();
            File ff = new File(dir, "feedback.txt");
            FileOutputStream fo = new FileOutputStream(ff);
            try { fo.write(diag.getBytes("UTF-8")); fo.flush(); try { fo.getFD().sync(); } catch (Throwable ignored) { } } finally { fo.close(); }
            fileOk = true;
        } catch (Throwable ignored) { }
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("GPSSpeed feedback", diag));
        } catch (Throwable ignored) { }
        String url = FEEDBACK_NEW_ISSUE
                + "&title=" + Uri.encode("[Bug] ")
                + "&platform=" + Uri.encode(platform)
                + "&app_version=" + Uri.encode(vstr)
                + "&device=" + Uri.encode(dev);
        boolean ok = openExternalUrl(url);
        if (ok) toast(fileOk ? "已打开反馈页，诊断信息已复制并导出 feedback.txt" : "已打开反馈页，诊断信息已复制");
        else toast(fileOk ? "未找到浏览器，诊断信息已复制并导出 feedback.txt" : "未找到浏览器，诊断信息已复制");
    }

    private void composeAbout() {
        composeHeader("关于详情");
        detBanner(aboutStatus, aboutStatusRight, C_GREEN);
        for (int i = 0; i < aboutLab.length; i++) {
            int col = (i == 1 || i == 2 || i == 8) ? C_ACCENT : (i >= 6 ? C_SUB : C_TEXT);
            detRow(i, aboutLab.length, aboutLab[i], aboutVal[i] == null ? "--" : aboutVal[i], col, F_BODY, true);
        }
        int bt = detBtnTop();
        int[] b0 = aboutBtn(0), b1 = aboutBtn(1), b2 = aboutBtn(2);
        drawBtn(b0[0], bt, b0[1], bt + 52, "问题反馈", F_HEAD, true);
        drawBtn(b1[0], bt, b1[1], bt + 52, "刷新信息", F_HEAD, true);
        drawBtn(b2[0], bt, b2[1], bt + 52, "返回设置首页", F_HEAD, true);
    }

    /** 列表空态：带底板的多行居中文案，超长自动折行，绝不溢出画布 */
    private void emptyStateCard(String msg) {
        float maxW = Math.min(dw - 96, 620);
        java.util.ArrayList<String> lines = sysWrapLines(sysBody, Lang.tr(msg), maxW);
        if (lines.isEmpty()) return;
        float lineH = por() ? 30 : 26;
        float top0 = rowY0() + 8, bot0 = fileBtnTop() - 10;
        float cx = dw / 2f, cy = (top0 + bot0) / 2f;
        float w = 0;
        for (String ln : lines) w = Math.max(w, sysBody.measureText(ln));
        w = Math.min(Math.max(w + 56, 220), dw - 32);
        float h = lines.size() * lineH + 36;
        int cl = Math.round(cx - w / 2f), cr = Math.round(cx + w / 2f);
        int ct = Math.round(cy - h / 2f), cb = Math.round(cy + h / 2f);
        roundBox(cl, ct, cr, cb, 12, C_ROW, C_FRAME_D, 1);
        rect(cl + 14, ct + 14, cl + 17, cb - 14, C_ACC_DIM);
        sysDrawCenteredBlock(sysBody, msg, cx + 1.5f, cy, maxW, lineH, C_LABEL);
    }

    private void composeFiles() {
        composeHeader("文件管理");
        drawGlassIcon(dw - 30, 28, 44, 36, C_ACCENT, 2);   // 右上角搜索按钮
        String path = curDir == null ? "/" : curDir.getAbsolutePath();
        sysDrawLeftTruncRaw(sysBody, path, 18, 73, dw - 36, C_ACCENT);
        int[] q0 = quickBtn(0), q1 = quickBtn(1), q2 = quickBtn(2), q3 = quickBtn(3);
        drawChip(q0[0], chipTop(0), q0[1], chipBot(0), "内部存储", false);
        drawChip(q1[0], chipTop(1), q1[1], chipBot(1), "应用目录", false);
        drawChip(q2[0], chipTop(2), q2[1], chipBot(2), "排序：" + SORT_LABEL[sortMode], false);
        drawChip(q3[0], chipTop(3), q3[1], chipBot(3), showHidden ? "隐藏：开" : "隐藏：关", showHidden);

        int rows = fileRows();
        int pages = (files.size() + rows - 1) / rows; if (pages < 1) pages = 1;
        if (fileMulti) {
            font.drawLeft(fc, F_SMALL, "多选模式 · 已选 " + fileSel.size() + " 项 · 点按切换", 18, fileMetaY(), C_ACCENT);
            font.drawRight(fc, F_SMALL, "返回键取消", dw - 20, fileMetaY(), C_LABEL);
        } else {
            font.drawLeft(fc, F_SMALL, "共 " + files.size() + " 项 · 第 " + (fTop / rows + 1) + "/" + pages + " 页"
                    + (files.size() >= 300 ? " · 最多显示 300 项" : ""), 18, fileMetaY(), C_LABEL);
            if (!canReadPublicStorage() && fileQuery.isEmpty())
                font.drawRight(fc, F_SMALL, "未授权 · 点「内部存储」授权", dw - 20, fileMetaY(), C_YEL);
            else if (fileQuery.isEmpty())
                font.drawRight(fc, F_SMALL, por() ? "点按 · 长按多选 · 滑动翻页" : "点按打开 · 长按多选 · 滑动翻页 · 左上角退出", dw - 20, fileMetaY(), C_LABEL);
            else
                font.drawRight(fc, F_SMALL, "搜索: " + fileQuery + "（点搜索清除）", dw - 20, fileMetaY(), C_ACCENT);
        }

        int rh = rowH(), bh = rh - 4;
        for (int i = 0; i < rows; i++) {
            int idx = fTop + i;
            int y = rowY0() + i * rh;
            int cy = y + rh / 2;
            if (idx >= files.size()) break;
            FItem it = files.get(idx);
            boolean selected = fileMulti && isFileSelected(it);
            if (selected) roundBox(16, y, dw - 16, y + bh, 10, C_BTNHI, C_ACCENT, 1);
            else if (!fileMulti && idx == fSel) roundBox(16, y, dw - 16, y + bh, 10, C_BTNHI, C_ACCENT, 1);
            else roundBox(16, y, dw - 16, y + bh, 10, C_ROW, C_FRAME_D, 1);
            if (it.isDir) {
                roundBox(28, cy - 7, 48, cy + 8, 3, C_YEL, C_YEL, 1);
                rect(28, cy - 9, 40, cy - 5, C_YEL);
            } else {
                String ext = extOf(it.name);
                int ic = C_SUB;
                if (ext.equals("apk")) ic = C_ACCENT;
                else if (ext.equals("txt") || ext.equals("ini") || ext.equals("cfg") || ext.equals("md")
                        || ext.equals("log") || ext.equals("csv") || ext.equals("xml") || ext.equals("json")) ic = C_GREEN;
                roundBox(30, cy - 10, 46, cy + 9, 3, 0xFF081420, ic, 1);
                rect(35, cy - 2, 41, cy, ic);
                rect(35, cy + 3, 41, cy + 5, ic);
            }
            sysDrawLeftTruncRaw(sysBody, it.name, 58, cy, dw - (fileMulti ? 236 : 178), C_TEXT);
            if (fileMulti) {
                // 多选勾选框
                int cbL = dw - 54, cbT = cy - 10;
                roundBox(cbL, cbT, cbL + 20, cbT + 20, 5, selected ? C_ACCENT : 0xFF0A1626, selected ? C_ACCENT : C_FRAME, 1.4f);
                if (selected) {
                    line(cbL + 4, cbT + 10, cbL + 8, cbT + 15, 2.2f, 0xFF04121E);
                    line(cbL + 8, cbT + 15, cbL + 16, cbT + 5, 2.2f, 0xFF04121E);
                }
                if (!it.isDir) font.drawRight(fc, F_SMALL, fmtBytes(it.sizeBytes), dw - 66, cy, C_SUB);
                else font.drawRight(fc, F_SMALL, "文件夹", dw - 66, cy, C_YEL);
            } else if (it.isDir) drawChevronRight(dw - 30, cy, C_YEL, 7.2f, 4.0f, 2.0f);
            else font.drawRight(fc, F_SMALL, fmtBytes(it.sizeBytes), dw - 30, cy, C_SUB);
        }
        if (files.isEmpty()) emptyStateCard(fileMsg.isEmpty() ? "（空文件夹）" : fileMsg);
        int bt = fileBtnTop();
        int[] b0 = fileBottomBtn(0), b1 = fileBottomBtn(1), b2 = fileBottomBtn(2);
        if (fileMulti) {
            boolean allSel = !files.isEmpty() && fileSel.size() >= files.size();
            drawBtn(b0[0], bt, b0[1], bt + 52, allSel ? "取消全选" : "全选", F_HEAD, !files.isEmpty());
            drawBtn(b1[0], bt, b1[1], bt + 52, "分享/打开方式", F_HEAD, !fileSel.isEmpty());
            drawBtn(b2[0], bt, b2[1], bt + 52, "删除", F_HEAD, !fileSel.isEmpty());
        } else {
            drawBtn(b0[0], bt, b0[1], bt + 52, "上一级", F_HEAD, curDir != null && curDir.getParentFile() != null);
            drawBtn(b1[0], bt, b1[1], bt + 52, "上一页", F_HEAD, fTop > 0);
            drawBtn(b2[0], bt, b2[1], bt + 52, "下一页", F_HEAD, fTop + rows < files.size());
        }
    }

    private void composeText() {
        composeHeader("文本查看");
        int lines = textPageLines();
        int totalPages = (textLines.size() + lines - 1) / lines;
        if (totalPages < 1) totalPages = 1;
        int cur = textTop / lines + 1;
        String meta = textEnc + " · " + fmtBytes(textBytes) + " · " + textLines.size() + " 行";
        int bt = textBtnTop();
        if (por()) {
            // 竖屏：文件名独占一行，编码/体积信息放第二行，阅读区从 124 起
            sysDrawLeftTruncRaw(sysBody, textName, 18, 76, dw - 36, C_ACCENT);
            font.drawLeft(fc, F_SMALL, meta, 18, 100, C_SUB);
            hline(16, dw - 16, 112, C_FRAME_D);
        } else {
            sysDrawLeftTruncRaw(sysBody, textName, 18, 72, Math.max(200, dw - 300), C_ACCENT);
            font.drawRight(fc, F_SMALL, meta, dw - 18, 72, C_SUB);
            hline(16, dw - 16, 88, C_FRAME_D);
        }
        for (int i = 0; i < lines; i++) {
            int idx = textTop + i;
            if (idx >= textLines.size()) break;
            int cy = textStartY() + i * textLineH();
            sysDrawLeftTruncRaw(sysText, textLines.get(idx), 20, cy, dw - 40, C_TEXT);
        }
        int[] b0 = textBtn(0), b1 = textBtn(1), b2 = textBtn(2);
        if (por()) {
            String pg = "第 " + cur + " / " + totalPages + " 页";
            font.drawRight(fc, F_SMALL, pg, dw - 18, bt - 13, C_SUB);
            font.drawLeft(fc, F_SMALL, textName, 18, bt - 13, C_LABEL);
        } else {
            font.drawRight(fc, F_SMALL, "第 " + cur + " / " + totalPages + " 页", dw - 18, bt + 27, C_SUB);
        }
        drawBtn(b0[0], bt, b0[1], bt + 54, "上一页", F_HEAD, textTop > 0);
        drawBtn(b1[0], bt, b1[1], bt + 54, "下一页", F_HEAD, textTop + lines < textLines.size());
        drawBtn(b2[0], bt, b2[1], bt + 54, "返回列表", F_HEAD, true);
    }

    // GNSS 详情单行（标签 + 实时数值）
    private void gnssRow(int idx, String label, String value, int valCol, int valFont, int valueMaxW) {
        int y = gnssRowY(idx), h = gnssRowH();
        int cy = y + h / 2;
        if (por()) {
            // 竖屏：标签一行、数值一行，长文本（数据来源 / NMEA）不再被挤断
            roundBox(16, y, dw - 16, y + h, 8, C_ROW, C_FRAME_D, 1);
            rect(24, y + 9, 27, y + h - 9, (idx % 2 == 0) ? C_ACCENT : C_ACC_DIM);
            font.drawLeft(fc, F_SMALL, label, 38, y + h / 2 - 20, C_SUB);
            sysDrawLeftTrunc(valFont == F_SMALL ? sysSmall : sysBody, value, 38, y + h / 2 + 11, dw - 72, valCol);
            return;
        }
        int vx = rowValX(label);
        int avail = dw - vx - 34;
        int mw = Math.min(avail, Math.max(80, valueMaxW - (vx - 158)));
        roundBox(16, y, dw - 16, y + h, 8, C_ROW, C_FRAME_D, 1);
        rect(24, y + 8, 27, y + h - 8, (idx % 2 == 0) ? C_ACCENT : C_ACC_DIM);
        font.drawLeft(fc, F_SMALL, label, 38, cy, C_SUB);
        font.drawLeftTrunc(fc, valFont, value, vx, cy, mw, valCol);
    }

    private void composeGnss() {
        composeHeader("GNSS 检测");
        boolean perm = GpsState.permissionOk;
        boolean locOn = GpsState.locationEnabled;
        boolean fix = GpsState.fix;
        String st; int stCol;
        if (!perm) { st = "定位未授权"; stCol = C_RED; }
        else if (fix) { st = "已定位"; stCol = C_GREEN; }
        else if (!locOn) { st = "GPS 未开启 / 搜索中"; stCol = C_YEL; }
        else { st = "搜索中…"; stCol = C_YEL; }

        int age = fix ? GpsState.getFixAgeSec() : -1;
        String ageStr = (age >= 0) ? ("更新 " + age + " 秒前") : "等待定位数据";
        banner(st, stCol, "卫星 可见 " + GpsState.satsView + " · 参与 " + GpsState.satsUsed + "    " + ageStr);

        int maxW = dw - 158 - 34;
        gnssRow(0, "定位权限", perm ? "已授权（精确位置）" : "未授权（请到系统设置开启）", perm ? C_GREEN : C_RED, F_BODY, maxW);
        gnssRow(1, "位置服务", locOn ? "GPS 已开启" : "GPS 未开启 / 未知", locOn ? C_GREEN : C_YEL, F_BODY, maxW);
        gnssRow(2, "数据来源", Build.VERSION.SDK_INT >= 24 ? "内置 GNSS · NMEA + GnssStatus" : "内置 GNSS · NMEA + Location", C_SUB, F_BODY, maxW);
        String statusVal = (fix ? "已定位（3D Fix）" : "搜索中") + " · 可见 " + GpsState.satsView + " / 参与 " + GpsState.satsUsed + " 颗";
        gnssRow(3, "定位状态", statusVal, fix ? C_GREEN : C_YEL, F_BODY, maxW);

        int y4 = gnssRowY(4), h4 = gnssRowH(), cy4 = y4 + h4 / 2;
        String coord;
        if (fix) {
            coord = String.format(Locale.US, "%s %.6f°   %s %.6f°", GpsState.lat < 0 ? "南纬" : "北纬", Math.abs(GpsState.lat),
                    GpsState.lon < 0 ? "西经" : "东经", Math.abs(GpsState.lon));
        } else coord = "北纬 --°   东经 --°";
        String hd = GpsState.hdop > 0 ? String.format(Locale.US, "HDOP %.1f", GpsState.hdop) : "HDOP --";
        boolean weak = fix && ((GpsState.hdop > 5.0 && GpsState.hdop < 100.0) || (GpsState.satsUsed > 0 && GpsState.satsUsed < 4));
        if (weak) hd += " · 弱信号";
        int hdCol = weak ? C_YEL : C_SUB;
        roundBox(16, y4, dw - 16, y4 + h4, 8, C_ROW, C_FRAME_D, 1);
        rect(24, y4 + (por() ? 9 : 8), 27, y4 + h4 - (por() ? 9 : 8), C_ACCENT);
        if (por()) {
            font.drawLeft(fc, F_SMALL, "经纬度", 38, y4 + h4 / 2 - 20, C_SUB);
            font.drawRight(fc, F_SMALL, hd, dw - 32, y4 + h4 / 2 - 20, hdCol);
            sysDrawLeftTrunc(sysBody, coord, 38, y4 + h4 / 2 + 11, dw - 72, fix ? C_ACCENT : C_SUB);
        } else {
            int coordVx = rowValX("经纬度");
            font.drawLeft(fc, F_SMALL, "经纬度", 38, cy4, C_SUB);
            int coordMaxW = Math.max(120, dw - coordVx - 32 - Math.max(100, dw / 10));
            font.drawLeftTrunc(fc, F_BODY, coord, coordVx, cy4, coordMaxW, fix ? C_ACCENT : C_SUB);
            font.drawRight(fc, F_SMALL, hd, dw - 32, cy4, hdCol);
        }

        String altSpd = (fix ? String.format(Locale.US, "%.0f m", GpsState.alt) : "-- m")
                + "   ·   " + (fix ? String.format(Locale.US, "%.1f km/h（显示 %.0f）", GpsState.speedKmh, GpsState.speedDisp) : "-- km/h");
        gnssRow(5, "海拔 / 速度", altSpd, fix ? C_TEXT : C_SUB, F_BODY, maxW);
        gnssRow(6, "航向", fix ? String.format(Locale.US, "%.0f°", GpsState.course) : "--°", fix ? C_TEXT : C_SUB, F_BODY, maxW);
        gnssRow(7, "最近 NMEA", (GpsState.lastNmea == null || GpsState.lastNmea.isEmpty()) ? "（等待 NMEA 数据…）" : GpsState.lastNmea, C_SUB, F_SMALL, maxW);

        int bt = gnssBtnTop();
        int[] b0 = gnssBottomBtn(0), b1 = gnssBottomBtn(1);
        drawBtn(b0[0], bt, b0[1], bt + 52, "NMEA 日志", F_HEAD, true);
        drawBtn(b1[0], bt, b1[1], bt + 52, "卫星状态", F_HEAD, true);
    }

    private void composeNmea() {
        composeHeader("NMEA 日志");
        int pageLines = nmeaPageLines();
        ArrayList<String> log = GpsState.getNmeaLog();
        int n = log.size();
        int pages = (n + pageLines - 1) / pageLines; if (pages < 1) pages = 1;
        if (nmeaPage >= pages) nmeaPage = pages - 1;
        if (nmeaPage < 0) nmeaPage = 0;
        int end = n - nmeaPage * pageLines;
        int start = Math.max(0, end - pageLines);
        int pageNo = nmeaPage + 1;
        font.drawLeft(fc, F_SMALL, "最近 " + n + " 条 · 第 " + pageNo + "/" + pages + " 页（新→旧）", 18, por() ? 76 : 72, C_SUB);
        hline(16, dw - 16, por() ? 90 : 88, C_FRAME_D);
        if (n == 0) {
            font.drawCentered(fc, F_BODY, "（等待 GNSS NMEA 数据…）", dw / 2, dh / 2, C_LABEL);
        } else {
            for (int i = 0; i < pageLines; i++) {
                int idx = end - 1 - i;
                if (idx < start || idx < 0) break;
                String ln = log.get(idx);
                int col = C_TEXT;
                if (ln.contains("GGA")) col = C_GREEN;
                else if (ln.contains("RMC")) col = C_ACCENT;
                else if (ln.contains("GSV") || ln.contains("GSA")) col = C_YEL;
                else if (ln.contains("VTG") || ln.contains("ZDA")) col = C_SUB;
                int cy = nmeaStartY() + i * nmeaLineH();
                font.drawLeft(fc, F_SMALL, String.format(Locale.US, "%02d", idx + 1), 18, cy, C_LABEL);
                font.drawLeftTrunc(fc, F_SMALL, ln, 50, cy, dw - 74, col);
            }
        }
        int[] b0 = nmeaBtn(0), b1 = nmeaBtn(1), b2 = nmeaBtn(2), b3 = nmeaBtn(3);
        drawBtn(b0[0], b0[2], b0[1], b0[3], "上页(旧)", F_HEAD, nmeaPage + 1 < pages);
        drawBtn(b1[0], b1[2], b1[1], b1[3], "下页(新)", F_HEAD, nmeaPage > 0);
        drawBtn(b2[0], b2[2], b2[1], b2[3], "最新", F_HEAD, nmeaPage != 0);
        drawBtn(b3[0], b3[2], b3[1], b3[3], "返回 GNSS", F_HEAD, true);
    }

    private void composeSat() {
        composeHeader("卫星状态");
        ArrayList<GpsState.Sat> sats = GpsState.getSats(32);
        int n = sats.size();
        int totalFound = GpsState.getSatCount();
        boolean valid = n > 0;

        int[] live = new int[5];
        for (int i = 0; i < n; i++) live[satSysIndex(sats.get(i).sys)]++;

        if (por()) { composeSatPortrait(sats, totalFound, live); return; }

        // 与预览/断言共用的纵向节奏：摘要卡 → 柱状图卡 → 星座表 → 频段轴
        final int axisY = dh - 38;
        final int rowH = dh <= 460 ? 21 : (dh <= 500 ? 24 : (dh >= 580 ? 34 : 27));
        final int rowStep = rowH + 2;
        final int rowsBottom = axisY - 30;
        final int rowsY0 = rowsBottom - (5 * rowStep - 2);
        final int tableTitleCy = rowsY0 - 13;
        final int chartTop = 106;
        final int chartBottom = tableTitleCy - 16;
        final int chartTitleCy = chartTop + 15;
        final int bandCy = chartBottom - 13;
        final int codeCy = bandCy - 15;
        final int baseY = codeCy - 13;
        int maxH = baseY - chartTitleCy - 38;
        if (maxH > 120) maxH = 120;
        if (maxH < 22) maxH = 22;

        // 1) 摘要卡：实时数量 + 在轨约值 + 主搜频段
        roundBox(16, 64, dw - 16, 100, 14, C_PANEL, C_FRAME, 1);
        dot(36, 82, 5, valid ? C_GREEN : C_YEL);
        String bandTxt = "主搜频段 L1 1575.42 MHz";
        int bandW = font.width(F_SMALL, Lang.tr(bandTxt));
        font.drawRight(fc, F_SMALL, bandTxt, dw - 30, 82, C_LABEL);
        int rightLimit = dw - 30 - bandW - 14;
        int x = 50;
        if (valid) {
            String lab = "实时搜到";
            font.drawLeft(fc, F_SMALL, lab, x, 82, C_SUB);
            x += font.width(F_SMALL, Lang.tr(lab)) + 6;
            String num = String.valueOf(totalFound);
            font.drawLeft(fc, F_TITLE, num, x, 82, C_ACCENT);
            x += font.width(F_TITLE, num) + 5;
            String unit = "颗";
            font.drawLeft(fc, F_SMALL, unit, x, 82, C_SUB);
            x += font.width(F_SMALL, Lang.tr(unit)) + 10;
        } else {
            String lab = "未读取到实时搜星";
            font.drawLeft(fc, F_HEAD, lab, x, 82, C_YEL);
            x += font.width(F_HEAD, Lang.tr(lab)) + 12;
        }
        String sumSub = "· 在轨约 136 颗（公开约值）";
        font.drawLeftTrunc(fc, F_SMALL, sumSub, x, 82, Math.max(80, rightLimit - x), C_LABEL);

        // 2) 实时搜到的卫星柱状图卡
        roundBox(16, chartTop, dw - 16, chartBottom, 14, C_PANEL, C_FRAME, 1);
        rect(28, chartTitleCy - 8, 31, chartTitleCy + 8, C_ACCENT);
        font.drawLeft(fc, F_HEAD, "实时搜到的卫星", 40, chartTitleCy, C_TEXT);
        String helper = totalFound > 32 ? "显示最强 32 颗 · 柱高 = 信噪比 0~50 dB-Hz" : "柱高 = 信噪比 0~50 dB-Hz";
        font.drawRight(fc, F_SMALL, helper, dw - 30, chartTitleCy, C_LABEL);

        if (!valid) {
            int midY = (chartTitleCy + 14 + chartBottom) / 2;
            font.drawCentered(fc, F_BODY, "未获取到实时搜星数据", dw / 2, midY - 10, C_SUB);
            font.drawCentered(fc, F_SMALL, "请打开 GPS 测速并到窗边/户外，搜到卫星后这里会并列显示代号 · 频段 · 信号强度", dw / 2, midY + 20, C_LABEL);
        } else {
            hline(30, dw - 30, baseY - maxH, C_LINE);
            hline(30, dw - 30, baseY - maxH / 2, C_LINE);
            hline(30, dw - 30, baseY + 1, C_FRAME_D);
            int totalW = dw - 60;
            int bigUI = (n <= 18) ? 1 : 0;
            int fCode = bigUI != 0 ? F_HEAD : (n <= 24 ? F_SMALL : F_TINY);
            int fNum = bigUI != 0 ? F_NUM22 : F_NUM18;
            int fBand = (n <= 24) ? F_SMALL : F_TINY;
            int numOff = bigUI != 0 ? 13 : 11;
            int[] minW = new int[n];
            String[] codes = new String[n];
            int gapCol = bigUI != 0 ? 2 : 4;
            for (int pass = 0; pass < 2; pass++) {
                int sum = 0;
                for (int i = 0; i < n; i++) {
                    GpsState.Sat s = sats.get(i);
                    String code;
                    if (bigUI != 0) code = s.prn < 100 ? String.format(Locale.US, "%c%02d", s.sys, s.prn) : ("" + s.sys + s.prn);
                    else code = "" + s.sys + s.prn;
                    codes[i] = code;
                    int cp = (font.width8(fCode, code) + 255) >> 8;
                    int bp = (font.width8(fBand, satBandW(s.sys)) + 255) >> 8;
                    int np = (font.width8(fNum, "50") + 255) >> 8;
                    int cw = Math.max(8, Math.max(cp, Math.max(bp, np))) + gapCol;
                    minW[i] = cw;
                    sum += cw;
                }
                if (sum <= totalW) break;
                if (gapCol > 1) { gapCol = 1; continue; }
                if (fCode != F_TINY || fBand != F_TINY) { fCode = F_TINY; fBand = F_TINY; gapCol = 2; continue; }
                break;
            }
            int sumMin = 0;
            for (int i = 0; i < n; i++) sumMin += minW[i];
            int extra = (sumMin < totalW) ? (totalW - sumMin) / n : 0;
            if (extra > 8) extra = 8;
            int used = sumMin + extra * n;
            int x0 = 30 + Math.max(0, (totalW - used) / 2);
            for (int i = 0; i < n; i++) {
                GpsState.Sat s = sats.get(i);
                int cw = minW[i] + extra;
                int cx = x0 + cw / 2;
                x0 += cw;
                int bw = cw - 10;
                if (bw > 26) bw = 26;
                if (bw < 6) bw = 6;
                int sc = satSysCol(s.sys);
                int snr = s.snr;
                if (snr > 50) snr = 50;
                if (snr < 0) snr = 0;
                int bh = maxH * snr / 50;
                if (bh < 2 && snr > 0) bh = 2;
                int barTop = baseY - bh;
                rect(cx - bw / 2, baseY - maxH, cx + bw / 2, baseY, C_ROW);
                if (bh > 0) rect(cx - bw / 2, barTop, cx + bw / 2, baseY, sc);
                // 数值标签始终限制在顶部网格/分隔线以内：柱顶上方放得下就白字放柱顶，放不下则深字贴柱内顶部
                int labelHalf = (fNum == F_NUM22) ? 8 : 7;
                int plotTop = baseY - maxH;
                int labelCy, labelCol;
                if (barTop - numOff - labelHalf >= plotTop + 2) {
                    labelCy = barTop - numOff;
                    labelCol = C_TEXT;
                } else if (bh >= 2 * labelHalf + 3) {
                    labelCy = barTop + labelHalf + 1;
                    labelCol = C_BG;
                } else {
                    labelCy = plotTop + labelHalf + 2;
                    labelCol = (labelCy + labelHalf <= barTop + 1) ? C_TEXT : C_BG;
                }
                font.drawCentered(fc, fNum, String.valueOf(snr), cx, labelCy, labelCol);
                font.drawCentered(fc, fCode, codes[i], cx, codeCy, sc);
                font.drawCentered(fc, fBand, satBandW(s.sys), cx, bandCy, C_SUB);
            }
        }

        // 3) 星座与频段表
        rect(18, tableTitleCy - 9, 21, tableTitleCy + 9, C_ACCENT);
        font.drawLeft(fc, F_HEAD, "星座 · 频段分布", 30, tableTitleCy, C_TEXT);
        font.drawRight(fc, F_SMALL, "高亮 = 车机常用主搜频段 · 搜到 = 实时", dw - 26, tableTitleCy, C_LABEL);
        int bandMax = Math.max(240, dw - 376);
        for (int i = 0; i < 5; i++) {
            int y = rowsY0 + i * rowStep;
            int cy = y + rowH / 2;
            roundBox(16, y, dw - 16, y + rowH, 6, C_ROW, C_FRAME_D, 1);
            font.drawLeft(fc, F_BODY, SAT_SYS[i], 30, cy, SAT_COL[i]);
            font.drawRight(fc, F_SMALL, SAT_CTRY[i], 186, cy, C_LABEL);
            font.drawRight(fc, F_BODY, SAT_CNT[i], 248, cy, SAT_COL[i]);
            font.drawLeftTrunc(fc, F_SMALL, SAT_BAND[i], 262, cy, bandMax, C_SUB);
            font.drawRight(fc, F_SMALL, "搜到 " + live[i], dw - 26, cy, live[i] > 0 ? SAT_COL[i] : C_LABEL);
        }

        // 4) 频段分布轴
        hline(30, dw - 30, axisY, C_FRAME);
        int axisW = dw - 60;
        for (int i = 0; i < 6; i++) {
            int tx = 30 + (TICKF[i] - 1170) * axisW / 440;
            boolean hi = (i == 4);
            rect(tx - 1, axisY - 9, tx + (hi ? 2 : 1), axisY + 9, hi ? C_ACCENT : C_FRAME);
            font.drawCentered(fc, F_NUM18, TICK[i], tx, TICKUP[i] != 0 ? axisY - 18 : axisY + 19, hi ? C_ACCENT : C_SUB);
        }
    }

    /** 竖屏在轨卫星页：摘要卡（两行）→ 柱状图（最多 16 颗）→ 双行星座表（国家+频段并入第二行） */
    private void composeSatPortrait(ArrayList<GpsState.Sat> sats, int totalFound, int[] live) {
        int n = sats.size();
        boolean valid = n > 0;
        int show = Math.min(n, 16);

        int chartTop = 122;
        int avail = dh - 16 - chartTop;
        int chartH = Math.max(220, Math.min(480, (int) (dh * 0.48f)));
        int chartBottom = chartTop + chartH;
        int tableTitleCy = chartBottom + 26;
        int rowsY0 = tableTitleCy + 18;
        int step = (dh - 16 - rowsY0 - 4 * 6) / 5;
        if (step > 76) step = 76;
        if (step < 40) step = 40;

        // 1) 摘要卡
        roundBox(16, 64, dw - 16, 118, 14, C_PANEL, C_FRAME, 1);
        dot(36, 86, 5, valid ? C_GREEN : C_YEL);
        int x = 50;
        if (valid) {
            String lab = "实时搜到";
            font.drawLeft(fc, F_SMALL, lab, x, 86, C_SUB);
            x += font.width(F_SMALL, Lang.tr(lab)) + 6;
            String num = String.valueOf(totalFound);
            font.drawLeft(fc, F_HEAD, num, x, 86, C_ACCENT);
            x += font.width(F_HEAD, num) + 5;
            String unit = "颗";
            font.drawLeft(fc, F_SMALL, unit, x, 86, C_SUB);
            x += font.width(F_SMALL, Lang.tr(unit)) + 8;
        } else {
            String lab = "未读取到实时搜星";
            font.drawLeft(fc, F_HEAD, lab, x, 86, C_YEL);
            x += font.width(F_HEAD, Lang.tr(lab)) + 8;
        }
        font.drawLeftTrunc(fc, F_SMALL, "· 在轨约 136 颗（公开约值）", x, 86, Math.max(60, dw - 28 - x), C_LABEL);
        font.drawLeft(fc, F_SMALL, "主搜频段 L1 1575.42 MHz", 50, 108, C_LABEL);
        if (valid && totalFound > show) font.drawRight(fc, F_SMALL, GpsState.t("最强 " + show + " 颗", "Top " + show + " sats"), dw - 26, 108, C_LABEL);

        // 2) 柱状图卡
        roundBox(16, chartTop, dw - 16, chartBottom, 14, C_PANEL, C_FRAME, 1);
        rect(28, chartTop + 8, 31, chartTop + 24, C_ACCENT);
        font.drawLeft(fc, F_HEAD, "实时搜到的卫星", 40, chartTop + 16, C_TEXT);
        font.drawLeft(fc, F_SMALL, "柱高 = 信噪比 0~50 dB-Hz", 40, chartTop + 34, C_LABEL);
        int baseY = chartBottom - 40;
        int codeCy = baseY + 13;
        int bandCy = baseY + 27;
        int barsTop = chartTop + 48;
        int maxH = Math.min(390, baseY - barsTop - 16);
        if (maxH < 24) maxH = 24;

        if (!valid) {
            int midY = (barsTop + baseY) / 2;
            font.drawCentered(fc, F_BODY, "未获取到实时搜星数据", dw / 2, midY - 12, C_SUB);
            font.drawCentered(fc, F_SMALL, "请打开 GPS 测速并到窗边/户外", dw / 2, midY + 14, C_LABEL);
        } else {
            hline(30, dw - 30, baseY - maxH, C_LINE);
            hline(30, dw - 30, baseY - maxH / 2, C_LINE);
            hline(30, dw - 30, baseY + 1, C_FRAME_D);
            int totalW = dw - 60;
            int gapCol = 3;
            int fCode = F_SMALL, fNum = F_NUM18, fBand = F_TINY;
            int[] minW = new int[show];
            String[] codes = new String[show];
            for (int pass = 0; pass < 2; pass++) {
                int sum = 0;
                for (int i = 0; i < show; i++) {
                    GpsState.Sat sv = sats.get(i);
                    codes[i] = sv.prn < 100 ? String.format(Locale.US, "%c%02d", sv.sys, sv.prn) : ("" + sv.sys + sv.prn);
                    int cp = (font.width8(fCode, codes[i]) + 255) >> 8;
                    int bp = (font.width8(fBand, satBandW(sv.sys)) + 255) >> 8;
                    int np = (font.width8(fNum, "50") + 255) >> 8;
                    int cw = Math.max(8, Math.max(cp, Math.max(bp, np))) + gapCol;
                    minW[i] = cw;
                    sum += cw;
                }
                if (sum <= totalW) break;
                if (fCode != F_TINY || fBand != F_TINY) { fCode = F_TINY; fBand = F_TINY; gapCol = 2; continue; }
                break;
            }
            int sumMin = 0;
            for (int i = 0; i < show; i++) sumMin += minW[i];
            int extra = (sumMin < totalW) ? (totalW - sumMin) / show : 0;
            if (extra > 8) extra = 8;
            int used = sumMin + extra * show;
            int x0 = 30 + Math.max(0, (totalW - used) / 2);
            for (int i = 0; i < show; i++) {
                GpsState.Sat sv = sats.get(i);
                int cw = minW[i] + extra;
                int cx = x0 + cw / 2;
                x0 += cw;
                int bw = cw - 10;
                if (bw > 26) bw = 26;
                if (bw < 6) bw = 6;
                int sc = satSysCol(sv.sys);
                int snr = sv.snr;
                if (snr > 50) snr = 50;
                if (snr < 0) snr = 0;
                int bh = maxH * snr / 50;
                if (bh < 2 && snr > 0) bh = 2;
                int barTop = baseY - bh;
                rect(cx - bw / 2, baseY - maxH, cx + bw / 2, baseY, C_ROW);
                if (bh > 0) rect(cx - bw / 2, barTop, cx + bw / 2, baseY, sc);
                int plotTop = baseY - maxH;
                int labelCy, labelCol;
                if (barTop - 11 - 7 >= plotTop + 2) {
                    labelCy = barTop - 11;
                    labelCol = C_TEXT;
                } else if (bh >= 17) {
                    labelCy = barTop + 8;
                    labelCol = C_BG;
                } else {
                    labelCy = plotTop + 9;
                    labelCol = (labelCy + 7 <= barTop + 1) ? C_TEXT : C_BG;
                }
                font.drawCentered(fc, fNum, String.valueOf(snr), cx, labelCy, labelCol);
                font.drawCentered(fc, fCode, codes[i], cx, codeCy, sc);
                font.drawCentered(fc, fBand, satBandW(sv.sys), cx, bandCy, C_SUB);
            }
        }

        // 3) 星座表（两行式：系统/数量/搜到 + 国家·频段）
        rect(18, tableTitleCy - 9, 21, tableTitleCy + 9, C_ACCENT);
        font.drawLeft(fc, F_HEAD, "星座 · 频段分布", 30, tableTitleCy, C_TEXT);
        font.drawRight(fc, F_SMALL, "高亮 = 主搜频段 · 实时", dw - 26, tableTitleCy, C_LABEL);
        for (int i = 0; i < 5; i++) {
            int y = rowsY0 + i * step;
            int rowH = step - 4;
            roundBox(16, y, dw - 16, y + rowH, 7, C_ROW, C_FRAME_D, 1);
            font.drawLeft(fc, F_BODY, SAT_SYS[i], 30, y + 15, SAT_COL[i]);
            font.drawRight(fc, F_SMALL, SAT_CNT[i], dw - 100, y + 15, SAT_COL[i]);
            font.drawRight(fc, F_SMALL, "搜到 " + live[i], dw - 26, y + 15, live[i] > 0 ? SAT_COL[i] : C_LABEL);
            font.drawLeftTrunc(fc, F_TINY, SAT_CTRY[i] + " · " + SAT_BAND[i], 30, y + rowH - 12, dw - 60, C_SUB);
        }
    }

    // ---------------- 触摸 ----------------
    private static boolean in(float x, float y, int l, int t, int r, int b) {
        return x >= l && x < r && y >= t && y < b;
    }

    private boolean isFileSelected(FItem it) {
        for (int i = 0; i < fileSel.size(); i++) if (fileSel.get(i) == it) return true;
        return false;
    }

    private void toggleFileSel(FItem it) {
        for (int i = 0; i < fileSel.size(); i++) {
            if (fileSel.get(i) == it) { fileSel.remove(i); return; }
        }
        fileSel.add(it);
    }

    private void shareSelectedFiles() {
        if (fileSel.isEmpty()) return;
        try {
            ArrayList<Uri> uris = new ArrayList<>();
            for (int i = 0; i < fileSel.size(); i++) {
                File f = fileSel.get(i).file;
                uris.add(Uri.parse("content://io.github.hsdcy.gpsspeed.files/file/" + Uri.encode(f.getAbsolutePath())));
            }
            Intent intent = new Intent(uris.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
            intent.setType("*/*");
            if (uris.size() == 1) intent.putExtra(Intent.EXTRA_STREAM, uris.get(0));
            else intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(intent, Lang.tr("分享/打开方式"));
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getContext().startActivity(chooser);
        } catch (Throwable e) {
            if (listener != null) toast("无法启动系统分享：" + e.getClass().getSimpleName());
        }
    }

    private void confirmDeleteSelected() {
        if (fileSel.isEmpty()) return;
        boolean hasDir = false;
        for (int i = 0; i < fileSel.size(); i++) if (fileSel.get(i).isDir) hasDir = true;
        if (hasDir) {
            if (listener != null) toast("多选删除仅支持文件，不删除文件夹");
            return;
        }
        try {
            new AlertDialog.Builder(getContext())
                    .setTitle(Lang.tr("删除所选 " + fileSel.size() + " 个文件？"))
                    .setMessage(Lang.tr("删除后不可恢复"))
                    .setPositiveButton(Lang.tr("删除"), (d, w) -> {
                        int okN = 0;
                        for (int i = 0; i < fileSel.size(); i++) {
                            try { if (fileSel.get(i).file.delete()) okN++; } catch (Throwable ignored) { }
                        }
                        if (listener != null) toast("已删除 " + okN + " 个文件");
                        fileMulti = false; fileSel.clear();
                        loadFiles(curDir);
                        invalidate();
                    })
                    .setNegativeButton(Lang.tr("取消"), null)
                    .show();
        } catch (Throwable e) {
            toast("无法打开删除确认框");
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int act = e.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) {
            downX = e.getX(); downY = e.getY(); longPressFired = false;
            if (page == FILES && !fileMulti) {
                final float ex = e.getX(), ey = e.getY();
                if (longPressRunnable != null) handler.removeCallbacks(longPressRunnable);
                longPressRunnable = new Runnable() {
                    @Override public void run() {
                        if (page != FILES || fileMulti) return;
                        float x = (ex - offX) / scale, y = (ey - offY) / scale;
                        int rows = fileRows();
                        for (int i = 0; i < rows; i++) {
                            int idx = fTop + i, yy = ROW_Y0 + i * ROW_H;
                            if (idx < files.size() && in(x, y, 16, yy, dw - 16, yy + 38)) {
                                fileMulti = true; fileSel.clear();
                                fileSel.add(files.get(idx)); longPressFired = true;
                                invalidate();
                                break;
                            }
                        }
                    }
                };
                handler.postDelayed(longPressRunnable, 480);
            }
            return true;
        }
        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            if (longPressRunnable != null) { handler.removeCallbacks(longPressRunnable); longPressRunnable = null; }
            if (act == MotionEvent.ACTION_CANCEL || longPressFired) { longPressFired = false; return true; }
            float dx = (e.getX() - downX) / scale, dy = (e.getY() - downY) / scale;
            if (Math.abs(dx) > 30 || Math.abs(dy) > 30) {
                if (act == MotionEvent.ACTION_UP) handleSwipe(dx, dy);
                return true;
            }
            // 点击防抖：240ms 内的连点忽略，避免车载/湿手误触连开
            long now = e.getEventTime();
            if (now - lastTapT < 240) return true;
            lastTapT = now;
            float x = (e.getX() - offX) / scale, y = (e.getY() - offY) / scale;
            onTap(x, y);
            return true;
        }
        return super.onTouchEvent(e);
    }

    /** 滑动手势：文件/文本列表上下滑动翻页，硬件信息左右滑动翻页（阈值 56dp 设计像素） */
    private boolean handleSwipe(float dx, float dy) {
        final float TH = 56;
        boolean vertical = Math.abs(dy) > Math.abs(dx) * 1.3f && Math.abs(dy) > TH;
        boolean horizontal = Math.abs(dx) > Math.abs(dy) * 1.3f && Math.abs(dx) > TH;
        if (page == FILES && !fileMulti && vertical) {
            int rows = fileRows();
            if (dy < 0) {
                if (fTop + rows < files.size()) { fTop += rows; invalidate(); return true; }
            } else if (fTop >= rows) { fTop -= rows; invalidate(); return true; }
            return false;
        }
        if (page == TEXT && vertical) {
            int lines = textPageLines();
            if (dy < 0) {
                if (textTop + lines < textLines.size()) { textTop += lines; invalidate(); return true; }
            } else if (textTop >= lines) { textTop -= lines; invalidate(); return true; }
            return false;
        }
        if (page == HW && horizontal) {
            int pages = (hwItems.size() + HW_PER_PAGE - 1) / HW_PER_PAGE;
            if (pages < 1) pages = 1;
            if (dx < 0) {
                if (hwPage + 1 < pages) { hwPage++; invalidate(); return true; }
            } else if (hwPage > 0) { hwPage--; invalidate(); return true; }
            return false;
        }
        return false;
    }

    private void onTap(float x, float y) {
        if (page == ADV && dispOpen) { handleDispTap(x, y); return; }
        if (page == ADV && calibOpen) { handleCalibTap(x, y); return; }
        if (page != HOME && in(x, y, 6, 6, 56, 50)) {
            // 页头左上角返回：文件管理直接退回设置首页（上一级交给底部「上一级」按钮），其余页面沿用 goBack
            if (page == FILES) { fileMulti = false; fileSel.clear(); page = HOME; invalidate(); return; }
            goBack(); return;
        }
        if (page == HOME) {
            if (in(x, y, 8, 10, 60, 62)) { if (listener != null) listener.onExitSettings(); return; }
            for (int i = 0; i < CARD_COUNT; i++) {
                int[] c = homeCard(i);
                if (in(x, y, c[0], c[1], c[2], c[3])) {
                    switch (CARD_PAGE[i]) {
                        case HW: loadHw(); hwPage = 0; page = HW; break;
                        case FILES: {
                            boolean pub = canReadPublicStorage();
                            hadPublicAccess = pub;
                            curDir = safeDefaultDir();
                            loadFiles(curDir);
                            page = FILES;
                            if (!pub) requestPublicStorageAccess();
                            break;
                        }
                        case GNSS: page = GNSS; break;
                        case WIFI: openWifiPage(); return;
                        case SIM: openSimPage(); return;
                        case STATS: statsConfirm = 0; histIdx = 0; page = STATS; break;
                        case ABOUT: loadAbout(); page = ABOUT; break;
                        default: advExportMsg = ""; dispOpen = false; calibOpen = false; ensureAuditionPool(); page = ADV; break;
                    }
                    invalidate();
                    return;
                }
            }
        } else if (page == HW) {
            if (in(x, y, dw - 56, 6, dw - 4, 50)) { loadHw(); invalidate(); return; }
            int pages = (hwItems.size() + HW_PER_PAGE - 1) / HW_PER_PAGE;
            if (pages < 1) pages = 1;
            int bt = hwBtnTop();
            int[] pb = hwPrevBtn(), nb = hwNextBtn();
            if (in(x, y, pb[0], bt, pb[1], bt + 46)) { if (hwPage > 0) { hwPage--; invalidate(); } return; }
            if (in(x, y, nb[0], bt, nb[1], bt + 46)) { if (hwPage + 1 < pages) { hwPage++; invalidate(); } return; }
        } else if (page == FILES) {
            int rows = fileRows();
            int bt = fileBtnTop();
            int[] b0 = fileBottomBtn(0), b1 = fileBottomBtn(1), b2 = fileBottomBtn(2);
            if (fileMulti) {
                for (int i = 0; i < rows; i++) {
                    int idx = fTop + i, yy = rowY0() + i * rowH();
                    if (idx < files.size() && in(x, y, 16, yy, dw - 16, yy + rowH() - 4)) {
                        toggleFileSel(files.get(idx)); invalidate(); return;
                    }
                }
                if (in(x, y, b0[0], bt, b0[1], bt + 52)) {
                    if (!files.isEmpty() && fileSel.size() >= files.size()) fileSel.clear();
                    else { fileSel.clear(); fileSel.addAll(files); }
                    invalidate(); return;
                }
                if (in(x, y, b1[0], bt, b1[1], bt + 52)) { shareSelectedFiles(); return; }
                if (in(x, y, b2[0], bt, b2[1], bt + 52)) { confirmDeleteSelected(); return; }
                return;
            }
            if (in(x, y, dw - 56, 6, dw - 4, 50)) { openSearchDialog(); return; }
            for (int i = 0; i < rows; i++) {
                int idx = fTop + i;
                int yy = rowY0() + i * rowH();
                if (idx < files.size() && in(x, y, 16, yy, dw - 16, yy + rowH() - 4)) {
                    fSel = idx;
                    openSelected();   // Android 习惯：点按目录直接进入 / 文本直接预览
                    return;
                }
            }
            int[] q0 = quickBtn(0), q1 = quickBtn(1), q2 = quickBtn(2), q3 = quickBtn(3);
            if (in(x, y, q0[0], chipTop(0), q0[1], chipBot(0))) {
                if (!canReadPublicStorage()) {
                    requestPublicStorageAccess();
                    invalidate(); return;
                }
                hadPublicAccess = true;
                loadFiles(Environment.getExternalStorageDirectory());
                invalidate(); return;
            }
            if (in(x, y, q1[0], chipTop(1), q1[1], chipBot(1))) {
                File d = getContext().getExternalFilesDir(null);
                if (d == null) d = getContext().getFilesDir();
                loadFiles(d);
                invalidate();
                return;
            }
            if (in(x, y, q2[0], chipTop(2), q2[1], chipBot(2))) { sortMode = (sortMode + 1) % 3; loadFiles(curDir); invalidate(); return; }
            if (in(x, y, q3[0], chipTop(3), q3[1], chipBot(3))) { showHidden = !showHidden; loadFiles(curDir); invalidate(); return; }
            if (in(x, y, b0[0], bt, b0[1], bt + 52)) {
                if (!goUp()) {   // 已没有可读的上级：退回「应用目录」并提示，避免停在原地
                    File app = getContext().getExternalFilesDir(null);
                    if (app == null) app = getContext().getFilesDir();
                    if (canList(app)) { loadFiles(app); toast(Lang.tr("上级目录不可读，已切到「应用目录」")); }
                    else { page = HOME; }
                }
                invalidate(); return;
            }
            if (in(x, y, b1[0], bt, b1[1], bt + 52)) { if (fTop >= rows) fTop -= rows; invalidate(); return; }
            if (in(x, y, b2[0], bt, b2[1], bt + 52)) { if (fTop + rows < files.size()) fTop += rows; invalidate(); return; }
        } else if (page == TEXT) {
            int lines = textPageLines();
            int bt = textBtnTop();
            int[] b0 = textBtn(0), b1 = textBtn(1), b2 = textBtn(2);
            if (in(x, y, b0[0], bt, b0[1], bt + 54)) {
                if (textTop >= lines) textTop -= lines;
                invalidate();
                return;
            }
            if (in(x, y, b1[0], bt, b1[1], bt + 54)) {
                if (textTop + lines < textLines.size()) textTop += lines;
                invalidate();
                return;
            }
            if (in(x, y, b2[0], bt, b2[1], bt + 54)) { page = FILES; invalidate(); return; }
        } else if (page == GNSS) {
            int bt = gnssBtnTop();
            int[] b0 = gnssBottomBtn(0), b1 = gnssBottomBtn(1);
            if (in(x, y, b0[0], bt, b0[1], bt + 52)) { nmeaPage = 0; page = NMEA; invalidate(); return; }
            if (in(x, y, b1[0], bt, b1[1], bt + 52)) { page = SAT; invalidate(); return; }
        } else if (page == NMEA) {
            ArrayList<String> log = GpsState.getNmeaLog();
            int pageLines = nmeaPageLines();
            int pages = (log.size() + pageLines - 1) / pageLines; if (pages < 1) pages = 1;
            int[] b0 = nmeaBtn(0), b1 = nmeaBtn(1), b2 = nmeaBtn(2), b3 = nmeaBtn(3);
            if (in(x, y, b0[0], b0[2], b0[1], b0[3])) { if (nmeaPage + 1 < pages) nmeaPage++; invalidate(); return; }
            if (in(x, y, b1[0], b1[2], b1[1], b1[3])) { if (nmeaPage > 0) nmeaPage--; invalidate(); return; }
            if (in(x, y, b2[0], b2[2], b2[1], b2[3])) { nmeaPage = 0; invalidate(); return; }
            if (in(x, y, b3[0], b3[2], b3[1], b3[3])) { page = GNSS; invalidate(); return; }
        } else if (page == SAT) {
            // 在轨卫星页无操作按钮
        } else if (page == STATS) {
            int[] g = statsMetrics();
            int y2 = g[4], h2 = g[5], bt = g[8];
            for (int ti = 0; ti < 2; ti++) {
                int[] tr = statsToggleRect(ti);
                if (in(x, y, tr[0], tr[1], tr[2], tr[3])) {
                    if (ti == 0) GpsState.setAutoArchive(!GpsState.autoArchive);
                    else GpsState.setClearStatsOnBoot(!GpsState.clearStatsOnBoot);
                    statsConfirm = 0;
                    invalidate();
                    return;
                }
            }
            if (in(x, y, 16, y2, dw - 16, y2 + h2)) {
                java.util.ArrayList<GpsState.HistEntry> hist = GpsState.getHistory();
                if (hist.size() > 1) { histIdx = (histIdx + 1) % hist.size(); invalidate(); return; }
            }
            int[] b0 = statsBtn(0), b1 = statsBtn(1), b2 = statsBtn(2);
            if (in(x, y, b0[0], bt, b0[1], bt + 50)) {
                GpsState.archiveTripNow();
                statsConfirm = 0; histIdx = 0;
                toast("本次行程已归档，开始新行程");
                invalidate();
                return;
            }
            if (in(x, y, b1[0], bt, b1[1], bt + 50)) {
                if (statsConfirm != 1) { statsConfirm = 1; invalidate(); return; }
                GpsState.resetTrip();
                statsConfirm = 0; histIdx = 0;
                toast("本次行程统计已清零");
                invalidate();
                return;
            }
            if (in(x, y, b2[0], bt, b2[1], bt + 50)) {
                if (statsConfirm != 2) { statsConfirm = 2; invalidate(); return; }
                GpsState.resetTotal();
                statsConfirm = 0; histIdx = 0;
                toast("累计统计已清零");
                invalidate();
                return;
            }
        } else if (page == ADV) {
            int[] ab = advAuditionPill();
            if (in(x, y, ab[0], ab[1], ab[2], ab[3])) {
                playAlarmAudition();
                return;
            }
            int[] ap = advAlarmPill();
            if (in(x, y, ap[0], ap[1], ap[2], ap[3])) {
                stopAudition();
                int nm = (GpsState.alarmSound + 1) % 3;
                GpsState.setAlarmSound(nm);
                if (listener != null) {
                    toast(nm == 2 ? "超速报警音已关闭（保留红字和振动）" : ("超速报警音：" + alarmModeLabel(nm)));
                }
                invalidate();
                return;
            }
            for (int i = 0; i < 6; i++) {
                int[] rc = advTileRect(i);
                if (in(x, y, rc[0], rc[1], rc[2], rc[3])) {
                    if (i == 0) {
                        int cur = GpsState.speedLimitKmh, nx = 0;
                        for (int k = 0; k < LIMIT_PRESETS.length; k++) {
                            if (LIMIT_PRESETS[k] == cur) { nx = LIMIT_PRESETS[(k + 1) % LIMIT_PRESETS.length]; break; }
                        }
                        GpsState.setSpeedLimitKmh(nx);
                        if (listener != null) toast(nx == 0 ? "超速提醒已关闭" : "超速提醒：" + nx + " km/h");
                    } else if (i == 1) {
                        GpsState.setFilterMode((GpsState.filterMode + 1) % 3);
                        if (listener != null) toast("GPS 滤波：" + filterLabel(GpsState.filterMode));
                    } else if (i == 2) {
                        calibOpen = true;
                        invalidate();
                        return;
                    } else if (i == 3) {
                        GpsState.setUnitMode((GpsState.unitMode + 1) % 3);
                        if (listener != null) toast("速度单位：" + unitLabel(GpsState.unitMode));
                    } else if (i == 4) {
                        dispOpen = true;
                        invalidate();
                        return;
                    } else {
                        GpsState.setLanguage(1 - GpsState.language);
                        if (GpsState.language == 1) toast("Language: English");
                        else toast("语言：中文");
                    }
                    invalidate();
                    return;
                }
            }
            int bt = dh - 60;
            if (in(x, y, 16, bt, dw - 16, bt + 48)) { exportStatsCsv(); return; }
        } else if (page == WIFI) {
            int bt = detBtnTop();
            int[] b0 = gnssBottomBtn(0), b1 = gnssBottomBtn(1);
            if (in(x, y, b0[0], bt, b0[1], bt + 52)) { openSettingsAction(Settings.ACTION_WIFI_SETTINGS); return; }
            if (in(x, y, b1[0], bt, b1[1], bt + 52)) { loadWifi(); invalidate(); return; }
        } else if (page == SIM) {
            int bt = detBtnTop();
            int[] b0 = gnssBottomBtn(0), b1 = gnssBottomBtn(1);
            if (in(x, y, b0[0], bt, b0[1], bt + 52)) { openSettingsAction(Settings.ACTION_WIRELESS_SETTINGS); return; }
            if (in(x, y, b1[0], bt, b1[1], bt + 52)) { loadSim(); invalidate(); return; }
        } else if (page == ABOUT) {
            int bt = detBtnTop();
            int[] b0 = aboutBtn(0), b1 = aboutBtn(1), b2 = aboutBtn(2);
            if (in(x, y, b0[0], bt, b0[1], bt + 52)) { openAboutFeedback(); return; }
            if (in(x, y, b1[0], bt, b1[1], bt + 52)) { loadAbout(); invalidate(); return; }
            if (in(x, y, b2[0], bt, b2[1], bt + 52)) { page = HOME; invalidate(); return; }
            float rh = detRowH(aboutLab.length), gapR = detRowGap();
            float ry = y - detRowTop();
            if (ry >= 0 && ry < aboutLab.length * (rh + gapR)) {
                int idx = (int) (ry / (rh + gapR));
                if (ry - idx * (rh + gapR) < rh && idx == 8) openExternalUrl(ABOUT_REPO_URL);
            }
        }
    }

    private boolean canList(File d) {
        if (d == null || !d.isDirectory()) return false;
        try { String[] l = d.list(); return l != null; } catch (Throwable e) { return false; }
    }
    /** 返回上一级：跳过同样不可读的父目录，避免连续落到“无权访问”空页；已到最顶层返回 false（由调用方决定退出/回退） */
    private boolean goUp() {
        if (curDir == null) return false;
        File parent = curDir.getParentFile();
        while (parent != null && !canList(parent)) parent = parent.getParentFile();
        if (parent != null) { loadFiles(parent); return true; }
        return false;
    }
}