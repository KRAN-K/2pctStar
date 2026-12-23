package com.kran.twopctstar;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity implements SensorEventListener, LocationListener, SkyView.Listener {
    private Sky sky;
    private Store store;
    private Theme theme;
    private long eventAt;
    private TextView updatePill;
    private Updater.Release update;
    private String eventKey = "", eventText = "";
    private SkyView view;
    private FrameLayout root;
    private TextView status, cardTitle, cardText, timeText;
    private LinearLayout card, timeBar;
    private Button favButton, motionButton;
    private SeekBar time;
    private SensorManager sensors;
    private boolean compassWeak;
    private float dp;
    private final float[] rot = new float[9];
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateStatus();
            handler.postDelayed(this, 500);
        }
    };

    private int px(float v) { return Math.round(v * dp); }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        dp = getResources().getDisplayMetrics().density;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        sky = Sky.get(this);
        store = new Store(this);
        theme = Theme.of(store);
        sensors = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        buildUi();
        if (!hasRotationSensor()) {
            view.motion = false;
            onManual();
        }
        ask();
        openFrom(getIntent());
    }

    private GradientDrawable box(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius * dp);
        return g;
    }

    private TextView label(float size, int color) {
        TextView t = new TextView(this);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private Button button(String s, final Runnable action) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(theme.text);
        b.setBackground(box(theme.button, 14));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(px(2), px(6), px(2), px(6));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { action.run(); }
        });
        return b;
    }

    private static LinearLayout.LayoutParams weighted(int margin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        p.setMargins(margin, 0, margin, 0);
        return p;
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(theme.sky);
        view = new SkyView(this, sky, store);
        view.listener = this;
        root.addView(view);

        status = label(13, theme.text);
        status.setGravity(Gravity.CENTER);
        status.setBackground(box(theme.panel & 0x99ffffff, 12));
        status.setPadding(px(12), px(6), px(12), px(6));
        FrameLayout.LayoutParams top = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        top.topMargin = px(8);
        root.addView(status, top);

        // deliberately small: a chip under the status box, never a popup
        updatePill = label(12, theme.accent);
        updatePill.setBackground(box(theme.panel, 12));
        updatePill.setPadding(px(12), px(6), px(12), px(6));
        updatePill.setVisibility(View.GONE);
        updatePill.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { offerUpdate(); }
        });
        FrameLayout.LayoutParams under = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        under.topMargin = px(70);
        under.rightMargin = px(8);
        root.addView(updatePill, under);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(px(6), 0, px(6), px(8));

        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(box(theme.panel, 18));
        card.setPadding(px(16), px(12), px(16), px(10));
        card.addView(cardTitle = label(20, theme.accent));
        card.addView(cardText = label(13, theme.text));
        LinearLayout actions = new LinearLayout(this);
        actions.setPadding(0, px(8), 0, 0);
        actions.addView(favButton = button("☆ Favorite", new Runnable() {
            public void run() { toggleFavorite(); }
        }), weighted(px(3)));
        actions.addView(button("➜ Guide me", new Runnable() {
            public void run() { guide(view.selected); }
        }), weighted(px(3)));
        actions.addView(button("✕ Close", new Runnable() {
            public void run() { closeCard(); }
        }), weighted(px(3)));
        card.addView(actions);
        card.setVisibility(View.GONE);
        bottom.addView(card);

        timeBar = new LinearLayout(this);
        timeBar.setOrientation(LinearLayout.VERTICAL);
        timeBar.setBackground(box(theme.panel, 18));
        timeBar.setPadding(px(10), px(8), px(10), px(8));
        timeText = label(14, theme.accent);
        timeText.setGravity(Gravity.CENTER);
        timeBar.addView(timeText);
        time = new SeekBar(this);
        time.setMax(192); // -24h to +24h in 15 minute steps
        time.setProgress(96);
        time.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (user) view.timeOffset = (v - 96) * 900000L;
                updateStatus();
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        timeBar.addView(time);
        timeBar.addView(button("Back to now", new Runnable() {
            public void run() {
                view.timeOffset = 0;
                time.setProgress(96);
                timeBar.setVisibility(View.GONE);
            }
        }));
        timeBar.setVisibility(View.GONE);
        bottom.addView(timeBar);

        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(0, px(6), 0, 0);
        bar.addView(button("🔍\nFind", new Runnable() {
            public void run() { find(); }
        }), weighted(px(2)));
        bar.addView(button("🌙\nTonight", new Runnable() {
            public void run() { tonight(); }
        }), weighted(px(2)));
        bar.addView(button("★\nFavorites", new Runnable() {
            public void run() { favorites(); }
        }), weighted(px(2)));
        bar.addView(button("⏱\nTime", new Runnable() {
            public void run() { timeBar.setVisibility(timeBar.getVisibility() == View.GONE ? View.VISIBLE : View.GONE); }
        }), weighted(px(2)));
        bar.addView(motionButton = button("🧭\nMotion ✓", new Runnable() {
            public void run() { toggleMotion(); }
        }), weighted(px(2)));
        bar.addView(button("⚙\nMore", new Runnable() {
            public void run() { settings(); }
        }), weighted(px(2)));
        bottom.addView(bar);
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(root);
        applyNight();
    }

    private void applyNight() {
        if (theme.red) {
            Paint red = new Paint();
            red.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                    .5f, .5f, .3f, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0})));
            root.setLayerType(View.LAYER_TYPE_HARDWARE, red);
        } else root.setLayerType(View.LAYER_TYPE_NONE, null);
    }

    private boolean hasRotationSensor() {
        return sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null || sensors.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR) != null;
    }

    private void ask() {
        List<String> need = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.ACCESS_COARSE_LOCATION);
            need.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
            need.add("android.permission.POST_NOTIFICATIONS");
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 1);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        startLocation();
        reschedule();
    }

    private void startLocation() {
        if (store.p.getBoolean("manualPlace", false)) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        for (String provider : lm.getProviders(true)) {
            try {
                Location last = lm.getLastKnownLocation(provider);
                if (last != null) onLocationChanged(last);
                if (!LocationManager.PASSIVE_PROVIDER.equals(provider)) lm.requestLocationUpdates(provider, 60000, 500, this);
            } catch (SecurityException ignored) {
                // approximate location only: GPS is refused, the network provider still works
            }
        }
    }

    @Override
    public void onLocationChanged(Location l) {
        store.setPlace(l.getLatitude(), l.getLongitude(), l.hasAltitude() ? l.getAltitude() : store.elevation(),
                String.format(Locale.US, "%.2f, %.2f", l.getLatitude(), l.getLongitude()));
    }

    @Override public void onStatusChanged(String p, int s, Bundle b) { }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { }

    @Override
    protected void onResume() {
        super.onResume();
        Sensor s = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (s == null) s = sensors.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR);
        if (s != null) sensors.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME);
        Sensor mag = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        if (mag != null) sensors.registerListener(this, mag, SensorManager.SENSOR_DELAY_UI);
        startLocation();
        view.refresh();
        handler.post(tick);
        reschedule();
        autoCheck();
    }

    @Override
    protected void onPause() {
        super.onPause();
        sensors.unregisterListener(this);
        ((LocationManager) getSystemService(Context.LOCATION_SERVICE)).removeUpdates(this);
        handler.removeCallbacks(tick);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) return;
        SensorManager.getRotationMatrixFromVector(rot, e.values);
        GeomagneticField g = new GeomagneticField((float) store.lat(), (float) store.lon(), (float) store.elevation(), System.currentTimeMillis());
        view.setRotation(rot, g.getDeclination() + store.p.getInt("nudge", 0));
    }

    @Override
    public void onAccuracyChanged(Sensor s, int accuracy) {
        if (s.getType() == Sensor.TYPE_MAGNETIC_FIELD) compassWeak = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW;
    }

    private int versionCode() {
        try {
            return (int) getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    /** At most once a day, and silent unless there is something newer. */
    private void autoCheck() {
        showPill();
        long now = System.currentTimeMillis();
        if (!store.on("autoUpdate") || now - store.p.getLong("checked", 0) < 86400000L) return;
        checkForUpdate(false);
    }

    private void checkForUpdate(final boolean asked) {
        final String token = store.p.getString("token", "");
        new Thread() {
            @Override
            public void run() {
                Updater.Release found = null;
                String problem = null;
                try {
                    found = Updater.fetch(token);
                } catch (java.io.IOException e) {
                    problem = e.getMessage();
                } catch (org.json.JSONException e) {
                    problem = "The update file on GitHub could not be read.";
                }
                final Updater.Release r = found;
                final String why = problem;
                handler.post(new Runnable() {
                    public void run() { checked(r, why, asked); }
                });
            }
        }.start();
    }

    private void checked(Updater.Release r, String problem, boolean asked) {
        if (isFinishing() || isDestroyed()) return;
        if (r == null) {
            if (asked) toast("Could not check for updates. " + (problem == null ? "Are you online?" : problem));
            return;
        }
        store.p.edit().putLong("checked", System.currentTimeMillis())
                .putInt("newCode", r.code).putString("newName", r.name).putString("newNotes", r.notes).apply();
        if (asked) store.p.edit().remove("skipped").apply();
        showPill();
        if (!asked) return;
        if (r.code > versionCode()) offerUpdate();
        else toast("You have the latest version (" + versionName() + ")");
    }

    private void showPill() {
        int code = store.p.getInt("newCode", 0);
        boolean show = code > versionCode() && code != store.p.getInt("skipped", 0);
        update = show ? new Updater.Release(code, store.p.getString("newName", ""), store.p.getString("newNotes", "")) : null;
        if (show) updatePill.setText("⬆ Update " + update.name);
        updatePill.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void offerUpdate() {
        if (update == null) return;
        final int code = update.code;
        new AlertDialog.Builder(this).setTitle("Version " + update.name + " is available")
                .setMessage((update.notes.isEmpty() ? "" : update.notes + "\n\n") + "Download opens your browser. Then open the file to install it.")
                .setPositiveButton("Download", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Updater.DOWNLOAD)));
                        } catch (android.content.ActivityNotFoundException e) {
                            toast("No browser found on this device");
                        }
                    }
                })
                .setNegativeButton("Later", null)
                .setNeutralButton("Skip this one", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        store.p.edit().putInt("skipped", code).apply();
                        showPill();
                    }
                }).show();
    }

    private void chooseToken() {
        final EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        in.setHint(store.p.getString("token", "").isEmpty() ? "Paste a read-only GitHub key" : "A key is saved. Paste to replace it");
        new AlertDialog.Builder(this).setTitle("GitHub key (private repository only)").setView(in)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String t = in.getText().toString().trim();
                        if (!t.isEmpty()) {
                            store.p.edit().putString("token", t).apply();
                            checkForUpdate(true);
                        }
                    }
                })
                .setNeutralButton("Remove key", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { store.p.edit().remove("token").apply(); }
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void reschedule() {
        final Context app = getApplicationContext();
        new Thread() {
            @Override
            public void run() { Alerts.check(app); }
        }.start();
    }

    private String clock(long ms) { return new SimpleDateFormat("EEE h:mm a", Locale.US).format(new Date(ms)); }

    private void updateStatus() {
        String s = String.format(Locale.US, "%s %.0f°  •  %.0f° up\n%s", Astro.compass(view.viewAz()), view.viewAz(), view.viewAlt(), store.place());
        if (view.timeOffset != 0) s += "  •  " + clock(view.now());
        if (view.motion && compassWeak) s += "\nWave the phone in a figure 8 to fix the compass";
        status.setText(s);
        timeText.setText(view.timeOffset == 0 ? "Now — slide to travel in time" : clock(view.now()));
        if (view.selected != null) describe(view.selected);
    }

    private void describe(Sky.Obj o) {
        double[] e = o.enu(view.now(), store.lat(), store.lon());
        double a = Astro.altitude(e), z = Astro.azimuth(e);
        StringBuilder s = new StringBuilder(o.sub);
        if (o.type == Sky.STAR || o.type == Sky.DEEP) s.append(String.format(Locale.US, "  •  magnitude %.1f", o.mag));
        if (o.body == 1) s.append("  •  ").append(phase(view.now()));
        s.append(a >= 0 ? "\nUp now: " : "\nBelow the horizon: ").append(Astro.compass(z)).append(", ").append(Math.round(a)).append("° altitude");
        s.append(event(o, a >= 0));
        cardTitle.setText(o.name);
        cardText.setText(s);
        favButton.setText(store.isFavorite(o.key) ? "★ Favorited" : "☆ Favorite");
    }

    private static String phase(long ms) {
        double lit = Astro.moonLit(ms);
        boolean waxing = Astro.moonLit(ms + 3600000) > lit;
        int pct = (int) Math.round(lit * 100);
        String n = pct <= 2 ? "New Moon" : pct >= 98 ? "Full Moon" : Math.abs(pct - 50) <= 4 ? (waxing ? "First quarter" : "Last quarter")
                : (waxing ? "Waxing " : "Waning ") + (pct < 50 ? "crescent" : "gibbous");
        return n + ", " + pct + "% lit";
    }

    private String event(Sky.Obj o, boolean up) {
        long now = view.now();
        if (!o.key.equals(eventKey) || Math.abs(now - eventAt) > 60000) {
            long t = Visibility.crossing(o, now, store.lat(), store.lon());
            eventText = t < 0 ? (up ? "\nStays up all day" : "\nDoes not rise in the next day") : (up ? "\nSets about " : "\nRises about ") + clock(t);
            if (!o.inSeason(now)) eventText += "\nNot active on this date";
            eventKey = o.key;
            eventAt = now;
        }
        return eventText;
    }

    @Override
    public void onTap(Sky.Obj o) {
        if (o == null) closeCard();
        else {
            view.selected = o;
            card.setVisibility(View.VISIBLE);
            describe(o);
        }
    }

    @Override
    public void onManual() {
        motionButton.setText("🧭\nMotion ✕");
    }

    private void closeCard() {
        view.selected = null;
        view.target = null;
        card.setVisibility(View.GONE);
    }

    private void toggleMotion() {
        if (!view.motion && !hasRotationSensor()) {
            toast("This device has no compass sensor. Drag to look around.");
            return;
        }
        view.motion = !view.motion;
        if (!view.motion) view.setManual(view.viewAz(), view.viewAlt());
        motionButton.setText(view.motion ? "🧭\nMotion ✓" : "🧭\nMotion ✕");
    }

    private void toggleFavorite() {
        if (view.selected == null) return;
        store.toggleFavorite(view.selected.key);
        view.refresh();
        describe(view.selected);
        if (store.isFavorite(view.selected.key)) {
            ask();
            if (view.selected.body != 0) toast("You'll be notified when " + view.selected.name + " is in view");
        }
        reschedule();
    }

    private void guide(Sky.Obj o) {
        if (o == null) return;
        onTap(o);
        view.target = o;
        if (!view.motion) view.lookAt(o);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private String upNow(Sky.Obj o) {
        double[] e = o.enu(view.now(), store.lat(), store.lon());
        double a = Astro.altitude(e);
        return a >= 0 ? "up " + Math.round(a) + "° " + Astro.compass(Astro.azimuth(e)) : "below horizon";
    }

    /** A tappable two line list; picking a row guides you to it. */
    private AlertDialog list(String title, final List<Sky.Obj> items, List<String> lines, View header) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(12), px(4), px(12), 0);
        if (header != null) box.addView(header);
        ListView lv = new ListView(this);
        lv.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, lines));
        box.addView(lv);
        final AlertDialog d = new AlertDialog.Builder(this).setTitle(title).setView(box).setNegativeButton("Close", null).create();
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> a, View v, int pos, long id) {
                d.dismiss();
                guide(items.get(pos));
            }
        });
        d.show();
        return d;
    }

    private void find() {
        final List<Sky.Obj> pool = new ArrayList<>(sky.all), shown = new ArrayList<>();
        Collections.sort(pool, new Comparator<Sky.Obj>() {
            public int compare(Sky.Obj a, Sky.Obj b) {
                if ((a.type == Sky.PLANET) != (b.type == Sky.PLANET)) return a.type == Sky.PLANET ? -1 : 1;
                return Double.compare(a.mag, b.mag);
            }
        });
        final ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<String>());
        final Runnable[] filter = new Runnable[1];
        final EditText in = new EditText(this);
        in.setHint("Star, planet, constellation, M31…");
        in.setSingleLine();
        filter[0] = new Runnable() {
            public void run() {
                String q = in.getText().toString().trim().toLowerCase(Locale.ROOT);
                shown.clear();
                ad.clear();
                for (Sky.Obj o : pool) {
                    if (shown.size() >= 60) break;
                    if (!q.isEmpty() && !o.name.toLowerCase(Locale.ROOT).contains(q)) continue;
                    shown.add(o);
                    ad.add(o.name + "\n" + o.sub);
                }
            }
        };
        in.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { filter[0].run(); }
            public void afterTextChanged(Editable s) { }
        });
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(16), px(4), px(16), 0);
        box.addView(in);
        ListView lv = new ListView(this);
        lv.setAdapter(ad);
        box.addView(lv);
        filter[0].run();
        final AlertDialog d = new AlertDialog.Builder(this).setTitle("Find in the sky").setView(box).setNegativeButton("Close", null).create();
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> a, View v, int pos, long id) {
                d.dismiss();
                guide(shown.get(pos));
            }
        });
        d.show();
    }

    private void tonight() {
        List<Sky.Obj> items = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        long now = view.now();
        boolean[] dirs = Alerts.dirs(store);
        List<Sky.Obj> pool = new ArrayList<>(sky.showers);
        pool.addAll(sky.planets.subList(1, 9));
        for (Sky.Obj o : sky.stars) if (o.mag < 1.3) pool.add(o);
        for (Sky.Obj o : sky.deep) if (o.mag < 5) pool.add(o);
        for (Sky.Obj o : pool) {
            long t = Visibility.next(o, now, 18, store.lat(), store.lon(), 10, dirs);
            if (t < 0) continue;
            items.add(o);
            lines.add(o.name + "\n" + (t == now ? "Visible now, " + upNow(o) : "From about " + clock(t)));
        }
        list("Coming up in the next 18 hours", items, lines, null);
    }

    private void favorites() {
        List<Sky.Obj> items = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        for (String key : store.favorites()) {
            Sky.Obj o = sky.byKey.get(key);
            if (o != null) items.add(o);
        }
        Collections.sort(items, new Comparator<Sky.Obj>() {
            public int compare(Sky.Obj a, Sky.Obj b) { return a.name.compareTo(b.name); }
        });
        for (Sky.Obj o : items) {
            long now = System.currentTimeMillis(), t = Visibility.next(o, now, 48, store.lat(), store.lon(), store.minAlt(), Alerts.dirs(store));
            String when = t < 0 ? "not visible in the next 2 days" : t == now ? "in view now" : "next in view " + clock(t);
            lines.add("★ " + o.name + "\n" + when);
        }
        if (items.isEmpty()) toast("No favorites yet. Tap a star, planet or constellation name, then ☆ Favorite.");
        else list("Favorites", items, lines, null);
    }

    private void settings() {
        String[] items = {"Theme: " + theme.name, "What to show", "Sky conditions", "Notifications: minimum height (" + store.minAlt() + "°)",
                "Notifications: directions I can see", "Set my location by hand", "Use phone location",
                "Compass nudge: " + store.p.getInt("nudge", 0) + "°", "Send a test notification", "Check for updates",
                "Check automatically: " + (store.on("autoUpdate") ? "on" : "off"), "GitHub key for updates", "About"};
        new AlertDialog.Builder(this).setTitle("More").setItems(items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int i) {
                if (i == 0) chooseTheme();
                else if (i == 1) chooseShown();
                else if (i == 2) chooseSky();
                else if (i == 3) chooseAlt();
                else if (i == 4) chooseDirs();
                else if (i == 5) choosePlace();
                else if (i == 6) {
                    store.set("manualPlace", false);
                    ask();
                    startLocation();
                } else if (i == 7) chooseNudge();
                else if (i == 8) {
                    ask();
                    Alerts.notify(MainActivity.this, 1, "★ Test from 2% Star", "Notifications are working.", "p:Moon");
                } else if (i == 9) checkForUpdate(true);
                else if (i == 10) store.set("autoUpdate", !store.on("autoUpdate"));
                else if (i == 11) chooseToken();
                else about();
            }
        }).show();
    }

    private void chooseTheme() {
        String[] names = new String[Theme.ALL.length];
        for (int i = 0; i < names.length; i++) names[i] = Theme.ALL[i].name;
        new AlertDialog.Builder(this).setTitle("Theme").setSingleChoiceItems(names, store.p.getInt("theme", 0), new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int i) {
                store.p.edit().putInt("theme", i).apply();
                d.dismiss();
                recreate();
            }
        }).show();
    }

    private void chooseShown() {
        final String[] keys = {"lines", "names", "milky", "ground", "deep", "meteors", "alerts"};
        String[] names = {"Constellation lines", "Names", "Milky Way", "Shade the ground", "Deep sky objects", "Shooting stars", "Favorite notifications"};
        boolean[] on = new boolean[keys.length];
        for (int i = 0; i < keys.length; i++) on[i] = store.on(keys[i]);
        new AlertDialog.Builder(this).setTitle("What to show")
                .setMultiChoiceItems(names, on, new DialogInterface.OnMultiChoiceClickListener() {
                    public void onClick(DialogInterface d, int i, boolean v) {
                        store.set(keys[i], v);
                        view.refresh();
                        reschedule();
                    }
                }).setPositiveButton("Done", null).show();
    }

    private void chooseSky() {
        new AlertDialog.Builder(this).setTitle("Show the stars I would see from")
                .setSingleChoiceItems(new String[]{"A dark site (all stars)", "A town or suburb", "A bright city"}, store.p.getInt("skyQuality", 0), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int i) {
                        store.p.edit().putInt("skyQuality", i).apply();
                        view.refresh();
                        d.dismiss();
                    }
                }).show();
    }

    private void chooseAlt() {
        final int[] v = {5, 10, 15, 25, 40};
        new AlertDialog.Builder(this).setTitle("Height needed to clear trees and buildings")
                .setItems(new String[]{"5°", "10°", "15°", "25°", "40°"}, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int i) {
                        store.p.edit().putInt("minAlt", v[i]).apply();
                        reschedule();
                    }
                }).show();
    }

    private void chooseDirs() {
        boolean[] on = Alerts.dirs(store);
        new AlertDialog.Builder(this).setTitle("Clear view toward")
                .setMultiChoiceItems(new String[]{"North", "East", "South", "West"}, on, new DialogInterface.OnMultiChoiceClickListener() {
                    public void onClick(DialogInterface d, int i, boolean v) {
                        store.set("dir" + i, v);
                        reschedule();
                    }
                }).setPositiveButton("Done", null).show();
    }

    private void choosePlace() {
        final EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_TEXT);
        in.setText(String.format(Locale.US, "%.4f, %.4f", store.lat(), store.lon()));
        new AlertDialog.Builder(this).setTitle("Latitude, longitude").setView(in).setPositiveButton("Save", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                try {
                    String[] p = in.getText().toString().split(",");
                    double lat = Double.parseDouble(p[0].trim()), lon = Double.parseDouble(p[1].trim());
                    if (Math.abs(lat) > 90 || Math.abs(lon) > 180) throw new NumberFormatException();
                    store.set("manualPlace", true);
                    store.setPlace(lat, lon, store.elevation(), String.format(Locale.US, "%.2f, %.2f (set)", lat, lon));
                    view.refresh();
                    reschedule();
                } catch (RuntimeException e) {
                    toast("Use two numbers like 42.87, -112.45");
                }
            }
        }).setNegativeButton("Cancel", null).show();
    }

    private void chooseNudge() {
        final int[] v = {-10, -5, -2, 0, 2, 5, 10};
        new AlertDialog.Builder(this).setTitle("Add to the compass heading if stars look sideways")
                .setItems(new String[]{"-10°", "-5°", "-2°", "Reset to 0°", "+2°", "+5°", "+10°"}, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int i) {
                        store.p.edit().putInt("nudge", v[i] == 0 ? 0 : store.p.getInt("nudge", 0) + v[i]).apply();
                    }
                }).show();
    }

    private void about() {
        new AlertDialog.Builder(this).setTitle("2% Star " + versionName())
                .setMessage("Point your phone at the sky.\nDrag to look around, pinch to zoom, tap anything for details.\n\n"
                        + "Star, constellation and Messier data from d3-celestial, © 2015 Olaf Frohn, BSD license.")
                .setPositiveButton("OK", null).show();
    }

    private void openFrom(Intent i) {
        String key = i == null ? null : i.getStringExtra("key");
        if (key != null && sky.byKey.containsKey(key)) guide(sky.byKey.get(key));
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        openFrom(i);
    }
}
