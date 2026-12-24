package com.kran.twopctstar;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.IOException;
import java.io.InputStream;

/**
 * Draws a planet from its real surface map: the right axis and spin for the date, lit from where the Sun
 * is, with Saturn's rings and their shadows. Bodies are numbered as in {@link SpaceView}.
 */
final class Globe {
    private static final String[] MAPS = {"sun", "mercury", null, "earth", "mars", "jupiter", "saturn", "uranus", "neptune", "moon"};
    /** Pole right ascension and declination, then the prime meridian at J2000 and its turn per day (IAU). */
    private static final double[][] AXIS = {
            {286.13, 63.87, 84.176, 14.1844}, {281.01, 61.414, 329.5988, 6.1385108}, {272.76, 67.16, 160.2, -1.4813688},
            {0, 90, 190.147, 360.9856235}, {317.68, 52.89, 176.63, 350.891982}, {268.057, 64.495, 284.95, 870.536},
            {40.589, 83.537, 38.9, 810.7939}, {257.311, -15.175, 203.81, -501.1600928}, {299.36, 43.46, 253.18, 536.3128492},
            {269.99, 66.54, 38.32, 13.17635815}};
    /** Height over width: the fast spinners are squashed. */
    private static final double[] SQUASH = {1, 1, 1, 1, 0.994, 0.935, 0.902, 0.977, 0.983, 1};
    private static final double RING_IN = 74794 / 60268.0, RING_OUT = 137035 / 60268.0;

    private final Context context;
    private final int[][] maps = new int[10][];
    private final int[] wide = new int[10], high = new int[10];
    private int[] night, ring, clouds;

    Globe(Context c) { context = c; }

    /** How many radii the picture reaches from its middle. */
    static double extent(int body) { return body == 6 ? RING_OUT + 0.03 : 1.06; }

    /** Degrees the body has turned at this moment. */
    static double spin(int body, long ms) {
        double days = Astro.jd(ms) - 2451545.0;
        return ((AXIS[body][2] + AXIS[body][3] * days) % 360 + 360) % 360;
    }

