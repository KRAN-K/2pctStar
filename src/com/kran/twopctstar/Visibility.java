package com.kran.twopctstar;

/** When can a favorite actually be seen? */
public final class Visibility {
    /** The Sun must be at or below this altitude for the object to stand out. */
    public static double darkEnough(Sky.Obj o) {
        if (o.body == 1) return 0;
        if (o.body >= 2 && o.body <= 6) return -4;
        if (o.type == Sky.STAR && o.mag < 2.5) return -6;
        return -12;
    }

    public static boolean visible(Sky.Obj o, long ms, double lat, double lon, int minAlt, boolean[] dirs) {
        if (o.body == 0 || !o.inSeason(ms)) return false;
        double[] e = o.enu(ms, lat, lon);
        if (Astro.altitude(e) < minAlt) return false;
        if (!dirs[(int) Math.floor((Astro.azimuth(e) + 45) / 90) % 4]) return false;
        double[] sun = Astro.mul(Astro.horizon(ms, lat, lon), Astro.body(0, ms, lat, lon));
        return Astro.altitude(sun) <= darkEnough(o);
    }

    /** Next time within a day that it crosses the horizon, or -1 if it stays up or down. */
    public static long crossing(Sky.Obj o, long from, double lat, double lon) {
        boolean up = o.enu(from, lat, lon)[2] > 0;
        for (long t = from + 300000; t <= from + 86400000L; t += 300000)
            if (o.enu(t, lat, lon)[2] > 0 != up) return t;
        return -1;
    }

    /** First time at or after from (5 minute steps) that it is visible, or -1. */
    public static long next(Sky.Obj o, long from, int hours, double lat, double lon, int minAlt, boolean[] dirs) {
        for (long t = from; t <= from + hours * 3600000L; t += 300000)
            if (visible(o, t, lat, lon, minAlt, dirs)) return t;
        return -1;
    }
}
