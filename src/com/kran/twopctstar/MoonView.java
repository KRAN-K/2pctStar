package com.kran.twopctstar;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** The Moon's near side, north up, with its seas, craters, mountains and landing sites named. */
public final class MoonView extends View {
    public interface Chosen { void feature(String name, String about); }

    static final int SEA = 0, CRATER = 1, MOUNTAIN = 2, LANDING = 3;

    /** name, kind, latitude, longitude (east positive), diameter km, note */
    static final Object[][] FEATURES = {
            {"Oceanus Procellarum", SEA, 18.4, -57.4, 2590, "Ocean of Storms, the largest of the dark lava plains."},
            {"Mare Imbrium", SEA, 32.8, -15.6, 1146, "Sea of Rains, a giant impact basin flooded by lava."},
            {"Mare Serenitatis", SEA, 28.0, 17.5, 707, "Sea of Serenity."},
            {"Mare Tranquillitatis", SEA, 8.5, 31.4, 873, "Sea of Tranquility, where people first landed."},
            {"Mare Crisium", SEA, 17.0, 59.1, 556, "Sea of Crises, the oval patch near the eastern edge."},
            {"Mare Fecunditatis", SEA, -7.8, 51.3, 840, "Sea of Fertility."},
            {"Mare Nectaris", SEA, -15.2, 34.6, 339, "Sea of Nectar."},
            {"Mare Nubium", SEA, -21.3, -16.6, 715, "Sea of Clouds."},
            {"Mare Humorum", SEA, -24.4, -38.6, 420, "Sea of Moisture."},
            {"Mare Cognitum", SEA, -10.0, -23.1, 350, "The Known Sea."},
            {"Mare Vaporum", SEA, 13.3, 3.6, 230, "Sea of Vapors."},
            {"Mare Frigoris", SEA, 56.0, 1.4, 1446, "Sea of Cold, the long band in the north."},
            {"Sinus Iridum", SEA, 44.1, -31.5, 249, "Bay of Rainbows, a half flooded crater."},
            {"Tycho", CRATER, -43.3, -11.4, 86, "A young crater with bright rays reaching across the Moon."},
            {"Copernicus", CRATER, 9.6, -20.1, 93, "Terraced walls and a ray system. Great in binoculars."},
            {"Kepler", CRATER, 8.1, -38.0, 31, "Small, bright and rayed."},
            {"Aristarchus", CRATER, 23.7, -47.4, 40, "The brightest large spot on the near side."},
            {"Plato", CRATER, 51.6, -9.4, 101, "A smooth dark floor in the north."},
            {"Clavius", CRATER, -58.4, -14.4, 231, "Huge, with an arc of smaller craters inside."},
            {"Ptolemaeus", CRATER, -9.3, -1.9, 154, "A wide old walled plain near the center."},
            {"Theophilus", CRATER, -11.4, 26.4, 100, "Deep, with a central peak."},
            {"Langrenus", CRATER, -8.9, 61.1, 132, "Bright walls near the eastern edge."},
            {"Petavius", CRATER, -25.1, 60.4, 184, "A long crack runs across its floor."},
            {"Grimaldi", CRATER, -5.5, -68.3, 173, "A very dark floor near the western edge."},
            {"Gassendi", CRATER, -17.6, -40.1, 110, "On the shore of Mare Humorum."},
            {"Eratosthenes", CRATER, 14.5, -11.3, 59, "At the end of the Apennine mountains."},
            {"Aristoteles", CRATER, 50.2, 17.4, 88, "Prominent crater south of Mare Frigoris."},
            {"Montes Apenninus", MOUNTAIN, 19.9, -0.0, 600, "The Moon's most impressive range, on the rim of Imbrium."},
            {"Montes Alpes", MOUNTAIN, 48.4, -0.8, 280, "The lunar Alps, cut by a straight valley."},
            {"Montes Caucasus", MOUNTAIN, 37.5, 9.9, 440, "Range between Imbrium and Serenitatis."},
            {"Montes Jura", MOUNTAIN, 47.1, -34.0, 420, "Curves around the Bay of Rainbows."},
            {"Apollo 11", LANDING, 0.7, 23.5, 0, "First people on the Moon, July 1969."},
            {"Apollo 12", LANDING, -3.0, -23.4, 0, "November 1969."},
            {"Apollo 14", LANDING, -3.6, -17.5, 0, "February 1971."},
            {"Apollo 15", LANDING, 26.1, 3.6, 0, "July 1971, the first with a rover."},
            {"Apollo 16", LANDING, -9.0, 15.5, 0, "April 1972, in the highlands."},
            {"Apollo 17", LANDING, 20.2, 30.8, 0, "December 1972, the last crewed landing."},
    };

