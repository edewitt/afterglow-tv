package com.home.livingroom;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Fetches IP geolocation, Open-Meteo weather & sunrise/sunset, elevation/population scenery,
 * and town search results off the main thread.
 */
public final class WeatherService {

    public interface Listener {
        void onWeatherUpdated();
    }

    public interface TownSearchCallback {
        void onResults(List<TownOption> results);
    }

    public static final class TownOption {
        public final String label;
        public final String sub;
        public final PrefsStore.Town town; // null for Automatic or "No towns found"
        public final boolean isAuto;

        public TownOption(String label, String sub, PrefsStore.Town town, boolean isAuto) {
            this.label = label;
            this.sub = sub;
            this.town = town;
            this.isAuto = isAuto;
        }
    }

    public static final class Environment {
        public final Calendar cal;
        public final float day;
        public final float dusk;
        public final float sunF;
        public final float moonF;
        public final String season;
        public final boolean raining;
        public final float cloud;
        public final int snowN;
        public final boolean snowGround;
        public final float lightF;
        public final Set<String> events;
        public final String country;
        public final String holidayDecor;
        public final String paintingTheme;
        public final Boolean fireOut;
        public final float timeSpeed;

        public Environment(Calendar cal, float day, float dusk, float sunF, float moonF,
                           String season, boolean raining, float cloud, int snowN,
                           boolean snowGround, float lightF, Set<String> events, String country,
                           String holidayDecor, String paintingTheme, Boolean fireOut, float timeSpeed) {
            this.cal = cal;
            this.day = day;
            this.dusk = dusk;
            this.sunF = sunF;
            this.moonF = moonF;
            this.season = season;
            this.raining = raining;
            this.cloud = cloud;
            this.snowN = snowN;
            this.snowGround = snowGround;
            this.lightF = lightF;
            this.events = events;
            this.country = country;
            this.holidayDecor = holidayDecor;
            this.paintingTheme = paintingTheme;
            this.fireOut = fireOut;
            this.timeSpeed = timeSpeed;
        }
    }

    public final PreviewOverrides overrides = new PreviewOverrides();
    private final PrefsStore prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Listener listener;

    // Live state (volatile/synchronized via main thread writes)
    public volatile Double lat = Config.LAT;
    public volatile Double lon = Config.LON;
    public volatile String city = null;
    public volatile String locCountry = null;

    public volatile Integer wxCode = null;
    public volatile Double snowDepth = null;
    public volatile Integer sunriseMins = null;
    public volatile Integer sunsetMins = null;
    public volatile Double tempC = null;

    public volatile String sceneNear = "suburbs";
    public volatile String sceneFar = "flat";
    private volatile Double sceneLat = null;
    private volatile Double sceneLon = null;

    private final Runnable weatherRetryTask = this::fetchWeather;
    private final Runnable sceneryRetryTask = this::findScenery;

    public WeatherService(PrefsStore prefs, Listener listener) {
        this.prefs = prefs;
        this.listener = listener;
        // Hydrate cached location and scenery immediately so frame 1 is accurate even offline
        PrefsStore.Town town = prefs.getTown();
        if (Config.LAT == null && town != null) {
            lat = town.lat;
            lon = town.lon;
            city = town.name;
            locCountry = town.country;
        } else if (Config.LAT == null) {
            PrefsStore.CachedLocation c = prefs.getCachedLocation();
            if (c != null) {
                lat = c.lat;
                lon = c.lon;
                city = c.city;
                locCountry = c.country;
            }
        }
        if (Config.SCENERY != null) {
            applySceneryString(Config.SCENERY);
        } else {
            PrefsStore.CachedScenery cs = prefs.getCachedScenery();
            if (cs != null) {
                sceneNear = cs.near;
                sceneFar = cs.far;
                if (System.currentTimeMillis() - cs.at < 30L * 86400_000L) {
                    sceneLat = cs.lat;
                    sceneLon = cs.lon;
                }
            }
        }
    }

    public void start() {
        fetchWeather();
        findScenery();
    }

    public void destroy() {
        main.removeCallbacksAndMessages(null);
        io.shutdownNow();
    }