    private int[] load(String name, int[] size) {
        try (InputStream in = context.getAssets().open("planets/" + name + ".webp")) {
            Bitmap b = BitmapFactory.decodeStream(in);
            int[] px = new int[b.getWidth() * b.getHeight()];
            b.getPixels(px, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
            if (size != null) {
                size[0] = b.getWidth();
                size[1] = b.getHeight();
            }
            b.recycle();
            return px;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private void need(int body) {
        if (maps[body] == null) {
            int[] size = {1024, 512};
            maps[body] = body == 2 ? venus() : load(MAPS[body], size);
            wide[body] = size[0];
            high[body] = size[1];
        }
        if (body == 3 && night == null) {
            night = load("earth-night", null);
            clouds = new int[1024 * 512];
            for (int y = 0; y < 512; y++) {
                double lat = Math.PI * (0.5 - (y + 0.5) / 512);
                for (int x = 0; x < 1024; x++) {
                    double lon = Math.PI * 2 * ((x + 0.5) / 1024 - 0.5);
                    double px = Math.cos(lat) * Math.cos(lon), py = Math.cos(lat) * Math.sin(lon), pz = Math.sin(lat);
                    // weather stretches east and west, so squeeze the pattern north to south
                    double warp = fbm(px * 3, py * 3, pz * 3);
                    double v = fbm(px * 4 + warp * 1.6, py * 4 + warp * 1.6, pz * 9 + warp);
                    clouds[y * 1024 + x] = (int) (255 * Math.max(0, Math.min(1, (v - 0.5) * 3.2)));
                }
            }
        }
        if (body == 6 && ring == null) ring = load("rings", null);
    }

    /** Venus to the eye is unbroken cloud; the radar maps show ground nobody can see. */
    private static int[] venus() {
        int[] px = new int[1024 * 512];
        for (int y = 0; y < 512; y++) {
            double lat = Math.PI * (0.5 - (y + 0.5) / 512);
            for (int x = 0; x < 1024; x++) {
                double lon = Math.PI * 2 * ((x + 0.5) / 1024 - 0.5);
                double a = Math.cos(lat) * Math.cos(lon), b = Math.cos(lat) * Math.sin(lon), c = Math.sin(lat);
                double v = fbm(a * 2 + fbm(a * 3, b * 3, c * 6), b * 2, c * 7);
                px[y * 1024 + x] = Sheet.mix(0xffd3b57c, 0xfff7ebc8, (float) Math.max(0, Math.min(1, (v - 0.3) * 2.2)));
            }
        }
        return px;
    }

    private static double hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1442695041;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xffff) / 65535.0;
    }

    private static double value(double x, double y, double z) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y), k = (int) Math.floor(z);
        double u = x - i, v = y - j, w = z - k;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        w = w * w * (3 - 2 * w);
        double a = hash(i, j, k) + (hash(i + 1, j, k) - hash(i, j, k)) * u, b = hash(i, j + 1, k) + (hash(i + 1, j + 1, k) - hash(i, j + 1, k)) * u;
        double c = hash(i, j, k + 1) + (hash(i + 1, j, k + 1) - hash(i, j, k + 1)) * u, d = hash(i, j + 1, k + 1) + (hash(i + 1, j + 1, k + 1) - hash(i, j + 1, k + 1)) * u;
        double low = a + (b - a) * v, up = c + (d - c) * v;
        return low + (up - low) * w;
    }

    private static double fbm(double x, double y, double z) {
        double sum = 0, part = 0.5;
        for (int o = 0; o < 4; o++) {
            sum += part * value(x, y, z);
            x = x * 2.03 + 11.7;
            y = y * 2.03 + 5.3;
            z = z * 2.03 + 2.9;
            part *= 0.5;
        }
        return sum / 0.9375;
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static double dot(double[] a, double x, double y, double z) { return a[0] * x + a[1] * y + a[2] * z; }

    /**
     * @param spin  degrees turned, from {@link #spin}
     * @param sun   unit direction to the Sun
     * @param right the camera's right, up and toward-the-viewer directions, on the plane of Earth's orbit
     */
    Bitmap draw(int body, int size, double spin, double[] sun, double[] right, double[] up, double[] toward) {
        need(body);
        double[] axis = AXIS[body];
        double[] pole = SpaceView.fromSky(axis[0], axis[1]), node = SpaceView.fromSky(axis[0] + 90, 0), east = cross(pole, node);
        double cw = Math.cos(spin * Astro.D2R), sw = Math.sin(spin * Astro.D2R);
        double[] x = {node[0] * cw + east[0] * sw, node[1] * cw + east[1] * sw, node[2] * cw + east[2] * sw}, y = cross(pole, x);
        // camera and Sun as the planet sees them
        double rx = dot(x, right[0], right[1], right[2]), ry = dot(y, right[0], right[1], right[2]), rz = dot(pole, right[0], right[1], right[2]);
        double ux = dot(x, up[0], up[1], up[2]), uy = dot(y, up[0], up[1], up[2]), uz = dot(pole, up[0], up[1], up[2]);
        double vx = dot(x, toward[0], toward[1], toward[2]), vy = dot(y, toward[0], toward[1], toward[2]), vz = dot(pole, toward[0], toward[1], toward[2]);
        double lx = dot(x, sun[0], sun[1], sun[2]), ly = dot(y, sun[0], sun[1], sun[2]), lz = dot(pole, sun[0], sun[1], sun[2]);

        double q = SQUASH[body], extent = extent(body);
        double dz = vz / q, aa = vx * vx + vy * vy + dz * dz;
        int[] map = maps[body], out = new int[size * size];
        int mw = wide[body], mh = high[body];
        double pixel = 2 * extent / size;
        for (int row = 0; row < size; row++) {
            double v = extent - (row + 0.5) * pixel;
            for (int col = 0; col < size; col++) {
                double u = (col + 0.5) * pixel - extent;
                double ax = u * rx + v * ux, ay = u * ry + v * uy, az = u * rz + v * uz, azs = az / q;
                double b = ax * vx + ay * vy + azs * dz, c = ax * ax + ay * ay + azs * azs - 1;
                double closest = Math.sqrt(Math.max(0, c + 1 - b * b / aa));
                double cover = Math.max(0, Math.min(1, (1 - closest) / pixel + 0.5));
                double r = 0, g = 0, bl = 0, alpha = 0, depth = -1e9;
                if (cover > 0) {
                    double t = (-b + Math.sqrt(Math.max(0, b * b - aa * c))) / aa;
                    double px = ax + t * vx, py = ay + t * vy, ps = azs + t * dz;
                    double len = Math.sqrt(px * px + py * py + ps * ps);
                    px /= len;
                    py /= len;
                    ps /= len;
                    depth = t;
                    double lat = Math.asin(Math.max(-1, Math.min(1, ps))), lon = Math.atan2(py, px);
                    int mx = (int) ((lon / (2 * Math.PI) + 0.5) * mw) % mw, my = Math.min(mh - 1, (int) ((0.5 - lat / Math.PI) * mh));
                    int color = map[my * mw + mx];
                    r = (color >> 16) & 255;
                    g = (color >> 8) & 255;
                    bl = color & 255;
                    double nz = ps / q, n = Math.sqrt(px * px + py * py + nz * nz);
                    double facing = Math.max(0, (px * vx + py * vy + nz * vz) / n), day = (px * lx + py * ly + nz * lz) / n;
                    if (body == 0) {
                        double limb = 0.55 + 0.45 * Math.sqrt(facing);
                        r *= limb;
                        g *= limb * (0.85 + 0.15 * facing);
                        bl *= limb * facing;
                    } else {
                        double lit = Math.max(0, Math.min(1, day * 1.15 + 0.04));
                        if (body >= 5 && body <= 8) lit *= 0.55 + 0.45 * Math.sqrt(facing);
                        if (body == 6) lit *= 1 - 0.75 * shadowOfRing(px, py, ps * q, lx, ly, lz);
                        if (body == 3) {
                            int cloud = clouds[Math.min(511, (int) ((0.5 - lat / Math.PI) * 512)) * 1024 + (int) ((lon / (2 * Math.PI) + 0.5) * 1024) % 1024];
                            double cl = cloud / 255.0 * 0.85;
                            // the Sun glints off the sea
                            double glint = 0;
                            if (bl > r + 12 && day > 0) {
                                double hx = lx + vx, hy = ly + vy, hz = lz + vz, h = Math.sqrt(hx * hx + hy * hy + hz * hz);
                                double s = Math.max(0, (px * hx + py * hy + nz * hz) / (n * h));
                                glint = Math.pow(s, 60) * 110 * (1 - cl);
                            }
                            r = (r * 1.12 * (1 - cl) + 245 * cl) * lit + glint;
                            g = (g * 1.12 * (1 - cl) + 248 * cl) * lit + glint;
                            bl = (bl * 1.12 * (1 - cl) + 252 * cl) * lit + glint * 0.8;
                            double dark = Math.max(0, Math.min(1, -day * 6 + 0.3));
                            int lamp = night[my * 1024 + mx];
                            double glow = Math.max(0, ((lamp >> 16) & 255) - 35) * dark * (1 - cl * 0.7);
                            r += glow * 1.5;
                            g += glow * 1.2;
                            bl += glow * 0.6;
                            // air, thickest toward the edge
                            double air = Math.pow(1 - facing, 2.5) * Math.max(0, Math.min(1, day + 0.25));
                            r = r * (1 - air) + 90 * air;
                            g = g * (1 - air) + 160 * air;
                            bl = bl * (1 - air) + 255 * air;
                        } else {
                            r *= lit;
                            g *= lit;
                            bl *= lit;
                        }
                    }
                    alpha = cover;
                }
                // the thin blue rim of Earth's air
                if (body == 3 && cover < 1 && closest < 1.045) {
                    double day = (ax * lx + ay * ly + az * lz) / Math.max(1e-6, Math.sqrt(ax * ax + ay * ay + az * az));
                    double halo = (1 - cover) * Math.min(1, (1.045 - closest) / 0.045) * Math.max(0, Math.min(1, day + 0.3)) * 0.7;
                    if (halo > 0) {
                        double total = alpha + halo;
                        r = (r * alpha + 90 * halo) / total;
                        g = (g * alpha + 160 * halo) / total;
                        bl = (bl * alpha + 255 * halo) / total;
                        alpha = Math.min(1, total);
                    }
                }
                if (body == 6 && Math.abs(vz) > 1e-4) {
                    double t = -az / vz, hx = ax + t * vx, hy = ay + t * vy, rr = Math.sqrt(hx * hx + hy * hy);
                    if (t > depth && rr > RING_IN && rr < RING_OUT) {
                        int color = ring[(int) ((rr - RING_IN) / (RING_OUT - RING_IN) * (ring.length - 1))];
                        double a = (color >>> 24) / 255.0;
                        // sunlit unless the planet is in the way; dimmer from the unlit side
                        double hs = hx * lx + hy * ly, hc = hx * hx + hy * hy - 1, ls = lz / q, la = lx * lx + ly * ly + ls * ls;
                        boolean shaded = hs < 0 && hs * hs - la * hc > 0;
                        double lit = shaded ? 0.12 : lz * vz > 0 ? 0.95 : 0.45;
                        double total = a + alpha * (1 - a);
                        if (total > 0) {
                            r = (((color >> 16) & 255) * lit * a + r * alpha * (1 - a)) / total;
                            g = (((color >> 8) & 255) * lit * a + g * alpha * (1 - a)) / total;
                            bl = ((color & 255) * lit * a + bl * alpha * (1 - a)) / total;
                        }
                        alpha = total;
                    }
                }
                if (alpha > 0)
                    out[row * size + col] = (int) (alpha * 255) << 24 | (int) Math.min(255, r) << 16 | (int) Math.min(255, g) << 8 | (int) Math.min(255, bl);
            }
        }
        return Bitmap.createBitmap(out, size, size, Bitmap.Config.ARGB_8888);
    }

    /** How much of the sunlight the rings stop before it reaches a point on Saturn. */
    private double shadowOfRing(double px, double py, double pz, double lx, double ly, double lz) {
        if (Math.abs(lz) < 1e-4) return 0;
        double s = -pz / lz;
        if (s <= 0) return 0;
        double rr = Math.hypot(px + s * lx, py + s * ly);
        if (rr <= RING_IN || rr >= RING_OUT) return 0;
        return (ring[(int) ((rr - RING_IN) / (RING_OUT - RING_IN) * (ring.length - 1))] >>> 24) / 255.0;
    }
}
