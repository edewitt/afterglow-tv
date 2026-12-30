package com.home.livingroom;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Golden dog state machine & renderer, red balls (room + yard), and Easter bunny / Thanksgiving
 * turkey yard critters with the 3-pass yard chase sequence.
 */
public final class DogController {

    private static final int FUR = Color.parseColor("#c8913f");
    private static final int FUR_D = Color.parseColor("#a8752e");
    private static final int FUR_L = Color.parseColor("#ecc993");
    private static final int EAR = Color.parseColor("#7a4f1e");
    private static final int INK = Color.parseColor("#24170e");

    private static final class Spot {
        final String name;
        final float x, y, dir;
        Spot(String name, float x, float y, float dir) {
            this.name = name; this.x = x; this.y = y; this.dir = dir;
        }
    }

    private static final Spot[] SPOTS = {
            new Spot("bed", Config.BED_X - 8f, Config.BED_Y + 16f, -1f),
            new Spot("couch", 540f, 742f, 1f),
            new Spot("rug", 1120f, Config.FLOOR, 1f)
    };

    private static final class Waypoint {
        final float x, y;
        final boolean hop;
        Waypoint(float x, float y, boolean hop) { this.x = x; this.y = y; this.hop = hop; }
    }

    private static final class Ball {
        float x, y, x0, x1, fly = 1f, T = 1f, h = 0f;
        final float ground, lo, gap, r;
        float hi;
        Ball(float x, float ground, float lo, float hi, float gap, float r) {
            this.x = x; this.y = ground; this.x0 = x; this.x1 = x;
            this.ground = ground; this.lo = lo; this.hi = hi; this.gap = gap; this.r = r;
        }
    }

    private static final class Critter {
        float x, dir;
        String state = "roam"; // roam, flee, hide, peek, leave, gone
        float backAt, peekAt, lookT;
        float side = 1f;
        // turkey fields
        float tx, peck;
        // bunny fields
        float hopK = 1f, rest = 0f;
        int hops = 0;

        Critter(float x, float dir, float tx) {
            this.x = x; this.dir = dir; this.tx = tx;
        }
    }

    private final Config.Rng rng;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF oval = new RectF();

    // Dog state
    private float dogX, dogY, dogDir = -1f;
    private String mode = "sleep"; // sleep, walk, play
    private Spot spot = null;
    private float until = -1f;
    private final Deque<Waypoint> waypoints = new ArrayDeque<>();
    private Runnable thenAction = null;
    private String pose = "sleep"; // sleep, walk, run, stand, bow
    private float phase = 0f;
    private float wait = 0f;
    private String where = "room"; // room, yard
    private boolean goingOut = false;
    private boolean hasHopFrom = false;
    private float hopFromX, hopFromY, hopK = 0f;
    private float bowUntil = -1f;
    private boolean bowed = false;
    private float nextChase = 0f;
    private String dogChase = null; // null, "run", "look"
    private float lookStart = 0f, lookDir = 1f;
    private float dogT = 0f;
    private float timeSpeed = Config.TIME_SPEED;

    // Chase state
    private boolean chaseOn = false;
    private int chasePass = 0;
    private float chaseDir = 1f;

    private final Ball ball = new Ball(1000f, Config.FLOOR + 6f, 720f, 1500f, 250f, 10f);
    private final Ball yardBall = new Ball(Config.WX + Config.WW * 0.6f, Config.YARD_Y - 3f,
            Config.WX + 40f, Config.WX + Config.WW - 40f, 120f, 3.5f);

    private final Critter turkey = new Critter(Config.WX + Config.WW * 0.7f, -1f, Config.WX + Config.WW * 0.45f);
    private final Critter bunny = new Critter(Config.WX + Config.WW * 0.35f, 1f, 0f);

    public DogController(Config.Rng rng) {
        this.rng = rng;
        zPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        zPaint.setTextAlign(Paint.Align.CENTER);
    }

    private boolean dogOut() {
        return "yard".equals(where) || goingOut;
    }

    private static boolean outOfView(float x) {
        return x < Config.WX - Config.EDGE || x > Config.WX + Config.WW + Config.EDGE;
    }

    private void sleepAt(Spot s) {
        mode = "sleep";
        spot = s;
        until = dogT + rng.range(20f, 40f) * 60f / timeSpeed;
    }