    public String getCountry() {
        if (overrides.country != null && !overrides.country.isEmpty()) {
            return overrides.country;
        }
        if (Config.COUNTRY != null && !Config.COUNTRY.isEmpty()) {
            return Config.COUNTRY.toUpperCase(Locale.US);
        }
        if (locCountry != null && !locCountry.isEmpty()) {
            return locCountry.toUpperCase(Locale.US);
        }
        String c = Locale.getDefault().getCountry();
        return c != null ? c.toUpperCase(Locale.US) : "";
    }

    public String displayCity() {
        return overrides.city != null ? overrides.city : city;
    }

    public Integer displayCode() {
        return overrides.code != null ? overrides.code : wxCode;
    }

    static int toDisplayTemp(double celsius, boolean fahrenheit) {
        return (int) Math.round(fahrenheit ? (celsius * 9.0 / 5.0 + 32.0) : celsius);
    }

    public Integer displayTemp() {
        if (overrides.temp != null) return overrides.temp;
        Double c = tempC;
        if (c == null) return null;
        String unitPref = prefs.getUnit();
        boolean f = "auto".equals(unitPref) ? usesFahrenheit() : "F".equals(unitPref);
        return toDisplayTemp(c, f);
    }

    public boolean isDateOverridden() {
        return overrides.month != null || overrides.day != null || overrides.year != null;
    }

    private int[] estimatedSunTimes(Calendar cal) {
        Double effLat = overrides.lat != null ? overrides.lat : lat;
        int doy = cal.get(Calendar.DAY_OF_YEAR) - 1;
        float hemi = (effLat != null && effLat < 0) ? -1f : 1f;
        float dayLen = (float) (720.0 + 180.0 * Math.cos((doy - 172.0) / 365.0 * Math.PI * 2.0) * hemi);
        return new int[]{Math.round(750f - dayLen / 2f), Math.round(750f + dayLen / 2f)};
    }

    public Integer displaySunriseMins() {
        if (!isDateOverridden() && sunriseMins != null) return sunriseMins;
        return estimatedSunTimes(currentCalendar())[0];
    }

    public Integer displaySunsetMins() {
        if (!isDateOverridden() && sunsetMins != null) return sunsetMins;
        return estimatedSunTimes(currentCalendar())[1];
    }

    public Calendar currentCalendar() {
        Calendar cal = Calendar.getInstance();
        if (overrides.year != null) cal.set(Calendar.YEAR, overrides.year);
        if (overrides.month != null) {
            cal.set(Calendar.DAY_OF_MONTH, 1);
            cal.set(Calendar.MONTH, Math.max(0, Math.min(11, overrides.month - 1)));
            int maxD = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
            int d = overrides.day != null ? overrides.day : 15;
            cal.set(Calendar.DAY_OF_MONTH, Math.max(1, Math.min(maxD, d)));
        } else if (overrides.day != null) {
            int maxD = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
            cal.set(Calendar.DAY_OF_MONTH, Math.max(1, Math.min(maxD, overrides.day)));
        }
        if (overrides.hour != null) {
            float h = overrides.hour;
            int hi = ((int) Math.floor(h)) % 24;
            if (hi < 0) hi += 24;
            int mi = Math.round((h - (float) Math.floor(h)) * 60f);
            if (mi >= 60) { mi = 0; hi = (hi + 1) % 24; }
            cal.set(Calendar.HOUR_OF_DAY, hi);
            cal.set(Calendar.MINUTE, mi);
            cal.set(Calendar.SECOND, 0);
        }
        return cal;
    }

    public boolean usesFahrenheit() {
        String cc = getCountry();
        return "US".equals(cc) || "LR".equals(cc) || "MM".equals(cc);
    }

    public String effectiveNear() {
        if (overrides.sceneNear != null) return overrides.sceneNear;
        String n = prefs.getNear();
        return "auto".equals(n) ? sceneNear : n;
    }

    public String effectiveFar() {
        if (overrides.sceneFar != null) return overrides.sceneFar;
        String f = prefs.getFar();
        return "auto".equals(f) ? sceneFar : f;
    }

    public void applySceneryString(String str) {
        String[] parsed = Config.parseScenery(str);
        if (parsed == null) return;
        if (parsed[0] != null) sceneNear = parsed[0];
        sceneFar = parsed[1];
    }

