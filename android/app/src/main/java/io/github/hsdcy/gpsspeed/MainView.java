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
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.SoundPool;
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
    static final int[] SKIN_ACCENT = {0xFF00C8DB,0xFF00CBB5,0xFFFF4848,0xFFE09438,0xFF58B85C,0xFFD880FF,0xFF90A6C6,0xFFEC6490,0xFF0067BA,0xFFA9500F};
    static final int[] SKIN_ACCENT_DIM = {0xFF00282C,0xFF002924,0xFF330E0E,0xFF2D1E0B,0xFF122512,0xFF2B1A33,0xFF1D2128,0xFF2F141D,0xFFA5CBEB,0xFFE8C7A6};
    // 主时速及其他数字读数固定高对比中性色：暗色主题近白、日间主题深墨；幽灵位同色系低亮中性灰
    static final int[] SKIN_SPEED_COL = {0xFFF2F7FF,0xFFF2F7FF,0xFFF2F7FF,0xFFF2F7FF,0xFFF2F7FF,0xFFF2F7FF,0xFFF2F7FF,0xFFF2F7FF,0xFF101C28,0xFF101C28};
    static final int[] SKIN_SPEED_DIM = {0xFF222C39,0xFF222C39,0xFF222C39,0xFF222C39,0xFF222C39,0xFF222C39,0xFF222C39,0xFF222C39,0xFFCED5DD,0xFFCED5DD};
    // 统计数值：比主车速低一档的柔和冷白/墨蓝，避免与主速白字争抢视觉焦点
    static final int[] SKIN_STAT_COL = {0xFFD4E0EF,0xFFD4E0EF,0xFFD4E0EF,0xFFD4E0EF,0xFFD4E0EF,0xFFD4E0EF,0xFFD4E0EF,0xFFD4E0EF,0xFF30455C,0xFF30455C};
    // 顶栏日期：按主题单独调校的高可读柔和色调（夜间取浅色化强调色，日间取深墨强调色）
    static final int[] SKIN_TOPBAR_COL = {0xFF7EE0F0,0xFF7EE6D4,0xFFFF9EA4,0xFFF7CD92,0xFF9EE0A4,0xFFE7B4FF,0xFFC8D6EA,0xFFFFB0C6,0xFF164E7C,0xFF7A4214};
    static final int[] SKIN_LABEL_COL = {0xFF6A94BD,0xFF71B1A1,0xFFDA6B70,0xFFB18D72,0xFF58A56A,0xFFBF77D6,0xFF8A9AB0,0xFFD27996,0xFF345882,0xFF804016};
    static final int[] SKIN_FRAME_COL = {0xFF4C759E,0xFF409E8F,0xFFC11B20,0xFF845B3D,0xFF3A874C,0xFFAA69BF,0xFF68788F,0xFFAA4868,0xFF3C628E,0xFF8A481A};
    static final int[] SKIN_TEXT_COL = {0xFFEEF3F9,0xFFEEF3F9,0xFFEEF3F9,0xFFEEF3F9,0xFFEEF3F9,0xFFEEF3F9,0xFFEEF3F9,0xFFF5E9EE,0xFF102844,0xFF342414};
    /** 统计行前导零「幽灵位」极暗色：主文字色与统计面板底色约 1:9 混合 */
    static final int[] SKIN_TEXT_DIM = {0xFF202632,0xFF1D292E,0xFF2D191A,0xFF27221F,0xFF1B251F,0xFF2A1E35,0xFF202739,0xFF242434,0xFFCCDBE4,0xFFE2DAC4};
    static final int[] SKIN_EN_COL = {0xFFB6BECA,0xFFB6BECA,0xFFB6BECA,0xFFB6BECA,0xFFB6BECA,0xFFB6BECA,0xFFB0BACA,0xFFCEB0BC,0xFF4A6280,0xFF6E563A};
    static final int[] SKIN_CN_COL = {0xFFCAD0DA,0xFFCAD0DA,0xFFCAD0DA,0xFFCAD0DA,0xFFCAD0DA,0xFFCAD0DA,0xFFC4CCDA,0xFFE0BECA,0xFF344C68,0xFF4A3620};
    static final int[] SKIN_YEL_COL = {0xFFF8D61E,0xFFF8D61E,0xFFF8D61E,0xFFF8D61E,0xFFF8D61E,0xFFF8D61E,0xFFECCE78,0xFFFABE54,0xFFAA6E00,0xFFD32F2F};
    static final int[] SKIN_STAR_COL = {0xFF161B26,0xFF161B26,0xFF161B26,0xFF161B26,0xFF161B26,0xFF161B26,0xFF1E222C,0xFF221820,0xFFCCDAEC,0xFFE8DCC6};
    static final int[] SKIN_RING_COL = {0xFF707682,0xFF707682,0xFF707682,0xFF707682,0xFF707682,0xFF707682,0xFF747A88,0xFF7E6E78,0xFF62748A,0xFF806C52};
    static final int[] SKIN_RINGIN_COL = {0xFF464E5C,0xFF464E5C,0xFF464E5C,0xFF464E5C,0xFF464E5C,0xFF464E5C,0xFF4A505E,0xFF54444E,0xFF9EAEC2,0xFFB6A68E};
    static final int[] SKIN_TICK_COL = {0xFF969DAA,0xFF969DAA,0xFF969DAA,0xFF969DAA,0xFF969DAA,0xFF969DAA,0xFF969CAA,0xFFA0909C,0xFF74869C,0xFF847058};
    static final String[] SKIN_NAMES = {"星夜蓝","极光青","霓虹红","琥珀橙","萤火绿","暮光紫","月光银","玫瑰粉","晴空蓝","暖阳白"};
    static final String[] DIR16 = {"正北","北偏东","东北","东偏北","正东","东偏南","东南","南偏东","正南","南偏西","西南","西偏南","正西","西偏北","西北","北偏西"};
    static final int C_RED = 0xFFE82C34;
    static final int SKINS = 10;
    // 8 套启用皮肤（保留原文件编号 1,3,4,5,6,7,9,10；精简旧 2 极光青 / 旧 8 玫瑰粉）
    static final int[] ACTIVE_SKINS = {1, 3, 4, 5, 6, 7, 9, 10};
    static int normalizeSkinId(int id) {
        if (id == 2) return 1;   // 旧极光青 → 星夜蓝
        if (id == 8) return 3;   // 旧玫瑰粉 → 霓虹红
        for (int a : ACTIVE_SKINS) if (a == id) return id;
        return 1;
    }

    // 抗锯齿字体 id（对应 font.dat）
    static final int F_TOP = 0, F_BIG = 1, F_LETTER_CN = 2, F_SKIN = 3, F_UNIT = 4, F_CLOCK = 5, F_VALUE = 6, F_ALT = 7, F_LETTER_EN = 8, F_STATUS = 9;

    // ---- 响应式画布与布局参数 ----
    private int mode = Design.MODE_LEGACY, dw = 800, dh = 480;
    private int viewW = 0, viewH = 0;
    private int topBarCy, leftMargin, rightMargin;
    private int satLabCy, satStatusCy, satStatusBase, satLineY, satLineX0, satLineX1;
    private int earthX, earthY, earthSize = 218;
    private int altLabCy, altLineY, altValCy;
    private int speedCardX1, speedCardX2, speedCenterX, speedTitleY, speedUnitY;
    private int digX0, digY, digW, digH, digT, digPitch;
    private int statLabelX, statUnitX, statCx, timeHhCx, timeMmCx, timeColonCy;
    private int statValRight, statUnitLeft;
    private int insetL = 0, insetT = 0, insetR = 0, insetB = 0;
    private final int[] statRows = new int[4];
    private int clockCx, clockCy, clockLineX1, clockLineY;
    private int compCx, compCy, compR;
    private double compassCrs = 0.0;      // 平滑后的显示航向（0..360）
    private int compassDirIdx = 0;        // 带滞回的 16 方位索引
    private boolean compassInit = false;
    private int skinLineY, skinNameCy;
    private int skinBtnL, skinBtnT, skinBtnR, skinBtnB;
    private int coordCx, coordCy;
    private int btnCy, gearCx, powerCx;
    private float btnW = 38f, btnH = 38f, btnIcon = 1.44f;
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
    private Bitmap earthTintedBmp;   // 暖/紫/暖白皮肤的地球适色缓存（其余皮肤为 null，直接用原图）
    private int earthTintSkin = -1;
    private int satLabelX8 = 0, satRightX8 = 0;   // 卫星行标签左缘与状态右缘（8.8 定点），用于海拔行对齐
    private String loadedSkinKey = "";
    private int cText, cAccent, cEn, cCn, cYel, cStar, cRing, cRingIn, cTick;

    private long lastSave = 0, lastAlertMono = 0;
    private ToneGenerator alertTone;
    private SoundPool alarmPool;
    private int alarmBeepId = 0, alarmVoiceId = 0, alarmVoiceEnId = 0, alarmStreamId = 0;
    private boolean alarmActive = false;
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
        int savedSkin = prefs.getInt("skin", 1);
        skin = normalizeSkinId(savedSkin);
        if (skin != savedSkin) prefs.edit().putInt("skin", skin).apply();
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
            ensureAlarmPool();
            running = true;
            handler.post(ticker);
        }
    }

    public void pause() {
        running = false;
        handler.removeCallbacks(ticker);
        stopAlarmSound();
        alarmActive = false;
        lastAlertMono = 0;
        GpsState.saveStats();
        try { if (alarmPool != null) { alarmPool.release(); alarmPool = null; } } catch (Throwable ignored) { }
        alarmBeepId = alarmVoiceId = alarmVoiceEnId = 0;
        try { if (alertTone != null) { alertTone.release(); alertTone = null; } } catch (Throwable ignored) { }
        releaseSkin();
    }

    private void releaseSkin() {
        skinBmp = null;
        loadedSkinKey = "";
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
        return "skin_legacy_" + idx + ".webp";
    }

    private void ensureSkin() {
        String key = skinAssetName(skin);
        if (skinBmp != null && key.equals(loadedSkinKey)) return;
        Bitmap bm = decodeAsset(key);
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
        ensureEarthTint();
    }

    /** 晴空蓝 / 暖阳白为浅色底，霓虹效果自动收敛外发光、加强描边，避免浅底糊成一片 */
    private boolean isLightSkin() { return skin >= 9 && skin <= 10; }

    private void nextSkin() {
        int next = ACTIVE_SKINS[0];
        for (int i = 0; i < ACTIVE_SKINS.length; i++) {
            if (ACTIVE_SKINS[i] == skin) { next = ACTIVE_SKINS[(i + 1) % ACTIVE_SKINS.length]; break; }
        }
        skin = next;
        ensureSkin();
        prefs.edit().putInt("skin", skin).apply();
        invalidate();
    }

    static final double EARTH_CENTER_LAT = 25.0;   // 地球图正射投影中心（图像以亚太为中心）
    static final double EARTH_CENTER_LON = 100.0;
    static final float EARTH_GLOBE_RATIO = 414f / 1024f;

    /** 经纬度正射投影到地球位图（设计坐标）；位于球体背面时返回 null。 */
    private float[] earthProject(double lat, double lon) {
        float cx = earthX + earthSize / 2f, cy = earthY + earthSize / 2f, R = earthSize * EARTH_GLOBE_RATIO;
        double lam = Math.toRadians(lat), phi = Math.toRadians(lon);
        double lam0 = Math.toRadians(EARTH_CENTER_LAT), phi0 = Math.toRadians(EARTH_CENTER_LON);
        double dl = phi - phi0;
        double cosc = Math.sin(lam0) * Math.sin(lam) + Math.cos(lam0) * Math.cos(lam) * Math.cos(dl);
        if (cosc < 0.05) return null;
        float x = (float) (cx + R * Math.cos(lam) * Math.sin(dl));
        float y = (float) (cy - R * (Math.cos(lam0) * Math.sin(lam) - Math.sin(lam0) * Math.cos(lam) * Math.cos(dl)));
        return new float[]{x, y};
    }

    /**
     * 地球统一质感：8 套皮肤都做轻度去饱和（10%）+ 压暗（7%）；琥珀橙/暮光紫/暖阳白
     * 再叠主题色柔光并略降饱和。结果按皮肤缓存，切换皮肤时只计算一次。
     */
    private void ensureEarthTint() {
        int sk = (skin >= 1 && skin <= SKINS) ? skin - 1 : 0;
        if (earthBmp == null) { earthTintedBmp = null; earthTintSkin = -1; return; }
        if (earthTintSkin == sk && earthTintedBmp != null) return;
        int w = Math.min(640, earthBmp.getWidth()), h = Math.max(1, Math.round(earthBmp.getHeight() * w / (float) earthBmp.getWidth()));
        Bitmap src = Bitmap.createScaledBitmap(earthBmp, w, h, true);
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        if (src != earthBmp) src.recycle();
        float wgt, sat, bright; int acc = 0;
        if (sk == 3) { wgt = 0.24f; sat = 0.85f; bright = 0.96f; acc = 0xFFE09438; }       // 琥珀橙
        else if (sk == 5) { wgt = 0.15f; sat = 0.90f; bright = 0.96f; acc = 0xFFD880FF; }  // 暮光紫
        else if (sk == 9) { wgt = 0.20f; sat = 0.84f; bright = 0.96f; acc = 0xFFA9500F; }  // 暖阳白
        else { wgt = 0.0f; sat = 0.90f; bright = 0.93f; }                                  // 其余：去饱和 10% + 压暗 7%
        float ar = ((acc >> 16) & 255) / 255f, ag = ((acc >> 8) & 255) / 255f, ab = (acc & 255) / 255f;
        for (int i = 0; i < px.length; i++) {
            int c = px[i], a = c >>> 24;
            float r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
            float gray = r * 0.299f + g * 0.587f + b * 0.114f;
            float dr = gray * (1f - sat) + r * sat, dg = gray * (1f - sat) + g * sat, db = gray * (1f - sat) + b * sat;
            float or = dr, og = dg, ob = db;
            if (wgt > 0f) {
                or = dr * (1f - wgt) + dr * ar * wgt;
                og = dg * (1f - wgt) + dg * ag * wgt;
                ob = db * (1f - wgt) + db * ab * wgt;
            }
            or *= bright; og *= bright; ob *= bright;
            px[i] = (a << 24) | (Math.min(255, Math.round(or)) << 16) | (Math.min(255, Math.round(og)) << 8) | Math.min(255, Math.round(ob));
        }
        Bitmap dst = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        dst.setPixels(px, 0, w, 0, 0, w, h);
        if (earthTintedBmp != null) earthTintedBmp.recycle();
        earthTintedBmp = dst; earthTintSkin = sk;
    }

    /** 罗盘航向防抖：低速（<3km/h）保持上一有效航向；行驶中对航向做低通滤波，16 方位切换加 ±3° 滞回。 */
    private void updateCompassFilter() {
        if (!GpsState.fix) { compassInit = false; return; }
        double raw = ((GpsState.course % 360.0) + 360.0) % 360.0;
        if (!compassInit) {
            compassCrs = raw;
            compassDirIdx = ((int) ((raw + 11.25) / 22.5)) & 15;
            compassInit = true;
            return;
        }
        if (GpsState.speedDisp < 3.0) return;   // 静止/极低速：保持上次航向，避免原地乱转与中心字抖动
        double delta = ((raw - compassCrs + 540.0) % 360.0) - 180.0;
        compassCrs += delta * 0.28;
        compassCrs = ((compassCrs % 360.0) + 360.0) % 360.0;
        double center = compassDirIdx * 22.5;
        double diff = ((compassCrs - center + 540.0) % 360.0) - 180.0;
        if (diff > 14.25) compassDirIdx = (compassDirIdx + 1) & 15;
        else if (diff < -14.25) compassDirIdx = (compassDirIdx + 15) & 15;
    }

    private void tick() {
        long now = SystemClock.elapsedRealtime();
        GpsState.tick();
        updateCompassFilter();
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

    /** 准备闹钟通道音效池：报警音走 STREAM_ALARM，不受媒体静音影响，遵循系统闹钟音量。 */
    private void ensureAlarmPool() {
        if (alarmPool != null) return;
        try {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            alarmPool = new SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attrs).build();
            alarmBeepId = alarmPool.load(getContext(), R.raw.alarm_beep, 1);
            alarmVoiceId = alarmPool.load(getContext(), R.raw.alarm_voice, 1);
            alarmVoiceEnId = alarmPool.load(getContext(), R.raw.alarm_voice_en, 1);
        } catch (Throwable ignored) { }
    }

    private void stopAlarmSound() {
        if (alarmPool != null && alarmStreamId != 0) {
            try { alarmPool.stop(alarmStreamId); } catch (Throwable ignored) { }
        }
        alarmStreamId = 0;
    }

    /** 播放报警音：0=蜂鸣脉冲，1=语音播报；资源未就绪/加载失败时退回 STREAM_ALARM 蜂鸣。 */
    private void playAlarmSound() {
        int mode = GpsState.alarmSound;
        if (mode == 2) return;
        try {
            ensureAlarmPool();
            int sid = (mode == 1)
                    ? (GpsState.language == 1 && alarmVoiceEnId != 0 ? alarmVoiceEnId : alarmVoiceId)
                    : alarmBeepId;
            if (alarmPool != null && sid != 0) {
                stopAlarmSound();
                int ret = alarmPool.play(sid, 1f, 1f, 1, 0, 1f);
                if (ret != 0) { alarmStreamId = ret; return; }
            }
        } catch (Throwable ignored) { }
        try {
            if (alertTone == null) alertTone = new ToneGenerator(AudioManager.STREAM_ALARM, 90);
            alertTone.startTone(ToneGenerator.TONE_PROP_BEEP2, 240);
        } catch (Throwable ignored) { }
    }

    /** 超速提醒：每 3 秒按设置播放蜂鸣脉冲或语音播报 + 振动一次；音频关闭时保留红字与振动。 */
    private void maybeAlert(long now) {
        if (!GpsState.overSpeed || GpsState.speedLimitKmh <= 0) {
            if (alarmActive) { stopAlarmSound(); alarmActive = false; lastAlertMono = 0; }
            return;
        }
        if (now - lastAlertMono < 3000) return;
        lastAlertMono = now;
        alarmActive = true;
        try {
            Vibrator vb = (Vibrator) getContext().getSystemService(Context.VIBRATOR_SERVICE);
            if (vb != null) vb.vibrate(180);
        } catch (Throwable ignored) { }
        playAlarmSound();
    }

    /** 主界面状态指纹：仅在可见内容变化时重绘，避免 10Hz 全屏重绘耗电 */
    private int stateSignature() {
        int[] tm = GpsState.displayTime();
        long latU = Math.round(GpsState.lat * 1000000.0);
        long lonU = Math.round(GpsState.lon * 1000000.0);
        int sig = 17;
        sig = sig * 31 + skin;
        sig = sig * 31 + GpsState.themeEffect;
        sig = sig * 31 + (GpsState.permissionOk ? 1 : 0);
        sig = sig * 31 + (GpsState.locationEnabled ? 1 : 0);
        sig = sig * 31 + (GpsState.fix ? 1 : 0);
        sig = sig * 31 + GpsState.satsView;
        sig = sig * 31 + GpsState.satsUsed;
        sig = sig * 31 + (GpsState.fix ? (int) (GpsState.speedDisp + 0.5) : 0);
        int crs = GpsState.fix ? (((int) Math.round(compassCrs)) % 360) : 0;
        sig = sig * 31 + crs;
        sig = sig * 31 + (GpsState.fix ? compassDirIdx : 0);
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
        // 定位后地球呼吸光晕：约 4.9s 一个周期、700ms 步进（约 1.4Hz 轻量重绘），无定位保持静止
        if (GpsState.fix) sig = sig * 31 + (int) ((SystemClock.uptimeMillis() / 700L) % 7);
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
        satLabCy = 73; satStatusCy = 73; satStatusBase = 80;
        int speedX1 = Math.round(312f - shrink);
        int clockX1 = Math.round(w - 328f + shrink);
        int speedX2 = clockX1;
        speedCardX1 = speedX1; speedCardX2 = speedX2; speedCenterX = (speedX1 + speedX2) / 2;
        satLineY = 96; satLineX0 = leftMargin; satLineX1 = speedX1;
        // 地球卡片取消轨道装饰环后，地球本体放大到接近分隔带（earth.png 球体占位图 80.9%，228 → 可见球体约 184）
        earthSize = 228;
        earthX = (speedX1 - earthSize) / 2;
        earthY = (434 - earthSize) / 2;
        altLabCy = 361; altLineY = 338; altValCy = 361;
        speedTitleY = 74; speedUnitY = 97;
        digW = 80; digH = 104; digT = 15; digPitch = 96; digY = 114; digX0 = speedCenterX - 136;
        statLabelX = speedX1 + 54; statUnitX = speedX2 - 24; statCx = speedCenterX + 8;
        statRows[0] = 254; statRows[1] = 286; statRows[2] = 318; statRows[3] = 350;
        timeHhCx = statCx - 24; timeMmCx = statCx + 24; timeColonCy = 350;
        int rx0 = clockX1 + 10, rx1 = rightMargin + 6, rightW = rx1 - rx0;
        clockCx = (rx0 + rx1) / 2 + 1; clockCy = 73; clockLineX1 = clockX1; clockLineY = 96;
        compCx = clockCx; compCy = 217;
        compR = Math.max(82, Math.min(104, Math.round(94f * rightW / 310f)));
        skinLineY = 338; skinNameCy = 361;
        coordCx = w / 2; coordCy = 424; btnCy = 23; btnW = 38; btnH = 38; btnIcon = 1.44f; gearCx = 36; powerCx = w - 36;
        topBar2Cy = 0; leftPanelCx = (leftMargin + (speedCardX1 - 14)) / 2f; skinCx = compCx;
    }

    /** 竖屏手机画布（宽 450，高 800–1050）：去地球、罗盘居中放大；
        模块顺序：顶栏日期/功能入口 → 车速主卡片+统计 → 大罗盘 → 底部综合面板（时间 / 皮肤 / 卫星信号 / 海拔高度 / 经纬度）。 */
    private void setupPortraitLayout(int h) {
        topBarCy = 34; topBar2Cy = 58;
        leftMargin = 14; rightMargin = 436;
        int barY = h - 254;                 // 底部综合面板：altLineY(barY) .. h-12，高 242
        // 底部面板五行：时间(0..54) / 皮肤(54..108) / 卫星(108..150) / 海拔(150..192) / 经纬度(192..242)
        clockCx = 225; clockCy = barY + 27;
        skinCx = 225; skinNameCy = barY + 81;
        satLabCy = barY + 129; satStatusCy = barY + 129; satStatusBase = barY + 136;
        satLineY = barY + 150; satLineX0 = 26; satLineX1 = 424;   // 底图内已烘焙，严格内缩于面板
        altLineY = barY; altLabCy = barY + 171; altValCy = barY + 171;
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
            satLabCy = 73; satStatusCy = 73; satStatusBase = 80;
            satLineY = 96; satLineX0 = 14; satLineX1 = 312;
            earthX = 42; earthY = 103; earthSize = 228;
            altLabCy = 361; altLineY = 338; altValCy = 361;
            speedCardX1 = 312; speedCardX2 = 672; speedCenterX = 492; speedTitleY = 74; speedUnitY = 97;
            digX0 = 356; digY = 114; digW = 80; digH = 104; digT = 15; digPitch = 96;
            statLabelX = 366; statUnitX = 648; statCx = 500;
            statRows[0] = 254; statRows[1] = 286; statRows[2] = 318; statRows[3] = 350;
            timeHhCx = 476; timeMmCx = 524; timeColonCy = 350;
            clockCx = 838; clockCy = 73; clockLineX1 = 672; clockLineY = 96;
            compCx = 838; compCy = 217; compR = 94;
            skinLineY = 338; skinNameCy = 361;
            coordCx = 500; coordCy = 424;
            btnCy = 23; btnW = 38; btnH = 38; btnIcon = 1.44f; gearCx = 36; powerCx = 964;
        } else if (mode == Design.MODE_CAR) {
            topBarCy = 28; leftMargin = 16; rightMargin = 944;
            satLabCy = 86; satStatusCy = 86; satStatusBase = 93;
            satLineY = 112; satLineX0 = 16; satLineX1 = 332;
            earthX = 36; earthY = 121; earthSize = 262;
            altLabCy = 418; altLineY = 392; altValCy = 418;
            speedCardX1 = 332; speedCardX2 = 636; speedCenterX = 484; speedTitleY = 88; speedUnitY = 112;
            digX0 = 357; digY = 122; digW = 74; digH = 108; digT = 16; digPitch = 90;
            statLabelX = 382; statUnitX = 614; statCx = 508;
            statRows[0] = 286; statRows[1] = 320; statRows[2] = 354; statRows[3] = 388;
            timeHhCx = 484; timeMmCx = 532; timeColonCy = 388;
            clockCx = 798; clockCy = 86; clockLineX1 = 636; clockLineY = 112;
            compCx = 798; compCy = 252; compR = 102;
            skinLineY = 392; skinNameCy = 418;
            coordCx = 480; coordCy = 512;
            btnCy = 28; btnW = 42; btnH = 42; btnIcon = 1.52f; gearCx = 40; powerCx = 920;
        } else if (mode == Design.MODE_WIDE) {
            // 1920×720（8:3，1200×450 设计画布 × 1.6）
            topBarCy = 23; leftMargin = 16; rightMargin = 1184;
            satLabCy = 73; satStatusCy = 73; satStatusBase = 80;
            satLineY = 96; satLineX0 = 16; satLineX1 = 380;
            earthX = 77; earthY = 103; earthSize = 228;
            altLabCy = 361; altLineY = 338; altValCy = 361;
            speedCardX1 = 380; speedCardX2 = 820; speedCenterX = 600; speedTitleY = 74; speedUnitY = 97;
            digX0 = 456; digY = 114; digW = 80; digH = 104; digT = 15; digPitch = 104;
            statLabelX = 436; statUnitX = 796; statCx = 600;
            statRows[0] = 254; statRows[1] = 286; statRows[2] = 318; statRows[3] = 350;
            timeHhCx = 576; timeMmCx = 624; timeColonCy = 350;
            clockCx = 1010; clockCy = 73; clockLineX1 = 820; clockLineY = 96;
            compCx = 1010; compCy = 217; compR = 100;
            skinLineY = 338; skinNameCy = 361;
            coordCx = 600; coordCy = 424;
            btnCy = 23; btnW = 38; btnH = 38; btnIcon = 1.44f; gearCx = 38; powerCx = 1162;
        } else if (mode == Design.MODE_MID) {
            // 1024×600（128:75，1024×600 设计画布 × 1.0）
            topBarCy = 28; leftMargin = 16; rightMargin = 1008;
            satLabCy = 88; satStatusCy = 88; satStatusBase = 95;
            satLineY = 116; satLineX0 = 16; satLineX1 = 342;
            earthX = 27; earthY = 127; earthSize = 300;
            altLabCy = 466; altLineY = 438; altValCy = 466;
            speedCardX1 = 352; speedCardX2 = 672; speedCenterX = 512; speedTitleY = 92; speedUnitY = 118;
            digX0 = 376; digY = 136; digW = 80; digH = 146; digT = 16; digPitch = 96;
            statLabelX = 402; statUnitX = 650; statCx = 540;
            statRows[0] = 332; statRows[1] = 374; statRows[2] = 416; statRows[3] = 458;
            timeHhCx = 520; timeMmCx = 560; timeColonCy = 458;
            clockCx = 848; clockCy = 88; clockLineX1 = 672; clockLineY = 116;
            compCx = 848; compCy = 277; compR = 118;
            skinLineY = 438; skinNameCy = 466;
            coordCx = 512; coordCy = 571;
            btnCy = 28; btnW = 42; btnH = 42; btnIcon = 1.52f; gearCx = 40; powerCx = 984;
        } else if (mode == Design.MODE_PHONE_18_9 || mode == Design.MODE_PHONE_19_9
                || mode == Design.MODE_PHONE_19_5_9 || mode == Design.MODE_PHONE_21_9) {
            setupPhoneLayout(dw);
        } else if (Design.isPortraitMode(mode)) {
            setupPortraitLayout(dh);
        } else {
            topBarCy = 28; leftMargin = 12; rightMargin = 788;
            satLabCy = 86; satStatusCy = 86; satStatusBase = 93;
            satLineY = 112; satLineX0 = 12; satLineX1 = 259;
            earthX = 20; earthY = 130; earthSize = 218;
            altLabCy = 392; altLineY = 366; altValCy = 392;
            speedCardX1 = 259; speedCardX2 = 547; speedCenterX = 403; speedTitleY = 80; speedUnitY = 100;
            digX0 = 286; digY = 121; digW = 68; digH = 103; digT = 15; digPitch = 81;
            statLabelX = 304; statUnitX = 526; statCx = 445;
            statRows[0] = 287; statRows[1] = 321; statRows[2] = 355; statRows[3] = 389;
            timeHhCx = 426; timeMmCx = 473; timeColonCy = 389;
            clockCx = 680; clockCy = 86; clockLineX1 = 547; clockLineY = 112;
            compCx = 680; compCy = 239; compR = 96;
            skinLineY = 366; skinNameCy = 392;
            coordCx = 400; coordCy = 449;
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

    /** 顶栏功能入口（左设置 / 右退出）：沿用皮肤按钮的圆角玻璃底框，与换肤胶囊同形同光。 */
    private void drawTopBadge(float cx, float cy, boolean isGear, int accent) {
        float w = btnW + 6f, h = btnH - 2f;
        float l = cx - w / 2f, t = cy - h / 2f, r = cx + w / 2f, b = cy + h / 2f;
        drawGlassFrame(l, t, r, b, h * 0.5f, accent);   // 胶囊：圆角 = 高度的一半
        // 图标按内框可用高度收敛（字形总高 20k 需留出上下等距留白），避免圆角按钮里顶到内描边、看起来没居中
        float ik = Math.min(btnIcon, h * 0.030f);   // 字形总高 ≈ 0.60h，四周留出等距呼吸位
        if (isGear) drawGearIcon(cx, cy, ik, accent);
        else drawPowerIcon(cx, cy, ik, accent);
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
    /** 统一的胶囊玻璃底框（圆角 = 高度的一半 + 外圈柔光 + 半透明主题填充 + 双层描边 + 顶部高光）。
     *  换肤胶囊与顶栏设置/退出入口共用，保证主界面所有可点控件形状一致。 */
    private static int clampA(int a) { return a < 0 ? 0 : (a > 255 ? 255 : a); }

    /** 统一胶囊玻璃底框：三档主题效果（0 标准 / 1 霓虹 / 2 极简哑光）；浅色皮肤下霓虹自动收敛外发光。 */
    private void drawGlassFrame(float l, float t, float r, float b, float rad, int accent) {
        float emp = Math.min(22f, Math.max(4f, (r - l) * 0.28f));   // 高光两端留白随按钮宽自适应
        int eff = GpsState.themeEffect;
        boolean light = isLightSkin();
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND);
        if (eff == 1) {
            if (light) {
                p.setStrokeWidth(6.5f); p.setColor(withAlpha(accent, 28));
                fc.drawRoundRect(l, t, r, b, rad, rad, p);
                p.setStrokeWidth(4.5f); p.setColor(withAlpha(accent, 48));
                fc.drawRoundRect(l, t, r, b, rad, rad, p);
                fill.setStyle(Paint.Style.FILL); fill.setColor(withAlpha(accent, 40));
                fc.drawRoundRect(l, t, r, b, rad, rad, fill);
                p.setStrokeWidth(1.9f); p.setColor(withAlpha(accent, 242));
                fc.drawRoundRect(l, t, r, b, rad, rad, p);
                p.setStrokeWidth(0.9f); p.setColor(withAlpha(accent, 118));
                fc.drawRoundRect(l + 3.5f, t + 3.5f, r - 3.5f, b - 3.5f, Math.max(2f, rad - 3f), Math.max(2f, rad - 3f), p);
                p.setStrokeWidth(1.3f); p.setColor(withAlpha(accent, 152));
                fc.drawLine(l + emp, t + 1.8f, r - emp, t + 1.8f, p);
            } else {
                p.setStrokeWidth(8.6f); p.setColor(withAlpha(accent, 48));
                fc.drawRoundRect(l, t, r, b, rad, rad, p);
                p.setStrokeWidth(4.5f); p.setColor(withAlpha(accent, 78));
                fc.drawRoundRect(l, t, r, b, rad, rad, p);
                fill.setStyle(Paint.Style.FILL); fill.setColor(withAlpha(accent, 46));
                fc.drawRoundRect(l, t, r, b, rad, rad, fill);
                p.setStrokeWidth(1.8f); p.setColor(withAlpha(accent, 246));
                fc.drawRoundRect(l, t, r, b, rad, rad, p);
                p.setStrokeWidth(1.0f); p.setColor(withAlpha(accent, 128));
                fc.drawRoundRect(l + 3.5f, t + 3.5f, r - 3.5f, b - 3.5f, Math.max(2f, rad - 3f), Math.max(2f, rad - 3f), p);
                p.setStrokeWidth(1.4f); p.setColor(withAlpha(accent, 176));
                fc.drawLine(l + emp, t + 1.8f, r - emp, t + 1.8f, p);
                p.setStrokeWidth(0.7f); p.setColor(withAlpha(accent, 126));
                fc.drawLine(l + emp + 6f, t + 4.2f, r - emp - 6f, t + 4.2f, p);
            }
        } else if (eff == 2) {
            fill.setStyle(Paint.Style.FILL); fill.setColor(withAlpha(accent, 58));
            fc.drawRoundRect(l, t, r, b, rad, rad, fill);
            p.setStrokeWidth(1.3f); p.setColor(withAlpha(accent, light ? 190 : 168));
            fc.drawRoundRect(l, t, r, b, rad, rad, p);
        } else {
            p.setStrokeWidth(4.5f); p.setColor(withAlpha(accent, 26));         // 外圈柔光
            fc.drawRoundRect(l, t, r, b, rad, rad, p);
            fill.setStyle(Paint.Style.FILL); fill.setColor(withAlpha(accent, 34));   // 半透明主题填充
            fc.drawRoundRect(l, t, r, b, rad, rad, fill);
            p.setStrokeWidth(1.2f); p.setColor(withAlpha(accent, 205));        // 主边框
            fc.drawRoundRect(l, t, r, b, rad, rad, p);
            p.setStrokeWidth(0.8f); p.setColor(withAlpha(accent, 62));         // 内描边
            fc.drawRoundRect(l + 3.5f, t + 3.5f, r - 3.5f, b - 3.5f, Math.max(2f, rad - 3f), Math.max(2f, rad - 3f), p);
            p.setStrokeWidth(0.8f); p.setColor(withAlpha(accent, 92));         // 顶部高光细线
            fc.drawLine(l + emp, t + 1.8f, r - emp, t + 1.8f, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    private void drawSkinButton(int accent) {
        float l = skinBtnL, t = skinBtnT, r = skinBtnR, b = skinBtnB, rad = (b - t) / 2f;   // 胶囊：圆角 = 高度的一半
        drawGlassFrame(l, t, r, b, rad, accent);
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

    private void drawCompass(double crsIn, int dirIdxIn, boolean fix) {
        int cx = compCx, cy = compCy, R = compR;
        float k = R / 104f;
        double crs = fix ? crsIn : 0.0;
        final String[] LBL_CN = {"北", "东", "南", "西"};
        final String[] LBL_CN8 = {"东北", "东南", "西南", "西北"};
        final String[] LBL_EN = {"NE", "SE", "SW", "NW"};
        while (crs < 0) crs += 360.0;
        while (crs >= 360.0) crs -= 360.0;
        int dimA = fix ? 255 : 217;   // 无定位整圈/刻度压暗约 15%，与地球搜索中状态一致
        // 与地球同款的主题色外晕 + 1.2px 外缘（无定位收敛，不做呼吸动画避免额外重绘）
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5.5f * k); p.setColor(withAlpha(cAccent, fix ? 14 : 6));
        fc.drawCircle(cx, cy, R + 3.0f * k, p);
        p.setStrokeWidth(1.2f); p.setColor(withAlpha(cAccent, fix ? 84 : 36));
        fc.drawCircle(cx, cy, R + 1.5f * k, p);
        float[] sp = new float[32];
        for (int i = 0; i < 16; i++) {
            double a = i * 22.5 - crs;
            double r = ((i & 1) != 0 ? 24.0 : 74.0) * k;
            double rad = a * Math.PI / 180.0;
            sp[i * 2] = (float) (cx + r * Math.sin(rad));
            sp[i * 2 + 1] = (float) (cy - r * Math.cos(rad));
        }
        poly(sp, withAlpha(cStar, dimA));
        circle(cx, cy, R, 1, withAlpha(cRing, dimA));
        circle(cx, cy, R - 1, 1, withAlpha(cRing, dimA));
        circle(cx, cy, R - 7 * k, 1, withAlpha(cRingIn, dimA));
        // 刻度两级：45° 主刻度（90° 轴位再加长加粗）；15° 普通刻度降低不透明度
        for (int i = 0; i < 24; i++) {
            double a = i * 15.0 - crs;
            double rad = a * Math.PI / 180.0;
            boolean m45 = (i % 3 == 0), m90 = (i % 6 == 0);
            int r1 = R - (int) ((m90 ? 12.5 : (m45 ? 10.5 : 6.0)) * k + 0.5);
            int r2 = R - 2;
            int x1 = cx + (int) (r1 * Math.sin(rad) + 0.5);
            int y1 = cy - (int) (r1 * Math.cos(rad) + 0.5);
            int x2 = cx + (int) (r2 * Math.sin(rad) + 0.5);
            int y2 = cy - (int) (r2 * Math.cos(rad) + 0.5);
            float tw = m90 ? 1.5f : (m45 ? 1.15f : 1.0f);
            int tcol = withAlpha(cTick, m45 ? dimA : (fix ? 148 : 105));
            line(x1, y1, x2, y2, tw, tcol);
        }
        for (int i = 0; i < 8; i++) {
            double a = i * 45.0 - crs;
            double rad = a * Math.PI / 180.0;
            // 主方位 82k / 斜方位 70k：均完整落在内环以内（斜方位两字更宽略向内收），不与环线/刻度重叠
            int r = (int) (((i & 1) == 0 ? 82.0 : 70.0) * k + 0.5);
            int x = cx + (int) (r * Math.sin(rad) + (Math.sin(rad) >= 0 ? 0.5 : -0.5));
            int y = cy - (int) (r * Math.cos(rad) + (Math.cos(rad) >= 0 ? 0.5 : -0.5));
            if ((i & 1) == 0) {
                int kk = i / 2;
                int col = (kk == 0) ? cYel : cCn;
                font.drawCentered(fc, F_LETTER_CN, LBL_CN[kk], x, y, withAlpha(col, dimA));
            } else {
                int kk = i / 2;
                if (GpsState.language == 1) font.drawCentered(fc, F_LETTER_EN, LBL_EN[kk], x, y, withAlpha(cEn, dimA));
                else font.drawCentered(fc, F_UNIT, LBL_CN8[kk], x, y, withAlpha(cEn, dimA));
            }
        }
        // 航向指针：柔光箭头 + 1px 暗色描边提升浅色底对比 + 细尾针 + 中轴高光
        int arrowCol = fix ? C_RED : cEn;
        if (fix) {
            poly(new float[]{cx, cy - 64 * k, cx - 8.5f * k, cy - 45 * k, cx, cy - 50 * k, cx + 8.5f * k, cy - 45 * k},
                    withAlpha(arrowCol, 52));
        }
        line(cx, cy - 50 * k, cx, cy - 32 * k, 3.4f * k, withAlpha(0xFF000000, fix ? 125 : 70));
        poly(new float[]{cx, cy - 63.4f * k, cx - 7.8f * k, cy - 44.4f * k, cx, cy - 48.8f * k, cx + 7.8f * k, cy - 44.4f * k},
                withAlpha(0xFF000000, fix ? 145 : 90));
        line(cx, cy - 50 * k, cx, cy - 32 * k, 2.0f * k, withAlpha(arrowCol, fix ? 205 : 150));
        poly(new float[]{cx, cy - 62 * k, cx - 6.5f * k, cy - 45 * k, cx, cy - 50 * k, cx + 6.5f * k, cy - 45 * k}, arrowCol);
        line(cx, cy - 58 * k, cx, cy - 50 * k, 1.2f * k, withAlpha(0xFFFFFFFF, fix ? 175 : 95));
        // 中心 16 方位字 + 精确航向角度（幽灵前导零同速度 HUD；无定位显示 -- / ---°）
        int fDir = (Design.isPortraitMode(mode) && R >= 118) ? F_BIG : F_TOP;
        int dirCy = (fDir == F_BIG) ? cy - 14 : cy - 8;
        int degCy = (fDir == F_BIG) ? cy + 29 : cy + 16;
        int dirCol = isLightSkin() ? blendColor(cAccent, 0xFF000000, 0.38f) : cAccent;
        if (fix) font.drawCentered(fc, fDir, DIR16[dirIdxIn & 15], cx, dirCy, dirCol);
        else font.drawCentered(fc, fDir, "--", cx, dirCy, cEn);
        int fDeg = (fDir == F_BIG) ? F_ALT : F_LETTER_EN;
        int degVal = 0;
        String degStr;
        if (fix) {
            degVal = ((int) Math.round(crs)) % 360;
            degStr = String.format(Locale.US, "%03d°", degVal);
        } else {
            degStr = "---°";
        }
        int wDeg8 = font.width8(fDeg, degStr);
        int xDeg8 = cx * 256 - wDeg8 / 2;
        int baseDeg = font.centerBaseY(fDeg, degStr, degCy);
        int ghostCol = blendColor(cEn, cStar, 0.62f);
        for (int i = 0; i < degStr.length(); i++) {
            String ch = degStr.substring(i, i + 1);
            boolean ghost = !fix || (i == 0 && degVal < 100);
            font.drawBase8(fc, fDeg, ch, xDeg8, baseDeg, ghost ? ghostCol : cEn);
            xDeg8 += font.width8(fDeg, ch);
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
        if (earthBmp != null && !Design.isPortraitMode(mode)) {
            float ecx = earthX + earthSize / 2f, ecy = earthY + earthSize / 2f;
            float er = earthSize * EARTH_GLOBE_RATIO, halo = earthSize * 0.05f;
            float breath = 0.5f + 0.5f * (float) Math.sin(((SystemClock.uptimeMillis() % 4900L) / 4900.0) * Math.PI * 2.0);
            p.setStyle(Paint.Style.FILL);
            // 定位后的 Android 专属轻呼吸外晕（WinCE 保持静态以省 CPU）
            if (fix) {
                p.setColor(withAlpha(accent, 8 + (int) (14 * breath)));
                fc.drawCircle(ecx, ecy, er + earthSize * 0.062f + breath * 1.6f, p);
            }
            // 全部皮肤统一：主题色外晕 + 1.4px 边缘光（无定位时边缘光收敛）
            p.setColor(withAlpha(accent, 20));
            fc.drawCircle(ecx, ecy, er + halo, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.4f);
            p.setColor(withAlpha(accent, fix ? 92 : 48));
            fc.drawCircle(ecx, ecy, er, p);
            p.setStyle(Paint.Style.FILL);
            fc.drawBitmap(earthTintedBmp != null ? earthTintedBmp : earthBmp, null, earthDst, bmpPaint);
            if (!fix) {
                // 无定位：球体压暗约 15%，与「搜索中」状态呼应
                p.setColor(0x26000000);
                fc.drawCircle(ecx, ecy, er, p);
            } else if (GpsState.lat >= -90.0 && GpsState.lat <= 90.0 && GpsState.lon >= -180.0 && GpsState.lon <= 180.0) {
                float[] pt = earthProject(GpsState.lat, GpsState.lon);
                if (pt != null) {
                    float mx = pt[0], my = pt[1], mr = earthSize * 0.017f;
                    p.setColor(withAlpha(accent, 64 + (int) (54 * breath)));
                    fc.drawCircle(mx, my, mr * 2.3f + breath * 0.7f, p);
                    p.setColor(0x91000000);
                    fc.drawCircle(mx, my, mr * 1.5f, p);
                    p.setColor(0xF5FFFFFF);
                    fc.drawCircle(mx, my, mr * 1.15f, p);
                    p.setColor(accent);
                    fc.drawCircle(mx, my, mr * 0.62f, p);
                }
            }
        }

        drawStaticDecor(accent, labcol, framecol, cText);

        drawTopBar(GpsState.displayTime(), SKIN_TOPBAR_COL[sk]);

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
        drawCompass(fix ? compassCrs : 0.0, fix ? compassDirIdx : 0, fix);

        // 皮肤名（精美底框按钮，点击换肤）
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
        // 经纬度统一轻量常规字重（较原横屏粗体小一档），并用顶栏色 86% 不透明度降低抢眼度
        int coordFont = F_SKIN;
        float coordGap = 28f;
        float wLat = font.width8(coordFont, latStr) / 256f;
        float wLon = font.width8(coordFont, lonStr) / 256f;
        float coordX0 = coordCx - (wLat + wLon + coordGap) / 2f;
        int coordColor = withAlpha(SKIN_TOPBAR_COL[sk], 220);
        font.drawCentered(fc, coordFont, latStr, Math.round(coordX0 + wLat / 2f), coordCy, coordColor);
        font.drawCentered(fc, coordFont, lonStr, Math.round(coordX0 + wLat + coordGap + wLon / 2f), coordCy, coordColor);
        line(coordCx, coordCy - 5.5f, coordCx, coordCy + 5.5f, 1.0f, withAlpha(accent, 95));

        // 顶栏功能入口：左右胶囊玻璃按钮（与右下换肤按钮共用 drawGlassFrame，圆角 = 高度的一半，设置 / 退出），底栏条取消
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