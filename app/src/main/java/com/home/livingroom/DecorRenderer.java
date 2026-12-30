package com.home.livingroom;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Iterator;
import java.util.List;

/**
 * Renders animated interior elements: fireplace fire/embers/smoke, mantel candles,
 * corner holiday decorations (potted plant, cached Christmas tree, Halloween pumpkins,
 * Harvest mums, Valentine's roses + heart balloon, St. Patrick's shamrocks, Easter tulips),
 * wall clock hands, and room lighting + dust motes.
 */
public final class DecorRenderer {

    private static final class FlameState {
        float level = 1f;
        int target = 1;
        final float outMins, relightMins, fade, grow;
        float outAt = -99f, litAt = -99f;

        FlameState(float outMins, float relightMins, float fade, float grow) {
            this.outMins = outMins;
            this.relightMins = relightMins;
            this.fade = fade;
            this.grow = grow;
        }
    }

    private static final class Ember {
        float life, x = Float.NaN, p = 0f;
    }

    private static final class Smoke {
        float x, y, r, a, p;
    }

    private static final class Mote {
        float x, y, p, a;
    }

    private static final float[][] TIERS = {{778, 88, 112}, {708, 72, 106}, {642, 56, 100}, {582, 40, 96}};
    private static final int[][] LIGHT_COLS = {{255, 80, 80}, {255, 210, 90}, {110, 190, 255}, {120, 255, 150}};
    private static final int[] LAYER_N = {5, 6, 5};
    private static final float[] LAYER_W = {76f, 52f, 30f};
    private static final float[] LAYER_H = {185f, 145f, 95f};
    private static final int[][] LAYER_RGB = {{255, 70, 20}, {255, 140, 30}, {255, 230, 140}};
    private static final float[] LAYER_O = {0.5f, 0.6f, 0.75f};

    private final List<float[]> ornaments = new ArrayList<>(); // [x, y, color]
    private final List<float[]> lights = new ArrayList<>();    // [x, y]

    private final Config.Rng rng;
    private final FlameState fireFlame = new FlameState(90f, 5f, 1f / 25f, 1f / 6f);
    private final FlameState c1Flame = new FlameState(60f, 3f, 4f, 2f);
    private final FlameState c2Flame = new FlameState(60f, 3f, 4f, 2f);
    private final FlameState[] allFlames = {fireFlame, c1Flame, c2Flame};

    private final Ember[] embers = new Ember[26];
    private final List<Smoke> smokes = new ArrayList<>();
    private final Mote[] motes = new Mote[30];

    // Cached offscreen bitmaps (Christmas tree, light glows, steady room glows)
    private Bitmap treeBmp;
    private float treeK = 0f;
    private final RectF treeDestRect = new RectF();
    private final RectF tmpRect = new RectF();
    private final RectF fireGlowRect = new RectF(1420 - 720, 720 - 720, 1420 + 720, 720 + 720);
    private final RectF lampGlowRect = new RectF(110 - 560, 420 - 560, 110 + 560, 420 + 560);
    private final RectF emberGlowRect = new RectF(1420 - 110, 786 - 110, 1420 + 110, 786 + 110);
    private final RectF hearthGlowRect = new RectF(1420 - 160, 788 - 160, 1420 + 160, 788 + 160);
    private final Bitmap[] lightGlows = new Bitmap[4];
    private Bitmap fireRoomGlow;
    private Bitmap lampRoomGlow;
    private final LinearGradient[] flameShaders = new LinearGradient[3];
    private final LinearGradient candleFlameShader;
    private final Matrix shaderMatrix = new Matrix();

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint addPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint screenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint addBmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final Path archPath = new Path();
    private final int[] tmpRgb = new int[3];

