package com.kran.twopctstar;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** A one tap calendar in the app's theme, with the darkest and brightest Moon nights marked. */
public final class DatePick {
    public interface Picked {
        void night(long ms);
        void event(Events.Event e);
    }

    static final int FIRST_YEAR = 1900, LAST_YEAR = 2100;

    /** The moment to show for a date: 9 PM, or later if the sky is not yet dark by then. */
    static long evening(int year, int month, int day, double lat, double lon) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month, day, 21, 0);
        long nine = c.getTimeInMillis();
        for (long t = nine; t <= nine + 3 * 3600000L; t += 300000) {
            double[] sun = Astro.mul(Astro.horizon(t, lat, lon), Astro.body(0, t, lat, lon));
            if (Astro.altitude(sun) <= -12) return t;
        }
        return nine; // it never gets fully dark there on this date
    }

    /** Noon that begins the night containing ms; before noon still belongs to the previous evening. */
    static Calendar nightOf(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        if (c.get(Calendar.HOUR_OF_DAY) < 12) c.add(Calendar.DAY_OF_MONTH, -1);
        c.set(Calendar.HOUR_OF_DAY, 12);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    /** The evening people mean by "tonight": the coming one, except in the small hours. */
    static Calendar tonight() { return nightOf(System.currentTimeMillis() + 6 * 3600000L); }

    /** "New" or "Full" on the one evening closest to it, otherwise empty. */
    static String moonMark(Calendar day) {
        Calendar c = (Calendar) day.clone();
        c.set(Calendar.HOUR_OF_DAY, 21);
        long t = c.getTimeInMillis();
        double before = Astro.moonLit(t - 86400000L), now = Astro.moonLit(t), after = Astro.moonLit(t + 86400000L);
        if (now < before && now <= after) return "New";
        if (now > before && now >= after) return "Full";
        return "";
    }

    private final Activity a;
    private final Theme theme;
    private final Store store;
    private final Picked picked;
    private final Calendar chosen, month;
    private final float dp;
    private Sheet sheet;
    private LinearLayout grid, list;
    private TextView title;

    private DatePick(Activity a, Theme theme, Store store, long showing, Picked picked) {
        this.a = a;
        this.theme = theme;
        this.store = store;
        this.picked = picked;
        dp = a.getResources().getDisplayMetrics().density;
        chosen = Math.abs(showing - System.currentTimeMillis()) < 60000 ? tonight() : nightOf(showing);
        month = (Calendar) chosen.clone();
        month.set(Calendar.DAY_OF_MONTH, 1);
    }

    static void show(Activity a, Theme theme, Store store, long showing, Picked picked) {
        new DatePick(a, theme, store, showing, picked).build();
    }

    private int px(float v) { return Math.round(v * dp); }

    private TextView tap(String s, float size, int color, final Runnable action) {
        TextView t = Sheet.text(a, s, size, color);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { action.run(); }
        });
        return t;
    }

    private GradientDrawable round(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(16 * dp);
        return g;
    }

    private void pick(Calendar day) {
        sheet.dialog.dismiss();
        picked.night(evening(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH), store.lat(), store.lon()));
    }

    /** Quick choice relative to tonight. */
    private void chip(LinearLayout row, String name, final int daysAhead) {
        TextView t = tap(name, 14, theme.text, new Runnable() {
            public void run() {
                Calendar c = tonight();
                c.add(Calendar.DAY_OF_MONTH, daysAhead);
                pick(c);
            }
        });
        t.setBackground(round(theme.button | 0xff000000));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, px(42), 1);
        p.setMargins(px(3), 0, px(3), px(8));
        row.addView(t, p);
    }

    private void step(int field, int by) {
        Calendar next = (Calendar) month.clone();
        next.add(field, by);
        if (next.get(Calendar.YEAR) < FIRST_YEAR || next.get(Calendar.YEAR) > LAST_YEAR) return;
        month.setTimeInMillis(next.getTimeInMillis());
        fill();
    }

    private void arrow(LinearLayout row, String s, String spoken, final int field, final int by) {
        TextView t = tap(s, 24, theme.accent, new Runnable() {
            public void run() { step(field, by); }
        });
        t.setContentDescription(spoken);
        row.addView(t, new LinearLayout.LayoutParams(px(40), px(44)));
    }

    private void build() {
        sheet = new Sheet(a, theme, "Pick a night", "Tap a day to see its sky. ✦ marks something special.");
        LinearLayout chips = new LinearLayout(a);
        chip(chips, "Tonight", 0);
        chip(chips, "Tomorrow", 1);
        int today = tonight().get(Calendar.DAY_OF_WEEK);
        int toSaturday = (Calendar.SATURDAY - today + 7) % 7;
        chip(chips, "Saturday", toSaturday == 0 ? 7 : toSaturday);
        sheet.body.addView(chips);

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        arrow(head, "«", "Previous year", Calendar.YEAR, -1);
        arrow(head, "‹", "Previous month", Calendar.MONTH, -1);
        title = Sheet.text(a, "", 18, theme.text);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        arrow(head, "›", "Next month", Calendar.MONTH, 1);
        arrow(head, "»", "Next year", Calendar.YEAR, 1);
        sheet.body.addView(head);

        grid = new LinearLayout(a);
        grid.setOrientation(LinearLayout.VERTICAL);
        sheet.body.addView(grid);
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        sheet.body.addView(list);
        fill();

        // any other date, such as a birthday, can be typed
        final LinearLayout typed = new LinearLayout(a);
        typed.setGravity(Gravity.CENTER_VERTICAL);
        typed.setPadding(0, px(8), 0, 0);
        final EditText in = new EditText(a);
        in.setHint("Or type it: 7/4/1990");
        in.setSingleLine();
        in.setInputType(InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_DATE);
        in.setTextColor(theme.text);
        in.setHintTextColor((theme.text & 0x00ffffff) | 0x77000000);
        in.setBackground(round(theme.button | 0xff000000));
        in.setPadding(px(16), px(10), px(16), px(10));
        typed.addView(in, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView go = tap("Go", 16, theme.panel | 0xff000000, new Runnable() {
            public void run() {
                Calendar c = parse(in.getText().toString());
                if (c == null) Toast.makeText(a, "Type month/day/year, from " + FIRST_YEAR + " to " + LAST_YEAR, Toast.LENGTH_LONG).show();
                else pick(c);
            }
        });
        go.setBackground(round(theme.accent));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(px(64), px(46));
        p.leftMargin = px(8);
        typed.addView(go, p);
        // the check mark on the keyboard does the same as Go
        in.setImeOptions(EditorInfo.IME_ACTION_DONE);
        in.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int action, KeyEvent key) {
                if (action != EditorInfo.IME_ACTION_DONE) return false;
                go.performClick();
                return true;
            }
        });
        sheet.footer(typed).button("Close", false, null).show();
    }

    static Calendar parse(String s) {
        SimpleDateFormat f = new SimpleDateFormat("M/d/yyyy", Locale.US);
        f.setLenient(false);
        String text = s.trim().replace('-', '/').replace('.', '/');
        ParsePosition end = new ParsePosition(0);
        Date d = f.parse(text, end);
        if (d == null || end.getIndex() != text.length()) return null;
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        c.set(Calendar.HOUR_OF_DAY, 12);
        int y = c.get(Calendar.YEAR);
        return y < FIRST_YEAR || y > LAST_YEAR ? null : c;
    }

    private LinearLayout week() {
        LinearLayout row = new LinearLayout(a);
        row.setBaselineAligned(false);
        grid.addView(row);
        return row;
    }

    private void fill() {
        title.setText(new SimpleDateFormat("MMMM yyyy", Locale.US).format(month.getTime()));
        grid.removeAllViews();
        LinearLayout row = week();
        for (String d : new String[]{"S", "M", "T", "W", "T", "F", "S"}) {
            TextView t = Sheet.text(a, d, 12, theme.accent);
            t.setGravity(Gravity.CENTER);
            row.addView(t, new LinearLayout.LayoutParams(0, px(24), 1));
        }
        row = week();
        int lead = month.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY, days = month.getActualMaximum(Calendar.DAY_OF_MONTH);
        Calendar tonight = tonight();
        Calendar end = (Calendar) month.clone();
        end.set(Calendar.DAY_OF_MONTH, days);
        List<Events.Event> events = Events.between(month.getTimeInMillis() + 12 * 3600000L, end.getTimeInMillis(), store.lat(), store.lon());
        Set<Integer> special = new HashSet<>();
        Calendar at = Calendar.getInstance();
        for (Events.Event e : events) {
            at.setTimeInMillis(e.day);
            if (e.here) special.add(at.get(Calendar.DAY_OF_MONTH));
        }
        for (int i = 0; i < 42; i++) {
            if (i > 0 && i % 7 == 0) row = week();
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, px(46), 1);
            p.setMargins(px(1), px(1), px(1), px(1));
            int n = i - lead + 1;
            if (n < 1 || n > days) {
                row.addView(new View(a), p);
                continue;
            }
            final Calendar day = (Calendar) month.clone();
            day.set(Calendar.DAY_OF_MONTH, n);
            String mark = moonMark(day);
            boolean isChosen = same(day, chosen), isTonight = same(day, tonight);
            String under = mark.isEmpty() ? "" : mark.equals("New") ? "● new" : "○ full";
            if (special.contains(n)) under = mark.isEmpty() ? "✦" : under + " ✦";
            TextView t = tap(under.isEmpty() ? String.valueOf(n) : n + "\n" + under, under.isEmpty() ? 16 : 12.5f, isChosen ? (theme.panel | 0xff000000) : theme.text, new Runnable() {
                        public void run() { pick(day); }
                    });
            if (isChosen) t.setBackground(round(theme.accent));
            else if (isTonight) {
                GradientDrawable g = round(0);
                g.setStroke(px(1.5f), theme.accent);
                t.setBackground(g);
            }
            row.addView(t, p);
        }
        listEvents(events);
    }

    /** This month's highlights under the grid; tapping one shows that night. */
    private void listEvents(List<Events.Event> events) {
        list.removeAllViews();
        SimpleDateFormat date = new SimpleDateFormat("EEE d", Locale.US);
        for (final Events.Event e : events) {
            TextView t = Sheet.text(a, "✦ " + date.format(new Date(e.day)) + "  " + e.title + (e.here ? "" : " (not from here)"), 14, theme.text);
            t.setPadding(px(8), px(9), px(8), px(9));
            if (!e.here) t.setAlpha(0.55f);
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    sheet.dialog.dismiss();
                    picked.event(e);
                }
            });
            list.addView(t);
        }
    }

    private static boolean same(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }
}
