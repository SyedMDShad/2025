package com.saad.systools;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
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
    private File pendingApk;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        int background = getColor(R.color.background); // follows light or dark mode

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
                view.loadDataWithBaseURL(null,
                        "<meta name='color-scheme' content='light dark'><body style='text-align:center;font-family:sans-serif;padding-top:40vh'>"
                        + "No internet<br><br><a style='color:#0a84ff' href='" + URL + "'>Try again</a></body>",
                        "text/html", "utf-8", null);
            }
        });

        // Keep content clear of the system bars on new Android versions
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(background);
        root.setFitsSystemWindows(true);
        root.addView(web);
        setContentView(root);
        web.loadUrl(URL);

        // Back gesture: the page closes its top screen first; only then does the app close
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        }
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
    protected void onResume() {
        super.onResume();
        web.onResume();
        if (pendingApk != null && getPackageManager().canRequestPackageInstalls()) { File f = pendingApk; pendingApk = null; launchInstall(f); }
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