    public void fetchWeather() {
        if (io.isShutdown()) return;
        main.removeCallbacks(weatherRetryTask);
        io.execute(() -> {
            try {
                boolean previewLoc = overrides.lat != null && overrides.lon != null;
                double qLat, qLon;
                if (previewLoc) {
                    qLat = overrides.lat;
                    qLon = overrides.lon;
                } else {
                    if (!locateSync()) throw new IllegalStateException("no location");
                    qLat = lat;
                    qLon = lon;
                }
                if (sceneLat == null || sceneLon == null
                        || sceneLat != qLat || sceneLon != qLon) {
                    findScenery();
                }
                String url = "https://api.open-meteo.com/v1/forecast?latitude=" + qLat
                        + "&longitude=" + qLon
                        + "&current=weather_code,snow_depth,temperature_2m"
                        + "&daily=sunrise,sunset,daylight_duration&timezone=auto&forecast_days=1";
                JSONObject j = fetchJson(url);
                JSONObject cur = j.getJSONObject("current");
                wxCode = cur.isNull("weather_code") ? null : cur.getInt("weather_code");
                snowDepth = cur.isNull("snow_depth") ? null : cur.getDouble("snow_depth");
                tempC = cur.isNull("temperature_2m") ? null : cur.getDouble("temperature_2m");
                int[] srss = parseSunTimes(j);
                sunriseMins = srss[0];
                sunsetMins = srss[1];
                main.post(() -> {
                    if (io.isShutdown()) return;
                    if (listener != null) listener.onWeatherUpdated();
                    main.postDelayed(weatherRetryTask, 15 * 60 * 1000L);
                });
            } catch (Exception ignored) {
                if (!io.isShutdown()) main.postDelayed(weatherRetryTask, 60 * 1000L);
            }
        });
    }

    public void findScenery() {
        if (Config.SCENERY != null) {
            applySceneryString(Config.SCENERY);
            return;
        }
        if (io.isShutdown()) return;
        main.removeCallbacks(sceneryRetryTask);
        io.execute(() -> {
            try {
                boolean previewLoc = overrides.lat != null && overrides.lon != null;
                double baseLat, baseLon;
                String qCity;
                if (previewLoc) {
                    baseLat = overrides.lat;
                    baseLon = overrides.lon;
                    qCity = overrides.city;
                } else {
                    if (!locateSync()) {
                        if (!io.isShutdown()) main.postDelayed(sceneryRetryTask, 60 * 1000L);
                        return;
                    }
                    baseLat = lat;
                    baseLon = lon;
                    qCity = city;
                }
                if (sceneLat != null && sceneLon != null && sceneLat == baseLat && sceneLon == baseLon) {
                    return;
                }
                if (!previewLoc) {
                    PrefsStore.CachedScenery cached = prefs.getCachedScenery();
                    if (cached != null && cached.lat == baseLat && cached.lon == baseLon
                            && System.currentTimeMillis() - cached.at < 30L * 86400_000L) {
                        sceneNear = cached.near;
                        sceneFar = cached.far;
                        sceneLat = cached.lat;
                        sceneLon = cached.lon;
                        notifyListener();
                        return;
                    }
                }

                // Relief across 25 km and 50 km rings
                double cosL = Math.cos(Math.toRadians(baseLat));
                StringBuilder lats = new StringBuilder(String.format(Locale.US, "%.3f", baseLat));
                StringBuilder lons = new StringBuilder(String.format(Locale.US, "%.3f", baseLon));
                for (int km : new int[]{25, 50}) {
                    for (int i = 0; i < 12; i++) {
                        double a = i / 12.0 * Math.PI * 2.0;
                        double pLat = baseLat + (km / 111.0) * Math.cos(a);
                        double pLon = baseLon + (km / (111.0 * Math.max(0.05, cosL))) * Math.sin(a);
                        lats.append(',').append(String.format(Locale.US, "%.3f", pLat));
                        lons.append(',').append(String.format(Locale.US, "%.3f", pLon));
                    }
                }
                JSONObject elevObj = fetchJson("https://api.open-meteo.com/v1/elevation?latitude=" + lats + "&longitude=" + lons);
                JSONArray el = elevObj.getJSONArray("elevation");
                double minEl = Double.MAX_VALUE, maxEl = -Double.MAX_VALUE;
                for (int i = 0; i < el.length(); i++) {
                    double v = el.getDouble(i);
                    if (v < minEl) minEl = v;
                    if (v > maxEl) maxEl = v;
                }
                double relief = maxEl - minEl;
                String far = relief > 900 ? "mountains" : relief > 250 ? "hills" : "flat";

                Integer pop = null;
                if (qCity != null && !qCity.isEmpty()) {
                    String qUrl = "https://geocoding-api.open-meteo.com/v1/search?name="
                            + URLEncoder.encode(qCity, "UTF-8") + "&count=10";
                    JSONObject gObj = fetchJson(qUrl);
                    JSONArray res = gObj.optJSONArray("results");
                    if (res != null) {
                        double bestDist = 0.5;
                        for (int i = 0; i < res.length(); i++) {
                            JSONObject g = res.getJSONObject(i);
                            double d = Math.hypot(g.getDouble("latitude") - baseLat,
                                    (g.getDouble("longitude") - baseLon) * cosL);
                            if (d < bestDist && !g.isNull("population")) {
                                bestDist = d;
                                pop = g.getInt("population");
                            }
                        }
                    }
                }
                String near = pop == null ? "suburbs" : (pop >= 300000 ? "city" : (pop >= 15000 ? "suburbs" : "fields"));
                sceneNear = near;
                sceneFar = far;
                sceneLat = baseLat;
                sceneLon = baseLon;
                if (!previewLoc) {
                    prefs.setCachedScenery(new PrefsStore.CachedScenery(near, far, baseLat, baseLon, System.currentTimeMillis()));
                }
                notifyListener();
            } catch (Exception ignored) {
                if (!io.isShutdown()) main.postDelayed(sceneryRetryTask, 60 * 1000L);
            }
        });
    }

