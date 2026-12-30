package com.home.livingroom;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

/**
 * Renders the framed seasonal / holiday painting above the fireplace mantel into an offscreen
 * Bitmap cached until the season, holiday, or drawing scale changes.
 */
public final class PaintingRenderer {
    private Bitmap cache;
    private String cacheKey = "";
    private final RectF destRect = new RectF();
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

    public void release() {
        if (cache != null) {
            cache.recycle();
            cache = null;
        }
        cacheKey = "";
    }

    public void resize(float k) {
        release();
        int w = Math.max(1, (int) Math.ceil((Config.PW + 46f) * k) + 2);
        int h = Math.max(1, (int) Math.ceil((Config.PH + 46f) * k) + 2);
        cache = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        destRect.set(Config.PX - 16f, Config.PY - 16f,
                Config.PX - 16f + w / k, Config.PY - 16f + h / k);
    }

    public void draw(Canvas canvas, WeatherService.Environment e, float k) {
        if (cache == null) return;
        String theme = e.paintingTheme;
        String key = theme + "|" + k;
        if (!key.equals(cacheKey)) {
            cacheKey = key;
            cache.eraseColor(Color.TRANSPARENT);
            Canvas c = new Canvas(cache);
            c.scale(k, k);
            c.translate(-(Config.PX - 16f), -(Config.PY - 16f));
            drawPainting(c, theme);
        }
        canvas.drawBitmap(cache, null, destRect, bmpPaint);
    }

    private static final float[][] PINES = {{0.12f, 1f}, {0.24f, 0.75f}, {0.9f, 0.85f}};

    private void drawPainting(Canvas c, String theme) {
        float x = Config.PX, y = Config.PY, w = Config.PW, h = Config.PH;
        Config.Rng r = new Config.Rng(7);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Path path = new Path();

        // Gilded frame with drop shadow
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(90, 0, 0, 0));
        c.drawRect(x - 10, y - 6, x + w + 18, y + h + 22, p);

        Config.setShader(p, Config.linear(x - 16, y - 16, x + w + 16, y + h + 16,
                Color.parseColor("#d8b56a"), Color.parseColor("#8a6a30"),
                Color.parseColor("#d2ad62"), Color.parseColor("#7a5a26")));
        c.drawRect(x - 16, y - 16, x + w + 16, y + h + 16, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.argb(90, 255, 235, 180));
        p.setStrokeWidth(2f);
        c.drawRect(x - 11, y - 11, x + w + 11, y + h + 11, p);

        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#4a3418"));
        c.drawRect(x - 4, y - 4, x + w + 4, y + h + 4, p);

        // Clip to inner canvas
        c.save();
        c.clipRect(x, y, x + w, y + h);

        int sky0, sky1, farCol, fieldCol;
        Integer lakeCol = null;
        Integer sunCol = null;
        float sunR = 12f;
        boolean pines = false, bare = false, blossom = false, noLake = false;
        int[] crown = null;

