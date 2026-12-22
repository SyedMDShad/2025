package com.saad.systools;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Home screen widget: Bitcoin price and the YES or NO answers. The page sends the content after every check. */
public class AnswerWidget extends AppWidgetProvider {
    private static final int[] ROWS = {R.id.row0, R.id.row1, R.id.row2, R.id.row3, R.id.row4};
    private static final int[] NAMES = {R.id.name0, R.id.name1, R.id.name2, R.id.name3, R.id.name4};
    private static final int[] ANSWERS = {R.id.answer0, R.id.answer1, R.id.answer2, R.id.answer3, R.id.answer4};

    static boolean used(Context c) { return ids(c).length > 0; }

    private static int[] ids(Context c) { return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, AnswerWidget.class)); }

    static void save(Context c, String json) {
        c.getSharedPreferences("widget", Context.MODE_PRIVATE).edit().putString("data", json).apply();
        for (int id : ids(c)) draw(c, id);
    }

    private static void draw(Context c, int id) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setOnClickPendingIntent(R.id.widget, PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        int height = m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        int room = height > 0 ? Math.max(0, (height - 46) / 25) : ROWS.length;
        JSONArray rows = new JSONArray();
        try {
            JSONObject d = new JSONObject(c.getSharedPreferences("widget", Context.MODE_PRIVATE).getString("data", "{}"));
            rows = d.optJSONArray("rows") == null ? rows : d.getJSONArray("rows");
            if (d.has("btc")) {
                v.setTextViewText(R.id.btc, "BTC " + d.getString("btc"));
                v.setTextViewText(R.id.change, d.optString("change"));
                v.setTextColor(R.id.change, d.optBoolean("up") ? 0xFF34D072 : 0xFFFF6259);
                v.setTextViewText(R.id.time, new SimpleDateFormat("d MMM HH:mm", Locale.ENGLISH).format(new Date(d.getLong("at"))));
            } else v.setTextViewText(R.id.time, "Open the app once");
        } catch (Exception e) { Log.e("AnswerWidget", "Bad widget data", e); }
        for (int i = 0; i < ROWS.length; i++) {
            JSONObject r = rows.optJSONObject(i);
            v.setViewVisibility(ROWS[i], r != null && i < room ? View.VISIBLE : View.GONE);
            if (r == null) continue;
            boolean yes = r.optBoolean("yes");
            v.setTextViewText(NAMES[i], r.optString("name"));
            v.setTextViewText(ANSWERS[i], yes ? "YES" : "NO");
            v.setInt(ANSWERS[i], "setBackgroundResource", !yes ? R.drawable.answer_no : r.optBoolean("sell") ? R.drawable.answer_sell : R.drawable.answer_yes);
        }
        m.updateAppWidget(id, v);
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) { for (int id : ids) draw(c, id); AlertJob.schedule(c); }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) { draw(c, id); }
}
