package app.hourtimer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/** The notification. The phone counts the time itself, so the app doesn't have to stay awake. */
final class Notice {
    static final String TIMER = "timer";
    private static final String CHANNEL = "timer", FILE = "status", LIST = "timers";

    private Notice() {
    }

    static void keep(Context c, String list) {
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(LIST, list).apply();
    }

    static boolean any(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(LIST, "[]").length() > 2;
    }

    static void show(Context c) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        JSONArray all;
        try {
            all = new JSONArray(c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(LIST, "[]"));
        } catch (JSONException e) {
            all = new JSONArray();
        }
        if (all.length() == 0) {
            m.cancel(1);
            return;
        }
        int running = 0;
        JSONObject last = null;
        for (int i = 0; i < all.length(); i++) {
            if (all.optJSONObject(i).optLong("run") > 0) {
                running++;
                last = all.optJSONObject(i);
            }
        }
        JSONObject one = running == 1 ? last : running == 0 && all.length() == 1 ? all.optJSONObject(0) : null;

        NotificationChannel ch = new NotificationChannel(CHANNEL, c.getString(R.string.channel), NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        m.createNotificationChannel(ch);
        PendingIntent open = PendingIntent.getActivity(c, 0,
                new Intent(c, MainActivity.class).putExtra(TIMER, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.clock)
                .setColor(c.getColor(R.color.deep))
                .setCategory(Notification.CATEGORY_STOPWATCH)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setContentIntent(open);
        if (one == null) {
            b.setContentTitle(c.getString(R.string.app_name))
                    .setContentText(running > 0 ? running + " timers running" : all.length() + " timers paused");
        } else {
            long run = one.optLong("run");
            long time = one.optLong("acc") + (run > 0 ? Math.max(0, System.currentTimeMillis() - run) : 0);
            String name = one.optString("n");
            if (name.isEmpty()) name = c.getString(R.string.app_name);
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.notice);
            v.setTextViewText(R.id.name, run > 0 ? name : name + " · Paused");
            v.setViewVisibility(R.id.running, run > 0 ? View.VISIBLE : View.GONE);
            v.setViewVisibility(R.id.paused, run > 0 ? View.GONE : View.VISIBLE);
            if (run > 0) {
                v.setChronometer(R.id.running, SystemClock.elapsedRealtime() - time, null, true);
            } else {
                long s = time / 1000;
                v.setTextViewText(R.id.paused, String.format(Locale.CANADA, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60));
            }
            b.setStyle(new Notification.DecoratedCustomViewStyle()).setCustomContentView(v).setContentTitle(name);
        }
        m.notify(1, b.build());
    }
}
