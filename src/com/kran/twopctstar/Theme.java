package com.kran.twopctstar;

/** A complete color set for the sky and the controls. */
public final class Theme {
    public final String name;
    public final int sky, line, conName, starName, ground, horizon, compass, panel, button, accent, text, milky;
    public final boolean red;

    private Theme(String name, boolean red, int... c) {
        this.name = name;
        this.red = red;
        sky = c[0]; line = c[1]; conName = c[2]; starName = c[3]; ground = c[4]; horizon = c[5];
        compass = c[6]; panel = c[7]; button = c[8]; accent = c[9]; text = c[10]; milky = c[11];
    }

    public static final Theme[] ALL = {
        new Theme("Deep Space", false, 0xff03060f, 0x666f9fe8, 0xaa86aef5, 0xffdfe7ff, 0x80140f0a, 0xff4f9e72, 0xff8fe0b0, 0xee101a33, 0xcc16223f, 0xffffd166, 0xffe8eeff, 0xffa8b8ff),
        new Theme("Aurora", false, 0xff02100f, 0x7745e0b0, 0xbb6ff0c8, 0xffe0fff4, 0x8004140f, 0xff39d98a, 0xffa4ffd0, 0xee062a26, 0xcc0d3b34, 0xff9dff6e, 0xffe6fff6, 0xff5fffc0),
        new Theme("Nebula", false, 0xff0d0518, 0x77c084ff, 0xbbd3a6ff, 0xfffbe9ff, 0x80180a1e, 0xffff6fd8, 0xffffa6e6, 0xee240f3b, 0xcc33184f, 0xffff8ad8, 0xfff8eaff, 0xffff8cf0),
        new Theme("Desert Dusk", false, 0xff150a08, 0x77ff9e5e, 0xbbffb787, 0xfffff0e0, 0x902a1608, 0xffff9a3c, 0xffffc27a, 0xee33180f, 0xcc472213, 0xffffd23f, 0xfffff1e3, 0xffffb080),
        new Theme("Star Chart", false, 0xff000000, 0x88ffffff, 0xccbbbbbb, 0xffffffff, 0x80181818, 0xff999999, 0xffdddddd, 0xee161616, 0xcc262626, 0xffffffff, 0xffeeeeee, 0xffcccccc),
        new Theme("Night Vision (red)", true, 0xff000000, 0x88aaaaaa, 0xccbbbbbb, 0xffeeeeee, 0x80101010, 0xff888888, 0xffdddddd, 0xee141414, 0xcc222222, 0xffffffff, 0xffeeeeee, 0xffaaaaaa),
    };

    public static Theme of(Store s) { return ALL[Math.max(0, Math.min(ALL.length - 1, s.p.getInt("theme", 0)))]; }
}
