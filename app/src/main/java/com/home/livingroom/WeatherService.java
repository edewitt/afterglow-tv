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
    public volatile Integer temp = null;

    public volatile String sceneNear = "suburbs";
    public volatile String sceneFar = "flat";
    private volatile Double sceneLat = null;
    private volatile Double sceneLon = null;
    private volatile boolean sceneBusy = false;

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
                sceneLat = cs.lat;
                sceneLon = cs.lon;
            }
        }
    }

    public void start() {
        fetchWeather();
        findScenery();
    }

    public void destroy() {
        main.removeCallbacks(weatherRetryTask);
        main.removeCallbacks(sceneryRetryTask);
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

    public Integer displayTemp() {
        return overrides.temp != null ? overrides.temp : temp;
    }

    public boolean isDateOverridden() {
        return overrides.month != null || overrides.day != null || overrides.year != null;
    }

    public Integer displaySunriseMins() {
        if (!isDateOverridden() && sunriseMins != null) return sunriseMins;
        Calendar cal = currentCalendar();
        Double effLat = overrides.lat != null ? overrides.lat : lat;
        int doy = cal.get(Calendar.DAY_OF_YEAR) - 1;
        float hemi = (effLat != null && effLat < 0) ? -1f : 1f;
        float dayLen = (float) (720.0 + 180.0 * Math.cos((doy - 172.0) / 365.0 * Math.PI * 2.0) * hemi);
        return Math.round(750f - dayLen / 2f);
    }

    public Integer displaySunsetMins() {
        if (!isDateOverridden() && sunsetMins != null) return sunsetMins;
        Calendar cal = currentCalendar();
        Double effLat = overrides.lat != null ? overrides.lat : lat;
        int doy = cal.get(Calendar.DAY_OF_YEAR) - 1;
        float hemi = (effLat != null && effLat < 0) ? -1f : 1f;
        float dayLen = (float) (720.0 + 180.0 * Math.cos((doy - 172.0) / 365.0 * Math.PI * 2.0) * hemi);
        return Math.round(750f + dayLen / 2f);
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
        if (str == null) return;
        String[] words = str.toLowerCase(Locale.US).split("[\\s,-]+");
        String near = sceneNear;
        String far = "flat";
        for (String w : words) {
            if ("city".equals(w) || "suburbs".equals(w) || "fields".equals(w)) near = w;
            if ("mountains".equals(w) || "hills".equals(w) || "flat".equals(w)) far = w;
        }
        sceneNear = near;
        sceneFar = far;
    }

    public void fetchWeather() {
        main.removeCallbacks(weatherRetryTask);
        io.execute(() -> {
            try {
                if (!locateSync()) throw new IllegalStateException("no location");
                if (sceneLat == null || sceneLon == null
                        || !sceneLat.equals(lat) || !sceneLon.equals(lon)) {
                    findScenery();
                }
                String unitPref = prefs.getUnit();
                boolean f = "auto".equals(unitPref) ? usesFahrenheit() : "F".equals(unitPref);
                String url = "https://api.open-meteo.com/v1/forecast?latitude=" + lat
                        + "&longitude=" + lon
                        + "&current=weather_code,snow_depth,temperature_2m"
                        + "&daily=sunrise,sunset,daylight_duration&timezone=auto&forecast_days=1"
                        + (f ? "&temperature_unit=fahrenheit" : "");
                JSONObject j = fetchJson(url);
                JSONObject cur = j.getJSONObject("current");
                wxCode = cur.isNull("weather_code") ? null : cur.getInt("weather_code");
                snowDepth = cur.isNull("snow_depth") ? null : cur.getDouble("snow_depth");
                temp = cur.isNull("temperature_2m") ? null : (int) Math.round(cur.getDouble("temperature_2m"));
                int[] srss = parseSunTimes(j);
                sunriseMins = srss[0];
                sunsetMins = srss[1];
                main.post(() -> {
                    if (listener != null) listener.onWeatherUpdated();
                    main.postDelayed(weatherRetryTask, 15 * 60 * 1000L);
                });
            } catch (Exception ignored) {
                main.postDelayed(weatherRetryTask, 60 * 1000L);
            }
        });
    }

    public void findScenery() {
        if (Config.SCENERY != null) {
            applySceneryString(Config.SCENERY);
            return;
        }
        if (sceneBusy) return;
        sceneBusy = true;
        main.removeCallbacks(sceneryRetryTask);
        io.execute(() -> {
            try {
                if (!locateSync()) {
                    main.postDelayed(sceneryRetryTask, 60 * 1000L);
                    return;
                }
                PrefsStore.CachedScenery cached = prefs.getCachedScenery();
                if (cached != null && cached.lat == lat && cached.lon == lon
                        && System.currentTimeMillis() - cached.at < 30L * 86400_000L) {
                    sceneNear = cached.near;
                    sceneFar = cached.far;
                    sceneLat = cached.lat;
                    sceneLon = cached.lon;
                    notifyListener();
                    return;
                }

                // Relief across 25 km and 50 km rings
                double baseLat = lat;
                double baseLon = lon;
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
                if (city != null && !city.isEmpty()) {
                    String qUrl = "https://geocoding-api.open-meteo.com/v1/search?name="
                            + URLEncoder.encode(city, "UTF-8") + "&count=10";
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
                prefs.setCachedScenery(new PrefsStore.CachedScenery(near, far, baseLat, baseLon, System.currentTimeMillis()));
                notifyListener();
            } catch (Exception ignored) {
                main.postDelayed(sceneryRetryTask, 60 * 1000L);
            } finally {
                sceneBusy = false;
            }
        });
    }

    public void searchTowns(String query, TownSearchCallback cb) {
        final String trimmed = query == null ? "" : query.trim();
        if (trimmed.isEmpty()) return;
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
                        String name = g.optString("name", "");
                        String admin1 = g.optString("admin1", "");
                        String cc = g.optString("country_code", "");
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

    public void clearLocationCacheAndRefresh() {
        city = null;
        locCountry = null;
        prefs.setCachedLocation(null);
        fetchWeather();
    }

    private boolean locateSync() {
        if (overrides.lat != null && overrides.lon != null) {
            lat = overrides.lat;
            lon = overrides.lon;
            if (overrides.city != null) city = overrides.city;
            if (overrides.country != null) locCountry = overrides.country;
            return true;
        }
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
                    city = j.optString("city", null);
                    locCountry = j.optString("country_code", null);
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

    private static int[] parseSunTimes(JSONObject j) throws Exception {
        JSONObject daily = j.getJSONObject("daily");
        double dl = daily.getJSONArray("daylight_duration").getDouble(0);
        if (dl >= 86000.0) return new int[]{-60, 1500}; // midnight sun
        if (dl <= 0.0) return new int[]{1500, 1500};    // polar night
        int localOffsetMin = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000;
        int remoteOffsetMin = j.optInt("utc_offset_seconds", localOffsetMin * 60) / 60;
        int shift = localOffsetMin - remoteOffsetMin;
        int sr = (parseMinsOf(daily.getJSONArray("sunrise").getString(0)) + shift + 1440) % 1440;
        int ss = (parseMinsOf(daily.getJSONArray("sunset").getString(0)) + shift + 1440) % 1440;
        return new int[]{sr, ss};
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
        int doy = cal.get(Calendar.DAY_OF_YEAR) - 1;
        float hemi = (effLat != null && effLat < 0) ? -1f : 1f;
        float dayLen = (float) (720.0 + 180.0 * Math.cos((doy - 172.0) / 365.0 * Math.PI * 2.0) * hemi);
        boolean dateOverridden = overrides.month != null || overrides.day != null || overrides.year != null;
        float sr = (!dateOverridden && sunriseMins != null) ? sunriseMins : (750f - dayLen / 2f);
        float ss = (!dateOverridden && sunsetMins != null) ? sunsetMins : (750f + dayLen / 2f);
        float tw = 40f;

        float day = Config.smooth((mins - sr + tw) / (2f * tw)) * Config.smooth((ss + tw - mins) / (2f * tw));
        float dusk = Math.max(0f, 1f - Math.min(Math.abs(mins - sr), Math.abs(mins - ss)) / tw);
        float span = Math.max(1f, ss - sr);
        float sunF = (mins - sr) / span;
        float nightSpan = Math.max(1f, 1440f - (ss - sr));
        float moonF = ((mins - ss + 1440f) % 1440f) / nightSpan;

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
