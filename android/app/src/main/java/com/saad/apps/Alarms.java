package com.saad.apps;

import android.app.*;
import android.content.*;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Locale;

/** Schedules reminder notifications; repeats daily until the reminder is marked done. */
public class Alarms extends BroadcastReceiver {
    private static final String PREFS = "alarms", KEY = "list", CHANNEL = "reminders";

    static void replace(Context c, String json) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray old = new JSONArray(p.getString(KEY, "[]"));
            for (int i = 0; i < old.length(); i++) c.getSystemService(AlarmManager.class).cancel(intent(c, old.getJSONObject(i).getString("id")));
            p.edit().putString(KEY, json).apply();
            scheduleAll(c);
        } catch (Exception ignored) { }
    }

    private static PendingIntent intent(Context c, String id) {
        Intent i = new Intent(c, Alarms.class).setAction("fire").setData(android.net.Uri.parse("reminder:" + id));
        return PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static void set(Context c, String id, long at) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(c, id)); }
        catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(c, id)); }
    }

    private static void scheduleAll(Context c) throws org.json.JSONException {
        JSONArray a = new JSONArray(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]"));
        long now = System.currentTimeMillis();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            long at = o.getLong("at");
            if (at <= now) {
                // Overdue: ring at once if never notified for this due time, else keep the daily repeat.
                long last = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("n_" + o.getString("id"), 0);
                at = last < at ? now + 3000 : Math.max(now + 3000, last + AlarmManager.INTERVAL_DAY);
            }
            set(c, o.getString("id"), at);
        }
    }

    @Override
    public void onReceive(Context c, Intent in) {
        try {
            if (!"fire".equals(in.getAction())) { scheduleAll(c); return; }
            String id = in.getData().getSchemeSpecificPart();
            JSONArray a = new JSONArray(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (!o.getString("id").equals(id)) continue;
                NotificationManager nm = c.getSystemService(NotificationManager.class);
                nm.createNotificationChannel(new NotificationChannel(CHANNEL, "রিমাইন্ডার", NotificationManager.IMPORTANCE_HIGH));
                c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("n_" + id, System.currentTimeMillis()).apply();
                PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
                nm.notify(id.hashCode(), new Notification.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.ic_popup_reminder)
                        .setContentTitle(o.getString("title")).setContentText(o.getString("text")).setContentIntent(open).setAutoCancel(true).build());
                set(c, id, System.currentTimeMillis() + AlarmManager.INTERVAL_DAY);
                String speak = o.optString("speak");
                if (!speak.isEmpty()) speak(c.getApplicationContext(), speak);
            }
        } catch (Exception ignored) { }
    }

    private void speak(Context c, String text) {
        PendingResult pending = goAsync();
        TextToSpeech[] t = new TextToSpeech[1];
        t[0] = new TextToSpeech(c, status -> {
            if (status == TextToSpeech.SUCCESS) {
                t[0].setLanguage(new Locale("bn", "BD"));
                t[0].speak(text, TextToSpeech.QUEUE_FLUSH, null, "alarm");
            }
        });
        new Handler(Looper.getMainLooper()).postDelayed(() -> { t[0].shutdown(); pending.finish(); }, 9000);
    }
}
