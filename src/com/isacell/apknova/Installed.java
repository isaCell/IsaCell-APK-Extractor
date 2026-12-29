package com.isacell.apknova;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** Android reports here how an installation is going. */
public class Installed extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        int status = i.getIntExtra("android.content.pm.extra.STATUS", -999);
        if (status == -1) {                                   // Android wants the person to confirm
            Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (ask != null) c.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else {
            String why = i.getStringExtra("android.content.pm.extra.STATUS_MESSAGE");
            Toast.makeText(c, status == 0 ? "Instalada" : "No se instaló" + (why == null ? "" : ": " + why), Toast.LENGTH_LONG).show();
        }
    }
}
