package com.home.livingroom;

import android.content.Intent;
import android.os.Bundle;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Runtime preview overrides driven via ADB intent extras (analogous to index.html#... hash params).
 * Supports flexible extra types (--ei, --ef, --es) so CLI invocations are forgiving.
 */
public final class PreviewOverrides {
    public volatile Float hour = null;       // 0..24 (e.g. 6.5 = 6:30 AM)
    public volatile Integer year = null;
    public volatile Integer month = null;    // 1..12
    public volatile Integer day = null;      // 1..31
    public volatile Integer code = null;     // WMO weather code (0, 1, 2, 3, 61, 73, 75...)
    public volatile Integer temp = null;     // optional temperature display override
    public volatile String sceneNear = null; // city | suburbs | fields
    public volatile String sceneFar = null;  // flat | hills | mountains
    public volatile String holiday = null;   // christmas | halloween | harvest | valentines | stpatricks | easter | plant
    public volatile String painting = null;  // winter | spring | summer | autumn | newyear | ...
    public volatile Set<String> events = null; // santa, fireworks, newyear, turkey, bunny
    public volatile Boolean fireOut = null;  // true = out, false = relight, null = normal schedule
    public volatile float speed = Config.TIME_SPEED;
    public volatile Double lat = null;
    public volatile Double lon = null;
    public volatile String city = null;
    public volatile String country = null;
    public volatile boolean wasReset = false;

    private static final String[] KNOWN_KEYS = {
            "reset", "merge", "hour", "year", "month", "day", "code", "temp",
            "scene", "holiday", "painting", "event", "fire", "speed",
            "lat", "lon", "city", "country"
    };

    public void clear() {
        hour = null;
        year = null;
        month = null;
        day = null;
        code = null;
        temp = null;
        sceneNear = null;
        sceneFar = null;
        holiday = null;
        painting = null;
        events = null;
        fireOut = null;
        speed = Config.TIME_SPEED;
        lat = null;
        lon = null;
        city = null;
        country = null;
        wasReset = false;
    }

    /**
     * Applies any preview extras from the intent. Returns true if the intent contained preview flags.
     */
    public boolean applyFromIntent(Intent intent) {
        if (intent == null) return false;
        Bundle b = intent.getExtras();
        if (b == null) return false;

        boolean hasAny = false;
        for (String k : KNOWN_KEYS) {
            if (b.containsKey(k)) {
                hasAny = true;
                break;
            }
        }
        if (!hasAny) return false;

        if (getBool(b, "reset", false)) {
            clear();
            wasReset = true;
            return true;
        }
        wasReset = false;
        if (!getBool(b, "merge", false)) {
            clear();
        }

        if (b.containsKey("hour")) hour = getFloat(b, "hour");
        if (b.containsKey("year")) year = getInt(b, "year");
        if (b.containsKey("month")) month = getInt(b, "month");
        if (b.containsKey("day")) day = getInt(b, "day");
        if (b.containsKey("code")) code = getInt(b, "code");
        if (b.containsKey("temp")) temp = getInt(b, "temp");

        String sc = getString(b, "scene");
        if (sc != null) {
            String[] words = sc.toLowerCase(Locale.US).split("[\\s,-]+");
            String near = null, far = "flat";
            for (String w : words) {
                if ("city".equals(w) || "suburbs".equals(w) || "fields".equals(w)) near = w;
                if ("mountains".equals(w) || "hills".equals(w) || "flat".equals(w)) far = w;
            }
            sceneNear = near;
            sceneFar = far;
        }

        String hol = getString(b, "holiday");
        if (hol != null) holiday = hol.toLowerCase(Locale.US);

        String paint = getString(b, "painting");
        if (paint != null) painting = paint.toLowerCase(Locale.US);

        String ev = getString(b, "event");
        if (ev != null) {
            Set<String> set = new HashSet<>();
            for (String part : ev.toLowerCase(Locale.US).split("[,\\s]+")) {
                if (!part.isEmpty()) set.add(part);
            }
            if (set.contains("newyear")) set.add("fireworks");
            events = set;
        }

        String fire = getString(b, "fire");
        if (fire != null) {
            if ("out".equalsIgnoreCase(fire)) fireOut = Boolean.TRUE;
            else if ("on".equalsIgnoreCase(fire)) fireOut = Boolean.FALSE;
            else fireOut = null;
        }

        Float sp = getFloat(b, "speed");
        if (sp != null && sp > 0f) speed = Config.clamp(sp, 0.1f, 600f);

        if (b.containsKey("lat")) lat = getDouble(b, "lat");
        if (b.containsKey("lon")) lon = getDouble(b, "lon");
        String ct = getString(b, "city");
        if (ct != null) city = ct;
        String cc = getString(b, "country");
        if (cc != null) country = cc.toUpperCase(Locale.US);

        return true;
    }

    private static boolean getBool(Bundle b, String key, boolean def) {
        Object v = b.get(key);
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof String) return Boolean.parseBoolean((String) v);
        if (v instanceof Number) return ((Number) v).intValue() != 0;
        return def;
    }

    private static Float getFloat(Bundle b, String key) {
        Object v = b.get(key);
        if (v instanceof Number) return ((Number) v).floatValue();
        if (v instanceof String) {
            try { return Float.parseFloat(((String) v).trim()); } catch (Exception ignored) {}
        }
        return null;
    }

    private static Double getDouble(Bundle b, String key) {
        Object v = b.get(key);
        if (v instanceof Number) return ((Number) v).doubleValue();
        if (v instanceof String) {
            try { return Double.parseDouble(((String) v).trim()); } catch (Exception ignored) {}
        }
        return null;
    }

    private static Integer getInt(Bundle b, String key) {
        Object v = b.get(key);
        if (v instanceof Number) return Math.round(((Number) v).floatValue());
        if (v instanceof String) {
            try { return Math.round(Float.parseFloat(((String) v).trim())); } catch (Exception ignored) {}
        }
        return null;
    }

    private static String getString(Bundle b, String key) {
        Object v = b.get(key);
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }
}