    public DecorRenderer(Config.Rng rng) {
        this.rng = rng;
        addPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
        addBmpPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
        screenPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
        Config.buildArchPath(archPath);
        for (int li = 0; li < 3; li++) {
            int[] rgb = LAYER_RGB[li];
            float o = LAYER_O[li];
            flameShaders[li] = Config.linear(0f, 0f, 0f, -1f,
                    Config.argb(rgb, o), Config.argb(rgb, o * 0.6f), Config.argb(rgb, 0f));
        }
        candleFlameShader = Config.linear(0f, 0f, 0f, -1f,
                Color.argb(255, 255, 240, 180), Color.argb(230, 255, 160, 50), Color.argb(0, 255, 120, 30));

        for (int i = 0; i < embers.length; i++) {
            Ember e = new Ember();
            e.life = rng.next();
            embers[i] = e;
        }
        for (int i = 0; i < motes.length; i++) {
            Mote m = new Mote();
            m.x = 40f + rng.next() * 500f;
            m.y = 300f + rng.next() * 480f;
            m.p = rng.next() * 6f;
            m.a = 0.1f + rng.next() * 0.25f;
            motes[i] = m;
        }

        int[] ornCols = {Color.parseColor("#d23a2e"), Color.parseColor("#e8b93c"),
                Color.parseColor("#4a7bd0"), Color.parseColor("#d8d8e0")};
        for (int ti = 0; ti < TIERS.length; ti++) {
            float yb = TIERS[ti][0], w = TIERS[ti][1], h = TIERS[ti][2];
            int n = 6 - ti;
            float hw = w * 0.46f;
            for (int i = 0; i < n; i++) {
                ornaments.add(new float[]{
                        940f - hw + hw * 2f * (i + 0.5f) / n,
                        yb - h * 0.42f + (i % 2 != 0 ? -7f : 7f),
                        ornCols[(i + ti) % 4]
                });
            }
            for (int i = 0; i <= 8; i++) {
                float f = i / 8f;
                float y = yb - 14f - (float) Math.sin(f * Math.PI) * -8f - h * 0.1f;
                lights.add(new float[]{940f - w * 0.85f + f * w * 1.7f, y});
            }
        }
    }

    public void release() {
        if (treeBmp != null) { treeBmp.recycle(); treeBmp = null; }
        treeK = 0f;
        for (int i = 0; i < lightGlows.length; i++) {
            if (lightGlows[i] != null) { lightGlows[i].recycle(); lightGlows[i] = null; }
        }
        if (fireRoomGlow != null) { fireRoomGlow.recycle(); fireRoomGlow = null; }
        if (lampRoomGlow != null) { lampRoomGlow.recycle(); lampRoomGlow = null; }
    }

    public void resize() {
        release();
        // Pre-render steady room glow textures (from ROADMAP.md optimization!) to avoid per-frame RadialGradients
        fireRoomGlow = makeGlowTexture(256, Color.rgb(255, 120, 40), Color.rgb(255, 90, 30));
        lampRoomGlow = makeGlowTexture(256, Color.rgb(255, 195, 120), Color.rgb(255, 170, 90));
    }

