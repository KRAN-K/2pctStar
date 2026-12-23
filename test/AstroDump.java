import com.kran.twopctstar.Astro;

/** Prints azimuth and altitude for comparison against a reference: java AstroDump epochMillis lat lon */
public class AstroDump {
    public static void main(String[] a) {
        long ms = Long.parseLong(a[0]);
        double lat = Double.parseDouble(a[1]), lon = Double.parseDouble(a[2]);
        for (int b = 0; b < 9; b++) print(Astro.BODIES[b], Astro.mul(Astro.horizon(ms, lat, lon), Astro.body(b, ms, lat, lon)));
        double[][] s = {{101.2872, -16.7161}, {279.2347, 38.7837}, {37.9545, 89.2641}};
        String[] n = {"Sirius", "Vega", "Polaris"};
        for (int i = 0; i < 3; i++) print(n[i], Astro.mul(Astro.j2000ToHorizon(ms, lat, lon), Astro.vec(s[i][0], s[i][1])));
    }

    static void print(String n, double[] e) { System.out.println(n + " " + Astro.azimuth(e) + " " + Astro.altitude(e)); }
}