    private void goTo(float x, float y, Runnable then) {
        waypoints.clear();
        if (dogY < Config.FLOOR - 40f) waypoints.add(new Waypoint(dogX, Config.FLOOR, true));
        if (y < Config.FLOOR - 40f) {
            waypoints.add(new Waypoint(x, Config.FLOOR, false));
            waypoints.add(new Waypoint(x, y, true));
        } else {
            waypoints.add(new Waypoint(x, y, false));
        }
        thenAction = then;
        mode = "walk";
    }

    private void napSomewhere() {
        Spot s = SPOTS[rng.nextInt(SPOTS.length)];
        goTo(s.x, s.y, () -> sleepAt(s));
    }

    private Critter yardCritter(WeatherService.Environment e) {
        if (e.day <= 0.3f) return null;
        if (e.events.contains("bunny")) return bunny;
        if (e.events.contains("turkey")) return turkey;
        return null;
    }

    private void nextActivity(WeatherService.Environment e) {
        float r = rng.next();
        boolean day = e.day > 0.5f;
        if (day && !e.raining && r < (yardCritter(e) != null ? 0.6f : 0.3f)) {
            goOutside();
            return;
        }
        if (day && r < 0.65f) {
            float tx = Config.clamp(ball.x - 90f, 720f, 1500f);
            goTo(tx, Config.FLOOR, () -> {
                mode = "play";
                until = dogT + rng.range(2f, 4f) * 60f / timeSpeed;
            });
            return;
        }
        Spot[] others = new Spot[2];
        int k = 0;
        for (Spot s : SPOTS) {
            if (s != spot && k < 2) others[k++] = s;
        }
        Spot next = others[rng.nextInt(k)];
        goTo(next.x, next.y, () -> sleepAt(next));
    }

    private void goOutside() {
        goingOut = true;
        yardBall.x = Math.min(yardBall.x, Config.BALL_MAX);
        goTo(-150f, Config.FLOOR, () -> {
            where = "yard";
            dogX = Config.WX - 30f;
            dogY = Config.YARD_Y;
            mode = "play";
            until = dogT + rng.range(3f, 6f) * 60f / timeSpeed;
            nextChase = dogT + rng.range(5f, 20f);
        });
    }

    private void comeInside() {
        waypoints.clear();
        waypoints.add(new Waypoint(Config.WX - 30f, Config.YARD_Y, false));
        mode = "walk";
        thenAction = () -> {
            where = "room";
            dogX = -150f;
            dogY = Config.FLOOR;
            goingOut = false;
            napSomewhere();
        };
    }

    private void kick(Ball b) {
        b.x0 = b.x;
        int guard = 0;
        do {
            b.x1 = rng.range(b.lo, b.hi);
            guard++;
        } while (Math.abs(b.x1 - b.x) < b.gap && guard < 20);
        b.T = rng.range(0.9f, 1.4f);
        b.h = rng.range(60f, 150f) * b.r / 10f;
        b.fly = 0f;
    }

    public void syncTimeSpeed(float t, float newSpeed) {
        if (newSpeed <= 0f || Math.abs(newSpeed - timeSpeed) < 0.001f) return;
        float ratio = timeSpeed / newSpeed;
        if (until > t) {
            until = t + (until - t) * ratio;
        }
        if ("gone".equals(turkey.state) && turkey.backAt > t) {
            turkey.backAt = t + (turkey.backAt - t) * ratio;
        }
        if ("gone".equals(bunny.state) && bunny.backAt > t) {
            bunny.backAt = t + (bunny.backAt - t) * ratio;
        }
        timeSpeed = newSpeed;
    }

    public void update(float t, float dt, WeatherService.Environment e) {
        dogT = t;
        syncTimeSpeed(t, e.timeSpeed);
        updateDog(t, dt, e);
        updateBall(ball, dt);
        updateBall(yardBall, dt);
    }

