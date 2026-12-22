package io.github.hsdcy.gpsspeed;

import android.Manifest;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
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
import android.net.ConnectivityManager;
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
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.MotionEvent;
import android.view.WindowInsets;
import android.view.View;
import android.view.WindowManager;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.io.FileFilter;
import java.io.FileInputStream;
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
    static final int WIFI = 7, SIM = 8, ABOUT = 9, STATS = 10;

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
    private boolean running = false;
    private boolean statsConfirmClear = false;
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
        loadFiles(safeDefaultDir());
        invalidate();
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
        if (page == TEXT) { page = FILES; invalidate(); return true; }
        if (page == NMEA || page == SAT) { page = GNSS; invalidate(); return true; }
        if (page != HOME) { page = HOME; invalidate(); return true; }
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
            if (listener != null) listener.onToast("无法打开系统设置页面");
        }
    }

    /** 兼容旧调用 */
    public boolean goHome() { return goBack(); }

    private File safeDefaultDir() {
        try {
            File ext = Environment.getExternalStorageDirectory();
            if (ext != null && ext.isDirectory()) {
                String[] test = ext.list();
                if (test != null && ext.canRead()) return ext;
            }
        } catch (Throwable ignored) { }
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
        return mode == Design.MODE_PHONE || insetL > 0 || insetT > 0 || insetR > 0 || insetB > 0;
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

    // ---------------- 响应式布局辅助（20:9 1000×450 / 16:9 960×540 / 8:3 1200×450 / 128:75 1024×600 / 旧 800×480） ----------------
    private int detBtnTop() { return dh - 72; }
    private int detRowH(int count) { return Math.max(24, (detBtnTop() - 8 - 104 - (count - 1) * 2) / count); }
    private int hwBtnTop() { return dh - 60; }
    private int[] hwPrevBtn() { int bw = dw >= 1000 ? 160 : 140; return new int[]{16, 16 + bw}; }
    private int[] hwNextBtn() { int bw = dw >= 1000 ? 160 : 140; return new int[]{dw - 16 - bw, dw - 16}; }
    private int fileRows() { return dh >= 580 ? 8 : (dh >= 520 ? 7 : 5); }
    private int fileBtnTop() { return dh >= 520 ? dh - 80 : (dh <= 450 ? 372 : 370); }
    private int textBtnTop() { return dh - 82; }
    private int textPageLines() { return Math.max(1, (textBtnTop() - 20 - TEXT_Y0) / TEXT_LINE_H + 1); }
    private int gnssBtnTop() { return dh - 72; }
    private int nmeaBtnTop() { return dh - 76; }
    private int nmeaPageLines() { return Math.max(1, (nmeaBtnTop() - 8 - 102) / 21); }
    private int gnssRowH() { return Math.max(28, (gnssBtnTop() - 8 - 104 - 7 * 2) / 8); }
    private int gnssRowY(int idx) { return 104 + idx * (gnssRowH() + 2); }

    private int[] quickBtn(int i) {
        int gap = 8, x0 = 16;
        int bw = (dw - 32 - gap * 3) / 4;
        int l = x0 + i * (bw + gap);
        return new int[]{l, l + bw};
    }
    private int[] fileBottomBtn(int i) {
        int gap = 8, x0 = 16, pageW = 120;
        int bw = (dw - 32 - pageW - gap * 3) / 4;
        int l = x0 + i * (bw + gap);
        return new int[]{l, l + bw};
    }
    private int[] textBtn(int i) {
        int gap = 8, x0 = 16, pageW = 140;
        int bw = (dw - 32 - pageW - gap * 2) / 3;
        int l = x0 + i * (bw + gap);
        return new int[]{l, l + bw};
    }
    private int[] gnssBottomBtn(int i) {
        int mid = dw / 2;
        return i == 0 ? new int[]{16, mid - 4} : new int[]{mid + 4, dw - 16};
    }
    private int[] nmeaBtn(int i) {
        int gap = 8, x0 = 16;
        int bw = (dw - 32 - gap * 3) / 4;
        int l = x0 + i * (bw + gap);
        return new int[]{l, l + bw};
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
    private void drawBtn(int l, int t, int r, int b, String txt, int fid, boolean enabled) {
        roundBox(l, t, r, b, 9, enabled ? C_BTN : 0xFF09121E, enabled ? C_FRAME : C_FRAME_D, 1);
        font.drawCentered(fc, fid, txt, (l + r) / 2, (t + b) / 2, enabled ? C_TEXT : C_LABEL);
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
        pt.setColor(color);
        fc.drawText(s, x, sysBaseline(pt, cy), pt);
    }
    private float sysWidth(Paint pt, String s) {
        return (s == null) ? 0 : pt.measureText(s);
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
        sysDrawLeft(pt, sysEllipsize(pt, s, maxW), x, cy, color);
    }
    private void sysDrawRight(Paint pt, String s, float xr, float cy, int color) {
        if (s == null || s.isEmpty()) return;
        float w = pt.measureText(s);
        sysDrawLeft(pt, s, xr - w, cy, color);
    }
    private void sysDrawCentered(Paint pt, String s, float cx, float cy, int color) {
        if (s == null || s.isEmpty()) return;
        float w = pt.measureText(s);
        sysDrawLeft(pt, s, cx - w / 2f, cy, color);
    }

    private void composeHeader(String title) {
        composeHeader(title, false);
    }
    private void composeHeader(String title, boolean showRefresh) {
        rect(0, 0, dw, 56, C_TOPBAR);
        drawBtn(12, 8, 118, 48, "< 返回", F_HEAD, true);
        font.drawLeft(fc, F_TITLE, title, 138, 28, C_TEXT);
        if (showRefresh) drawBtn(dw - 108, 8, dw - 12, 48, "刷新", F_HEAD, true);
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
        fill.setColor(c);
        fc.drawRoundRect(new RectF(cx - 26, cy - 14, cx + 26, cy + 18), 5, 5, fill);
        fc.drawRoundRect(new RectF(cx - 26, cy - 22, cx - 4, cy - 8), 4, 4, fill);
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
    private void iconSat(float cx, float cy, int c) {
        fill.setColor(c);
        fc.drawRect(cx - 4, cy - 5, cx + 5, cy + 6, fill);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2); p.setColor(c);
        fc.drawRect(cx - 24, cy - 14, cx - 8, cy + 14, p);
        fc.drawRect(cx + 8, cy - 14, cx + 24, cy + 14, p);
        line(cx - 24, cy, cx - 4, cy, 2, c);
        line(cx + 5, cy, cx + 24, cy, 2, c);
        line(cx + 4, cy - 6, cx + 13, cy - 20, 2, c);
        circle(cx + 14, cy - 22, 4, 2, c);
    }
    private void iconWifi(float cx, float cy, int c) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); p.setColor(c);
        for (int k = 0; k < 3; k++) {
            float r = 10 + k * 9f;
            fc.drawArc(new RectF(cx - r, cy - r + 8, cx + r, cy + r + 8), -132, 84, false, p);
        }
        dot(cx, cy + 14, 3.2f, c);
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
    private void iconInfo(float cx, float cy, int c) {
        circle(cx, cy, 24, 2.6f, c);
        dot(cx, cy - 11, 3.0f, c);
        line(cx, cy - 3, cx, cy + 13, 3.2f, c);
    }
    private void iconDesktop(float cx, float cy, int c) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2); p.setColor(c);
        fc.drawRoundRect(new RectF(cx - 26, cy - 20, cx + 26, cy + 8), 4, 4, p);
        line(cx, cy + 8, cx, cy + 20, 2, c);
        line(cx - 14, cy + 20, cx + 14, cy + 20, 2, c);
    }
    private void iconPower(float cx, float cy, int c) {
        path.reset();
        for (int i = 0; i <= 36; i++) {
            double deg = 38.0 + (322.0 - 38.0) * i / 36.0;
            double rad = deg * Math.PI / 180.0;
            float x = (float) (cx + 15.0 * Math.sin(rad));
            float y = (float) (cy + 4 - 15.0 * Math.cos(rad));
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); p.setColor(c); fc.drawPath(path, p);
        line(cx, cy - 20, cx, cy + 2, 3, c);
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

    private String firstLine(String path) {
        String t = readTextFile(path);
        if (t == null) return null;
        int p = t.indexOf('\n');
        if (p >= 0) t = t.substring(0, p);
        t = t.trim();
        return t.isEmpty() ? null : t;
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
        boolean connected = wifiTransport || (wi != null && wi.getSupplicantState() == SupplicantState.COMPLETED && wi.getNetworkId() != -1);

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
            int r = wi != null ? wi.getRssi() : 0;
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

        int rssi = (wi != null) ? wi.getRssi() : Integer.MIN_VALUE;
        if (connected && rssi > -150 && rssi < 0) {
            int lvl = rssi >= -55 ? 4 : rssi >= -67 ? 3 : rssi >= -75 ? 2 : rssi >= -85 ? 1 : 0;
            String qual = lvl == 4 ? "极佳" : lvl == 3 ? "优秀" : lvl == 2 ? "良好" : lvl == 1 ? "一般" : "较弱";
            wifiVal[2] = rssi + " dBm · 等级 " + lvl + "/4 · " + qual;
        } else wifiVal[2] = connected ? "不可读取（需定位权限）" : "未连接";

        int freq = wi != null ? wi.getFrequency() : 0;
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

        int link = wi != null ? wi.getLinkSpeed() : -1;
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
            simStatus = "SIM " + stateName + " · 未授权"; simStatusRight = "授予电话权限可读取完整信息"; simStatusCol = C_YEL;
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
        aboutStatus = "安卓兼容版"; aboutStatusRight = "v" + ver + " · 无联网上传";
        aboutVal[0] = "GPS测速（GPSSpeed）";
        aboutVal[1] = "v" + ver + " · " + code;
        aboutVal[2] = ctx.getPackageName();
        aboutVal[3] = "Android 6.0 – 17（minSdk 23 / targetSdk 36）";
        aboutVal[4] = "10 套主题 · 手机 16:9–21:9 横竖屏（含 720p/1.5K/2K）· 车机 16:9 / 8:3 / 5:3";
        aboutVal[5] = "GPS 测速 · 统计记录 · 硬件/WiFi/SIM 检测 · GNSS/在轨卫星 · 文件管理";
        aboutVal[6] = "所有检测均在本机完成，不联网、不上传，不读取 IMEI/短信/通讯录";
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
            for (File f : list) {
                FItem it = new FItem();
                it.name = f.getName();
                it.isDir = f.isDirectory();
                it.sizeBytes = it.isDir ? 0 : f.length();
                it.file = f;
                files.add(it);
                if (files.size() >= 300) break;
            }
            if (files.isEmpty()) {
                try {
                    if (dir.getCanonicalPath().equals(Environment.getExternalStorageDirectory().getCanonicalPath())
                            && Build.VERSION.SDK_INT >= 29) {
                        fileMsg = "公共存储受 Android 11+ 限制，请点「应用目录」查看本应用文件";
                    } else fileMsg = "空文件夹";
                } catch (Throwable e) { fileMsg = "空文件夹"; }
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
            if (listener != null) listener.onToast("文件超过 512 KB，仅支持查看 512 KB 以内文本");
            return;
        }
        byte[] data = readFileLimited(f, 512 * 1024);
        if (data == null) {
            if (listener != null) listener.onToast("无法读取文件：" + f.getName());
            return;
        }
        int check = Math.min(data.length, 4096);
        for (int i = 0; i < check; i++) if (data[i] == 0) {
            if (listener != null) listener.onToast("二进制文件，无法以文本方式查看");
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

    // ---------------- 在轨卫星静态资料 ----------------
    private static final String[] SAT_NAME = {"GPS 美国", "北斗 中国", "GLONASS 俄", "Galileo 欧", "QZSS 日"};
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
        // 四角细线装饰（无背景图时的矢量兜底）
        hline(14, 44, 12, C_FRAME_D); rect(14, 12, 16, 30, C_FRAME_D);
        rect(dw - 46, 12, dw - 44, 30, C_FRAME_D); hline(dw - 44, dw - 14, 12, C_FRAME_D);
        hline(14, 44, dh - 10, C_FRAME_D); rect(14, dh - 28, 16, dh - 10, C_FRAME_D);
        rect(dw - 46, dh - 28, dw - 44, dh - 10, C_FRAME_D); hline(dw - 44, dw - 14, dh - 10, C_FRAME_D);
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
            default: composeHome(); break;
        }
    }

    private static final String[] CARD_TITLE = {"硬件信息", "文件管理", "GNSS 检测", "WiFi 检测", "SIM 卡检测", "统计设置", "关于详情"};
    private static final String[] CARD_DESC = {
            "系统 · SoC · 电池 · 传感器",
            "浏览存储 · 文本查看 · 排序",
            "定位 · NMEA · 在轨卫星",
            "WLAN · 信号 · IP · MAC",
            "SIM 状态 · 运营商 · 信号",
            "断电清零 · 累计统计",
            "版本 · 功能 · 隐私说明"
    };
    private static final int CARD_COUNT = 7;

    /** 顶栏返回上一级箭头（设置首页左侧）：点击退出设置返回测速主界面 */
    private void drawBackArrow(float cx, float cy, int c) {
        line(cx + 9, cy, cx - 9, cy, 2.5f, c);
        line(cx - 9, cy, cx - 1, cy - 8, 2.5f, c);
        line(cx - 9, cy, cx - 1, cy + 8, 2.5f, c);
    }

    private int homeCardW() { return (dw - 60) / 2; }
    private int homeGapY() { return dh >= 500 ? 10 : 8; }
    private int homeCardH() { return Math.min(104, (dh - 72 - homeGapY() * 3 - 14) / 4); }
    private int homeTop() {
        int total = homeCardH() * 4 + homeGapY() * 3;
        return 72 + Math.max(6, (dh - 72 - total) / 2);
    }
    private int[] homeCard(int i) {
        int cw = homeCardW(), x0 = 20, y0 = homeTop();
        int col = i % 2, row = i / 2;
        int l = x0 + col * (cw + 20);
        int t = y0 + row * (homeCardH() + homeGapY());
        return new int[]{l, t, l + cw, t + homeCardH()};
    }

    private void composeHome() {
        rect(0, 0, dw, 72, C_TOPBAR);
        drawBackArrow(34, 36, C_ACCENT);
        font.drawLeft(fc, F_TITLE, "设置", 62, 36, C_TEXT);
        hline(0, dw, 72, C_FRAME_D);
        for (int i = 0; i < CARD_COUNT; i++) {
            int[] r = homeCard(i);
            int l = r[0], t = r[1], rr = r[2], b = r[3];
            int icx = l + 56, icy = (t + b) / 2;
            int hh = b - t;
            roundBox(l, t, rr, b, 14, C_BTN, C_FRAME, 1);
            if (i == 0) iconChip(icx, icy, C_ACCENT);
            else if (i == 1) iconFolder(icx, icy, C_YEL);
            else if (i == 2) iconSignal(icx, icy, C_GREEN);
            else if (i == 3) iconWifi(icx, icy, C_ACCENT);
            else if (i == 4) iconSim(icx, icy, C_YEL);
            else if (i == 5) iconInfo(icx, icy, C_GREEN);
            else iconInfo(icx, icy, C_ACCENT);
            font.drawLeft(fc, F_TITLE, CARD_TITLE[i], l + 106, t + hh * 40 / 100, C_TEXT);
            font.drawLeftTrunc(fc, F_SMALL, CARD_DESC[i], l + 106, t + hh * 69 / 100, rr - l - 132, C_SUB);
            font.drawRight(fc, F_HEAD, ">", rr - 18, icy, C_FRAME);
        }
    }

    private void composeStats() {
        composeHeader("统计设置");
        boolean on = GpsState.clearStatsOnBoot;
        int y0 = 76, rowH = 88;
        roundBox(16, y0, dw - 16, y0 + rowH, 10, C_PANEL, C_FRAME, 1);
        font.drawLeft(fc, F_TITLE, "断电/重启后清零统计", 38, y0 + 30, C_TEXT);
        font.drawLeftTrunc(fc, F_SMALL, "开启后，设备重新上电或重启时自动清空最高时速、累计里程与行驶时间",
                38, y0 + 61, dw - 150, C_SUB);
        int tw = 68, th = 34, tx = dw - 32 - tw, ty = y0 + (rowH - th) / 2;
        roundBox(tx, ty, tx + tw, ty + th, 17, on ? 0xFF0E2A1F : C_BTN, on ? C_GREEN : C_FRAME, 1);
        dot(tx + (on ? tw - 17 : 17), ty + th / 2, 12, on ? C_GREEN : C_SUB);
        font.drawRight(fc, F_HEAD, on ? "已开启" : "已关闭", tx - 14, y0 + rowH / 2, on ? C_GREEN : C_SUB);

        int y1 = y0 + rowH + 18;
        roundBox(16, y1, dw - 16, y1 + rowH, 10, C_PANEL, C_FRAME, 1);
        font.drawLeft(fc, F_TITLE, "当前累计统计", 38, y1 + 28, C_TEXT);
        int maxI = (int) (GpsState.maxSpeed + 0.5);
        int avgI = 0;
        if (GpsState.movingS >= 3.0 && GpsState.tripM > 5.0) {
            avgI = (int) ((GpsState.tripM / 1000.0) / (GpsState.movingS / 3600.0) + 0.5);
        }
        int kmI = (int) (GpsState.tripM / 1000.0);
        int sec = (int) GpsState.movingS;
        int hh = Math.min(99, sec / 3600), mm = (sec % 3600) / 60;
        String line1 = String.format(Locale.US, "最高 %d km/h  ·  平均 %d km/h", maxI, avgI);
        String line2 = String.format(Locale.US, "累计里程 %d km  ·  行驶时间 %02d:%02d", kmI, hh, mm);
        font.drawLeft(fc, F_BODY, line1, 38, y1 + 56, C_ACCENT);
        font.drawLeft(fc, F_SMALL, line2, 38, y1 + 78, C_SUB);

        int hintY = Math.min(y1 + rowH + 34, dh - 96);
        font.drawLeft(fc, F_SMALL, "关闭时统计跨重启保留；开启后仅统计当前上电周期。", 24, hintY, C_LABEL);
        int bt = dh - 72;
        drawBtn(16, bt, dw - 16, bt + 52, statsConfirmClear ? "再次点击确认清零当前统计" : "清零当前统计", F_HEAD, true);
    }

    private void composeHw() {
        composeHeader("硬件信息", true);
        int bt = hwBtnTop();
        int top = 68, gapY = dh >= 500 ? 7 : 4;
        int rowH = Math.max(40, (bt - 6 - top - gapY * 5) / 6);
        int colW = (dw - 40 - 16) / 2;
        int pages = (hwItems.size() + HW_PER_PAGE - 1) / HW_PER_PAGE;
        if (pages < 1) pages = 1;
        if (hwPage >= pages) hwPage = pages - 1;
        if (hwPage < 0) hwPage = 0;
        int start = hwPage * HW_PER_PAGE;
        for (int i = 0; i < HW_PER_PAGE; i++) {
            int idx = start + i;
            if (idx >= hwItems.size()) break;
            int col = i % 2, row = i / 2;
            int l = 20 + col * (colW + 16);
            int r = l + colW;
            int y = top + row * (rowH + gapY);
            roundBox(l, y, r, y + rowH, 9, C_ROW, C_FRAME_D, 1);
            rect(l + 8, y + 10, l + 11, y + rowH - 10, (i % 2 == 0) ? C_ACCENT : C_ACC_DIM);
            int ly = y + Math.max(14, rowH * 29 / 100);
            int vy = y + Math.max(34, rowH * 70 / 100);
            String[] item = hwItems.get(idx);
            font.drawLeft(fc, F_SMALL, item[0], l + 22, ly, C_LABEL);
            sysDrawLeftTrunc(sysBody, item[1], l + 22, vy, r - l - 34, C_TEXT);
        }
        int[] pb = hwPrevBtn(), nb = hwNextBtn();
        drawBtn(pb[0], bt, pb[1], bt + 46, "上一页", F_HEAD, hwPage > 0);
        drawBtn(nb[0], bt, nb[1], bt + 46, "下一页", F_HEAD, hwPage + 1 < pages);
        font.drawCentered(fc, F_SMALL, "第 " + (hwPage + 1) + " / " + pages + " 页 · 共 " + hwItems.size() + " 项", dw / 2, bt + 23, C_SUB);
    }

    private void detBanner(String st, String right, int col) {
        roundBox(16, 64, dw - 16, 100, 9, C_PANEL, C_FRAME_D, 1);
        dot(36, 82, 5, col);
        font.drawLeft(fc, F_HEAD, st, 50, 82, col);
        sysDrawRight(sysSmall, right, dw - 32, 82, C_SUB);
    }

    private void detRow(int idx, int count, String label, String value, int col, int fid) {
        int h = detRowH(count);
        int y = 104 + idx * (h + 2);
        int cy = y + h / 2;
        roundBox(16, y, dw - 16, y + h, 7, C_ROW, C_LINE, 1);
        rect(24, y + 6, 27, y + h - 6, (idx % 2 == 0) ? C_ACCENT : C_ACC_DIM);
        font.drawLeft(fc, F_SMALL, label, 38, cy, C_SUB);
        sysDrawLeftTrunc(sysBody, value == null ? "--" : value, 158, cy, dw - 158 - 34, col);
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

    private void composeAbout() {
        composeHeader("关于详情");
        detBanner(aboutStatus, aboutStatusRight, C_GREEN);
        for (int i = 0; i < aboutLab.length; i++) {
            int col = (i == 1 || i == 2 || i == aboutLab.length - 1) ? C_ACCENT : (i >= 6 ? C_SUB : C_TEXT);
            detRow(i, aboutLab.length, aboutLab[i], aboutVal[i] == null ? "--" : aboutVal[i], col, F_BODY);
        }
        int bt = detBtnTop();
        int[] b0 = gnssBottomBtn(0), b1 = gnssBottomBtn(1);
        drawBtn(b0[0], bt, b0[1], bt + 52, "刷新信息", F_HEAD, true);
        drawBtn(b1[0], bt, b1[1], bt + 52, "返回设置首页", F_HEAD, true);
    }

    private void composeFiles() {
        composeHeader("文件管理");
        String path = curDir == null ? "/" : curDir.getAbsolutePath();
        sysDrawLeftTrunc(sysBody, "位置: " + path, 18, 72, dw - 36, C_ACCENT);
        int[] q0 = quickBtn(0), q1 = quickBtn(1), q2 = quickBtn(2), q3 = quickBtn(3);
        drawBtn(q0[0], 86, q0[1], 124, "内置存储", F_HEAD, true);
        drawBtn(q1[0], 86, q1[1], 124, "应用目录", F_HEAD, true);
        drawBtn(q2[0], 86, q2[1], 124, "上级目录", F_HEAD, curDir != null && curDir.getParentFile() != null);
        drawBtn(q3[0], 86, q3[1], 124, "排序：" + SORT_LABEL[sortMode], F_HEAD, true);

        int rows = fileRows();
        int pages = (files.size() + rows - 1) / rows; if (pages < 1) pages = 1;
        font.drawLeft(fc, F_SMALL, "共 " + files.size() + " 项 · 第 " + (fTop / rows + 1) + "/" + pages + " 页" + (files.size() >= 300 ? "（最多显示 300 项）" : ""), 18, 139, C_LABEL);
        font.drawRight(fc, F_SMALL, "隐藏文件：" + (showHidden ? "开" : "关"), dw - 20, 139, showHidden ? C_ACCENT : C_SUB);

        for (int i = 0; i < rows; i++) {
            int idx = fTop + i;
            int y = ROW_Y0 + i * ROW_H;
            int cy = y + 19;
            if (idx >= files.size()) break;
            FItem it = files.get(idx);
            if (idx == fSel) roundBox(16, y, dw - 16, y + 38, 8, C_BTNHI, C_ACCENT, 1);
            else roundBox(16, y, dw - 16, y + 38, 8, C_ROW, C_FRAME_D, 1);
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
            sysDrawLeftTrunc(sysBody, it.name, 58, cy, dw - 200, C_TEXT);
            if (it.isDir) font.drawRight(fc, F_SMALL, "文件夹", dw - 38, cy, C_YEL);
            else font.drawRight(fc, F_SMALL, fmtBytes(it.sizeBytes), dw - 38, cy, C_SUB);
        }
        if (files.isEmpty()) {
            sysDrawCentered(sysBody, fileMsg.isEmpty() ? "（空文件夹）" : fileMsg, dw / 2f, dh / 2f, C_LABEL);
        }
        int bt = fileBtnTop();
        int[] b0 = fileBottomBtn(0), b1 = fileBottomBtn(1), b2 = fileBottomBtn(2), b3 = fileBottomBtn(3);
        drawBtn(b0[0], bt, b0[1], bt + 56, "打开", F_HEAD, fSel >= 0 && fSel < files.size());
        drawBtn(b1[0], bt, b1[1], bt + 56, "上级", F_HEAD, curDir != null && curDir.getParentFile() != null);
        drawBtn(b2[0], bt, b2[1], bt + 56, "上页", F_HEAD, fTop > 0);
        drawBtn(b3[0], bt, b3[1], bt + 56, "下页", F_HEAD, fTop + rows < files.size());
        font.drawRight(fc, F_SMALL, "第 " + (fTop / rows + 1) + " / " + pages + " 页", dw - 18, bt + 28, C_SUB);
    }

    private void composeText() {
        composeHeader("文本查看");
        sysDrawLeftTrunc(sysBody, textName, 18, 72, Math.max(200, dw - 300), C_ACCENT);
        int lines = textPageLines();
        int totalPages = (textLines.size() + lines - 1) / lines;
        if (totalPages < 1) totalPages = 1;
        int cur = textTop / lines + 1;
        font.drawRight(fc, F_SMALL, textEnc + " · " + fmtBytes(textBytes) + " · " + textLines.size() + " 行", dw - 18, 72, C_SUB);
        hline(16, dw - 16, 88, C_FRAME_D);
        for (int i = 0; i < lines; i++) {
            int idx = textTop + i;
            if (idx >= textLines.size()) break;
            int cy = TEXT_Y0 + i * TEXT_LINE_H;
            sysDrawLeftTrunc(sysText, textLines.get(idx), 20, cy, dw - 40, C_TEXT);
        }
        int bt = textBtnTop();
        int[] b0 = textBtn(0), b1 = textBtn(1), b2 = textBtn(2);
        drawBtn(b0[0], bt, b0[1], bt + 54, "上页", F_HEAD, textTop > 0);
        drawBtn(b1[0], bt, b1[1], bt + 54, "下页", F_HEAD, textTop + lines < textLines.size());
        drawBtn(b2[0], bt, b2[1], bt + 54, "返回列表", F_HEAD, true);
        font.drawRight(fc, F_SMALL, "第 " + cur + " / " + totalPages + " 页", dw - 18, bt + 27, C_SUB);
    }

    // GNSS 详情单行（标签 + 实时数值）
    private void gnssRow(int idx, String label, String value, int valCol, int valFont, int valueMaxW) {
        int y = gnssRowY(idx), h = gnssRowH();
        int cy = y + h / 2;
        roundBox(16, y, dw - 16, y + h, 7, C_ROW, C_LINE, 1);
        rect(24, y + 8, 27, y + h - 8, (idx % 2 == 0) ? C_ACCENT : C_ACC_DIM);
        font.drawLeft(fc, F_SMALL, label, 38, cy, C_SUB);
        font.drawLeftTrunc(fc, valFont, value, 158, cy, valueMaxW, valCol);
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

        roundBox(16, 64, dw - 16, 100, 9, C_PANEL, C_FRAME_D, 1);
        dot(36, 82, 5, stCol);
        font.drawLeft(fc, F_HEAD, st, 50, 82, stCol);
        int age = fix ? GpsState.getFixAgeSec() : -1;
        String ageStr = (age >= 0) ? ("更新 " + age + " 秒前") : "等待定位数据";
        font.drawRight(fc, F_SMALL, "卫星 可见 " + GpsState.satsView + " · 参与 " + GpsState.satsUsed + "    " + ageStr, dw - 32, 82, C_SUB);

        int maxW = dw - 158 - 34;
        gnssRow(0, "定位权限", perm ? "已授权（精确位置）" : "未授权（请到系统设置开启）", perm ? C_GREEN : C_RED, F_BODY, maxW);
        gnssRow(1, "位置服务", locOn ? "GPS 已开启" : "GPS 未开启 / 未知", locOn ? C_GREEN : C_YEL, F_BODY, maxW);
        gnssRow(2, "数据来源", Build.VERSION.SDK_INT >= 24 ? "内置 GNSS · NMEA + GnssStatus" : "内置 GNSS · NMEA + Location", C_SUB, F_BODY, maxW);
        String statusVal = (fix ? "已定位（3D Fix）" : "搜索中") + " · 可见 " + GpsState.satsView + " / 参与 " + GpsState.satsUsed + " 颗";
        gnssRow(3, "定位状态", statusVal, fix ? C_GREEN : C_YEL, F_BODY, maxW);

        int y4 = gnssRowY(4), h4 = gnssRowH(), cy4 = y4 + h4 / 2;
        roundBox(16, y4, dw - 16, y4 + h4, 7, C_ROW, C_LINE, 1);
        rect(24, y4 + 8, 27, y4 + h4 - 8, C_ACCENT);
        font.drawLeft(fc, F_SMALL, "经纬度", 38, cy4, C_SUB);
        String coord;
        if (fix) {
            coord = String.format(Locale.US, "%s %.6f°   %s %.6f°", GpsState.lat < 0 ? "南纬" : "北纬", Math.abs(GpsState.lat),
                    GpsState.lon < 0 ? "西经" : "东经", Math.abs(GpsState.lon));
        } else coord = "北纬 --°   东经 --°";
        font.drawLeftTrunc(fc, F_BODY, coord, 158, cy4, Math.max(220, dw - 158 - 32 - 120), fix ? C_ACCENT : C_SUB);
        String hd = GpsState.hdop > 0 ? String.format(Locale.US, "HDOP %.1f", GpsState.hdop) : "HDOP --";
        font.drawRight(fc, F_SMALL, hd, dw - 32, cy4, C_SUB);

        String altSpd = (fix ? String.format(Locale.US, "%.0f m", GpsState.alt) : "-- m")
                + "   ·   " + (fix ? String.format(Locale.US, "%.1f km/h（显示 %.0f）", GpsState.speedKmh, GpsState.speedDisp) : "-- km/h");
        gnssRow(5, "海拔 / 速度", altSpd, fix ? C_TEXT : C_SUB, F_BODY, maxW);
        gnssRow(6, "航向", fix ? String.format(Locale.US, "%.0f°", GpsState.course) : "--°", fix ? C_TEXT : C_SUB, F_BODY, maxW);
        gnssRow(7, "最近 NMEA", (GpsState.lastNmea == null || GpsState.lastNmea.isEmpty()) ? "（等待 NMEA 数据…）" : GpsState.lastNmea, C_SUB, F_SMALL, maxW);

        int bt = gnssBtnTop();
        int[] b0 = gnssBottomBtn(0), b1 = gnssBottomBtn(1);
        drawBtn(b0[0], bt, b0[1], bt + 52, "NMEA 日志", F_HEAD, true);
        drawBtn(b1[0], bt, b1[1], bt + 52, "在轨卫星", F_HEAD, true);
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
        font.drawLeft(fc, F_SMALL, "最近 " + n + " 条 · 第 " + pageNo + "/" + pages + " 页（新→旧）", 18, 72, C_SUB);
        hline(16, dw - 16, 88, C_FRAME_D);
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
                int cy = 102 + i * 21;
                font.drawLeft(fc, F_SMALL, String.format(Locale.US, "%02d", idx + 1), 18, cy, C_LABEL);
                font.drawLeftTrunc(fc, F_SMALL, ln, 50, cy, dw - 74, col);
            }
        }
        int bt = nmeaBtnTop();
        int[] b0 = nmeaBtn(0), b1 = nmeaBtn(1), b2 = nmeaBtn(2), b3 = nmeaBtn(3);
        drawBtn(b0[0], bt, b0[1], bt + 54, "上页(旧)", F_HEAD, nmeaPage + 1 < pages);
        drawBtn(b1[0], bt, b1[1], bt + 54, "下页(新)", F_HEAD, nmeaPage > 0);
        drawBtn(b2[0], bt, b2[1], bt + 54, "最新", F_HEAD, nmeaPage != 0);
        drawBtn(b3[0], bt, b3[1], bt + 54, "返回 GNSS", F_HEAD, true);
    }

    private void composeSat() {
        composeHeader("在轨卫星");
        ArrayList<GpsState.Sat> sats = GpsState.getSats(32);
        int n = sats.size();
        int totalFound = GpsState.getSatCount();
        boolean valid = n > 0;
        if (valid) {
            font.drawLeft(fc, F_SMALL, "在轨约 136 颗（公开约值） · 实时搜到 " + totalFound + " 颗"
                    + (totalFound > 32 ? "（显示信号最强 32 颗）" : ""), 18, 70, C_SUB);
        } else {
            font.drawLeft(fc, F_SMALL, "在轨约 136 颗（公开约值） · 未读取到实时搜星", 18, 70, C_SUB);
        }
        font.drawRight(fc, F_SMALL, "主搜频段 L1 1575.42 MHz", dw - 18, 70, C_LABEL);
        font.drawLeft(fc, F_HEAD, "搜到的卫星（代号 · 频段 · 信号强度）", 18, 92, C_ACCENT);
        font.drawRight(fc, F_SMALL, "柱高 = 信噪比 0~50 dB-Hz", dw - 18, 94, C_LABEL);

        int[] live = new int[5];
        for (int i = 0; i < n; i++) live[satSysIndex(sats.get(i).sys)]++;

        final boolean compactSat = dh <= 450;
        final boolean tallSat = dh >= 580;
        if (!valid) {
            roundBox(16, 106, dw - 16, compactSat ? 228 : (tallSat ? 272 : 240), 10, C_PANEL, C_FRAME_D, 1);
            font.drawCentered(fc, F_BODY, "未获取到实时搜星数据", dw / 2, compactSat ? 144 : (tallSat ? 172 : 152), C_SUB);
            font.drawCentered(fc, F_SMALL, "请打开 GPS 测速并到窗边/户外，搜到卫星后这里会并列显示代号 · 频段 · 信号强度", dw / 2, compactSat ? 186 : (tallSat ? 226 : 198), C_LABEL);
        } else {
            int baseY = tallSat ? 236 : (compactSat ? 182 : 198);
            final int maxH = tallSat ? 76 : (compactSat ? 46 : 52);
            int totalW = dw - 32;
            int bigUI = (n <= 18) ? 1 : 0;
            int fCode = bigUI != 0 ? F_HEAD : (n <= 24 ? F_SMALL : F_TINY);
            int fNum = bigUI != 0 ? F_NUM22 : F_NUM18;
            int fBand = (n <= 24) ? F_SMALL : F_TINY;
            int numOff = bigUI != 0 ? 13 : 11;
            int codeCy = baseY + (tallSat ? (bigUI != 0 ? 12 : 10) : (compactSat ? (bigUI != 0 ? 12 : 10) : (bigUI != 0 ? 13 : 11)));
            int bandCy = baseY + (tallSat ? 28 : (compactSat ? (bigUI != 0 ? 31 : (n <= 24 ? 30 : 29))
                                             : (bigUI != 0 ? 34 : (n <= 24 ? 30 : 29))));
            hline(14, dw - 14, baseY - maxH, C_LINE);
            hline(14, dw - 14, baseY - maxH / 2, C_LINE);
            hline(14, dw - 14, baseY + 1, C_FRAME_D);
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
            int x0 = 16 + Math.max(0, (totalW - used) / 2);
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
                rect(cx - bw / 2, baseY - maxH, cx + bw / 2, baseY, C_ROW);
                if (bh > 0) rect(cx - bw / 2, baseY - bh, cx + bw / 2, baseY, sc);
                font.drawCentered(fc, fNum, String.valueOf(s.snr), cx, baseY - bh - numOff, C_TEXT);
                font.drawCentered(fc, fCode, codes[i], cx, codeCy, sc);
                font.drawCentered(fc, fBand, satBandW(s.sys), cx, bandCy, C_SUB);
            }
        }
        // 手机 20:9 纵向空间较紧凑：表格行距压缩，频段轴与上下交错刻度标签全部收进 450 画布内
        int tableTitleY, rowY0, rowStep, rowH, axisY, tickTop, tickBot, tickUpCy, tickDownCy;
        if (dh <= 450) {
            tableTitleY = 242; rowY0 = 256; rowStep = 22; rowH = 21;
            axisY = 396; tickTop = 388; tickBot = 406; tickUpCy = 378; tickDownCy = 416;
        } else if (dh >= 580) {
            tableTitleY = 292; rowY0 = 306; rowStep = 36; rowH = 32;
            axisY = 528; tickTop = 517; tickBot = 537; tickUpCy = 505; tickDownCy = 550;
        } else {
            tableTitleY = 254; rowY0 = 268; rowStep = 27; rowH = 25;
            axisY = 436; tickTop = 427; tickBot = 445; tickUpCy = 415; tickDownCy = 457;
        }
        font.drawLeft(fc, F_BODY, "在轨卫星（公开约值）", 18, tableTitleY, C_LABEL);
        font.drawRight(fc, F_SMALL, "高亮 = 车机常用主搜频段 · 搜到 = 实时", dw - 18, tableTitleY + 2, C_LABEL);
        int bandMax = Math.max(260, dw - 354);
        for (int i = 0; i < 5; i++) {
            int y = rowY0 + i * rowStep;
            int cy = y + rowH / 2;
            roundBox(16, y, dw - 16, y + rowH, 6, C_ROW, C_LINE, 1);
            font.drawLeft(fc, F_BODY, SAT_NAME[i], 30, cy, SAT_COL[i]);
            font.drawRight(fc, F_BODY, SAT_CNT[i], 226, cy, SAT_COL[i]);
            font.drawLeftTrunc(fc, F_SMALL, SAT_BAND[i], 240, cy, bandMax, C_SUB);
            font.drawRight(fc, F_SMALL, "搜到 " + live[i], dw - 26, cy, live[i] > 0 ? SAT_COL[i] : C_LABEL);
        }
        hline(40, dw - 40, axisY, C_FRAME);
        int axisW = dw - 80;
        for (int i = 0; i < 6; i++) {
            int x = 40 + (TICKF[i] - 1170) * axisW / 440;
            boolean hi = (i == 4);
            rect(x - 1, tickTop, x + (hi ? 2 : 1), tickBot, hi ? C_ACCENT : C_FRAME);
            font.drawCentered(fc, F_NUM18, TICK[i], x, TICKUP[i] != 0 ? tickUpCy : tickDownCy, hi ? C_ACCENT : C_SUB);
        }
    }

    // ---------------- 触摸 ----------------
    private static boolean in(float x, float y, int l, int t, int r, int b) {
        return x >= l && x < r && y >= t && y < b;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int act = e.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) { downX = e.getX(); downY = e.getY(); return true; }
        if (act == MotionEvent.ACTION_UP) {
            if (Math.abs(e.getX() - downX) > 30 * scale || Math.abs(e.getY() - downY) > 30 * scale) return true;
            float x = (e.getX() - offX) / scale, y = (e.getY() - offY) / scale;
            onTap(x, y);
            return true;
        }
        return super.onTouchEvent(e);
    }

    private void onTap(float x, float y) {
        if (page != HOME && in(x, y, 12, 8, 118, 48)) { goBack(); return; }
        if (page == HOME) {
            if (in(x, y, 12, 10, 66, 62)) { if (listener != null) listener.onExitSettings(); return; }
            for (int i = 0; i < CARD_COUNT; i++) {
                int[] c = homeCard(i);
                if (in(x, y, c[0], c[1], c[2], c[3])) {
                    if (i == 0) { loadHw(); hwPage = 0; page = HW; }
                    else if (i == 1) { loadFiles(safeDefaultDir()); page = FILES; }
                    else if (i == 2) { page = GNSS; }
                    else if (i == 3) { openWifiPage(); return; }
                    else if (i == 4) { openSimPage(); return; }
                    else if (i == 5) { statsConfirmClear = false; page = STATS; }
                    else { loadAbout(); page = ABOUT; }
                    invalidate();
                    return;
                }
            }
        } else if (page == HW) {
            if (in(x, y, dw - 108, 8, dw - 12, 48)) { loadHw(); invalidate(); return; }
            int pages = (hwItems.size() + HW_PER_PAGE - 1) / HW_PER_PAGE;
            if (pages < 1) pages = 1;
            int bt = hwBtnTop();
            int[] pb = hwPrevBtn(), nb = hwNextBtn();
            if (in(x, y, pb[0], bt, pb[1], bt + 46)) { if (hwPage > 0) { hwPage--; invalidate(); } return; }
            if (in(x, y, nb[0], bt, nb[1], bt + 46)) { if (hwPage + 1 < pages) { hwPage++; invalidate(); } return; }
        } else if (page == FILES) {
            int rows = fileRows();
            for (int i = 0; i < rows; i++) {
                int idx = fTop + i;
                int yy = ROW_Y0 + i * ROW_H;
                if (idx < files.size() && in(x, y, 16, yy, dw - 16, yy + 38)) {
                    fSel = idx;
                    invalidate();
                    return;
                }
            }
            int[] q0 = quickBtn(0), q1 = quickBtn(1), q2 = quickBtn(2), q3 = quickBtn(3);
            if (in(x, y, q0[0], 86, q0[1], 124)) { loadFiles(Environment.getExternalStorageDirectory()); invalidate(); return; }
            if (in(x, y, q1[0], 86, q1[1], 124)) {
                File d = getContext().getExternalFilesDir(null);
                if (d == null) d = getContext().getFilesDir();
                loadFiles(d);
                invalidate();
                return;
            }
            if (in(x, y, q2[0], 86, q2[1], 124)) { goUp(); invalidate(); return; }
            if (in(x, y, q3[0], 86, q3[1], 124)) { sortMode = (sortMode + 1) % 3; loadFiles(curDir); invalidate(); return; }
            if (in(x, y, dw - 210, 124, dw - 16, 154)) { showHidden = !showHidden; loadFiles(curDir); invalidate(); return; }
            int bt = fileBtnTop();
            int[] b0 = fileBottomBtn(0), b1 = fileBottomBtn(1), b2 = fileBottomBtn(2), b3 = fileBottomBtn(3);
            if (in(x, y, b0[0], bt, b0[1], bt + 56)) { openSelected(); return; }
            if (in(x, y, b1[0], bt, b1[1], bt + 56)) { goUp(); invalidate(); return; }
            if (in(x, y, b2[0], bt, b2[1], bt + 56)) { if (fTop >= rows) fTop -= rows; invalidate(); return; }
            if (in(x, y, b3[0], bt, b3[1], bt + 56)) { if (fTop + rows < files.size()) fTop += rows; invalidate(); return; }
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
            int bt = nmeaBtnTop();
            int[] b0 = nmeaBtn(0), b1 = nmeaBtn(1), b2 = nmeaBtn(2), b3 = nmeaBtn(3);
            if (in(x, y, b0[0], bt, b0[1], bt + 54)) { if (nmeaPage + 1 < pages) nmeaPage++; invalidate(); return; }
            if (in(x, y, b1[0], bt, b1[1], bt + 54)) { if (nmeaPage > 0) nmeaPage--; invalidate(); return; }
            if (in(x, y, b2[0], bt, b2[1], bt + 54)) { nmeaPage = 0; invalidate(); return; }
            if (in(x, y, b3[0], bt, b3[1], bt + 54)) { page = GNSS; invalidate(); return; }
        } else if (page == SAT) {
            // 在轨卫星页无操作按钮
        } else if (page == STATS) {
            int y0 = 76, rowH = 88;
            if (in(x, y, dw - 190, y0, dw - 16, y0 + rowH)) {
                GpsState.setClearStatsOnBoot(!GpsState.clearStatsOnBoot);
                invalidate();
                return;
            }
            int bt = dh - 72;
            if (in(x, y, 16, bt, dw - 16, bt + 52)) {
                if (!statsConfirmClear) {
                    statsConfirmClear = true;
                    invalidate();
                    return;
                }
                GpsState.resetStats();
                statsConfirmClear = false;
                if (listener != null) listener.onToast("统计已清零");
                invalidate();
                return;
            }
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
            int[] b0 = gnssBottomBtn(0), b1 = gnssBottomBtn(1);
            if (in(x, y, b0[0], bt, b0[1], bt + 52)) { loadAbout(); invalidate(); return; }
            if (in(x, y, b1[0], bt, b1[1], bt + 52)) { page = HOME; invalidate(); return; }
        }
    }

    private void goUp() {
        if (curDir != null && curDir.getParentFile() != null) {
            File parent = curDir.getParentFile();
            if (parent.getAbsolutePath().length() >= 1) loadFiles(parent);
        }
    }
}