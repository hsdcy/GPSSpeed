package io.github.hsdcy.gpsspeed;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashMap;

/**
 * 抗锯齿点阵字库（AAFN 格式）。
 * 2K 版：字库按 FONT_SCALE=3.2 倍像素生成（对应 3200×1440 手机 2K 母版），
 * 字形位图为 2K 高清像素，度量统一换算回 800×480 逻辑坐标，
 * 绘制时目标矩形由画布缩放映射到屏幕原生分辨率，2K 1:1 锐利、1.5K/1080p 下采样平滑。
 */
public class AAFont {
    public static final int NFONT = 11;
    /** 字库像素相对逻辑坐标的倍率（3200×1440 手机 2K 母版，1000×450 × 3.2） */
    public static final float FONT_SCALE = 3.2f;

    public static class Glyph {
        int cp;
        int adv8;          // 逻辑坐标 8.8 定点步进
        float leftL, topL, wL, hL; // 逻辑坐标度量
        int wp, hp;        // 位图像素尺寸
        Bitmap mask;
    }

    public static class Font {
        int asc, desc;
        HashMap<Integer, Glyph> glyphs = new HashMap<>();
        Glyph get(int cp) { return glyphs.get(cp); }
    }

    public final Font[] fonts = new Font[NFONT];
    private final HashMap<Integer, Paint> paints = new HashMap<>();
    private final RectF dst = new RectF();