    private void updateDog(float t, float dt, WeatherService.Environment e) {
        if (until < 0f) {
            Spot s = SPOTS[rng.nextInt(SPOTS.length)];
            dogX = s.x;
            dogY = s.y;
            sleepAt(s);
            until = t + rng.range(5f, 25f) * 60f / timeSpeed;
        }
        if (!waypoints.isEmpty()) {
            Waypoint wp = waypoints.peek();
            if (wp.hop) {
                if (!hasHopFrom) {
                    hopFromX = dogX;
                    hopFromY = dogY;
                    hasHopFrom = true;
                }
                hopK = Math.min(1f, hopK + dt / 0.55f);
                dogX = hopFromX + (wp.x - hopFromX) * hopK;
                dogY = hopFromY + (wp.y - hopFromY) * hopK - (float) Math.sin(hopK * Math.PI) * 60f;
                pose = "stand";
                if (hopK >= 1f) {
                    dogY = wp.y;
                    hasHopFrom = false;
                    hopK = 0f;
                    waypoints.poll();
                }
            } else {
                float dx = wp.x - dogX, dy = wp.y - dogY;
                float dist = (float) Math.hypot(dx, dy);
                float step = 140f * dt * ("yard".equals(where) ? Config.YARD_S : 1f);
                if (Math.abs(dx) > 2f) dogDir = Math.signum(dx);
                phase += dt * 9f;
                pose = "walk";
                if (dist <= step) {
                    dogX = wp.x;
                    dogY = wp.y;
                    waypoints.poll();
                } else {
                    dogX += dx / dist * step;
                    dogY += dy / dist * step;
                }
            }
            if (waypoints.isEmpty() && thenAction != null) {
                Runnable r = thenAction;
                thenAction = null;
                r.run();
            }
            return;
        }

        if ("sleep".equals(mode)) {
            pose = "sleep";
            if (spot != null) dogDir = spot.dir;
            if (t > until) nextActivity(e);
            return;
        }

        boolean yard = "yard".equals(where);
        Ball b = yard ? yardBall : ball;
        float s = yard ? Config.YARD_S : 1f;
        Critter critter = yard ? yardCritter(e) : null;

        if (dogChase != null && (e.day <= 0.5f || e.raining)) {
            dogChase = null;
            chaseOn = false;
        }
        if ("run".equals(dogChase)) {
            dogDir = chaseDir;
            dogX += dogDir * 550f * s * dt;
            phase += dt * 28f;
            pose = "run";
            if (chasePass == 2 && !outOfView(dogX) && (dogX - Config.LOOK_X) * dogDir >= 0f) {
                dogX = Config.LOOK_X;
                pose = "stand";
                if (critter == null || !"flee".equals(critter.state)) {
                    dogChase = "look";
                    lookStart = t;
                    lookDir = dogDir;
                    chaseOn = false;
                }
            } else if (outOfView(dogX) && (dogX - Config.WX - Config.WW * 0.5f) * dogDir > 0f) {
                if (chasePass < 2 && critter != null && "flee".equals(critter.state) && outOfView(critter.x)) {
                    chasePass++;
                    chaseDir = -chaseDir;
                    dogX += dogDir * 70f;
                } else if (critter == null || !"flee".equals(critter.state)) {
                    dogChase = null;
                    chaseOn = false;
                    comeInside();
                }
            }
            return;
        }
        if ("look".equals(dogChase)) {
            float k = t - lookStart;
            pose = "stand";
            dogDir = ((((int) Math.floor(k / 0.8f)) % 2 != 0) ? -1f : 1f) * lookDir;
            if (k > 3.2f) {
                dogChase = null;
                comeInside();
            }
            return;
        }
        if (t > until || e.day <= 0.5f || (yard && e.raining)) {
            if (yard) comeInside(); else napSomewhere();
            return;
        }
        yardBall.hi = critter != null ? Config.BALL_MAX : Config.WX + Config.WW - 40f;
        if (critter != null && "roam".equals(critter.state) && t > nextChase && Math.abs(critter.x - dogX) > 80f) {
            dogChase = "run";
            chaseOn = true;
            chasePass = 0;
            float sign = Math.signum(critter.x - dogX);
            chaseDir = sign != 0f ? sign : 1f;
            critter.state = "flee";
            return;
        }

        float dx = b.x - dogX;
        if (Math.abs(dx) > 75f * s) {
            dogDir = Math.signum(dx);
            dogX += dogDir * 320f * s * dt;
            phase += dt * 17f;
            pose = "run";
            wait = 0f;
        } else {
            pose = bowUntil > t ? "bow" : "stand";
            if (b.fly >= 1f) {
                wait += dt;
                if (wait > 0.5f) {
                    if (!bowed && rng.next() < 0.35f) {
                        bowUntil = t + 1f;
                        bowed = true;
                        wait = -0.6f;
                    } else {
                        kick(b);
                        bowed = false;
                        wait = 0f;
                    }
                }
            }
        }
    }

