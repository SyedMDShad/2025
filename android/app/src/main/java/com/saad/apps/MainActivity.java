package com.saad.apps;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.util.Base64;
import android.webkit.*;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** A WebView shell around the bundled web app, plus the few native features it needs. */
public class MainActivity extends Activity {
    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private TextToSpeech tts;
    private Scanner scanner;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setFitsSystemWindows(true);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                // Only bundled pages stay inside the app, so remote pages never reach the bridge.
                if (r.getUrl().toString().startsWith("file:///android_asset/")) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (Exception ignored) { }
                return true;
            }
        });
        s.setGeolocationEnabled(true);
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                // Only the bundled namaz app asks for location (prayer times and qibla).
                cb.invoke(origin, BuildConfig.APP.equals("namaz"), false);
            }
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                try { startActivityForResult(i, 1); } catch (Exception e) { fileCallback = null; return false; }
                return true;
            }
        });
        if (BuildConfig.APP.equals("reminder")) {
            if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
            tts = new TextToSpeech(this, st -> { if (st == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("bn", "BD")); });
        }
        if (BuildConfig.APP.equals("cleaner") && Build.VERSION.SDK_INT < 30)
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}, 3);
        if (BuildConfig.APP.equals("learn")) tts = new TextToSpeech(this, st -> { });
        if (BuildConfig.APP.equals("namaz")) {
            tts = new TextToSpeech(this, st -> { });
            java.util.List<String> want = new java.util.ArrayList<>(java.util.Arrays.asList(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION));
            if (Build.VERSION.SDK_INT >= 33) want.add(Manifest.permission.POST_NOTIFICATIONS);
            requestPermissions(want.toArray(new String[0]), 4);
        }
        web.loadUrl("file:///android_asset/" + BuildConfig.APP + "/index.html");
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == 1 && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            fileCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    private void toast(String t) { runOnUiThread(() -> Toast.makeText(this, t, Toast.LENGTH_LONG).show()); }

    private void js(String fn, String arg) { runOnUiThread(() -> web.evaluateJavascript("window." + fn + "(" + arg + ")", null)); }

    private void write(String name, byte[] data, String mime) {
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, name);
            v.put(MediaStore.Downloads.MIME_TYPE, mime);
            Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(data); }
            toast("Downloads ফোল্ডারে সেভ হয়েছে: " + name);
        } catch (Exception e) { toast("সেভ হয়নি: " + e.getMessage()); }
    }

    private class Bridge {
        @JavascriptInterface public void saveFile(String name, String text) { write(name, text.getBytes(StandardCharsets.UTF_8), "application/octet-stream"); }

        @JavascriptInterface public void saveBase64(String name, String b64, String mime) { write(name, Base64.decode(b64, Base64.DEFAULT), mime); }

        @JavascriptInterface public void print() {
            runOnUiThread(() -> getSystemService(PrintManager.class).print("document", web.createPrintDocumentAdapter("document"), null));
        }

        @JavascriptInterface public void setAlarms(String json) { Alarms.replace(getApplicationContext(), json); }

        @JavascriptInterface public void speak(String text) { if (tts != null) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "r"); }

        @JavascriptInterface public void speakLang(String text, String lang) {
            if (tts == null) return;
            tts.setLanguage(Locale.forLanguageTag(lang));
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "l");
        }

        @JavascriptInterface public void download(String url, String token, String name) {
            try {
                DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
                r.addRequestHeader("X-Token", token);
                r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, new File(name).getName());
                r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                getSystemService(DownloadManager.class).enqueue(r);
                toast("ডাউনলোড শুরু হয়েছে");
            } catch (Exception e) { toast("ডাউনলোড হয়নি: " + e.getMessage()); }
        }

        @JavascriptInterface public boolean wol(String mac) {
            String[] parts = mac.trim().split("[:-]");
            if (parts.length != 6) return false;
            try {
                byte[] packet = new byte[102];
                for (int i = 0; i < 6; i++) packet[i] = (byte) 0xff;
                for (int i = 6; i < 102; i++) packet[i] = (byte) Integer.parseInt(parts[i % 6], 16);
                new Thread(() -> {
                    try (DatagramSocket sock = new DatagramSocket()) {
                        sock.setBroadcast(true);
                        sock.send(new DatagramPacket(packet, packet.length, InetAddress.getByName("255.255.255.255"), 9));
                    } catch (Exception e) { toast("Wake পাঠানো যায়নি: " + e.getMessage()); }
                }).start();
                return true;
            } catch (Exception e) { return false; }
        }

        @JavascriptInterface public boolean hasStorage() {
            return Build.VERSION.SDK_INT >= 30 ? Environment.isExternalStorageManager()
                    : checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == 0;
        }

        @JavascriptInterface public void askStorage() {
            if (Build.VERSION.SDK_INT >= 30)
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
            else requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 3);
        }

        @JavascriptInterface public void scan(String minBytes) {
            if (scanner == null) scanner = new Scanner();
            new Thread(() -> {
                try {
                    JSONObject r = scanner.scan(Environment.getExternalStorageDirectory(), Long.parseLong(minBytes.split("\\.")[0]),
                            t -> js("onScanProgress", JSONObject.quote(t)));
                    js("onScan", r.toString());
                } catch (Throwable e) { js("onScanProgress", JSONObject.quote("সমস্যা: " + e.getMessage())); }
            }).start();
        }

        @JavascriptInterface public void deleteFiles(String json) {
            if (scanner == null) return;
            new Thread(() -> {
                try { js("onDeleted", scanner.delete(new JSONArray(json)).toString()); }
                catch (Exception e) { toast("মোছা যায়নি: " + e.getMessage()); }
            }).start();
        }
    }
}