    private final float dp;
    private final double lit;
    private final boolean waxing;
    private final Theme theme;
    private final Bitmap disc;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG), image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final ScaleGestureDetector pinch;
    private final GestureState touch = new GestureState();
    private float zoom = 1, panX, panY;
    private int selected = -1;
    private Chosen chosen;

    private static final class GestureState {
        float downX, downY, lastX, lastY;
        boolean moved;
    }

    public MoonView(Context c, Theme theme, long ms, Chosen chosen) {
        super(c);
        this.theme = theme;
        this.chosen = chosen;
        dp = c.getResources().getDisplayMetrics().density;
        lit = Astro.moonLit(ms);
        waxing = Astro.moonLit(ms + 3600000) > lit;
        disc = render(720);
        pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                float before = zoom;
                zoom = Math.max(1, Math.min(5, zoom * d.getScaleFactor()));
                panX *= zoom / before;
                panY *= zoom / before;
                invalidate();
                return true;
            }
        });
    }

    /** Position on the disc, -1..1 with north up and east right; z toward Earth. */
    static double[] place(double latDeg, double lonDeg) {
        double a = latDeg * Astro.D2R, o = lonDeg * Astro.D2R;
        return new double[]{Math.cos(a) * Math.sin(o), Math.sin(a), Math.cos(a) * Math.cos(o)};
    }

    /** Sunlight on the disc for this date, 0 in the dark to 1. Waxing Moons are lit from the right. */
    private double sunlight(double x, double y, double z) {
        double c = 2 * lit - 1, s = Math.sqrt(Math.max(0, 1 - c * c));
        double d = x * (waxing ? s : -s) + z * c;
        return Math.max(0, Math.min(1, d * 6 + 0.5));
    }

    private Bitmap render(int size) {
        int n = FEATURES.length;
        double[][] at = new double[n][];
        double[] radius = new double[n];
        for (int i = 0; i < n; i++) {
            at[i] = place((Double) FEATURES[i][2], (Double) FEATURES[i][3]);
            radius[i] = (Integer) FEATURES[i][4] / 2.0 / 1737.4;
        }
        java.util.Random r = new java.util.Random(11);
        float[][] noise = new float[65][65];
        for (float[] row : noise) for (int i = 0; i < row.length; i++) row[i] = r.nextFloat();
        for (int i = 0; i < 65; i++) { noise[i][64] = noise[i][0]; noise[64][i] = noise[0][i]; } // no seam where it repeats
        noise[64][64] = noise[0][0];
        int[] px = new int[size * size];
        for (int row = 0; row < size; row++) {
            double y = 1 - 2.0 * (row + 0.5) / size;
            for (int col = 0; col < size; col++) {
                double x = 2.0 * (col + 0.5) / size - 1, q = x * x + y * y;
                if (q > 1) continue;
                double z = Math.sqrt(1 - q);
                double rough = grain(noise, x * 9, y * 9) * 0.6 + grain(noise, x * 27, y * 27) * 0.4 - 0.5;
                double shade = 178 + rough * 46;
                for (int i = 0; i < n; i++) {
                    int kind = (Integer) FEATURES[i][1];
                    if (kind > CRATER) continue;
                    double dx = x - at[i][0], dy = y - at[i][1], dz = z - at[i][2], d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (kind == SEA) {
                        double wide = radius[i] * (i == 11 ? 0.45 : 0.95), tall = i == 11 ? 0.28 : 1; // Frigoris is long and thin
                        if (i == 11) d = Math.sqrt(dx * dx + dy * dy / (tall * tall) * 0.6 + dz * dz) * 0.75;
                        double edge = d / wide + rough * 0.5;
                        if (edge < 1.1) shade = Math.min(shade, 112 + rough * 30 + Math.max(0, edge - 0.75) * 190);
                    } else {
                        double k = d / Math.max(radius[i], 0.018);
                        boolean dark = i == 17 || i == 23; // Plato and Grimaldi
                        if (k < 0.8) shade = dark ? 100 : shade * 0.93;
                        else if (k < 1.15) shade += 45;
                        if (i == 13 || i == 14 || i == 15 || i == 16) { // ray craters
                            double spokes = Math.abs(Math.sin(Math.atan2(dy, dx) * 7 + i));
                            double reach = i == 13 ? 0.75 : 0.3;
                            if (k > 1.15 && d < reach && spokes > 0.86) shade += 24 * (1 - d / reach);
                            if (i == 16 && k < 1) shade = 245;
                        }
                    }
                }
                double sun = sunlight(x, y, z), v = shade * (0.82 + 0.18 * z) * (0.22 + 0.78 * sun);
                int g = (int) Math.max(0, Math.min(255, v));
                int edge = (int) (255 * Math.min(1, (1 - Math.sqrt(q)) * size / 2));
                px[row * size + col] = edge << 24 | g << 16 | g << 8 | (int) Math.min(255, g * (0.97 + 0.1 * (1 - sun)));
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888);
    }

    private static double grain(float[][] n, double x, double y) {
        x = (x % 64 + 64) % 64;
        y = (y % 64 + 64) % 64;
        int i = (int) x, j = (int) y;
        double a = x - i, b = y - j;
        return (n[i][j] * (1 - a) + n[i + 1][j] * a) * (1 - b) + (n[i][j + 1] * (1 - a) + n[i + 1][j + 1] * a) * b;
    }

    private float radius() { return (Math.min(getWidth(), getHeight()) / 2f - 4 * dp) * zoom; }

    private float[] screen(int i) {
        double[] p = place((Double) FEATURES[i][2], (Double) FEATURES[i][3]);
        float r = radius();
        return new float[]{getWidth() / 2f + panX + (float) p[0] * r, getHeight() / 2f + panY - (float) p[1] * r};
    }

    @Override
    protected void onDraw(Canvas c) {
        float r = radius(), x = getWidth() / 2f + panX, y = getHeight() / 2f + panY;
        c.drawBitmap(disc, null, new RectF(x - r, y - r, x + r, y + r), image);
        text.setTextSize(11 * dp);
        text.setShadowLayer(3 * dp, 0, 0, 0xff000000);
        List<RectF> used = new ArrayList<>();
        // the chosen one first, then seas, then finer detail as you zoom in
        for (int pass = -1; pass <= LANDING; pass++) {
            for (int i = 0; i < FEATURES.length; i++) {
                int kind = (Integer) FEATURES[i][1];
                if (pass < 0 ? i != selected : kind != pass || i == selected) continue;
                float[] p = screen(i);
                int color = kind == SEA ? 0xffbcd6ff : kind == CRATER ? 0xffffffff : kind == MOUNTAIN ? 0xffffd9a0 : (theme.accent | 0xff000000);
                paint.setColor(color);
                paint.setStyle(Paint.Style.FILL);
                if (kind == LANDING) c.drawCircle(p[0], p[1], 3.5f * dp, paint);
                else if (kind != SEA) c.drawCircle(p[0], p[1], 2 * dp, paint);
                if (i == selected) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2 * dp);
                    c.drawCircle(p[0], p[1], 11 * dp, paint);
                }
                String name = (String) FEATURES[i][0];
                float w = text.measureText(name), tx = kind == SEA ? p[0] - w / 2 : p[0] + 5 * dp, ty = p[1] + 4 * dp;
                if (tx + w > getWidth() && kind != SEA) tx = p[0] - w - 5 * dp;
                tx = Math.max(2 * dp, Math.min(getWidth() - w - 2 * dp, tx)); // keep names on screen
                RectF box = new RectF(tx, ty - 11 * dp, tx + w, ty + 3 * dp);
                boolean clash = false;
                for (RectF u : used) clash |= RectF.intersects(u, box);
                if (clash && i != selected) continue;
                used.add(box);
                text.setColor(color);
                c.drawText(name, tx, ty, text);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        pinch.onTouchEvent(e);
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touch.downX = touch.lastX = x;
                touch.downY = touch.lastY = y;
                touch.moved = false;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_POINTER_UP:
                touch.moved = true;
                break;
            case MotionEvent.ACTION_MOVE:
                if (e.getPointerCount() > 1) break;
                if (Math.hypot(x - touch.downX, y - touch.downY) > 10 * dp) touch.moved = true;
                if (touch.moved && zoom > 1) {
                    float most = radius();
                    panX = Math.max(-most, Math.min(most, panX + x - touch.lastX));
                    panY = Math.max(-most, Math.min(most, panY + y - touch.lastY));
                    invalidate();
                }
                touch.lastX = x;
                touch.lastY = y;
                break;
            case MotionEvent.ACTION_UP:
                if (!touch.moved) tap(x, y);
                break;
        }
        return true;
    }

    private void tap(float x, float y) {
        int best = -1;
        double near = 28 * dp;
        for (int i = 0; i < FEATURES.length; i++) {
            float[] p = screen(i);
            double d = Math.hypot(p[0] - x, p[1] - y);
            if (d < near) {
                near = d;
                best = i;
            }
        }
        selected = best;
        if (best >= 0) {
            int km = (Integer) FEATURES[best][4];
            chosen.feature((String) FEATURES[best][0], FEATURES[best][5] + (km > 0 ? " About " + km + " km across." : ""));
        }
        invalidate();
    }
}
