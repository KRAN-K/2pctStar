package com.kran.twopctstar;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/**
 * The view from outside: planets up close, their orbits, the neighbouring stars, the Milky Way and
 * other galaxies. Positions are in astronomical units on the plane of Earth's orbit, Sun at zero.
 */
public final class SpaceView extends View {
    public interface Info { void show(String title, String text); }

    static final double LY = 63241.1, KM = 1 / 149597870.7;
    public static final String[] LEVELS = {"Planets", "Solar System", "Stars", "Milky Way", "Galaxies", "Universe"};
    /** Half the width of each level's view, in astronomical units. */
    private static final double[] SPAN = {1.9, 34, 45 * LY, 80000 * LY, 3.5e6 * LY, 6e10 * LY};
    private static final double MIN = 3000 * KM, MAX = 8e10 * LY;

    private static final String[] NAMES = {"Sun", "Mercury", "Venus", "Earth", "Mars", "Jupiter", "Saturn", "Uranus", "Neptune", "Moon"};
    private static final double[] RADIUS_KM = {695700, 2440, 6052, 6371, 3390, 69911, 58232, 25362, 24622, 1737};
    private static final double[] PERIOD = {0, 87.97, 224.7, 365.26, 686.98, 4332.6, 10759, 30687, 60190, 27.32};
    private static final int[] COLOR = {0xffffd75e, 0xffb9aca0, 0xfff1ddb0, 0xff5b9dff, 0xffe8704a, 0xffdcb58a, 0xffe6cd8c, 0xff9fe4e8, 0xff5d7ff0, 0xffcccccc};
    private static final String[] ABOUT = {
            "Our star. Light from here takes about 8 minutes to reach Earth.",
            "The smallest planet and the closest to the Sun. A year lasts 88 days.",
            "Wrapped in thick clouds, and hotter than Mercury.",
            "Home. The only world known to have life.",
            "The red planet, with the tallest volcano known, Olympus Mons.",
            "The largest planet. Its Great Red Spot is a storm wider than Earth.",
            "The rings are mostly pieces of ice.",
            "An ice giant that spins tipped on its side.",
            "The farthest planet. One year there lasts about 165 of ours.",
            "Earth's Moon, about 384,000 km away."};

    private static final class Mark {
        String name, about;
        double[] at;
        double from, to; // shown while the half width is between these
        int color;
    }