    public void searchTowns(String query, TownSearchCallback cb) {
        final String trimmed = query == null ? "" : query.trim();
        if (trimmed.isEmpty() || io.isShutdown()) return;
        io.execute(() -> {
            List<TownOption> out = new ArrayList<>();
            out.add(new TownOption("Automatic", "from the internet connection", null, true));
            try {
                String url = "https://geocoding-api.open-meteo.com/v1/search?name="
                        + URLEncoder.encode(trimmed, "UTF-8") + "&count=6";
                JSONObject j = fetchJson(url);
                JSONArray res = j.optJSONArray("results");
                if (res != null && res.length() > 0) {
                    for (int i = 0; i < res.length(); i++) {
                        JSONObject g = res.getJSONObject(i);
                        String name = Config.optStr(g, "name", "");
                        String admin1 = Config.optStr(g, "admin1", "");
                        String cc = Config.optStr(g, "country_code", "");
                        String sub = (!admin1.isEmpty() && !cc.isEmpty())
                                ? (admin1 + ", " + cc)
                                : (!admin1.isEmpty() ? admin1 : cc);
                        PrefsStore.Town town = new PrefsStore.Town(
                                name, g.getDouble("latitude"), g.getDouble("longitude"), cc);
                        out.add(new TownOption(name, sub, town, false));
                    }
                } else {
                    out.add(new TownOption("No towns found", "", null, false));
                }
            } catch (Exception ignored) {
                out.add(new TownOption("No towns found", "", null, false));
            }
            main.post(() -> cb.onResults(out));
        });
    }

    public void clearWeatherSnapshot() {
        wxCode = null;
        snowDepth = null;
        tempC = null;
        sunriseMins = null;
        sunsetMins = null;
    }

    public void clearLocationCacheAndRefresh() {
        lat = null;
        lon = null;
        city = null;
        locCountry = null;
        clearWeatherSnapshot();
        prefs.setCachedLocation(null);
        notifyListener();
        fetchWeather();
    }