        switch (theme) {
            case "winter":
                sky0 = Color.parseColor("#0b1433"); sky1 = Color.parseColor("#2b3a6b");
                farCol = Color.parseColor("#9fb0c8"); fieldCol = Color.parseColor("#e3e9f1");
                lakeCol = Color.parseColor("#b9c7d8"); sunCol = Color.parseColor("#f2eed8"); sunR = 9f;
                pines = true;
                break;
            case "spring":
                sky0 = Color.parseColor("#86bfe6"); sky1 = Color.parseColor("#e8f4fb");
                farCol = Color.parseColor("#97c48f"); fieldCol = Color.parseColor("#a7d685");
                sunCol = Color.parseColor("#fff3b0");
                crown = new int[]{Color.parseColor("#7fbf68"), Color.parseColor("#6aae58")};
                blossom = true;
                break;
            case "summer":
                sky0 = Color.parseColor("#4b9bd9"); sky1 = Color.parseColor("#c3e5f7");
                farCol = Color.parseColor("#5b9660"); fieldCol = Color.parseColor("#d6c05a");
                sunCol = Color.parseColor("#ffe17a");
                crown = new int[]{Color.parseColor("#3f8a44"), Color.parseColor("#57a65a")};
                break;
            case "autumn":
                sky0 = Color.parseColor("#e39e66"); sky1 = Color.parseColor("#f5dcb6");
                farCol = Color.parseColor("#b2734a"); fieldCol = Color.parseColor("#c78a3f");
                sunCol = Color.parseColor("#f6c35a");
                crown = new int[]{Color.parseColor("#d65f2a"), Color.parseColor("#e9a23b")};
                break;
            case "newyear":
                sky0 = Color.parseColor("#0b1433"); sky1 = Color.parseColor("#2b3a6b");
                farCol = Color.parseColor("#26304f"); fieldCol = Color.parseColor("#323c5c");
                lakeCol = Color.parseColor("#1d2747"); sunCol = Color.parseColor("#f2eed8"); sunR = 9f;
                break;
            case "valentines":
                sky0 = Color.parseColor("#f19bb9"); sky1 = Color.parseColor("#fde3ec");
                farCol = Color.parseColor("#eaa6bd"); fieldCol = Color.parseColor("#f7c8d6");
                break;
            case "stpatricks":
                sky0 = Color.parseColor("#7cc0ea"); sky1 = Color.parseColor("#e6f5fb");
                farCol = Color.parseColor("#5fae5c"); fieldCol = Color.parseColor("#7cc56a");
                sunCol = Color.parseColor("#fff3b0");
                crown = new int[]{Color.parseColor("#3f9a46"), Color.parseColor("#5bb35a")};
                break;
            case "easter":
                sky0 = Color.parseColor("#86bfe6"); sky1 = Color.parseColor("#e8f4fb");
                farCol = Color.parseColor("#97c48f"); fieldCol = Color.parseColor("#a7d685");
                sunCol = Color.parseColor("#fff3b0");
                crown = new int[]{Color.parseColor("#7fbf68"), Color.parseColor("#6aae58")};
                blossom = true;
                break;
            case "july4":
                sky0 = Color.parseColor("#e9875e"); sky1 = Color.parseColor("#fcdcaa");
                farCol = Color.parseColor("#5b8f5e"); fieldCol = Color.parseColor("#86b95e");
                lakeCol = Color.argb(217, 84, 140, 190); sunCol = Color.parseColor("#ffd27a"); sunR = 10f;
                break;
            case "halloween":
                sky0 = Color.parseColor("#2a1640"); sky1 = Color.parseColor("#e07a3a");
                farCol = Color.parseColor("#3a2440"); fieldCol = Color.parseColor("#2c2030");
                lakeCol = Color.parseColor("#40305a"); sunCol = Color.parseColor("#ffb347"); sunR = 20f;
                bare = true;
                break;
            case "thanksgiving":
                sky0 = Color.parseColor("#e39e66"); sky1 = Color.parseColor("#f5dcb6");
                farCol = Color.parseColor("#b2734a"); fieldCol = Color.parseColor("#c78a3f");
                sunCol = Color.parseColor("#f6c35a");
                crown = new int[]{Color.parseColor("#d65f2a"), Color.parseColor("#e9a23b")};
                noLake = true;
                break;
            case "christmas":
            default:
                sky0 = Color.parseColor("#1c2350"); sky1 = Color.parseColor("#7a5f93");
                farCol = Color.parseColor("#8d9cbf"); fieldCol = Color.parseColor("#e6ecf4");
                break;
        }

        // Sky
        Config.setShader(p, Config.linear(0, y, 0, y + h * 0.65f, sky0, sky1));
        c.drawRect(x, y, x + w, y + h, p);
        p.setShader(null);

