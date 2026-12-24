package com.kran.twopctstar;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Draws the whole sphere around you, using a stereographic view along the phone's back camera. */
public class SkyView extends View {
    public interface Listener {
        void onTap(Sky.Obj o);
        void onManual();
    }

    private final Sky sky;
    private final Store store;
    private final float dp;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG), flat = new Paint(), cloud = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Bitmap glow;
    private final ScaleGestureDetector pinch;
    Listener listener;

    // view basis in true East, North, Up
    private final double[] right = {1, 0, 0}, up = {0, 0, 1}, fwd = {0, 1, 0};
    private double az = 180, alt = 35;
    boolean motion = true;
    double fov = 75;
    long timeOffset;
    Sky.Obj selected, target;
    private Set<String> favs;
    private Theme theme;
    private float maxMag = 6.5f;
    private android.graphics.PorterDuffColorFilter milkyTint;
    private final java.util.Random random = new java.util.Random();
    private long meteorStart, meteorNext;
    private final float[] meteor = new float[4];

    private double f, cx, cy;
    private double[] m; // J2000 to horizon
    private long frameTime;
    private final List<Sky.Obj> hitObj = new ArrayList<>();
    private final List<float[]> hitPos = new ArrayList<>();
    private final List<RectF> labels = new ArrayList<>();
    private final double[][] bodies = new double[9][];
    private long bodiesAt;
    private View[] covers = {};
    private int covered;
    private float downX, downY, lastX, lastY;
    private boolean moved;
    private boolean leftMotion; // this touch is what switched motion off

    public SkyView(Context c, Sky sky, Store store) {
        super(c);
        this.sky = sky;
        this.store = store;
        dp = getResources().getDisplayMetrics().density;
        favs = store.favorites();
        glow = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
        Paint g = new Paint();
        g.setShader(new RadialGradient(64, 64, 64, new int[]{0xffffffff, 0x55ffffff, 0x00ffffff}, new float[]{0f, 0.4f, 1f}, Shader.TileMode.CLAMP));
        new Canvas(glow).drawRect(0, 0, 128, 128, g);
        text.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                fov = Math.max(20, Math.min(120, fov / d.getScaleFactor()));
                return true;
            }
        });
        pinch.setQuickScaleEnabled(false); // its tap-then-drag zoom looks like a drag to look around
        refresh();
        setManual(az, alt);
    }

    /** Controls that float over the sky; names are not drawn underneath them. */
    void setCovers(View[] v) { covers = v; }

    private void reserveCovers() {
        int[] mine = new int[2], theirs = new int[2];
        getLocationInWindow(mine);
        for (View v : covers) {
            if (!v.isShown() || v.getWidth() == 0) continue;
            v.getLocationInWindow(theirs);
            float x = theirs[0] - mine[0], y = theirs[1] - mine[1];
            labels.add(new RectF(x, y, x + v.getWidth(), y + v.getHeight()));
        }
        covered = labels.size();
    }

    long now() { return System.currentTimeMillis() + timeOffset; }

    void refresh() {
        favs = store.favorites();
        bodiesAt = 0;
        theme = Theme.of(store);
        maxMag = new float[]{6.5f, 4.8f, 3.5f}[store.p.getInt("skyQuality", 0)];
        milkyTint = new android.graphics.PorterDuffColorFilter(theme.milky, android.graphics.PorterDuff.Mode.SRC_IN);
        invalidate();
    }

    void setManual(double a, double h) {
        az = (a + 360) % 360;
        alt = Math.max(-89, Math.min(89, h));
        double sa = Math.sin(az * Astro.D2R), ca = Math.cos(az * Astro.D2R), sh = Math.sin(alt * Astro.D2R), ch = Math.cos(alt * Astro.D2R);
        set(fwd, ch * sa, ch * ca, sh);
        set(right, ca, -sa, 0);
        set(up, -sh * sa, -sh * ca, ch);
    }

    private static void set(double[] v, double x, double y, double z) { v[0] = x; v[1] = y; v[2] = z; }

    /** r is the sensor's device to magnetic world matrix; dec is the compass correction in degrees. */
    void setRotation(float[] r, double dec) {
        if (!motion) return;
        double c = Math.cos(dec * Astro.D2R), s = Math.sin(dec * Astro.D2R), k = 0.25;
        double[][] basis = {right, up, fwd};
        for (int i = 0; i < 3; i++) {
            double sign = i == 2 ? -1 : 1, e = sign * r[i], n = sign * r[3 + i], u = sign * r[6 + i];
            double te = e * c + n * s, tn = -e * s + n * c;
            double[] v = basis[i];
            v[0] += k * (te - v[0]);
            v[1] += k * (tn - v[1]);
            v[2] += k * (u - v[2]);
        }
        unit(fwd);
        double d = right[0] * fwd[0] + right[1] * fwd[1] + right[2] * fwd[2];
        for (int i = 0; i < 3; i++) right[i] -= d * fwd[i];
        unit(right);
        set(up, right[1] * fwd[2] - right[2] * fwd[1], right[2] * fwd[0] - right[0] * fwd[2], right[0] * fwd[1] - right[1] * fwd[0]);
        az = Astro.azimuth(fwd);
        alt = Astro.altitude(fwd);
    }

    private static void unit(double[] v) {
        double n = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (n > 1e-9) for (int i = 0; i < 3; i++) v[i] /= n;
    }

    /** Projects an East, North, Up vector; false when it is far behind the view. */
    private boolean project(double[] v, float[] out) {
        double z = v[0] * fwd[0] + v[1] * fwd[1] + v[2] * fwd[2];
        if (z < -0.35) return false;
        double k = 2 * f / (1 + z);
        out[0] = (float) (cx + k * (v[0] * right[0] + v[1] * right[1] + v[2] * right[2]));
        out[1] = (float) (cy - k * (v[0] * up[0] + v[1] * up[1] + v[2] * up[2]));
        return true;
    }

    private boolean onScreen(float[] p, float pad) { return p[0] > -pad && p[1] > -pad && p[0] < getWidth() + pad && p[1] < getHeight() + pad; }

    private double[] enuOf(Sky.Obj o) { return o.body >= 0 ? bodies[o.body] : Astro.mul(m, o.eq); }

    private void updateSky() {
        frameTime = now();
        double lat = store.lat(), lon = store.lon();
        m = Astro.j2000ToHorizon(frameTime, lat, lon);
        if (Math.abs(frameTime - bodiesAt) > 1000) {
            double[] h = Astro.horizon(frameTime, lat, lon);
            for (int i = 0; i < 9; i++) bodies[i] = Astro.mul(h, Astro.body(i, frameTime, lat, lon));
            bodiesAt = frameTime;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        cx = getWidth() / 2.0;
        cy = getHeight() / 2.0;
        f = getHeight() / 2.0 / (2 * Math.tan(fov * Astro.D2R / 4));
        updateSky();
        hitObj.clear();
        hitPos.clear();
        labels.clear();
        reserveCovers();
        double sunAlt = Astro.altitude(bodies[0]);
        double day = Math.max(0, Math.min(1, (sunAlt + 12) / 18));
        canvas.drawColor(Color.rgb((int) (Color.red(theme.sky) + 25 * day), (int) (Color.green(theme.sky) + 50 * day), (int) (Color.blue(theme.sky) + 80 * day)));
        if (store.on("milky") && maxMag > 4) drawMilkyWay(canvas);
        if (store.on("ground")) drawGround(canvas);
        drawHorizon(canvas);
        String con = chosen();
        if (con != null) drawFigure(canvas, con);
        if (store.on("lines") || con != null) drawLines(canvas);
        drawBodies(canvas);
        drawStars(canvas);
        if (con != null) drawShine(canvas, con);
        if (store.on("deep")) drawDeep(canvas);
        if (store.on("names")) drawConNames(canvas);
        drawShowers(canvas);
        if (store.on("meteors")) drawMeteor(canvas);
        drawMarkers(canvas);
        postInvalidateOnAnimation();
    }

    private void drawMilkyWay(Canvas c) {
        float[] p = new float[2];
        RectF r = new RectF();
        cloud.setColorFilter(milkyTint);
        for (double[] w : sky.milky) {
            if (!project(Astro.mul(m, w), p)) continue;
            float size = (float) (w[3] * Astro.D2R * f * 1.8);
            if (!onScreen(p, size)) continue;
            cloud.setAlpha((int) (26 * w[4]));
            r.set(p[0] - size, p[1] - size, p[0] + size, p[1] + size);
            c.drawBitmap(glow, null, r, cloud);
        }
    }

    private static double[] dir(double az, double alt) {
        double h = Math.cos(alt * Astro.D2R);
        return new double[]{h * Math.sin(az * Astro.D2R), h * Math.cos(az * Astro.D2R), Math.sin(alt * Astro.D2R)};
    }

    private void drawGround(Canvas c) {
        flat.setColor(theme.ground);
        flat.setStyle(Paint.Style.FILL);
        Path path = new Path();
        float[][] p = new float[4][2];
        double[] alts = {0, -10, -22, -36, -52, -70, -90};
        for (int j = 0; j < alts.length - 1; j++)
            for (int a = 0; a < 360; a += 10) {
                if (!project(dir(a, alts[j]), p[0]) || !project(dir(a + 10, alts[j]), p[1])
                        || !project(dir(a + 10, alts[j + 1]), p[2]) || !project(dir(a, alts[j + 1]), p[3])) continue;
                path.moveTo(p[0][0], p[0][1]);
                for (int k = 1; k < 4; k++) path.lineTo(p[k][0], p[k][1]);
                path.close();
            }
        c.drawPath(path, flat);
    }

    private void drawHorizon(Canvas c) {
        paint.setColor(theme.horizon);
        paint.setStrokeWidth(1.5f * dp);
        float[] a = new float[2], b = new float[2];
        for (int i = 0; i < 360; i += 4)
            if (project(dir(i, 0), a) && project(dir(i + 4, 0), b)) c.drawLine(a[0], a[1], b[0], b[1], paint);
        String[] n = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        text.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < 8; i++)
            if (project(dir(i * 45, 0), a)) {
                text.setTextSize((i % 2 == 0 ? 20 : 13) * dp);
                text.setColor(i == 0 ? 0xffff8a70 : theme.compass);
                {
                    RectF at = new RectF(a[0] - 14 * dp, a[1] - 30 * dp, a[0] + 14 * dp, a[1]);
                    boolean hidden = false;
                    for (int k = 0; k < covered; k++) hidden |= RectF.intersects(labels.get(k), at);
                    if (!hidden) c.drawText(n[i], a[0], a[1] - 8 * dp, text);
                }
            }
    }

    /** Short name of the selected constellation, or null. */
    private String chosen() {
        if (selected == null || selected.type != Sky.CONSTELLATION) return null;
        return selected.key.substring(2).replace("2", "");
    }

    private ConArt art;
    private final Paint paintArt = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final float[] mesh = new float[(ConArt.N + 1) * (ConArt.N + 1) * 2];
    private String fading;
    private long fadeFrom;

    ConArt art() {
        if (art == null) art = new ConArt(getContext());
        return art;
    }

    /** The painted figure, laid on the sky so its stars fall where the real ones are. */
    private void drawFigure(Canvas c, String id) {
        ConArt.Figure figure = art().figure(id);
        if (figure == null) return;
        if (!id.equals(fading)) {
            fading = id;
            fadeFrom = android.os.SystemClock.uptimeMillis();
        }
        paintArt.setAlpha((int) (170 * Math.min(1, (android.os.SystemClock.uptimeMillis() - fadeFrom) / 700.0)));
        int side = ConArt.N + 1;
        boolean[] ok = new boolean[side * side];
        float[] p = new float[2];
        for (int i = 0; i < ok.length; i++) {
            ok[i] = project(Astro.mul(m, figure.at[i]), p);
            mesh[i * 2] = p[0];
            mesh[i * 2 + 1] = p[1];
        }
        boolean whole = true;
        for (boolean b : ok) whole &= b;
        if (whole) c.drawBitmapMesh(figure.picture, ConArt.N, ConArt.N, mesh, 0, null, 0, paintArt);
    }

    /** Glow and rays on the chosen constellation's brighter stars, in their true colours. */
    private void drawShine(Canvas c, String id) {
        float[] p = new float[2];
        RectF r = new RectF();
        Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (Sky.Obj o : sky.stars) {
            if (!id.equals(o.con) || o.mag > 4.6 || !project(Astro.mul(m, o.eq), p)) continue;
            float size = (float) Math.max(5, 19 - o.mag * 3.2) * dp;
            if (!onScreen(p, size * 2)) continue;
            int color = starColor(o.bv);
            halo.setShader(new android.graphics.RadialGradient(p[0], p[1], size,
                    new int[]{0xf0ffffff, (color & 0x00ffffff) | 0x80000000, color & 0x00ffffff}, new float[]{0.08f, 0.3f, 1}, android.graphics.Shader.TileMode.CLAMP));
            c.drawCircle(p[0], p[1], size, halo);
            halo.setShader(null);
            if (o.mag > 3.2) continue;
            float ray = size * 1.8f;
            for (int i = 0; i < 2; i++) {
                float x = i == 0 ? ray : 0, y = i == 0 ? 0 : ray;
                halo.setShader(new android.graphics.LinearGradient(p[0] - x, p[1] - y, p[0] + x, p[1] + y,
                        new int[]{color & 0x00ffffff, 0xddffffff, color & 0x00ffffff}, null, android.graphics.Shader.TileMode.CLAMP));
                halo.setStrokeWidth(1.2f * dp);
                c.drawLine(p[0] - x, p[1] - y, p[0] + x, p[1] + y, halo);
                halo.setShader(null);
            }
        }
    }

    private void drawLines(Canvas c) {
        paint.setStrokeWidth(1.1f * dp);
        float[] a = new float[2], b = new float[2];
        for (int i = 0; i < sky.lines.size(); i++) {
            String id = "c:" + sky.lineCon.get(i);
            boolean hot = (selected != null && selected.key.startsWith(id)) || favs.contains(id);
            paint.setColor(hot ? theme.accent : theme.line);
            if (!hot && !store.on("lines")) continue;
            boolean prev = false;
            for (double[] v : sky.lines.get(i)) {
                boolean ok = project(Astro.mul(m, v), b);
                if (ok && prev) c.drawLine(a[0], a[1], b[0], b[1], paint);
                a[0] = b[0];
                a[1] = b[1];
                prev = ok;
            }
        }
    }

    private static int starColor(double bv) {
        if (bv < 0) return 0xffaec6ff;
        if (bv < 0.3) return 0xffd5e0ff;
        if (bv < 0.6) return 0xfffaf7ff;
        if (bv < 0.9) return 0xfffff1c9;
        if (bv < 1.3) return 0xffffd59a;
        return 0xffffb27a;
    }

    private void hit(Sky.Obj o, float[] p) {
        hitObj.add(o);
        hitPos.add(new float[]{p[0], p[1]});
    }

    /** Draws a name if it does not collide with one already drawn. */
    private void label(Canvas c, String s, float x, float y, float size, int color, boolean force) {
        text.setTextSize(size * dp);
        text.setColor(color);
        text.setTextAlign(Paint.Align.LEFT);
        RectF r = new RectF(x, y - size * dp, x + text.measureText(s), y + 3 * dp);
        for (int i = 0; i < (force ? covered : labels.size()); i++) if (RectF.intersects(labels.get(i), r)) return;
        labels.add(r);
        c.drawText(s, x, y, text);
    }

    private void drawStars(Canvas c) {
        float[] p = new float[2];
        RectF r = new RectF();
        double named = fov < 40 ? 6 : fov < 60 ? 3.5 : fov < 90 ? 2.4 : 1.6;
        float zoom = (float) Math.sqrt(75 / fov);
        for (Sky.Obj o : sky.stars) {
            if (o.mag > maxMag || !project(Astro.mul(m, o.eq), p) || !onScreen(p, 20)) continue;
            float size = (float) Math.max(0.55, (6.3 - o.mag) * 0.52) * dp * zoom * 0.85f;
            int color = starColor(o.bv);
            if (o.mag < 2.2) {
                float tw = (float) (1 + 0.12 * Math.sin(System.currentTimeMillis() / 260.0 + o.mag * 40));
                cloud.setColorFilter(new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN));
                cloud.setAlpha(150);
                float g = size * 4 * tw;
                r.set(p[0] - g, p[1] - g, p[0] + g, p[1] + g);
                c.drawBitmap(glow, null, r, cloud);
            }
            paint.setColor(color);
            paint.setAlpha(o.mag > 4.5 ? 170 : 255);
            c.drawCircle(p[0], p[1], size, paint);
            paint.setAlpha(255);
            hit(o, p);
        }
        if (!store.on("names")) return;
        // the list is in catalog order, so label bright stars first
        for (double limit = 1; limit < 7; limit += 1) {
            for (int i = 0; i < hitObj.size(); i++) {
                Sky.Obj o = hitObj.get(i);
                if (o.type != Sky.STAR || o.label.isEmpty() || o.mag >= Math.min(limit, named) || o.mag < limit - 1 && limit > 1) continue;
                float[] q = hitPos.get(i);
                label(c, o.label, q[0] + 7 * dp, q[1] + 4 * dp, 13, theme.starName, false);
            }
        }
    }

    private void drawBodies(Canvas c) {
        float[] p = new float[2];
        int[] colors = {0xffffe27a, 0xffe9e9e2, 0xffc9b8a8, 0xfffff3c4, 0xffff7a52, 0xffffd9a8, 0xfff0d27a, 0xff9ff0ee, 0xff6f8cff};
        float[] radius = {13, 13, 4, 6, 5, 7, 6, 4.5f, 4.5f};
        for (int i = 0; i < 9; i++) {
            if (!project(bodies[i], p) || !onScreen(p, 30)) continue;
            Sky.Obj o = sky.planets.get(i);
            float size = radius[i] * dp;
            RectF r = new RectF(p[0] - size * 3, p[1] - size * 3, p[0] + size * 3, p[1] + size * 3);
            cloud.setColorFilter(new android.graphics.PorterDuffColorFilter(colors[i], android.graphics.PorterDuff.Mode.SRC_IN));
            cloud.setAlpha(i == 0 ? 220 : 120);
            c.drawBitmap(glow, null, r, cloud);
            if (i == 1) drawMoon(c, p, size);
            else {
                paint.setColor(colors[i]);
                c.drawCircle(p[0], p[1], size, paint);
                if (i == 6) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(1.5f * dp);
                    c.drawOval(p[0] - size * 2, p[1] - size * 0.6f, p[0] + size * 2, p[1] + size * 0.6f, paint);
                    paint.setStyle(Paint.Style.FILL);
                }
            }
            hit(o, p);
            label(c, o.name, p[0] + size + 5 * dp, p[1] + 5 * dp, 15, colors[i], true);
        }
    }

    /** Phase drawn with the lit side facing the Sun. */
    private void drawMoon(Canvas c, float[] p, float size) {
        double lit = Astro.moonLit(frameTime);
        double[] mo = bodies[1], su = bodies[0];
        double[] toward = {mo[0] + 0.05 * su[0], mo[1] + 0.05 * su[1], mo[2] + 0.05 * su[2]};
        unit(toward);
        float[] q = new float[2];
        float angle = 0;
        if (project(toward, q)) angle = (float) (Math.atan2(q[1] - p[1], q[0] - p[0]) * Astro.R2D);
        c.save();
        c.rotate(angle, p[0], p[1]);
        paint.setColor(0xff3a3d48);
        c.drawCircle(p[0], p[1], size, paint);
        Path path = new Path();
        RectF disc = new RectF(p[0] - size, p[1] - size, p[0] + size, p[1] + size);
        path.arcTo(disc, -90, 180, true);
        float w = (float) (size * Math.abs(1 - 2 * lit));
        RectF term = new RectF(p[0] - w, p[1] - size, p[0] + w, p[1] + size);
        path.arcTo(term, 90, lit > 0.5 ? 180 : -180, false);
        path.close();
        paint.setColor(0xfff1efe2);
        c.drawPath(path, paint);
        c.restore();
    }

    private void drawDeep(Canvas c) {
        float[] p = new float[2];
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp);
        paint.setColor(0xaac08bff);
        for (Sky.Obj o : sky.deep) {
            if (!project(Astro.mul(m, o.eq), p) || !onScreen(p, 10)) continue;
            boolean show = o.mag < 6 || fov < 55;
            if (!show) continue;
            c.drawCircle(p[0], p[1], 5 * dp, paint);
            hit(o, p);
            if (store.on("names") && (fov < 55 || o.mag < 4.5)) {
                label(c, o.label, p[0] + 8 * dp, p[1] + 4 * dp, 11, 0xffc9a8ff, false);
            }
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawConNames(Canvas c) {
        float[] p = new float[2];
        text.setLetterSpacing(0.15f);
        for (Sky.Obj o : sky.cons) {
            if (!project(Astro.mul(m, o.eq), p) || !onScreen(p, 0)) continue;
            if (favs.contains(o.key)) { hit(o, p); continue; }
            String s = o.name.toUpperCase(java.util.Locale.ROOT);
            text.setTextSize(12 * dp);
            float half = text.measureText(s) / 2;
            label(c, s, p[0] - half, p[1], 12, theme.conName, false);
            hit(o, p);
        }
        text.setLetterSpacing(0);
    }

    private void drawShowers(Canvas c) {
        float[] p = new float[2];
        for (Sky.Obj o : sky.showers) {
            if (!o.inSeason(frameTime) || !project(Astro.mul(m, o.eq), p) || !onScreen(p, 0)) continue;
            paint.setColor(theme.accent);
            paint.setStrokeWidth(1.2f * dp);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                float x = (float) Math.cos(a) * dp, y = (float) Math.sin(a) * dp;
                c.drawLine(p[0] + 5 * x, p[1] + 5 * y, p[0] + 12 * x, p[1] + 12 * y, paint);
            }
            label(c, o.name, p[0] + 14 * dp, p[1] + 14 * dp, 12, theme.accent, false);
            hit(o, p);
        }
    }

    /** A shooting star now and then; during a shower it flies out of the radiant. */
    private void drawMeteor(Canvas c) {
        long t = android.os.SystemClock.uptimeMillis();
        if (t > meteorNext) {
            meteorStart = t;
            float x = random.nextFloat() * getWidth(), y = random.nextFloat() * getHeight() * 0.6f;
            double a = random.nextDouble() * Math.PI * 2;
            boolean shower = false;
            float[] p = new float[2];
            for (Sky.Obj o : sky.showers)
                if (o.inSeason(frameTime) && project(Astro.mul(m, o.eq), p) && onScreen(p, 0)) {
                    x = p[0];
                    y = p[1];
                    shower = true;
                }
            meteor[0] = x;
            meteor[1] = y;
            meteor[2] = (float) Math.cos(a) * 260 * dp;
            meteor[3] = (float) Math.sin(a) * 260 * dp;
            meteorNext = t + (shower ? 2500 : 9000) + random.nextInt(shower ? 2500 : 12000);
        }
        float k = (t - meteorStart) / 700f;
        if (k >= 1) return;
        float tail = Math.max(0, k - 0.25f);
        for (int i = 0; i < 6; i++) {
            float a = tail + (k - tail) * i / 6, b = tail + (k - tail) * (i + 1) / 6;
            paint.setColor(Color.argb((int) ((i + 1) * 36 * (1 - k)), 255, 255, 255));
            paint.setStrokeWidth((0.5f + i * 0.35f) * dp);
            c.drawLine(meteor[0] + meteor[2] * a, meteor[1] + meteor[3] * a, meteor[0] + meteor[2] * b, meteor[1] + meteor[3] * b, paint);
        }
    }

    private void drawMarkers(Canvas c) {
        float[] p = new float[2];
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.6f * dp);
        for (String key : favs) {
            Sky.Obj o = sky.byKey.get(key);
            if (o == null || !project(enuOf(o), p) || !onScreen(p, 0)) continue;
            paint.setColor(theme.accent);
            c.drawCircle(p[0], p[1], 14 * dp, paint);
            label(c, "★ " + o.name, p[0] + 16 * dp, p[1] - 10 * dp, 13, theme.accent, true);
        }
        if (selected != null && project(enuOf(selected), p)) {
            paint.setColor(0xffffffff);
            float pulse = (float) (20 + 3 * Math.sin(System.currentTimeMillis() / 200.0));
            c.drawCircle(p[0], p[1], pulse * dp, paint);
        }
        paint.setColor(0x66ffffff);
        c.drawCircle((float) cx, (float) cy, 9 * dp, paint);
        paint.setStyle(Paint.Style.FILL);
        if (target != null) drawGuide(c);
    }

    private void drawGuide(Canvas c) {
        double[] v = enuOf(target);
        double x = v[0] * right[0] + v[1] * right[1] + v[2] * right[2], y = v[0] * up[0] + v[1] * up[1] + v[2] * up[2];
        double away = Math.acos(Math.max(-1, Math.min(1, v[0] * fwd[0] + v[1] * fwd[1] + v[2] * fwd[2]))) * Astro.R2D;
        String msg = away < 6 ? "Found " + target.name + "!" : target.name + "  " + Math.round(away) + "°" + (v[2] < 0 ? "  (below horizon)" : "");
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(17 * dp);
        text.setColor(away < 6 ? 0xff7dffb0 : theme.accent);
        c.drawText(msg, (float) cx, (float) cy + 100 * dp, text);
        if (away < 6) return;
        c.save();
        c.rotate((float) (Math.atan2(-y, x) * Astro.R2D), (float) cx, (float) cy);
        Path a = new Path();
        float s = (float) cx + 56 * dp;
        a.moveTo(s + 24 * dp, (float) cy);
        a.lineTo(s, (float) cy - 14 * dp);
        a.lineTo(s + 6 * dp, (float) cy);
        a.lineTo(s, (float) cy + 14 * dp);
        a.close();
        paint.setColor(theme.accent);
        c.drawPath(a, paint);
        c.restore();
    }

    double viewAz() { return az; }
    double viewAlt() { return alt; }

    /** Points the view at an object (used when motion mode is off). */
    void lookAt(Sky.Obj o) {
        double[] e = o.enu(now(), store.lat(), store.lon());
        // constellations are big: aim below them so they sit above the card
        setManual(Astro.azimuth(e), Astro.altitude(e) - (o.type == Sky.CONSTELLATION ? fov * 0.2 : 0));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        pinch.onTouchEvent(e);
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = x;
                downY = lastY = y;
                moved = false;
                leftMotion = false;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                // a second finger means this was a zoom all along, so keep following the phone
                if (leftMotion) {
                    leftMotion = false;
                    motion = true;
                    if (listener != null) listener.onManual();
                }
                moved = true;
                break;
            case MotionEvent.ACTION_POINTER_UP:
                moved = true;
                break;
            case MotionEvent.ACTION_MOVE:
                if (e.getPointerCount() > 1) break;
                if (!moved && Math.hypot(x - downX, y - downY) > 14 * dp) {
                    moved = true;
                    lastX = x;
                    lastY = y;
                    if (motion) {
                        motion = false;
                        leftMotion = true;
                        setManual(az, alt);
                        if (listener != null) listener.onManual();
                    }
                }
                if (moved && !motion) {
                    double k = Astro.R2D / f;
                    setManual(az - (x - lastX) * k, alt + (y - lastY) * k);
                    lastX = x;
                    lastY = y;
                }
                break;
            case MotionEvent.ACTION_UP:
                if (!moved && listener != null) listener.onTap(pick(x, y));
                break;
        }
        return true;
    }

    /** The constellation whose stick figure passes under the finger. */
    private Sky.Obj onLine(float x, float y) {
        if (m == null || !store.on("lines")) return null;
        float[] a = new float[2], b = new float[2];
        double near = 22 * dp;
        String found = null;
        for (int i = 0; i < sky.lines.size(); i++) {
            boolean prev = false;
            for (double[] v : sky.lines.get(i)) {
                boolean ok = project(Astro.mul(m, v), b);
                if (ok && prev) {
                    double dx = b[0] - a[0], dy = b[1] - a[1];
                    double t = Math.max(0, Math.min(1, ((x - a[0]) * dx + (y - a[1]) * dy) / Math.max(1, dx * dx + dy * dy)));
                    double d = Math.hypot(a[0] + t * dx - x, a[1] + t * dy - y);
                    if (d < near) {
                        near = d;
                        found = sky.lineCon.get(i);
                    }
                }
                a[0] = b[0];
                a[1] = b[1];
                prev = ok;
            }
        }
        return found == null ? null : sky.byKey.get("c:" + found);
    }

    private Sky.Obj pick(float x, float y) {
        Sky.Obj best = null;
        double bestScore = 1e9;
        for (int i = 0; i < hitObj.size(); i++) {
            double d = Math.hypot(hitPos.get(i)[0] - x, hitPos.get(i)[1] - y) / dp;
            if (d > 32) continue;
            Sky.Obj o = hitObj.get(i);
            double score = d + Math.max(-4, o.mag) * 3;
            if (score < bestScore) {
                bestScore = score;
                best = o;
            }
        }
        return best != null ? best : onLine(x, y);
    }
}
