package io.github.hsdcy.gpsspeed;

/** 日期/星期/农历/节气/星座计算 */
public class Astro {
    public static int daysFromCivil(int y, int m, int d) {
        y -= (m <= 2) ? 1 : 0;
        int era = (y >= 0 ? y : y - 399) / 400;
        int yoe = y - era * 400;
        int doy = (153 * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1;
        int doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        return era * 146097 + doe - 719468;
    }

    public static int[] civilFromDays(int z) {
        z += 719468;
        int era = (z >= 0 ? z : z - 146096) / 146097;
        int doe = z - era * 146097;
        int yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365;
        int y = yoe + era * 400;
        int doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
        int mp = (5 * doy + 2) / 153;
        int d = doy - (153 * mp + 2) / 5 + 1;
        int m = mp + (mp < 10 ? 3 : -9);
        y += (m <= 2) ? 1 : 0;
        return new int[]{y, m, d};
    }

    public static int weekday(int y, int m, int d) {
        int z = daysFromCivil(y, m, d);
        int w = (z + 4) % 7;
        if (w < 0) w += 7;
        return w;
    }

    public static long epochFromCivil(int y, int m, int d, int hh, int mm, int ss) {
        return (long) daysFromCivil(y, m, d) * 86400L + hh * 3600L + mm * 60L + ss;
    }

    private static final int[] LUNAR_INFO = {
        0x04bd8,0x04ae0,0x0a570,0x054d5,0x0d260,0x0d950,0x16554,0x056a0,0x09ad0,0x055d2,
        0x04ae0,0x0a5b6,0x0a4d0,0x0d250,0x1d255,0x0b540,0x0d6a0,0x0ada2,0x095b0,0x14977,
        0x04970,0x0a4b0,0x0b4b5,0x06a50,0x06d40,0x1ab54,0x02b60,0x09570,0x052f2,0x04970,
        0x06566,0x0d4a0,0x0ea50,0x06e95,0x05ad0,0x02b60,0x186e3,0x092e0,0x1c8d7,0x0c950,
        0x0d4a0,0x1d8a6,0x0b550,0x056a0,0x1a5b4,0x025d0,0x092d0,0x0d2b2,0x0a950,0x0b557,
        0x06ca0,0x0b550,0x15355,0x04da0,0x0a5b0,0x14573,0x052b0,0x0a9a8,0x0e950,0x06aa0,
        0x0aea6,0x0ab50,0x04b60,0x0aae4,0x0a570,0x05260,0x0f263,0x0d950,0x05b57,0x056a0,
        0x096d0,0x04dd5,0x04ad0,0x0a4d0,0x0d4d4,0x0d250,0x0d558,0x0b540,0x0b6a0,0x195a6,
        0x095b0,0x049b0,0x0a974,0x0a4b0,0x0b27a,0x06a50,0x06d40,0x0af46,0x0ab60,0x09570,
        0x04af5,0x04970,0x064b0,0x074a3,0x0ea50,0x06b58,0x05ac0,0x0ab60,0x096d5,0x092e0,
        0x0c960,0x0d954,0x0d4a0,0x0da50,0x07552,0x056a0,0x0abb7,0x025d0,0x092d0,0x0cab5,
        0x0a950,0x0b4a0,0x0baa4,0x0ad50,0x055d9,0x04ba0,0x0a5b0,0x15176,0x052b0,0x0a930,
        0x07954,0x06aa0,0x0ad50,0x05b52,0x04b60,0x0a6e6,0x0a4e0,0x0d260,0x0ea65,0x0d530,
        0x05aa0,0x076a3,0x096d0,0x04afb,0x04ad0,0x0a4d0,0x1d0b6,0x0d250,0x0d520,0x0dd45,
        0x0b5a0,0x056d0,0x055b2,0x049b0,0x0a577,0x0a4b0,0x0aa50,0x1b255,0x06d20,0x0ada0,
        0x14b63,0x09370,0x049f8,0x04970,0x064b0,0x168a6,0x0ea50,0x06b20,0x1a6c4,0x0aae0,
        0x0a2e0,0x0d2e3,0x0c960,0x0d557,0x0d4a0,0x0da50,0x05d55,0x056a0,0x0a6d0,0x055d4,
        0x052d0,0x0a9b8,0x0a950,0x0b4a0,0x0b6a6,0x0ad50,0x055a0,0x0aba4,0x0a5b0,0x052b0,
        0x0b273,0x06930,0x07337,0x06aa0,0x0ad50,0x14b55,0x04b60,0x0a570,0x054e4,0x0d160,
        0x0e968,0x0d520,0x0daa0,0x16aa6,0x056d0,0x04ae0,0x0a9d4,0x0a2d0,0x0d150,0x0f252,
        0x0d520
    };

    private static int lunarLeapMonth(int y) { return LUNAR_INFO[y - 1900] & 0xf; }
    private static int lunarLeapDays(int y) {
        if (lunarLeapMonth(y) != 0) return (LUNAR_INFO[y - 1900] & 0x10000) != 0 ? 30 : 29;
        return 0;
    }
    private static int lunarMonthDays(int y, int m) { return (LUNAR_INFO[y - 1900] & (0x10000 >> m)) != 0 ? 30 : 29; }
    private static int lunarYearDays(int y) {
        int sum = 348;
        for (int i = 0x8000; i > 0x8; i >>= 1) sum += (LUNAR_INFO[y - 1900] & i) != 0 ? 1 : 0;
        return sum + lunarLeapDays(y);
    }

    /** 公历 -> 农历：返回 {ly, lm, ld, leap}，超范围返回 null */
    public static int[] solarToLunar(int y, int m, int d) {
        if (y < 1900 || y > 2100) return null;
        int offset = daysFromCivil(y, m, d) - daysFromCivil(1900, 1, 31);
        int lYear = 1900;
        while (lYear < 2101 && offset >= lunarYearDays(lYear)) {
            offset -= lunarYearDays(lYear);
            lYear++;
        }
        if (lYear > 2100 || offset < 0) return null;
        int isLeap = 0, lp = lunarLeapMonth(lYear);
        int lMonth = 1, temp = 0, i;
        for (i = 1; i < 13 && offset > 0; i++) {
            if (lp > 0 && i == lp + 1 && isLeap == 0) {
                --i;
                isLeap = 1;
                temp = lunarLeapDays(lYear);
            } else {
                temp = lunarMonthDays(lYear, i);
            }
            if (isLeap != 0 && i == lp + 1) isLeap = 0;
            offset -= temp;
        }
        if (offset == 0 && lp > 0 && i == lp + 1) {
            if (isLeap != 0) isLeap = 0;
            else { isLeap = 1; --i; }
        }
        if (offset < 0) { offset += temp; --i; }
        lMonth = i;
        int lDay = offset + 1;
        return new int[]{lYear, lMonth, lDay, isLeap};
    }

    private static final String[] TERM_NAMES = {
        "小寒","大寒","立春","雨水","惊蛰","春分","清明","谷雨","立夏","小满","芒种","夏至",
        "小暑","大暑","立秋","处暑","白露","秋分","寒露","霜降","立冬","小雪","大雪","冬至"
    };
    private static final double[] TERM_C21 = {
        5.4055, 20.12, 3.87, 18.73, 5.63, 20.646, 4.81, 20.1, 5.52, 21.04, 5.678, 21.37,
        7.108, 22.83, 7.5, 23.13, 7.646, 23.042, 8.318, 23.438, 7.438, 22.36, 7.18, 21.94
    };
    private static final double[] TERM_C20 = {
        6.11, 20.84, 4.6295, 19.4599, 6.3826, 21.4155, 5.59, 20.888, 6.318, 21.86, 6.5, 22.2,
        7.928, 23.65, 8.35, 23.95, 8.44, 23.822, 9.098, 24.218, 8.218, 23.08, 7.9, 22.6
    };

    public static int termDay(int year, int n) {
        int Y = year % 100;
        int month = n / 2 + 1;
        double C = (year >= 2000) ? TERM_C21[n] : TERM_C20[n];
        int sub;
        if (year >= 2000) {
            if (Y == 0) sub = (month >= 3) ? 0 : -1;
            else if (Y % 4 == 0 && month >= 3) sub = Y / 4;
            else sub = (Y - 1) / 4;
        } else sub = Y / 4;
        return (int) (Y * 0.2422 + C) - sub;
    }

    public static String solarTermName(int y, int m, int d) {
        int best = -1;
        for (int n = 0; n < 24; n++) {
            int tm = n / 2 + 1;
            int td = termDay(y, n);
            if (tm < m || (tm == m && td <= d)) best = n;
        }
        if (best < 0) best = 23;
        return TERM_NAMES[best];
    }

    public static String constellation(int m, int d) {
        final int[] cut = {20, 19, 21, 20, 21, 22, 23, 23, 23, 24, 23, 22};
        final String[] names = {"摩羯座","水瓶座","双鱼座","白羊座","金牛座","双子座",
                                "巨蟹座","狮子座","处女座","天秤座","天蝎座","射手座"};
        if (m < 1 || m > 12) return names[0];
        int idx = (d < cut[m - 1]) ? (m - 1) : (m % 12);
        return names[idx];
    }

    /** 农历日期中文（如：冬月十三 / 腊月廿八 / 闰六月十五） */
    public static String formatLunar(int y, int m, int d) {
        final String[] MON = {"正","二","三","四","五","六","七","八","九","十","冬","腊"};
        final String[] NUM = {"","一","二","三","四","五","六","七","八","九"};
        int[] r = solarToLunar(y, m, d);
        if (r == null) return "";
        int leap = r[3], lm = r[1], ld = r[2];
        String day;
        if (ld == 10) day = "初十";
        else if (ld == 20) day = "二十";
        else if (ld == 30) day = "三十";
        else if (ld < 10) day = "初" + NUM[ld];
        else if (ld < 20) day = "十" + NUM[ld - 10];
        else if (ld < 30) day = "廿" + NUM[ld - 20];
        else day = "";
        return (leap != 0 ? "闰" : "") + MON[lm - 1] + "月" + day;
    }
}