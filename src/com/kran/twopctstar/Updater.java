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
    /** Opened in the browser; works for a private repository when the browser is signed in to GitHub. */
    static final String DOWNLOAD = "https://github.com/KRAN-K/2pctStar/raw/main/release/2pctStar.apk";

    public static final class Release {
        public final int code;
        public final String name, notes;

        Release(int code, String name, String notes) {
            this.code = code;
            this.name = name;
            this.notes = notes;
        }
    }

    /** Blocking; call off the main thread. The token is optional and only sent to the address above. */
    static Release fetch(String token) throws IOException, JSONException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Accept", "application/vnd.github.raw+json");
            c.setRequestProperty("User-Agent", "2pctStar");
            if (!token.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + token);
            int status = c.getResponseCode();
            if (status == 404) throw new IOException(token.isEmpty()
                    ? "Nothing found. If the repository is private, add a GitHub key under More."
                    : "Nothing found. Check that the key can read the repository and that an update was published.");
            if (status == 401) throw new IOException("GitHub did not accept the key.");
            if (status != 200) throw new IOException("GitHub answered with error " + status + ".");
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
