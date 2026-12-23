package com.kran.twopctstar;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Notifies when a favorite comes into view, then sets the alarm for the next check. */
public class Alerts extends BroadcastReceiver {
    private static final String CHANNEL = "favorites";
    private static final long REPEAT_GUARD = 14 * 3600000L; // once per night per favorite

    @Override
    public void onReceive(final Context c, Intent i) {
        final PendingResult done = goAsync();
        new Thread() {
            @Override
            public void run() {
                try {
                    AutoUpdate.schedule(c.getApplicationContext());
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
        if (s.favorites().isEmpty() || !s.on("alerts")) return;
        Sky sky = Sky.get(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        long now = System.currentTimeMillis(), wake = now + 6 * 3600000L;
        boolean[] dirs = dirs(s);
        for (String key : s.favorites()) {
            Sky.Obj o = sky.byKey.get(key);
            if (o == null) continue;
            long told = s.p.getLong("told:" + key, 0), from = Math.max(now, told + REPEAT_GUARD);
            if (from == now && Visibility.visible(o, now, s.lat(), s.lon(), s.minAlt(), dirs) && nm.areNotificationsEnabled()) {
                double[] e = o.enu(now, s.lat(), s.lon());
                notify(c, key.hashCode(), "★ In view: " + o.name,
                        "Look " + Astro.compass(Astro.azimuth(e)) + ", " + Math.round(Astro.altitude(e)) + "° up. Tap to be guided to it.", key);
                s.p.edit().putLong("told:" + key, now).apply();
                from = now + REPEAT_GUARD;
            }
            long t = Visibility.next(o, Math.max(from, now + 300000), 30, s.lat(), s.lon(), s.minAlt(), dirs);
            if (t > 0) wake = Math.min(wake, t);
        }
        // inexact on purpose: needs no exact alarm permission and saves battery
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, wake, pi);
    }

    static void notify(Context c, int id, String title, String text, String key) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Favorite is in view", NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(c, MainActivity.class).putExtra("key", key).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, id, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        nm.notify(id, new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_star).setContentTitle(title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(pi).setAutoCancel(true).build());
    }
}
