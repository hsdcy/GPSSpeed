package io.github.hsdcy.gpsspeed;

/**
 * 响应式设计画布：覆盖近十年主流 5.5 寸 720p 及以上安卓手机（16:9 / 18:9 / 19:9 / 19.5:9 / 20:9 / 21:9）
 * 的横屏与竖屏，同时保留车机 16:9、超宽 8:3、1024×600 与旧 5:3 兜底画布。
 */
public final class Design {
    public static final int MODE_LEGACY = 0;        // 5:3：800×480
    public static final int MODE_PHONE = 1;         // 20:9 手机横屏：1000×450
    public static final int MODE_CAR = 2;           // 16:9 车机/手机：960×540
    public static final int MODE_WIDE = 3;          // 8:3 超宽车机：1200×450
    public static final int MODE_MID = 4;           // 128:75：1024×600
    public static final int MODE_PHONE_18_9 = 5;    // 18:9 手机横屏：900×450
    public static final int MODE_PHONE_19_9 = 6;    // 19:9 手机横屏：950×450
    public static final int MODE_PHONE_19_5_9 = 7;  // 19.5:9 手机横屏（荣耀 Magic9 等）：975×450
    public static final int MODE_PHONE_21_9 = 8;    // 21:9 手机横屏：1050×450
    public static final int MODE_PORTRAIT_16_9 = 9; // 16:9 竖屏：450×800
    public static final int MODE_PORTRAIT_18_9 = 10;// 18:9 竖屏：450×900
    public static final int MODE_PORTRAIT_19_9 = 11;// 19:9 竖屏：450×950
    public static final int MODE_PORTRAIT_19_5_9 = 12;// 19.5:9 竖屏：450×975
    public static final int MODE_PORTRAIT_20_9 = 13;// 20:9 竖屏：450×1000
    public static final int MODE_PORTRAIT_21_9 = 14;// 21:9 竖屏：450×1050

    public static boolean isPortraitMode(int mode) {
        return mode >= MODE_PORTRAIT_16_9 && mode <= MODE_PORTRAIT_21_9;
    }

    /** 手机画布（横屏各手机比例 + 竖屏）：按 cover 缩放铺满，避免黑边；其他画布保持 contain。 */
    public static boolean isPhoneMode(int mode) {
        return mode == MODE_PHONE || (mode >= MODE_PHONE_18_9 && mode <= MODE_PORTRAIT_21_9);
    }

    public static int modeFor(int w, int h) {
        if (w <= 0 || h <= 0) return MODE_LEGACY;
        boolean portrait = h > w;
        int lng = Math.max(w, h), sht = Math.min(w, h);
        float r = (float) lng / (float) sht;
        if (portrait) {
            if (r >= 2.28f && r < 2.45f) return MODE_PORTRAIT_21_9;
            if (r >= 2.19f && r < 2.28f) return MODE_PORTRAIT_20_9;
            if (r >= 2.13f && r < 2.19f) return MODE_PORTRAIT_19_5_9;
            if (r >= 2.04f && r < 2.13f) return MODE_PORTRAIT_19_9;
            if (r >= 1.90f && r < 2.04f) return MODE_PORTRAIT_18_9;
            if (r >= 1.70f && r < 1.90f) return MODE_PORTRAIT_16_9;
            return MODE_LEGACY;
        }
        if (r >= 2.45f) return MODE_WIDE;
        if (r >= 2.28f) return MODE_PHONE_21_9;
        if (r >= 2.19f) return MODE_PHONE;
        if (r >= 2.13f) return MODE_PHONE_19_5_9;
        if (r >= 2.04f) return MODE_PHONE_19_9;
        if (r >= 1.90f) return MODE_PHONE_18_9;
        if (r >= 1.72f) return MODE_CAR;
        if (r >= 1.68f) return MODE_MID;
        return MODE_LEGACY;
    }

    /** 设置页跟随设备方向：横屏手机映射到 20:9 横屏画布，竖屏手机使用 450 宽的竖屏画布 */
    public static int entryModeFor(int w, int h) {
        int m = modeFor(w, h);
        if (isPortraitMode(m)) return m;
        if (m >= MODE_PHONE_18_9 && m <= MODE_PHONE_21_9) return MODE_PHONE;
        return m;
    }

    public static int width(int mode) {
        switch (mode) {
            case MODE_PHONE: return 1000;
            case MODE_CAR: return 960;
            case MODE_WIDE: return 1200;
            case MODE_MID: return 1024;
            case MODE_PHONE_18_9: return 900;
            case MODE_PHONE_19_9: return 950;
            case MODE_PHONE_19_5_9: return 975;
            case MODE_PHONE_21_9: return 1050;
            case MODE_PORTRAIT_16_9:
            case MODE_PORTRAIT_18_9:
            case MODE_PORTRAIT_19_9:
            case MODE_PORTRAIT_19_5_9:
            case MODE_PORTRAIT_20_9:
            case MODE_PORTRAIT_21_9: return 450;
            default: return 800;
        }
    }

    public static int height(int mode) {
        switch (mode) {
            case MODE_PHONE: return 450;
            case MODE_CAR: return 540;
            case MODE_WIDE: return 450;
            case MODE_MID: return 600;
            case MODE_PHONE_18_9:
            case MODE_PHONE_19_9:
            case MODE_PHONE_19_5_9:
            case MODE_PHONE_21_9: return 450;
            case MODE_PORTRAIT_16_9: return 800;
            case MODE_PORTRAIT_18_9: return 900;
            case MODE_PORTRAIT_19_9: return 950;
            case MODE_PORTRAIT_19_5_9: return 975;
            case MODE_PORTRAIT_20_9: return 1000;
            case MODE_PORTRAIT_21_9: return 1050;
            default: return 480;
        }
    }
}
