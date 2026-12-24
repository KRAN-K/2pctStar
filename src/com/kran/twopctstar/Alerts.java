package com.kran.twopctstar;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Notifies about sky events and when a favorite comes into view, then sets the alarm for the next check. */
public class Alerts extends BroadcastReceiver {
    static final String NIGHTLY = "com.kran.twopctstar.NIGHTLY";
    private static final String CHANNEL = "favorites";
    private static final long REPEAT_GUARD = 14 * 3600000L; // once per night per favorite

    @Override
    public void onReceive(final Context c, Intent i) {
        final PendingResult done = goAsync();
        final boolean night = NIGHTLY.equals(i.getAction());
        new Thread() {
            @Override
            public void run() {
                try {
                    AutoUpdate.schedule(c.getApplicationContext());
                    if (night) AutoUpdate.soon(c.getApplicationContext());
                    check(c.getApplicationContext());
                } finally {
                    done.finish();
                }
            }
        }.start();
    }

    static boolean[] dirs(Store s) { return new boolean[]{s.dir(0), s.dir(1), s.dir(2), s.dir(3)}; }

    public static synchronized void check(Context c) {
        Store s = new Store(c);
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, new Intent(c, Alerts.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        am.cancel(pi);
        boolean favorites = !s.favorites().isEmpty() && s.on("alerts"), events = s.on("eventAlerts");
        if (!favorites && !events) return;
        Sky sky = Sky.get(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        long now = System.currentTimeMillis(), wake = now + 6 * 3600000L;
        boolean[] dirs = dirs(s);
        if (events) wake = Math.min(wake, events(c, s, now));
        if (favorites) for (String key : s.favorites()) {
            Sky.Obj o = sky.byKey.get(key);
            if (o == null) continue;
            long told = s.p.getLong("told:" + key, 0), from = Math.max(now, told + REPEAT_GUARD);
            if (from == now && Visibility.visible(o, now, s.lat(), s.lon(), s.minAlt(), dirs) && nm.areNotificationsEnabled()) {
                double[] e = o.enu(now, s.lat(), s.lon());
                notify(c, key.hashCode(), "★ " + o.name, Astro.compass(Astro.azimuth(e)) + " · " + Math.round(Astro.altitude(e)) + "° up", key);
                s.p.edit().putLong("told:" + key, now).apply();
                from = now + REPEAT_GUARD;
            }
            long t = Visibility.next(o, Math.max(from, now + 300000), 30, s.lat(), s.lon(), s.minAlt(), dirs);
            if (t > 0) wake = Math.min(wake, t);
        }
        // inexact on purpose: needs no exact alarm permission and saves battery
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, wake, pi);
    }

    /** Tells about sky events that are due and returns when the next one will be. */
    private static long events(Context c, Store s, long now) {
        long next = Long.MAX_VALUE;
        if (!c.getSystemService(NotificationManager.class).areNotificationsEnabled()) return next;
        for (Events.Event e : Events.between(now - 86400000L, now + 2 * 86400000L, s.lat(), s.lon())) {
            if (!e.here) continue;
            boolean solar = e.id.startsWith("solar");
            // 5 PM that day; three hours ahead for the Sun; big ones also the evening before
            long today = solar ? e.when - 3 * 3600000L : e.day + 5 * 3600000L;
            long[] at = e.big ? new long[]{e.day - 19 * 3600000L, today} : new long[]{today};
            for (int i = 0; i < at.length; i++) {
                boolean early = at.length == 2 && i == 0;
                long until = early ? today : Math.max(today + 6 * 3600000L, e.when + 3600000L);
                String told = "ev:" + e.id + (early ? ":early" : "");
                if (s.p.getBoolean(told, false) || now >= until) continue;
                if (now < at[i]) {
                    next = Math.min(next, at[i]);
                    continue;
                }
                String when = early ? "Tomorrow" : solar ? "Today" : "Tonight";
                post(c, "events", "Sky events", e.id.hashCode(), "✦ " + e.title, when + " · " + clock(e.when), e.detail,
                        new Intent(c, MainActivity.class).putExtra("key", e.key).putExtra("night", e.when));
                s.p.edit().putBoolean(told, true).apply();
            }
        }
        return next;
    }

    private static String clock(long t) { return new java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(new java.util.Date(t)); }

    static void notify(Context c, int id, String title, String text, String key) {
        post(c, CHANNEL, "Favorite is in view", id, title, text, text, new Intent(c, MainActivity.class).putExtra("key", key));
    }

    private static void post(Context c, String channel, String channelName, int id, String title, String text, String more, Intent open) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(channel, channelName, NotificationManager.IMPORTANCE_DEFAULT));
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, id, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        nm.notify(id, new Notification.Builder(c, channel).setSmallIcon(R.drawable.ic_star).setContentTitle(title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(more)).setContentIntent(pi).setAutoCancel(true).build());
    }
}
