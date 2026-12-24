package com.kran.twopctstar;

import android.content.Context;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Star, constellation and deep sky catalog. */
public final class Sky {
    public static final int PLANET = 0, STAR = 1, CONSTELLATION = 2, DEEP = 3, SHOWER = 4;

    public static final class Obj {
        public String key, name, label, sub = "";
        public String con = ""; // for stars, the constellation's short name
        public int type, body = -1;
        public double mag, bv;
        public double[] eq; // J2000 unit vector, null for solar system bodies
        public int from, to; // meteor shower season as month * 100 + day

        public boolean inSeason(long ms) {
            if (type != SHOWER) return true;
            java.util.Calendar c = java.util.Calendar.getInstance();
            c.setTimeInMillis(ms);
            int d = (c.get(java.util.Calendar.MONTH) + 1) * 100 + c.get(java.util.Calendar.DAY_OF_MONTH);
            return from <= to ? d >= from && d <= to : d >= from || d <= to;
        }

        public double[] enu(long ms, double lat, double lon) {
            if (body >= 0) return Astro.mul(Astro.horizon(ms, lat, lon), Astro.body(body, ms, lat, lon));
            return Astro.mul(Astro.j2000ToHorizon(ms, lat, lon), eq);
        }
    }

    public final List<Obj> all = new ArrayList<>(), planets = new ArrayList<>(), stars = new ArrayList<>(), cons = new ArrayList<>(), deep = new ArrayList<>(), showers = new ArrayList<>();
    public final Map<String, Obj> byKey = new HashMap<>();
    public final List<double[][]> lines = new ArrayList<>();
    public final List<String> lineCon = new ArrayList<>();
    public final List<double[]> milky = new ArrayList<>(); // x, y, z, radius degrees, strength

    private static Sky instance;

    public static synchronized Sky get(Context c) {
        if (instance == null) instance = new Sky(c.getApplicationContext());
        return instance;
    }

    private static List<String[]> read(Context c, String file) {
        List<String[]> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open(file), "UTF-8"))) {
            for (String s; (s = r.readLine()) != null; ) out.add(s.split("\t", -1));
        } catch (IOException e) {
            throw new IllegalStateException(file, e);
        }
        return out;
    }

    private Obj add(List<Obj> list, String key, String name, int type, double mag) {
        Obj o = new Obj();
        o.key = key;
        o.name = o.label = name;
        o.type = type;
        o.mag = mag;
        list.add(o);
        all.add(o);
        byKey.put(key, o);
        return o;
    }

    private Sky(Context c) {
        double[] mags = {-26, -12, 0, -4, 0.5, -2.2, 0.8, 5.7, 7.8};
        for (int i = 0; i < Astro.BODIES.length; i++) {
            Obj o = add(planets, "p:" + Astro.BODIES[i], Astro.BODIES[i], PLANET, mags[i]);
            o.body = i;
            o.sub = i == 0 ? "Our star" : i == 1 ? "Earth's Moon" : "Planet";
        }
        Map<String, String> conNames = new HashMap<>();
        for (String[] f : read(c, "constellations.tsv")) {
            // Serpens comes in two halves that share one id
            String key = "c:" + f[0] + (byKey.containsKey("c:" + f[0]) ? "2" : "");
            Obj o = add(cons, key, f[3], CONSTELLATION, 3);
            o.eq = Astro.vec(Double.parseDouble(f[1]), Double.parseDouble(f[2]));
            o.sub = "Constellation";
            conNames.put(f[0], f[3]);
        }
        for (String[] f : read(c, "stars.tsv")) {
            String proper = f[5];
            Obj o = add(stars, "s:" + f[0], proper.isEmpty() ? f[6] : proper, STAR, Double.parseDouble(f[3]));
            o.label = proper.isEmpty() ? "" : proper;
            o.eq = Astro.vec(Double.parseDouble(f[1]), Double.parseDouble(f[2]));
            o.bv = Double.parseDouble(f[4]);
            String[] d = f[6].split(" ");
            o.con = d[d.length - 1];
            String con = conNames.get(d[d.length - 1]);
            o.sub = "Star" + (con == null ? "" : " in " + con) + (proper.isEmpty() ? "" : " (" + f[6] + ")");
        }
        for (String[] f : read(c, "lines.tsv")) {
            String[] p = f[1].split(" ");
            double[][] v = new double[p.length][];
            for (int i = 0; i < p.length; i++) {
                String[] xy = p[i].split(",");
                v[i] = Astro.vec(Double.parseDouble(xy[0]), Double.parseDouble(xy[1]));
            }
            lines.add(v);
            lineCon.add(f[0]);
        }
        for (String[] f : read(c, "messier.tsv")) {
            boolean named = !f[4].isEmpty();
            Obj o = add(deep, "m:" + f[0], named ? f[4] + " (" + f[0] + ")" : f[0], DEEP, Double.parseDouble(f[3]));
            o.label = named ? f[4] : f[0];
            o.eq = Astro.vec(Double.parseDouble(f[1]), Double.parseDouble(f[2]));
            o.sub = "Deep sky object";
        }
        String[][] met = {{"Quadrantids", "230", "49", "1228", "112", "Jan 3"}, {"Lyrids", "271", "34", "414", "430", "Apr 22"},
                {"Eta Aquariids", "338", "-1", "419", "528", "May 6"}, {"Perseids", "48", "58", "717", "824", "Aug 12"},
                {"Orionids", "95", "16", "1002", "1107", "Oct 21"}, {"Leonids", "152", "22", "1106", "1130", "Nov 17"},
                {"Geminids", "112", "33", "1204", "1217", "Dec 14"}, {"Ursids", "217", "76", "1217", "1226", "Dec 22"}};
        for (String[] f : met) {
            Obj o = add(showers, "x:" + f[0], f[0] + " meteors", SHOWER, 2);
            o.eq = Astro.vec(Double.parseDouble(f[1]), Double.parseDouble(f[2]));
            o.from = Integer.parseInt(f[3]);
            o.to = Integer.parseInt(f[4]);
            o.sub = "Meteor shower, peaks about " + f[5];
        }
        milkyWay();
    }

    /** Soft cloud band along the galactic plane, brighter toward the galactic center. */
    private void milkyWay() {
        double[] m = {-0.054875, -0.873437, -0.483835, 0.494109, -0.444830, 0.746982, -0.867666, -0.198076, 0.455984};
        double[] t = {m[0], m[3], m[6], m[1], m[4], m[7], m[2], m[5], m[8]};
        java.util.Random r = new java.util.Random(7);
        for (int i = 0; i < 420; i++) {
            double l = i * 360.0 / 420, core = Math.max(0, Math.cos(l * Astro.D2R));
            double b = r.nextGaussian() * (2.5 + 4 * core * core);
            double[] v = Astro.mul(t, Astro.vec(l, b));
            milky.add(new double[]{v[0], v[1], v[2], 4 + r.nextDouble() * 4 + 4 * core * core, 0.35 + 0.65 * core * core});
        }
    }
}
