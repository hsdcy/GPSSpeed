package com.gpsspeed.app;

/** 响应式设计画布：手机 20:9（1000×450）、车机/手机 16:9（960×540）、旧 5:3（800×480） */
public final class Design {
    public static final int MODE_LEGACY = 0;
    public static final int MODE_PHONE = 1;   // 20:9 手机：3200×1440 / 2800×1260 / 2400×1080
    public static final int MODE_CAR = 2;     // 16:9：1920×1080 车机/标准 1080p

    public static int modeFor(int w, int h) {
        if (w <= 0 || h <= 0) return MODE_LEGACY;
        float r = (float) Math.max(w, h) / (float) Math.min(w, h);
        if (r >= 2.05f) return MODE_PHONE;
        if (r >= 1.72f) return MODE_CAR;
        return MODE_LEGACY;
    }

    public static int width(int mode) {
        if (mode == MODE_PHONE) return 1000;
        if (mode == MODE_CAR) return 960;
        return 800;
    }

    public static int height(int mode) {
        if (mode == MODE_PHONE) return 450;
        if (mode == MODE_CAR) return 540;
        return 480;
    }
}