    private void updateBall(Ball b, float dt) {
        if (b.fly >= 1f) return;
        b.fly = Math.min(1f, b.fly + dt / b.T);
        float k = b.fly;
        b.x = b.x0 + (b.x1 - b.x0) * k;
        b.y = b.ground - (float) Math.abs(Math.sin(k * Math.PI * 2.0)) * b.h * (1f - k * 0.6f);
    }

    /** Drawn inside WindowRenderer's window clip (before the bush and weather). */
    public void drawYard(Canvas c, float t, float dt, WeatherService.Environment e) {
        if ("yard".equals(where)) {
            drawBall(c, yardBall);
            c.save();
            c.translate(dogX, dogY);
            c.scale(dogDir * Config.YARD_S, Config.YARD_S);
            drawDogStanding(c, t);
            c.restore();
        }
        if (e.day > 0.3f && e.events.contains("turkey")) {
            drawTurkeyYard(c, t, dt);
        }
        if (e.day > 0.3f && e.events.contains("bunny")) {
            drawBunnyYard(c, t, dt);
        }
    }

    /** Drawn inside RoomView (room ball, room dog, drifting z's, dog bed front lip). */
    public void drawRoom(Canvas c, float t) {
        drawBall(c, ball);
        if ("room".equals(where)) {
            c.save();
            c.translate(dogX, dogY);
            c.scale(dogDir, 1f);
            if ("sleep".equals(pose)) {
                drawDogLying(c, t);
            } else {
                drawDogStanding(c, t);
            }
            c.restore();
        }
        if ("room".equals(where) && "sleep".equals(pose)) {
            for (int i = 0; i < 3; i++) {
                float pf = (t * 0.35f + i / 3f) % 1f;
                int al = Math.round((float) Math.sin(pf * Math.PI) * 0.7f * 255f);
                zPaint.setColor(Color.argb(Math.max(0, al), 255, 255, 255));
                zPaint.setTextSize(12f + pf * 10f);
                c.drawText("z", dogX + dogDir * (70f + pf * 25f), dogY - 50f - pf * 45f, zPaint);
            }
        }
        // Front lip of the dog bed
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setColor(Color.parseColor("#2c4560"));
        p.setStrokeWidth(12f);
        oval.set(Config.BED_X - 88f, Config.BED_Y - 4f - 26f, Config.BED_X + 88f, Config.BED_Y - 4f + 26f);
        float startDeg = (float) Math.toDegrees(0.15);
        float sweepDeg = (float) Math.toDegrees(1.85 - 0.15);
        c.drawArc(oval, startDeg, sweepDeg, false, p);
    }

