package com.kran.twopctstar;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;

/** The painted figure for each constellation, pinned to three of its stars. Also their stories. */
final class ConArt {
    static final class Figure {
        final Bitmap picture;
        /** Grid of sky directions, (N + 1) by (N + 1), row by row. */
        final double[][] at;

        Figure(Bitmap picture, double[][] at) {
            this.picture = picture;
            this.at = at;
        }
    }

    static final int N = 14;
    private final Context context;
    private final Map<String, String[]> rows = new HashMap<>();
    private Map<String, String> stories;
    private String shown;
    private Figure figure;

    ConArt(Context c) {
        context = c;
        for (String[] f : read("art.tsv")) rows.put(f[0], f);
    }

    private java.util.List<String[]> read(String asset) {
        java.util.List<String[]> out = new java.util.ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(context.getAssets().open(asset), "UTF-8"))) {
            for (String line; (line = r.readLine()) != null; )
                if (!line.isEmpty()) out.add(line.split("\t", -1));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return out;
    }

    String story(String id) {
        if (stories == null) {
            stories = new HashMap<>();
            for (String[] f : read("bios.tsv")) stories.put(f[0], f[1]);
        }
        return stories.get(id);
    }

    /** Null when there is no picture. Only the latest one is kept in memory. */
    Figure figure(String id) {
        if (id.equals(shown)) return figure;
        shown = id;
        figure = null;
        String[] f = rows.get(id);
        if (f == null) return null;
        // each anchor: where on the picture (0 to 1), and which point of the sky
        String[] anchors = f[2].split(",");
        double[][] m = new double[3][];
        double[][] sky = new double[3][];
        for (int i = 0; i < 3; i++) {
            String[] p = anchors[i].split(" ");
            m[i] = new double[]{Double.parseDouble(p[0]), Double.parseDouble(p[1]), 1};
            sky[i] = Astro.vec(Double.parseDouble(p[2]), Double.parseDouble(p[3]));
        }
        double[][] at = new double[(N + 1) * (N + 1)][3];
        double det = det(m[0], m[1], m[2]);
        if (Math.abs(det) < 1e-9) return null;
        for (int row = 0; row <= N; row++)
            for (int col = 0; col <= N; col++) {
                double[] q = {(double) col / N, (double) row / N, 1};
                double a = det(q, m[1], m[2]) / det, b = det(m[0], q, m[2]) / det, c = det(m[0], m[1], q) / det;
                double[] v = at[row * (N + 1) + col];
                for (int j = 0; j < 3; j++) v[j] = a * sky[0][j] + b * sky[1][j] + c * sky[2][j];
                double len = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
                for (int j = 0; j < 3; j++) v[j] /= len;
            }
        try (InputStream in = context.getAssets().open("art/" + f[1] + ".webp")) {
            figure = new Figure(glowing(BitmapFactory.decodeStream(in)), at);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return figure;
    }

    /** The grey painting on black becomes pale light on nothing: brightness turns into how solid it is. */
    private static Bitmap glowing(Bitmap grey) {
        int w = grey.getWidth(), h = grey.getHeight();
        int[] px = new int[w * h];
        grey.getPixels(px, 0, w, 0, 0, w, h);
        for (int i = 0; i < px.length; i++) {
            int l = px[i] & 255;
            int a = Math.min(255, l * 5 / 2), v = Math.min(255, 20 + l * 3 / 2);
            px[i] = a << 24 | v * 14 / 16 << 16 | v * 15 / 16 << 8 | v; // moonlit blue-silver
        }
        grey.recycle();
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
    }

    private static double det(double[] a, double[] b, double[] c) {
        return a[0] * (b[1] * c[2] - b[2] * c[1]) - b[0] * (a[1] * c[2] - a[2] * c[1]) + c[0] * (a[1] * b[2] - a[2] * b[1]);
    }
}