    private boolean locateSync() {
        if (Config.LAT != null && Config.LON != null) {
            lat = Config.LAT;
            lon = Config.LON;
            return true;
        }
        PrefsStore.Town town = prefs.getTown();
        if (town != null) {
            lat = town.lat;
            lon = town.lon;
            city = town.name;
            locCountry = town.country;
            return true;
        }
        PrefsStore.CachedLocation cached = prefs.getCachedLocation();
        if (cached != null && System.currentTimeMillis() - cached.at < 3600_000L) {
            lat = cached.lat;
            lon = cached.lon;
            city = cached.city;
            locCountry = cached.country;
            return true;
        }
        String[][] providers = {
                {"https://ipwho.is/", "ipwho"},
                {"https://ipapi.co/json/", "ipapi"}
        };
        for (String[] p : providers) {
            try {
                JSONObject j = fetchJson(p[0]);
                boolean ok = "ipwho".equals(p[1])
                        ? j.optBoolean("success", true)
                        : !j.optBoolean("error", false);
                if (ok && !j.isNull("latitude") && !j.isNull("longitude")) {
                    lat = j.getDouble("latitude");
                    lon = j.getDouble("longitude");
                    city = Config.optStr(j, "city", null);
                    locCountry = Config.optStr(j, "country_code", null);
                    prefs.setCachedLocation(new PrefsStore.CachedLocation(
                            lat, lon, city, locCountry, System.currentTimeMillis()));
                    return true;
                }
            } catch (Exception ignored) {
            }
        }
        if (lat == null && cached != null) {
            lat = cached.lat;
            lon = cached.lon;
            city = cached.city;
            locCountry = cached.country;
        }
        return lat != null && lon != null;
    }

    private void notifyListener() {
        main.post(() -> {
            if (listener != null) listener.onWeatherUpdated();
        });
    }

    private static int parseMinsOf(String iso) {
        // "2026-12-28T07:15" -> 435
        int h = Integer.parseInt(iso.substring(11, 13));
        int m = Integer.parseInt(iso.substring(14, 16));
        return h * 60 + m;
    }

    static int[] parseSunTimes(String srIso, String ssIso, double daylightSec,
                               int localOffsetMin, int remoteOffsetMin) {
        if (daylightSec >= 86000.0) return new int[]{-60, 1500}; // midnight sun
        if (daylightSec <= 0.0) return new int[]{1500, 1500};    // polar night
        int shift = localOffsetMin - remoteOffsetMin;
        int sr = Math.floorMod(parseMinsOf(srIso) + shift, 1440);
        int ss = Math.floorMod(parseMinsOf(ssIso) + shift, 1440);
        return new int[]{sr, ss};
    }

    private static int[] parseSunTimes(JSONObject j) throws Exception {
        JSONObject daily = j.getJSONObject("daily");
        double dl = daily.getJSONArray("daylight_duration").getDouble(0);
        int localOffsetMin = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000;
        int remoteOffsetMin = j.optInt("utc_offset_seconds", localOffsetMin * 60) / 60;
        return parseSunTimes(
                daily.getJSONArray("sunrise").getString(0),
                daily.getJSONArray("sunset").getString(0),
                dl, localOffsetMin, remoteOffsetMin);
    }

    /** Returns [day, dusk, sunF, moonF], handling normal, polar, and cross-midnight (sr > ss) cycles. */
    static float[] computeSolarState(float mins, float sr, float ss) {
        float tw = 40f;
        if (sr < 0f) return new float[]{1f, 0f, mins / 1440f, -1f};        // midnight sun
        if (sr >= 1440f) return new float[]{0f, 0f, -1f, mins / 1440f};    // polar night

        float daySpan = ss >= sr ? (ss - sr) : (1440f - sr + ss);
        float nightSpan = Math.max(1f, 1440f - daySpan);
        float sinceSr = ((mins - sr) % 1440f + 1440f) % 1440f;

        float dSr = Math.min(sinceSr, 1440f - sinceSr);
        float toSs = Math.abs(sinceSr - daySpan);
        float dSs = Math.min(toSs, 1440f - toSs);
        float dusk = Math.max(0f, 1f - Math.min(dSr, dSs) / tw);

        float day, sunF, moonF;
        if (sinceSr <= daySpan) {
            day = Config.smooth((sinceSr + tw) / (2f * tw))
                    * Config.smooth((daySpan - sinceSr + tw) / (2f * tw));
            sunF = sinceSr / Math.max(1f, daySpan);
            moonF = -1f;
        } else {
            float afterSs = sinceSr - daySpan;
            float beforeSr = 1440f - sinceSr;
            day = Math.max(Config.smooth((tw - afterSs) / (2f * tw)),
                    Config.smooth((tw - beforeSr) / (2f * tw)));
            sunF = -1f;
            moonF = afterSs / nightSpan;
        }
        return new float[]{day, dusk, sunF, moonF};
    }