        // Sun / moon
        if (sunCol != null) {
            float sx = x + w * 0.78f, sy = y + h * 0.25f;
            Config.setShader(p, Config.radial(sx, sy, sunR * 3.3f, sunCol, Color.argb(0, 255, 255, 255)));
            c.drawRect(sx - sunR * 3.3f, sy - sunR * 3.3f, sx + sunR * 3.3f, sy + sunR * 3.3f, p);
            p.setShader(null);
            p.setColor(sunCol);
            c.drawCircle(sx, sy, sunR, p);
        }

        // Before-hills extras
        if ("winter".equals(theme)) {
            pStars(c, p, x, y, w, h, r);
        } else if ("newyear".equals(theme)) {
            pStars(c, p, x, y, w, h, r);
            burst(c, p, x + w * 0.3f, y + h * 0.3f, 26f, Color.parseColor("#ffd36b"));
            burst(c, p, x + w * 0.62f, y + h * 0.22f, 20f, Color.parseColor("#ff8fc8"));
            burst(c, p, x + w * 0.85f, y + h * 0.38f, 16f, Color.parseColor("#7fe3e0"));
        } else if ("stpatricks".equals(theme)) {
            rainbow(c, p, x + w * 0.62f, y + h * 0.86f, 120f);
        } else if ("july4".equals(theme)) {
            burst(c, p, x + w * 0.22f, y + h * 0.3f, 12f, Color.parseColor("#ff4d5e"));
            burst(c, p, x + w * 0.4f, y + h * 0.22f, 10f, Color.WHITE);
        } else if ("christmas".equals(theme)) {
            pStars(c, p, x, y, w, h * 0.6f, r);
        }

        // Far hills
        p.setStyle(Paint.Style.FILL);
        p.setColor(farCol);
        path.reset();
        path.moveTo(x, y + h * 0.62f);
        path.quadTo(x + w * 0.25f, y + h * 0.36f, x + w * 0.5f, y + h * 0.56f);
        path.quadTo(x + w * 0.75f, y + h * 0.34f, x + w, y + h * 0.52f);
        path.lineTo(x + w, y + h);
        path.lineTo(x, y + h);
        path.close();
        c.drawPath(path, p);

        // Near field
        p.setColor(fieldCol);
        path.reset();
        path.moveTo(x, y + h * 0.76f);
        path.quadTo(x + w * 0.5f, y + h * 0.62f, x + w, y + h * 0.78f);
        path.lineTo(x + w, y + h);
        path.lineTo(x, y + h);
        path.close();
        c.drawPath(path, p);

        // Lake
        if (!noLake && (lakeCol != null || crown != null || pines || bare)) {
            p.setColor(lakeCol != null ? lakeCol : Color.argb(217, 84, 140, 190));
            c.drawOval(x + w * 0.55f - w * 0.2f, y + h * 0.86f - h * 0.05f,
                    x + w * 0.55f + w * 0.2f, y + h * 0.86f + h * 0.05f, p);
        }

        // Winter pines
        if (pines) {
            for (float[] pt : PINES) {
                float bx = x + w * pt[0], by = y + h * 0.86f, s = pt[1], th = 70f * s;
                p.setColor(Color.parseColor("#2d473c"));
                path.reset();
                path.moveTo(bx, by - th);
                path.lineTo(bx + 18f * s, by);
                path.lineTo(bx - 18f * s, by);
                path.close();
                c.drawPath(path, p);

                p.setColor(Color.parseColor("#f4f7fa"));
                path.reset();
                path.moveTo(bx, by - th);
                path.lineTo(bx + 7f * s, by - th * 0.62f);
                path.lineTo(bx - 7f * s, by - th * 0.62f);
                path.close();
                c.drawPath(path, p);
            }
        }

