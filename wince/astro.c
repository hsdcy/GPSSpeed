/* astro.c - 日期/星期/农历/节气/星座 计算（纯整数/整数公式，无外部依赖） */
#include "gpsspeed.h"

/* ---------- 公历日数（1970-01-01 为 0） ---------- */
int Astro_DaysFromCivil(int y, int m, int d)
{
    int era, yoe, doy, doe;
    y -= (m <= 2);
    era = (y >= 0 ? y : y - 399) / 400;
    yoe = y - era * 400;                              /* [0, 399] */
    doy = (153 * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1; /* [0, 365] */
    doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;       /* [0, 146096] */
    return era * 146097 + doe - 719468;
}

void Astro_CivilFromDays(int z, int *yy, int *mm, int *dd)
{
    int era, doe, yoe, y, doy, mp, d, m;
    z += 719468;
    era = (z >= 0 ? z : z - 146096) / 146097;
    doe = z - era * 146097;
    yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365;
    y = yoe + era * 400;
    doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    mp = (5 * doy + 2) / 153;
    d = doy - (153 * mp + 2) / 5 + 1;
    m = mp + (mp < 10 ? 3 : -9);
    y += (m <= 2);
    *yy = y; *mm = m; *dd = d;
}

int Astro_Weekday(int y, int m, int d)
{
    int z = Astro_DaysFromCivil(y, m, d);
    int w = (z + 4) % 7;
    if (w < 0) w += 7;
    return w; /* 0=周日 */
}

long Astro_EpochFromCivil(int y, int m, int d, int hh, int mm, int ss)
{
    return (long)Astro_DaysFromCivil(y, m, d) * 86400L + hh * 3600L + mm * 60L + ss;
}

/* ---------- 农历（1900-2100，经典 lunarInfo 表） ---------- */
static const unsigned int lunarInfo[201] = {
    0x04bd8,0x04ae0,0x0a570,0x054d5,0x0d260,0x0d950,0x16554,0x056a0,0x09ad0,0x055d2,/*1900-1909*/
    0x04ae0,0x0a5b6,0x0a4d0,0x0d250,0x1d255,0x0b540,0x0d6a0,0x0ada2,0x095b0,0x14977,/*1910-1919*/
    0x04970,0x0a4b0,0x0b4b5,0x06a50,0x06d40,0x1ab54,0x02b60,0x09570,0x052f2,0x04970,/*1920-1929*/
    0x06566,0x0d4a0,0x0ea50,0x06e95,0x05ad0,0x02b60,0x186e3,0x092e0,0x1c8d7,0x0c950,/*1930-1939*/
    0x0d4a0,0x1d8a6,0x0b550,0x056a0,0x1a5b4,0x025d0,0x092d0,0x0d2b2,0x0a950,0x0b557,/*1940-1949*/
    0x06ca0,0x0b550,0x15355,0x04da0,0x0a5b0,0x14573,0x052b0,0x0a9a8,0x0e950,0x06aa0,/*1950-1959*/
    0x0aea6,0x0ab50,0x04b60,0x0aae4,0x0a570,0x05260,0x0f263,0x0d950,0x05b57,0x056a0,/*1960-1969*/
    0x096d0,0x04dd5,0x04ad0,0x0a4d0,0x0d4d4,0x0d250,0x0d558,0x0b540,0x0b6a0,0x195a6,/*1970-1979*/
    0x095b0,0x049b0,0x0a974,0x0a4b0,0x0b27a,0x06a50,0x06d40,0x0af46,0x0ab60,0x09570,/*1980-1989*/
    0x04af5,0x04970,0x064b0,0x074a3,0x0ea50,0x06b58,0x05ac0,0x0ab60,0x096d5,0x092e0,/*1990-1999*/
    0x0c960,0x0d954,0x0d4a0,0x0da50,0x07552,0x056a0,0x0abb7,0x025d0,0x092d0,0x0cab5,/*2000-2009*/
    0x0a950,0x0b4a0,0x0baa4,0x0ad50,0x055d9,0x04ba0,0x0a5b0,0x15176,0x052b0,0x0a930,/*2010-2019*/
    0x07954,0x06aa0,0x0ad50,0x05b52,0x04b60,0x0a6e6,0x0a4e0,0x0d260,0x0ea65,0x0d530,/*2020-2029*/
    0x05aa0,0x076a3,0x096d0,0x04afb,0x04ad0,0x0a4d0,0x1d0b6,0x0d250,0x0d520,0x0dd45,/*2030-2039*/
    0x0b5a0,0x056d0,0x055b2,0x049b0,0x0a577,0x0a4b0,0x0aa50,0x1b255,0x06d20,0x0ada0,/*2040-2049*/
    0x14b63,0x09370,0x049f8,0x04970,0x064b0,0x168a6,0x0ea50,0x06b20,0x1a6c4,0x0aae0,/*2050-2059*/
    0x0a2e0,0x0d2e3,0x0c960,0x0d557,0x0d4a0,0x0da50,0x05d55,0x056a0,0x0a6d0,0x055d4,/*2060-2069*/
    0x052d0,0x0a9b8,0x0a950,0x0b4a0,0x0b6a6,0x0ad50,0x055a0,0x0aba4,0x0a5b0,0x052b0,/*2070-2079*/
    0x0b273,0x06930,0x07337,0x06aa0,0x0ad50,0x14b55,0x04b60,0x0a570,0x054e4,0x0d160,/*2080-2089*/
    0x0e968,0x0d520,0x0daa0,0x16aa6,0x056d0,0x04ae0,0x0a9d4,0x0a2d0,0x0d150,0x0f252,/*2090-2099*/
    0x0d520 /*2100*/
};

static int lunarLeapMonth(int y)
{
    return (int)(lunarInfo[y - 1900] & 0xf);
}

static int lunarLeapDays(int y)
{
    if (lunarLeapMonth(y))
        return (lunarInfo[y - 1900] & 0x10000) ? 30 : 29;
    return 0;
}

static int lunarMonthDays(int y, int m)
{
    return (lunarInfo[y - 1900] & (0x10000 >> m)) ? 30 : 29;
}

static int lunarYearDays(int y)
{
    int i, sum = 348;
    for (i = 0x8000; i > 0x8; i >>= 1)
        sum += (lunarInfo[y - 1900] & i) ? 1 : 0;
    return sum + lunarLeapDays(y);
}

/* 公历 -> 农历；返回 0 成功，-1 超出范围 */
int Astro_SolarToLunar(int y, int m, int d, int *ly, int *lm, int *ld, int *leap)
{
    int offset, i, temp, lYear, lMonth, isLeap, lDay;
    if (y < 1900 || y > 2100)
        return -1;
    offset = Astro_DaysFromCivil(y, m, d) - Astro_DaysFromCivil(1900, 1, 31);
    lYear = 1900;
    while (lYear < 2101 && offset >= lunarYearDays(lYear)) {
        offset -= lunarYearDays(lYear);
        lYear++;
    }
    if (lYear > 2100 || offset < 0)
        return -1;
    isLeap = 0;
    { int lp = lunarLeapMonth(lYear); lMonth = 1; i = 1; temp = 0;
      for (i = 1; i < 13 && offset > 0; i++) {
          if (lp > 0 && i == lp + 1 && !isLeap) {
              --i; isLeap = 1; temp = lunarLeapDays(lYear);
          } else {
              temp = lunarMonthDays(lYear, i);
          }
          if (isLeap && i == lp + 1) isLeap = 0;
          offset -= temp;
      }
      if (offset == 0 && lp > 0 && i == lp + 1) {
          if (isLeap) isLeap = 0;
          else { isLeap = 1; --i; }
      }
      if (offset < 0) { offset += temp; --i; }
      lMonth = i; lDay = offset + 1;
      *ly = lYear; *lm = lMonth; *ld = lDay; *leap = isLeap;
    }
    return 0;
}

/* ---------- 二十四节气 ---------- */
static const wchar_t *const TERM_NAMES[24] = {
    L"小寒", L"大寒", L"立春", L"雨水", L"惊蛰", L"春分",
    L"清明", L"谷雨", L"立夏", L"小满", L"芒种", L"夏至",
    L"小暑", L"大暑", L"立秋", L"处暑", L"白露", L"秋分",
    L"寒露", L"霜降", L"立冬", L"小雪", L"大雪", L"冬至"
};
/* 21世纪、20世纪“寿星公式”常数 */
static const double TERM_C21[24] = {
    5.4055, 20.12, 3.87, 18.73, 5.63, 20.646,
    4.81, 20.1, 5.52, 21.04, 5.678, 21.37,
    7.108, 22.83, 7.5, 23.13, 7.646, 23.042,
    8.318, 23.438, 7.438, 22.36, 7.18, 21.94
};
static const double TERM_C20[24] = {
    6.11, 20.84, 4.6295, 19.4599, 6.3826, 21.4155,
    5.59, 20.888, 6.318, 21.86, 6.5, 22.2,
    7.928, 23.65, 8.35, 23.95, 8.44, 23.822,
    9.098, 24.218, 8.218, 23.08, 7.9, 22.6
};

int Astro_TermDay(int year, int n)
{
    int Y = year % 100;
    int month = n / 2 + 1;
    double C = (year >= 2000) ? TERM_C21[n] : TERM_C20[n];
    int sub;
    if (year >= 2000) {
        if (Y == 0)
            sub = (month >= 3) ? 0 : -1;
        else if (Y % 4 == 0 && month >= 3)
            sub = Y / 4;          /* 闰年 3 月以后（含 2/29） */
        else
            sub = (Y - 1) / 4;
    } else {
        sub = Y / 4;
    }
    return (int)(Y * 0.2422 + C) - sub;
}

static int termDay(int year, int n)
{
    return Astro_TermDay(year, n);
}

/* 返回给定日期所属的节气名称（如 12月19日 -> 大雪） */
const wchar_t *Astro_SolarTermName(int y, int m, int d)
{
    int n, tm, td, best = -1, bestM = 0, bestD = 0, by = y;
    for (n = 0; n < 24; n++) {
        tm = n / 2 + 1;
        td = termDay(y, n);
        if (tm < m || (tm == m && td <= d)) {
            best = n; bestM = tm; bestD = td;
        }
    }
    if (best < 0) {
        /* 1月1日~小寒前：属于上一年冬至 */
        by = y - 1;
        best = 23;
        bestM = 12; bestD = termDay(by, 23);
    }
    (void)bestM; (void)bestD;
    return TERM_NAMES[best];
}

const wchar_t *Astro_Constellation(int m, int d)
{
    static const int cut[12] = { 20, 19, 21, 20, 21, 22, 23, 23, 23, 24, 23, 22 };
    static const wchar_t *const names[12] = {
        L"摩羯座", L"水瓶座", L"双鱼座", L"白羊座", L"金牛座", L"双子座",
        L"巨蟹座", L"狮子座", L"处女座", L"天秤座", L"天蝎座", L"射手座"
    };
    int idx;
    if (m < 1 || m > 12) return names[0];
    idx = (d < cut[m - 1]) ? (m - 1) : (m % 12);
    return names[idx];
}