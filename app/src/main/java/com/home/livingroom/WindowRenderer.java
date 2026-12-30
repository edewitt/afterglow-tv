package com.home.livingroom;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Renders everything visible through the living room window: sky, stars, sun/moon, clouds,
 * fireworks, Santa's sleigh, cached scenery (mountains/hills + city/suburbs/fields + fence + tree),
 * yard dog/critters, bush, and snow/rain/autumn leaves.
 */
public final class WindowRenderer {

    private static final float HORIZON = Config.WY + Config.WH - 26f;
    private static final float FIELD_Y = HORIZON - 46f;
    private static final float FENCE_TOP = HORIZON - 16f;
    private static final float FENCE_BASE = HORIZON + 8f;

    private static final int[][] SKY_N = {Config.hexRgb("#081028"), Config.hexRgb("#162250"), Config.hexRgb("#3a2e62")};
    private static final int[][] SKY_D = {Config.hexRgb("#3d7fd0"), Config.hexRgb("#7db6ea"), Config.hexRgb("#cfe5f5")};
    private static final int[][] SKY_DUSK = {Config.hexRgb("#2a2f6b"), Config.hexRgb("#c4607a"), Config.hexRgb("#f2a65a")};
    private static final int[][] GRAY_N = {Config.hexRgb("#12161e"), Config.hexRgb("#1a1f29"), Config.hexRgb("#252a34")};
    private static final int[][] GRAY_D = {Config.hexRgb("#7d8896"), Config.hexRgb("#9aa4b0"), Config.hexRgb("#b9c0c8")};

    private static final int[][] HOUSE_WALL = {
            {214, 204, 184}, {176, 158, 136}, {156, 172, 188},
            {198, 178, 156}, {150, 162, 138}, {222, 214, 200}
    };
    private static final int[][] HOUSE_ROOF = {
            {96, 72, 62}, {74, 80, 96}, {118, 84, 62}, {84, 70, 64}
    };
    private static final float[][] BUSH = {
            {-22, -8, 14}, {0, -14, 18}, {22, -8, 14}, {-10, -3, 12}, {12, -3, 12}
    };

    private static final int[][] FW_COLS = {
            {255, 80, 80}, {255, 215, 90}, {120, 180, 255},
            {150, 255, 160}, {255, 140, 230}, {255, 255, 255}
    };
    private static final int[] SUN_DAY = {255, 246, 210};
    private static final int[] SUN_DUSK = {255, 170, 90};
    private static final int[] CLOUD_N = {45, 50, 70};
    private static final int[] CLOUD_D = {255, 255, 255};
    private static final int[] CLOUD_DUSK = {250, 170, 150};
    private static final int[] CLOUD_GRAY = {150, 155, 165};
    private static final int[] BUSH_COL = {46, 92, 54};
    private static final int[] SNOW_COL = {240, 245, 250};
    private static final int[][] AUTUMN_PAL = {{217, 130, 43}, {184, 69, 42}, {227, 178, 60}};

    private static final class Star { float x, y, p, s, r; }
    private static final class Snow { float x, y, r, v, p; }
    private static final class Rain { float x, y, v; }
    private static final class Leaf { float x, y, v, p, c; }
    private static final class Cloud { float x, y, s, v; float[][] puffs; }
    private static final class WinLight { float x, y; boolean on; }
    private static final class Building { float x, w, h; List<WinLight> win = new ArrayList<>(); }
    private static final class House { float x, w, h, rh, y; int[] wall, roof; WinLight[] win; }
    private static final class Pine { float x, h, y; }
    private static final class Branch { float x1, y1, x2, y2, w; int d; }
    private static final class Blob { float x, y, r, ci; }

    private static final class Rocket { float x, y, ty, v; int[] col; }
    private static final class Spark { float x, y, vx, vy, life; int[] col; }
    private static final class Flash { float x, y, a; int[] col; }

    private final Config.Rng rng;
    private final WeatherService weather;
    private final DogController dog;

    private final Star[] stars = new Star[60];
    private final Snow[] snow = new Snow[130];
    private final Rain[] rain = new Rain[110];
    private final Leaf[] fallLeaves = new Leaf[12];
    private final Cloud[] clouds = new Cloud[7];
    private final List<Building> city = new ArrayList<>();
    private final float[][][] ridges = new float[2][][];
    private final float[][] hills = new float[2][];
    private final List<House> houses = new ArrayList<>();
    private final List<Pine> pines = new ArrayList<>();
    private final float barnX, barnY;
    private final float[][] farTrees = new float[9][2];
    private final float[][] bales = new float[6][2];
    private final List<Branch> branches = new ArrayList<>();
    private final List<Blob> blobs = new ArrayList<>();

    // Fireworks & Santa state
    private float fwNext = 0f;
    private final List<Rocket> rockets = new ArrayList<>();
    private final List<Spark> sparks = new ArrayList<>();
    private final List<Flash> flashes = new ArrayList<>();

    private float santaNext = 3f, santaStart = -1f, santaDir = -1f, santaY = 0f;

    // Offscreen 1-Hz scenery cache & pre-rendered sky/sun/moon caches
    private Bitmap stillBmp;
    private Bitmap sunGlowBmp;
    private Bitmap moonGlowBmp;
    private final RectF stillDestRect = new RectF();
    private final RectF glowRect = new RectF();
    private float stillAt = -1e9f;
    private LinearGradient skyShader;
    private WeatherService.Environment skyEnv;
    private final int[] skyStops = new int[3];

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint addPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint glowPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final int[] tmp1 = new int[3], tmp2 = new int[3], tmp3 = new int[3];