        // Broad tree on the left
        if (crown != null || bare) {
            float bx = x + w * 0.17f, by = y + h * 0.88f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(bare ? Color.parseColor("#140c14") : Color.parseColor("#4a3322"));
            p.setStrokeWidth(6f);
            c.drawLine(bx, by, bx + 2, by - 50, p);
            p.setStrokeWidth(3f);
            c.drawLine(bx + 1, by - 34, bx - 14, by - 52, p);
            c.drawLine(bx + 2, by - 40, bx + 16, by - 56, p);
            if (bare) {
                c.drawLine(bx + 2, by - 50, bx - 4, by - 72, p);
                c.drawLine(bx - 14, by - 52, bx - 26, by - 58, p);
                c.drawLine(bx + 16, by - 56, bx + 26, by - 70, p);
            }
            p.setStyle(Paint.Style.FILL);
            if (crown != null) {
                for (int i = 0; i < 9; i++) {
                    p.setColor(crown[r.next() < 0.7f ? 0 : 1]);
                    c.drawCircle(bx + (r.next() - 0.5f) * 50f, by - 62f + (r.next() - 0.5f) * 30f, 12f + r.next() * 9f, p);
                }
            }
            if (blossom) {
                p.setColor(Color.parseColor("#f6b8cd"));
                for (int i = 0; i < 18; i++) {
                    c.drawCircle(bx + (r.next() - 0.5f) * 58f, by - 62f + (r.next() - 0.5f) * 36f, 3f, p);
                }
            }
        }

        // After-hills extras
        drawThemeAfter(c, p, path, theme, x, y, w, h, r);

