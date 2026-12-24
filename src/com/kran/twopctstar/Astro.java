package com.kran.twopctstar;

/** Sky math with no Android dependencies. Planet theory: Paul Schlyter's low precision elements. */
public final class Astro {
    public static final double D2R = Math.PI / 180, R2D = 180 / Math.PI;
    public static final String[] BODIES = {"Sun", "Moon", "Mercury", "Venus", "Mars", "Jupiter", "Saturn", "Uranus", "Neptune"};

    public static double jd(long ms) { return ms / 86400000.0 + 2440587.5; }

    /** Local sidereal time in radians; lon is east positive degrees. */
    public static double lst(long ms, double lon) {
        double d = jd(ms) - 2451545.0;
        double g = (280.46061837 + 360.98564736629 * d + lon) % 360;
        return (g < 0 ? g + 360 : g) * D2R;
    }

    public static double[] vec(double raDeg, double decDeg) {
        double a = raDeg * D2R, d = decDeg * D2R;
        return new double[]{Math.cos(d) * Math.cos(a), Math.cos(d) * Math.sin(a), Math.sin(d)};
    }

    public static double[] mul(double[] m, double[] v) {
        return new double[]{m[0] * v[0] + m[1] * v[1] + m[2] * v[2], m[3] * v[0] + m[4] * v[1] + m[5] * v[2], m[6] * v[0] + m[7] * v[1] + m[8] * v[2]};
    }