    public WindowRenderer(Config.Rng rng, WeatherService weather, DogController dog) {
        this.rng = rng;
        this.weather = weather;
        this.dog = dog;
        addPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));

        for (int i = 0; i < stars.length; i++) {
            Star s = new Star();
            s.x = Config.WX + rng.next() * Config.WW;
            s.y = Config.WY + rng.next() * Config.WH * 0.6f;
            s.p = rng.next() * 6f;
            s.s = 0.5f + rng.next() * 2f;
            s.r = 0.6f + rng.next() * 1.4f;
            stars[i] = s;
        }
        for (int i = 0; i < snow.length; i++) {
            Snow s = new Snow();
            s.x = Config.WX + rng.next() * Config.WW;
            s.y = Config.WY + rng.next() * Config.WH;
            s.r = 0.8f + rng.next() * 2.2f;
            s.v = 18f + rng.next() * 45f;
            s.p = rng.next() * 6f;
            snow[i] = s;
        }
        for (int i = 0; i < rain.length; i++) {
            Rain r = new Rain();
            r.x = Config.WX + rng.next() * Config.WW;
            r.y = Config.WY + rng.next() * Config.WH;
            r.v = 650f + rng.next() * 300f;
            rain[i] = r;
        }
        for (int i = 0; i < fallLeaves.length; i++) {
            Leaf l = new Leaf();
            l.x = Config.WX + rng.next() * Config.WW;
            l.y = Config.WY + rng.next() * Config.WH;
            l.v = 25f + rng.next() * 30f;
            l.p = rng.next() * 6f;
            l.c = rng.next();
            fallLeaves[i] = l;
        }
        for (int i = 0; i < clouds.length; i++) {
            Cloud cl = new Cloud();
            cl.x = Config.WX - 60f + rng.next() * (Config.WW + 120f);
            cl.y = Config.WY + 25f + rng.next() * 170f;
            cl.s = 0.6f + rng.next() * 0.8f;
            cl.v = 4f + rng.next() * 8f;
            cl.puffs = new float[5][3];
            for (int j = 0; j < 5; j++) {
                cl.puffs[j][0] = rng.next() * 90f - 45f;
                cl.puffs[j][1] = rng.next() * 24f - 12f;
                cl.puffs[j][2] = 18f + rng.next() * 16f;
            }
            clouds[i] = cl;
        }
        for (float x = Config.WX - 10f; x < Config.WX + Config.WW; ) {
            Building b = new Building();
            b.x = x;
            b.w = 30f + rng.next() * 45f;
            b.h = 50f + rng.next() * 150f;
            for (float wy = Config.WY + Config.WH - b.h + 10f; wy < Config.WY + Config.WH - 30f; wy += 14f) {
                for (float wx = x + 6f; wx < x + b.w - 8f; wx += 11f) {
                    WinLight wl = new WinLight();
                    wl.x = wx; wl.y = wy; wl.on = rng.next() < 0.3f;
                    b.win.add(wl);
                }
            }
            city.add(b);
            x += b.w + 2f;
        }

        Config.Rng rs = new Config.Rng(7);
        ridges[0] = buildRidge(rs, 9, 150f, 225f, 70f, 120f);
        ridges[1] = buildRidge(rs, 7, 80f, 135f, 30f, 65f);
        hills[0] = new float[]{46f, 18f, rs.next() * 6f, 14f, rs.next() * 6f};
        hills[1] = new float[]{26f, 12f, rs.next() * 6f, 8f, rs.next() * 6f};

        for (float x = Config.WX - 20f; x < Config.WX + Config.WW + 20f; ) {
            House hs = new House();
            hs.x = x;
            hs.w = 52f + rs.next() * 26f;
            hs.h = 38f + rs.next() * 16f;
            hs.rh = 18f + rs.next() * 10f;
            hs.y = HORIZON - 6f - rs.next() * 6f;
            hs.wall = HOUSE_WALL[rs.nextInt(HOUSE_WALL.length)];
            hs.roof = HOUSE_ROOF[rs.nextInt(HOUSE_ROOF.length)];
            hs.win = new WinLight[2];
            for (int i = 0; i < 2; i++) {
                WinLight wl = new WinLight();
                wl.x = hs.x + hs.w * (0.22f + i * 0.4f);
                wl.y = hs.y - hs.h * 0.62f;
                wl.on = rs.next() < 0.55f;
                hs.win[i] = wl;
            }
            houses.add(hs);
            x += hs.w + 6f + rs.next() * 22f;
            if (rs.next() < 0.5f) {
                Pine pi = new Pine();
                pi.x = x + 4f;
                pi.h = 44f + rs.next() * 30f;
                pi.y = HORIZON - 4f;
                pines.add(pi);
                x += 18f;
            }
        }
        barnX = Config.WX + 330f + rs.next() * 120f;
        barnY = FIELD_Y + 10f;
        for (int i = 0; i < farTrees.length; i++) {
            farTrees[i][0] = Config.WX + rs.next() * Config.WW;
            farTrees[i][1] = 6f + rs.next() * 7f;
        }
        for (int i = 0; i < bales.length; i++) {
            bales[i][0] = Config.WX + 40f + rs.next() * (Config.WW - 80f);
            bales[i][1] = FIELD_Y + 16f + rs.next() * 22f;
        }

        growTree(Config.WX + 115f, Config.WY + Config.WH - 18f, (float) (-Math.PI / 2.0), 110f, 16f, 0);
    }

    private float[][] buildRidge(Config.Rng rs, int n, float pLo, float pHi, float vLo, float vHi) {
        float[][] pts = new float[n + 1][2];
        for (int i = 0; i <= n; i++) {
            pts[i][0] = Config.WX - 30f + i * (Config.WW + 60f) / n;
            pts[i][1] = (i % 2 != 0) ? (vLo + rs.next() * (vHi - vLo)) : (pLo + rs.next() * (pHi - pLo));
        }
        float[][] out = new float[n * 2 + 1][2];
        int k = 0;
        for (int i = 0; i <= n; i++) {
            out[k++] = pts[i];
            if (i < n) {
                out[k++] = new float[]{
                        (pts[i][0] + pts[i + 1][0]) * 0.5f + rs.next() * 10f - 5f,
                        (pts[i][1] + pts[i + 1][1]) * 0.5f + rs.next() * 24f - 12f
                };
            }
        }
        return out;
    }

    private void growTree(float x, float y, float a, float len, float w, int d) {
        float x2 = x + (float) Math.cos(a) * len;
        float y2 = y + (float) Math.sin(a) * len;
        Branch br = new Branch();
        br.x1 = x; br.y1 = y; br.x2 = x2; br.y2 = y2; br.w = w; br.d = d;
        branches.add(br);
        if (d >= 3) {
            Blob bl = new Blob();
            bl.x = x2; bl.y = y2; bl.r = 14f + rng.next() * 16f; bl.ci = rng.next();
            blobs.add(bl);
        }
        if (d >= 6) return;
        growTree(x2, y2, a - 0.3f - rng.next() * 0.35f, len * (0.68f + rng.next() * 0.12f), w * 0.68f, d + 1);
        growTree(x2, y2, a + 0.3f + rng.next() * 0.35f, len * (0.68f + rng.next() * 0.12f), w * 0.68f, d + 1);
    }

    public void invalidateStill() {
        stillAt = -1e9f;
    }

    public void release() {
        if (stillBmp != null) {
            stillBmp.recycle();
            stillBmp = null;
        }
        if (sunGlowBmp != null) {
            sunGlowBmp.recycle();
            sunGlowBmp = null;
        }
        if (moonGlowBmp != null) {
            moonGlowBmp.recycle();
            moonGlowBmp = null;
        }
        skyShader = null;
        skyEnv = null;
        stillAt = -1e9f;
    }

    public void resize(float k) {
        release();
        int w = Math.max(1, (int) Math.ceil(Config.WW * k) + 2);
        int h = Math.max(1, (int) Math.ceil(Config.WH * k) + 2);
        stillBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        stillDestRect.set(Config.WX, Config.WY, Config.WX + w / k, Config.WY + h / k);
        sunGlowBmp = makeGlowBmp(128, Color.rgb(255, 240, 190));
        moonGlowBmp = makeGlowBmp(128, Color.rgb(255, 245, 210));
    }

    private static Bitmap makeGlowBmp(int size, int rgb) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG);
        float half = size * 0.5f;
        gp.setShader(Config.radial(half, half, half, rgb, Config.withAlpha(rgb, 0f)));
        c.drawRect(0, 0, size, size, gp);
        return b;
    }

    public void draw(Canvas c, float t, float dt, WeatherService.Environment e, float k) {
        c.save();
        c.clipRect(Config.WX, Config.WY, Config.WX + Config.WW, Config.WY + Config.WH);

        // Sky gradient (rebuilt only when Environment refreshes, ~1 Hz)
        if (skyShader == null || skyEnv != e) {
            skyEnv = e;
            for (int i = 0; i < 3; i++) {
                Config.mix(SKY_N[i], SKY_D[i], e.day, tmp1);
                Config.mix(GRAY_N[i], GRAY_D[i], e.day, tmp2);
                Config.mix(tmp1, tmp2, e.cloud * 0.8f, tmp3);
                Config.mix(tmp3, SKY_DUSK[i], e.dusk * 0.75f * (1f - e.cloud * 0.6f), tmp1);
                skyStops[i] = Config.rgb(tmp1);
            }
            skyShader = Config.linear(0, Config.WY, 0, Config.WY + Config.WH, skyStops);
        }
        p.setStyle(Paint.Style.FILL);
        Config.setShader(p, skyShader);
        c.drawRect(Config.WX, Config.WY, Config.WX + Config.WW, Config.WY + Config.WH, p);
        p.setShader(null);

        // Stars
        float starA = (1f - e.day) * (1f - e.cloud);
        if (starA > 0.02f) {
            for (Star s : stars) {
                float a = starA * (0.3f + 0.7f * (float) Math.abs(Math.sin(t * s.s + s.p)));
                p.setColor(Config.argb(255, 255, 255, a));
                c.drawRect(s.x, s.y, s.x + s.r, s.y + s.r, p);
            }
        }

        // Sun & Moon
        float clear = 1f - e.cloud * 0.85f;
        if (e.sunF >= 0f && e.sunF <= 1f) {
            float sx = arcX(e.sunF), sy = arcY(e.sunF);
            if (sunGlowBmp != null) {
                glowPaint.setAlpha(Math.max(0, Math.min(255, Math.round(0.55f * clear * 255f))));
                glowRect.set(sx - 150, sy - 150, sx + 150, sy + 150);
                c.drawBitmap(sunGlowBmp, null, glowRect, glowPaint);
            }
            Config.mix(SUN_DAY, SUN_DUSK, e.dusk, tmp1);
            p.setColor(Config.argb(tmp1, clear));
            c.drawCircle(sx, sy, 30f, p);
        }
        if (e.moonF >= 0f && e.moonF <= 1f) {
            float mx = arcX(e.moonF), my = arcY(e.moonF);
            float a = clear * (1f - e.day);
            if (moonGlowBmp != null) {
                glowPaint.setAlpha(Math.max(0, Math.min(255, Math.round(0.35f * a * 255f))));
                glowRect.set(mx - 120, my - 120, mx + 120, my + 120);
                c.drawBitmap(moonGlowBmp, null, glowRect, glowPaint);
            }
            p.setColor(Config.argb(244, 239, 216, a));
            c.drawCircle(mx, my, 32f, p);
            p.setColor(Config.argb(180, 170, 140, 0.35f * a));
            c.drawCircle(mx - 10, my - 7, 7f, p);
            c.drawCircle(mx + 10, my + 11, 5f, p);
        }

        // Clouds
        Config.mix(CLOUD_N, CLOUD_D, e.day, tmp1);
        Config.mix(tmp1, CLOUD_DUSK, e.dusk * 0.5f, tmp2);
        Config.mix(tmp2, CLOUD_GRAY, e.cloud * 0.5f * e.day, tmp3);
        p.setColor(Config.argb(tmp3, 0.8f));
        int cloudCount = Math.min(clouds.length, Math.round(1f + e.cloud * 6f));
        for (int i = 0; i < cloudCount; i++) {
            Cloud cl = clouds[i];
            cl.x += cl.v * dt;
            if (cl.x > Config.WX + Config.WW + 90f) cl.x = Config.WX - 90f;
            for (float[] pf : cl.puffs) {
                c.drawCircle(cl.x + pf[0] * cl.s, cl.y + pf[1] * cl.s, pf[2] * cl.s, p);
            }
        }

        // Holiday sky events
        if (e.events.contains("fireworks") && e.day < 0.35f) {
            drawFireworks(c, t, dt, e.events.contains("newyear"));
        }
        if (e.events.contains("santa")) {
            drawSantaFly(c, t, e.day < 0.5f);
        }

        // Cached scenery + ground + fence + tree (redrawn once per second)
        float lf = e.lightF;
        if (stillBmp != null) {
            if (t - stillAt > 1f || t < stillAt) {
                stillAt = t;
                stillBmp.eraseColor(Color.TRANSPARENT);
                Canvas sc = new Canvas(stillBmp);
                sc.scale(k, k);
                sc.translate(-Config.WX, -Config.WY);
                drawWindowStill(sc, e, lf);
            }
            c.drawBitmap(stillBmp, null, stillDestRect, bmpPaint);
        }

        // Dog and critters in the yard
        dog.drawYard(c, t, dt, e);

        // Shrub at foot of tree
        p.setStyle(Paint.Style.FILL);
        p.setColor(Config.rgb(Config.shade(BUSH_COL, lf, tmp1)));
        for (float[] b : BUSH) {
            c.drawCircle(Config.TREE_X + b[0], Config.YARD_Y + b[1], b[2], p);
        }
        if (e.snowGround) {
            p.setColor(Config.rgb(Config.shade(SNOW_COL, lf, tmp1)));
            for (float[] b : BUSH) {
                if (b[1] < -5f) {
                    float cx = Config.TREE_X + b[0], cy = Config.YARD_Y + b[1] - b[2] * 0.55f;
                    c.drawOval(cx - b[2] * 0.8f, cy - b[2] * 0.35f, cx + b[2] * 0.8f, cy + b[2] * 0.35f, p);
                }
            }
        }

        // Weather particles
        if (e.snowN > 0) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb(217, 255, 255, 255));
            int n = Math.min(e.snowN, snow.length);
            for (int i = 0; i < n; i++) {
                Snow f = snow[i];
                f.y += f.v * dt;
                if (f.y > Config.WY + Config.WH) {
                    f.y = Config.WY - 4f;
                    f.x = Config.WX + rng.next() * Config.WW;
                }
                float sx = f.x + (float) Math.sin(t * 0.8 + f.p) * 8f;
                c.drawCircle(sx, f.y, f.r, p);
            }
        }
        if (e.raining) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.3f);
            p.setColor(Config.argb(190, 205, 235, 0.35f + 0.25f * e.day));
            for (Rain d : rain) {
                d.y += d.v * dt;
                d.x -= d.v * dt * 0.12f;
                if (d.y > Config.WY + Config.WH) {
                    d.y = Config.WY - 20f;
                    d.x = Config.WX + rng.next() * (Config.WW + 80f);
                }
                c.drawLine(d.x, d.y, d.x + 2f, d.y - 16f, p);
            }
        }
        if ("autumn".equals(e.season) && !e.raining) {
            p.setStyle(Paint.Style.FILL);
            for (Leaf l : fallLeaves) {
                l.y += l.v * dt;
                if (l.y > Config.WY + Config.WH) {
                    l.y = Config.WY - 10f;
                    l.x = Config.WX + rng.next() * Config.WW;
                }
                int idx = Math.min(2, (int) (l.c * 3f));
                p.setColor(Config.rgb(Config.shade(AUTUMN_PAL[idx], lf, tmp1)));
                c.save();
                c.translate(l.x + (float) Math.sin(t + l.p) * 22f, l.y);
                c.rotate((float) Math.toDegrees(t * 2f + l.p));
                c.drawOval(-5f, -2.5f, 5f, 2.5f, p);
                c.restore();
            }
        }

        c.restore();
    }

    private static float arcX(float f) {
        return Config.WX + Config.WW * 0.6f + f * (Config.WW * 0.4f - 45f);
    }

    private static float arcY(float f) {
        return Config.WY + Config.WH * 0.7f - (float) Math.sin(f * Math.PI) * Config.WH * 0.55f;
    }

    private static int[] groundColor(String season) {
        switch (season) {
            case "spring": return new int[]{95, 154, 72};
            case "summer": return new int[]{79, 138, 58};
            case "autumn": return new int[]{138, 106, 58};
            default: return new int[]{110, 100, 80};
        }
    }

    private static int[][] foliagePalette(String season) {
        switch (season) {
            case "spring": return new int[][]{{143, 207, 106}, {118, 188, 88}};
            case "summer": return new int[][]{{63, 138, 58}, {87, 162, 74}, {50, 115, 48}};
            default: return new int[][]{{217, 130, 43}, {184, 69, 42}, {227, 178, 60}};
        }
    }

    private static int[][] fieldPalette(String season) {
        switch (season) {
            case "spring": return new int[][]{{124, 170, 92}, {104, 152, 78}};
            case "summer": return new int[][]{{148, 176, 78}, {196, 180, 92}};
            case "autumn": return new int[][]{{204, 172, 96}, {170, 132, 72}};
            default: return new int[][]{{132, 114, 90}, {116, 100, 80}};
        }
    }

    private void drawWindowStill(Canvas c, WeatherService.Environment e, float lf) {
        drawScenery(c, e, lf);

        // Ground strip
        p.setStyle(Paint.Style.FILL);
        int[] gCol = e.snowGround ? new int[]{232, 238, 246} : groundColor(e.season);
        p.setColor(Config.rgb(Config.shade(gCol, lf, tmp1)));
        c.drawRect(Config.WX, Config.WY + Config.WH - 26f, Config.WX + Config.WW, Config.WY + Config.WH, p);

        drawFence(c, e, lf);

        // Tree branches
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(Config.rgb(Config.shade(new int[]{74, 52, 36}, lf, tmp1)));
        for (Branch b : branches) {
            p.setStrokeWidth(b.w);
            c.drawLine(b.x1, b.y1, b.x2, b.y2, p);
        }
        if ("winter".equals(e.season)) {
            if (e.snowGround) {
                p.setColor(Config.rgb(Config.shade(new int[]{240, 245, 250}, lf, tmp1)));
                for (Branch b : branches) {
                    if (b.d < 6) {
                        p.setStrokeWidth(b.w * 0.45f);
                        c.drawLine(b.x1, b.y1 - b.w * 0.35f, b.x2, b.y2 - b.w * 0.35f, p);
                    }
                }
            }
        } else {
            p.setStyle(Paint.Style.FILL);
            int[][] pal = foliagePalette(e.season);
            for (Blob bl : blobs) {
                int idx = Math.min(pal.length - 1, (int) (bl.ci * pal.length));
                p.setColor(Config.argb(Config.shade(pal[idx], lf, tmp1), 0.93f));
                c.drawCircle(bl.x, bl.y, bl.r, p);
            }
            if ("spring".equals(e.season)) {
                p.setColor(Config.rgb(Config.shade(new int[]{246, 182, 207}, lf, tmp1)));
                for (Blob bl : blobs) {
                    if (bl.ci < 0.5f) {
                        c.drawCircle(bl.x + bl.r * 0.3f, bl.y - bl.r * 0.2f, 3.5f, p);
                        c.drawCircle(bl.x - bl.r * 0.4f, bl.y + bl.r * 0.3f, 3f, p);
                    }
                }
            }
        }
    }

    private void drawScenery(Canvas c, WeatherService.Environment e, float lf) {
        String near = weather.effectiveNear();
        String far = weather.effectiveFar();
        float base = "fields".equals(near) ? FIELD_Y + 4f : HORIZON;
        boolean snowy = e.snowGround;
        int lit = Config.argb(255, 210, 122, 0.85f * (1f - e.day * 0.9f));

        p.setStyle(Paint.Style.FILL);
        if ("mountains".equals(far)) {
            for (int i = 0; i < 2; i++) {
                float[][] rg = ridges[i];
                int[] col = i != 0
                        ? Config.mix(new int[]{20, 24, 42}, new int[]{98, 110, 136}, e.day, tmp1)
                        : Config.mix(new int[]{30, 36, 60}, new int[]{138, 150, 176}, e.day, tmp1);
                c.save();
                path.reset();
                path.moveTo(Config.WX - 30f, base);
                for (float[] pt : rg) path.lineTo(pt[0], base - pt[1]);
                path.lineTo(Config.WX + Config.WW + 30f, base);
                path.close();
                p.setColor(Config.rgb(col));
                c.drawPath(path, p);
                if (i == 0 || snowy || "winter".equals(e.season)) {
                    c.clipPath(path);
                    p.setColor(Config.rgb(Config.mix(col, new int[]{250, 252, 255}, 0.55f + 0.3f * e.day, tmp2)));
                    path.reset();
                    path.moveTo(Config.WX - 30f, Config.WY);
                    for (float[] pt : rg) {
                        path.lineTo(pt[0], base - (i != 0 ? 105f : 175f) + (float) Math.sin(pt[0] * 0.7f) * 8f);
                    }
                    path.lineTo(Config.WX + Config.WW + 30f, Config.WY);
                    path.close();
                    c.drawPath(path, p);
                }
                c.restore();
            }
        } else if ("hills".equals(far)) {
            int[] g = snowy ? new int[]{214, 222, 234} : groundColor(e.season);
            for (int i = 0; i < 2; i++) {
                float[] h = hills[i];
                Config.mix(g, new int[]{120, 140, 170}, i != 0 ? 0.15f : 0.4f, tmp1);
                p.setColor(Config.rgb(Config.shade(tmp1, lf * (i != 0 ? 0.85f : 0.95f), tmp2)));
                path.reset();
                path.moveTo(Config.WX, base);
                for (float x = Config.WX; x <= Config.WX + Config.WW; x += 8f) {
                    float hy = h[0] + h[1] * (float) Math.sin(x / 70f + h[2]) + h[3] * (float) Math.sin(x / 31f + h[4]);
                    path.lineTo(x, base - hy);
                }
                path.lineTo(Config.WX + Config.WW, base);
                path.close();
                c.drawPath(path, p);
            }
        }

        if ("city".equals(near)) {
            int bCol = Config.rgb(Config.mix(new int[]{12, 15, 34}, new int[]{96, 110, 140}, e.day * 0.8f, tmp1));
            for (Building b : city) {
                p.setColor(bCol);
                c.drawRect(b.x, Config.WY + Config.WH - b.h, b.x + b.w, Config.WY + Config.WH, p);
                p.setColor(lit);
                for (WinLight w : b.win) {
                    if (rng.next() < 0.012f) w.on = !w.on;
                    if (w.on) c.drawRect(w.x, w.y, w.x + 5f, w.y + 7f, p);
                }
            }
        } else if ("suburbs".equals(near)) {
            int[] strip = snowy ? new int[]{220, 228, 238}
                    : Config.mix(groundColor(e.season), new int[]{90, 110, 90}, 0.3f, tmp1);
            p.setColor(Config.rgb(Config.shade(strip, lf * 0.9f, tmp2)));
            c.drawRect(Config.WX, HORIZON - 14f, Config.WX + Config.WW, HORIZON, p);
            for (Pine pi : pines) drawPine(c, pi.x, pi.y, pi.h, lf, snowy);
            for (House hs : houses) {
                p.setColor(Config.rgb(Config.shade(hs.wall, lf, tmp1)));
                c.drawRect(hs.x, hs.y - hs.h, hs.x + hs.w, hs.y, p);
                p.setColor(Config.rgb(Config.shade(hs.roof, lf, tmp1)));
                path.reset();
                path.moveTo(hs.x - 5f, hs.y - hs.h);
                path.lineTo(hs.x + hs.w * 0.5f, hs.y - hs.h - hs.rh);
                path.lineTo(hs.x + hs.w + 5f, hs.y - hs.h);
                path.close();
                c.drawPath(path, p);
                if (snowy) {
                    p.setColor(Config.rgb(Config.shade(new int[]{240, 245, 250}, lf, tmp1)));
                    path.reset();
                    path.moveTo(hs.x - 2f, hs.y - hs.h - 2f);
                    path.lineTo(hs.x + hs.w * 0.5f, hs.y - hs.h - hs.rh);
                    path.lineTo(hs.x + hs.w + 2f, hs.y - hs.h - 2f);
                    path.lineTo(hs.x + hs.w * 0.5f, hs.y - hs.h - hs.rh + 6f);
                    path.close();
                    c.drawPath(path, p);
                }
                int offWin = Config.rgb(Config.shade(new int[]{70, 82, 98}, lf, tmp1));
                for (WinLight w : hs.win) {
                    p.setColor(offWin);
                    c.drawRect(w.x, w.y, w.x + 9f, w.y + 9f, p);
                    if (rng.next() < 0.009f) w.on = !w.on;
                    if (w.on) {
                        p.setColor(lit);
                        c.drawRect(w.x, w.y, w.x + 9f, w.y + 9f, p);
                    }
                }
                Config.mix(hs.roof, new int[]{60, 40, 30}, 0.4f, tmp1);
                p.setColor(Config.rgb(Config.shade(tmp1, lf, tmp2)));
                c.drawRect(hs.x + hs.w * 0.44f, hs.y - 15f, hs.x + hs.w * 0.44f + 8f, hs.y, p);
            }
        } else {
            int[][] pal = fieldPalette(snowy ? "winter" : e.season);
            float y = FIELD_Y;
            for (int i = 0; y < HORIZON; i++) {
                float hgt = 2f + i * 1.3f;
                int[] col = snowy ? (i % 2 != 0 ? new int[]{226, 232, 242} : new int[]{214, 222, 234}) : pal[i % 2];
                p.setColor(Config.rgb(Config.shade(col, lf, tmp1)));
                c.drawRect(Config.WX, y, Config.WX + Config.WW, y + hgt + 1f, p);
                y += hgt;
            }
            p.setColor(Config.rgb(Config.shade(new int[]{38, 62, 40}, lf, tmp1)));
            for (float[] tr : farTrees) {
                c.drawCircle(tr[0], FIELD_Y - tr[1] * 0.6f, tr[1], p);
            }
            drawBarn(c, barnX, barnY, lf, snowy, lit);
            if (!snowy && ("summer".equals(e.season) || "autumn".equals(e.season))) {
                p.setColor(Config.rgb(Config.shade(new int[]{206, 170, 84}, lf, tmp1)));
                for (float[] b : bales) {
                    c.drawCircle(b[0], b[1], 5f + (b[1] - FIELD_Y) * 0.12f, p);
                }
            }
        }
    }

    private void drawPine(Canvas c, float x, float y, float h, float lf, boolean snowy) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Config.rgb(Config.shade(new int[]{66, 48, 34}, lf, tmp1)));
        c.drawRect(x - 2f, y - 8f, x + 2f, y, p);
        for (int i = 0; i < 3; i++) {
            float w = h * (0.42f - i * 0.1f), ty = y - 6f - i * h * 0.26f;
            p.setColor(Config.rgb(Config.shade(new int[]{38, 82, 56}, lf, tmp1)));
            path.reset();
            path.moveTo(x - w, ty);
            path.lineTo(x, ty - h * 0.42f);
            path.lineTo(x + w, ty);
            path.close();
            c.drawPath(path, p);
            if (snowy) {
                p.setColor(Config.rgb(Config.shade(new int[]{236, 242, 250}, lf, tmp1)));
                path.reset();
                path.moveTo(x - w * 0.4f, ty - h * 0.26f);
                path.lineTo(x, ty - h * 0.42f);
                path.lineTo(x + w * 0.4f, ty - h * 0.26f);
                path.close();
                c.drawPath(path, p);
            }
        }
    }

    private void drawBarn(Canvas c, float x, float y, float lf, boolean snowy, int lit) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Config.rgb(Config.shade(new int[]{176, 180, 186}, lf, tmp1)));
        c.drawRect(x + 50, y - 46, x + 66, y, p);
        c.drawArc(x + 50, y - 54, x + 66, y - 38, 180f, 180f, true, p);

        p.setColor(Config.rgb(Config.shade(new int[]{158, 44, 36}, lf, tmp1)));
        c.drawRect(x, y - 30, x + 46, y, p);
        path.reset();
        path.moveTo(x - 4, y - 30);
        path.lineTo(x + 8, y - 44);
        path.lineTo(x + 38, y - 44);
        path.lineTo(x + 50, y - 30);
        path.close();
        c.drawPath(path, p);
        if (snowy) {
            p.setColor(Config.rgb(Config.shade(new int[]{240, 245, 250}, lf, tmp1)));
            c.drawRect(x + 6, y - 46, x + 40, y - 42, p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(Config.rgb(Config.shade(new int[]{236, 230, 220}, lf, tmp1)));
        c.drawRect(x + 16, y - 18, x + 30, y, p);
        c.drawLine(x + 16, y - 18, x + 30, y, p);
        c.drawLine(x + 30, y - 18, x + 16, y, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(lit);
        c.drawRect(x + 20, y - 27, x + 26, y - 22, p);
    }

    private void drawFence(Canvas c, WeatherService.Environment e, float lf) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Config.rgb(Config.shade(new int[]{176, 168, 154}, lf, tmp1)));
        c.drawRect(Config.WX, FENCE_TOP + 7f, Config.WX + Config.WW, FENCE_TOP + 10f, p);
        c.drawRect(Config.WX, FENCE_BASE - 9f, Config.WX + Config.WW, FENCE_BASE - 6f, p);
        p.setColor(Config.rgb(Config.shade(new int[]{232, 226, 214}, lf, tmp1)));
        for (float x = Config.WX + 2f; x < Config.WX + Config.WW; x += 11f) {
            path.reset();
            path.moveTo(x, FENCE_BASE);
            path.lineTo(x, FENCE_TOP + 3f);
            path.lineTo(x + 3.5f, FENCE_TOP);
            path.lineTo(x + 7f, FENCE_TOP + 3f);
            path.lineTo(x + 7f, FENCE_BASE);
            path.close();
            c.drawPath(path, p);
        }
        if (e.snowGround) {
            p.setColor(Config.rgb(Config.shade(new int[]{246, 249, 252}, lf, tmp1)));
            for (float x = Config.WX + 2f; x < Config.WX + Config.WW; x += 11f) {
                c.drawRect(x - 0.5f, FENCE_TOP - 1.5f, x + 7.5f, FENCE_TOP + 1.5f, p);
            }
        }
    }

    private void drawFireworks(Canvas c, float t, float dt, boolean grand) {
        if (t > fwNext) {
            fwNext = t + (grand ? rng.range(0.15f, 0.7f) : rng.range(0.6f, 2.2f));
            Rocket r = new Rocket();
            r.x = rng.range(Config.WX + 60f, Config.WX + Config.WW - 60f);
            r.y = Config.WY + Config.WH - 40f;
            r.ty = rng.range(Config.WY + 50f, Config.WY + 210f);
            r.v = rng.range(260f, 340f);
            r.col = FW_COLS[rng.nextInt(FW_COLS.length)];
            rockets.add(r);
        }

        addPaint.setStyle(Paint.Style.FILL);
        for (Iterator<Flash> it = flashes.iterator(); it.hasNext(); ) {
            Flash f = it.next();
            Config.setShader(addPaint, Config.radial(f.x, f.y, 150f, Config.argb(f.col, 0.22f * f.a), Color.TRANSPARENT));
            c.drawRect(f.x - 150, f.y - 150, f.x + 150, f.y + 150, addPaint);
            addPaint.setShader(null);
            f.a -= dt * 2f;
            if (f.a <= 0f) it.remove();
        }

        for (Iterator<Rocket> it = rockets.iterator(); it.hasNext(); ) {
            Rocket r = it.next();
            r.y -= r.v * dt;
            addPaint.setColor(Color.argb(230, 255, 220, 160));
            c.drawRect(r.x - 1f, r.y, r.x + 1f, r.y + 7f, addPaint);
            if (r.y <= r.ty) {
                Flash fl = new Flash();
                fl.x = r.x; fl.y = r.y; fl.a = 1f; fl.col = r.col;
                flashes.add(fl);
                for (int i = 0; i < 70; i++) {
                    double a = i / 70.0 * Math.PI * 2.0;
                    float s = rng.range(90f, 170f);
                    Spark sp = new Spark();
                    sp.x = r.x; sp.y = r.y;
                    sp.vx = (float) (Math.cos(a) * s);
                    sp.vy = (float) (Math.sin(a) * s);
                    sp.life = 1f;
                    sp.col = r.col;
                    sparks.add(sp);
                }
                it.remove();
            }
        }

        addPaint.setStrokeCap(Paint.Cap.ROUND);
        for (Iterator<Spark> it = sparks.iterator(); it.hasNext(); ) {
            Spark s = it.next();
            s.vy += 55f * dt;
            float drag = 1f - dt * 0.9f;
            s.vx *= drag;
            s.vy *= drag;
            s.x += s.vx * dt;
            s.y += s.vy * dt;
            s.life -= dt * 0.6f;
            if (s.life <= 0f) {
                it.remove();
                continue;
            }
            addPaint.setStyle(Paint.Style.STROKE);
            addPaint.setStrokeWidth(3.5f);
            addPaint.setColor(Config.argb(s.col, s.life));
            c.drawLine(s.x - s.vx * 0.09f, s.y - s.vy * 0.09f, s.x, s.y, addPaint);
            addPaint.setStyle(Paint.Style.FILL);
            addPaint.setColor(Config.argb(255, 255, 255, s.life * 0.8f));
            c.drawRect(s.x - 1.5f, s.y - 1.5f, s.x + 1.5f, s.y + 1.5f, addPaint);
        }
    }

    private void drawSantaFly(Canvas c, float t, boolean night) {
        if (santaStart < 0f && t > santaNext) {
            santaStart = t;
            santaDir = rng.next() < 0.5f ? -1f : 1f;
            santaY = rng.range(Config.WY + 70f, Config.WY + 190f);
        }
        if (santaStart < 0f) return;
        float k = (t - santaStart) / 9f;
        if (k > 1f) {
            santaStart = -1f;
            santaNext = t + rng.range(60f, 180f);
            return;
        }
        float span = Config.WW + 520f;
        float x = santaDir > 0f ? Config.WX - 260f + k * span : Config.WX + Config.WW + 260f - k * span;
        c.save();
        c.translate(x, santaY + (float) Math.sin(k * Math.PI * 3.0) * 10f - k * 20f);
        c.scale(santaDir * 0.5f, 0.5f);
        drawSleigh(c, t, night);
        c.restore();
    }

    private void drawReindeer(Canvas c, float x, float t, int i, boolean nose) {
        float y = (float) Math.sin(t * 9f + i) * 3f;
        float g = (float) Math.sin(t * 12f + i);
        c.save();
        c.translate(x, y);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(Color.parseColor("#6a4428"));
        p.setStrokeWidth(4f);
        float[][] legs = {{-16, 0}, {-10, 2}, {12, 1}, {18, 3}};
        for (float[] leg : legs) {
            float a = (float) Math.sin(t * 12f + i + leg[1]) * 0.7f;
            c.drawLine(leg[0], 4, leg[0] + (float) Math.sin(a) * 16f, 4 + (float) Math.cos(a) * 16f, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#8a5a34"));
        c.save();
        c.rotate((float) Math.toDegrees(-0.08));
        c.drawOval(-25, -11, 25, 11, p);
        c.restore();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(7f);
        c.drawLine(18, -4, 28, -18 + g, p);
        p.setStyle(Paint.Style.FILL);
        c.save();
        c.translate(32, -20 + g);
        c.rotate((float) Math.toDegrees(0.3));
        c.drawOval(-9, -6, 9, 6, p);
        c.restore();
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.parseColor("#d8c09a"));
        p.setStrokeWidth(2.2f);
        c.drawLine(28, -25 + g, 22, -40 + g, p);
        c.drawLine(25, -33 + g, 17, -36 + g, p);
        c.drawLine(31, -25 + g, 33, -41 + g, p);
        c.drawLine(32, -34 + g, 39, -38 + g, p);
        if (nose) {
            addPaint.setStyle(Paint.Style.FILL);
            Config.setShader(addPaint, Config.radial(41, -18 + g, 16f, Color.argb(153, 255, 60, 60), Color.TRANSPARENT));
            c.drawRect(25, -34 + g, 57, -2 + g, addPaint);
            addPaint.setShader(null);
            p.setColor(Color.parseColor("#ff3b3b"));
        } else {
            p.setColor(Color.parseColor("#2a1a10"));
        }
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(40, -18 + g, 3.2f, p);
        c.restore();
    }

    private void drawSleigh(Canvas c, float t, boolean night) {
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.argb(204, 200, 170, 120));
        p.setStrokeWidth(2f);
        c.drawLine(40, -12, 305, -6, p);
        for (int i = 0; i < 3; i++) {
            drawReindeer(c, 130f + i * 85f, t, i, i == 2 && night);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#6a3a1c")); c.drawCircle(-36, -38, 17, p);
        p.setColor(Color.parseColor("#c4262e")); c.drawCircle(-12, -38, 15, p);
        p.setColor(Color.parseColor("#f1d3b5")); c.drawCircle(-6, -58, 8, p);
        p.setColor(Color.parseColor("#f4f4f4")); c.drawCircle(-2, -52, 8, p);
        p.setColor(Color.parseColor("#c4262e"));
        path.reset(); path.moveTo(-14, -62); path.lineTo(2, -64); path.lineTo(-14, -80); path.close();
        c.drawPath(path, p);
        p.setColor(Color.parseColor("#f4f4f4"));
        c.drawCircle(-15, -80, 3.5f, p);
        c.drawRect(-15, -66, 3, -62, p);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.parseColor("#c4262e"));
        p.setStrokeWidth(5f);
        c.drawLine(-4, -44, 8, -60f + (float) Math.sin(t * 6f) * 5f, p);

        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#b3202a"));
        path.reset();
        path.moveTo(-58, -34);
        path.quadTo(-66, 8, -28, 8);
        path.lineTo(34, 8);
        path.quadTo(52, 4, 50, -22);
        path.lineTo(36, -20);
        path.lineTo(30, -6);
        path.lineTo(-40, -6);
        path.lineTo(-44, -34);
        path.close();
        c.drawPath(path, p);

        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.parseColor("#e0b84a"));
        p.setStrokeWidth(3f);
        path.reset();
        path.moveTo(-62, 18);
        path.lineTo(42, 18);
        path.quadTo(62, 18, 58, 2);
        c.drawPath(path, p);
        c.drawLine(-30, 8, -30, 18, p);
        c.drawLine(20, 8, 20, 18, p);
    }
}