    private final float dp;
    private final Info info;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG), image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final ScaleGestureDetector pinch;
    private final double[][] orbits = new double[9][];
    private final float[] galaxy = new float[9000 * 3], web = new float[1800 * 3];
    private final int[] galaxyColor = new int[9000];
    private final List<Mark> marks = new ArrayList<>();
    private final double[] galacticCenter;
    private final Globe globes;
    private final Bitmap[] pictures = new Bitmap[10];
    private final String[] pictureKey = new String[10];
    private final double[] turned = new double[10];
    private final double[] starAt;
    private final int[] starColor, starBright;
    private final float[] starSize;
    private int starCount;
    private boolean touching;

    private long time;
    private double span = SPAN[1], goal = SPAN[1];
    private double yaw = 0.4, tilt = 1.0;
    private final double[] center = {0, 0, 0};
    private int focus = -1; // planet the view is following
    private boolean playing;
    private double daysPerSecond = 1;
    private boolean live = true; // the clock follows the real one until the orbits are run
    private final long ahead; // how far the sky's clock was set from the real one
    private long lastStep; // uptime of the previous playing frame
    private float downX, downY, lastX, lastY;
    private boolean moved;

    // set for each frame
    private double cy1, sy1, ct, st, k;

    public SpaceView(Context c, long ms, Info info) {
        super(c);
        this.info = info;
        time = ms;
        ahead = ms - System.currentTimeMillis();
        dp = getResources().getDisplayMetrics().density;
        setBackgroundColor(0xff03040a);
        for (int b = 1; b <= 8; b++) {
            double[] o = new double[181 * 3];
            for (int i = 0; i <= 180; i++) System.arraycopy(Astro.helio(b, ms + (long) (PERIOD[b] * 86400000L * i / 180)), 0, o, i * 3, 3);
            orbits[b] = o;
        }
        galacticCenter = scaled(fromSky(266.4, -28.94), 26000 * LY);
        buildGalaxy();
        Sky sky = Sky.get(c);
        buildMarks(sky);
        globes = new Globe(c);
        starAt = new double[sky.stars.size() * 3];
        starColor = new int[sky.stars.size()];
        starBright = new int[sky.stars.size()];
        starSize = new float[sky.stars.size()];
        for (Sky.Obj o : sky.stars) {
            if (o.mag > 5.2 || o.eq == null) continue;
            System.arraycopy(tip(o.eq), 0, starAt, starCount * 3, 3);
            starColor[starCount] = o.bv < 0.1 ? 0xffc4d6ff : o.bv < 0.6 ? 0xfff4f6ff : o.bv < 1.2 ? 0xffffe9c4 : 0xffffc69a;
            starBright[starCount] = (int) Math.max(70, Math.min(255, 255 - (o.mag - 0.5) * 40));
            starSize[starCount] = (float) Math.max(0.5, 1.9 - o.mag * 0.27);
            starCount++;
        }
        pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                span = goal = clamp(span / d.getScaleFactor());
                if (focus >= 0 && span > 0.4) focus = -1;
                invalidate();
                return true;
            }
        });
        pinch.setQuickScaleEnabled(false);
    }

    private static double clamp(double s) { return Math.max(MIN, Math.min(MAX, s)); }

    /** Sky coordinates to a unit vector on the plane of Earth's orbit. */
    static double[] fromSky(double ra, double dec) { return tip(Astro.vec(ra, dec)); }

    private static double[] tip(double[] q) {
        double e = 23.4393 * Astro.D2R;
        return new double[]{q[0], q[1] * Math.cos(e) + q[2] * Math.sin(e), -q[1] * Math.sin(e) + q[2] * Math.cos(e)};
    }

    private static double[] scaled(double[] v, double k) { return new double[]{v[0] * k, v[1] * k, v[2] * k}; }

    /** Where a body is: the Sun at zero, the planets on their orbits, 9 for the Moon. */
    double[] where(int b) {
        if (b == 0) return new double[3];
        if (b < 9) return Astro.helio(b, time);
        double[] e = Astro.helio(3, time), m = Astro.moonAt(time);
        double au = 6378.14 * KM;
        return new double[]{e[0] + m[0] * au, e[1] + m[1] * au, e[2] + m[2] * au};
    }

    /** Glides to one of the named distances. */
    void level(int i) {
        focus = -1;
        goal = SPAN[i];
        tilt = 1.0;
        yaw = 0.4;
        info.show(LEVELS[i], new String[]{
                "Mercury, Venus, Earth and Mars where they are on this date. Tap one to fly to it.",
                "The Sun and all eight planets. Tap any of them.",
                "The nearest and best known stars, at their real distances.",
                "Our galaxy, roughly 100,000 light years across. The Sun is about 26,000 light years from the middle.",
                "The Milky Way's neighbours. Andromeda is about 2.5 million light years away.",
                "Everything we can see, about 93 billion light years across. Each dot stands for a great many galaxies."}[i]);
        invalidate();
    }

    void fly(int b) {
        focus = b;
        goal = RADIUS_KM[b] * KM * (b == 6 ? 3.0 : 1.9);
        faceDaylight(b);
        info.show(NAMES[b], ABOUT[b]);
        invalidate();
    }

    boolean togglePlay() {
        playing = !playing;
        live = false;
        lastStep = 0;
        invalidate();
        return playing;
    }

    /** Back to the clock as it is this moment. */
    void now() {
        live = true;
        playing = false;
        invalidate();
    }

    /** Slider position 0..1000 runs evenly from real time to ten years per second. */
    String speed(int at) {
        double seconds = Math.pow(3652.5 * 86400, at / 1000.0); // sky seconds per real second
        daysPerSecond = seconds / 86400;
        if (seconds < 1.5) return "Real time";
        if (seconds < 59.5) return amount(seconds, "second");
        if (seconds < 3570) return amount(seconds / 60, "minute");
        if (daysPerSecond < 0.97) return amount(seconds / 3600, "hour");
        if (daysPerSecond < 29) return amount(daysPerSecond, "day");
        if (daysPerSecond < 360) return amount(daysPerSecond / 30.44, "month");
        return amount(daysPerSecond / 365.25, "year");
    }

    private static String amount(double n, String unit) {
        long v = Math.max(1, Math.round(n));
        return v + " " + unit + (v == 1 ? "" : "s") + " per second";
    }

    private void mark(String name, String about, double ra, double dec, double ly, double from, double to, int color) {
        Mark m = new Mark();
        m.name = name;
        m.about = about;
        m.at = scaled(fromSky(ra, dec), ly * LY);
        m.from = from * LY;
        m.to = to * LY;
        m.color = color;
        marks.add(m);
    }

    private void buildMarks(Sky sky) {
        Object[][] near = {{"Sirius", 8.6}, {"Procyon", 11.5}, {"Altair", 16.7}, {"Vega", 25.0}, {"Fomalhaut", 25.0}, {"Pollux", 34.0}, {"Arcturus", 37.0},
                {"Capella", 43.0}, {"Aldebaran", 65.0}, {"Regulus", 79.0}, {"Spica", 250.0}, {"Polaris", 430.0}, {"Betelgeuse", 550.0}, {"Antares", 550.0},
                {"Rigel", 860.0}, {"Deneb", 2600.0}};
        for (Object[] n : near)
            for (Sky.Obj o : sky.stars)
                if (o.label.equals(n[0])) {
                    double ly = (Double) n[1];
                    Mark m = new Mark();
                    m.name = o.label;
                    m.about = "About " + Math.round(ly) + " light years away. The light you see left it that long ago.";
                    m.at = scaled(tip(o.eq), ly * LY);
                    m.from = 0.4 * LY;
                    m.to = 6000 * LY;
                    m.color = 0xffdfe8ff;
                    marks.add(m);
                    break;
                }
        mark("Alpha Centauri", "The closest star system, 4.4 light years away.", 219.9, -60.8, 4.37, 0.4, 600, 0xffffe9a8);
        mark("Barnard's Star", "A faint red dwarf 6 light years away.", 269.45, 4.69, 5.96, 0.4, 300, 0xffff9a7a);
        mark("Large Magellanic Cloud", "A small galaxy orbiting ours, about 163,000 light years away.", 80.9, -69.8, 163000, 40000, 2e7, 0xffc9d6ff);
        mark("Small Magellanic Cloud", "Another companion galaxy, about 200,000 light years away.", 13.2, -72.8, 200000, 40000, 2e7, 0xffc9d6ff);
        mark("Andromeda Galaxy", "The nearest large galaxy, about 2.5 million light years away.", 10.68, 41.27, 2.5e6, 2e5, 4e8, 0xffffffff);
        mark("Triangulum Galaxy", "A spiral about 2.7 million light years away.", 23.46, 30.66, 2.7e6, 4e5, 1e8, 0xffc9d6ff);
        mark("Virgo Cluster", "Well over a thousand galaxies, about 54 million light years away.", 187.7, 12.4, 5.4e7, 5e6, 2e9, 0xffffd9a8);
        mark("Coma Cluster", "A rich cluster about 320 million light years away.", 194.9, 27.98, 3.2e8, 4e7, 5e9, 0xffffd9a8);
    }

    private void buildGalaxy() {
        // galactic axes on the sky: toward the center, 90 degrees along, and the north pole
        double[] x = fromSky(266.405, -28.936), y = fromSky(318.004, 48.33), z = fromSky(192.859, 27.128);
        java.util.Random r = new java.util.Random(5);
        double radius = 52000 * LY;
        for (int i = 0; i < galaxyColor.length; i++) {
            double a, d, h;
            boolean core = i < galaxyColor.length / 5;
            if (core) {
                d = Math.abs(r.nextGaussian()) * 0.11;
                a = r.nextDouble() * Math.PI * 2;
                h = r.nextGaussian() * 0.045 * (1 - Math.min(1, d * 2));
            } else {
                d = 0.1 + Math.pow(r.nextDouble(), 0.8) * 0.9;
                // four arms winding outward
                a = (i % 4) * Math.PI / 2 + Math.log(d / 0.1) * 2.5 + r.nextGaussian() * (i % 3 == 0 ? 0.75 : 0.2);
                h = r.nextGaussian() * 0.012;
            }
            double gx = d * Math.cos(a) * radius, gy = d * Math.sin(a) * radius, gz = h * radius;
            for (int j = 0; j < 3; j++) galaxy[i * 3 + j] = (float) (gx * x[j] + gy * y[j] + gz * z[j]);
            galaxyColor[i] = core ? 0xffffe6b0 : r.nextInt(9) == 0 ? 0xffff9ec4 : r.nextInt(3) == 0 ? 0xffffffff : 0xff9fbcff;
        }
        // galaxies far away gather in clumps and strands
        double[] knot = new double[3];
        for (int i = 0; i < web.length / 3; i++) {
            if (i % 18 == 0)
                do for (int j = 0; j < 3; j++) knot[j] = r.nextDouble() * 2 - 1;
                while (knot[0] * knot[0] + knot[1] * knot[1] + knot[2] * knot[2] > 1);
            for (int j = 0; j < 3; j++) web[i * 3 + j] = (float) ((knot[j] + r.nextGaussian() * 0.05) * 4.6e10 * LY);
        }
    }

    private float sx(double x, double y) { return (float) (getWidth() / 2.0 + k * ((x - center[0]) * cy1 - (y - center[1]) * sy1)); }

    private float sy(double x, double y, double z) {
        double along = (x - center[0]) * sy1 + (y - center[1]) * cy1;
        return (float) (getHeight() / 2.0 - k * (along * ct + (z - center[2]) * st));
    }

    private float[] screen(double[] p) { return new float[]{sx(p[0], p[1]), sy(p[0], p[1], p[2])}; }

    /** 1 well inside the range, fading to 0 at a factor of three beyond its ends. */
    private double fade(double from, double to) {
        double in = Math.log(span / from) / Math.log(3) + 1, out = Math.log(to / span) / Math.log(3) + 1;
        return Math.max(0, Math.min(1, Math.min(in, out)));
    }

    /** Moves a step toward where the view is headed; true while still moving. */
    private boolean step() {
        boolean busy = false;
        if (live) time = System.currentTimeMillis() + ahead;
        if (Math.abs(Math.log(goal / span)) > 0.002) {
            span *= Math.pow(goal / span, 0.09);
            busy = true;
        }
        if (playing) {
            long now = android.os.SystemClock.uptimeMillis();
            if (lastStep != 0) time += (long) (86400000L * daysPerSecond * Math.min(100, now - lastStep) / 1000.0);
            lastStep = now;
            busy = true;
        }
        double[] want = new double[3];
        if (focus >= 0) want = where(focus);
        else {
            // far out, swing round to the middle of the galaxy, then back home for the wider universe
            double a = Math.max(0, Math.min(1, Math.log(span / (8000 * LY)) / Math.log(6)));
            if (span > 4e5 * LY) a = Math.max(0, 1 - Math.log(span / (4e5 * LY)) / Math.log(8));
            want = scaled(galacticCenter, a);
        }
        for (int j = 0; j < 3; j++) {
            double gap = want[j] - center[j];
            if (Math.abs(gap) > span * 0.002) {
                center[j] += gap * 0.2;
                busy = true;
            } else center[j] = want[j];
        }
        return busy;
    }

    @Override
    protected void onDraw(Canvas c) {
        boolean busy = step();
        cy1 = Math.cos(yaw);
        sy1 = Math.sin(yaw);
        ct = Math.cos(tilt);
        st = Math.sin(tilt);
        k = Math.min(getWidth(), getHeight()) / 2.0 / span;
        List<RectF> used = new ArrayList<>();
        backdrop(c);
        drawUniverse(c);
        drawGalaxy(c);
        drawSolarSystem(c, used);
        drawMarks(c, used);
        drawScale(c);
        if (busy) postInvalidateOnAnimation();
        else if (live) postInvalidateDelayed(1000 - System.currentTimeMillis() % 1000);
    }

    private void cloud(Canvas c, float x, float y, float radius, int color) {
        if (radius < 1) return;
        paint.setShader(new RadialGradient(x, y, radius, new int[]{color, color & 0x00ffffff}, null, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, radius, paint);
        paint.setShader(null);
    }

    private void drawGalaxy(Canvas c) {
        double a = fade(2500 * LY, 4e6 * LY);
        if (a <= 0) return;
        double[] g = galacticCenter;
        cloud(c, sx(g[0], g[1]), sy(g[0], g[1], g[2]), (float) (k * 16000 * LY), (int) (a * 110) << 24 | 0xffe0a0);
        paint.setStrokeWidth(1.6f * dp);
        for (int i = 0; i < galaxyColor.length; i++) {
            double x = g[0] + galaxy[i * 3], y = g[1] + galaxy[i * 3 + 1], z = g[2] + galaxy[i * 3 + 2];
            paint.setColor(galaxyColor[i]);
            paint.setAlpha((int) (a * 190));
            c.drawPoint(sx(x, y), sy(x, y, z), paint);
        }
        paint.setAlpha(255);
    }

    private void drawUniverse(Canvas c) {
        double a = fade(6e7 * LY, MAX);
        if (a <= 0) return;
        paint.setStrokeWidth(2 * dp);
        paint.setColor(0xffb7a8ff);
        paint.setAlpha((int) (a * 170));
        for (int i = 0; i < web.length; i += 3) c.drawPoint(sx(web[i], web[i + 1]), sy(web[i], web[i + 1], web[i + 2]), paint);
        float edge = (float) (k * 4.65e10 * LY);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp);
        paint.setColor(0xff8c7bd8);
        paint.setAlpha((int) (a * 200));
        c.drawCircle(sx(0, 0), sy(0, 0, 0), edge, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
    }

    private void label(Canvas c, List<RectF> used, String s, float x, float y, int color, double alpha) {
        text.setTextSize(13 * dp);
        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(color);
        text.setAlpha((int) (alpha * 255));
        float w = text.measureText(s);
        x = Math.max(2 * dp, Math.min(getWidth() - w - 2 * dp, x));
        RectF r = new RectF(x, y - 13 * dp, x + w, y + 3 * dp);
        for (RectF u : used) if (RectF.intersects(u, r)) return;
        used.add(r);
        c.drawText(s, x, y, text);
    }

    private boolean onScreen(float x, float y, float pad) { return x > -pad && y > -pad && x < getWidth() + pad && y < getHeight() + pad; }

    private void drawSolarSystem(Canvas c, List<RectF> used) {
        double a = fade(MIN, 900);
        float sunX = sx(0, 0), sunY = sy(0, 0, 0);
        if (a <= 0) {
            paint.setColor(COLOR[0]);
            if (span < 3000 * LY) {
                c.drawCircle(sunX, sunY, 3 * dp, paint);
                label(c, used, "Sun", sunX + 6 * dp, sunY + 4 * dp, COLOR[0], 1);
            } else if (span < 3e5 * LY) {
                c.drawCircle(sunX, sunY, 4 * dp, paint);
                label(c, used, "You are here", sunX + 8 * dp, sunY + 4 * dp, COLOR[0], 1);
            } else label(c, used, "Milky Way (you are here)", sunX + 8 * dp, sunY + 4 * dp, COLOR[0], 1);
            return;
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp);
        for (int b = 1; b <= 8; b++) {
            double[] o = orbits[b];
            if (focus >= 0 && span < 0.02) break;
            paint.setColor(COLOR[b]);
            paint.setAlpha((int) (a * 90));
            android.graphics.Path path = new android.graphics.Path();
            for (int i = 0; i <= 180; i++) {
                float x = sx(o[i * 3], o[i * 3 + 1]), y = sy(o[i * 3], o[i * 3 + 1], o[i * 3 + 2]);
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            c.drawPath(path, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
        belts(c, a);
        // farthest first, so nearer worlds pass in front
        List<Integer> order = new ArrayList<>();
        final double[] depth = new double[10];
        for (int b = 0; b <= 9; b++) {
            if (b == 9 && span > 0.03) continue;
            double[] p = where(b);
            depth[b] = (p[2] - center[2]) * ct - ((p[0] - center[0]) * sy1 + (p[1] - center[1]) * cy1) * st;
            order.add(b);
        }
        java.util.Collections.sort(order, new java.util.Comparator<Integer>() {
            public int compare(Integer x, Integer y) { return Double.compare(depth[x], depth[y]); }
        });
        for (int b : order) {
            double[] at = where(b);
            float[] p = screen(at);
            float real = (float) Math.min(1e5, k * RADIUS_KM[b] * KM);
            float dot = (b == 0 ? 10 : b == 5 ? 8 : b == 6 ? 7 : b == 9 ? 3 : 5) * dp;
            float size = Math.max(real, dot);
            if (!onScreen(p[0], p[1], size * 3)) continue;
            // from far off, the inner planets would only be specks on top of the Sun
            float[] mid = screen(where(0));
            if (b > 0 && b < 9 && span > 3 && Math.hypot(p[0] - mid[0], p[1] - mid[1]) < 13 * dp) continue;
            if (b == 0) cloud(c, p[0], p[1], size * 3, 0x99ffbb44);
            float half = (float) (size * Globe.extent(b));
            image.setAlpha(b == 0 || real > 9 * dp ? 255 : (int) (a * 255));
            c.drawBitmap(picture(b, size, at), null, new RectF(p[0] - half, p[1] - half, p[0] + half, p[1] + half), image);
        }
        image.setAlpha(255);
        // names go on after all the discs, and the one being visited first
        for (int b : new int[]{focus < 0 ? 0 : focus, 0, 3, 5, 6, 4, 2, 1, 7, 8, 9}) {
            if (b == 9 && span > 0.03) continue;
            float[] p = screen(where(b));
            float size = (float) Math.max(Math.min(1e5, k * RADIUS_KM[b] * KM), 4 * dp);
            if (!onScreen(p[0], p[1], 0)) continue;
            // skip inner planets that would pile onto the Sun
            if (b > 0 && b < 9 && Math.hypot(p[0] - sunX, p[1] - sunY) < 14 * dp) continue;
            label(c, used, NAMES[b], p[0] + Math.min(size, getWidth() / 4f) * 0.8f + 4 * dp, p[1] - Math.min(size, getHeight() / 4f) * 0.8f, COLOR[b], a);
        }
    }

    /** A picture of the body at this size on screen, redrawn only when what it shows has changed. */
    private Bitmap picture(int b, float radius, double[] at) {
        boolean busy = touching || playing || Math.abs(Math.log(goal / span)) > 0.05;
        int want = (int) (2 * Globe.extent(b) * radius);
        int size = Math.max(32, Math.min(busy ? 260 : 620, (want + 15) / 16 * 16));
        // far too fast to follow, so stop the spin instead of flickering
        if (!playing || daysPerSecond <= 1.5) turned[b] = Globe.spin(b, time);
        double[] from = b == 9 ? where(3) : at;
        double n = Math.sqrt(from[0] * from[0] + from[1] * from[1] + from[2] * from[2]);
        double[] sun = b == 0 ? new double[]{1, 0, 0} : new double[]{-from[0] / n, -from[1] / n, -from[2] / n};
        // a planet only a few pixels wide is lit mostly from the front, or its night side would hide it
        if (b != 0 && radius < 10 * dp) {
            double[] mixed = {sun[0] * 0.5 - sy1 * st, sun[1] * 0.5 - cy1 * st, ct};
            double m = Math.sqrt(mixed[0] * mixed[0] + mixed[1] * mixed[1] + mixed[2] * mixed[2]);
            sun = new double[]{mixed[0] / m, mixed[1] / m, mixed[2] / m};
        }
        String key = size + " " + (radius < 10 * dp) + " " + Math.round(yaw * 100) + " " + Math.round(tilt * 100) + " " + (size < 80 ? 0 : Math.round(turned[b])) + " " + Math.round(Math.atan2(sun[1], sun[0]) * 40);
        if (!key.equals(pictureKey[b])) {
            pictures[b] = globes.draw(b, size, turned[b], sun, new double[]{cy1, -sy1, 0}, new double[]{sy1 * ct, cy1 * ct, st}, new double[]{-sy1 * st, -cy1 * st, ct});
            pictureKey[b] = key;
        }
        return pictures[b];
    }

    /** Swings the camera so the body shows mostly its day side. */
    private void faceDaylight(int b) {
        if (b == 0) return;
        double[] from = where(b == 9 ? 3 : b);
        double toSun = Math.atan2(-from[1], -from[0]) + 0.6;
        yaw = Math.atan2(-Math.cos(toSun), -Math.sin(toSun));
        tilt = b == 6 ? 1.22 : 1.4;
    }

    /** The real bright stars, behind everything nearer than them. */
    private void backdrop(Canvas c) {
        double a = fade(MIN, 3000);
        if (a <= 0) return;
        float far = (float) Math.hypot(getWidth(), getHeight()) * 0.62f;
        for (int i = 0; i < starCount; i++) {
            double x = starAt[i * 3], y = starAt[i * 3 + 1], z = starAt[i * 3 + 2];
            if (-x * sy1 * st - y * cy1 * st + z * ct > 0) continue; // behind the viewer
            float px = getWidth() / 2f + far * (float) (x * cy1 - y * sy1), py = getHeight() / 2f - far * (float) (x * sy1 * ct + y * cy1 * ct + z * st);
            if (!onScreen(px, py, 0)) continue;
            paint.setColor(starColor[i]);
            paint.setAlpha((int) (a * starBright[i]));
            c.drawCircle(px, py, starSize[i] * dp, paint);
        }
        paint.setAlpha(255);
    }

    /** Rocks between Mars and Jupiter, and icy bodies beyond Neptune, each going round at its own pace. */
    private void belts(Canvas c, double alpha) {
        if (alpha <= 0 || span < 0.6 || span > 300) return;
        double years = time / 86400000.0 / 365.25;
        paint.setStrokeWidth(dp);
        java.util.Random r = new java.util.Random(11);
        for (int i = 0; i < 1500; i++) {
            boolean icy = i >= 900;
            if (!icy && span > 12) i = 899; // at this distance the inner belt is only a smudge on the Sun
            if (!icy && span > 12) continue;
            double d = icy ? 33 + r.nextDouble() * 15 : 2.15 + r.nextDouble() * 1.1;
            double at = r.nextDouble() * Math.PI * 2 + Math.PI * 2 * (years / (d * Math.sqrt(d)) % 1);
            double x = d * Math.cos(at), y = d * Math.sin(at), z = r.nextGaussian() * d * 0.03;
            paint.setColor(icy ? 0xff8fa8c8 : 0xffa8998a);
            paint.setAlpha((int) (alpha * (icy ? 70 : 120)));
            c.drawPoint(sx(x, y), sy(x, y, z), paint);
        }
        paint.setAlpha(255);
    }

    private void drawMarks(Canvas c, List<RectF> used) {
        for (Mark m : marks) {
            double a = fade(m.from, m.to);
            if (a <= 0) continue;
            float[] p = screen(m.at);
            if (!onScreen(p[0], p[1], 0)) continue;
            if (m.from > 1000 * LY) cloud(c, p[0], p[1], 11 * dp, (int) (a * 220) << 24 | (m.color & 0xffffff));
            paint.setColor(m.color);
            paint.setAlpha((int) (a * 255));
            c.drawCircle(p[0], p[1], 2.5f * dp, paint);
            paint.setAlpha(255);
            label(c, used, m.name, p[0] + 7 * dp, p[1] + 4 * dp, m.color, a);
        }
    }

    static String distance(double au) {
        if (au < 0.01) return group(au / KM) + " km";
        if (au < 0.2 * LY) return group(au * 92.956) + " million miles";
        double ly = au / LY;
        if (ly < 10) return String.format(java.util.Locale.US, "%.1f light years", ly);
        if (ly < 1e6) return group(ly) + " light years";
        if (ly < 1e9) return String.format(java.util.Locale.US, "%.1f million light years", ly / 1e6);
        return String.format(java.util.Locale.US, "%.1f billion light years", ly / 1e9);
    }

    private static String group(double v) {
        double unit = Math.pow(10, Math.max(0, Math.floor(Math.log10(Math.max(1, v))) - 1));
        return String.format(java.util.Locale.US, "%,d", Math.round(v / unit) * (long) unit);
    }

    private void drawScale(Canvas c) {
        text.setTextSize(12 * dp);
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(0xffaab4d0);
        String s = distance(span * 2 * getWidth() / Math.min(getWidth(), getHeight())) + " across";
        c.drawText(s, getWidth() / 2f, getHeight() - 8 * dp, text);
        // seconds only when they can be read
        String form = live || daysPerSecond * 86400 < 90 ? "EEE, MMM d, yyyy  h:mm:ss a" : "EEE, MMM d, yyyy  h:mm a";
        text.setTextSize(17 * dp);
        text.setColor(0xffffd75e);
        c.drawText(new java.text.SimpleDateFormat(form, java.util.Locale.US).format(new java.util.Date(time)), getWidth() / 2f, getHeight() - 28 * dp, text);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        pinch.onTouchEvent(e);
        float x = e.getX(), y = e.getY();
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) touching = true;
        if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            touching = false;
            invalidate(); // redraw sharp
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = x;
                downY = lastY = y;
                moved = false;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_POINTER_UP:
                moved = true;
                lastX = -1;
                break;
            case MotionEvent.ACTION_MOVE:
                if (e.getPointerCount() > 1) break;
                if (Math.hypot(x - downX, y - downY) > 10 * dp) moved = true;
                if (moved && lastX >= 0) {
                    yaw += (x - lastX) / (140 * dp);
                    tilt = Math.max(0, Math.min(1.5, tilt - (y - lastY) / (160 * dp)));
                    invalidate();
                }
                lastX = x;
                lastY = y;
                break;
            case MotionEvent.ACTION_UP:
                if (!moved) tap(x, y);
                break;
        }
        return true;
    }

    private void tap(float x, float y) {
        double near = 30 * dp;
        int body = -1;
        if (span < 900)
            for (int b = 0; b <= 9; b++) {
                if (b == 9 && span > 0.03) continue;
                float[] p = screen(where(b));
                double d = Math.hypot(p[0] - x, p[1] - y) - Math.min(1e5, k * RADIUS_KM[b] * KM);
                if (d < near) {
                    near = d;
                    body = b;
                }
            }
        if (body >= 0) {
            fly(body);
            return;
        }
        Mark best = null;
        for (Mark m : marks) {
            if (fade(m.from, m.to) <= 0) continue;
            float[] p = screen(m.at);
            double d = Math.hypot(p[0] - x, p[1] - y);
            if (d < near) {
                near = d;
                best = m;
            }
        }
        if (best != null) info.show(best.name, best.about);
    }
}
