package app.hourtimer;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class Restart extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        Notice.show(c);
    }
}
