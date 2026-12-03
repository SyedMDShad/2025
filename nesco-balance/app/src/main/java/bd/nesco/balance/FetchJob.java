package bd.nesco.balance;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;
import android.webkit.ValueCallback;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Calendar;

/**
 * Runs after midnight without the app being opened: reads both meters and stores the raw
 * result. The app picks it up on its next start. Also holds the "skip the VPN" helper.
 */
public class FetchJob extends JobService {

    static final int JOB_ID = 4401;

    private final Handler h = new Handler(Looper.getMainLooper());
    private WebView web;
    private JobParameters params;
    private int idx = -1;
    private boolean submitted = false;
    private boolean done = false;

    private final Runnable timeout = new Runnable() {
        @Override
        public void run() {
            next();
        }
    };

    /** Plans the next run for 00:15 (any time up to 03:15 if the phone is busy or asleep). */
    static void schedule(Context c, boolean afterRun) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            if (!afterRun && js.getPendingJob(JOB_ID) != null) return;
            Calendar t = Calendar.getInstance();
            t.set(Calendar.HOUR_OF_DAY, 0);
            t.set(Calendar.MINUTE, 15);
            t.set(Calendar.SECOND, 0);
            t.set(Calendar.MILLISECOND, 0);
            if (afterRun || t.getTimeInMillis() <= System.currentTimeMillis()) t.add(Calendar.DAY_OF_MONTH, 1);
            long delay = Math.max(1000, t.getTimeInMillis() - System.currentTimeMillis());
            JobInfo ji = new JobInfo.Builder(JOB_ID, new ComponentName(c, FetchJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setMinimumLatency(delay)
                    .setOverrideDeadline(delay + 3 * 3600 * 1000L)
                    .setPersisted(true)
                    .build();
            js.schedule(ji);
        } catch (Exception ignored) {
        }
    }

    @Override
    public boolean onStartJob(JobParameters p) {
        params = p;
        done = false;
        Net.bindDirect(this);
        web = new WebView(getApplicationContext());
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                onPage(view);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) next();
            }
        });
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                start(0);
            }
        }, 1500);
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) {
        cleanup();
        return true;
    }

    private void cleanup() {
        done = true;
        h.removeCallbacksAndMessages(null);
        if (web != null) {
            try {
                web.destroy();
            } catch (Exception ignored) {
            }
            web = null;
        }
    }

    private void start(int i) {
        if (done || web == null) return;
        idx = i;
        submitted = false;
        h.removeCallbacks(timeout);
        h.postDelayed(timeout, 40000);
        web.loadUrl(MainActivity.PANEL_URL);
    }

    private void next() {
        if (done) return;
        h.removeCallbacks(timeout);
        if (idx + 1 < MainActivity.METERS.length) {
            start(idx + 1);
        } else {
            JobParameters p = params;
            cleanup();
            if (p != null) jobFinished(p, false);
            schedule(this, true);
        }
    }

    private void onPage(final WebView view) {
        if (done || idx < 0) return;
        final int my = idx;
        final String cust = MainActivity.METERS[my][1];
        try {
            view.evaluateJavascript(asset("read.js").replace("__CUST__", cust), new ValueCallback<String>() {
                @Override
                public void onReceiveValue(String value) {
                    if (done || my != idx || value == null) return;
                    try {
                        Object v = new JSONTokener(value).nextValue();
                        JSONObject o = new JSONObject(String.valueOf(v));
                        String state = o.optString("state");
                        if ("result".equals(state)) {
                            save(cust, o);
                            next();
                        } else if ("form".equals(state) && !submitted) {
                            submitted = true;
                            view.evaluateJavascript(asset("submit.js").replace("__CUST__", cust), null);
                        }
                    } catch (Exception ignored) {
                    }
                }
            });
        } catch (Exception e) {
            next();
        }
    }

    private void save(String cust, JSONObject o) {
        android.content.SharedPreferences p = getSharedPreferences("nesco", MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(p.getString("pend_" + cust, "[]"));
            JSONArray out = new JSONArray();
            for (int i = Math.max(0, arr.length() - 7); i < arr.length(); i++) out.put(arr.get(i));
            out.put(o);
            p.edit().putString("pend_" + cust, out.toString()).putString("raw_" + cust, o.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private String asset(String name) throws java.io.IOException {
        InputStream in = getAssets().open(name);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }

    /** Sends this app's traffic over the phone's own Wi-Fi/mobile network, not through a VPN. */
    static class Net {
        private static ConnectivityManager.NetworkCallback cb;
        private static volatile boolean bound = false;

        static synchronized void bindDirect(Context c) {
            if (cb != null) return;
            try {
                final ConnectivityManager cm = (ConnectivityManager) c.getApplicationContext()
                        .getSystemService(Context.CONNECTIVITY_SERVICE);
                NetworkRequest req = new NetworkRequest.Builder()
                        .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                        .build();
                cb = new ConnectivityManager.NetworkCallback() {
                    @Override
                    public void onAvailable(Network n) {
                        cm.bindProcessToNetwork(n);
                        bound = true;
                    }

                    @Override
                    public void onLost(Network n) {
                        cm.bindProcessToNetwork(null);
                        bound = false;
                    }
                };
                cm.requestNetwork(req, cb);
            } catch (Exception e) {
                cb = null;
            }
        }

        /** Waits (off the main thread) until the direct network is in use, up to ms. */
        static void await(long ms) {
            long end = System.currentTimeMillis() + ms;
            while (!bound && System.currentTimeMillis() < end) {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }
    }
}
