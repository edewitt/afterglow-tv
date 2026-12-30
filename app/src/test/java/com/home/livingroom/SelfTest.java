package com.home.livingroom;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Dependency-free self-test mirroring the original index.html#selftest checks plus cross-midnight
 * solar/timezone edge cases. Run with: ./gradlew selfTest (or .\gradlew.bat selfTest on Windows)
 */
public final class SelfTest {
    private static int passed = 0;

    private static Calendar cal(int y, int m, int d, int h, int mi) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m - 1, d, h, mi, 0);
        return c;
    }

    private static String md(int y, int[] md) {
        return md == null ? null : (y + "-" + md[0] + "-" + md[1]);
    }

    private static String ev(Calendar c, String cc) {
        Set<String> s = HolidayCalendar.windowEvents(c, cc);
        List<String> list = new ArrayList<>(s);
        Collections.sort(list);
        return String.join(",", list);
    }

    private static void eq(String name, Object got, Object want) {
        boolean ok = (got == null && want == null) || (got != null && got.equals(want));
        if (!ok) {
            throw new AssertionError("FAIL [" + name + "]: got=" + got + ", want=" + want);
        }
        passed++;
    }

    private static void check(String name, boolean cond) {
        if (!cond) {
            throw new AssertionError("FAIL [" + name + "]");
        }
        passed++;
    }

    public static void main(String[] args) {
        // Holiday paintings (day-only + country rules)
        eq("painting: Halloween Oct 31", HolidayCalendar.paintingDay(cal(2026, 10, 31, 12, 0), "GB"), "halloween");
        eq("painting: not Oct 30", HolidayCalendar.paintingDay(cal(2026, 10, 30, 12, 0), "GB"), null);
        eq("painting: Christmas Dec 25", HolidayCalendar.paintingDay(cal(2026, 12, 25, 12, 0), "GB"), "christmas");
        eq("painting: not Dec 24", HolidayCalendar.paintingDay(cal(2026, 12, 24, 12, 0), "GB"), null);
        eq("painting: not Dec 26", HolidayCalendar.paintingDay(cal(2026, 12, 26, 12, 0), "GB"), null);
        eq("painting: New Year US", HolidayCalendar.paintingDay(cal(2027, 1, 1, 18, 0), "US"), "newyear");
        eq("painting: not New Year IR", HolidayCalendar.paintingDay(cal(2027, 1, 1, 18, 0), "IR"), null);
        eq("painting: July 4 US", HolidayCalendar.paintingDay(cal(2026, 7, 4, 12, 0), "US"), "july4");
        eq("painting: not July 4 GB", HolidayCalendar.paintingDay(cal(2026, 7, 4, 12, 0), "GB"), null);
        eq("painting: US Thanksgiving", HolidayCalendar.paintingDay(cal(2026, 11, 26, 12, 0), "US"), "thanksgiving");
        eq("painting: CA Thanksgiving", HolidayCalendar.paintingDay(cal(2026, 10, 12, 12, 0), "CA"), "thanksgiving");
        eq("painting: not US Thanksgiving in CA", HolidayCalendar.paintingDay(cal(2026, 11, 26, 12, 0), "CA"), null);
        eq("painting: Easter Sunday", HolidayCalendar.paintingDay(cal(2026, 4, 5, 12, 0), "GB"), "easter");
        eq("painting: not Easter Eve", HolidayCalendar.paintingDay(cal(2026, 4, 4, 12, 0), "GB"), null);
        eq("painting: Valentine's", HolidayCalendar.paintingDay(cal(2026, 2, 14, 12, 0), "GB"), "valentines");
        eq("painting: St Patrick's", HolidayCalendar.paintingDay(cal(2026, 3, 17, 12, 0), "GB"), "stpatricks");
        eq("painting: not Mar 16", HolidayCalendar.paintingDay(cal(2026, 3, 16, 12, 0), "GB"), null);

        // Easter & Thanksgiving dates
        eq("Easter 2024", md(2024, HolidayCalendar.easterMonthDay(2024)), "2024-3-31");
        eq("Easter 2025", md(2025, HolidayCalendar.easterMonthDay(2025)), "2025-4-20");
        eq("Easter 2026", md(2026, HolidayCalendar.easterMonthDay(2026)), "2026-4-5");
        eq("US Thanksgiving 2026", md(2026, HolidayCalendar.thanksgivingMonthDay(2026, "US")), "2026-11-26");
        eq("CA Thanksgiving 2026", md(2026, HolidayCalendar.thanksgivingMonthDay(2026, "CA")), "2026-10-12");
        eq("no Thanksgiving GB", HolidayCalendar.thanksgivingMonthDay(2026, "GB"), null);

        // Window events
        eq("New Year 12:00 AM", ev(cal(2027, 1, 1, 0, 0), "US"), "fireworks,newyear");
        eq("New Year 12:04 AM", ev(cal(2027, 1, 1, 0, 4), "GB"), "fireworks,newyear");
        eq("New Year over 12:05", ev(cal(2027, 1, 1, 0, 5), "US"), "");
        eq("Not yet 11:59 PM", ev(cal(2026, 12, 31, 23, 59), "US"), "");
        eq("No New Year IR", ev(cal(2027, 1, 1, 0, 1), "IR"), "");
        eq("July 4th US", ev(cal(2026, 7, 4, 21, 0), "US"), "fireworks");
        eq("No July 4th GB", ev(cal(2026, 7, 4, 21, 0), "GB"), "");
        eq("US turkey", ev(cal(2026, 11, 26, 12, 0), "US"), "turkey");
        eq("CA turkey", ev(cal(2026, 10, 12, 12, 0), "CA"), "turkey");
        eq("No US turkey CA", ev(cal(2026, 11, 26, 12, 0), "CA"), "");
        eq("Easter bunny", ev(cal(2026, 4, 5, 12, 0), "GB"), "bunny");
        eq("Santa Eve 6 PM", ev(cal(2026, 12, 24, 18, 0), "GB"), "santa");
        eq("No Santa Eve 4 PM", ev(cal(2026, 12, 24, 16, 0), "GB"), "");
        eq("Santa Christmas Day", ev(cal(2026, 12, 25, 9, 0), "GB"), "santa");

        // Holiday corner decor
        eq("Christmas decor Dec 1", HolidayCalendar.holidayDecor(cal(2026, 12, 1, 12, 0), "US"), "christmas");
        eq("Christmas decor Jan 1", HolidayCalendar.holidayDecor(cal(2027, 1, 1, 12, 0), "US"), "christmas");
        eq("No Christmas decor Jan 2", HolidayCalendar.holidayDecor(cal(2027, 1, 2, 12, 0), "US"), "plant");
        eq("Plant Jan 7", HolidayCalendar.holidayDecor(cal(2027, 1, 7, 12, 0), "US"), "plant");
        eq("Halloween Oct 31", HolidayCalendar.holidayDecor(cal(2026, 10, 31, 12, 0), "US"), "halloween");
        eq("Easter week", HolidayCalendar.holidayDecor(cal(2026, 3, 29, 12, 0), "GB"), "easter");

        // Sun times parsing (normal, polar, negative-wrap timezone shift)
        int[] norm = WeatherService.parseSunTimes("2026-12-29T07:20", "2026-12-29T16:43", 33780, -360, -360);
        eq("sun times normal", norm[0] + "," + norm[1], "440,1003");
        int[] mid = WeatherService.parseSunTimes("2026-06-21T00:00", "2026-06-22T00:00", 86400, 0, 0);
        eq("midnight sun", mid[0] + "," + mid[1], "-60,1500");
        int[] polar = WeatherService.parseSunTimes("2026-12-29T00:00", "2026-12-29T00:00", 0, 0, 0);
        eq("polar night", polar[0] + "," + polar[1], "1500,1500");
        int[] negShift = WeatherService.parseSunTimes("2026-06-21T01:00", "2026-06-21T13:00", 43200, -720, 840);
        check("negative shift stays in 0..1439", negShift[0] == 1380 && negShift[1] == 660);

        // Solar state: normal day & cross-midnight remote timezone (Chicago TV viewing Tokyo: sr=950, ss=97)
        float[] noon = WeatherService.computeSolarState(720f, 440f, 1003f);
        check("normal noon is full day", noon[0] > 0.99f && noon[2] > 0.4f && noon[2] < 0.6f);
        float[] tokyoNoonOnChicagoClock = WeatherService.computeSolarState(1200f, 950f, 97f);
        check("cross-midnight Tokyo noon is full day", tokyoNoonOnChicagoClock[0] > 0.99f && tokyoNoonOnChicagoClock[2] > 0f);
        float[] tokyoAfternoonOnChicagoClock = WeatherService.computeSolarState(30f, 950f, 97f);
        check("cross-midnight Tokyo afternoon (00:30 local) is full day", tokyoAfternoonOnChicagoClock[0] > 0.99f);
        float[] tokyoMidnightOnChicagoClock = WeatherService.computeSolarState(540f, 950f, 97f);
        check("cross-midnight Tokyo midnight (09:00 local) is night", tokyoMidnightOnChicagoClock[0] < 0.01f && tokyoMidnightOnChicagoClock[3] > 0.4f);

        // Scenery parsing
        String[] sc1 = Config.parseScenery("city-mountains");
        eq("scenery city-mountains", sc1[0] + "," + sc1[1], "city,mountains");
        String[] sc2 = Config.parseScenery("suburbs hills");
        eq("scenery suburbs hills", sc2[0] + "," + sc2[1], "suburbs,hills");
        String[] sc3 = Config.parseScenery("fields");
        eq("scenery fields default far", sc3[0] + "," + sc3[1], "fields,flat");
        eq("scenery null", Config.parseScenery(null), null);

        // Temperature unit conversion & hemisphere seasons
        eq("temp 0C to F", WeatherService.toDisplayTemp(0.0, true), 32);
        eq("temp 22.2C to F", WeatherService.toDisplayTemp(22.2, true), 72);
        eq("temp 22.2C to C", WeatherService.toDisplayTemp(22.2, false), 22);
        eq("season Jan north", HolidayCalendar.season(cal(2026, 1, 15, 12, 0), 41.88), "winter");
        eq("season Jan south", HolidayCalendar.season(cal(2026, 1, 15, 12, 0), -33.87), "summer");

        System.out.println("SELFTEST PASS: " + passed + " checks");
    }
}
