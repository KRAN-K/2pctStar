package com.kran.twopctstar;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.ImageView;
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
    static volatile boolean visible;
    private Sky sky;
    private Store store;
    private Theme theme;
    private long eventAt;
    private TextView updatePill, eventPill, moonButton, spaceButton, notch, updateChip;
    private LinearLayout drop;
    private boolean eventSoon;
    private Updater.Release update;
    private String eventKey = "", eventText = "";
    private SkyView view;
    private FrameLayout root;
    private TextView status, cardTitle, cardText, timeText;
    private LinearLayout card, timeBar;
    private TextView dateButton;
    private long nightStart;
    private TextView favButton;
    private LinearLayout motionButton, dock, topArea;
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
        AutoUpdate.schedule(this);
        welcomeUpdates();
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

    private TextView button(String s, boolean primary, final Runnable action) {
        TextView b = Sheet.text(this, s, 14, primary ? (theme.panel | 0xff000000) : theme.text);
        b.setGravity(Gravity.CENTER);
        b.setMaxLines(1);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setMinimumHeight(px(44));
        b.setBackground(box(primary ? theme.accent : theme.button | 0xff000000, 22));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { action.run(); }
        });
        return b;
    }

    /** One slot of the bottom dock: an icon over a label that never wraps. */
    private LinearLayout tab(int icon, String name, final Runnable action) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(0, px(8), 0, px(7));
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), null, box(0xffffffff, 18)));
        ImageView i = new ImageView(this);
        i.setImageResource(icon);
        i.setImageTintList(ColorStateList.valueOf(theme.accent));
        i.setPadding(px(9), px(2), px(9), px(2));
        t.addView(i, new LinearLayout.LayoutParams(px(46), px(29)));
        TextView l = new TextView(this);
        l.setText(name);
        l.setTextColor(theme.text);
        l.setGravity(Gravity.CENTER);
        l.setSingleLine();
        l.setAutoSizeTextTypeUniformWithConfiguration(8, 12, 1, TypedValue.COMPLEX_UNIT_DIP);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, px(17));
        lp.topMargin = px(2);
        t.addView(l, lp);
        t.setContentDescription(name);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { action.run(); }
        });
        return t;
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

        // a small notch at the top edge; tapping it drops the details down, so the sky stays clear
        topArea = new LinearLayout(this);
        topArea.setOrientation(LinearLayout.VERTICAL);
        topArea.setGravity(Gravity.CENTER_HORIZONTAL);

        drop = new LinearLayout(this);
        drop.setOrientation(LinearLayout.VERTICAL);
        drop.setGravity(Gravity.CENTER_HORIZONTAL);
        drop.setBackground(hanging(18));
        drop.setPadding(px(18), px(8), px(18), px(8));
        status = Sheet.text(this, "", 13, theme.text);
        status.setGravity(Gravity.CENTER);
        status.setLineSpacing(px(2), 1);
        drop.addView(status, new LinearLayout.LayoutParams(-2, -2));
        eventPill = dropLine(new Runnable() {
            public void run() { comingUp(); }
        });
        updatePill = dropLine(new Runnable() {
            public void run() { offerUpdate(); }
        });
        drop.setVisibility(View.GONE);
        topArea.addView(drop, new LinearLayout.LayoutParams(-2, -2));

        notch = Sheet.text(this, "", 12, theme.text);
        notch.setGravity(Gravity.CENTER);
        notch.setSingleLine();
        notch.setMinWidth(px(96));
        notch.setBackground(hanging(14));
        notch.setPadding(px(14), px(3), px(14), px(5));
        notch.setContentDescription("Show details");
        notch.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openDrop(drop.getVisibility() != View.VISIBLE); }
        });
        topArea.addView(notch, new LinearLayout.LayoutParams(-2, -2));
        // a small reminder under the notch while a newer version is waiting
        updateChip = Sheet.text(this, "", 12, theme.accent);
        updateChip.setGravity(Gravity.CENTER);
        updateChip.setSingleLine();
        updateChip.setBackground(box(theme.button, 14));
        updateChip.setPadding(px(12), px(5), px(12), px(5));
        updateChip.setVisibility(View.GONE);
        updateChip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { offerUpdate(); }
        });
        LinearLayout.LayoutParams chip = new LinearLayout.LayoutParams(-2, -2);
        chip.topMargin = px(6);
        topArea.addView(updateChip, chip);
        root.addView(topArea, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(px(8), 0, px(8), px(8));

        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Sheet.panel(this, theme, 24, false));
        card.setPadding(px(16), px(12), px(16), px(12));
        card.addView(cardTitle = Sheet.text(this, "", 22, theme.accent));
        card.addView(cardText = Sheet.text(this, "", 14, theme.text));
        LinearLayout actions = new LinearLayout(this);
        actions.setPadding(0, px(10), 0, 0);
        actions.addView(favButton = button("☆ Favorite", false, new Runnable() {
            public void run() { toggleFavorite(); }
        }), weighted(px(3)));
        actions.addView(button("➜ Guide me", true, new Runnable() {
            public void run() { guide(view.selected); }
        }), weighted(px(3)));
        actions.addView(button("✕ Close", false, new Runnable() {
            public void run() { closeCard(); }
        }), weighted(px(3)));
        card.addView(actions);
        moonButton = button("Explore the Moon's surface", false, new Runnable() {
            public void run() { exploreMoon(); }
        });
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(-1, -2);
        wide.setMargins(px(3), px(6), px(3), 0);
        card.addView(moonButton, wide);
        spaceButton = button("See it from space", false, new Runnable() {
            public void run() { space(spaceBody(view.selected)); }
        });
        LinearLayout.LayoutParams wide2 = new LinearLayout.LayoutParams(-1, -2);
        wide2.setMargins(px(3), px(6), px(3), 0);
        card.addView(spaceButton, wide2);
        card.setVisibility(View.GONE);
        bottom.addView(card);

        timeBar = new LinearLayout(this);
        timeBar.setOrientation(LinearLayout.VERTICAL);
        timeBar.setBackground(Sheet.panel(this, theme, 24, false));
        timeBar.setPadding(px(12), px(10), px(12), px(10));
        LinearLayout days = new LinearLayout(this);
        days.setGravity(Gravity.CENTER_VERTICAL);
        days.addView(button("‹", false, new Runnable() {
            public void run() { shiftDays(-1); }
        }), new LinearLayout.LayoutParams(px(46), -2));
        days.addView(dateButton = button("", true, new Runnable() {
            public void run() { pickDate(); }
        }), weighted(px(6)));
        days.addView(button("›", false, new Runnable() {
            public void run() { shiftDays(1); }
        }), new LinearLayout.LayoutParams(px(46), -2));
        timeBar.addView(days);
        timeText = Sheet.text(this, "", 14, theme.text);
        timeText.setGravity(Gravity.CENTER);
        timeText.setPadding(0, px(8), 0, 0);
        timeBar.addView(timeText);
        time = new SeekBar(this);
        time.setMax(96); // noon to noon in 15 minute steps: one whole night
        time.setThumbTintList(ColorStateList.valueOf(theme.accent));
        time.setProgressTintList(ColorStateList.valueOf(theme.accent));
        time.setPadding(px(16), px(10), px(16), px(10));
        time.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (user) view.timeOffset = nightStart + v * 900000L - System.currentTimeMillis();
                updateStatus();
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        timeBar.addView(time);
        timeBar.addView(button("Back to now", false, new Runnable() {
            public void run() {
                view.timeOffset = 0;
                timeBar.setVisibility(View.GONE);
            }
        }));
        timeBar.setVisibility(View.GONE);
        bottom.addView(timeBar);

        dock = new LinearLayout(this);
        dock.setBackground(Sheet.panel(this, theme, 26, false));
        dock.setPadding(px(4), px(2), px(4), px(2));
        dock.addView(tab(R.drawable.i_find, "Find", new Runnable() {
            public void run() { find(); }
        }), weighted(0));
        dock.addView(tab(R.drawable.i_moon, "Tonight", new Runnable() {
            public void run() { tonight(); }
        }), weighted(0));
        dock.addView(tab(R.drawable.i_heart, "Favorites", new Runnable() {
            public void run() { favorites(); }
        }), weighted(0));
        dock.addView(tab(R.drawable.i_date, "Date", new Runnable() {
            public void run() {
                if (timeBar.getVisibility() == View.VISIBLE) timeBar.setVisibility(View.GONE);
                else {
                    closeCard();
                    timeBar.setVisibility(View.VISIBLE);
                    updateStatus();
                    pickDate(); // straight to the calendar
                }
            }
        }), weighted(0));
        dock.addView(motionButton = tab(R.drawable.i_motion, "Motion", new Runnable() {
            public void run() { toggleMotion(); }
        }), weighted(0));
        dock.addView(tab(R.drawable.i_more, "More", new Runnable() {
            public void run() { settings(); }
        }), weighted(0));
        LinearLayout.LayoutParams dp0 = new LinearLayout.LayoutParams(-1, -2);
        dp0.topMargin = px(6);
        bottom.addView(dock, dp0);
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        // keep star names out from under the controls
        final View[] covers = {drop, notch, updateChip, card, timeBar, dock};
        view.setCovers(covers);
        setContentView(root);
        showMotion();
        Sheet.redden(root, theme);
    }

    /** Panel with rounded bottom corners, so it reads as hanging from the top edge. */
    private GradientDrawable hanging(float radius) {
        GradientDrawable g = box((theme.panel & 0x00ffffff) | 0xd8000000, 0);
        float r = radius * dp;
        g.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        return g;
    }

    private TextView dropLine(final Runnable action) {
        TextView t = Sheet.text(this, "", 13, theme.accent);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(8), px(8), px(8), px(4));
        t.setVisibility(View.GONE);
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openDrop(false);
                action.run();
            }
        });
        drop.addView(t, new LinearLayout.LayoutParams(-2, -2));
        return t;
    }

    private void openDrop(boolean open) {
        if (open == (drop.getVisibility() == View.VISIBLE)) return;
        drop.setVisibility(open ? View.VISIBLE : View.GONE);
        if (open) {
            drop.setAlpha(0);
            drop.setTranslationY(-px(12));
            drop.animate().alpha(1).translationY(0).setDuration(160);
        }
        updateStatus();
        showChip();
    }

    /** The motion tab is lit while the compass is steering. */
    private void showMotion() {
        boolean on = view.motion;
        motionButton.getChildAt(0).setBackground(on ? box((theme.accent & 0x00ffffff) | 0x40000000, 15) : null);
        motionButton.getChildAt(0).setAlpha(on ? 1f : 0.45f);
        motionButton.setContentDescription(on ? "Motion on" : "Motion off");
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
        visible = true;
        Sensor s = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (s == null) s = sensors.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR);
        if (s != null) sensors.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME);
        Sensor mag = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        if (mag != null) sensors.registerListener(this, mag, SensorManager.SENSOR_DELAY_UI);
        startLocation();
        view.refresh();
        handler.post(tick);
        showNext();
        reschedule();
        autoCheck();
    }

    @Override
    protected void onStop() {
        super.onStop();
        visible = false;
        // install a waiting update now that nobody is looking
        if (!isChangingConfigurations() && store.p.getInt("newCode", 0) > versionCode()) AutoUpdate.soon(this);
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

    /** At most once an hour, and silent unless there is something newer. */
    private void autoCheck() {
        showPill();
        long now = System.currentTimeMillis();
        if (now - store.p.getLong("checked", 0) < 3600000L) return;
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
            if (asked)
                new Sheet(this, theme, "Couldn't check for updates", null)
                        .message(problem == null ? "Are you online?" : problem)
                        .button("Close", false, null)
                        .button(store.p.getString("token", "").isEmpty() ? "Add key" : "Change key", true, new Runnable() {
                            public void run() { chooseToken(); }
                        }).show();
            return;
        }
        store.p.edit().putLong("checked", System.currentTimeMillis())
                .putInt("newCode", r.code).putString("newName", r.name).putString("newNotes", r.notes).apply();
        showPill();
        if (!asked) return;
        if (r.code > versionCode()) offerUpdate();
        else toast("You have the latest version (" + versionName() + ")");
    }

    private void showPill() {
        int code = store.p.getInt("newCode", 0);
        boolean show = code > versionCode();
        update = show ? new Updater.Release(code, store.p.getString("newName", ""), store.p.getString("newNotes", "")) : null;
        if (show) {
            updatePill.setText("⬆ Update " + update.name);
            updateChip.setText("⬆ Update " + update.name);
        }
        updatePill.setVisibility(show ? View.VISIBLE : View.GONE);
        showChip();
    }

    /** The drop-down has its own update line, so the chip steps aside while it is open. */
    private void showChip() {
        updateChip.setVisibility(update != null && drop.getVisibility() != View.VISIBLE ? View.VISIBLE : View.GONE);
    }

    private void offerUpdate() {
        if (update == null) return;
        new Sheet(this, theme, "Version " + update.name + " is ready", "You have " + versionName())
                .message((update.notes.isEmpty() ? "" : update.notes + "\n\n") + "It installs by itself overnight, or tap Install now. The app closes while it installs.")
                .button("Later", false, null)
                .button("Install", true, new Runnable() {
                    public void run() { installNow(); }
                }).show();
    }

    private void installNow() {
        if (!getPackageManager().canRequestPackageInstalls()) {
            allowInstalls();
            return;
        }
        toast("Downloading the update…");
        final Context app = getApplicationContext();
        final String token = store.p.getString("token", "");
        new Thread() {
            @Override
            public void run() {
                try {
                    AutoUpdate.install(app, token);
                } catch (java.io.IOException | SecurityException e) {
                    handler.post(new Runnable() {
                        public void run() { toast("Update failed. " + e.getMessage()); }
                    });
                }
            }
        }.start();
    }

    private void allowInstalls() {
        new Sheet(this, theme, "Allow updates", "One switch, one time")
                .message("To update itself, 2% Star needs your OK to install apps. On the next screen, turn on \"Allow from this source\", then come back.")
                .button("Not now", false, null)
                .button("Open settings", true, new Runnable() {
                    public void run() {
                        try {
                            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    android.net.Uri.parse("package:" + getPackageName())));
                        } catch (android.content.ActivityNotFoundException e) {
                            toast("Open Settings and allow this app to install unknown apps");
                        }
                    }
                }).show();
    }

    /** Asked once; after that it lives under More. */
    private void welcomeUpdates() {
        if (store.p.getBoolean("askedInstall", false) || getPackageManager().canRequestPackageInstalls()) return;
        store.set("askedInstall", true);
        allowInstalls();
    }

    private EditText field(String value, String hint) {
        EditText in = new EditText(this);
        in.setSingleLine();
        in.setText(value);
        in.setHint(hint);
        in.setTextColor(theme.text);
        in.setHintTextColor((theme.text & 0x00ffffff) | 0x77000000);
        in.setBackground(box(theme.button | 0xff000000, 24));
        in.setPadding(px(18), px(12), px(18), px(12));
        return in;
    }

    private void chooseToken() {
        final EditText in = field("", store.p.getString("token", "").isEmpty() ? "Paste a read-only key" : "Key saved. Paste to replace");
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        Sheet s = new Sheet(this, theme, "GitHub key", "Only needed while the repository is private");
        s.body.addView(in);
        s.button("Remove key", false, new Runnable() {
            public void run() { store.p.edit().remove("token").apply(); }
        }).button("Cancel", false, null).button("Save", true, new Runnable() {
            public void run() {
                String t = in.getText().toString().trim();
                if (!t.isEmpty()) {
                    store.p.edit().putString("token", t).apply();
                    checkForUpdate(true);
                }
            }
        }).show();
    }

    private void reschedule() {
        final Context app = getApplicationContext();
        new Thread() {
            @Override
            public void run() { Alerts.check(app); }
        }.start();
    }

    private void showNight(long ms) {
        view.timeOffset = ms - System.currentTimeMillis();
        timeBar.setVisibility(View.VISIBLE);
        updateStatus();
    }

    private void pickDate() {
        DatePick.show(this, theme, store, view.now(), new DatePick.Picked() {
            public void night(long ms) { showNight(ms); }
            public void event(Events.Event e) { showEvent(e); }
        });
    }

    private void showEvent(Events.Event e) {
        showNight(e.when);
        Sky.Obj o = e.key == null ? null : sky.byKey.get(e.key);
        if (o != null && e.here) guide(o);
        new Sheet(this, theme, e.title, format("EEEE, MMMM d, yyyy", e.day))
                .message(e.detail)
                .button("Show me", true, null).show();
    }

    private static String dayName(long day) {
        long tonight = DatePick.tonight().getTimeInMillis();
        int days = Math.round((day - tonight) / 86400000f);
        return days == 0 ? "Tonight" : days == 1 ? "Tomorrow" : new SimpleDateFormat("EEE, MMM d", Locale.US).format(new Date(day));
    }

    /** Events from tonight on that can be seen from here. */
    private List<Events.Event> upcoming(int days) {
        long from = DatePick.tonight().getTimeInMillis();
        List<Events.Event> found = new ArrayList<>();
        for (Events.Event e : Events.between(from, from + days * 86400000L, store.lat(), store.lon()))
            if (e.here) found.add(e);
        return found;
    }

    private void showNext() {
        new Thread() {
            @Override
            public void run() {
                final List<Events.Event> next = upcoming(10);
                handler.post(new Runnable() {
                    public void run() {
                        if (!next.isEmpty()) eventPill.setText("✦ " + dayName(next.get(0).day) + ": " + next.get(0).title);
                        eventPill.setVisibility(next.isEmpty() ? View.GONE : View.VISIBLE);
                        // only tonight or tomorrow earns a mark on the notch
                        eventSoon = !next.isEmpty() && next.get(0).day <= DatePick.tonight().getTimeInMillis() + 86400000L;
                    }
                });
            }
        }.start();
    }

    private void comingUp() {
        Sheet s = new Sheet(this, theme, "Coming up", "The next four months in your sky");
        for (final Events.Event e : upcoming(120))
            s.row(R.drawable.i_date, e.title, dayName(e.day) + " · " + e.detail, new Runnable() {
                public void run() { showEvent(e); }
            });
        s.button("Close", false, null).show();
    }

    /** The space view numbers the Sun 0, planets outward from 1, and the Moon 9. */
    private static int spaceBody(Sky.Obj o) {
        if (o == null || o.body < 0) return -1;
        return o.body == 0 ? 0 : o.body == 1 ? 9 : o.body == 2 ? 1 : o.body == 3 ? 2 : o.body;
    }

    private void space(int body) {
        final android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_Material_NoActionBar);
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(0xff03040a);
        f.setFitsSystemWindows(true);
        final TextView title = Sheet.text(this, "", 20, theme.accent), about = Sheet.text(this, "", 13, theme.text);
        final SpaceView sv = new SpaceView(this, view.now(), new SpaceView.Info() {
            public void show(String name, String text) {
                title.setText(name);
                about.setText(text);
            }
        });
        f.addView(sv);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(px(16), px(10), px(16), 0);
        top.addView(title);
        top.addView(about);
        f.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(px(8), 0, px(8), px(30));
        for (int row = 0; row < 2; row++) {
            LinearLayout line = new LinearLayout(this);
            line.setPadding(0, px(6), 0, 0);
            for (int i = row * 3; i < row * 3 + 3; i++) {
                final int level = i;
                line.addView(button(SpaceView.LEVELS[i], false, new Runnable() {
                    public void run() { sv.level(level); }
                }), weighted(px(3)));
            }
            bottom.addView(line);
        }
        // speed control, shown while the planets are moving
        final LinearLayout speedRow = new LinearLayout(this);
        speedRow.setOrientation(LinearLayout.VERTICAL);
        speedRow.setPadding(0, px(6), 0, 0);
        final TextView rate = Sheet.text(this, "", 13, theme.text);
        rate.setGravity(Gravity.CENTER);
        final android.widget.SeekBar bar = new android.widget.SeekBar(this);
        bar.setMax(1000);
        bar.setProgress(580); // about a day per second
        bar.setMinimumHeight(px(36));
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(theme.accent));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(theme.accent));
        rate.setText(sv.speed(bar.getProgress()));
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar s, int at, boolean user) { rate.setText(sv.speed(at)); }
            public void onStartTrackingTouch(android.widget.SeekBar s) { }
            public void onStopTrackingTouch(android.widget.SeekBar s) { }
        });
        speedRow.addView(rate);
        speedRow.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        speedRow.setVisibility(View.GONE);
        bottom.addView(speedRow);

        final FrameLayout.LayoutParams between = new FrameLayout.LayoutParams(-1, -1);
        LinearLayout line = new LinearLayout(this);
        line.setPadding(0, px(6), 0, 0);
        final TextView[] play = {null};
        play[0] = button("▶ Orbits", false, new Runnable() {
            public void run() {
                boolean on = sv.togglePlay();
                play[0].setText(on ? "❚❚ Pause" : "▶ Orbits");
                speedRow.setVisibility(on ? View.VISIBLE : View.GONE);
                between.bottomMargin = px(on ? 240 : 178);
                sv.setLayoutParams(between);
            }
        });
        line.addView(play[0], weighted(px(3)));
        line.addView(button("Now", false, new Runnable() {
            public void run() {
                sv.now();
                play[0].setText("▶ Orbits");
                speedRow.setVisibility(View.GONE);
                between.bottomMargin = px(178);
                sv.setLayoutParams(between);
            }
        }), weighted(px(3)));
        line.addView(button("✕ Back", true, new Runnable() {
            public void run() { d.dismiss(); }
        }), weighted(px(3)));
        bottom.addView(line);
        f.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        // keep the picture clear of the buttons so the scale line can be read
        between.bottomMargin = px(178);
        sv.setLayoutParams(between);
        Sheet.redden(f, theme);
        d.setContentView(f);
        if (body < 0) sv.level(1);
        else sv.fly(body);
        d.show();
    }

    private void exploreMoon() {
        final TextView about = Sheet.text(this, "Pinch to zoom, drag to move, tap a name to learn about it.", 14, theme.text);
        about.setPadding(px(8), 0, px(8), px(8));
        about.setMinLines(3);
        Sheet s = new Sheet(this, theme, "The Moon", phase(view.now()) + " · north is up");
        s.body.addView(about);
        s.button("Close", false, null).show(new MoonView(this, theme, view.now(), new MoonView.Chosen() {
            public void feature(String name, String text) { about.setText(name + "\n" + text); }
        }));
    }

    /** Same clock time, a night earlier or later. */
    private void shiftDays(int by) {
        java.util.Calendar c;
        if (view.timeOffset == 0) { // from "now", step to an evening rather than the same hour of another day
            c = DatePick.tonight();
            c.add(java.util.Calendar.DAY_OF_MONTH, by);
            c.setTimeInMillis(DatePick.evening(c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH), store.lat(), store.lon()));
        } else {
            c = java.util.Calendar.getInstance();
            c.setTimeInMillis(view.now());
            c.add(java.util.Calendar.DAY_OF_MONTH, by);
        }
        int y = c.get(java.util.Calendar.YEAR);
        if (y >= DatePick.FIRST_YEAR && y <= DatePick.LAST_YEAR) showNight(c.getTimeInMillis());
    }

    private String format(String pattern, long ms) { return new SimpleDateFormat(pattern, Locale.US).format(new Date(ms)); }

    private String clock(long ms) { return new SimpleDateFormat("EEE h:mm a", Locale.US).format(new Date(ms)); }

    private void updateStatus() {
        double h = view.viewAlt();
        String s = String.format(Locale.US, "%s %.0f°  •  %.0f° %s\n%s", Astro.compass(view.viewAz()), view.viewAz(), Math.abs(h), h < -0.5 ? "below horizon" : "up", store.place());
        if (view.timeOffset != 0) s += "\n" + format("EEE, MMM d, yyyy  h:mm a", view.now());
        if (view.motion && compassWeak) s += "\nWave the phone in a figure 8 to fix the compass";
        status.setText(s);
        // the notch holds only the heading, plus a mark when there is something to see inside
        String n = String.format(Locale.US, "%s %.0f°", Astro.compass(view.viewAz()), view.viewAz());
        if (view.timeOffset != 0) n += " · " + format("MMM d", view.now());
        if (eventSoon) n += "  ✦";
        if (view.motion && compassWeak) n += "  ⚠";
        n += drop.getVisibility() == View.VISIBLE ? "  ▴" : "  ▾";
        if (!n.contentEquals(notch.getText())) notch.setText(n);
        long shown = view.now();
        java.util.Calendar night = DatePick.nightOf(shown);
        nightStart = night.getTimeInMillis();
        time.setProgress((int) Math.round((shown - nightStart) / 900000.0));
        dateButton.setText(format("EEE, MMM d, yyyy", view.timeOffset == 0 ? shown : nightStart));
        timeText.setText((view.timeOffset == 0 ? "Right now" : format("h:mm a", shown)) + "  •  Moon " + Math.round(Astro.moonLit(shown) * 100) + "% lit\nSlide to move through the night");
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
        if (o.type == Sky.CONSTELLATION) s = constellation(o, a, z);
        cardText.setText(s);
        favButton.setText(store.isFavorite(o.key) ? "★ Favorited" : "☆ Favorite");
        moonButton.setVisibility(o.body == 1 ? View.VISIBLE : View.GONE);
        spaceButton.setVisibility(o.body >= 0 ? View.VISIBLE : View.GONE);
    }

    private String storyKey, extraKey;
    private String extra;
    private long extraAt;

    /** Where it is, how high it reaches, and its story. */
    private StringBuilder constellation(Sky.Obj o, double alt, double az) {
        String id = o.key.substring(2).replace("2", "");
        StringBuilder s = new StringBuilder();
        s.append("Altitude ").append(Math.round(alt)).append("° ").append(alt >= 0 ? "up" : "(below the horizon)").append("  •  ").append(Astro.compass(az));
        long now = view.now();
        if (!o.key.equals(extraKey) || Math.abs(now - extraAt) > 60000) {
            double low = 90, high = -90;
            double[][] to = {Astro.vec(0, 0)};
            for (int i = 0; i < sky.lines.size(); i++) {
                if (!id.equals(sky.lineCon.get(i))) continue;
                for (double[] v : sky.lines.get(i)) {
                    double h = Astro.altitude(Astro.mul(Astro.j2000ToHorizon(now, store.lat(), store.lon()), v));
                    low = Math.min(low, h);
                    high = Math.max(high, h);
                }
            }
            long best = now;
            double top = -90;
            for (long t = now; t <= now + 86400000L; t += 600000) {
                double h = Astro.altitude(o.enu(t, store.lat(), store.lon()));
                if (h > top) {
                    top = h;
                    best = t;
                }
            }
            extra = (high >= low ? "\nIts stars: " + Math.round(low) + "° to " + Math.round(high) + "°" : "")
                    + "\nHighest " + clock(best) + " at " + Math.round(top) + "°";
            extraKey = o.key;
            extraAt = now;
        }
        s.append(extra);
        Sky.Obj brightest = null;
        for (Sky.Obj star : sky.stars)
            if (id.equals(star.con) && (brightest == null || star.mag < brightest.mag)) brightest = star;
        if (brightest != null) s.append("\nBrightest star: ").append(brightest.name);
        String story = view.art().story(id);
        if (story != null) s.append("\n\n").append(story);
        return s;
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
        openDrop(false);
        if (o == null) closeCard();
        else {
            view.selected = o;
            card.setVisibility(View.VISIBLE);
            describe(o);
        }
    }

    @Override
    public void onManual() {
        showMotion();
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
        showMotion();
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

    private static int icon(Sky.Obj o) {
        if (o.body == 1) return R.drawable.i_moon;
        if (o.type == Sky.PLANET) return R.drawable.i_gps;
        if (o.type == Sky.CONSTELLATION) return R.drawable.i_motion;
        if (o.type == Sky.DEEP) return R.drawable.i_eye;
        return R.drawable.i_heart;
    }

    /** A sheet of objects; picking one guides you to it. */
    private void list(String title, String subtitle, List<Sky.Obj> items, List<String> lines, List<Events.Event> special) {
        Sheet s = new Sheet(this, theme, title, subtitle);
        for (final Events.Event e : special)
            s.row(R.drawable.i_date, "✦ " + e.title, e.detail, new Runnable() {
                public void run() { showEvent(e); }
            });
        for (int i = 0; i < items.size(); i++) {
            final Sky.Obj o = items.get(i);
            s.row(icon(o), o.name, lines.get(i), new Runnable() {
                public void run() { guide(o); }
            });
        }
        if (items.isEmpty()) s.message("Nothing to show right now.");
        s.button("Close", false, null).show();
    }

    private void find() {
        final List<Sky.Obj> pool = new ArrayList<>(sky.all), shown = new ArrayList<>();
        Collections.sort(pool, new Comparator<Sky.Obj>() {
            public int compare(Sky.Obj a, Sky.Obj b) {
                if ((a.type == Sky.PLANET) != (b.type == Sky.PLANET)) return a.type == Sky.PLANET ? -1 : 1;
                return Double.compare(a.mag, b.mag);
            }
        });
        final ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, new ArrayList<String>()) {
            @Override
            public View getView(int pos, View old, ViewGroup parent) {
                TextView t = old instanceof TextView ? (TextView) old : Sheet.text(MainActivity.this, "", 16, theme.text);
                Sky.Obj o = shown.get(pos);
                SpannableString words = new SpannableString(o.name + "\n" + o.sub);
                words.setSpan(new RelativeSizeSpan(0.78f), o.name.length(), words.length(), 0);
                words.setSpan(new ForegroundColorSpan((theme.text & 0x00ffffff) | 0xa0000000), o.name.length(), words.length(), 0);
                t.setText(words);
                android.graphics.drawable.Drawable d = getDrawable(icon(o)).mutate();
                d.setTint(theme.accent);
                d.setBounds(0, 0, px(24), px(24));
                t.setCompoundDrawables(d, null, null, null);
                t.setCompoundDrawablePadding(px(16));
                t.setGravity(Gravity.CENTER_VERTICAL);
                t.setPadding(px(12), px(9), px(12), px(9));
                return t;
            }
        };
        final EditText in = field("", "Star, planet, constellation, M31…");
        final Runnable filter = new Runnable() {
            public void run() {
                String q = in.getText().toString().trim().toLowerCase(Locale.ROOT);
                shown.clear();
                ad.setNotifyOnChange(false);
                ad.clear();
                for (Sky.Obj o : pool) {
                    if (shown.size() >= 60) break;
                    if (!q.isEmpty() && !o.name.toLowerCase(Locale.ROOT).contains(q)) continue;
                    shown.add(o);
                    ad.add(o.name);
                }
                ad.notifyDataSetChanged();
            }
        };
        in.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { filter.run(); }
            public void afterTextChanged(Editable s) { }
        });
        filter.run();
        final Sheet s = new Sheet(this, theme, "Find in the sky", "Pick one and follow the arrow");
        s.body.addView(in);
        ListView lv = new ListView(this);
        lv.setAdapter(ad);
        lv.setDivider(new ColorDrawable((theme.accent & 0x00ffffff) | 0x22000000));
        lv.setDividerHeight(px(1));
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> a, View v, int pos, long id) {
                s.dialog.dismiss();
                guide(shown.get(pos));
            }
        });
        s.button("Close", false, null).show(lv);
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
            lines.add(t == now ? "Visible now, " + upNow(o) : "From about " + clock(t));
        }
        boolean today = view.timeOffset == 0;
        long night = DatePick.nightOf(now).getTimeInMillis();
        final List<Events.Event> special = new ArrayList<>();
        for (Events.Event e : Events.between(night, night, store.lat(), store.lon()))
            if (e.here) special.add(e);
        list(today ? "Tonight's sky" : "Sky on " + format("MMM d, yyyy", DatePick.nightOf(now).getTimeInMillis()),
                today ? "Coming up in the next 18 hours" : "In the 18 hours from " + format("h:mm a", now), items, lines, special);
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
            lines.add(t < 0 ? "Not visible in the next 2 days" : t == now ? "In view now" : "Next in view " + clock(t));
        }
        if (items.isEmpty())
            new Sheet(this, theme, "Your favorites", "Nothing saved yet")
                    .message("Tap a star, planet or constellation name in the sky, then ☆ Favorite. You'll get a heads up when it's in view.")
                    .button("Got it", true, null).show();
        else list("Your favorites", "Tap one to be guided to it", items, lines, Collections.<Events.Event>emptyList());
    }

    private static final String[] SKIES = {"Dark site, all stars", "Town or suburb", "Bright city"};

    private void settings() {
        new Sheet(this, theme, "Make it yours", "2% Star " + versionName())
                .section("Look")
                .row(R.drawable.i_theme, "Theme", theme.name, new Runnable() {
                    public void run() { chooseTheme(); }
                })
                .row(R.drawable.i_eye, "What to show", "Lines, names, Milky Way and more", new Runnable() {
                    public void run() { chooseShown(); }
                })
                .row(R.drawable.i_cloud, "Sky conditions", SKIES[store.p.getInt("skyQuality", 0)], new Runnable() {
                    public void run() { chooseSky(); }
                })
                .section("Explore")
                .row(R.drawable.i_find, "Fly through space", "Planets, the Milky Way and beyond", new Runnable() {
                    public void run() { space(-1); }
                })
                .section("Sky events")
                .row(R.drawable.i_date, "Coming up", "Meteors, eclipses, planets and more", new Runnable() {
                    public void run() { comingUp(); }
                })
                .row(R.drawable.i_moon, "Explore the Moon", "Seas, craters and landing sites", new Runnable() {
                    public void run() { exploreMoon(); }
                })
                .section("Alerts")
                .toggle(R.drawable.i_bell, "Sky event notifications", "Meteor showers, eclipses, planets", store.on("eventAlerts"), new Sheet.Toggled() {
                    public void set(boolean on) {
                        store.set("eventAlerts", on);
                        if (on) ask();
                        reschedule();
                    }
                })
                .row(R.drawable.i_height, "Minimum height", store.minAlt() + "° above the horizon", new Runnable() {
                    public void run() { chooseAlt(); }
                })
                .row(R.drawable.i_motion, "Directions I can see", "Skip alerts for blocked views", new Runnable() {
                    public void run() { chooseDirs(); }
                })
                .row(R.drawable.i_bell, "Send a test notification", null, new Runnable() {
                    public void run() {
                        ask();
                        Alerts.notify(MainActivity.this, 1, "★ Test from 2% Star", "Notifications are working.", "p:Moon");
                    }
                })
                .section("Location and compass")
                .row(R.drawable.i_gps, "Use phone location", store.place(), new Runnable() {
                    public void run() {
                        store.set("manualPlace", false);
                        ask();
                        startLocation();
                    }
                })
                .row(R.drawable.i_pin, "Set my location by hand", null, new Runnable() {
                    public void run() { choosePlace(); }
                })
                .row(R.drawable.i_motion, "Compass nudge", store.p.getInt("nudge", 0) + "°", new Runnable() {
                    public void run() { chooseNudge(); }
                })
                .section("Updates")
                .row(R.drawable.i_update, "Check for updates", null, new Runnable() {
                    public void run() { checkForUpdate(true); }
                })
                .row(R.drawable.i_key, "GitHub key", "For a private repository", new Runnable() {
                    public void run() { chooseToken(); }
                })
                .row(R.drawable.i_info, "About", null, new Runnable() {
                    public void run() { about(); }
                })
                .button("Close", false, null).show();
    }

    private void chooseTheme() {
        Sheet s = new Sheet(this, theme, "Theme", "Pick your sky");
        for (int i = 0; i < Theme.ALL.length; i++) {
            final int n = i;
            Theme t = Theme.ALL[i];
            int[] swatch = t.red ? new int[]{0xffff4030, 0xff3a0500} : new int[]{t.accent | 0xff000000, t.milky, t.button | 0xff000000};
            s.choice(swatch, t.name, null, t == theme, new Runnable() {
                public void run() {
                    store.p.edit().putInt("theme", n).apply();
                    recreate();
                }
            });
        }
        s.button("Close", false, null).show();
    }

    private void chooseShown() {
        String[] keys = {"lines", "names", "milky", "ground", "deep", "meteors", "alerts"};
        String[] names = {"Constellation lines", "Names", "Milky Way", "Shade the ground", "Deep sky objects", "Shooting stars", "Favorite notifications"};
        int[] icons = {R.drawable.i_motion, R.drawable.i_info, R.drawable.i_cloud, R.drawable.i_height, R.drawable.i_eye, R.drawable.i_heart, R.drawable.i_bell};
        Sheet s = new Sheet(this, theme, "What to show", null);
        for (int i = 0; i < keys.length; i++) {
            final String key = keys[i];
            s.toggle(icons[i], names[i], null, store.on(key), new Sheet.Toggled() {
                public void set(boolean on) {
                    store.set(key, on);
                    view.refresh();
                    reschedule();
                }
            });
        }
        s.button("Done", true, null).show();
    }

    private void chooseSky() {
        Sheet s = new Sheet(this, theme, "Sky conditions", "Show the stars you would see from");
        for (int i = 0; i < SKIES.length; i++) {
            final int n = i;
            s.choice(null, SKIES[i], null, store.p.getInt("skyQuality", 0) == i, new Runnable() {
                public void run() {
                    store.p.edit().putInt("skyQuality", n).apply();
                    view.refresh();
                }
            });
        }
        s.button("Close", false, null).show();
    }

    private void chooseAlt() {
        Sheet s = new Sheet(this, theme, "Minimum height", "High enough to clear trees and buildings");
        for (final int v : new int[]{5, 10, 15, 25, 40})
            s.choice(null, v + "°", null, store.minAlt() == v, new Runnable() {
                public void run() {
                    store.p.edit().putInt("minAlt", v).apply();
                    reschedule();
                }
            });
        s.button("Close", false, null).show();
    }

    private void chooseDirs() {
        Sheet s = new Sheet(this, theme, "Clear view toward", "Turn off the directions that are blocked");
        String[] names = {"North", "East", "South", "West"};
        for (int i = 0; i < 4; i++) {
            final int n = i;
            s.toggle(0, names[i], null, store.dir(i), new Sheet.Toggled() {
                public void set(boolean on) {
                    store.set("dir" + n, on);
                    reschedule();
                }
            });
        }
        s.button("Done", true, null).show();
    }

    private void choosePlace() {
        final EditText in = field(String.format(Locale.US, "%.4f, %.4f", store.lat(), store.lon()), "Latitude, longitude");
        Sheet s = new Sheet(this, theme, "My location", "Latitude, longitude");
        s.body.addView(in);
        s.button("Cancel", false, null).button("Save", true, new Runnable() {
            public void run() {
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
        }).show();
    }

    private void chooseNudge() {
        Sheet s = new Sheet(this, theme, "Compass nudge", "Now " + store.p.getInt("nudge", 0) + "°. Use if the stars look shifted sideways.");
        for (final int v : new int[]{-10, -5, -2, 0, 2, 5, 10})
            s.choice(null, v == 0 ? "Reset to 0°" : (v > 0 ? "+" : "") + v + "°", null, false, new Runnable() {
                public void run() {
                    store.p.edit().putInt("nudge", v == 0 ? 0 : store.p.getInt("nudge", 0) + v).apply();
                }
            });
        s.button("Close", false, null).show();
    }

    private void about() {
        new Sheet(this, theme, "2% Star " + versionName(), null)
                .message("Point your phone at the sky.\nDrag to look around, pinch to zoom, tap anything for details.\n\n"
                        + "Star, constellation and Messier data from d3-celestial, © 2015 Olaf Frohn, BSD license.\n\n"
                        + "Planet maps: NASA, JPL, USGS and Space Science Institute (public domain). Sun, Mercury, Saturn and Neptune maps by "
                        + "Solar System Scope (with Shady Tex and NestaEric) and Uranus by NestaEric, CC BY 4.0, resized.\n\n"
                        + "Constellation paintings by Johan Meuris, from Stellarium, Free Art License.")
                .button("Close", true, null).show();
    }

    private void openFrom(Intent i) {
        String key = i == null ? null : i.getStringExtra("key");
        if (key != null && sky.byKey.containsKey(key)) guide(sky.byKey.get(key));
        long night = i == null ? 0 : i.getLongExtra("night", 0);
        if (night != 0) showNight(night);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        openFrom(i);
    }
}
