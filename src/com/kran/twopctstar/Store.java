package com.kran.twopctstar;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

/** Saved settings and favorites. */
public final class Store {
    public final SharedPreferences p;

    public Store(Context c) { p = c.getSharedPreferences("star", Context.MODE_PRIVATE); }

    // Pocatello, Idaho until the phone reports a location
    public double lat() { return p.getFloat("lat", 42.8713f); }
    public double lon() { return p.getFloat("lon", -112.4455f); }
    public double elevation() { return p.getFloat("elev", 1360f); }
    public String place() { return p.getString("place", "Pocatello (default)"); }

    public void setPlace(double lat, double lon, double elev, String label) {
        p.edit().putFloat("lat", (float) lat).putFloat("lon", (float) lon).putFloat("elev", (float) elev).putString("place", label).apply();
    }

    public boolean on(String k) { return p.getBoolean(k, true); }
    public void set(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }

    public Set<String> favorites() { return new HashSet<>(p.getStringSet("favs", new HashSet<String>())); }
    public boolean isFavorite(String key) { return favorites().contains(key); }

    public void toggleFavorite(String key) {
        Set<String> s = favorites();
        if (!s.remove(key)) s.add(key);
        p.edit().putStringSet("favs", s).remove("told:" + key).apply();
    }

    public int minAlt() { return p.getInt("minAlt", 15); }

    /** Which quarters of the horizon are clear: N, E, S, W. */
    public boolean dir(int i) { return p.getBoolean("dir" + i, true); }
}
