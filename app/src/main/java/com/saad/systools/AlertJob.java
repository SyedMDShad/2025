package com.saad.systools;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

/** Runs about every 15 minutes: loads the check page unseen, which decides and sends alerts. */
public class AlertJob extends JobService {
    private static final int ID = 7;
    private static final String PAGE = "https://syedmdshad.github.io/2025/alerts.html";
    private final Handler main = new Handler(Looper.getMainLooper());
    private WebView web;

    static void schedule(Context c) {
        try { // a problem with alerts must never close the app
            JobScheduler s = c.getSystemService(JobScheduler.class);
            if (s.getPendingJob(ID) != null) return;
            s.schedule(new JobInfo.Builder(ID, new ComponentName(c, AlertJob.class))
                    .setPeriodic(15 * 60 * 1000L)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY) // needs ACCESS_NETWORK_STATE since Android 14
                    .setPersisted(true).build());
        } catch (RuntimeException e) {
            Log.e("AlertJob", "Background check could not be scheduled", e);
        }
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        if (!Alerts.allowed(this) && !AnswerWidget.used(this)) return false;
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true); // same storage as the app: trades and settings
        web.addJavascriptInterface(new Bridge(params), "Android");
        web.loadUrl(PAGE);
        main.postDelayed(() -> finish(params), 90000); // never hang without internet
        return true;
    }

    private void finish(JobParameters params) {
        if (web == null) return;
        close();
        jobFinished(params, false);
    }

    private void close() {
        main.removeCallbacksAndMessages(null);
        if (web != null) { web.destroy(); web = null; }
    }

    @Override
    public boolean onStopJob(JobParameters params) { close(); return true; }

    private class Bridge {
        private final JobParameters params;
        Bridge(JobParameters params) { this.params = params; }

        @JavascriptInterface
        public String alertsState() { return Alerts.allowed(AlertJob.this) ? "on" : "off"; }

        @JavascriptInterface
        public void notifyUser(String title, String body, String key) { Alerts.show(AlertJob.this, title, body, key); }

        @JavascriptInterface
        public void widget(String json) { AnswerWidget.save(AlertJob.this, json); }

        @JavascriptInterface
        public void done() { main.postDelayed(() -> finish(params), 1000); } // let the page save what it sent
    }
}