    private static Bitmap makeGlowTexture(int size, int innerRgb, int outerRgb) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG);
        float half = size * 0.5f;
        gp.setShader(Config.radial(half, half, half, innerRgb, Config.withAlpha(outerRgb, 0f)));
        c.drawRect(0, 0, size, size, gp);
        return b;
    }

    /** Immediately aligns flames with preview overrides (e.g. --es fire out/on or nighttime hour). */
    public void applyPreviewFlames(float t, WeatherService.Environment e) {
        if (Boolean.TRUE.equals(e.fireOut)) {
            for (FlameState f : allFlames) {
                f.target = 0;
                f.level = 0f;
                f.outAt = t;
            }
        } else if (Boolean.FALSE.equals(e.fireOut) || e.day < 0.4f) {
            for (FlameState f : allFlames) {
                f.target = 1;
                f.level = 1f;
                f.litAt = t - 2f; // steady lit flame without a jarring flash on screenshot
            }
        }
    }

    public void updateFlames(float t, float dt, WeatherService.Environment e) {
        float per = dt * e.timeSpeed / 60f;
        for (FlameState f : allFlames) {
            if (Boolean.TRUE.equals(e.fireOut)) {
                if (f.target != 0) {
                    f.target = 0;
                    f.outAt = t;
                }
            } else if (Boolean.FALSE.equals(e.fireOut)) {
                if (f.target == 0) {
                    f.target = 1;
                    f.litAt = t;
                }
            } else if (f.target == 1 && e.day > 0.6f && rng.next() < per / f.outMins) {
                f.target = 0;
                f.outAt = t;
            } else if (f.target == 0 && e.day < 0.4f && rng.next() < per / f.relightMins) {
                f.target = 1;
                f.litAt = t;
            }
            f.level = f.target != 0 ? Math.min(1f, f.level + dt * f.grow) : Math.max(0f, f.level - dt * f.fade);
        }
    }

    public void drawFireAndCandles(Canvas c, float t, float dt) {
        drawFire(c, t, dt);
        drawCandle(c, 1210f, 357f, t, 1f, c1Flame);
        drawCandle(c, 1246f, 375f, t, 4f, c2Flame);
    }

    private void drawFire(Canvas c, float t, float dt) {
        float L0 = fireFlame.level, base = 788f;
        if (L0 < 0.6f && rng.next() < dt * 5f) {
            Smoke s = new Smoke();
            s.x = 1380f + rng.next() * 80f;
            s.y = 780f;
            s.r = 5f;
            s.a = 0.22f * (1f - L0);
            s.p = rng.next() * 6f;
            smokes.add(s);
        }

        c.save();
        c.clipPath(archPath);

        // Chimney smoke
        p.setStyle(Paint.Style.FILL);
        for (Iterator<Smoke> it = smokes.iterator(); it.hasNext(); ) {
            Smoke s = it.next();
            s.y -= 28f * dt;
            s.r += 5f * dt;
            s.a -= 0.035f * dt;
            if (s.a <= 0f) {
                it.remove();
                continue;
            }
            p.setColor(Config.argb(150, 150, 160, s.a));
            c.drawCircle(s.x + (float) Math.sin(t + s.p) * 10f, s.y, s.r, p);
        }

        // Embers glow on logs (reusing pre-rendered glow texture)
        addPaint.setStyle(Paint.Style.FILL);
        float ember = 0.7f + 0.3f * (float) Math.sin(t * 1.3);
        if (fireRoomGlow != null) {
            addBmpPaint.setAlpha(Math.min(255, Math.round(0.35f * ember * (1f - L0 * 0.5f) * 255f)));
            c.drawBitmap(fireRoomGlow, null, emberGlowRect, addBmpPaint);
        }

        if (t - fireFlame.litAt < 0.8f) {
            float k = 1f - (t - fireFlame.litAt) / 0.8f;
            Config.setShader(addPaint, Config.radial(1420, 770, 90,
                    Config.argb(255, 230, 150, 0.8f * k), Color.argb(0, 255, 200, 100)));
            c.drawRect(1330, 680, 1510, 860, addPaint);
            addPaint.setShader(null);
        }

        if (L0 > 0.02f) {
            if (fireRoomGlow != null) {
                addBmpPaint.setAlpha(Math.min(255, Math.round(0.55f * L0 * 255f)));
                c.drawBitmap(fireRoomGlow, null, hearthGlowRect, addBmpPaint);
            }

            for (int li = 0; li < 3; li++) {
                int n = LAYER_N[li];
                LinearGradient shader = flameShaders[li];
                for (int i = 0; i < n; i++) {
                    float seed = i * 7.3f + li * 13f;
                    float bx = 1335f + (i + 0.5f) * (170f / n) + Config.nz(t * 1.3f + seed) * 8f;
                    float h = LAYER_H[li] * L0 * (0.65f + 0.35f * (Config.nz(t * 4f + seed) * 0.5f + 0.5f));
                    float w = LAYER_W[li] * (0.5f + 0.5f * L0) * (0.8f + 0.2f * Config.nz(t * 5f + seed));
                    shaderMatrix.setScale(1f, Math.max(1f, h));
                    shaderMatrix.postTranslate(0f, base);
                    shader.setLocalMatrix(shaderMatrix);
                    Config.setShader(addPaint, shader);
                    drawTongue(c, addPaint, bx, base, w, h, Config.nz(t * 3f + seed) * 22f * L0);
                }
            }
            addPaint.setShader(null);
        }
        addBmpPaint.setAlpha(255);

        // Rising embers
        for (Ember e : embers) {
            e.life += dt * (0.4f + e.p);
            if (e.life >= 1f) {
                e.life = 0f;
                e.x = 1350f + rng.next() * 140f;
                e.p = rng.next() * 0.5f;
            }
            if (Float.isNaN(e.x) || L0 < 0.3f) continue;
            float y = base - e.life * 200f;
            float x = e.x + Config.nz(t * 2f + e.p * 20f) * 15f * e.life;
            addPaint.setColor(Config.argb(255, (int) (150 + 60 * (1f - e.life)), 60, 1f - e.life));
            c.drawRect(x, y, x + 2.5f, y + 2.5f, addPaint);
        }
        c.restore();
    }

    private void drawTongue(Canvas c, Paint paint, float bx, float base, float w, float h, float sway) {
        path.reset();
        path.moveTo(bx - w * 0.5f, base);
        path.cubicTo(bx - w * 0.5f, base - h * 0.5f, bx + sway - w * 0.15f, base - h * 0.75f, bx + sway, base - h);
        path.cubicTo(bx + sway + w * 0.15f, base - h * 0.75f, bx + w * 0.5f, base - h * 0.5f, bx + w * 0.5f, base);
        path.close();
        c.drawPath(path, paint);
    }

    private void drawCandle(Canvas c, float x, float y, float t, float seed, FlameState fl) {
        float L = fl.level, out = t - fl.outAt;
        if (L < 0.05f) {
            if (fl.target == 0 && out < 5f) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.5f);
                p.setColor(Config.argb(190, 190, 200, 0.4f * (1f - out / 5f)));
                path.reset();
                path.moveTo(x, y);
                for (int i = 1; i <= 10; i++) {
                    path.lineTo(x + (float) Math.sin(i * 0.8f - out * 3f) * i * 0.9f, y - i * 5f - out * 4f);
                }
                c.drawPath(path, p);
            }
            return;
        }
        float f = (1f + Config.nz(t * 9f + seed) * 0.12f) * L;
        float sw = Config.nz(t * 4f + seed) * 1.5f;
        addPaint.setStyle(Paint.Style.FILL);
        if (lampRoomGlow != null) {
            addBmpPaint.setAlpha(Math.min(255, Math.round(0.35f * L * 255f)));
            tmpRect.set(x - 60f, y - 68f, x + 60f, y + 52f);
            c.drawBitmap(lampRoomGlow, null, tmpRect, addBmpPaint);
            addBmpPaint.setAlpha(255);
        }
        if (t - fl.litAt < 0.5f) {
            float k = 1f - (t - fl.litAt) / 0.5f;
            drawGlow(c, x, y - 8f, 30f, Config.argb(255, 230, 160, k * 0.8f));
        }
        float fh = Math.max(1f, 18f * f);
        shaderMatrix.setScale(1f, fh);
        shaderMatrix.postTranslate(0f, y);
        candleFlameShader.setLocalMatrix(shaderMatrix);
        Config.setShader(addPaint, candleFlameShader);
        drawTongue(c, addPaint, x, y, 8f, fh, sw);
        addPaint.setShader(null);
    }

    private void drawGlow(Canvas c, float x, float y, float r, int col) {
        addPaint.setStyle(Paint.Style.FILL);
        Config.setShader(addPaint, Config.radial(x, y, r, col, Color.TRANSPARENT));
        c.drawRect(x - r, y - r, x + r, y + r, addPaint);
        addPaint.setShader(null);
    }

    public void drawDecor(Canvas c, float t, WeatherService.Environment e, float k) {
        String h = e.holidayDecor;
        switch (h) {
            case "christmas": drawChristmas(c, t, k); break;
            case "halloween": drawHalloween(c, t); break;
            case "harvest": drawHarvest(c, t); break;
            case "valentines": drawValentines(c, t); break;
            case "stpatricks": drawStPatricks(c, t); break;
            case "easter": drawEasterDecor(c, t); break;
            default:
                drawPot(c, 0);
                drawLeaves(c, t, 9, new int[]{Color.parseColor("#2f6b3a"), Color.parseColor("#3f8a4b")}, 75f);
                break;
        }
    }

    private void drawPot(Canvas c, int bandColor) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#9a5a3a"));
        path.reset();
        path.moveTo(895, 728); path.lineTo(985, 728); path.lineTo(974, 800); path.lineTo(906, 800); path.close();
        c.drawPath(path, p);
        p.setColor(Color.parseColor("#b06a45"));
        c.drawRect(889, 718, 991, 732, p);
        if (bandColor != 0) {
            p.setColor(bandColor);
            c.drawRect(898, 748, 982, 758, p);
        }
    }

    private void drawLeaves(Canvas c, float t, int n, int[] cols, float len) {
        for (int i = 0; i < n; i++) {
            float a = -1.25f + i * (2.5f / (n - 1)) + (float) Math.sin(t * 0.7f + i * 0.9f) * 0.035f;
            float L = len + ((i * 37) % 40);
            float w = 15f + (i % 3) * 3f;
            c.save();
            c.translate(940, 724);
            c.rotate((float) Math.toDegrees(a));
            p.setStyle(Paint.Style.FILL);
            p.setColor(cols[i % cols.length]);
            path.reset();
            path.moveTo(0, 0);
            path.quadTo(w, -L * 0.5f, 0, -L);
            path.quadTo(-w, -L * 0.5f, 0, 0);
            path.close();
            c.drawPath(path, p);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(Color.argb(64, 0, 0, 0));
            p.setStrokeWidth(1.5f);
            c.drawLine(0, 0, 0, -L * 0.9f, p);
            c.restore();
        }
    }

    private void drawHeart(Canvas c, float x, float y, float s) {
        path.reset();
        path.moveTo(x, y + s * 0.35f);
        path.cubicTo(x - s, y - s * 0.35f, x - s * 0.45f, y - s * 1.05f, x, y - s * 0.5f);
        path.cubicTo(x + s * 0.45f, y - s * 1.05f, x + s, y - s * 0.35f, x, y + s * 0.35f);
        path.close();
        c.drawPath(path, p);
    }

    private void drawTreeBody(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#9e2a2a"));
        c.drawOval(940 - 92, 798 - 14, 940 + 92, 798 + 14, p);
        p.setColor(Color.parseColor("#4a2f1c"));
        c.drawRect(932, 772, 948, 798, p);
        for (float[] ti : TIERS) {
            float yb = ti[0], w = ti[1], h = ti[2];
            Config.setShader(p, Config.linear(940 - w, 0, 940 + w, 0,
                    Color.parseColor("#1f4a2a"), Color.parseColor("#2f6b3a"), Color.parseColor("#24552f")));
            path.reset();
            path.moveTo(940 - w, yb);
            path.quadTo(940, yb + 12, 940 + w, yb);
            path.lineTo(940, yb - h);
            path.close();
            c.drawPath(path, p);
            p.setShader(null);
            for (float[] o : ornaments) {
                if (o[1] <= yb && o[1] > yb - h) {
                    p.setColor((int) o[2]);
                    c.drawCircle(o[0], o[1], 6f, p);
                    p.setColor(Color.argb(128, 255, 255, 255));
                    c.drawCircle(o[0] - 2f, o[1] - 2f, 2f, p);
                }
            }
        }
        float[][] gifts = {{872, 774, 44, 26}, {990, 768, 48, 32}, {930, 786, 30, 18}};
        int[] giftCol = {Color.parseColor("#3b6fb6"), Color.parseColor("#c23b3b"), Color.parseColor("#e2b04a")};
        int[] ribCol = {Color.parseColor("#e8d27a"), Color.parseColor("#f1f1f1"), Color.parseColor("#b03030")};
        for (int i = 0; i < gifts.length; i++) {
            float gx = gifts[i][0], gy = gifts[i][1], gw = gifts[i][2], gh = gifts[i][3];
            p.setColor(giftCol[i]);
            c.drawRect(gx, gy, gx + gw, gy + gh, p);
            p.setColor(ribCol[i]);
            c.drawRect(gx + gw / 2f - 3f, gy, gx + gw / 2f + 3f, gy + gh, p);
            c.drawRect(gx, gy + gh / 2f - 3f, gx + gw, gy + gh / 2f + 3f, p);
            c.save(); c.translate(gx + gw / 2f - 7f, gy - 3f); c.rotate((float) Math.toDegrees(-0.4));
            c.drawOval(-7, -4, 7, 4, p); c.restore();
            c.save(); c.translate(gx + gw / 2f + 7f, gy - 3f); c.rotate((float) Math.toDegrees(0.4));
            c.drawOval(-7, -4, 7, 4, p); c.restore();
        }
    }

    private void drawChristmas(Canvas c, float t, float k) {
        if (treeK != k || treeBmp == null) {
            if (treeBmp != null) treeBmp.recycle();
            treeK = k;
            int tw = Math.max(1, (int) Math.ceil(212f * k) + 2);
            int th = Math.max(1, (int) Math.ceil(342f * k) + 2);
            treeBmp = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888);
            treeDestRect.set(838f, 478f, 838f + tw / k, 478f + th / k);
            Canvas tc = new Canvas(treeBmp);
            tc.scale(k, k);
            tc.translate(-838f, -478f);
            drawTreeBody(tc);

            int gs = Math.max(2, (int) Math.ceil(28f * k));
            for (int i = 0; i < 4; i++) {
                if (lightGlows[i] != null) lightGlows[i].recycle();
                Bitmap lb = Bitmap.createBitmap(gs, gs, Bitmap.Config.ARGB_8888);
                Canvas hc = new Canvas(lb);
                hc.scale(k, k);
                Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG);
                gp.setShader(Config.radial(14, 14, 14, Config.argb(LIGHT_COLS[i], 0.35f), Color.TRANSPARENT));
                hc.drawRect(0, 0, 28, 28, gp);
                lightGlows[i] = lb;
            }
        }
        c.drawBitmap(treeBmp, null, treeDestRect, bmpPaint);

        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < lights.size(); i++) {
            float[] pt = lights.get(i);
            float a = 0.55f + 0.45f * (float) Math.sin(t * 2.5f + i * 1.7f);
            int ci = i % 4;
            p.setColor(Config.argb(LIGHT_COLS[ci], a));
            c.drawCircle(pt[0], pt[1], 3.5f, p);
            addBmpPaint.setAlpha(Math.round(a * 255f));
            tmpRect.set(pt[0] - 14f, pt[1] - 14f, pt[0] + 14f, pt[1] + 14f);
            c.drawBitmap(lightGlows[ci], null, tmpRect, addBmpPaint);
        }
        addBmpPaint.setAlpha(255);

        float pulse = 0.8f + 0.2f * (float) Math.sin(t * 2f);
        drawGlow(c, 940, 478, 60f, Config.argb(255, 220, 120, 0.35f * pulse));
        p.setColor(Color.parseColor("#ffd84a"));
        path.reset();
        for (int i = 0; i < 10; i++) {
            double a = -Math.PI / 2.0 + i * Math.PI / 5.0;
            float r = (i % 2 != 0) ? 8f : 19f;
            float sx = 940f + (float) (Math.cos(a) * r), sy = 478f + (float) (Math.sin(a) * r);
            if (i == 0) path.moveTo(sx, sy); else path.lineTo(sx, sy);
        }
        path.close();
        c.drawPath(path, p);
    }

    private void drawPumpkin(Canvas c, float x, float y, float rx, float ry, float t, boolean face, float seed) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#4a5a2a"));
        c.drawRect(x - 3, y - ry - 8, x + 3, y - ry + 4, p);
        p.setColor(Color.parseColor("#c85f18"));
        c.drawOval(x - rx * 0.45f - rx * 0.62f, y - ry, x - rx * 0.45f + rx * 0.62f, y + ry, p);
        c.drawOval(x + rx * 0.45f - rx * 0.62f, y - ry, x + rx * 0.45f + rx * 0.62f, y + ry, p);
        p.setColor(Color.parseColor("#e07a22"));
        c.drawOval(x - rx * 0.62f, y - ry, x + rx * 0.62f, y + ry, p);
        if (!face) return;
        float f = 0.75f + 0.25f * (Config.nz(t * 8f + seed) * 0.5f + 0.5f);
        p.setColor(Color.rgb(255, (int) (170 + 50 * f), 60));
        for (float s : new float[]{-1f, 1f}) {
            path.reset();
            path.moveTo(x + s * rx * 0.22f, y - ry * 0.05f);
            path.lineTo(x + s * rx * 0.5f, y - ry * 0.05f);
            path.lineTo(x + s * rx * 0.36f, y - ry * 0.42f);
            path.close();
            c.drawPath(path, p);
        }
        path.reset();
        path.moveTo(x - rx * 0.55f, y + ry * 0.25f);
        for (int i = 1; i <= 6; i++) {
            path.lineTo(x - rx * 0.55f + i * rx * 0.183f, y + ry * (i % 2 != 0 ? 0.38f : 0.25f));
        }
        path.quadTo(x, y + ry * 0.85f, x - rx * 0.55f, y + ry * 0.25f);
        path.close();
        c.drawPath(path, p);
        drawGlow(c, x, y, rx * 2.4f, Config.argb(255, 150, 40, 0.22f * f));
    }

    private void drawHalloween(Canvas c, float t) {
        drawPumpkin(c, 935, 768, 46, 34, t, true, 1);
        drawPumpkin(c, 1000, 786, 28, 20, t, true, 5);
        drawPumpkin(c, 878, 790, 22, 16, t, true, 9);
    }

    private void drawHarvest(Canvas c, float t) {
        drawPot(c, Color.parseColor("#8a3a1e"));
        Config.Rng r4 = new Config.Rng(5);
        int[] cols = {Color.parseColor("#d9822b"), Color.parseColor("#b8452a"),
                Color.parseColor("#e3b23c"), Color.parseColor("#8e2c3a")};
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 60; i++) {
            double a = r4.next() * Math.PI;
            float rad = r4.next() * 52f;
            float x = 940f + (float) Math.cos(a) * rad * 1.2f;
            float y = 712f - (float) Math.sin(a) * rad * 0.9f;
            p.setColor(cols[r4.nextInt(4)]);
            c.drawCircle(x, y + (float) Math.sin(t * 0.7f + i) * 0.6f, 6f + r4.next() * 3f, p);
        }
        drawPumpkin(c, 1012, 788, 24, 17, t, false, 0);
        drawPumpkin(c, 866, 791, 20, 14, t, false, 0);
    }

    private void drawValentines(Canvas c, float t) {
        drawPot(c, Color.parseColor("#c23b5a"));
        float[][] roses = {{905, 650}, {935, 628}, {965, 640}, {920, 672}, {955, 668}};
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.parseColor("#2f6b3a"));
        p.setStrokeWidth(3f);
        for (float[] ro : roses) {
            path.reset();
            path.moveTo(940, 722);
            path.quadTo((ro[0] + 940) * 0.5f, 700, ro[0], ro[1]);
            c.drawPath(path, p);
        }
        for (float[] ro : roses) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.parseColor("#b3123a"));
            c.drawCircle(ro[0], ro[1], 11f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(Color.parseColor("#7a0c28"));
            p.setStrokeWidth(1.5f);
            c.drawArc(ro[0] - 6, ro[1] - 6, ro[0] + 6, ro[1] + 6, 0f, (float) Math.toDegrees(5.0), false, p);
        }
        float bx = 1000f + (float) Math.sin(t * 0.8f) * 6f;
        float by = 560f + (float) Math.sin(t * 1.1f) * 5f;
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.argb(153, 255, 255, 255));
        p.setStrokeWidth(1f);
        path.reset();
        path.moveTo(975, 730);
        path.quadTo(995, 650, bx, by + 22);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#e0335a"));
        drawHeart(c, bx, by, 30f);
        c.save();
        c.translate(bx - 11, by - 12);
        c.rotate((float) Math.toDegrees(-0.5));
        p.setColor(Color.argb(90, 255, 255, 255));
        c.drawOval(-5, -8, 5, 8, p);
        c.restore();
    }

    private void drawStPatricks(Canvas c, float t) {
        drawPot(c, Color.parseColor("#2f8a4b"));
        Config.Rng r5 = new Config.Rng(17);
        for (int i = 0; i < 14; i++) {
            float a = -1.3f + r5.next() * 2.6f;
            float L = 40f + r5.next() * 45f;
            float x = 940f + (float) Math.sin(a) * L;
            float y = 724f - (float) Math.cos(a) * L + (float) Math.sin(t * 0.8f + i) * 1.5f;
            p.setStyle(Paint.Style.STROKE);
            p.setColor(Color.parseColor("#2f6b3a"));
            p.setStrokeWidth(2f);
            c.drawLine(940, 724, x, y, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(i % 2 != 0 ? Color.parseColor("#3f9a4b") : Color.parseColor("#4fb35a"));
            for (int j = 0; j < 3; j++) {
                c.save();
                c.translate(x, y);
                c.rotate((float) Math.toDegrees(j * 2.1f + a));
                drawHeart(c, 0, -7, 9);
                c.restore();
            }
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#e8c547"));
        c.drawOval(1005 - 14, 795 - 5, 1005 + 14, 795 + 5, p);
        c.drawOval(1012 - 12, 788 - 4.5f, 1012 + 12, 788 + 4.5f, p);
    }

    private void drawEasterDecor(Canvas c, float t) {
        drawPot(c, Color.parseColor("#b9a3e3"));
        float[][] tulips = {{905, 640}, {930, 618}, {958, 630}, {980, 652}, {945, 660}};
        int[] cols = {Color.parseColor("#f28bb3"), Color.parseColor("#f6d55c"),
                Color.parseColor("#b48be8"), Color.parseColor("#f28bb3"), Color.WHITE};
        for (int i = 0; i < tulips.length; i++) {
            float tx = tulips[i][0], ty = tulips[i][1];
            float sw = (float) Math.sin(t * 0.7f + tx) * 2f;
            p.setStyle(Paint.Style.STROKE);
            p.setColor(Color.parseColor("#3f8a4b"));
            p.setStrokeWidth(3f);
            path.reset();
            path.moveTo(940, 722);
            path.quadTo((tx + 940) * 0.5f, 690, tx + sw, ty);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(cols[i]);
            path.reset();
            path.moveTo(tx + sw - 11, ty);
            path.lineTo(tx + sw - 11, ty - 14);
            path.lineTo(tx + sw - 5, ty - 8);
            path.lineTo(tx + sw, ty - 17);
            path.lineTo(tx + sw + 5, ty - 8);
            path.lineTo(tx + sw + 11, ty - 14);
            path.lineTo(tx + sw + 11, ty);
            path.quadTo(tx + sw, ty + 10, tx + sw - 11, ty);
            path.close();
            c.drawPath(path, p);
        }
        drawLeaves(c, t, 5, new int[]{Color.parseColor("#3f8a4b")}, 40f);
        float[] ex = {868, 1002, 1030};
        int[] eCol = {Color.parseColor("#9ad4f5"), Color.parseColor("#f6b2cf"), Color.parseColor("#c9f0a8")};
        int[] sCol = {Color.parseColor("#f6d55c"), Color.parseColor("#b48be8"), Color.parseColor("#f28bb3")};
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 3; i++) {
            p.setColor(eCol[i]);
            c.drawOval(ex[i] - 12, 786 - 15, ex[i] + 12, 786 + 15, p);
            p.setColor(sCol[i]);
            c.drawRect(ex[i] - 12, 783, ex[i] + 12, 788, p);
        }
    }

    public void drawClockHands(Canvas c, Calendar cal) {
        float s = cal.get(Calendar.SECOND) + cal.get(Calendar.MILLISECOND) / 1000f;
        float m = cal.get(Calendar.MINUTE) + s / 60f;
        float h = (cal.get(Calendar.HOUR) % 12) + m / 60f;
        drawHand(c, h / 12f, 34f, 6f, Color.parseColor("#2a1c12"));
        drawHand(c, m / 60f, 50f, 4f, Color.parseColor("#2a1c12"));
        drawHand(c, s / 60f, 54f, 1.5f, Color.parseColor("#b3322a"));
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#2a1c12"));
        c.drawCircle(1010, 250, 5f, p);
    }

    private void drawHand(Canvas c, float v, float len, float wid, int col) {
        double a = v * Math.PI * 2.0 - Math.PI / 2.0;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(col);
        p.setStrokeWidth(wid);
        c.drawLine(1010f, 250f, 1010f + (float) Math.cos(a) * len, 250f + (float) Math.sin(a) * len, p);
    }

    public void drawRoomLight(Canvas c, float t, WeatherService.Environment e) {
        // Daylight brightening (screen blend)
        float sun = e.day * (1f - e.cloud * 0.4f);
        if (sun > 0.01f) {
            screenPaint.setStyle(Paint.Style.FILL);
            screenPaint.setColor(Config.argb(255, 240, 222, 0.17f * sun));
            c.drawRect(0, 0, Config.W, Config.H, screenPaint);
        }

        // Fire & floor lamp additive glows using pre-rendered glow textures
        float f = Config.nz(t * 6f) * 0.5f + 0.5f;
        float fl = 0.12f + 0.88f * fireFlame.level;
        float fireAlpha = (0.16f + 0.07f * f) * (1f - 0.4f * e.day) * fl;
        if (fireRoomGlow != null && fireAlpha > 0.005f) {
            addBmpPaint.setAlpha(Math.min(255, Math.round(fireAlpha * 255f)));
            c.drawBitmap(fireRoomGlow, null, fireGlowRect, addBmpPaint);
        }

        float lampAlpha = (0.2f + 0.015f * (float) Math.sin(t)) * (1f - 0.6f * e.day);
        if (lampRoomGlow != null && lampAlpha > 0.005f) {
            addBmpPaint.setAlpha(Math.min(255, Math.round(lampAlpha * 255f)));
            c.drawBitmap(lampRoomGlow, null, lampGlowRect, addBmpPaint);
        }
        addBmpPaint.setAlpha(255);

        // Window light shaft on floor
        Config.mix(new int[]{130, 160, 255}, new int[]{255, 245, 225}, e.day, tmpRgb);
        addPaint.setStyle(Paint.Style.FILL);
        addPaint.setColor(Config.argb(tmpRgb, 0.045f + 0.13f * sun));
        path.reset();
        path.moveTo(Config.WX, Config.WY + Config.WH);
        path.lineTo(Config.WX + Config.WW, Config.WY + Config.WH);
        path.lineTo(Config.WX + Config.WW + 260f, 1080f);
        path.lineTo(Config.WX + 180f, 1080f);
        path.close();
        c.drawPath(path, addPaint);

        // Floating dust motes
        for (Mote m : motes) {
            m.y -= 0.08f;
            m.x += (float) Math.sin(t * 0.5f + m.p) * 0.15f;
            if (m.y < 280f) m.y = 790f;
            float a = m.a * (0.6f + 0.4f * (float) Math.sin(t + m.p));
            addPaint.setColor(Config.argb(255, 220, 170, a));
            c.drawRect(m.x, m.y, m.x + 2f, m.y + 2f, addPaint);
        }
    }
}
