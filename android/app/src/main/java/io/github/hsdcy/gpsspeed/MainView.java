package io.github.hsdcy.gpsspeed;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Vibrator;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

import java.util.Locale;

/** 主界面：响应式画布（手机 20:9 1000×450 / 16:9 960×540 / 超宽 8:3 1000×375 / 128:75 1024×600 / 旧 5:3 800×480） */
public class MainView extends View {
    public interface Listener { void onOpenSettings(); void onExit(); }

    // ---- 主题色板 ----
    static final int[] SKIN_ACCENT = {0xFF00C8DB,0xFF00CBB5,0xFFFF4848,0xFFE09438,0xFF58B85C,0xFFD880FF,0xFF90A6C6,0xFFEC6490,0xFF006CC4,0xFFBA5810};
    static final int[] SKIN_ACCENT_DIM = {0xFF00282C,0xFF002924,0xFF330E0E,0xFF2D1E0B,0xFF122512,0xFF2B1A33,0xFF1D2128,0xFF2F141D,0xFFA5CBEB,0xFFE8C7A6};
    // 主时速及其他数字读数固定高对比中性色：暗色主题近白、日间主题深墨；幽灵位同色系低亮中性灰
    static final int[] SKIN_SPEED_COL = {0xFFF2F7FF,0xFFF2F7FF,0xFFF2F7FF,0xFFF2F7FF,0xFFF2F7FF,0xFFF2F7FF,0xFFF2F7FF,0xFFF2F7FF,0xFF101C28,0xFF101C28};
    static final int[] SKIN_SPEED_DIM = {0xFF222C39,0xFF222C39,0xFF222C39,0xFF222C39,0xFF222C39,0xFF222C39,0xFF222C39,0xFF222C39,0xFFCED5DD,0xFFCED5DD};
    // 统计数值：比主车速低一档的柔和冷白/墨蓝，避免与主速白字争抢视觉焦点
    static final int[] SKIN_STAT_COL = {0xFFD4E0EF,0xFFD4E0EF,0xFFD4E0EF,0xFFD4E0EF,0xFFD4E0EF,0xFFD4E0EF,0xFFD4E0EF,0xFFD4E0EF,0xFF30455C,0xFF30455C};
    // 顶栏日期：按主题单独调校的高可读柔和色调（夜间取浅色化强调色，日间取深墨强调色）
    static final int[] SKIN_TOPBAR_COL = {0xFF7EE0F0,0xFF7EE6D4,0xFFFF9EA4,0xFFF7CD92,0xFF9EE0A4,0xFFE7B4FF,0xFFC8D6EA,0xFFFFB0C6,0xFF164E7C,0xFF7A4214};
    static final int[] SKIN_LABEL_COL = {0xFF4C759D,0xFF3F9D8F,0xFFB54145,0xFF835A3C,0xFF3A864C,0xFFA969BD,0xFF68788F,0xFFAA4868,0xFF345882,0xFF804016};
    static final int[] SKIN_FRAME_COL = {0xFF4C759E,0xFF409E8F,0xFFC11B20,0xFF845B3D,0xFF3A874C,0xFFAA69BF,0xFF68788F,0xFFAA4868,0xFF3C628E,0xFF8A481A};
    static final int[] SKIN_TEXT_COL = {0xFFEEF3F9,0xFFEEF3F9,0xFFEEF3F9,0xFFEEF3F9,0xFFEEF3F9,0xFFEEF3F9,0xFFEEF3F9,0xFFF5E9EE,0xFF102844,0xFF342414};
    /** 统计行前导零「幽灵位」极暗色：主文字色与统计面板底色约 1:9 混合 */
    static final int[] SKIN_TEXT_DIM = {0xFF202632,0xFF1D292E,0xFF2D191A,0xFF27221F,0xFF1B251F,0xFF2A1E35,0xFF202739,0xFF242434,0xFFCCDBE4,0xFFE2DAC4};
    static final int[] SKIN_EN_COL = {0xFFB6BECA,0xFFB6BECA,0xFFB6BECA,0xFFB6BECA,0xFFB6BECA,0xFFB6BECA,0xFFB0BACA,0xFFCEB0BC,0xFF4A6280,0xFF6E563A};
    static final int[] SKIN_CN_COL = {0xFFCAD0DA,0xFFCAD0DA,0xFFCAD0DA,0xFFCAD0DA,0xFFCAD0DA,0xFFCAD0DA,0xFFC4CCDA,0xFFE0BECA,0xFF344C68,0xFF4A3620};
    static final int[] SKIN_YEL_COL = {0xFFF8D61E,0xFFF8D61E,0xFFF8D61E,0xFFF8D61E,0xFFF8D61E,0xFFF8D61E,0xFFECCE78,0xFFFABE54,0xFFAA6E00,0xFFA65C00};
    static final int[] SKIN_STAR_COL = {0xFF161B26,0xFF161B26,0xFF161B26,0xFF161B26,0xFF161B26,0xFF161B26,0xFF1E222C,0xFF221820,0xFFCCDAEC,0xFFE8DCC6};
    static final int[] SKIN_RING_COL = {0xFF707682,0xFF707682,0xFF707682,0xFF707682,0xFF707682,0xFF707682,0xFF747A88,0xFF7E6E78,0xFF62748A,0xFF806C52};
    static final int[] SKIN_RINGIN_COL = {0xFF464E5C,0xFF464E5C,0xFF464E5C,0xFF464E5C,0xFF464E5C,0xFF464E5C,0xFF4A505E,0xFF54444E,0xFF9EAEC2,0xFFB6A68E};
    static final int[] SKIN_TICK_COL = {0xFF969DAA,0xFF969DAA,0xFF969DAA,0xFF969DAA,0xFF969DAA,0xFF969DAA,0xFF969CAA,0xFFA0909C,0xFF74869C,0xFF847058};
    static final String[] SKIN_NAMES = {"星夜蓝","极光青","霓虹红","琥珀橙","萤火绿","暮光紫","月光银","玫瑰粉","晴空蓝","暖阳白"};
    static final String[] DIR16 = {"正北","北偏东","东北","东偏北","正东","东偏南","东南","南偏东","正南","南偏西","西南","西偏南","正西","西偏北","西北","北偏西"};
    static final int C_RED = 0xFFE82C34;
    static final int SKINS = 10;

    // 抗锯齿字体 id（对应 font.dat）
    static final int F_TOP = 0, F_BIG = 1, F_LETTER_CN = 2, F_SKIN = 3, F_UNIT = 4, F_CLOCK = 5, F_VALUE = 6, F_ALT = 7, F_LETTER_EN = 8, F_STATUS = 9;

    // ---- 响应式画布与布局参数 ----
    private int mode = Design.MODE_LEGACY, dw = 800, dh = 480;
    private int viewW = 0, viewH = 0;
    private int topBarCy, leftMargin, rightMargin;
    private int labelX, satLabCy, satStatusX, satStatusCy, satStatusBase, satLineY, satLineX0, satLineX1;
    private int earthX, earthY, earthSize = 218;
    private int altLabCy, altLineY, altValCx, altValCy;
    private int speedCardX1, speedCardX2, speedCenterX, speedTitleY, speedUnitY;
    private int digX0, digY, digW, digH, digT, digPitch;
    private int statLabelX, statUnitX, statCx, timeHhCx, timeMmCx, timeColonCy;
    private int statValRight, statUnitLeft;
    private int insetL = 0, insetT = 0, insetR = 0, insetB = 0;
    private final int[] statRows = new int[4];
    private int clockCx, clockCy, clockLineX1, clockLineY;
    private int compCx, compCy, compR;
    private int skinLineY, skinNameCy;
    private int skinBtnL, skinBtnT, skinBtnR, skinBtnB;
    private int coordCx, coordCy;
    private int btnCy, gearCx, powerCx;
    private float btnW = 38f, btnH = 38f, btnCh = 0f, btnIcon = 1.44f;
    private int skinCx = 0;
    private int topBar2Cy = 0;        // 竖屏顶栏第二行（农历/节气/星座）
    private float leftPanelCx = 0f;   // 左栏内容居中基准（竖屏为全宽中心）

    private Canvas fc;
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint();
    private final Paint bgPaint = new Paint();
    private final Paint polyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Rect viewDst = new Rect(0, 0, 800, 480);
    private final Rect earthDst = new Rect();
    private final RectF tmpDst = new RectF();
    private final Rect tmpSrc = new Rect();

    private AAFont font;
    private SharedPreferences prefs;
    private Listener listener;
    private int skin = 1;
    private int skinBgTop = 0xFF061224, skinBgMid = 0xFF061224, skinBgBot = 0xFF030812;
    private Bitmap skinBmp;
    private Bitmap earthBmp;   // 高清静态地球图（earth.png）
    private int satLabelX8 = 0, satRightX8 = 0;   // 卫星行标签左缘与状态右缘（8.8 定点），用于海拔行对齐
    private String loadedSkinKey = "";
    private int cText, cAccent, cEn, cCn, cYel, cStar, cRing, cRingIn, cTick;

