package com.shad.photosearch;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;
import com.google.mlkit.vision.common.InputImage;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** QR and barcode scanner, with the last 50 scans kept on the phone. */
class Scanner {

    private final ToolActivity a;
    private LinearLayout list;

    Scanner(ToolActivity a) { this.a = a; }

    private SharedPreferences prefs() { return a.getSharedPreferences("scans", Context.MODE_PRIVATE); }

    void start() {
        a.body.removeAllViews();
        a.body.addView(a.note("Scan QR codes and barcodes: Wi-Fi, links, phone numbers, product codes and more."));
        a.body.addView(a.bigButton("⌗", "Scan with camera", "Point at a code", Tools.COLORS[Tools.SCAN], v -> camera()));
        a.body.addView(a.bigButton("▣", "Scan a photo", "Find codes in a saved picture", Tools.COLORS[Tools.COLLAGE], v -> a.pickMedia("image/*", 1)));
        a.body.addView(a.heading("History"));
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        a.body.addView(list);
        showHistory();
        if (a.getIntent().getBooleanExtra("camera", false)) { a.getIntent().removeExtra("camera"); camera(); }
    }

    private void camera() {
        GmsBarcodeScanning.getClient(a).startScan()
                .addOnSuccessListener(b -> add(b))
                .addOnFailureListener(e -> a.toast("Camera scanner is not ready: " + e.getMessage()));
    }

    void picked(Uri uri) {
        a.showBusy("Looking for codes…", -1);
        try {
            BarcodeScanning.getClient().process(InputImage.fromFilePath(a, uri))
                    .addOnSuccessListener(codes -> {
                        a.hideBusy();
                        if (codes.isEmpty()) a.toast("No code found in this photo.");
                        for (Barcode b : codes) add(b);
                    })
                    .addOnFailureListener(e -> { a.hideBusy(); a.toast("Could not read: " + e.getMessage()); });
        } catch (Exception e) {
            a.hideBusy();
            a.toast("Could not open the photo.");
        }
    }

    private void add(Barcode b) {
        String raw = b.getRawValue();
        if (raw == null) return;
        try {
            JSONArray old = history();
            JSONArray next = new JSONArray();
            next.put(new JSONObject().put("v", raw).put("t", b.getValueType()).put("at", System.currentTimeMillis()));
            for (int i = 0; i < old.length() && next.length() < 50; i++) {
                if (!old.getJSONObject(i).optString("v").equals(raw)) next.put(old.getJSONObject(i));
            }
            prefs().edit().putString("list", next.toString()).apply();
        } catch (Exception ignored) { }
        showHistory();
    }

    private JSONArray history() {
        try { return new JSONArray(prefs().getString("list", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    private void showHistory() {
        list.removeAllViews();
        JSONArray h = history();
        if (h.length() == 0) {
            list.addView(a.note("Nothing scanned yet."));
            return;
        }
        SimpleDateFormat when = new SimpleDateFormat("d MMM, h:mm a", Locale.US);
        for (int i = 0; i < h.length(); i++) {
            JSONObject o = h.optJSONObject(i);
            if (o == null) continue;
            list.addView(card(o.optString("v"), o.optInt("t"), when.format(new Date(o.optLong("at")))));
        }
    }

    private View card(String value, int type, String when) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(12));
        c.setBackground(Ui.panel(a, a.dp(18)));
        String kind = kind(value, type);
        c.addView(Ui.text(a, kind + "  ·  " + when, 12, Ui.BLUE, true));
        String shown = value;
        String wifiPass = null;
        if (value.startsWith("WIFI:")) {
            String ssid = field(value, "S"), pass = field(value, "P");
            shown = "Network: " + ssid + (pass.isEmpty() ? "" : "\nPassword: " + pass);
            wifiPass = pass;
        }
        TextView t = Ui.text(a, shown, 16, Ui.fg(a), false);
        t.setTextIsSelectable(true);
        t.setPadding(0, a.dp(4), 0, a.dp(8));
        c.addView(t);
        LinearLayout row = new LinearLayout(a);
        String copyValue = wifiPass != null && !wifiPass.isEmpty() ? wifiPass : value;
        row.addView(a.smallButton(wifiPass != null ? "Copy password" : "Copy", v -> a.copy(copyValue)));
        Intent open = openIntent(value);
        if (open != null) {
            row.addView(new View(a), new LinearLayout.LayoutParams(a.dp(8), 1));
            row.addView(a.smallButton(value.startsWith("tel:") ? "Call" : "Open", v -> {
                try { a.startActivity(open); } catch (Exception e) { a.toast("No app can open it"); }
            }));
        }
        row.addView(new View(a), new LinearLayout.LayoutParams(a.dp(8), 1));
        row.addView(a.smallButton("Share", v -> a.startActivity(Intent.createChooser(
                new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, value), "Share"))));
        c.addView(row);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, a.dp(5), 0, a.dp(5));
        c.setLayoutParams(lp);
        return c;
    }

    static String kind(String v, int type) {
        if (v.startsWith("WIFI:")) return "Wi-Fi";
        if (v.startsWith("http://") || v.startsWith("https://")) return "Link";
        if (v.startsWith("tel:")) return "Phone";
        if (v.startsWith("mailto:")) return "Email";
        if (v.startsWith("BEGIN:VCARD")) return "Contact";
        if (type == Barcode.TYPE_PRODUCT || type == Barcode.TYPE_ISBN) return "Product code";
        return "Text";
    }

    static Intent openIntent(String v) {
        if (v.startsWith("http://") || v.startsWith("https://")) return new Intent(Intent.ACTION_VIEW, Uri.parse(v));
        if (v.startsWith("tel:")) return new Intent(Intent.ACTION_DIAL, Uri.parse(v));
        if (v.startsWith("mailto:")) return new Intent(Intent.ACTION_SENDTO, Uri.parse(v));
        return null;
    }

    /** Reads one part of a WIFI:S:name;T:WPA;P:pass;; code. */
    static String field(String v, String key) {
        String body = v.substring(5);
        StringBuilder cur = new StringBuilder();
        boolean esc = false;
        java.util.List<String> parts = new java.util.ArrayList<>();
        for (char ch : body.toCharArray()) {
            if (esc) { cur.append(ch); esc = false; }
            else if (ch == '\\') esc = true;
            else if (ch == ';') { parts.add(cur.toString()); cur.setLength(0); }
            else cur.append(ch);
        }
        for (String p : parts) if (p.startsWith(key + ":")) return p.substring(key.length() + 1);
        return "";
    }
}
