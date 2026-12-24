package com.kran.twopctstar;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import org.json.JSONException;

/**
 * Downloads new versions and installs them. Android only accepts an APK signed with the same key, and
 * on Android 12 and newer an app may update itself without a prompt once installs are allowed.
 */
public class AutoUpdate extends JobService {
    private static final int DAILY = 1, SOON = 2;
    private static final String CHANNEL = "updates";
    private static final long MAX_APK = 30_000_000;

    static void schedule(Context c) {
        nightly(c);
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js.getPendingJob(DAILY) != null) return; // rescheduling would restart the wait
        js.schedule(job(c, DAILY).setPeriodic(12 * 3600000L).setPersisted(true).build());
    }

    /** An alarm for about 3 AM, which wakes even a sleeping phone to check and install. */
    private static void nightly(Context c) {
        java.util.Calendar next = java.util.Calendar.getInstance();
        next.set(java.util.Calendar.HOUR_OF_DAY, 3);
        next.set(java.util.Calendar.MINUTE, 0);
        next.set(java.util.Calendar.SECOND, 0);
        next.set(java.util.Calendar.MILLISECOND, 0);
        if (next.getTimeInMillis() <= System.currentTimeMillis()) next.add(java.util.Calendar.DAY_OF_MONTH, 1);
        PendingIntent pi = PendingIntent.getBroadcast(c, 1, new Intent(c, Alerts.class).setAction(Alerts.NIGHTLY),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), pi);
    }

    /** Used when the app is closed while a newer version is known. */
    static void soon(Context c) {
        c.getSystemService(JobScheduler.class).schedule(job(c, SOON).setMinimumLatency(5000).build());
    }

    private static JobInfo.Builder job(Context c, int id) {
        return new JobInfo.Builder(id, new ComponentName(c, AutoUpdate.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
    }

    @Override
    public boolean onStartJob(final JobParameters p) {
        new Thread() {
            @Override
            public void run() {
                try {
                    background(getApplicationContext());
                } finally {
                    jobFinished(p, false);
                }
            }
        }.start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) { return false; }

    static int installed(Context c) {
        try {
            return (int) c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Never interrupts: does nothing while the app is on screen. */
    static void background(Context c) {
        Store s = new Store(c);
        if (MainActivity.visible) return;
        String token = s.p.getString("token", "");
        try {
            Updater.Release r = Updater.fetch(token);
            if (r.code <= installed(c)) return;
            s.p.edit().putInt("newCode", r.code).putString("newName", r.name).putString("newNotes", r.notes).apply();
            if (c.getPackageManager().canRequestPackageInstalls()) install(c, token);
            else notice(c, "Version " + r.name + " is available", "Open the app to allow automatic updates.",
                    new Intent(c, MainActivity.class));
        } catch (IOException | JSONException e) {
            // offline or no key yet: the next run tries again
        }
    }

    /** Streams the APK into an install session and commits it. Blocking. */
    static synchronized void install(Context c, String token) throws IOException {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        for (PackageInstaller.SessionInfo old : pi.getMySessions()) {
            try {
                pi.abandonSession(old.getSessionId());
            } catch (SecurityException ignored) {
                // already finished
            }
        }
        HttpURLConnection http = Updater.open(Updater.apkUrl, token);
        int id = -1;
        boolean committed = false;
        try (InputStream in = http.getInputStream()) {
            id = pi.createSession(params);
            try (PackageInstaller.Session session = pi.openSession(id)) {
                try (OutputStream out = session.openWrite("app.apk", 0, -1)) {
                    byte[] b = new byte[65536];
                    long total = 0;
                    for (int n; (n = in.read(b)) > 0; ) {
                        total += n;
                        if (total > MAX_APK) throw new IOException("The download is too large.");
                        out.write(b, 0, n);
                    }
                    session.fsync(out);
                }
                // the system fills in the result, so this has to be mutable; it is explicit and private
                PendingIntent result = PendingIntent.getBroadcast(c, id, new Intent(c, UpdateResult.class),
                        PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
                session.commit(result.getIntentSender());
                committed = true;
            }
        } finally {
            http.disconnect();
            if (!committed && id >= 0) pi.abandonSession(id);
        }
    }

    /** A silent notification; tapping it opens the given screen. */
    static void notice(Context c, String title, String text, Intent open) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_LOW));
        PendingIntent tap = PendingIntent.getActivity(c, 7, open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        nm.notify(7, new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_star).setContentTitle(title).setContentText(text)
                .setContentIntent(tap).setAutoCancel(true).build());
    }
}
