package com.home.livingroom;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import org.json.JSONObject;

/**
 * Shared constants, optional manual overrides, deterministic PRNG, and color/math helpers.
 */
public final class Config {
    private Config() {}

    // Optional manual overrides (matching the top of index.html). Leave null for automatic.
    public static final Double LAT = null;
    public static final Double LON = null;
    public static final String COUNTRY = null; // e.g. "US", "CA", "GB"
    public static final String SCENERY = null; // e.g. "suburbs", "city mountains", "fields hills"

    // Virtual canvas coordinates (16:9) and maximum offscreen drawing width.
    public static final float W = 1920f;
    public static final float H = 1080f;
    public static final int MAX_W = 1280; // 1920 is sharper on fast TVs; 960 for very slow devices

    // Schedule speed multiplier (1f = real time; e.g. 60f makes 1 minute pass per second for testing)
    public static final float TIME_SPEED = 1f;

    // Window glass area
    public static final float WX = 240f, WY = 150f, WW = 560f, WH = 460f;
    // Painting over the mantel (canvas area inside frame)
    public static final float PX = 1280f, PY = 185f, PW = 280f, PH = 158f;
    // Dog bed in front of the hearth
    public static final float BED_X = 1595f, BED_Y = 866f;
    // Yard ground & floor constants
    public static final float FLOOR = 872f;
    public static final float YARD_Y = WY + WH - 8f;
    public static final float YARD_S = 0.3f;
    public static final float TREE_X = WX + 115f;
    public static final float LOOK_X = WX + WW * 0.75f;
    public static final float EDGE = 40f;
    public static final float PEEK = 30f;
    public static final float FAR_X = WX + WW * 0.6f;
    public static final float BALL_MAX = WX + WW * 0.4f;

    /** Mulberry32 deterministic PRNG matching index.html's rng(seed). */
    public static final class Rng {
        private int seed;

        public Rng(int seed) {
            this.seed = seed;
        }

        public float next() {
            seed += 0x6D2B79F5;
            int t = (seed ^ (seed >>> 15)) * (1 | seed);
            t = (t + ((t ^ (t >>> 7)) * (61 | t))) ^ t;
            return ((t ^ (t >>> 14)) & 0xFFFFFFFFL) / 4294967296.0f;
        }

        public float range(float a, float b) {
            return a + next() * (b - a);
        }

        public int nextInt(int bound) {
            return Math.min(bound - 1, (int) (next() * bound));
        }
    }

    /** Smooth -1..1 wobble matching nz(x). */
    public static float nz(float x) {
        return (float) (Math.sin(x) * 0.5 + Math.sin(x * 2.3 + 1.3) * 0.3 + Math.sin(x * 5.1 + 2.1) * 0.2);
    }

    /** Smoothstep 0..1. */
    public static float smooth(float x) {
        if (x <= 0f) return 0f;
        if (x >= 1f) return 1f;
        return x * x * (3f - 2f * x);
    }

    public static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public static int[] hexRgb(String hex) {
        int c = Color.parseColor(hex);
        return new int[]{Color.red(c), Color.green(c), Color.blue(c)};
    }

    public static int[] mix(int[] a, int[] b, float t, int[] out) {
        out[0] = (int) (a[0] + (b[0] - a[0]) * t);
        out[1] = (int) (a[1] + (b[1] - a[1]) * t);
        out[2] = (int) (a[2] + (b[2] - a[2]) * t);
        return out;
    }

    public static int[] shade(int[] a, float f, int[] out) {
        out[0] = (int) (a[0] * f);
        out[1] = (int) (a[1] * f);
        out[2] = (int) (a[2] * f);
        return out;
    }

    public static int argb(int r, int g, int b, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        int rr = Math.max(0, Math.min(255, r));
        int gg = Math.max(0, Math.min(255, g));
        int bb = Math.max(0, Math.min(255, b));
        return (a << 24) | (rr << 16) | (gg << 8) | bb;
    }

    public static int argb(int[] rgb, float alpha) {
        return argb(rgb[0], rgb[1], rgb[2], alpha);
    }

    public static int rgb(int[] rgb) {
        return argb(rgb[0], rgb[1], rgb[2], 1f);
    }

    public static int withAlpha(int color, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    /** Builds the fireplace arch opening path. */
    public static void buildArchPath(Path p) {
        p.reset();
        p.moveTo(1290f, 800f);
        p.lineTo(1290f, 625f);
        p.quadTo(1420f, 545f, 1550f, 625f);
        p.lineTo(1550f, 800f);
        p.close();
    }

    public static LinearGradient linear(float x0, float y0, float x1, float y1, int... colors) {
        return new LinearGradient(x0, y0, x1, y1, colors, null, Shader.TileMode.CLAMP);
    }

    public static RadialGradient radial(float x, float y, float r, int... colors) {
        return new RadialGradient(x, y, Math.max(1f, r), colors, null, Shader.TileMode.CLAMP);
    }

    /** Pre-renders a centered radial glow into an offscreen Bitmap so hot loops avoid shader allocation. */
    public static Bitmap makeGlowBitmap(int size, int innerRgb, int outerRgb) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG);
        float half = size * 0.5f;
        gp.setShader(radial(half, half, half, innerRgb, withAlpha(outerRgb, 0f)));
        c.drawRect(0, 0, size, size, gp);
        return b;
    }

    /**
     * Applies a Shader to Paint while resetting Paint alpha to 255 so prior translucent
     * setColor() calls never dim the gradient.
     */
    public static void setShader(Paint p, Shader s) {
        p.setAlpha(255);
        p.setShader(s);
    }

    /** Safe JSONObject string read: returns fallback when key is absent or JSON null (Android optString returns "null"). */
    public static String optStr(JSONObject o, String key, String fallback) {
        return o.isNull(key) ? fallback : o.optString(key, fallback);
    }

    /** Parses a scenery string like "city-mountains" or "suburbs hills" into [nearOrNull, far]. */
    public static String[] parseScenery(String str) {
        if (str == null) return null;
        String[] words = str.toLowerCase(java.util.Locale.US).split("[\\s,-]+");
        String near = null, far = "flat";
        for (String w : words) {
            if ("city".equals(w) || "suburbs".equals(w) || "fields".equals(w)) near = w;
            if ("mountains".equals(w) || "hills".equals(w) || "flat".equals(w)) far = w;
        }
        return new String[]{near, far};
    }
}
