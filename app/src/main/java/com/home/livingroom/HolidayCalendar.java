package com.home.livingroom;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;

/**
 * Seasons, holidays, holiday paintings, and window events — direct port of index.html calendar logic.
 */
public final class HolidayCalendar {
    private HolidayCalendar() {}

    private static final String[] SEASONS = {
            "winter", "winter", "spring", "spring", "spring", "summer",
            "summer", "summer", "autumn", "autumn", "autumn", "winter"
    };

    public static String season(Calendar cal, Double lat) {
        int m = cal.get(Calendar.MONTH); // 0..11
        int offset = (lat != null && lat < 0) ? 6 : 0;
        return SEASONS[(m + offset) % 12];
    }

    /** Anonymous Gregorian algorithm for Easter Sunday. Returns [month1Based, day]. */
    public static int[] easterMonthDay(int y) {
        int a = y % 19;
        int b = y / 100;
        int c = y % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31;
        int day = ((h + l - 7 * m + 114) % 31) + 1;
        return new int[]{month, day};
    }

    /** Day of November for US Thanksgiving (4th Thursday). */
    public static int usThanksgivingDay(int y) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, Calendar.NOVEMBER, 1);
        int dow = c.get(Calendar.DAY_OF_WEEK) - 1; // 0=Sun..6=Sat
        return 1 + ((11 - dow) % 7) + 21;
    }

    /** Returns [month1Based, day] for Thanksgiving in US/CA, or null elsewhere. */
    public static int[] thanksgivingMonthDay(int y, String cc) {
        if ("US".equals(cc)) {
            return new int[]{11, usThanksgivingDay(y)};
        }
        if ("CA".equals(cc)) {
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(y, Calendar.OCTOBER, 1);
            int dow = c.get(Calendar.DAY_OF_WEEK) - 1; // 0=Sun..6=Sat
            return new int[]{10, 1 + ((8 - dow) % 7) + 7};
        }
        return null;
    }

    private static boolean isSameMonthDay(Calendar cal, int[] md) {
        return md != null
                && (cal.get(Calendar.MONTH) + 1) == md[0]
                && cal.get(Calendar.DAY_OF_MONTH) == md[1];
    }

    private static boolean isNonGregorianNewYear(String cc) {
        return "IR".equals(cc) || "AF".equals(cc) || "ET".equals(cc);
    }

    /** Holiday corner decoration (in place of the potted plant). */
    public static String holidayDecor(Calendar cal, String cc) {
        int y = cal.get(Calendar.YEAR);
        int m = cal.get(Calendar.MONTH) + 1;
        int day = cal.get(Calendar.DAY_OF_MONTH);

        if (m == 12 || (m == 1 && day == 1)) return "christmas";
        if (m == 2 && day >= 7 && day <= 14) return "valentines";
        if (m == 3 && day >= 10 && day <= 17) return "stpatricks";

        int[] emd = easterMonthDay(y);
        Calendar easterCal = Calendar.getInstance();
        easterCal.clear();
        easterCal.set(y, emd[0] - 1, emd[1]);
        Calendar todayCal = Calendar.getInstance();
        todayCal.clear();
        todayCal.set(y, m - 1, day);
        long toEaster = Math.round((easterCal.getTimeInMillis() - todayCal.getTimeInMillis()) / 86400000.0);
        if (toEaster >= 0 && toEaster <= 7) return "easter";

        if (m == 10) return "halloween";
        if (m == 11 && "US".equals(cc) && day <= usThanksgivingDay(y)) return "harvest";
        return "plant";
    }

    /** Special one-day holiday painting over the fireplace, or null for the seasonal painting. */
    public static String paintingDay(Calendar cal, String cc) {
        int y = cal.get(Calendar.YEAR);
        int m = cal.get(Calendar.MONTH) + 1;
        int day = cal.get(Calendar.DAY_OF_MONTH);

        if (m == 1 && day == 1 && !isNonGregorianNewYear(cc)) return "newyear";
        if (m == 2 && day == 14) return "valentines";
        if (m == 3 && day == 17) return "stpatricks";
        if (isSameMonthDay(cal, easterMonthDay(y))) return "easter";
        if ("US".equals(cc) && m == 7 && day == 4) return "july4";
        if (m == 10 && day == 31) return "halloween";
        if (isSameMonthDay(cal, thanksgivingMonthDay(y, cc))) return "thanksgiving";
        if (m == 12 && day == 25) return "christmas";
        return null;
    }

    /** Window holiday events: 'fireworks', 'newyear', 'santa', 'turkey', 'bunny'. */
    public static Set<String> windowEvents(Calendar cal, String cc) {
        Set<String> ev = new HashSet<>();
        int y = cal.get(Calendar.YEAR);
        int m = cal.get(Calendar.MONTH) + 1;
        int day = cal.get(Calendar.DAY_OF_MONTH);
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);

        if ("US".equals(cc) && m == 7 && day == 4) {
            ev.add("fireworks");
        }
        if (m == 1 && day == 1 && hour == 0 && minute < 5 && !isNonGregorianNewYear(cc)) {
            ev.add("fireworks");
            ev.add("newyear");
        }
        if (m == 12 && (day == 25 || (day == 24 && hour >= 17))) {
            ev.add("santa");
        }
        if (isSameMonthDay(cal, thanksgivingMonthDay(y, cc))) {
            ev.add("turkey");
        }
        if (isSameMonthDay(cal, easterMonthDay(y))) {
            ev.add("bunny");
        }
        return ev;
    }
}