    private void drawBall(Canvas c, Ball b) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(77, 0, 0, 0));
        c.drawOval(b.x - b.r * 1.1f, b.ground + b.r * 0.6f, b.x + b.r * 1.1f, b.ground + b.r * 1.2f, p);
        p.setColor(Color.parseColor("#d23a2e"));
        c.drawCircle(b.x, b.y, b.r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.parseColor("#f4e4c8"));
        p.setStrokeWidth(b.r / 5f);
        oval.set(b.x - b.r, b.y - b.r, b.x + b.r, b.y + b.r);
        c.drawArc(oval, (float) Math.toDegrees(-0.6), (float) Math.toDegrees(1.8), false, p);
    }

    private void drawDogStanding(Canvas c, float t) {
        boolean moving = "walk".equals(pose) || "run".equals(pose);
        boolean run = "run".equals(pose);
        boolean bow = "bow".equals(pose);
        float bob = moving ? (float) Math.abs(Math.cos(phase)) * (run ? 6f : 2f) : 0f;
        float low = bow ? 16f : 0f;
        boolean happy = "play".equals(mode);

        // Legs
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(FUR_D);
        p.setStrokeWidth(10f);
        float[][] legs = {{-36f, 0f}, {-22f, (float) Math.PI}, {26f, (float) Math.PI}, {40f, 0f}};
        for (float[] leg : legs) {
            float lx = leg[0], ph = leg[1];
            float top = -40f - bob + (lx > 0f ? low : 0f);
            float a = moving ? (float) Math.sin(phase + ph) * (run ? 0.6f : 0.35f) : 0f;
            float len = -top;
            c.drawLine(lx, top, lx + (float) Math.sin(a) * len, top + (float) Math.cos(a) * len, p);
        }

        // Tail
        c.save();
        c.translate(-48f, -56f - bob);
        float tailRad = -0.5f + (float) Math.sin(t * (happy ? 15f : 3f)) * (happy ? 0.5f : 0.15f);
        c.rotate((float) Math.toDegrees(tailRad));
        p.setColor(FUR);
        p.setStrokeWidth(9f);
        path.reset();
        path.moveTo(0, 0);
        path.quadTo(-14, -18, -6, -38);
        c.drawPath(path, p);
        c.restore();

        // Body
        c.save();
        c.translate(0f, -52f - bob + low * 0.4f);
        if (bow) c.rotate((float) Math.toDegrees(0.2));
        p.setStyle(Paint.Style.FILL);
        p.setColor(FUR);
        c.drawOval(-52, -22, 52, 22, p);
        p.setColor(FUR_L);
        c.drawOval(34 - 18, 4 - 17, 34 + 18, 4 + 17, p);
        c.restore();

        // Head
        float hx = 56f, hy = -82f - bob + low * 1.4f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(FUR);
        c.drawCircle(hx, hy, 20f, p);
        p.setColor(FUR_L);
        c.drawOval(hx + 18 - 14, hy + 7 - 9, hx + 18 + 14, hy + 7 + 9, p);
        if (run || happy) {
            c.save();
            c.translate(hx + 20, hy + 17);
            c.rotate((float) Math.toDegrees(0.2));
            p.setColor(Color.parseColor("#e8708a"));
            c.drawOval(-4, -7, 4, 7, p);
            c.restore();
        }
        p.setColor(INK);
        c.drawCircle(hx + 31, hy + 4, 4.5f, p);
        c.drawCircle(hx + 6, hy - 4, 2.6f, p);
        c.save();
        c.translate(hx - 8, hy + 6);
        c.rotate((float) Math.toDegrees(0.3 + (moving ? Math.sin(phase * 2f) * 0.2 : 0.0)));
        p.setColor(EAR);
        c.drawOval(-8, -16, 8, 16, p);
        c.restore();
    }

    private void drawDogLying(Canvas c, float t) {
        float b = 1f + 0.05f * (float) Math.sin(t * 1.5);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(FUR);
        p.setStrokeWidth(9f);
        path.reset();
        path.moveTo(-56, -14);
        path.quadTo(-62, 2, -20, 0);
        c.drawPath(path, p);

        p.setStyle(Paint.Style.FILL);
        p.setColor(FUR);
        c.drawOval(-60, -22 - 22 * b, 60, -22 + 22 * b, p);
        p.setColor(FUR_D);
        c.drawOval(-56, -22 - 18 * b, -4, -22 + 18 * b, p);
        p.setColor(FUR_L);
        c.drawRoundRect(36, -11, 84, -1, 5, 5, p);
        c.drawRoundRect(30, -4, 78, 5, 5, 5, p);

        float hx = 62f, hy = -24f;
        p.setColor(FUR);
        c.drawCircle(hx, hy, 19f, p);
        p.setColor(FUR_L);
        c.drawOval(hx + 17 - 13, hy + 6 - 8.5f, hx + 17 + 13, hy + 6 + 8.5f, p);
        p.setColor(INK);
        c.drawCircle(hx + 29, hy + 4, 4f, p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        oval.set(hx + 5 - 4, hy - 3 - 4, hx + 5 + 4, hy - 3 + 4);
        c.drawArc(oval, (float) Math.toDegrees(0.2), (float) Math.toDegrees(2.7), false, p);

        c.save();
        c.translate(hx - 7, hy + 5);
        c.rotate((float) Math.toDegrees(0.9));
        p.setStyle(Paint.Style.FILL);
        p.setColor(EAR);
        c.drawOval(-8, -15, 8, 15, p);
        c.restore();
    }

    // Returns Float.NaN = hidden, -1f = roam, >= 0f = move speed in cr.dir
    private float critterChase(Critter cr, float t, float fast, float slow) {
        if ("gone".equals(cr.state)) {
            if (t < cr.backAt) return Float.NaN;
            cr.state = "roam";
            cr.dir = (dogOut() || rng.next() < 0.5f) ? -1f : 1f;
            cr.x = cr.dir > 0f ? Config.WX - 30f : Config.WX + Config.WW + 30f;
        }
        if ("roam".equals(cr.state)) return -1f;
        if ("flee".equals(cr.state)) {
            if (chaseOn) cr.dir = chaseDir;
            if (chaseOn && chasePass == 2 && (cr.x - Config.TREE_X) * cr.dir >= 0f) {
                cr.x = Config.TREE_X;
                cr.state = "hide";
                cr.peekAt = 0f;
                return Float.NaN;
            }
            if (!outOfView(cr.x)) return fast;
            if (!chaseOn) {
                cr.state = "gone";
                cr.backAt = t + rng.range(10f, 20f) * 60f / timeSpeed;
                return Float.NaN;
            }
            cr.x = cr.x < Config.WX ? Config.WX - Config.EDGE - 1f : Config.WX + Config.WW + Config.EDGE + 1f;
            return (cr.x - Config.WX - Config.WW * 0.5f) * cr.dir > 0f ? Float.NaN : fast;
        }
        if ("hide".equals(cr.state)) {
            if ("yard".equals(where)) return Float.NaN;
            if (cr.peekAt == 0f) cr.peekAt = t + rng.range(2f, 4f);
            if (t > cr.peekAt) {
                cr.state = "peek";
                cr.side = rng.next() < 0.5f ? -1f : 1f;
                cr.lookT = 0f;
            }
            return Float.NaN;
        }
        if ("peek".equals(cr.state)) {
            if (Math.abs(cr.x - Config.TREE_X) < Config.PEEK) {
                cr.dir = cr.side;
                return slow;
            }
            if (cr.lookT == 0f) cr.lookT = t;
            float k = t - cr.lookT;
            cr.dir = cr.side * ((((int) Math.floor(k / 0.8f)) % 2 != 0) ? -1f : 1f);
            if (k > 2.4f) {
                cr.state = "leave";
                cr.dir = cr.side;
            }
            return 0f;
        }
        if (outOfView(cr.x)) {
            cr.state = "gone";
            cr.backAt = t + rng.range(10f, 20f) * 60f / timeSpeed;
            return Float.NaN;
        }
        return slow;
    }

    private void drawTurkeyYard(Canvas c, float t, float dt) {
        Critter k = turkey;
        float mv = critterChase(k, t, 200f, 22f);
        if (Float.isNaN(mv)) return;
        boolean roam = mv < 0f;
        boolean running = !roam && mv >= 100f;
        if (!roam) {
            k.peck = 0f;
            k.tx = k.x;
            k.x += k.dir * mv * dt;
        } else {
            float lo = dogOut() ? Config.FAR_X + 20f : Config.WX + 60f;
            if (k.tx < lo - 20f || k.tx > Config.WX + Config.WW - 30f) {
                k.tx = rng.range(lo, Config.WX + Config.WW - 40f);
            }
            float dx = k.tx - k.x;
            if (k.peck > 0f && !(dogOut() && k.x < Config.FAR_X)) {
                k.peck -= dt;
                if (k.peck <= 0f) k.tx = rng.range(lo, Config.WX + Config.WW - 40f);
            } else if (Math.abs(dx) < 2f) {
                k.peck = rng.range(2f, 5f);
            } else {
                k.peck = 0f;
                k.dir = Math.signum(dx);
                k.x += k.dir * (dogOut() && k.x < Config.FAR_X ? 40f : 16f) * dt;
            }
        }
        boolean walking = k.peck <= 0f && mv != 0f;
        float pk = k.peck > 0f ? Math.max(0f, (float) Math.sin(t * 7f)) : 0f;
        float step = walking ? (float) Math.sin(t * (running ? 20f : 8f)) : 0f;

        c.save();
        c.translate(k.x, Config.YARD_Y);
        c.scale(k.dir * 0.45f, 0.45f);

        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.parseColor("#d08a2a"));
        p.setStrokeWidth(3f);
        c.drawLine(-4, -14, -4 + step * 5, 0, p);
        c.drawLine(6, -14, 6 - step * 5, 0, p);

        p.setStyle(Paint.Style.FILL);
        float[] fanR = {44f, 38f, 32f, 26f};
        int[] fanC = {Color.parseColor("#5a3a1e"), Color.parseColor("#c98a3e"),
                Color.parseColor("#6e4524"), Color.parseColor("#e3c48e")};
        for (int i = 0; i < fanR.length; i++) {
            float rr = fanR[i];
            p.setColor(fanC[i]);
            oval.set(-12 - rr, -34 - rr, -12 + rr, -34 + rr);
            c.drawArc(oval, 189f, 162f, true, p);
        }
        p.setColor(Color.parseColor("#4a2e1a"));
        c.drawOval(-24, -43, 24, -9, p);
        c.save();
        c.translate(-2, -26);
        c.rotate((float) Math.toDegrees(-0.2));
        p.setColor(Color.parseColor("#6e4a2e"));
        c.drawOval(-14, -10, 14, 10, p);
        c.restore();

        float hx = 24f + pk * 6f, hy = -46f + pk * 30f;
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.parseColor("#6a4a3a"));
        p.setStrokeWidth(6f);
        c.drawLine(16, -32, hx, hy, p);

        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#9fb0c4"));
        c.drawCircle(hx, hy, 6f, p);
        p.setColor(Color.parseColor("#e0b030"));
        path.reset();
        path.moveTo(hx + 5, hy - 2);
        path.lineTo(hx + 12, hy + 1);
        path.lineTo(hx + 5, hy + 3);
        path.close();
        c.drawPath(path, p);
        p.setColor(Color.parseColor("#d23a2e"));
        c.drawOval(hx + 1.5f, hy + 3, hx + 6.5f, hy + 13, p);
        p.setColor(Color.parseColor("#111111"));
        c.drawCircle(hx + 1, hy - 2, 1.4f, p);
        c.restore();
    }

    private void drawBunnyYard(Canvas c, float t, float dt) {
        Critter b = bunny;
        float mv = critterChase(b, t, 190f, 50f);
        if (Float.isNaN(mv)) return;
        boolean roam = mv < 0f;
        float speed = roam ? 50f : mv;
        if (!roam) {
            b.hops = 0;
            b.rest = 0f;
            if (mv != 0f && b.hopK >= 1f) b.hopK = 0f;
        }
        if (b.hopK < 1f) {
            b.hopK = Math.min(1f, b.hopK + dt / (speed >= 100f ? 0.22f : 0.45f));
            b.x += b.dir * speed * dt;
        } else if (!roam) {
            // sitting still, looking around
        } else if (dogOut() && b.x < Config.FAR_X) {
            b.dir = 1f;
            b.hopK = 0f;
        } else if (b.hops > 0) {
            if (dogOut() && b.x + b.dir * 25f < Config.FAR_X) b.dir = 1f;
            b.hops--;
            b.hopK = 0f;
        } else if (b.rest > 0f) {
            b.rest -= dt;
        } else {
            b.hops = 2 + rng.nextInt(4);
            b.rest = rng.range(1f, 3f);
            if (b.x < Config.WX + 90f) b.dir = 1f;
            else if (b.x > Config.WX + Config.WW - 70f) b.dir = -1f;
            else if (rng.next() < 0.4f) b.dir = -b.dir;
        }
        boolean hop = b.hopK < 1f;
        float lift = hop ? (float) Math.sin(b.hopK * Math.PI) * 14f : 0f;
        float ear = (!hop && (t % 4f) < 0.2f) ? 0.25f : 0f;

        c.save();
        c.translate(b.x, Config.YARD_Y - lift);
        c.scale(b.dir, 1f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#b89a7a"));
        c.save();
        c.translate(0, -10);
        if (hop) c.rotate((float) Math.toDegrees(-0.2));
        c.drawOval(hop ? -14 : -12, hop ? -8 : -10, hop ? 14 : 12, hop ? 8 : 10, p);
        c.restore();
        c.drawCircle(11, -17, 7, p);

        c.save();
        c.translate(9, -22);
        c.rotate((float) Math.toDegrees(-0.25f - ear));
        c.drawOval(-2.6f, -16f, 2.6f, 0f, p);
        c.restore();

        c.save();
        c.translate(12, -22);
        c.rotate((float) Math.toDegrees(0.05));
        c.drawOval(-2.6f, -16f, 2.6f, 0f, p);
        c.restore();

        p.setColor(Color.WHITE);
        c.drawCircle(-12, -12, 4, p);
        p.setColor(Color.parseColor("#222222"));
        c.drawCircle(14, -18, 1.3f, p);
        c.restore();
    }
}
