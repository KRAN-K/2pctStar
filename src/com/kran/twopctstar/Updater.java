package com.kran.twopctstar;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONException;
import org.json.JSONObject;

/** Reads update.json from the project's GitHub repository. */
public final class Updater {
    static String url = "https://api.github.com/repos/KRAN-K/2pctStar/contents/update.json?ref=main";
    static String apkUrl = "https://api.github.com/repos/KRAN-K/2pctStar/contents/release/2pctStar.apk?ref=main";

    public static final class Release {
        public final int code;
        public final String name, notes;

        Release(int code, String name, String notes) {
            this.code = code;
            this.name = name;
            this.notes = notes;
        }
    }

    /** Connects and checks the answer. The token is optional and only sent to GitHub's API. */
    static HttpURLConnection open(String address, String token) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(20000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept", "application/vnd.github.raw+json");
        c.setRequestProperty("User-Agent", "2pctStar");
        if (!token.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + token);
        int status = c.getResponseCode();
        if (status == 200) return c;
        c.disconnect();
        if (status == 404) throw new IOException(token.isEmpty()
                ? "Nothing found. If the repository is private, add a GitHub key under More."
                : "Nothing found. Check that the key can read the repository and that an update was published.");
        if (status == 401) throw new IOException("GitHub did not accept the key.");
        throw new IOException("GitHub answered with error " + status + ".");
    }

    /** Blocking; call off the main thread. */
    static Release fetch(String token) throws IOException, JSONException {
        HttpURLConnection c = open(url, token);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] b = new byte[4096];
                for (int n; (n = in.read(b)) > 0 && out.size() < 65536; ) out.write(b, 0, n);
            }
            JSONObject j = new JSONObject(out.toString("UTF-8"));
            return new Release(j.getInt("versionCode"), j.getString("versionName"), j.optString("notes"));
        } finally {
            c.disconnect();
        }
    }
}