        // Brush stroke texture
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 260; i++) {
            boolean light = r.next() < 0.5f;
            int al = Math.round((0.03f + r.next() * 0.05f) * 255f);
            p.setColor(light ? Color.argb(al, 255, 255, 255) : Color.argb(al, 0, 0, 0));
            float rx = x + r.next() * w;
            float ry = y + r.next() * h;
            c.drawRect(rx, ry, rx + 3f + r.next() * 6f, ry + 1.5f, p);
        }

        c.restore();
    }

    private void drawThemeAfter(Canvas c, Paint p, Path path, String theme,
                                float x, float y, float w, float h, Config.Rng r) {
        p.setStyle(Paint.Style.FILL);
        switch (theme) {
            case "winter":
                cabin(c, p, path, x + w * 0.58f, y + h * 0.82f);
                break;
            case "newyear":
                skyline(c, p, x, y, w, h);
                caption(c, "Happy New Year", x + w * 0.5f, y + h * 0.62f);
                break;
            case "valentines":
                pHeart(c, p, path, x + w * 0.5f, y + h * 0.42f, 34f, Color.parseColor("#d9264f"));
                for (int i = 0; i < 7; i++) {
                    pHeart(c, p, path, x + 20f + r.next() * (w - 40f), y + 14f + r.next() * h * 0.4f,
                            5f + r.next() * 5f, Color.argb(178, 230, 60, 100));
                }
                break;
            case "stpatricks": {
                float px = x + w * 0.9f, py = y + h * 0.84f;
                p.setColor(Color.parseColor("#f2c94c"));
                c.drawArc(px - 9, py - 18, px + 9, py, 180f, 180f, true, p);
                p.setColor(Color.parseColor("#222222"));
                c.drawOval(px - 12, py - 11, px + 12, py + 7, p);
                c.drawRect(px - 13, py - 10, px + 13, py - 6, p);
                break;
            }
            case "easter": {
                float[] exs = {0.4f, 0.5f, 0.62f, 0.74f, 0.84f};
                int[] cols = {Color.parseColor("#9ad4f5"), Color.parseColor("#f6b2cf"),
                        Color.parseColor("#c9f0a8"), Color.parseColor("#f6d55c"), Color.parseColor("#d9c2f5")};
                int[] bands = {Color.parseColor("#f6d55c"), Color.parseColor("#b48be8"),
                        Color.parseColor("#f28bb3"), Color.parseColor("#7fc4f0"), Color.WHITE};
                for (int i = 0; i < exs.length; i++) {
                    float cx = x + w * exs[i], cy = y + h * (0.88f + r.next() * 0.05f);
                    p.setColor(cols[i]);
                    c.drawOval(cx - 6, cy - 8, cx + 6, cy + 8, p);
                    p.setColor(bands[i]);
                    c.drawRect(cx - 6, cy - 1.5f, cx + 6, cy + 1.5f, p);
                }
                break;
            }
            case "july4": {
                p.setStyle(Paint.Style.STROKE);
                p.setColor(Color.parseColor("#5a4030"));
                p.setStrokeWidth(1f);
                path.reset();
                path.moveTo(x, y + 6);
                path.quadTo(x + w * 0.5f, y + 26, x + w, y + 6);
                c.drawPath(path, p);
                p.setStyle(Paint.Style.FILL);
                int[] bunt = {Color.parseColor("#d23a48"), Color.parseColor("#f4f0e6"), Color.parseColor("#2f5aa8")};
                for (int i = 0; i < 14; i++) {
                    float t = (i + 0.5f) / 14f, bx = x + w * t, by = y + 6f + 40f * t * (1f - t);
                    p.setColor(bunt[i % 3]);
                    path.reset();
                    path.moveTo(bx - 7, by);
                    path.lineTo(bx + 7, by);
                    path.lineTo(bx, by + 12);
                    path.close();
                    c.drawPath(path, p);
                }
                float bx = x + w * 0.28f, by = y + h * 0.88f;
                c.save();
                c.translate(bx, by);
                Matrix m = new Matrix();
                m.setValues(new float[]{1f, -0.6f, 0f, 0f, 0.45f, 0f, 0f, 0f, 1f});
                c.concat(m);
                for (int i = 0; i < 6; i++) {
                    for (int j = 0; j < 4; j++) {
                        p.setColor((i + j) % 2 != 0 ? Color.parseColor("#f4f0e6") : Color.parseColor("#d23a48"));
                        c.drawRect(-30 + i * 10, -20 + j * 10, -20 + i * 10, -10 + j * 10, p);
                    }
                }
                c.restore();
                p.setColor(Color.parseColor("#3e8a3a"));
                c.drawArc(bx + 2 - 8, by - 6 - 8, bx + 2 + 8, by - 6 + 8, 0f, 180f, true, p);
                p.setColor(Color.parseColor("#ef4a5a"));
                c.drawArc(bx + 2 - 6.5f, by - 6 - 6.5f, bx + 2 + 6.5f, by - 6 + 6.5f, 0f, 180f, true, p);
                p.setColor(Color.parseColor("#222222"));
                for (float dx : new float[]{-2f, 2f, 5f}) {
                    c.drawRect(bx + dx, by - 4, bx + dx + 1.2f, by - 2.4f, p);
                }
                break;
            }
            case "halloween": {
                float[][] bats = {{0.6f, 0.2f, 1f}, {0.68f, 0.3f, 0.7f}, {0.52f, 0.32f, 0.6f}};
                for (float[] b : bats) bat(c, p, path, x + w * b[0], y + h * b[1], b[2]);
                lantern(c, p, path, x + w * 0.6f, y + h * 0.86f);
                break;
            }
            case "thanksgiving": {
                p.setStyle(Paint.Style.STROKE);
                p.setColor(Color.parseColor("#5a3a2a"));
                p.setStrokeWidth(1.5f);
                float[][] geese = {{0.5f, 0.16f}, {0.54f, 0.2f}, {0.58f, 0.24f}, {0.46f, 0.2f}, {0.42f, 0.24f}};
                for (float[] g : geese) {
                    float px = x + w * g[0], py = y + h * g[1];
                    path.reset();
                    path.moveTo(px - 5, py - 2);
                    path.lineTo(px, py);
                    path.lineTo(px + 5, py - 2);
                    c.drawPath(path, p);
                }
                float[][] shocks = {{0.44f, 1f}, {0.6f, 0.85f}};
                for (float[] sh : shocks) {
                    float bx = x + w * sh[0], by = y + h * 0.9f, s = sh[1], th = 52f * s;
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.parseColor("#c9a05a"));
                    path.reset();
                    path.moveTo(bx, by - th);
                    path.lineTo(bx + 16 * s, by);
                    path.lineTo(bx - 16 * s, by);
                    path.close();
                    c.drawPath(path, p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setColor(Color.argb(140, 110, 75, 30));
                    p.setStrokeWidth(1f);
                    for (int i = -3; i <= 3; i++) {
                        c.drawLine(bx, by - th * 0.9f, bx + i * 5 * s, by, p);
                    }
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.parseColor("#8a5a2a"));
                    c.drawRect(bx - 5 * s, by - th * 0.66f, bx + 5 * s, by - th * 0.66f + 3f, p);
                }
                float[][] pumps = {{0.74f, 9f}, {0.83f, 7f}, {0.9f, 10f}, {0.79f, 6f}};
                for (float[] pm : pumps) {
                    float cx = x + w * pm[0], cy = y + h * 0.92f, pr = pm[1];
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.parseColor("#e8792b"));
                    c.drawOval(cx - pr, cy - pr * 1.45f, cx + pr, cy + pr * 0.05f, p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setColor(Color.argb(128, 150, 60, 10));
                    c.drawOval(cx - pr * 0.45f, cy - pr * 1.45f, cx + pr * 0.45f, cy + pr * 0.05f, p);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.parseColor("#4a6b2a"));
                    c.drawRect(cx - 1, cy - pr * 1.6f, cx + 1, cy - pr * 1.6f + 4, p);
                }
                break;
            }
            case "christmas": {
                float tx = x + w * 0.55f, ty = y + h * 0.9f;
                p.setColor(Color.parseColor("#5a3a26"));
                c.drawRect(tx - 4, ty - 10, tx + 4, ty, p);
                p.setColor(Color.parseColor("#2f6a45"));
                float[][] tiers = {{0.4f, 0f, 34f}, {0.62f, 0.3f, 27f}, {0.88f, 0.58f, 19f}};
                for (float[] ti : tiers) {
                    path.reset();
                    path.moveTo(tx, ty - 105f * ti[0] - 22f);
                    path.lineTo(tx + ti[2], ty - 8f - 105f * ti[1]);
                    path.lineTo(tx - ti[2], ty - 8f - 105f * ti[1]);
                    path.close();
                    c.drawPath(path, p);
                }
                int[] ornCols = {Color.parseColor("#ff5b5b"), Color.parseColor("#ffd55b"),
                        Color.parseColor("#5bc8ff"), Color.parseColor("#f0f0f0")};
                float[] fs = {0.06f, 0.2f, 0.34f, 0.48f, 0.62f, 0.76f};
                int kIdx = 0;
                for (int j = 0; j < fs.length; j++) {
                    float f = fs[j];
                    float yy = ty - 12f - f * 90f;
                    float half = (32f * (1f - f) + 3f) * 0.7f;
                    int n = Math.max(1, Math.round(half / 7f));
                    for (int i = 0; i < n; i++) {
                        float ox = n == 1 ? 0f : -half + (2f * half) * (i + (j % 2 != 0 ? 0.75f : 0.25f)) / n;
                        p.setColor(ornCols[kIdx++ % 4]);
                        c.drawCircle(tx + ox, yy, 2.2f, p);
                    }
                }
                float sy = ty - 118f;
                Config.setShader(p, Config.radial(tx, sy, 24f, Color.argb(153, 255, 225, 120), Color.argb(0, 255, 225, 120)));
                c.drawRect(tx - 24, sy - 24, tx + 24, sy + 24, p);
                p.setShader(null);
                p.setColor(Color.parseColor("#ffd95b"));
                path.reset();
                for (int i = 0; i < 10; i++) {
                    double a = -Math.PI / 2.0 + i * Math.PI / 5.0;
                    float rr = (i % 2 != 0) ? 3.5f : 8f;
                    float sx = tx + (float) (Math.cos(a) * rr);
                    float ssy = sy + (float) (Math.sin(a) * rr);
                    if (i == 0) path.moveTo(sx, ssy); else path.lineTo(sx, ssy);
                }
                path.close();
                c.drawPath(path, p);

                float[][] boxes = {{-30, 14, 11}, {20, 16, 9}, {36, 10, 12}};
                int[] boxCols = {Color.parseColor("#c9343d"), Color.parseColor("#3b7fc4"), Color.parseColor("#e0b43a")};
                for (int i = 0; i < boxes.length; i++) {
                    float bx = tx + boxes[i][0], bw = boxes[i][1], bh = boxes[i][2];
                    p.setColor(boxCols[i]);
                    c.drawRect(bx, ty - bh, bx + bw, ty, p);
                    p.setColor(Color.parseColor("#f4f0e6"));
                    c.drawRect(bx + bw / 2f - 1.5f, ty - bh, bx + bw / 2f + 1.5f, ty, p);
                }
                float mx = x + w * 0.2f, my = y + h * 0.9f;
                p.setColor(Color.parseColor("#f7f9fc"));
                c.drawCircle(mx, my - 12, 13, p);
                c.drawCircle(mx, my - 32, 9.5f, p);
                c.drawCircle(mx, my - 47, 7, p);
                p.setColor(Color.parseColor("#c9343d"));
                c.drawRect(mx - 8, my - 41, mx + 8, my - 37.5f, p);
                c.drawRect(mx + 3, my - 41, mx + 7, my - 31, p);
                p.setColor(Color.parseColor("#e8792b"));
                path.reset();
                path.moveTo(mx, my - 48);
                path.lineTo(mx + 8, my - 46);
                path.lineTo(mx, my - 45);
                path.close();
                c.drawPath(path, p);
                p.setColor(Color.parseColor("#222222"));
                c.drawRect(mx - 8, my - 56, mx + 8, my - 53, p);
                c.drawRect(mx - 5, my - 66, mx + 5, my - 56, p);
                break;
            }
            default:
                break;
        }
    }

    private void cabin(Canvas c, Paint p, Path path, float hx, float hy) {
        p.setColor(Color.parseColor("#5a3a26"));
        c.drawRect(hx - 20, hy - 18, hx + 20, hy, p);
        p.setColor(Color.parseColor("#f4f7fa"));
        path.reset();
        path.moveTo(hx - 25, hy - 16);
        path.lineTo(hx, hy - 34);
        path.lineTo(hx + 25, hy - 16);
        path.close();
        c.drawPath(path, p);
        p.setColor(Color.parseColor("#ffd27a"));
        c.drawRect(hx - 12, hy - 13, hx - 4, hy - 6, p);
        c.drawRect(hx + 5, hy - 13, hx + 13, hy - 6, p);
        Config.setShader(p, Config.radial(hx, hy - 10, 30f, Color.argb(90, 255, 210, 122), Color.argb(0, 255, 210, 122)));
        c.drawRect(hx - 30, hy - 40, hx + 30, hy + 20, p);
        p.setShader(null);
    }

    private void pStars(Canvas c, Paint p, float x, float y, float w, float h, Config.Rng r) {
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 40; i++) {
            int al = Math.round((0.4f + r.next() * 0.6f) * 255f);
            p.setColor(Color.argb(al, 255, 255, 255));
            float sx = x + r.next() * w;
            float sy = y + r.next() * h * 0.4f;
            c.drawRect(sx, sy, sx + 1.5f, sy + 1.5f, p);
        }
    }

    private void burst(Canvas c, Paint p, float cx, float cy, float rad, int col) {
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 18; i++) {
            double a = i / 18.0 * Math.PI * 2.0;
            for (float d = 0.35f; d <= 1.001f; d += 0.22f) {
                p.setColor(Config.withAlpha(col, Config.clamp(1.15f - d, 0f, 1f)));
                c.drawCircle(cx + (float) (Math.cos(a) * rad * d), cy + (float) (Math.sin(a) * rad * d), 1.6f, p);
            }
        }
    }

    private void skyline(Canvas c, Paint p, float x, float y, float w, float h) {
        int[][] bs = {{22, 30}, {16, 46}, {26, 24}, {18, 56}, {30, 34}, {14, 40},
                {24, 28}, {20, 50}, {28, 32}, {18, 38}, {26, 26}, {20, 44}};
        float bx = x;
        for (int[] b : bs) {
            int bw = b[0], bh = b[1];
            p.setColor(Color.parseColor("#141a33"));
            c.drawRect(bx, y + h - bh, bx + bw, y + h, p);
            p.setColor(Color.argb(204, 255, 214, 120));
            for (int wy = (int) (y + h - bh + 5); wy < (int) (y + h - 4); wy += 7) {
                for (int wx = (int) (bx + 3); wx < (int) (bx + bw - 3); wx += 6) {
                    if ((wx * 7 + wy * 3) % 5 < 2) {
                        c.drawRect(wx, wy, wx + 2, wy + 3, p);
                    }
                }
            }
            bx += bw;
        }
    }

    private void caption(Canvas c, String s, float cx, float cy) {
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC));
        tp.setTextSize(24f);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setColor(Color.parseColor("#ffd36b"));
        tp.setShadowLayer(6f, 0f, 0f, Color.argb(153, 0, 0, 0));
        c.drawText(s, cx, cy, tp);
    }

    private void pHeart(Canvas c, Paint p, Path path, float cx, float cy, float s, int col) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(col);
        path.reset();
        path.moveTo(cx, cy + s * 0.9f);
        path.cubicTo(cx - s * 1.4f, cy - s * 0.1f, cx - s * 0.6f, cy - s * 1.1f, cx, cy - s * 0.35f);
        path.cubicTo(cx + s * 0.6f, cy - s * 1.1f, cx + s * 1.4f, cy - s * 0.1f, cx, cy + s * 0.9f);
        path.close();
        c.drawPath(path, p);
    }

    private void rainbow(Canvas c, Paint p, float cx, float cy, float rad) {
        int[] cols = {Color.parseColor("#e8403c"), Color.parseColor("#f28a30"), Color.parseColor("#f5d33d"),
                Color.parseColor("#59b84e"), Color.parseColor("#3f8fe0"), Color.parseColor("#7a54c7")};
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(6f);
        for (int i = 0; i < cols.length; i++) {
            float rr = rad - i * 6f;
            p.setColor(Config.withAlpha(cols[i], 0.75f));
            c.drawArc(cx - rr, cy - rr, cx + rr, cy + rr, 180f, 180f, false, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private void bat(Canvas c, Paint p, Path path, float bx, float by, float s) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#140c14"));
        path.reset();
        path.moveTo(bx, by);
        path.quadTo(bx - 6 * s, by - 7 * s, bx - 14 * s, by - 2 * s);
        path.quadTo(bx - 9 * s, by, bx - 7 * s, by + 3 * s);
        path.quadTo(bx - 3 * s, by + 1 * s, bx, by + 4 * s);
        path.quadTo(bx + 3 * s, by + 1 * s, bx + 7 * s, by + 3 * s);
        path.quadTo(bx + 9 * s, by, bx + 14 * s, by - 2 * s);
        path.quadTo(bx + 6 * s, by - 7 * s, bx, by);
        path.close();
        c.drawPath(path, p);
    }

    private void lantern(Canvas c, Paint p, Path path, float lx, float ly) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#e8792b"));
        c.drawOval(lx - 13, ly - 10, lx + 13, ly + 10, p);
        p.setColor(Color.parseColor("#4a6b2a"));
        c.drawRect(lx - 1.5f, ly - 13, lx + 1.5f, ly - 9, p);
        p.setColor(Color.parseColor("#ffd35b"));
        path.reset();
        path.moveTo(lx - 7, ly - 3); path.lineTo(lx - 3, ly - 3); path.lineTo(lx - 5, ly - 6); path.close();
        c.drawPath(path, p);
        path.reset();
        path.moveTo(lx + 3, ly - 3); path.lineTo(lx + 7, ly - 3); path.lineTo(lx + 5, ly - 6); path.close();
        c.drawPath(path, p);
        c.drawRect(lx - 6, ly + 2, lx + 6, ly + 4.5f, p);
    }
}
