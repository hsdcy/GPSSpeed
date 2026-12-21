package com.gpsspeed.app;

/**
 * 响应式设计画布：
 * 手机 20:9（1000×450）、车机/标准 16:9（960×540）、超宽 8:3（1200×450，1920×720）、
 * 128:75 标准屏（1024×600）、旧 5:3（800×480）。
 */
public final class Design {
    public static final int MODE_LEGACY = 0;  // 旧 5:3：800×480
    public static final int MODE_PHONE = 1;   // 20:9 手机：3200×1440 / 2800×1260 / 2400×1080
    public static final int MODE_CAR = 2;     // 16:9：1920×1080 车机/标准 1080p
    public static final int MODE_WIDE = 3;    // 8:3 超宽：1920×720 车机/宽屏
    public static final int MODE_MID = 4;     // 128:75：1024×600 车机/平板

    public static int modeFor(int w, int h) {
        if (w <= 0 || h <= 0) return MODE_LEGACY;
        float r = (float) Math.max(w, h) / (float) Math.min(w, h);
        if (r >= 2.45f) return MODE_WIDE;      // 8:3 = 2.667（20:9 = 2.222 仍走 PHONE）
        if (r >= 2.05f) return MODE_PHONE;
        if (r >= 1.72f) return MODE_CAR;       // 16:9 = 1.778
        if (r >= 1.68f) return MODE_MID;       // 128:75 = 1.707（旧 5:3 = 1.667 仍走 LEGACY）
        return MODE_LEGACY;
    }

    public static int width(int mode) {
        if (mode == MODE_PHONE) return 1000;
        if (mode == MODE_CAR) return 960;
        if (mode == MODE_WIDE) return 1200;
        if (mode == MODE_MID) return 1024;
        return 800;
    }

    public static int height(int mode) {
        if (mode == MODE_PHONE) return 450;
        if (mode == MODE_CAR) return 540;
        if (mode == MODE_WIDE) return 450;
        if (mode == MODE_MID) return 600;
        return 480;
    }
}
