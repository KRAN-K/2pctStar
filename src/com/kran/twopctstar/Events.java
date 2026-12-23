package com.kran.twopctstar;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Works out the special things happening in the sky, on the phone, for any date. No Android dependencies. */
public final class Events {
    public static final class Event {
        /** Calendar day it is listed under (noon, local). For night events this is the evening. */
        public final long day;
        /** Best moment to look. */
        public final long when;
        public final String id, title, detail, key;
        /** False when it cannot be seen from this place. */
        public final boolean here;
        /** Worth a heads up the day before as well. */
        public final boolean big;

        Event(long day, long when, String type, String title, String detail, String key, boolean here, boolean big) {
            this.day = day;
            this.when = when;
            this.title = title;
            this.detail = detail;
            this.key = key;
            this.here = here;
            this.big = big;
            id = type + ":" + new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date(day));
        }
    }

    private static final long HOUR = 3600000L, DAY = 24 * HOUR;
    private static final double R2D = Astro.R2D;
    private static final int[] EYE = {2, 3, 4, 5, 6}; // planets visible without a telescope

    private static final Map<String, List<Event>> cache = new HashMap<>();

    private final double lat, lon;
    private final List<Event> out = new ArrayList<>();

    private Events(double lat, double lon) {
        this.lat = lat;
        this.lon = lon;
    }

    static Calendar noon(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 12);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    /** Events on the calendar days from the one holding from through the one holding to, in order. */
    public static synchronized List<Event> between(long from, long to, double lat, double lon) {
        Calendar day = noon(from);
        long last = noon(to).getTimeInMillis();
        String id = day.getTimeInMillis() + "," + last + "," + Math.round(lat * 10) + "," + Math.round(lon * 10) + "," + day.getTimeZone().getID();
        List<Event> found = cache.get(id);
        if (found != null) return found;
        Events e = new Events(lat, lon);
        for (; day.getTimeInMillis() <= last; day.add(Calendar.DAY_OF_MONTH, 1)) e.scan(day);
        Collections.sort(e.out, new Comparator<Event>() {
            public int compare(Event a, Event b) { return Long.compare(a.when, b.when); }
        });
        if (cache.size() > 30) cache.clear();
        found = Collections.unmodifiableList(e.out);
        cache.put(id, found);
        return found;
    }

    private void scan(Calendar day) {
        long noon = day.getTimeInMillis();
        eclipsesAndMoon(day);
        showers(day);
        pairs(noon);
        planets(noon);
        lineup(noon);
        season(noon);
    }

    // ---- geometry ----

    private static double sep(double[] a, double[] b) {
        double d = (a[0] * b[0] + a[1] * b[1] + a[2] * b[2])
                / Math.sqrt((a[0] * a[0] + a[1] * a[1] + a[2] * a[2]) * (b[0] * b[0] + b[1] * b[1] + b[2] * b[2]));
        return Math.acos(Math.max(-1, Math.min(1, d))) * R2D;
    }

    private double[] body(int b, long t) { return Astro.body(b, t, lat, lon); }

    private double altitude(int b, long t) { return Astro.altitude(Astro.mul(Astro.horizon(t, lat, lon), body(b, t))); }

    private static double wrap(double deg) {
        deg %= 360;
        return deg > 180 ? deg - 360 : deg < -180 ? deg + 360 : deg;
    }

    /** Degrees the Moon is past the given elongation from the Sun. */
    private static double past(long t, double target) {
        double[] m = Astro.moonAt(t), s = Astro.sunAt(t);
        return wrap((Math.atan2(m[1], m[0]) - Math.atan2(s[1], s[0])) * R2D - target);
    }

    /** Moment in [a, b) that the Moon reaches the elongation, or -1. */
    private static long reaches(long a, long b, double target) {
        double x = past(a, target), y = past(b, target);
        if (!(x < 0 && y >= 0)) return -1;
        while (b - a > 60000) {
            long mid = (a + b) / 2;
            if (past(mid, target) < 0) a = mid;
            else b = mid;
        }
        return b;
    }

    // ---- Moon ----

    private void eclipsesAndMoon(Calendar day) {
        long noon = day.getTimeInMillis();
        long full = reaches(noon, noon + DAY, 180);
        if (full > 0) {
            boolean eclipsed = lunarEclipse(noon, full);
            double[] m = Astro.moonAt(full);
            double km = Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]) * 6378.14;
            if (km < 361500) {
                long look = noon + 9 * HOUR;
                add(noon, look, "super", "Supermoon", "A full Moon near its closest to Earth, a bit bigger and brighter than usual.", "p:Moon", true, !eclipsed);
            }
        }
        // a solar eclipse happens in daylight, so it is listed on its own calendar date
        long midnight = noon - 12 * HOUR;
        long fresh = reaches(midnight, midnight + DAY, 0);
        if (fresh > 0) solarEclipse(noon, fresh);
    }

    private boolean lunarEclipse(long noon, long full) {
        double best = 99;
        long at = full;
        for (long t = full - 3 * HOUR; t <= full + 3 * HOUR; t += 120000) {
            double[] s = Astro.sunAt(t);
            double g = sep(Astro.moonAt(t), new double[]{-s[0], -s[1], -s[2]});
            if (g < best) {
                best = g;
                at = t;
            }
        }
        double[] m = Astro.moonAt(at), s = Astro.sunAt(at);
        double r = Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]), au = Math.sqrt(s[0] * s[0] + s[1] * s[1] + s[2] * s[2]);
        double parallax = Math.asin(1 / r) * R2D, moon = Math.asin(0.2725 / r) * R2D, sun = 0.2666 / au;
        double umbra = 1.02 * (parallax + 0.0024 - sun), penumbra = 1.02 * (parallax + 0.0024 + sun);
        double mag = (umbra + moon - best) / (2 * moon);
        if (penumbra + moon - best <= 0) return false;
        boolean up = altitude(1, at) > 0 || altitude(1, at - HOUR) > 0 || altitude(1, at + HOUR) > 0;
        String where = up ? "" : " Not visible from your location.";
        String time = "Deepest " + new SimpleDateFormat("EEE h:mm a", Locale.US).format(new Date(at)) + ".";
        if (mag >= 1) add(noon, at, "lunar", "Total lunar eclipse", "The Moon turns coppery red. " + time + where, "p:Moon", up, true);
        else if (mag > 0.02) add(noon, at, "lunar", "Partial lunar eclipse", "Earth's shadow takes a bite of about " + Math.round(mag * 100) + "% of the Moon. " + time + where, "p:Moon", up, true);
        else add(noon, at, "lunar", "Faint lunar eclipse", "The Moon only dims slightly (penumbral). " + time + where, "p:Moon", up, false);
        return true;
    }

    private void solarEclipse(long noon, long fresh) {
        double closest = 99;
        for (long t = fresh - 4 * HOUR; t <= fresh + 4 * HOUR; t += 600000) closest = Math.min(closest, sep(Astro.moonAt(t), Astro.sunAt(t)));
        if (closest > 1.56) return; // misses Earth altogether
        double deepest = 0;
        long at = -1;
        for (long t = fresh - 5 * HOUR; t <= fresh + 5 * HOUR; t += 120000) {
            double[] m = Astro.moonAt(t), s = Astro.sunAt(t);
            double r = Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]), au = Math.sqrt(s[0] * s[0] + s[1] * s[1] + s[2] * s[2]);
            double sun = 0.2666 / au, moon = Math.asin(0.2725 / r) * R2D * (1 + Math.max(0, Math.sin(altitude(1, t) / R2D)) / r);
            double cover = (sun + moon - sep(body(0, t), body(1, t))) / (2 * sun);
            if (cover > deepest && altitude(0, t) > 0) {
                deepest = cover;
                at = t;
            }
        }
        if (deepest > 0.02)
            add(noon, at, "solar", "Solar eclipse", "The Moon covers about " + Math.min(100, Math.round(deepest * 100)) + "% of the Sun's width, deepest at " + clock(at)
                    + ". Never look at the Sun without certified eclipse glasses.", "p:Sun", true, true);
        else add(noon, fresh, "solar", "Solar eclipse elsewhere", "Seen from another part of the world, not from your location.", "p:Sun", false, false);
    }

    // ---- meteor showers ----

    private void showers(Calendar day) {
        // evening month and day, meteors an hour at best under a perfect sky
        Object[][] list = {{"Quadrantids", 1, 3, 80}, {"Lyrids", 4, 21, 18}, {"Eta Aquariids", 5, 5, 50}, {"Perseids", 8, 12, 100},
                {"Orionids", 10, 21, 20}, {"Leonids", 11, 17, 15}, {"Geminids", 12, 13, 150}, {"Ursids", 12, 22, 10}};
        for (Object[] s : list) {
            if (day.get(Calendar.MONTH) + 1 != (Integer) s[1] || day.get(Calendar.DAY_OF_MONTH) != (Integer) s[2]) continue;
            long noon = day.getTimeInMillis(), look = noon + 14 * HOUR; // 2 AM, usually the best
            long lit = Math.round(Astro.moonLit(look) * 100);
            String moon = lit < 30 ? "The Moon stays out of the way." : lit > 70 ? "A bright Moon will hide the faint ones." : "Some moonlight.";
            int rate = (Integer) s[3];
            add(noon, look, "shower" + s[1], s[0] + " meteor shower", "Peaks about tonight, up to " + rate + " an hour under very dark skies. Best after midnight. " + moon,
                    "x:" + s[0], true, rate >= 50);
        }
    }

    // ---- planets ----

    /** First dark moment of the night starting at noon when every body is up, or -1. */
    private long seen(long noon, int... bodies) {
        for (long t = noon + 4 * HOUR; t <= noon + 20 * HOUR; t += HOUR / 2) {
            if (altitude(0, t) > -7) continue;
            boolean all = true;
            for (int b : bodies) all &= altitude(b, t) > 6;
            if (all) return t;
        }
        return -1;
    }

    private static String partOfNight(long noon, long t) { return t < noon + 10 * HOUR ? "in the evening" : t < noon + 15 * HOUR ? "late at night" : "before dawn"; }

    private void pairs(long noon) {
        long mid = noon + 12 * HOUR;
        for (int i = 1; i <= 6; i++) {
            for (int j = Math.max(2, i + 1); j <= 6; j++) {
                double now = sep(body(i, mid), body(j, mid)), limit = i == 1 ? 6 : 3;
                if (now > limit || sep(body(i, mid - DAY), body(j, mid - DAY)) < now || sep(body(i, mid + DAY), body(j, mid + DAY)) <= now) continue;
                long t = seen(noon, i, j);
                if (t < 0) continue;
                String a = i == 1 ? "the Moon" : Astro.BODIES[i], b = Astro.BODIES[j];
                double apart = sep(body(i, t), body(j, t));
                String title = (i == 1 ? "Moon" : a) + (i == 1 ? " beside " : " meets ") + b;
                add(noon, t, "pair" + i + j, title, "Look for " + a + " and " + b + " about " + Math.max(1, Math.round(apart)) + "° apart "
                        + partOfNight(noon, t) + ", from " + clock(t) + ".", "p:" + b, true, i > 1 && apart < 1.5);
            }
        }
    }

    private double elongation(int b, long t) { return sep(body(0, t), body(b, t)); }

    private void planets(long noon) {
        long mid = noon + 12 * HOUR;
        for (int b : EYE) {
            double now = elongation(b, mid);
            if (now < (b <= 3 ? 16 : 170) || elongation(b, mid - DAY) > now || elongation(b, mid + DAY) >= now) continue;
            String name = Astro.BODIES[b];
            if (b <= 3) {
                double[] s = body(0, mid), p = body(b, mid);
                boolean evening = wrap((Math.atan2(p[1], p[0]) - Math.atan2(s[1], s[0])) * R2D) > 0;
                long t = -1;
                // these two hug the Sun, so look in twilight
                for (long x = noon + 3 * HOUR; x <= noon + 21 * HOUR && t < 0; x += HOUR / 4)
                    if ((x < mid) == evening && altitude(0, x) < -5 && altitude(b, x) > 4) t = x;
                if (t < 0) continue;
                add(noon, t, "far" + b, name + " at its best", "Farthest from the Sun's glare. Look " + (evening ? "west after sunset" : "east before sunrise")
                        + " around " + clock(t) + ".", "p:" + name, true, false);
            } else {
                long t = seen(noon, b);
                if (t >= 0) add(noon, t, "opp" + b, name + " at its brightest", "At opposition: up all night and as close as it gets this year.", "p:" + name, true, true);
            }
        }
    }

    /** How many naked eye planets are up together at dusk or dawn. */
    private int together(long noon, long[] at) {
        int most = 0;
        for (long t = noon + 5 * HOUR; t <= noon + 20 * HOUR; t += HOUR) {
            double sun = altitude(0, t);
            if (sun > -6 || sun < -14) continue;
            int n = 0;
            for (int b : EYE) if (altitude(b, t) > 5) n++;
            if (n > most) {
                most = n;
                at[0] = t;
            }
        }
        return most;
    }

    private void lineup(long noon) {
        long[] at = {0}, unused = {0};
        int n = together(noon, at);
        if (n < 4 || together(noon - DAY, unused) >= n) return;
        add(noon, at[0], "lineup", n + " planets at once", "A planet parade: " + n + " planets you can see without a telescope are up together around " + clock(at[0]) + ".",
                "p:Jupiter", true, true);
    }

    private void season(long noon) {
        long a = noon - 12 * HOUR, b = a + DAY;
        double[] p = Astro.sunAt(a), q = Astro.sunAt(b);
        int from = (int) Math.floor((Math.atan2(p[1], p[0]) * R2D + 360) % 360 / 90), to = (int) Math.floor((Math.atan2(q[1], q[0]) * R2D + 360) % 360 / 90);
        if (from == to) return;
        String[] name = {"March equinox", "June solstice", "September equinox", "December solstice"};
        String[] what = {"Day and night are about equal.", lat >= 0 ? "The longest day of the year." : "The shortest day of the year.",
                "Day and night are about equal.", lat >= 0 ? "The longest night of the year." : "The shortest night of the year."};
        add(noon, noon + 9 * HOUR, "season", name[to], what[to], null, true, false);
    }

    private static String clock(long t) { return new SimpleDateFormat("h:mm a", Locale.US).format(new Date(t)); }

    private void add(long noon, long when, String type, String title, String detail, String key, boolean here, boolean big) {
        out.add(new Event(noon, when, type, title, detail, key, here, big));
    }
}