    static double[] mm(double[] a, double[] b) {
        double[] r = new double[9];
        for (int i = 0; i < 3; i++)
            for (int j = 0; j < 3; j++)
                r[i * 3 + j] = a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j];
        return r;
    }

    /** J2000 equatorial to equatorial of date. */
    public static double[] precession(long ms) {
        double t = (jd(ms) - 2451545.0) / 36525, as = D2R / 3600;
        double ze = (2306.2181 * t + 0.30188 * t * t) * as, z = (2306.2181 * t + 1.09468 * t * t) * as, th = (2004.3109 * t - 0.42665 * t * t) * as;
        double cze = Math.cos(ze), sze = Math.sin(ze), cz = Math.cos(z), sz = Math.sin(z), ct = Math.cos(th), st = Math.sin(th);
        return new double[]{cz * ct * cze - sz * sze, -cz * ct * sze - sz * cze, -cz * st,
                sz * ct * cze + cz * sze, -sz * ct * sze + cz * cze, -sz * st,
                st * cze, -st * sze, ct};
    }

    /** Equatorial of date to local East, North, Up. */
    public static double[] horizon(long ms, double lat, double lon) {
        double l = lst(ms, lon), f = lat * D2R, sl = Math.sin(l), cl = Math.cos(l), sf = Math.sin(f), cf = Math.cos(f);
        return new double[]{-sl, cl, 0, -sf * cl, -sf * sl, cf, cf * cl, cf * sl, sf};
    }

    /** J2000 catalog vector straight to East, North, Up. */
    public static double[] j2000ToHorizon(long ms, double lat, double lon) { return mm(horizon(ms, lat, lon), precession(ms)); }

    public static double altitude(double[] enu) { return Math.asin(Math.max(-1, Math.min(1, enu[2]))) * R2D; }

    public static double azimuth(double[] enu) {
        double a = Math.atan2(enu[0], enu[1]) * R2D;
        return a < 0 ? a + 360 : a;
    }

    private static double rev(double x) { x %= 360; return x < 0 ? x + 360 : x; }

    /** Heliocentric (or geocentric for the Moon) ecliptic xyz from orbital elements. */
    private static double[] orbit(double N, double i, double w, double a, double e, double M) {
        M = rev(M) * D2R;
        double E = M + e * Math.sin(M) * (1 + e * Math.cos(M));
        for (int k = 0; k < 6; k++) E -= (E - e * Math.sin(E) - M) / (1 - e * Math.cos(E));
        double xv = a * (Math.cos(E) - e), yv = a * Math.sqrt(1 - e * e) * Math.sin(E);
        double v = Math.atan2(yv, xv), r = Math.hypot(xv, yv), n = N * D2R, inc = i * D2R, vw = v + w * D2R;
        return new double[]{r * (Math.cos(n) * Math.cos(vw) - Math.sin(n) * Math.sin(vw) * Math.cos(inc)),
                r * (Math.sin(n) * Math.cos(vw) + Math.cos(n) * Math.sin(vw) * Math.cos(inc)),
                r * Math.sin(vw) * Math.sin(inc)};
    }

    private static double[] sunEcl(double d) { return orbit(0, 0, 282.9404 + 4.70935e-5 * d, 1, 0.016709 - 1.151e-9 * d, 356.0470 + 0.9856002585 * d); }

    private static double[] planetEcl(int b, double d) {
        switch (b) {
            case 2: return orbit(48.3313 + 3.24587e-5 * d, 7.0047 + 5e-8 * d, 29.1241 + 1.01444e-5 * d, 0.387098, 0.205635 + 5.59e-10 * d, 168.6562 + 4.0923344368 * d);
            case 3: return orbit(76.6799 + 2.4659e-5 * d, 3.3946 + 2.75e-8 * d, 54.891 + 1.38374e-5 * d, 0.72333, 0.006773 - 1.302e-9 * d, 48.0052 + 1.6021302244 * d);
            case 4: return orbit(49.5574 + 2.11081e-5 * d, 1.8497 - 1.78e-8 * d, 286.5016 + 2.92961e-5 * d, 1.523688, 0.093405 + 2.516e-9 * d, 18.6021 + 0.5240207766 * d);
            case 5: return orbit(100.4542 + 2.76854e-5 * d, 1.303 - 1.557e-7 * d, 273.8777 + 1.64505e-5 * d, 5.20256, 0.048498 + 4.469e-9 * d, 19.895 + 0.0830853001 * d);
            case 6: return orbit(113.6634 + 2.3898e-5 * d, 2.4886 - 1.081e-7 * d, 339.3939 + 2.97661e-5 * d, 9.55475, 0.055546 - 9.499e-9 * d, 316.967 + 0.0334442282 * d);
            case 7: return orbit(74.0005 + 1.3978e-5 * d, 0.7733 + 1.9e-8 * d, 96.6612 + 3.0565e-5 * d, 19.18171, 0.047318 + 7.45e-9 * d, 142.5905 + 0.011725806 * d);
            default: return orbit(131.7806 + 3.0173e-5 * d, 1.77 - 2.55e-7 * d, 272.8461 - 6.027e-6 * d, 30.05826, 0.008606 + 2.15e-9 * d, 260.2471 + 0.005995147 * d);
        }
    }

    private static double sin(double deg) { return Math.sin(deg * D2R); }
    private static double cos(double deg) { return Math.cos(deg * D2R); }

    /** Geocentric Moon, ecliptic, distance in Earth radii, with the main perturbations. */
    private static double[] moonEcl(double d) {
        double N = 125.1228 - 0.0529538083 * d, w = 318.0634 + 0.1643573223 * d, M = 115.3654 + 13.0649929509 * d;
        double[] p = orbit(N, 5.1454, w, 60.2666, 0.0549, M);
        double lon = Math.atan2(p[1], p[0]) * R2D, lat = Math.atan2(p[2], Math.hypot(p[0], p[1])) * R2D, r = Math.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]);
        double Ms = 356.0470 + 0.9856002585 * d, ws = 282.9404 + 4.70935e-5 * d, Ls = Ms + ws, Lm = M + w + N, D = Lm - Ls, F = Lm - N;
        lon += -1.274 * sin(M - 2 * D) + 0.658 * sin(2 * D) - 0.186 * sin(Ms) - 0.059 * sin(2 * M - 2 * D) - 0.057 * sin(M - 2 * D + Ms)
                + 0.053 * sin(M + 2 * D) + 0.046 * sin(2 * D - Ms) + 0.041 * sin(M - Ms) - 0.035 * sin(D) - 0.031 * sin(M + Ms) - 0.015 * sin(2 * F - 2 * D) + 0.011 * sin(M - 4 * D);
        lat += -0.173 * sin(F - 2 * D) - 0.055 * sin(M - F - 2 * D) - 0.046 * sin(M + F - 2 * D) + 0.033 * sin(F + 2 * D) + 0.017 * sin(2 * M + F);
        r += -0.58 * cos(M - 2 * D) - 0.46 * cos(2 * D);
        return new double[]{r * cos(lon) * cos(lat), r * sin(lon) * cos(lat), r * sin(lat)};
    }

    /** Unit vector (equatorial of date) of a solar system body; index into BODIES. */
    public static double[] body(int b, long ms, double lat, double lon) {
        double d = jd(ms) - 2451543.5, ob = (23.4393 - 3.563e-7 * d) * D2R;
        double[] g;
        if (b == 0) g = sunEcl(d);
        else if (b == 1) g = moonEcl(d);
        else {
            double[] p = planetEcl(b, d), s = sunEcl(d);
            g = new double[]{p[0] + s[0], p[1] + s[1], p[2] + s[2]};
        }
        double[] q = {g[0], g[1] * Math.cos(ob) - g[2] * Math.sin(ob), g[1] * Math.sin(ob) + g[2] * Math.cos(ob)};
        if (b == 1) { // parallax: view from the surface, not Earth's center
            double l = lst(ms, lon), f = lat * D2R;
            q[0] -= Math.cos(f) * Math.cos(l);
            q[1] -= Math.cos(f) * Math.sin(l);
            q[2] -= Math.sin(f);
        }
        double n = Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2]);
        return new double[]{q[0] / n, q[1] / n, q[2] / n};
    }

    /** Geocentric ecliptic position of the Sun, in astronomical units. */
    public static double[] sunAt(long ms) { return sunEcl(jd(ms) - 2451543.5); }

    /** Geocentric ecliptic position of the Moon, in Earth radii. */
    public static double[] moonAt(long ms) { return moonEcl(jd(ms) - 2451543.5); }

    /** Where a planet is around the Sun, in astronomical units: 1 Mercury, 2 Venus, 3 Earth, on to 8 Neptune. */
    public static double[] helio(int n, long ms) {
        double d = jd(ms) - 2451543.5;
        if (n == 3) {
            double[] s = sunEcl(d);
            return new double[]{-s[0], -s[1], -s[2]};
        }
        return planetEcl(n < 3 ? n + 1 : n, d); // BODIES counts the Sun and Moon first and has no Earth
    }

    /** Lit fraction of the Moon, 0..1. */
    public static double moonLit(long ms) {
        double d = jd(ms) - 2451543.5;
        double[] m = moonEcl(d), s = sunEcl(d);
        double c = (m[0] * s[0] + m[1] * s[1] + m[2] * s[2]) / Math.sqrt((m[0] * m[0] + m[1] * m[1] + m[2] * m[2]) * (s[0] * s[0] + s[1] * s[1] + s[2] * s[2]));
        return (1 - c) / 2;
    }

    public static String compass(double az) {
        String[] n = {"N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"};
        return n[(int) Math.round(az / 22.5) % 16];
    }
}
