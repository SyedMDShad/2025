package com.saad.systools;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

public class MainActivity extends Activity {
    private static final String URL = "https://syedmdshad.github.io/2025/app.html";
    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        int background = getColor(R.color.background); // follows light or dark mode

        web = new WebView(this);
        web.setBackgroundColor(background);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        web.setWebChromeClient(new WebChromeClient()); // default browser behaviour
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
    }

    // Back gesture closes the chart screen first, then the app
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    @Override
    protected void onPause() { super.onPause(); web.onPause(); }

    @Override
    protected void onResume() { super.onResume(); web.onResume(); }
}