    private static JSONObject fetchJson(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(10_000);
        conn.setReadTimeout(10_000);
        conn.setRequestProperty("User-Agent", "AfterglowTV/1.0");
        try {
            if (conn.getResponseCode() >= 400) {
                throw new IllegalStateException("HTTP " + conn.getResponseCode());
            }
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                return new JSONObject(sb.toString());
            }
        } finally {
            conn.disconnect();
        }
    }

    public Environment computeEnvironment() {
        Calendar cal = currentCalendar();
        float mins = cal.get(Calendar.HOUR_OF_DAY) * 60f
                + cal.get(Calendar.MINUTE)
                + cal.get(Calendar.SECOND) / 60f;
        Double effLat = overrides.lat != null ? overrides.lat : lat;
        int[] est = (!isDateOverridden() && sunriseMins != null && sunsetMins != null)
                ? new int[]{sunriseMins, sunsetMins} : estimatedSunTimes(cal);
        float[] solar = computeSolarState(mins, est[0], est[1]);
        float day = solar[0], dusk = solar[1], sunF = solar[2], moonF = solar[3];

        String season = HolidayCalendar.season(cal, effLat);
        boolean hasCodeOverride = overrides.code != null;
        int code = hasCodeOverride ? overrides.code
                : (wxCode != null ? wxCode : ("winter".equals(season) ? 71 : ("spring".equals(season) ? 2 : 1)));
        boolean snowing = code == 71 || code == 73 || code == 75 || code == 77 || code == 85 || code == 86;
        boolean raining = (code >= 51 && code <= 67) || (code >= 80 && code <= 82) || code >= 95;
        float cloud = code == 0 ? 0f : code == 1 ? 0.2f : code == 2 ? 0.45f : 0.85f;
        int snowN = !snowing ? 0
                : (code == 71 || code == 77 || code == 85) ? 55
                : (code == 73 ? 90 : 130);
        boolean snowGround = snowing || (!hasCodeOverride && snowDepth != null ? snowDepth > 0.005 : "winter".equals(season));
        float lightF = (0.22f + 0.78f * day) * (1f - cloud * 0.25f);
        String cc = getCountry();
        Set<String> events = HolidayCalendar.windowEvents(cal, cc);
        if (overrides.events != null) events.addAll(overrides.events);
        String holidayDecor = overrides.holiday != null ? overrides.holiday : HolidayCalendar.holidayDecor(cal, cc);
        String paintingDay = overrides.painting != null ? overrides.painting : HolidayCalendar.paintingDay(cal, cc);
        String paintingTheme = paintingDay != null ? paintingDay : season;
        return new Environment(cal, day, dusk, sunF, moonF, season, raining, cloud, snowN, snowGround, lightF,
                events, cc, holidayDecor, paintingTheme, overrides.fireOut, overrides.speed);
    }

    public static String wxName(int c) {
        if (c <= 0) return "Clear";
        if (c <= 1) return "Mostly clear";
        if (c <= 2) return "Partly cloudy";
        if (c <= 3) return "Cloudy";
        if (c <= 48) return "Fog";
        if (c <= 57) return "Drizzle";
        if (c <= 67) return "Rain";
        if (c <= 77) return "Snow";
        if (c <= 82) return "Showers";
        if (c <= 86) return "Snow showers";
        return "Thunderstorm";
    }

    public static String fmtMins(int mins) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, Math.max(0, Math.min(23, mins / 60)));
        c.set(Calendar.MINUTE, Math.max(0, Math.min(59, mins % 60)));
        return DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(c.getTimeInMillis())).replace('\u202F', ' ');
    }
}
