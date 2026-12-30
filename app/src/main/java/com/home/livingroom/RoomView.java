package com.home.livingroom;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.Calendar;

/**
 * Full-screen native Canvas view rendering the entire cozy living room at a steady 30 fps.
 * Replaces index.html's <canvas> and #shade vignette overlay with zero WebView overhead.
 */
public final class RoomView extends View {

    private final WeatherService weather;
    private final Config.Rng rng = new Config.Rng(42);
    private final DogController dog;
    private final WindowRenderer windowRenderer;
    private final PaintingRenderer paintingRenderer;
    private final DecorRenderer decorRenderer;

    private Bitmap staticRoomBmp;
    private Bitmap shadeBmp;
    private int canvasW, canvasH;
    private float drawK = 1f;

    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint clearPaint = new Paint();
    private final RectF fullRect = new RectF(0, 0, Config.W, Config.H);

    private boolean running = false;
    private long lastFrameMs = 0L;
    private long startMs = SystemClock.uptimeMillis();
    private WeatherService.Environment cachedEnv;
    private long envAtMs = -10_000L;
    private final Calendar handCal = Calendar.getInstance();

    private final Runnable frameTicker = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            invalidate();
            // Steady ~30 fps pacing
            postDelayed(this, 33L);
        }
    };

    public RoomView(Context ctx, WeatherService weather) {
        super(ctx);
        this.weather = weather;
        this.dog = new DogController(rng);
        this.windowRenderer = new WindowRenderer(rng, weather, dog);
        this.paintingRenderer = new PaintingRenderer();
        this.decorRenderer = new DecorRenderer(rng);
        clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        setBackgroundColor(Color.BLACK);
    }

    public void invalidateWindowStill() {
        cachedEnv = null;
        windowRenderer.invalidateStill();
    }

    /** Called when live ADB preview overrides change so flames and dog timers react immediately. */
    public void onPreviewApplied() {
        long now = SystemClock.uptimeMillis();
        float t = (now - startMs) / 1000f;
        cachedEnv = weather.computeEnvironment();
        envAtMs = now;
        decorRenderer.applyPreviewFlames(t, cachedEnv);
        dog.syncTimeSpeed(t, cachedEnv.timeSpeed);
        windowRenderer.invalidateStill();
        invalidate();
    }

    public void onShow() {
        if (getWidth() > 0 && getHeight() > 0 && staticRoomBmp == null) {
            rebuildBuffers(getWidth(), getHeight());
        }
        if (!running) {
            running = true;
            lastFrameMs = SystemClock.uptimeMillis();
            removeCallbacks(frameTicker);
            post(frameTicker);
        }
    }

    public void onHide() {
        running = false;
        removeCallbacks(frameTicker);
        releaseBuffers();
    }

    private void releaseBuffers() {
        if (staticRoomBmp != null) { staticRoomBmp.recycle(); staticRoomBmp = null; }
        if (shadeBmp != null) { shadeBmp.recycle(); shadeBmp = null; }
        windowRenderer.release();
        paintingRenderer.release();
        decorRenderer.release();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            rebuildBuffers(w, h);
        }
    }

    private void rebuildBuffers(int viewW, int viewH) {
        releaseBuffers();
        canvasW = Math.min(Config.MAX_W, viewW);
        canvasH = Math.max(1, Math.round(canvasW * 9f / 16f));
        drawK = canvasW / Config.W;

        staticRoomBmp = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888);
        buildStaticRoom(new Canvas(staticRoomBmp), drawK);

        shadeBmp = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888);
        buildShadeOverlay(new Canvas(shadeBmp), canvasW, canvasH);

        windowRenderer.resize(drawK);
        paintingRenderer.resize(drawK);
        decorRenderer.resize();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (staticRoomBmp == null) return;

        long now = SystemClock.uptimeMillis();
        float dt = lastFrameMs == 0L ? 0.033f : Math.min(0.05f, Math.max(0.001f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;
        float t = (now - startMs) / 1000f;

        if (cachedEnv == null || now - envAtMs >= 1000L) {
            cachedEnv = weather.computeEnvironment();
            envAtMs = now;
        }
        WeatherService.Environment e = cachedEnv;
        Calendar clockCal;
        if (weather.overrides.hour != null) {
            clockCal = e.cal;
        } else {
            handCal.setTimeInMillis(System.currentTimeMillis());
            clockCal = handCal;
        }

        // Cover-fit 16:9 virtual space (1920x1080) onto the screen
        float vw = getWidth(), vh = getHeight();
        float scale = Math.max(vw / Config.W, vh / Config.H);
        float dx = (vw - Config.W * scale) * 0.5f;
        float dy = (vh - Config.H * scale) * 0.5f;

        canvas.save();
        canvas.translate(dx, dy);
        canvas.scale(scale, scale);

        // 1. Animated sky + outside scenery + yard dog/critters + weather
        windowRenderer.draw(canvas, t, dt, e, drawK);

        // 2. Static living room (with punched-out window hole)
        canvas.drawBitmap(staticRoomBmp, null, fullRect, bmpPaint);

        // 3. Fire, embers, smoke & mantel candles
        decorRenderer.updateFlames(t, dt, e);
        decorRenderer.drawFireAndCandles(canvas, t, dt);

        // 4. Seasonal / holiday painting over the fireplace
        paintingRenderer.draw(canvas, e, drawK);

        // 5. Update dog & balls
        dog.update(t, dt, e);

        // 6. Corner decoration, wall clock hands, room dog
        decorRenderer.drawDecor(canvas, t, e, drawK);
        decorRenderer.drawClockHands(canvas, clockCal);
        dog.drawRoom(canvas, t);

        // 7. Ambient room lighting (daylight, fire glow, lamp glow, window shaft, dust motes)
        decorRenderer.drawRoomLight(canvas, t, e);

        // 8. Vignette + bottom gradient shade (so the app row and clock pop cleanly)
        if (shadeBmp != null) {
            canvas.drawBitmap(shadeBmp, null, fullRect, bmpPaint);
        }

        canvas.restore();
    }

    private void buildShadeOverlay(Canvas c, int w, int h) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        // Elliptical vignette matching CSS radial-gradient(ellipse at 50% 42%, transparent 55%, rgba(0,0,0,.55) 100%)
        float cx = w * 0.5f, cy = h * 0.42f;
        float r = (float) Math.hypot(w * 0.5f, h * 0.58f);
        RadialGradient rg = new RadialGradient(cx, cy, r,
                new int[]{Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(140, 0, 0, 0)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        Config.setShader(p, rg);
        c.drawRect(0, 0, w, h, p);

        // Bottom shade matching linear-gradient(transparent 78%, rgba(0,0,0,.55))
        Config.setShader(p, Config.linear(0, h * 0.78f, 0, h, Color.TRANSPARENT, Color.argb(140, 0, 0, 0)));
        c.drawRect(0, h * 0.78f, w, h, p);
    }

    private void buildStaticRoom(Canvas c, float k) {
        c.save();
        c.scale(k, k);

        Config.Rng r = new Config.Rng(7);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Path path = new Path();
        Path arch = new Path();
        Config.buildArchPath(arch);

        // Wall
        p.setStyle(Paint.Style.FILL);
        Config.setShader(p, Config.linear(0, 0, 0, 800,
                Color.parseColor("#24182a"), Color.parseColor("#3a2834"), Color.parseColor("#432e34")));
        c.drawRect(0, 0, Config.W, 800, p);
        p.setShader(null);
        p.setColor(Color.argb(6, 255, 255, 255));
        for (float x = 0; x < Config.W; x += 64f) c.drawRect(x, 26, x + 22, 800, p);
        p.setColor(Color.parseColor("#1b1219")); c.drawRect(0, 0, Config.W, 26, p);
        p.setColor(Color.parseColor("#4b3640")); c.drawRect(0, 26, Config.W, 30, p);

        // Window: punch transparent hole so animated sky shows through
        c.drawRect(Config.WX, Config.WY, Config.WX + Config.WW, Config.WY + Config.WH, clearPaint);
        Config.setShader(p, Config.linear(Config.WX, Config.WY, Config.WX + Config.WW, Config.WY + Config.WH,
                Color.argb(0, 255, 255, 255), Color.argb(13, 255, 255, 255),
                Color.argb(0, 255, 255, 255), Color.argb(9, 255, 255, 255), Color.argb(0, 255, 255, 255)));
        c.drawRect(Config.WX, Config.WY, Config.WX + Config.WW, Config.WY + Config.WH, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.parseColor("#7d6858"));
        p.setStrokeWidth(18f);
        c.drawRect(Config.WX - 9, Config.WY - 9, Config.WX + Config.WW + 9, Config.WY + Config.WH + 9, p);
        p.setStyle(Paint.Style.FILL);
        c.drawRect(Config.WX + Config.WW * 0.5f - 5, Config.WY, Config.WX + Config.WW * 0.5f + 5, Config.WY + Config.WH, p);
        c.drawRect(Config.WX, Config.WY + Config.WH * 0.5f - 5, Config.WX + Config.WW, Config.WY + Config.WH * 0.5f + 5, p);
        p.setColor(Color.parseColor("#8a7462"));
        c.drawRect(Config.WX - 34, Config.WY + Config.WH + 8, Config.WX + Config.WW + 34, Config.WY + Config.WH + 30, p);
        p.setColor(Color.argb(77, 0, 0, 0));
        c.drawRect(Config.WX - 34, Config.WY + Config.WH + 30, Config.WX + Config.WW + 34, Config.WY + Config.WH + 38, p);

        // Curtains + rod
        int[] folds = new int[9];
        for (int i = 0; i <= 8; i++) folds[i] = i % 2 != 0 ? Color.parseColor("#7a2a38") : Color.parseColor("#4e1a25");
        float[][] curts = {{160, 300}, {740, 880}};
        for (float[] cu : curts) {
            float x0 = cu[0], x1 = cu[1];
            Config.setShader(p, Config.linear(x0, 0, x1, 0, folds));
            path.reset();
            path.moveTo(x0, 118);
            path.lineTo(x1, 118);
            path.lineTo(x1 + (x0 < 500 ? -10 : 14), 700);
            path.lineTo(x0 + (x0 < 500 ? -14 : 10), 700);
            path.close();
            c.drawPath(path, p);
            p.setShader(null);
            p.setColor(Color.argb(64, 0, 0, 0));
            c.drawRect(x0, 118, x1, 128, p);
        }
        p.setColor(Color.parseColor("#2c2420"));
        c.drawRect(140, 110, 900, 119, p);
        c.drawCircle(140, 114, 11, p);
        c.drawCircle(900, 114, 11, p);

        // Couch under the window
        p.setColor(Color.parseColor("#26333f")); c.drawRoundRect(250, 650, 810, 740, 26, 26, p);
        Config.setShader(p, Config.linear(0, 650, 0, 740, Color.parseColor("#3c5266"), Color.parseColor("#2c3d4d")));
        c.drawRoundRect(262, 656, 798, 736, 22, 22, p);
        p.setShader(null);
        p.setColor(Color.parseColor("#2f4253")); c.drawRoundRect(250, 715, 810, 777, 14, 14, p);
        p.setColor(Color.parseColor("#3d556a"));
        c.drawRoundRect(262, 712, 527, 742, 12, 12, p);
        c.drawRoundRect(533, 712, 798, 742, 12, 12, p);
        p.setColor(Color.parseColor("#1e2a35"));
        c.drawRoundRect(228, 680, 278, 780, 18, 18, p);
        c.drawRoundRect(782, 680, 832, 780, 18, 18, p);
        // Pillows
        c.save(); c.translate(320, 688); c.rotate((float) Math.toDegrees(-0.18));
        p.setColor(Color.parseColor("#c56a35")); c.drawRoundRect(-36, -32, 36, 32, 16, 16, p); c.restore();
        c.save(); c.translate(735, 690); c.rotate((float) Math.toDegrees(0.15));
        p.setColor(Color.parseColor("#d9b26b")); c.drawRoundRect(-32, -30, 32, 30, 16, 16, p); c.restore();
        p.setColor(Color.parseColor("#16100c"));
        c.drawRect(262, 777, 274, 795, p);
        c.drawRect(786, 777, 798, 795, p);

        // Wall clock face
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#efe6d6"));
        c.drawCircle(1010, 250, 72, p);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.parseColor("#4a3828"));
        p.setStrokeWidth(9f);
        c.drawCircle(1010, 250, 72, p);
        for (int i = 0; i < 12; i++) {
            double a = i / 12.0 * Math.PI * 2.0;
            p.setStrokeWidth(i % 3 != 0 ? 3f : 6f);
            c.drawLine(1010f + (float) Math.cos(a) * 52f, 250f + (float) Math.sin(a) * 52f,
                    1010f + (float) Math.cos(a) * 62f, 250f + (float) Math.sin(a) * 62f, p);
        }

        // Fireplace stone surround (clipped so stone blocks never overhang the edges)
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#4a3d3a"));
        c.drawRect(1180, 455, 1660, 800, p);
        c.save();
        c.clipRect(1180, 455, 1660, 800);
        for (int y = 460; y < 800; y += 28) {
            for (float x = 1180 + ((y / 28) % 2) * 22; x < 1660; x += 44 + r.next() * 20) {
                boolean light = r.next() < 0.5f;
                int al = Math.round((0.04f + r.next() * 0.06f) * 255f);
                p.setColor(light ? Color.argb(al, 255, 255, 255) : Color.argb(al, 0, 0, 0));
                float sw = 38 + r.next() * 14;
                c.drawRoundRect(x + 2, y + 2, x + 2 + sw, y + 26, 5, 5, p);
            }
        }
        c.restore();
        Config.setShader(p, Config.linear(0, 425, 0, 457, Color.parseColor("#7a5233"), Color.parseColor("#4e321e")));
        c.drawRect(1150, 425, 1690, 457, p);
        p.setShader(null);
        p.setColor(Color.argb(90, 0, 0, 0));
        c.drawRect(1160, 457, 1680, 465, p);

        p.setColor(Color.parseColor("#0d0605"));
        c.drawPath(arch, p);
        c.save();
        c.clipPath(arch);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.argb(46, 120, 60, 40));
        p.setStrokeWidth(2f);
        for (int y = 600; y < 800; y += 20) {
            c.drawLine(1290, y, 1550, y, p);
            for (int x = 1290 + ((y / 20) % 2) * 20; x < 1550; x += 40) {
                c.drawLine(x, y, x, y + 20, p);
            }
        }
        c.restore();

        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.parseColor("#2e2422"));
        p.setStrokeWidth(10f);
        c.drawPath(arch, p);

        // Fireplace logs
        p.setStyle(Paint.Style.FILL);
        float[][] logs = {{1420, 784, 190, -0.08f}, {1410, 790, 200, 0.1f}, {1430, 776, 150, 0.02f}};
        for (float[] lg : logs) {
            c.save();
            c.translate(lg[0], lg[1]);
            c.rotate((float) Math.toDegrees(lg[3]));
            p.setColor(Color.parseColor("#3a2215"));
            c.drawRoundRect(-lg[2] * 0.5f, -11, lg[2] * 0.5f, 11, 11, 11, p);
            p.setColor(Color.parseColor("#6b4a30"));
            c.drawOval(lg[2] * 0.5f - 13, -10, lg[2] * 0.5f + 1, 10, p);
            c.restore();
        }
        p.setColor(Color.parseColor("#5e514c")); c.drawRect(1150, 800, 1690, 830, p);
        p.setColor(Color.parseColor("#74655f")); c.drawRect(1150, 800, 1690, 804, p);

        // Mantel candles
        p.setColor(Color.parseColor("#efe3c8"));
        c.drawRect(1202, 365, 1218, 425, p);
        c.drawRect(1238, 383, 1254, 425, p);
        p.setColor(Color.parseColor("#2a2a2a"));
        c.drawRect(1209, 357, 1211, 365, p);
        c.drawRect(1245, 375, 1247, 383, p);

        // Floor
        Config.setShader(p, Config.linear(0, 800, 0, 1080,
                Color.parseColor("#3d2819"), Color.parseColor("#2a1b10"), Color.parseColor("#1c120b")));
        c.drawRect(0, 800, Config.W, 1080, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.argb(90, 0, 0, 0));
        p.setStrokeWidth(2f);
        for (float y = 800f, s = 12f; y < Config.H; y += s, s *= 1.2f) {
            c.drawLine(0, y, Config.W, y, p);
            for (float x = r.next() * 300f; x < Config.W; x += 220f + r.next() * 260f) {
                c.drawLine(x, y, x, y + s, p);
            }
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#21160f"));
        c.drawRect(0, 786, Config.W, 804, p);

        // Rug
        p.setColor(Color.parseColor("#5a1e22"));
        c.drawOval(900 - 640, 960 - 105, 900 + 640, 960 + 105, p);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.parseColor("#c99a5b"));
        p.setStrokeWidth(4f);
        c.drawOval(900 - 605, 960 - 90, 900 + 605, 960 + 90, p);
        p.setColor(Color.argb(102, 201, 154, 91));
        p.setStrokeWidth(2f);
        c.drawOval(900 - 420, 960 - 58, 900 + 420, 960 + 58, p);

        // Floor lamp
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#16100c")); c.drawOval(110 - 52, 800 - 11, 110 + 52, 800 + 11, p);
        p.setColor(Color.parseColor("#2b221c")); c.drawRect(106, 420, 114, 800, p);
        Config.setShader(p, Config.linear(0, 330, 0, 430, Color.parseColor("#f6dfae"), Color.parseColor("#e4b46e")));
        path.reset();
        path.moveTo(72, 330); path.lineTo(148, 330); path.lineTo(182, 430); path.lineTo(38, 430); path.close();
        c.drawPath(path, p);
        p.setShader(null);

        // Dog bed
        p.setColor(Color.argb(77, 0, 0, 0));
        c.drawOval(Config.BED_X - 98, Config.BED_Y + 8 - 28, Config.BED_X + 98, Config.BED_Y + 8 + 28, p);
        p.setColor(Color.parseColor("#34506f"));
        c.drawOval(Config.BED_X - 94, Config.BED_Y - 4 - 32, Config.BED_X + 94, Config.BED_Y - 4 + 32, p);
        p.setColor(Color.parseColor("#d8c8a8"));
        c.drawOval(Config.BED_X - 76, Config.BED_Y - 2 - 20, Config.BED_X + 76, Config.BED_Y - 2 + 20, p);
        p.setColor(Color.argb(31, 0, 0, 0));
        c.drawOval(Config.BED_X - 70, Config.BED_Y - 6 - 14, Config.BED_X + 70, Config.BED_Y - 6 + 14, p);

        c.restore();
    }
}