    private long lastSave = 0, lastAlertMono = 0;
    private ToneGenerator alertTone;
    private boolean running = false;
    private float scale = 1f, offX = 0, offY = 0;
    private float downX = 0, downY = 0;
    private long downT = 0;
    private int lastStateSig = 0;
    private boolean stateSigInit = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            tick();
            if (running) handler.postDelayed(this, 100);
        }
    };

    public MainView(Context ctx) {
        super(ctx);
        setFocusable(true);
        fill.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        GpsState.init(ctx);
        prefs = ctx.getApplicationContext().getSharedPreferences("gpsspeed", Context.MODE_PRIVATE);
        skin = prefs.getInt("skin", 1);
        if (skin < 1 || skin > SKINS) skin = 1;
        AssetManager am = ctx.getAssets();
        font = AAFont.load(am, "font.dat");
        earthBmp = decodeAsset("earth.png");
        setupLayout();
        ensureSkin();
        applySkinColors();
        lastSave = SystemClock.elapsedRealtime();
    }

    public void setListener(Listener l) { listener = l; }

    public void resume() {
        if (!running) {
            running = true;
            handler.post(ticker);
        }
    }

    public void pause() {
        running = false;
        handler.removeCallbacks(ticker);
        GpsState.saveStats();
        try { if (alertTone != null) { alertTone.release(); alertTone = null; } } catch (Throwable ignored) { }
        releaseSkin();
    }

    private void releaseSkin() {
        skinBmp = null;
        loadedSkinKey = "";
    }

    public void setSkin(int s) {
        if (s < 1 || s > SKINS) return;
        skin = s;
        ensureSkin();
        prefs.edit().putInt("skin", skin).apply();
        invalidate();
    }

    private Bitmap decodeAsset(String name) {
        try {
            byte[] b = AAFont.readAll(getContext().getAssets(), name);
            if (b == null) return null;
            return BitmapFactory.decodeByteArray(b, 0, b.length);
        } catch (Throwable e) { return null; }
    }

    /** 按当前设备分辨率选择背景套图：2K/1.5K/手机1080p / 车机1080p / 1920×720 / 1024×600 / 旧 5:3 */
    private String skinAssetName(int idx) {
        if (mode == Design.MODE_PHONE) {
            int maxPx = Math.max(viewW, viewH);
            int variant = (maxPx >= 3000) ? 3200 : ((maxPx >= 2600) ? 2800 : 2400);
            return "skin_phone_" + variant + "_" + idx + ".webp";
        }
        if (mode == Design.MODE_CAR) return "skin_car_" + idx + ".webp";
        if (mode == Design.MODE_WIDE) return "skin_wide_" + idx + ".webp";
        if (mode == Design.MODE_MID) return "skin_mid_" + idx + ".webp";
        if (mode == Design.MODE_PHONE_18_9) return "skin_phone189_" + idx + ".webp";
        if (mode == Design.MODE_PHONE_19_9) return "skin_phone199_" + idx + ".webp";
        if (mode == Design.MODE_PHONE_19_5_9) return "skin_phone195_" + idx + ".webp";
        if (mode == Design.MODE_PHONE_21_9) return "skin_phone219_" + idx + ".webp";
        if (mode == Design.MODE_PORTRAIT_16_9) return "skin_p169_" + idx + ".webp";
        if (mode == Design.MODE_PORTRAIT_18_9) return "skin_p189_" + idx + ".webp";
        if (mode == Design.MODE_PORTRAIT_19_9) return "skin_p199_" + idx + ".webp";
        if (mode == Design.MODE_PORTRAIT_19_5_9) return "skin_p195_" + idx + ".webp";
        if (mode == Design.MODE_PORTRAIT_20_9) return "skin_p209_" + idx + ".webp";
        if (mode == Design.MODE_PORTRAIT_21_9) return "skin_p219_" + idx + ".webp";
        return "skin" + idx + ".png";
    }

    private void ensureSkin() {
        String key = skinAssetName(skin);
        if (skinBmp != null && key.equals(loadedSkinKey)) return;
        Bitmap bm = decodeAsset(key);
        if (bm == null && mode != Design.MODE_LEGACY) {
            // 兜底：缺新尺寸背景时退回 5:3 原图，由 onDraw 居中裁切铺满
            bm = decodeAsset("skin" + skin + ".png");
        }
        if (bm == null) return;
        skinBmp = bm;
        loadedSkinKey = key;
        skinBgTop = sampleEdgeColor(bm, 0);
        skinBgMid = sampleEdgeColor(bm, bm.getHeight() / 2);
        skinBgBot = sampleEdgeColor(bm, bm.getHeight() - 1);
        applySkinColors();
    }

    /** 采样皮肤左右边缘底色，作为安全区留白背景，使缩放后的画布与留白自然衔接。 */
    private static int sampleEdgeColor(Bitmap bm, int y) {
        int w = bm.getWidth(), h = bm.getHeight();
        if (w <= 0 || h <= 0) return 0xFF061224;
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

    private void applySkinColors() {
        int sk = (skin >= 1 && skin <= SKINS) ? skin - 1 : 0;
        cText = SKIN_TEXT_COL[sk]; cAccent = SKIN_ACCENT[sk]; cEn = SKIN_EN_COL[sk]; cCn = SKIN_CN_COL[sk]; cYel = SKIN_YEL_COL[sk];
        cStar = SKIN_STAR_COL[sk]; cRing = SKIN_RING_COL[sk]; cRingIn = SKIN_RINGIN_COL[sk]; cTick = SKIN_TICK_COL[sk];
    }

    private void nextSkin() {
        skin = (skin % SKINS) + 1;
        ensureSkin();
        prefs.edit().putInt("skin", skin).apply();
        invalidate();
    }

    private void tick() {
        long now = SystemClock.elapsedRealtime();
        GpsState.tick();
        maybeAlert(now);
        if (now - lastSave >= 15000) {
            GpsState.saveStats();
            lastSave = now;
        }
        int sig = stateSignature();
        if (!stateSigInit || sig != lastStateSig) {
            stateSigInit = true;
            lastStateSig = sig;
            invalidate();
        }
    }

    /** 超速提醒：每 3 秒蜂鸣 + 振动一次（需 VIBRATE 权限；静音设备仅振动/红字） */
    @SuppressWarnings("deprecation")
    private void maybeAlert(long now) {
        if (!GpsState.overSpeed || GpsState.speedLimitKmh <= 0) return;
        if (now - lastAlertMono < 3000) return;
        lastAlertMono = now;
        try {
            if (alertTone == null) alertTone = new ToneGenerator(AudioManager.STREAM_MUSIC, 85);
            alertTone.startTone(ToneGenerator.TONE_PROP_BEEP2, 220);
        } catch (Throwable ignored) { }
        try {
            Vibrator vb = (Vibrator) getContext().getSystemService(Context.VIBRATOR_SERVICE);
            if (vb != null) vb.vibrate(180);
        } catch (Throwable ignored) { }
    }

    /** 主界面状态指纹：仅在可见内容变化时重绘，避免 10Hz 全屏重绘耗电 */
    private int stateSignature() {
        int[] tm = GpsState.displayTime();
        long latU = Math.round(GpsState.lat * 1000000.0);
        long lonU = Math.round(GpsState.lon * 1000000.0);
        int sig = 17;
        sig = sig * 31 + skin;
        sig = sig * 31 + (GpsState.permissionOk ? 1 : 0);
        sig = sig * 31 + (GpsState.locationEnabled ? 1 : 0);
        sig = sig * 31 + (GpsState.fix ? 1 : 0);
        sig = sig * 31 + GpsState.satsView;
        sig = sig * 31 + GpsState.satsUsed;
        sig = sig * 31 + (GpsState.fix ? (int) (GpsState.speedDisp + 0.5) : 0);
        int crs = (int) Math.round(((GpsState.course % 360.0) + 360.0) % 360.0);
        sig = sig * 31 + crs;
        sig = sig * 31 + (int) Math.round(GpsState.alt);
        sig = sig * 31 + Long.hashCode(latU);
        sig = sig * 31 + Long.hashCode(lonU);
        sig = sig * 31 + (int) (GpsState.maxSpeed + 0.5);
        sig = sig * 31 + (int) (GpsState.tripM / 1000.0);
        sig = sig * 31 + (int) (GpsState.movingS / 60.0);
        sig = sig * 31 + (GpsState.overSpeed ? 1 : 0);
        sig = sig * 31 + GpsState.unitMode;
        sig = sig * 31 + (GpsState.hudMirror ? 1 : 0);
        sig = sig * 31 + GpsState.language;
        for (int v : tm) sig = sig * 31 + v;
        return sig;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        viewW = w; viewH = h;
        int newMode = Design.modeFor(w, h);
        if (newMode != mode) {
            mode = newMode;
            releaseSkin();
            invalidate();
        }
        dw = Design.width(mode);
        dh = Design.height(mode);
        updateTransform();
        viewDst.set(0, 0, dw, dh);
        setupLayout();
        loadedSkinKey = "";
        requestApplyInsets();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        requestApplyInsets();
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        int[] v = SafeInsets.read(insets);
        if (v[0] != insetL || v[1] != insetT || v[2] != insetR || v[3] != insetB) {
            insetL = v[0]; insetT = v[1]; insetR = v[2]; insetB = v[3];
            updateTransform();
            invalidate();
        }
        return insets;
    }

    /** 手机横竖屏：画布等比缩小放入安全区（避让挖孔/刘海/大 R 角/底部手势区），并留出呼吸边距；
        车机/宽屏/4:3 固定画布保持原 contain 逻辑。 */
    private void updateTransform() {
        if (viewW <= 0 || viewH <= 0 || dw <= 0 || dh <= 0) {
            scale = 1f; offX = 0; offY = 0;
            return;
        }
        if (Design.isPortraitMode(mode)) {
            float d = getResources().getDisplayMetrics().density;
            float l = insetL + 10f * d;
            float r = viewW - insetR - 10f * d;
            float t = Math.max(insetT, 36f * d) + 8f * d;
            float b = viewH - Math.max(insetB, 24f * d) - 8f * d;
            if (r - l < dw * 0.5f || b - t < dh * 0.5f) {
                l = 0; r = viewW; t = 0; b = viewH;
            }
            scale = Math.min((r - l) / dw, (b - t) / dh);
            if (scale <= 0) scale = 1f;
            offX = l + ((r - l) - dw * scale) / 2f;
            offY = t + ((b - t) - dh * scale) / 2f;
        } else if (Design.isPhoneMode(mode)) {
            // 横屏手机：同样避让侧边挖孔/刘海与四角圆角，保留 10dp 左右、12dp 上下最小呼吸边距
            float d = getResources().getDisplayMetrics().density;
            float l = insetL + 10f * d;
            float r = viewW - insetR - 10f * d;
            float t = Math.max(insetT, 12f * d) + 8f * d;
            float b = viewH - Math.max(insetB, 12f * d) - 8f * d;
            if (r - l < dw * 0.5f || b - t < dh * 0.5f) {
                l = 0; r = viewW; t = 0; b = viewH;
            }
            scale = Math.min((r - l) / dw, (b - t) / dh);
            if (scale <= 0) scale = 1f;
            offX = l + ((r - l) - dw * scale) / 2f;
            offY = t + ((b - t) - dh * scale) / 2f;
        } else {
            scale = Math.min((float) viewW / dw, (float) viewH / dh);
            if (scale <= 0) scale = 1f;
            offX = (viewW - dw * scale) / 2f;
            offY = (viewH - dh * scale) / 2f;
        }
    }

    /** 新增手机横屏比例（18:9 / 19:9 / 19.5:9 / 21:9）：左右面板随宽度微调，中栏速度卡保持可容纳三位大字。 */
    private void setupPhoneLayout(int w) {
        float shrink = (1000 - w) * 0.25f;
        topBarCy = 23; leftMargin = 14; rightMargin = w - 14;
        labelX = 48; satLabCy = 73; satStatusX = 163; satStatusCy = 73; satStatusBase = 80;
        int speedX1 = Math.round(312f - shrink);
        int clockX1 = Math.round(w - 328f + shrink);
        int speedX2 = clockX1;
        speedCardX1 = speedX1; speedCardX2 = speedX2; speedCenterX = (speedX1 + speedX2) / 2;
        satLineY = 96; satLineX0 = leftMargin; satLineX1 = speedX1;
        int leftW = speedX1 - 20;
        earthSize = Math.max(150, Math.min(196, Math.round(180f * leftW / 292f)));
        earthX = Math.round(speedX1 / 2f - earthSize / 2f);
        earthY = Math.round(217f - earthSize / 2f);
        altLabCy = 362; altLineY = 338; altValCx = 163; altValCy = 362;
        speedTitleY = 74; speedUnitY = 97;
        digW = 80; digH = 104; digT = 15; digPitch = 96; digY = 114; digX0 = speedCenterX - 136;
        statLabelX = speedX1 + 54; statUnitX = speedX2 - 24; statCx = speedCenterX + 8;
        statRows[0] = 254; statRows[1] = 286; statRows[2] = 318; statRows[3] = 350;
        timeHhCx = statCx - 24; timeMmCx = statCx + 24; timeColonCy = 350;
        int rx0 = clockX1 + 10, rx1 = rightMargin + 6, rightW = rx1 - rx0;
        clockCx = (rx0 + rx1) / 2 + 1; clockCy = 73; clockLineX1 = clockX1; clockLineY = 96;
        compCx = clockCx; compCy = 218;
        compR = Math.max(82, Math.min(104, Math.round(94f * rightW / 310f)));
        skinLineY = 338; skinNameCy = 362;
        coordCx = w / 2; coordCy = 424; btnCy = 23; btnW = 38; btnH = 38; btnIcon = 1.44f; gearCx = 36; powerCx = w - 36;
        topBar2Cy = 0; leftPanelCx = (leftMargin + (speedCardX1 - 14)) / 2f; skinCx = compCx;
    }

    /** 竖屏手机画布（宽 450，高 800–1050）：去地球、罗盘居中放大；
        模块顺序：顶栏日期/功能入口 → 车速主卡片+统计 → 大罗盘 → 底部综合面板（时间 / 皮肤 / 卫星信号 / 海拔高度 / 经纬度）。 */
    private void setupPortraitLayout(int h) {
        topBarCy = 34; topBar2Cy = 56;
        leftMargin = 14; rightMargin = 436;
        int barY = h - 254;                 // 底部综合面板：altLineY(barY) .. h-12，高 242
        // 底部面板五行：时间(0..54) / 皮肤(54..108) / 卫星(108..150) / 海拔(150..192) / 经纬度(192..242)
        clockCx = 225; clockCy = barY + 27;
        skinCx = 225; skinNameCy = barY + 81;
        labelX = 51; satLabCy = barY + 129; satStatusX = 225; satStatusCy = barY + 129; satStatusBase = barY + 136;
        satLineY = barY + 150; satLineX0 = 26; satLineX1 = 424;   // 底图内已烘焙，严格内缩于面板
        altLineY = barY; altLabCy = barY + 171; altValCx = 225; altValCy = barY + 171;
        coordCx = 225; coordCy = barY + 217;
        // 车速主卡片 + 统计内板
        speedCardX1 = 14; speedCardX2 = 436; speedCenterX = 225;
        speedTitleY = 98; speedUnitY = 114;
        digX0 = 94; digY = 126; digW = 80; digH = 96; digT = 15; digPitch = 91;
        statLabelX = 68; statUnitX = 402; statCx = 225;
        statRows[0] = 254; statRows[1] = 286; statRows[2] = 318; statRows[3] = 350;
        timeHhCx = 201; timeMmCx = 249; timeColonCy = 350;
        // 罗盘面板：车速卡下方，底部综合面板上方
        int midTop = 380, midBottom = barY - 10;
        int midH = Math.max(120, midBottom - midTop);
        int midCy = (midTop + midBottom) / 2;
        earthSize = 0; earthX = 0; earthY = 0;
        compCx = 225; compCy = midCy;
        compR = Math.max(56, Math.min(132, (int) ((midH * 0.5f - 24f) / 1.06f)));
        skinLineY = barY + 108; clockLineY = 0;
        // 顶栏左右圆形功能入口：与两行日期/农历视觉块垂直居中（块中心≈45）
        btnCy = 44; btnW = 48; btnH = 48; btnIcon = 1.60f; gearCx = 44; powerCx = 406;
        leftPanelCx = 225f;
    }

    private void setupLayout() {
        if (mode == Design.MODE_PHONE) {
            topBarCy = 23; leftMargin = 14; rightMargin = 986;
            labelX = 48; satLabCy = 73; satStatusX = 163; satStatusCy = 73; satStatusBase = 80;
            satLineY = 96; satLineX0 = 14; satLineX1 = 312;
            earthX = 66; earthY = 127; earthSize = 180;
            altLabCy = 362; altLineY = 338; altValCx = 163; altValCy = 362;
            speedCardX1 = 312; speedCardX2 = 672; speedCenterX = 492; speedTitleY = 74; speedUnitY = 97;
            digX0 = 356; digY = 114; digW = 80; digH = 104; digT = 15; digPitch = 96;
            statLabelX = 366; statUnitX = 648; statCx = 500;
            statRows[0] = 254; statRows[1] = 286; statRows[2] = 318; statRows[3] = 350;
            timeHhCx = 476; timeMmCx = 524; timeColonCy = 350;
            clockCx = 838; clockCy = 73; clockLineX1 = 672; clockLineY = 96;
            compCx = 838; compCy = 218; compR = 94;
            skinLineY = 338; skinNameCy = 362;
            coordCx = 500; coordCy = 424;
            btnCy = 23; btnW = 38; btnH = 38; btnIcon = 1.44f; gearCx = 36; powerCx = 964;
        } else if (mode == Design.MODE_CAR) {
            topBarCy = 28; leftMargin = 16; rightMargin = 944;
            labelX = 52; satLabCy = 86; satStatusX = 166; satStatusCy = 86; satStatusBase = 93;
            satLineY = 112; satLineX0 = 16; satLineX1 = 332;
            earthX = 69; earthY = 147; earthSize = 196;
            altLabCy = 411; altLineY = 378; altValCx = 166; altValCy = 411;
            speedCardX1 = 332; speedCardX2 = 636; speedCenterX = 484; speedTitleY = 88; speedUnitY = 112;
            digX0 = 357; digY = 122; digW = 74; digH = 108; digT = 16; digPitch = 90;
            statLabelX = 382; statUnitX = 614; statCx = 508;
            statRows[0] = 286; statRows[1] = 320; statRows[2] = 354; statRows[3] = 388;
            timeHhCx = 484; timeMmCx = 532; timeColonCy = 388;
            clockCx = 798; clockCy = 86; clockLineX1 = 636; clockLineY = 112;
            compCx = 798; compCy = 270; compR = 102;
            skinLineY = 404; skinNameCy = 424;
            coordCx = 480; coordCy = 512;
            btnCy = 28; btnW = 42; btnH = 42; btnIcon = 1.52f; gearCx = 40; powerCx = 920;
        } else if (mode == Design.MODE_WIDE) {
            // 1920×720（8:3，1200×450 设计画布 × 1.6）
            topBarCy = 23; leftMargin = 16; rightMargin = 1184;
            labelX = 50; satLabCy = 73; satStatusX = 191; satStatusCy = 73; satStatusBase = 80;
            satLineY = 96; satLineX0 = 16; satLineX1 = 380;
            earthX = 101; earthY = 127; earthSize = 180;
            altLabCy = 362; altLineY = 338; altValCx = 191; altValCy = 362;
            speedCardX1 = 380; speedCardX2 = 820; speedCenterX = 600; speedTitleY = 74; speedUnitY = 97;
            digX0 = 456; digY = 114; digW = 80; digH = 104; digT = 15; digPitch = 104;
            statLabelX = 436; statUnitX = 796; statCx = 600;
            statRows[0] = 254; statRows[1] = 286; statRows[2] = 318; statRows[3] = 350;
            timeHhCx = 576; timeMmCx = 624; timeColonCy = 350;
            clockCx = 1010; clockCy = 73; clockLineX1 = 820; clockLineY = 96;
            compCx = 1010; compCy = 218; compR = 100;
            skinLineY = 338; skinNameCy = 362;
            coordCx = 600; coordCy = 424;
            btnCy = 23; btnW = 38; btnH = 38; btnIcon = 1.44f; gearCx = 38; powerCx = 1162;
        } else if (mode == Design.MODE_MID) {
            // 1024×600（128:75，1024×600 设计画布 × 1.0）
            topBarCy = 28; leftMargin = 16; rightMargin = 1008;
            labelX = 52; satLabCy = 88; satStatusX = 177; satStatusCy = 88; satStatusBase = 95;
            satLineY = 116; satLineX0 = 16; satLineX1 = 342;
            earthX = 67; earthY = 158; earthSize = 220;
            altLabCy = 457; altLineY = 420; altValCx = 177; altValCy = 457;
            speedCardX1 = 352; speedCardX2 = 672; speedCenterX = 512; speedTitleY = 92; speedUnitY = 118;
            digX0 = 376; digY = 136; digW = 80; digH = 146; digT = 16; digPitch = 96;
            statLabelX = 402; statUnitX = 650; statCx = 540;
            statRows[0] = 332; statRows[1] = 374; statRows[2] = 416; statRows[3] = 458;
            timeHhCx = 520; timeMmCx = 560; timeColonCy = 458;
            clockCx = 848; clockCy = 88; clockLineX1 = 672; clockLineY = 116;
            compCx = 848; compCy = 288; compR = 118;
            skinLineY = 442; skinNameCy = 468;
            coordCx = 512; coordCy = 571;
            btnCy = 28; btnW = 42; btnH = 42; btnIcon = 1.52f; gearCx = 40; powerCx = 984;
        } else if (mode == Design.MODE_PHONE_18_9 || mode == Design.MODE_PHONE_19_9
                || mode == Design.MODE_PHONE_19_5_9 || mode == Design.MODE_PHONE_21_9) {
            setupPhoneLayout(dw);
        } else if (Design.isPortraitMode(mode)) {
            setupPortraitLayout(dh);
        } else {
            topBarCy = 28; leftMargin = 12; rightMargin = 797;
            labelX = 51; satLabCy = 81; satStatusX = 192; satStatusCy = 81; satStatusBase = 88;
            satLineY = 112; satLineX0 = 12; satLineX1 = 259;
            earthX = 22; earthY = 130; earthSize = 218;
            altLabCy = 392; altLineY = 366; altValCx = 182; altValCy = 392;
            speedCardX1 = 259; speedCardX2 = 547; speedCenterX = 403; speedTitleY = 80; speedUnitY = 100;
            digX0 = 286; digY = 121; digW = 68; digH = 103; digT = 15; digPitch = 81;
            statLabelX = 308; statUnitX = 522; statCx = 445;
            statRows[0] = 287; statRows[1] = 321; statRows[2] = 355; statRows[3] = 389;
            timeHhCx = 426; timeMmCx = 473; timeColonCy = 389;
            clockCx = 672; clockCy = 82; clockLineX1 = 547; clockLineY = 112;
            compCx = 675; compCy = 240; compR = 104;
            skinLineY = 366; skinNameCy = 392;
            coordCx = 400; coordCy = 453;
            btnCy = 28; btnW = 38; btnH = 38; btnIcon = 1.44f; gearCx = 36; powerCx = 764;
        }
        if (!Design.isPortraitMode(mode)) {
            leftPanelCx = (leftMargin + (speedCardX1 - 14)) / 2f;
            skinCx = compCx;
        }
        skinBtnL = skinCx - 72; skinBtnR = skinCx + 72;
        skinBtnT = skinNameCy - 15; skinBtnB = skinNameCy + 15;
        // 统计模块新版锚点：数值右对齐、单位固定列（竖屏与横屏共用同一排版逻辑）
        if (Design.isPortraitMode(mode)) {
            statValRight = 330; statUnitLeft = 344;
        } else {
            statUnitLeft = statUnitX - 46;
            statValRight = statUnitLeft - 14;
        }
        earthDst.set(earthX, earthY, earthX + earthSize, earthY + earthSize);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(0xFF000000);
        ensureSkin();
        // 全模式先用皮肤边缘采样色渐变铺满整屏：手机圆角安全区留白与车机非 16:9 屏幕留边都能自然融合背景，不露黑边
        bgPaint.setShader(new LinearGradient(0, 0, 0, viewH,
                new int[]{skinBgTop, skinBgMid, skinBgBot},
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, viewW, viewH, bgPaint);
        fc = canvas;
        canvas.save();
        canvas.translate(offX, offY);
        canvas.scale(scale, scale);
        if (GpsState.hudMirror) canvas.scale(-1f, 1f, dw / 2f, dh / 2f);   // HUD 镜像反射模式
        composeMain();
        canvas.restore();
        fc = null;
    }

    // ---------------- 基础绘图辅助 ----------------
    private void rect(float l, float t, float r, float b, int color) {
        fill.setColor(color);
        fc.drawRect(l, t, r, b, fill);
    }
    private void hline(float x0, float x1, float y, float w, int color) {
        // 以 y+0.5 为中线绘制，宽度与左右模块外框一致，避免连接处粗细跳变
        rect(x0, y + 0.5f - w / 2f, x1, y + 0.5f + w / 2f, color);
    }
    private void line(float x1, float y1, float x2, float y2, float w, int color) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); p.setColor(color);
        fc.drawLine(x1, y1, x2, y2, p);
    }
    private void circle(float cx, float cy, float r, float w, int color) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); p.setColor(color);
        fc.drawCircle(cx, cy, r, p);
    }
    private void dot(float cx, float cy, float r, int color) {
        p.setStyle(Paint.Style.FILL); p.setColor(color);
        fc.drawCircle(cx, cy, r, p);
    }
    private void poly(float[] pts, int color) {
        path.reset();
        path.moveTo(pts[0], pts[1]);
        for (int i = 2; i + 1 < pts.length; i += 2) path.lineTo(pts[i], pts[i + 1]);
        path.close();
        polyPaint.setColor(color);
        fc.drawPath(path, polyPaint);
    }

    /** 底栏功能入口圆钮底框：与皮肤名胶囊按钮同语言（柔光 + 半透明填充 + 双层圆环 + 顶部高光弧） */
    private void chamferPath(float cx, float cy, float w, float h, float c) {
        float l = cx - w / 2f, r = cx + w / 2f, t = cy - h / 2f, b = cy + h / 2f;
        path.reset();
        path.moveTo(l, t + c); path.lineTo(l + c, t); path.lineTo(r - c, t); path.lineTo(r, t + c);
        path.lineTo(r, b - c); path.lineTo(r - c, b); path.lineTo(l + c, b); path.lineTo(l, b - c);
        path.close();
    }

    private void chamferStroke(float cx, float cy, float w, float h, float c, float stroke, int color) {
        chamferPath(cx, cy, w, h, c);
        p.setStyle(Paint.Style.STROKE); p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(stroke); p.setColor(color);
        fc.drawPath(path, p);
        p.setStrokeJoin(Paint.Join.MITER);
    }

    private void chamferFill(float cx, float cy, float w, float h, float c, int color) {
        float l = cx - w / 2f, r = cx + w / 2f, t = cy - h / 2f, b = cy + h / 2f;
        poly(new float[]{l, t + c, l + c, t, r - c, t, r, t + c, r, b - c, r - c, b, l + c, b, l, b - c}, color);
    }

    /** 顶栏圆形玻璃功能入口（左设置 / 右退出）：单层细环 + 柔光外晕 + 顶部高光弧，视觉更简洁。 */
    private void drawTopBadge(float cx, float cy, boolean isGear, int accent) {
        // 切角 HUD 徽章：与 WinCE 设置页、Android 设置页统一
        float w = btnW + 6f, h = btnH - 2f;
        float cut = Math.max(6f, Math.min(w, h) * 0.19f);
        float x0 = cx - w / 2f, y0 = cy - h / 2f, x1 = cx + w / 2f, y1 = cy + h / 2f;
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF0A1C2D);
        path.reset(); path.moveTo(x0 + cut, y0); path.lineTo(x1 - cut, y0); path.lineTo(x1, y0 + cut); path.lineTo(x1, y1 - cut);
        path.lineTo(x1 - cut, y1); path.lineTo(x0 + cut, y1); path.lineTo(x0, y1 - cut); path.lineTo(x0, y0 + cut); path.close();
        fc.drawPath(path, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.35f); p.setColor(withAlpha(accent, 215));
        fc.drawPath(path, p);
        float iw = w / 2f - 4f, ih = h / 2f - 4f, ic = Math.max(2f, cut - 2f);
        p.setStrokeWidth(0.9f); p.setColor(withAlpha(accent, 76));
        path.reset(); path.moveTo(cx - iw + ic, cy - ih); path.lineTo(cx + iw - ic, cy - ih); path.lineTo(cx + iw, cy - ih + ic); path.lineTo(cx + iw, cy + ih - ic);
        path.lineTo(cx + iw - ic, cy + ih); path.lineTo(cx - iw + ic, cy + ih); path.lineTo(cx - iw, cy + ih - ic); path.lineTo(cx - iw, cy - ih + ic); path.close();
        fc.drawPath(path, p);
        line(cx - w / 2f + 2f, cy - h / 2f + cut, cx - w / 2f + cut, cy - h / 2f + 1f, 2f, accent);
        if (isGear) drawGearIcon(cx, cy, btnIcon, accent);
        else drawPowerIcon(cx, cy, btnIcon, accent);
    }

    private void drawGearIcon(float cx, float cy, float k, int c) {
        // 中空齿轮：圆环 + 8 个梯形齿，避免旧版中心放射线看起来像太阳/亮度图标
        circle(cx, cy, 4.4f * k, 2.0f * k, c);
        final float[] RR = {4.8f, 7.8f, 7.8f, 4.8f};
        final float[] HW = {1.45f, 1.25f, -1.25f, -1.45f};
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4.0;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            float[] pts = new float[8];
            for (int j = 0; j < 4; j++) {
                float r = RR[j] * k, hw = HW[j] * k;
                pts[j * 2] = cx + r * ca - hw * sa;
                pts[j * 2 + 1] = cy + r * sa + hw * ca;
            }
            poly(pts, c);
        }
    }

    private void drawPowerIcon(float cx, float cy, float k, int c) {
        path.reset();
        for (int i = 0; i <= 40; i++) {
            double deg = 38.0 + (322.0 - 38.0) * i / 40.0;
            double rad = deg * Math.PI / 180.0;
            float x = (float) (cx + 8.0 * k * Math.sin(rad));
            float y = (float) (cy + 2.0 * k - 8.0 * k * Math.cos(rad));
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        float sw = 1.85f * k;
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(sw); p.setColor(c);
        p.setStrokeCap(Paint.Cap.ROUND);
        fc.drawPath(path, p);
        line(cx, cy - 10f * k, cx, cy + 1f * k, sw, c);
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    // ---------------- 新画布静态装饰（图标/标题/统计标签/单位，背景图只含主题面板与纹饰） ----------------
    private void drawSatModuleIcon(float cx, float cy, int c) {
        // 卫星信号图标：圆角卫星主体 + 左右太阳能板（带栅格）+ 顶部天线；加粗到与山峰图标同视觉重量
        float by = cy + 1.0f;
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.0f); p.setColor(c);
        tmpDst.set(cx - 4.75f, by - 4.75f, cx + 4.75f, by + 4.75f);
        fc.drawRoundRect(tmpDst, 1.8f, 1.8f, p);
        line(cx, by - 4.75f, cx, cy - 7.2f, 1.9f, c);
        dot(cx, cy - 8.3f, 1.35f, c);
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            float xa = cx + sgn * 6.6f, xb = cx + sgn * 13.2f;
            float l = Math.min(xa, xb), r = Math.max(xa, xb);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.9f); p.setColor(c);
            tmpDst.set(l, by - 4.2f, r, by + 4.2f);
            fc.drawRoundRect(tmpDst, 1.2f, 1.2f, p);
            float xm = (l + r) / 2f;
            line(xm, by - 3.5f, xm, by + 3.5f, 1.2f, c);
            line(cx + sgn * 4.75f, by, cx + sgn * 6.6f, by, 2.0f, c);
        }
    }

    /** 左栏两行（卫星信号 / 海拔高度）：标签左对齐，海拔单位 m 右缘与“已定位”右缘对齐 */
    private float leftPanelCx() {
        return leftPanelCx;
    }

    private void drawSatRow(boolean fix, int satsView, int satsUsed, int accent, int labcol, int numcol, int numdim) {
        if (mode == Design.MODE_LEGACY) {
            font.drawLeft(fc, F_UNIT, "卫星信号", labelX, satLabCy, labcol);
            if (!GpsState.permissionOk) {
                font.drawCentered(fc, F_STATUS, "定位未授权", satStatusX, satStatusCy, 0xFFFF8260);
            } else if (!GpsState.locationEnabled && !fix) {
                font.drawCentered(fc, F_UNIT, "GPS 未开启", satStatusX, satStatusCy, labcol);
            } else {
                int nsat = fix ? (satsUsed > 0 ? satsUsed : satsView) : (satsView > 0 ? satsView : satsUsed);
                String st = fix ? "已定位" : "搜索中";
                if (nsat > 0) {
                    if (nsat > 99) nsat = 99;
                    String num = Integer.toString(nsat);
                    int gap8 = 9 * 256;
                    int wN8 = font.width8(F_ALT, num), wU8 = font.width8(F_UNIT, st);
                    int x8 = satStatusX * 256 - (wN8 + gap8 + wU8) / 2;
                    int x = x8;
                    for (int k = 0; k < num.length(); k++) {
                        String one = num.substring(k, k + 1);
                        font.drawBase8(fc, F_ALT, one, x, satStatusBase, numcol);
                        x += font.width8(F_ALT, one);
                    }
                    font.drawBase8(fc, F_UNIT, st, x8 + wN8 + gap8, satStatusBase, labcol);
                } else font.drawCentered(fc, F_UNIT, st, satStatusX, satStatusCy, labcol);
            }
            return;
        }
        String st;
        String num = null;
        int statusColor = labcol;
        if (!GpsState.permissionOk) {
            st = "定位未授权"; statusColor = 0xFFFF8260;
        } else if (!GpsState.locationEnabled && !fix) {
            st = "GPS 未开启";
        } else {
            st = fix ? "已定位" : "搜索中";
            int nsat = fix ? (satsUsed > 0 ? satsUsed : satsView) : (satsView > 0 ? satsView : satsUsed);
            if (nsat > 0) {
                if (nsat > 99) nsat = 99;
                num = Integer.toString(nsat);   // 不再补前导零幽灵位，直接显示 9 / 24 等自然数字
            }
        }
        int wLab8 = font.width8(F_UNIT, "卫星信号");
        int gap8 = 9 * 256;
        int wStatus8 = (num != null) ? (font.width8(F_ALT, num) + gap8 + font.width8(F_UNIT, st)) : font.width8(F_UNIT, st);
        int total8 = 28 * 256 + 6 * 256 + wLab8 + 10 * 256 + wStatus8;
        int start8 = Math.round(leftPanelCx() * 256f - total8 / 2f);
        float iconCx = (start8 + 14 * 256) / 256f;
        drawSatModuleIcon(iconCx, satLabCy, accent);
        int labelX8 = start8 + 34 * 256;
        satLabelX8 = labelX8;
        font.drawBase8(fc, F_UNIT, "卫星信号", labelX8, font.centerBaseY(F_UNIT, "卫星信号", satLabCy), labcol);
        int stX8 = labelX8 + wLab8 + 10 * 256;
        satRightX8 = stX8 + wStatus8;
        if (num != null) {
            int wN8 = font.width8(F_ALT, num);
            int x = stX8;
            for (int k = 0; k < num.length(); k++) {
                String one = num.substring(k, k + 1);
                font.drawBase8(fc, F_ALT, one, x, satStatusBase, numcol);
                x += font.width8(F_ALT, one);
            }
            font.drawBase8(fc, F_UNIT, st, stX8 + wN8 + gap8, satStatusBase, labcol);
        } else {
            font.drawBase8(fc, F_UNIT, st, stX8, font.centerBaseY(F_UNIT, st, satLabCy), statusColor);
        }
    }

    private void drawAltRow(boolean fix, double alt, int accent, int labcol, int numcol, int numdim) {
        String snum, sunit = "m";
        if (fix) {
            int a = (int) (alt + (alt >= 0 ? 0.5 : -0.5));
            snum = Integer.toString(a);   // 自然数字，无前导幽灵零
        } else {
            snum = "--";
        }
        int wNum8 = font.width8(F_ALT, snum);
        int wUnit8 = font.width8(F_UNIT, sunit);
        int gap8 = 9 * 256;
        int base = font.centerBaseY(F_ALT, snum, altValCy);
        if (mode == Design.MODE_LEGACY) {
            font.drawLeft(fc, F_UNIT, "海拔高度", labelX, altLabCy, labcol);
            int wAll8 = wNum8 + gap8 + wUnit8;
            int x8 = altValCx * 256 - wAll8 / 2;
            for (int k = 0; k < snum.length(); k++) {
                String one = snum.substring(k, k + 1);
                font.drawBase8(fc, F_ALT, one, x8, base, numcol);
                x8 += font.width8(F_ALT, one);
            }
            font.drawBase8(fc, F_UNIT, sunit, x8 + gap8, base, labcol);
            return;
        }
        int wLab8 = font.width8(F_UNIT, "海拔高度");
        int labelX8;
        if (satLabelX8 != 0) {
            labelX8 = satLabelX8;   // 与“卫星信号”左缘对齐
        } else {
            int total8 = 24 * 256 + 6 * 256 + wLab8 + 10 * 256 + wNum8 + gap8 + wUnit8;
            int start8 = Math.round(leftPanelCx() * 256f - total8 / 2f);
            labelX8 = start8 + 30 * 256;
        }
        float iconCx = (labelX8 - 19 * 256) / 256f;
        drawMountainIcon(iconCx, altLabCy, accent);
        font.drawBase8(fc, F_UNIT, "海拔高度", labelX8, font.centerBaseY(F_UNIT, "海拔高度", altLabCy), labcol);
        int valX8 = labelX8 + wLab8 + 10 * 256;
        // m 右缘与“已定位”右缘对齐；数值在 m 左侧固定间距处右对齐（与统计模块数值/单位列规范一致）
        int mX8 = (satRightX8 != 0) ? (satRightX8 - wUnit8) : (valX8 + wNum8 + gap8);
        int valueX8 = mX8 - gap8 - wNum8;
        if (valueX8 < valX8) {
            // 极端长数值（如 9999）先允许数值/单位间距压缩到 7 再右移单位，尽量保持 m 右缘对齐
            valueX8 = valX8;
            int minGap8 = 7 * 256;
            if (mX8 < valueX8 + wNum8 + minGap8) mX8 = valueX8 + wNum8 + minGap8;
        }
        int xa = valueX8;
        for (int k = 0; k < snum.length(); k++) {
            String one = snum.substring(k, k + 1);
            font.drawBase8(fc, F_ALT, one, xa, base, numcol);
            xa += font.width8(F_ALT, one);
        }
        font.drawBase8(fc, F_UNIT, sunit, mX8, base, labcol);
    }
    private void drawMountainIcon(float cx, float cy, int c) {
        line(cx - 11, cy + 7, cx - 2, cy - 7, 2, c);
        line(cx - 2, cy - 7, cx + 4, cy + 2, 2, c);
        line(cx + 4, cy + 2, cx + 8, cy - 3, 2, c);
        line(cx + 8, cy - 3, cx + 13, cy + 7, 2, c);
        line(cx - 11, cy + 7, cx + 13, cy + 7, 2, c);
    }
    private void drawStatIcon(int kind, float cx, float cy, int c) {
        if (kind == 0) { // 最高时速：小表盘
            path.reset();
            for (int i = 0; i <= 16; i++) {
                double deg = (150 + 240.0 * i / 16.0) * Math.PI / 180.0;
                float x = (float) (cx + 8 * Math.cos(deg)), y = (float) (cy + 1 + 8 * Math.sin(deg));
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.8f); p.setColor(c);
            fc.drawPath(path, p);
            line(cx, cy + 1, cx + 4, cy - 5, 1.8f, c);
            dot(cx, cy + 1, 1.5f, c);
        } else if (kind == 1) { // 平均时速：时钟
            circle(cx, cy, 8, 1.8f, c);
            line(cx, cy, cx, cy - 5, 1.8f, c);
            line(cx, cy, cx + 4, cy + 2, 1.8f, c);
        } else if (kind == 2) { // 累计里程：道路/山峰
            line(cx - 8, cy + 6, cx, cy - 7, 1.8f, c);
            line(cx, cy - 7, cx + 8, cy + 6, 1.8f, c);
            line(cx - 2.5f, cy + 6, cx, cy + 2, 1.8f, c);
            line(cx + 2.5f, cy + 6, cx, cy + 2, 1.8f, c);
        } else { // 行驶时间：播放/行进
            circle(cx, cy, 8, 1.8f, c);
            path.reset();
            path.moveTo(cx - 2.5f, cy - 4); path.lineTo(cx + 4, cy); path.lineTo(cx - 2.5f, cy + 4); path.close();
            polyPaint.setColor(c); fc.drawPath(path, polyPaint);
        }
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private static int blendColor(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** 右下皮肤名胶囊底框：柔光 + 半透明主题填充 + 双层描边 + 左右切换箭头 */
    private void drawSkinButton(int accent) {
        float l = skinBtnL, t = skinBtnT, r = skinBtnR, b = skinBtnB, rad = 10f;
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND);
        // 外圈柔光
        p.setStrokeWidth(4.5f); p.setColor(withAlpha(accent, 26));
        fc.drawRoundRect(l, t, r, b, rad, rad, p);
        // 半透明主题填充
        fill.setStyle(Paint.Style.FILL); fill.setColor(withAlpha(accent, 34));
        fc.drawRoundRect(l, t, r, b, rad, rad, fill);
        // 主边框
        p.setStrokeWidth(1.2f); p.setColor(withAlpha(accent, 205));
        fc.drawRoundRect(l, t, r, b, rad, rad, p);
        // 内描边
        p.setStrokeWidth(0.8f); p.setColor(withAlpha(accent, 62));
        fc.drawRoundRect(l + 3.5f, t + 3.5f, r - 3.5f, b - 3.5f, rad - 3f, rad - 3f, p);
        // 顶部高光细线
        p.setStrokeWidth(0.8f); p.setColor(withAlpha(accent, 92));
        fc.drawLine(l + 22f, t + 1.8f, r - 22f, t + 1.8f, p);
        // 左右切换箭头
        float cy = skinNameCy;
        p.setStrokeWidth(1.45f); p.setColor(withAlpha(accent, 225));
        fc.drawLine(l + 18f, cy - 4f, l + 14f, cy, p);
        fc.drawLine(l + 14f, cy, l + 18f, cy + 4f, p);
        fc.drawLine(r - 18f, cy - 4f, r - 14f, cy, p);
        fc.drawLine(r - 14f, cy, r - 18f, cy + 4f, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        font.drawCentered(fc, F_SKIN, SKIN_NAMES[(skin >= 1 && skin <= SKINS) ? skin - 1 : 0], skinCx, skinNameCy, accent);
    }

    private void drawStaticDecor(int accent, int labcol, int frame, int text) {
        // 中栏 SPEED / KM/H
        font.drawCentered(fc, F_LETTER_EN, "S P E E D", speedCenterX, speedTitleY, accent);
        font.drawCentered(fc, F_UNIT, GpsState.speedUnitLabel(), speedCenterX, speedUnitY, accent);
        // 统计 4 行标签 / 图标 / 单位（单位在固定列左对齐；数值右对齐，见 composeMain）
        String[] labels = {"最高时速", "平均时速", "本次里程", "行驶时间"};
        String[] units = {GpsState.speedUnitLabel(), GpsState.speedUnitLabel(), GpsState.distUnitLabel(), "时:分"};
        for (int i = 0; i < 4; i++) {
            drawStatIcon(i, statLabelX - 20, statRows[i], accent);
            font.drawLeft(fc, F_SKIN, labels[i], statLabelX, statRows[i], accent);
            font.drawLeft(fc, i == 3 ? F_UNIT : F_LETTER_EN, units[i], statUnitLeft, statRows[i], accent);
        }
    }

    // ---------------- 七段数码 ----------------
    private static final int[] SEG_MAP = {0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F};
    private void segH(float xL, float xR, float yC, float t, float g, int c) {
        float h = t / 2;
        poly(new float[]{xL, yC, xL + h, yC - h, xR - h, yC - h, xR, yC, xR - h, yC + h, xL + h, yC + h}, c);
    }
    private void segV(float xC, float yT, float yB, float t, int c) {
        float h = t / 2;
        poly(new float[]{xC, yT, xC + h, yT + h, xC + h, yB - h, xC, yB, xC - h, yB - h, xC - h, yT + h}, c);
    }
    private void drawDigit(float x, float y, float w, float h, float t, int digit, int c) {
        int m = SEG_MAP[digit % 10];
        float g = 3;
        float xL = x + t / 2 + g;
        float xR = x + w - t / 2 - g;
        if ((m & 0x01) != 0) segH(xL, xR, y + t / 2, t, g, c);
        if ((m & 0x40) != 0) segH(xL, xR, y + h / 2, t, g, c);
        if ((m & 0x08) != 0) segH(xL, xR, y + h - t / 2, t, g, c);
        if ((m & 0x20) != 0) segV(x + t / 2, y + t / 2 + g, y + h / 2 - g, t, c);
        if ((m & 0x02) != 0) segV(x + w - t / 2, y + t / 2 + g, y + h / 2 - g, t, c);
        if ((m & 0x10) != 0) segV(x + t / 2, y + h / 2 + g, y + h - t / 2 - g, t, c);
        if ((m & 0x04) != 0) segV(x + w - t / 2, y + h / 2 + g, y + h - t / 2 - g, t, c);
    }
    private void drawSpeedDigits(int speed, int c, int cdim) {
        int v = speed;
        if (v < 0) v = 0;
        if (v > 999) v = 999;
        drawDigit(digX0, digY, digW, digH, digT, v / 100, (v < 100) ? cdim : c);
        drawDigit(digX0 + digPitch, digY, digW, digH, digT, (v / 10) % 10, (v < 10) ? cdim : c);
        drawDigit(digX0 + digPitch * 2, digY, digW, digH, digT, v % 10, c);
    }

    /** 十二时辰：23:00-00:59 子时，01:00-02:59 丑时 … 每两小时一辰 */
    private static final String[] SHICHEN = {"子时","丑时","寅时","卯时","辰时","巳时","午时","未时","申时","酉时","戌时","亥时"};
    static String shichenName(int hour) {
        if (hour < 0) hour = 0;
        return SHICHEN[((hour + 1) / 2) % 12];
    }

    // ---------------- 顶栏日期 / 罗盘 ----------------
    private static final String[] WD = {"星期日","星期一","星期二","星期三","星期四","星期五","星期六"};
    private static final String[] WD_EN = {"Sun","Mon","Tue","Wed","Thu","Fri","Sat"};
    private static final String[] MON_EN = {"", "Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec"};
    private static final String[][] SIGN_EN = {
            {"白羊座","Aries"},{"金牛座","Taurus"},{"双子座","Gemini"},{"巨蟹座","Cancer"},{"狮子座","Leo"},{"处女座","Virgo"},
            {"天秤座","Libra"},{"天蝎座","Scorpio"},{"射手座","Sagittarius"},{"摩羯座","Capricorn"},{"水瓶座","Aquarius"},{"双鱼座","Pisces"}
    };
    private static final String[][] TERM_EN = {
            {"小寒","Minor Cold"},{"大寒","Major Cold"},{"立春","Start of Spring"},{"雨水","Rain Water"},{"惊蛰","Awakening"},{"春分","Spring Equinox"},
            {"清明","Clear and Bright"},{"谷雨","Grain Rain"},{"立夏","Start of Summer"},{"小满","Grain Full"},{"芒种","Grain in Ear"},{"夏至","Summer Solstice"},
            {"小暑","Minor Heat"},{"大暑","Major Heat"},{"立秋","Start of Autumn"},{"处暑","End of Heat"},{"白露","White Dew"},{"秋分","Autumn Equinox"},
            {"寒露","Cold Dew"},{"霜降","Frost Descent"},{"立冬","Start of Winter"},{"小雪","Minor Snow"},{"大雪","Major Snow"},{"冬至","Winter Solstice"}
    };
    private static String enDic(String zh, String[][] dict) {
        for (String[] d : dict) if (d[0].equals(zh)) return d[1];
        return zh;
    }

    private void drawTopBar(int[] st, int topCol) {
        if (GpsState.language == 1) {
            String l1 = WD_EN[st[3] % 7] + ", " + MON_EN[Math.max(1, Math.min(12, st[1]))] + " " + st[2] + ", " + st[0];
            String term = Astro.solarTermName(st[0], st[1], st[2]);
            String sign = Astro.constellation(st[1], st[2]);
            String signEn = enDic(sign, SIGN_EN);
            String termEn = enDic(term, TERM_EN);
            if (Design.isPortraitMode(mode)) {
                String l2 = signEn + (termEn.equals(term) ? "" : " · " + termEn);
                font.drawCentered(fc, F_TOP, l1, dw / 2, topBarCy, topCol);
                font.drawCentered(fc, F_UNIT, l2, dw / 2, topBar2Cy, topCol);
            } else {
                String buf = l1 + " · " + signEn + (termEn.equals(term) ? "" : " · " + termEn);
                font.drawCentered(fc, F_TOP, buf, dw / 2, topBarCy, topCol);
            }
            return;
        }
        String lunar = Astro.formatLunar(st[0], st[1], st[2]);
        String term = Astro.solarTermName(st[0], st[1], st[2]);
        String sign = Astro.constellation(st[1], st[2]);
        if (Design.isPortraitMode(mode)) {
            // 竖屏分两行：为顶部前摄挖孔预留安全区，避免长日期串被裁切
            String l1 = st[0] + "年" + st[1] + "月" + st[2] + "日 " + WD[st[3] % 7];
            String l2 = "农历" + lunar + " " + term + " · " + sign;
            font.drawCentered(fc, F_TOP, l1, dw / 2, topBarCy, topCol);
            font.drawCentered(fc, F_UNIT, l2, dw / 2, topBar2Cy, topCol);
            return;
        }
        String buf = st[0] + "年" + st[1] + "月" + st[2] + "日 " + WD[st[3] % 7] + " · 农历" + lunar + " "
                + term + " · " + sign;
        font.drawCentered(fc, F_TOP, buf, dw / 2, topBarCy, topCol);   // 顶栏日期：按主题调校的柔和高对比色
    }

    private void drawCompass(double course, boolean fix) {
        int cx = compCx, cy = compCy, R = compR;
        float k = R / 104f;
        double crs = fix ? course : 0.0;
        final String[] LBL_CN = {"北", "东", "南", "西"};
        final String[] LBL_CN8 = {"东北", "东南", "西南", "西北"};
        final String[] LBL_EN = {"NE", "SE", "SW", "NW"};
        while (crs < 0) crs += 360.0;
        while (crs >= 360.0) crs -= 360.0;
        float[] sp = new float[32];
        for (int i = 0; i < 16; i++) {
            double a = i * 22.5 - crs;
            double r = ((i & 1) != 0 ? 24.0 : 74.0) * k;
            double rad = a * Math.PI / 180.0;
            sp[i * 2] = (float) (cx + r * Math.sin(rad));
            sp[i * 2 + 1] = (float) (cy - r * Math.cos(rad));
        }
        poly(sp, cStar);
        circle(cx, cy, R, 1, cRing);
        circle(cx, cy, R - 1, 1, cRing);
        circle(cx, cy, R - 7 * k, 1, cRingIn);
        for (int i = 0; i < 24; i++) {
            double a = i * 15.0 - crs;
            double rad = a * Math.PI / 180.0;
            int r1 = (int) ((i % 3 == 0) ? (R - 11 * k) : (R - 6 * k));
            int r2 = R - 2;
            int x1 = cx + (int) (r1 * Math.sin(rad) + 0.5);
            int y1 = cy - (int) (r1 * Math.cos(rad) + 0.5);
            int x2 = cx + (int) (r2 * Math.sin(rad) + 0.5);
            int y2 = cy - (int) (r2 * Math.cos(rad) + 0.5);
            line(x1, y1, x2, y2, 1, cTick);
        }
        for (int i = 0; i < 8; i++) {
            double a = i * 45.0 - crs;
            double rad = a * Math.PI / 180.0;
            int r = (int) (((i & 1) == 0) ? 92 * k : 106 * k);
            int x = cx + (int) (r * Math.sin(rad) + (Math.sin(rad) >= 0 ? 0.5 : -0.5));
            int y = cy - (int) (r * Math.cos(rad) + (Math.cos(rad) >= 0 ? 0.5 : -0.5));
            if ((i & 1) == 0) {
                int kk = i / 2;
                int col = (kk == 0) ? cYel : cCn;
                font.drawCentered(fc, F_LETTER_CN, LBL_CN[kk], x, y, col);
            } else {
                int kk = i / 2;
                if (GpsState.language == 1) font.drawCentered(fc, F_LETTER_EN, LBL_EN[kk], x, y, cEn);
                else font.drawCentered(fc, F_UNIT, LBL_CN8[kk], x, y, cEn);
            }
        }
        // 细长双色航向指针：柔光箭头 + 细尾针 + 中轴高光，贴合内环且不压中心航向字
        int arrowCol = fix ? C_RED : cEn;
        if (fix) {
            poly(new float[]{cx, cy - 79 * k, cx - 8.5f * k, cy - 57 * k, cx, cy - 63 * k, cx + 8.5f * k, cy - 57 * k},
                    withAlpha(arrowCol, 52));
        }
        line(cx, cy - 64 * k, cx, cy - 41 * k, 2.0f * k, withAlpha(arrowCol, fix ? 205 : 150));
        poly(new float[]{cx, cy - 76 * k, cx - 6.5f * k, cy - 59 * k, cx, cy - 65 * k, cx + 6.5f * k, cy - 59 * k}, arrowCol);
        line(cx, cy - 72 * k, cx, cy - 63 * k, 1.2f * k, withAlpha(0xFFFFFFFF, fix ? 175 : 95));
        if (fix) {
            int dirIdx = ((int) ((crs + 11.25) / 22.5)) & 15;
            // 竖屏大罗盘中心文字放大一档（F_BIG），小罗盘/横屏沿用 F_TOP 避免挤压方向标
            int fDir = (Design.isPortraitMode(mode) && R >= 118) ? F_BIG : F_TOP;
            font.drawCentered(fc, fDir, DIR16[dirIdx], cx, cy - 6, cAccent);
        } else {
            // 无定位时不伪造“正北”航向，中心显示待定
            int fDir = (Design.isPortraitMode(mode) && R >= 118) ? F_BIG : F_TOP;
            font.drawCentered(fc, fDir, "--", cx, cy - 6, cEn);
        }
    }

    // ---------------- 主界面合成 ----------------
    private void composeMain() {
        int sk = (skin >= 1 && skin <= SKINS) ? skin - 1 : 0;
        int accent = SKIN_ACCENT[sk], labcol = SKIN_LABEL_COL[sk], framecol = SKIN_FRAME_COL[sk];
        int numcol = SKIN_SPEED_COL[sk], numdim = SKIN_SPEED_DIM[sk];
        applySkinColors();
        // 响应式模式的横向分隔线已烘焙在圆角面板底图内并严格内缩；仅旧版 5:3 皮肤由这里绘制
        int sepCol = withAlpha(blendColor(framecol, accent, 0.20f), sk >= 8 ? 155 : 170);
        boolean fix = GpsState.fix;
        int satsView = GpsState.satsView, satsUsed = GpsState.satsUsed;
        double lat = GpsState.lat, lon = GpsState.lon, alt = GpsState.alt, course = GpsState.course;
        double speedDisp = GpsState.speedDisp, maxSpeed = GpsState.maxSpeed, tripM = GpsState.tripM, movingS = GpsState.movingS;

        if (skinBmp != null) {
            int bw0 = skinBmp.getWidth(), bh0 = skinBmp.getHeight();
            float screenAr = (float) dw / dh, bmpAr = (float) bw0 / bh0;
            if (mode == Design.MODE_LEGACY || Math.abs(screenAr - bmpAr) < 0.002f) {
                fc.drawBitmap(skinBmp, null, viewDst, bmpPaint);
            } else {
                // 兜底按当前画布比例居中裁切铺满（正常均加载对应精确比例套图）
                float cr = Math.max((float) dw / bw0, (float) dh / bh0);
                int sw = Math.min(bw0, Math.round(dw / cr)), sh = Math.min(bh0, Math.round(dh / cr));
                int sl = (bw0 - sw) / 2, st = (bh0 - sh) / 2;
                tmpSrc.set(sl, st, sl + sw, st + sh);
                tmpDst.set(0, 0, dw, dh);
                fc.drawBitmap(skinBmp, tmpSrc, tmpDst, bmpPaint);
            }
        }
        if (earthBmp != null && !Design.isPortraitMode(mode)) fc.drawBitmap(earthBmp, null, earthDst, bmpPaint);

        if (mode != Design.MODE_LEGACY) drawStaticDecor(accent, labcol, framecol, cText);

        drawTopBar(GpsState.displayTime(), SKIN_TOPBAR_COL[sk]);

        // 旧版 5:3 皮肤保留运行时横线；响应式模式分隔线已内缩烘焙在底图中
        if (mode == Design.MODE_LEGACY) {
            hline(satLineX0, satLineX1, satLineY, 1.0f, sepCol);
            hline(satLineX0, satLineX1, altLineY, 1.0f, sepCol);
        }
        drawSatRow(fix, satsView, satsUsed, accent, labcol, numcol, numdim);

        // 速度大字：超速时数字变红并配合提示音/振动
        int speed = fix ? (int) (GpsState.convSpeed(speedDisp) + 0.5) : 0;
        int speedCol = GpsState.overSpeed ? 0xFFFF4A4A : numcol;
        int speedDimCol = GpsState.overSpeed ? 0xFF3A1518 : numdim;
        drawSpeedDigits(speed, speedCol, speedDimCol);
        if (GpsState.overSpeed) {
            font.drawCentered(fc, F_UNIT, "超速 " + Math.round(GpsState.convSpeed(GpsState.speedLimitKmh)), speedCenterX,
                    Math.max(52, speedTitleY - 18), 0xFFFF5A5A);
        }

        // 统计数值：自然数字（无幽灵前导零），数值右对齐、单位固定列（全平台统一）；柔和冷白降低一档层级
        int statCol = SKIN_STAT_COL[sk];
        String maxStr = (fix || maxSpeed > 0.5)
                ? Integer.toString(Math.min(999, Math.max(0, (int) (GpsState.convSpeed(maxSpeed) + 0.5)))) : "--";
        font.drawRight(fc, F_VALUE, maxStr, statValRight, statRows[0], statCol);

        String avgStr = "--";
        if (movingS >= 3.0 && tripM > 5.0) {
            double avg = GpsState.convSpeed((tripM / 1000.0) / (movingS / 3600.0));
            int av = (int) (avg + 0.5);
            if (av < 0) av = 0;
            if (av > 999) av = 999;
            avgStr = Integer.toString(av);
        }
        font.drawRight(fc, F_VALUE, avgStr, statValRight, statRows[1], statCol);

        int tripKm = (int) GpsState.convDistKm(tripM / 1000.0);
        if (tripKm < 0) tripKm = 0;
        if (tripKm > 9999) tripKm = 9999;
        font.drawRight(fc, F_VALUE, Integer.toString(tripKm), statValRight, statRows[2], statCol);

        {
            int sec = (int) movingS;
            int hh = sec / 3600, mm = (sec % 3600) / 60;
            if (hh < 0) hh = 0;
            if (mm < 0) mm = 0;
            if (hh > 99) hh = 99;
            if (mm > 99) mm = 99;
            font.drawRight(fc, F_VALUE, String.format(Locale.US, "%02d:%02d", hh, mm),
                    statValRight, statRows[3], statCol);
        }

        // 海拔：4 位固定幽灵位（标签左对齐，m 右缘对齐已定位）
        drawAltRow(fix, alt, accent, labcol, numcol, numdim);

        // 时钟 + 十二时辰
        int[] tm = GpsState.displayTime();
        if (mode == Design.MODE_LEGACY) hline(clockLineX1, rightMargin, clockLineY, 1.0f, sepCol);
        {
            String tbuf = String.format(Locale.US, "%02d:%02d:%02d", tm[4], tm[5], tm[6]);
            String shichen = GpsState.language == 1 ? (tm[4] < 12 ? "AM" : "PM") : shichenName(tm[4]);
            int gap8 = 10 * 256;
            int wC8 = font.width8(F_CLOCK, tbuf), wS8 = font.width8(F_SKIN, shichen);
            int xc8 = clockCx * 256 - (wC8 + gap8 + wS8) / 2;
            int baseC = font.centerBaseY(F_CLOCK, tbuf, clockCy);
            int baseS = font.centerBaseY(F_SKIN, shichen, clockCy);
            int xc = xc8;
            boolean leadZero = tbuf.charAt(0) == '0';
            for (int k = 0; k < tbuf.length(); k++) {
                String one = tbuf.substring(k, k + 1);
                int col = (k == 0 && leadZero) ? numdim : numcol;
                font.drawBase8(fc, F_CLOCK, one, xc, baseC, col);
                xc += font.width8(F_CLOCK, one);
            }
            font.drawBase8(fc, F_SKIN, shichen, xc8 + wC8 + gap8, baseS, labcol);
        }

        // 罗盘
        drawCompass(course, fix);

        // 皮肤名（精美底框按钮，点击换肤）
        if (mode == Design.MODE_LEGACY) hline(clockLineX1, rightMargin, skinLineY, 1.0f, sepCol);
        drawSkinButton(accent);

        // 底部经纬度：纬度/经度分段居中，中间用低亮细竖线分隔，比纯空格更易扫读
        String latStr, lonStr;
        if (fix) {
            long latU = (long) (Math.abs(lat) * 1000000.0 + 0.5);
            long lonU = (long) (Math.abs(lon) * 1000000.0 + 0.5);
            latStr = String.format(Locale.US, "%s %d.%06d°", lat < 0 ? "南纬" : "北纬", latU / 1000000, latU % 1000000);
            lonStr = String.format(Locale.US, "%s %d.%06d°", lon < 0 ? "西经" : "东经", lonU / 1000000, lonU % 1000000);
        } else {
            latStr = "北纬 --°"; lonStr = "东经 --°";
        }
        int coordFont = Design.isPortraitMode(mode) ? F_SKIN : F_TOP;
        float coordGap = 28f;
        float wLat = font.width8(coordFont, latStr) / 256f;
        float wLon = font.width8(coordFont, lonStr) / 256f;
        float coordX0 = coordCx - (wLat + wLon + coordGap) / 2f;
        int coordColor = SKIN_TOPBAR_COL[sk];
        font.drawCentered(fc, coordFont, latStr, Math.round(coordX0 + wLat / 2f), coordCy, coordColor);
        font.drawCentered(fc, coordFont, lonStr, Math.round(coordX0 + wLat + coordGap + wLon / 2f), coordCy, coordColor);
        line(coordCx, coordCy - 6.5f, coordCx, coordCy + 6.5f, 1.0f, withAlpha(accent, 95));

        // 顶栏功能入口：左右切角 HUD 徽章（设置 / 退出），底栏条取消
        drawTopBadge(gearCx, btnCy, true, accent);
        drawTopBadge(powerCx, btnCy, false, accent);
    }

    // ---------------- 触摸 ----------------
    private float toDesignX(float x) {
        float dx = (x - offX) / scale;
        return GpsState.hudMirror ? dw - dx : dx;
    }
    private float toDesignY(float y) { return (y - offY) / scale; }
    private static boolean inRect(float x, float y, float l, float t, float r, float b) {
        return x >= l && x < r && y >= t && y < b;
    }

    private boolean hitGear(float x, float y) {
        return Math.abs(x - gearCx) <= btnW * 0.5f + 4f && Math.abs(y - btnCy) <= btnH * 0.5f + 4f;
    }
    private boolean hitPower(float x, float y) {
        return Math.abs(x - powerCx) <= btnW * 0.5f + 4f && Math.abs(y - btnCy) <= btnH * 0.5f + 4f;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            downT = e.getEventTime();
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            if (Math.abs(e.getX() - downX) > 30 * scale || Math.abs(e.getY() - downY) > 30 * scale) return true;
            float x = toDesignX(e.getX()), y = toDesignY(e.getY());
            if (hitGear(x, y)) {
                if (listener != null) listener.onOpenSettings();
            } else if (hitPower(x, y)) {
                if (listener != null) listener.onExit();
            } else if (inRect(x, y, skinBtnL - 4, skinBtnT - 4, skinBtnR + 4, skinBtnB + 4)) {
                nextSkin();
            } else if (inRect(x, y, digX0 - 8, digY - 12, digX0 + 2 * digPitch + digW + 8, digY + digH + 12)) {
                // 长按 1.2 秒才清零统计，避免行车中误触
                if (e.getEventTime() - downT >= 1200) {
                    GpsState.resetTrip();
                    stateSigInit = false;
                    invalidate();
                }
            }
            return true;
        }
        return super.onTouchEvent(e);
    }
}