    public static byte[] readAll(AssetManager am, String name) {
        try {
            InputStream is = am.open(name);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] tmp = new byte[65536];
            int n;
            while ((n = is.read(tmp)) > 0) bo.write(tmp, 0, n);
            is.close();
            return bo.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    public static AAFont load(AssetManager am, String name) {
        return parse(readAll(am, name));
    }

    static int u16(byte[] d, int p) { return (d[p] & 0xFF) | ((d[p + 1] & 0xFF) << 8); }
    static int s16(byte[] d, int p) { return (short) u16(d, p); }
    static int s32(byte[] d, int p) {
        return (d[p] & 0xFF) | ((d[p + 1] & 0xFF) << 8) | ((d[p + 2] & 0xFF) << 16) | ((d[p + 3] & 0xFF) << 24);
    }

    public static AAFont parse(byte[] d) {
        if (d == null || d.length < 10) return null;
        if (!(d[0] == 'A' && d[1] == 'A' && d[2] == 'F' && d[3] == 'N')) return null;
        int ver = u16(d, 4);
        int nf = u16(d, 6);
        AAFont af = new AAFont();
        int p = 8;
        int recSize = (ver >= 2) ? 16 : 10;
        for (int i = 0; i < nf && i < NFONT; i++) {
            Font f = new Font();
            int ascH = s16(d, p + 2);
            int descH = s16(d, p + 4);
            f.asc = Math.round(ascH / FONT_SCALE);
            f.desc = Math.round(descH / FONT_SCALE);
            int ng = u16(d, p + 6);
            p += 8;
            af.fonts[i] = f;
            for (int k = 0; k < ng; k++) {
                if (p + recSize > d.length) break;
                Glyph g = new Glyph();
                int advH, leftH, topH, w, h;
                if (ver >= 2) {
                    g.cp = u16(d, p);
                    advH = s32(d, p + 2);
                    leftH = s32(d, p + 6);
                    topH = s32(d, p + 10);
                    w = d[p + 14] & 0xFF;
                    h = d[p + 15] & 0xFF;
                } else {
                    g.cp = u16(d, p);
                    advH = s16(d, p + 2);
                    leftH = s16(d, p + 4);
                    topH = s16(d, p + 6);
                    w = d[p + 8] & 0xFF;
                    h = d[p + 9] & 0xFF;
                }
                p += recSize;
                int sz = w * h;
                if (p + sz > d.length) break;
                g.adv8 = Math.round(advH / FONT_SCALE);
                g.leftL = leftH / FONT_SCALE;
                g.topL = topH / FONT_SCALE;
                g.wL = w / FONT_SCALE;
                g.hL = h / FONT_SCALE;
                g.wp = w;
                g.hp = h;
                if (sz > 0) {
                    int[] px = new int[sz];
                    for (int q = 0; q < sz; q++) {
                        int a = d[p + q] & 0xFF;
                        px[q] = (a << 24) | 0x00FFFFFF;
                    }
                    g.mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    g.mask.setPixels(px, 0, w, 0, 0, w, h);
                }
                p += sz;
                f.glyphs.put(g.cp, g);
            }
        }
        return af;
    }

    private Paint paintFor(int color) {
        int c = color | 0xFF000000;
        Paint pt = paints.get(c);
        if (pt == null) {
            pt = new Paint();
            pt.setFilterBitmap(true);
            pt.setAntiAlias(false);
            pt.setColorFilter(new PorterDuffColorFilter(c, PorterDuff.Mode.SRC_IN));
            paints.put(c, pt);
        }
        return pt;
    }

    public int width8(int id, String s) {
        s = Lang.tr(s);
        Font f = fonts[id];
        if (f == null || s == null) return 0;
        int w8 = 0;
        int miss = missingAdv8(f);
        for (int i = 0; i < s.length(); i++) {
            Glyph g = f.get(s.charAt(i));
            w8 += (g != null) ? g.adv8 : miss;
        }
        return w8;
    }

    private static int missingAdv8(Font f) { return Math.max(1, Math.round(f.asc * 0.62f)) * 256; }

    public int width(int id, String s) { return width8(id, s) >> 8; }

    public int centerBaseY(int id, String s, int cy) {
        s = Lang.tr(s);
        Font f = fonts[id];
        if (f == null) return cy;
        float top = Float.MAX_VALUE, bot = -Float.MAX_VALUE;
        boolean any = false;
        for (int i = 0; i < s.length(); i++) {
            Glyph g = f.get(s.charAt(i));
            if (g != null && g.wp > 0 && g.hp > 0) {
                if (g.topL < top) top = g.topL;
                if (g.topL + g.hL > bot) bot = g.topL + g.hL;
                any = true;
            }
        }
        if (any) return Math.round(cy - (top + bot) / 2f);
        return cy + (f.asc - f.desc) / 2;
    }

    public void drawBase8(Canvas c, int id, String s, int x8, int baseY, int color) {
        s = Lang.tr(s);
        Font f = fonts[id];
        if (f == null || s == null) return;
        Paint pt = paintFor(color);
        for (int i = 0; i < s.length(); i++) {
            Glyph g = f.get(s.charAt(i));
            if (g != null) {
                if (g.wp > 0 && g.hp > 0 && g.mask != null) {
                    float gx = x8 / 256f + g.leftL;
                    float gy = baseY + g.topL;
                    dst.set(gx, gy, gx + g.wL, gy + g.hL);
                    c.drawBitmap(g.mask, null, dst, pt);
                }
                x8 += g.adv8;
            } else {
                x8 += missingAdv8(f);
            }
        }
    }

    public void drawBase(Canvas c, int id, String s, int x, int baseY, int color) {
        s = Lang.tr(s);
        drawBase8(c, id, s, x * 256, baseY, color);
    }

    public void drawCentered(Canvas c, int id, String s, int cx, int cy, int color) {
        s = Lang.tr(s);
        if (s == null || s.isEmpty()) return;
        drawBase8(c, id, s, cx * 256 - width8(id, s) / 2, centerBaseY(id, s, cy), color);
    }

    public void drawLeft(Canvas c, int id, String s, int x, int cy, int color) {
        s = Lang.tr(s);
        if (s == null || s.isEmpty()) return;
        drawBase(c, id, s, x, centerBaseY(id, s, cy), color);
    }

    public void drawRight(Canvas c, int id, String s, int xr, int cy, int color) {
        s = Lang.tr(s);
        if (s == null || s.isEmpty()) return;
        int w = (width8(id, s) + 128) >> 8;
        drawBase(c, id, s, xr - w, centerBaseY(id, s, cy), color);
    }

    public String ellipsize(int id, String s, int maxW) {
        if (s == null) return "";
        if (width8(id, s) <= maxW * 256) return s;
        Font f = fonts[id];
        Glyph gp = f.get('…');
        String ell = gp != null ? "…" : "";
        int ew = width8(id, ell);
        int n = s.length();
        while (n > 0 && width8(id, s.substring(0, n)) + ew > maxW * 256) n--;
        return s.substring(0, n) + ell;
    }

    public void drawLeftTrunc(Canvas c, int id, String s, int x, int cy, int maxW, int color) {
        s = Lang.tr(s);
        drawLeft(c, id, ellipsize(id, s, maxW), x, cy, color);
    }

    public void drawRightTrunc(Canvas c, int id, String s, int xr, int cy, int maxW, int color) {
        s = Lang.tr(s);
        drawRight(c, id, ellipsize(id, s, maxW), xr, cy, color);
    }
}