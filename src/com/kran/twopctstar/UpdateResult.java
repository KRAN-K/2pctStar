package com.kran.twopctstar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Hears back from the system installer. A successful update replaces the app, so there is little to do then. */
public class UpdateResult extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm == null) return;
            if (MainActivity.visible) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            else AutoUpdate.notice(c, "Update ready", "Tap to install it.", confirm);
        } else if (status != PackageInstaller.STATUS_SUCCESS && MainActivity.visible) {
            String why = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Toast.makeText(c, "Update not installed" + (why == null ? "" : ": " + why), Toast.LENGTH_LONG).show();
        }
    }
}
