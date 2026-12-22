package com.saad.systools;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.window.OnBackInvokedDispatcher;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    private static final String URL = "https://syedmdshad.github.io/2025/app.html";
    private static final String UPDATE_PREFIX = "https://github.com/SyedMDShad/2025/releases/download/";
    private WebView web;
    private FrameLayout root;
    private boolean offline;
    private final Runnable retry = () -> web.loadUrl(URL);
    private File pendingApk;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // The page tells its colours through Bridge.bars; the last ones are used until it has loaded
        int background = getPreferences(MODE_PRIVATE).getInt("background", getColor(R.color.background));

        web = new WebView(this);
        web.setBackgroundColor(background);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (!request.isForMainFrame()) return;
                if (!offline) { // no internet: open the saved page first
                    offline = true;
                    view.getSettings().setCacheMode(WebSettings.LOAD_CACHE_ELSE_NETWORK);
                    view.loadUrl(URL);
                    return;
                }
                view.loadDataWithBaseURL(null,
                        "<meta name='color-scheme' content='light dark'><body style='text-align:center;font-family:sans-serif;padding-top:40vh'>"
                        + "No internet<br><br><a style='color:#0a84ff' href='" + URL + "'>Try again</a></body>",
                        "text/html", "utf-8", null);
                offline = false;
                root.removeCallbacks(retry);
                root.postDelayed(retry, 6000); // open by itself when the internet is back
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request.getUrl().toString().startsWith("https://syedmdshad.github.io/2025/")) { offline = false; return false; }
                return true; // nothing else is ever opened inside the app
            }
        });

        // Keep content clear of the system bars on new Android versions
        root = new FrameLayout(this);
        root.setBackgroundColor(background);
        root.setFitsSystemWindows(true);
        root.addView(web);
        setContentView(root);
        setBars(background, androidx.core.graphics.ColorUtils.calculateLuminance(background) > 0.5);
        web.loadUrl(URL);
        if (Alerts.allowed(this)) AlertJob.schedule(this);

        // Back gesture: the page closes its top screen first; only then does the app close
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        }
    }

    @SuppressWarnings("deprecation")
    private void setBars(int color, boolean light) {
        root.setBackgroundColor(color);
        web.setBackgroundColor(color);
        getWindow().setStatusBarColor(color);
        getWindow().setNavigationBarColor(color);
        int flags = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(light ? flags : 0);
    }

    private void handleBack() {
        web.evaluateJavascript("(window.appBack ? window.appBack() : false)", value -> {
            if ("true".equals(value)) return;          // the page closed its top screen
            if (web.canGoBack()) web.goBack();          // older page without appBack: use history
            else finish();
        });
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() { handleBack(); }

    @Override
    protected void onPause() { super.onPause(); web.onPause(); }

    @Override
    protected void onDestroy() { root.removeCallbacks(retry); super.onDestroy(); }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        if (Alerts.allowed(this)) AlertJob.schedule(this);
        alertsChanged();
        if (pendingApk != null && getPackageManager().canRequestPackageInstalls()) { File f = pendingApk; pendingApk = null; launchInstall(f); }
    }

    // Ask for notifications first, then ask Android not to put the background check to sleep
    private void enableAlerts() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                && !getPreferences(MODE_PRIVATE).getBoolean("asked", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("asked", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            return;
        }
        if (!Alerts.allowed(this)) { // refused before: only the settings screen can change it
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
            return;
        }
        alertsReady();
    }

    @android.annotation.SuppressLint("BatteryLife")
    private void alertsReady() {
        AlertJob.schedule(this);
        Alerts.show(this, "Alerts are on", "You will get buy and sell messages here.", "ready");
        PowerManager power = getSystemService(PowerManager.class);
        if (!power.isIgnoringBatteryOptimizations(getPackageName())) {
            try { startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))); }
            catch (Exception e) { /* some phones do not have this screen */ }
        }
        alertsChanged();
    }

    private void alertsChanged() { web.evaluateJavascript("window.onAlertsChanged && window.onAlertsChanged()", null); }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        super.onRequestPermissionsResult(code, names, results);
        if (code == 1 && Alerts.allowed(this)) alertsReady(); else alertsChanged();
    }

    private void status(String message) {
        runOnUiThread(() -> web.evaluateJavascript("window.onUpdateStatus && window.onUpdateStatus(" + org.json.JSONObject.quote(message) + ")", null));
    }

    private void launchInstall(File apk) {
        if (!getPackageManager().canRequestPackageInstalls()) {
            pendingApk = apk;
            status("Allow installing from this app on the next screen, then come back.");
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            return;
        }
        Uri uri = FileProvider.getUriForFile(this, "com.saad.systoolsapp.files", apk);
        Intent intent = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        status("Tap Install on the next screen.");
        startActivity(intent);
    }

    private class Bridge {
        @JavascriptInterface
        public String version() {
            try { return String.valueOf(getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode()); }
            catch (Exception e) { return "0"; }
        }

        @JavascriptInterface
        public void bars(String hex, boolean light) {
            int color;
            try { color = android.graphics.Color.parseColor(hex.length() == 4 ? "#" + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2) + hex.charAt(3) + hex.charAt(3) : hex); }
            catch (RuntimeException e) { return; }
            getPreferences(MODE_PRIVATE).edit().putInt("background", color).apply();
            runOnUiThread(() -> {
                root.removeCallbacks(retry);
                setBars(color, light);
                // The page is running, so its files are loaded: later requests use the network again
                root.postDelayed(() -> web.getSettings().setCacheMode(WebSettings.LOAD_DEFAULT), 5000);
            });
        }

        @JavascriptInterface
        public void widget(String json) { AnswerWidget.save(MainActivity.this, json); }

        @JavascriptInterface
        public void addWidget() {
            runOnUiThread(() -> {
                android.appwidget.AppWidgetManager m = getSystemService(android.appwidget.AppWidgetManager.class);
                if (m.isRequestPinAppWidgetSupported()) m.requestPinAppWidget(new android.content.ComponentName(MainActivity.this, AnswerWidget.class), null, null);
                else android.widget.Toast.makeText(MainActivity.this, "Hold the home screen and choose Widgets", android.widget.Toast.LENGTH_LONG).show();
            });
        }

        @JavascriptInterface
        public String alertsState() { return Alerts.allowed(MainActivity.this) ? "on" : "off"; }

        @JavascriptInterface
        public void enableAlerts() { runOnUiThread(MainActivity.this::enableAlerts); }

        @JavascriptInterface
        public void notifyUser(String title, String body, String key) { Alerts.show(MainActivity.this, title, body, key); }

        @JavascriptInterface
        public void copy(String text) {
            runOnUiThread(() -> getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Backup", text)));
        }

        @JavascriptInterface
        public void install(String url) {
            if (url == null || !url.startsWith(UPDATE_PREFIX)) { status("Update link is not allowed."); return; }
            new Thread(() -> {
                try {
                    File dir = new File(getCacheDir(), "updates");
                    dir.mkdirs();
                    File apk = new File(dir, "SystemTools.apk");
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(15000); c.setReadTimeout(30000);
                    long total = c.getContentLengthLong(), done = 0; int shown = -1;
                    try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(apk)) {
                        byte[] buffer = new byte[65536]; int n;
                        while ((n = in.read(buffer)) > 0) {
                            out.write(buffer, 0, n); done += n;
                            int pct = total > 0 ? (int) (done * 100 / total) : -1;
                            if (pct != shown && pct % 10 == 0) { shown = pct; status("Downloading... " + pct + "%"); }
                        }
                    }
                    runOnUiThread(() -> launchInstall(apk));
                } catch (Exception e) {
                    status("Download failed. Check internet and try again.");
                }
            }).start();
        }
    }
}
