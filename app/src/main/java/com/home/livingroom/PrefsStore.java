package com.home.livingroom;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Native SharedPreferences persistence replacing WebView localStorage.
 */
public final class PrefsStore {
    private static final String PREFS_NAME = "afterglow_prefs";

    public static final class Town {
        public final String name;
        public final double lat;
        public final double lon;
        public final String country;

        public Town(String name, double lat, double lon, String country) {
            this.name = name;
            this.lat = lat;
            this.lon = lon;
            this.country = country;
        }
    }

    public static final class CachedLocation {
        public final double lat;
        public final double lon;
        public final String city;
        public final String country;
        public final long at;

        public CachedLocation(double lat, double lon, String city, String country, long at) {
            this.lat = lat;
            this.lon = lon;
            this.city = city;
            this.country = country;
            this.at = at;
        }
    }

    public static final class CachedScenery {
        public final String near;
        public final String far;
        public final double lat;
        public final double lon;
        public final long at;

        public CachedScenery(String near, String far, double lat, double lon, long at) {
            this.near = near;
            this.far = far;
            this.lat = lat;
            this.lon = lon;
            this.at = at;
        }
    }

    private final SharedPreferences sp;

    public PrefsStore(Context ctx) {
        this.sp = ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public Town getTown() {
        String raw = sp.getString("town", null);
        if (raw == null) return null;
        try {
            JSONObject o = new JSONObject(raw);
            return new Town(
                    Config.optStr(o, "name", ""),
                    o.getDouble("lat"),
                    o.getDouble("lon"),
                    Config.optStr(o, "country", "")
            );
        } catch (Exception ignored) {
            return null;
        }
    }

    public void setTown(Town town) {
        if (town == null) {
            sp.edit().remove("town").apply();
            return;
        }
        try {
            JSONObject o = new JSONObject();
            o.put("name", town.name);
            o.put("lat", town.lat);
            o.put("lon", town.lon);
            o.put("country", town.country != null ? town.country : "");
            sp.edit().putString("town", o.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public String getNear() {
        return sp.getString("near", "auto");
    }

    public void setNear(String v) {
        sp.edit().putString("near", v).apply();
    }

    public String getFar() {
        return sp.getString("far", "auto");
    }

    public void setFar(String v) {
        sp.edit().putString("far", v).apply();
    }

    public String getUnit() {
        return sp.getString("unit", "auto");
    }

    public void setUnit(String v) {
        sp.edit().putString("unit", v).apply();
    }

    public CachedLocation getCachedLocation() {
        String raw = sp.getString("loc", null);
        if (raw == null) return null;
        try {
            JSONObject o = new JSONObject(raw);
            return new CachedLocation(
                    o.getDouble("lat"),
                    o.getDouble("lon"),
                    Config.optStr(o, "city", null),
                    Config.optStr(o, "country", null),
                    o.optLong("at", 0L)
            );
        } catch (Exception ignored) {
            return null;
        }
    }

    public void setCachedLocation(CachedLocation loc) {
        if (loc == null) {
            sp.edit().remove("loc").apply();
            return;
        }
        try {
            JSONObject o = new JSONObject();
            o.put("lat", loc.lat);
            o.put("lon", loc.lon);
            if (loc.city != null) o.put("city", loc.city);
            if (loc.country != null) o.put("country", loc.country);
            o.put("at", loc.at);
            sp.edit().putString("loc", o.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public CachedScenery getCachedScenery() {
        String raw = sp.getString("scene", null);
        if (raw == null) return null;
        try {
            JSONObject o = new JSONObject(raw);
            return new CachedScenery(
                    Config.optStr(o, "near", "suburbs"),
                    Config.optStr(o, "far", "flat"),
                    o.getDouble("lat"),
                    o.getDouble("lon"),
                    o.optLong("at", 0L)
            );
        } catch (Exception ignored) {
            return null;
        }
    }

    public void setCachedScenery(CachedScenery sc) {
        if (sc == null) {
            sp.edit().remove("scene").apply();
            return;
        }
        try {
            JSONObject o = new JSONObject();
            o.put("near", sc.near);
            o.put("far", sc.far);
            o.put("lat", sc.lat);
            o.put("lon", sc.lon);
            o.put("at", sc.at);
            sp.edit().putString("scene", o.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public List<String> getAppOrder() {
        List<String> out = new ArrayList<>();
        String raw = sp.getString("appOrder", null);
        if (raw == null) return out;
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                out.add(a.getString(i));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public void setAppOrder(List<String> pkgs) {
        JSONArray a = new JSONArray();
        for (String p : pkgs) a.put(p);
        sp.edit().putString("appOrder", a.toString()).apply();
    }
}
