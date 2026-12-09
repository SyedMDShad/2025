package bd.shad.hotspotrelay;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int BG = Color.parseColor("#0B0F14");
    private static final int CARD = Color.parseColor("#151B23");
    private static final int ACCENT = Color.parseColor("#2EA3FF");
    private static final int TEXT = Color.parseColor("#F2F5F8");
    private static final int MUTED = Color.parseColor("#8B97A5");
    private static final int GREEN = Color.parseColor("#34C759");
    private static final int RED = Color.parseColor("#FF453A");

    private final Handler h = new Handler(Looper.getMainLooper());
    private SharedPreferences sp;
    private WifiManager wm;

    // relay views
    private EditText etName, etPass, etHop;
    private RadioGroup rgBand, rgSource;
    private Button btnStart;
    private TextView tvStatus, tvFullName;

    // monitor views
    private TextView tvDbm, tvVerdict, tvDetails, tvStats, tvSpeed, tvScan, tvRooms;
    private ProgressBar bar;
    private SignalGraph graph;

    private final List<Integer> recent = new ArrayList<>();
    private int minR = 0, maxR = -200, cnt = 0;
    private long sumR = 0;
    private int lastRssi = -127;
    private int lastSpeed = 0;

    private long prevDown = 0, prevUp = 0, prevT = 0;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateRelay();
            sampleSignal();
            h.postDelayed(this, 1000);
        }
    };

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout.LayoutParams lp(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(top);
        return p;
    }

    private LinearLayout card(LinearLayout root, String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(16));
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(20));
        c.setBackground(g);
        c.addView(tv(title, 18, TEXT, true));
        root.addView(c, lp(14));
        return c;
    }

    private Button btn(String text, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(14);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(14));
        b.setBackground(g);
        b.setOnClickListener(l);
        return b;
    }

    private EditText et(String hint, String val, boolean wide) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(val);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setTextSize(16);
        e.setBackgroundTintList(ColorStateList.valueOf(ACCENT));
        return e;
    }

    private RadioButton rb(String text, int id) {
        RadioButton r = new RadioButton(this);
        r.setText(text);
        r.setId(id);
        r.setTextColor(TEXT);
        r.setButtonTintList(ColorStateList.valueOf(ACCENT));
        return r;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("relay", MODE_PRIVATE);
        wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(36), dp(16), dp(24));
        sv.addView(root);
        setContentView(sv);

        root.addView(tv("Hotspot Relay", 28, TEXT, true));
        root.addView(tv("Carry your Wi-Fi to the far room: relay + signal monitor", 14, MUTED, false));

        buildRelayCard(root);
        buildMonitorCard(root);
        buildRoomsCard(root);
        buildTipsCard(root);

        TextView credit = tv("Developed by Syed MD Shad\nShad.Linux@Gmail.Com\n+8801756684429", 12, MUTED, false);
        credit.setGravity(Gravity.CENTER);
        root.addView(credit, lp(24));
    }

    // =========================================================== relay card

    private void buildRelayCard(LinearLayout root) {
        LinearLayout c = card(root, "1 · Relay");
        c.addView(tv("Network name", 12, MUTED, false), lp(10));
        etName = et("e.g. Relay1", sp.getString("name", "Relay1"), false);
        c.addView(etName);
        tvFullName = tv("", 12, MUTED, false);
        c.addView(tvFullName);
        etName.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c2) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c2) {
            }

            public void afterTextChanged(android.text.Editable s) {
                tvFullName.setText("Other phones will see: " + fullSsid());
            }
        });
        tvFullName.setText("Other phones will see: " + fullSsid());

        c.addView(tv("Password (8+ characters)", 12, MUTED, false), lp(10));
        etPass = et("password", sp.getString("pass", "relay12345"), false);
        c.addView(etPass);

        c.addView(tv("Band", 12, MUTED, false), lp(12));
        rgBand = new RadioGroup(this);
        rgBand.setOrientation(RadioGroup.HORIZONTAL);
        rgBand.addView(rb("Auto", 100));
        rgBand.addView(rb("2.4 GHz", 101));
        rgBand.addView(rb("5 GHz", 102));
        rgBand.check(100 + sp.getInt("band", 0));
        c.addView(rgBand);

        c.addView(tv("Internet source", 12, MUTED, false), lp(8));
        rgSource = new RadioGroup(this);
        rgSource.setOrientation(RadioGroup.HORIZONTAL);
        rgSource.addView(rb("Wi-Fi", 200));
        rgSource.addView(rb("SIM data", 201));
        rgSource.check("sim".equals(sp.getString("mode", "wifi")) ? 201 : 200);
        c.addView(rgSource);

        c.addView(tv("Next relay phone (optional, for chaining)", 12, MUTED, false), lp(10));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        etHop = et("192.168.49.1:8282", sp.getString("hop", ""), true);
        row.addView(etHop, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button auto = btn("Auto", Color.parseColor("#2C3642"), v -> {
            String gw = wifiGateway();
            if (gw == null) {
                Toast.makeText(this, "Connect this phone to the previous relay's Wi-Fi first", Toast.LENGTH_LONG).show();
            } else {
                etHop.setText(gw + ":" + RelayService.PORT);
            }
        });
        row.addView(auto, new LinearLayout.LayoutParams(dp(80), dp(44)));
        c.addView(row);

        btnStart = btn("Start relay", ACCENT, v -> toggleRelay());
        c.addView(btnStart, lp(16));

        tvStatus = tv("", 13, TEXT, false);
        tvStatus.setTypeface(Typeface.MONOSPACE);
        c.addView(tvStatus, lp(12));

        LinearLayout r2 = new LinearLayout(this);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        Button copy = btn("Copy proxy address", Color.parseColor("#2C3642"), v -> {
            String ip = RelayService.goIp.isEmpty() ? "192.168.49.1" : RelayService.goIp;
            ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE))
                    .setPrimaryClip(ClipData.newPlainText("proxy", ip + ":" + RelayService.PORT));
            Toast.makeText(this, "Copied " + ip + ":" + RelayService.PORT, Toast.LENGTH_SHORT).show();
        });
        Button wifiSet = btn("Wi-Fi settings", Color.parseColor("#2C3642"), v -> {
            try {
                startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
            } catch (Exception e) {
                Toast.makeText(this, "Cannot open settings", Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half.rightMargin = dp(6);
        r2.addView(copy, half);
        r2.addView(wifiSet, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c.addView(r2, lp(8));

        TextView how = tv("On the far phone: Wi-Fi → pick the network name above → enter the password → "
                + "Advanced → Proxy: Manual → Host = proxy address shown above, Port = 8282. "
                + "Browsers and most apps then use the relay.", 12, MUTED, false);
        c.addView(how, lp(10));
    }

    private String fullSsid() {
        return "DIRECT-rl-" + cleanName(etName.getText().toString());
    }

    private static String cleanName(String s) {
        StringBuilder sb = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (Character.isLetterOrDigit(ch) || ch == '-' || ch == '_') sb.append(ch);
            if (sb.length() >= 20) break;
        }
        return sb.toString();
    }

    private String wifiGateway() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                if (nc == null || !nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue;
                LinkProperties lp = cm.getLinkProperties(n);
                if (lp == null) continue;
                for (RouteInfo r : lp.getRoutes()) {
                    if (r.isDefaultRoute() && r.getGateway() instanceof Inet4Address) {
                        return r.getGateway().getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private void toggleRelay() {
        if (RelayService.running) {
            startService(new Intent(this, RelayService.class).setAction(RelayService.ACTION_STOP));
            return;
        }
        String name = cleanName(etName.getText().toString());
        String pw = etPass.getText().toString();
        if (name.isEmpty()) {
            Toast.makeText(this, "Enter a network name (letters / numbers)", Toast.LENGTH_LONG).show();
            return;
        }
        if (pw.length() < 8) {
            Toast.makeText(this, "Password must be at least 8 characters", Toast.LENGTH_LONG).show();
            return;
        }
        if (!ensurePerms()) return;
        int band = rgBand.getCheckedRadioButtonId() - 100;
        String mode = rgSource.getCheckedRadioButtonId() == 201 ? "sim" : "wifi";
        String hop = etHop.getText().toString().trim();
        sp.edit().putString("name", name).putString("pass", pw).putInt("band", band)
                .putString("mode", mode).putString("hop", hop).apply();
        Intent i = new Intent(this, RelayService.class)
                .putExtra("name", name).putExtra("pass", pw).putExtra("band", band)
                .putExtra("mode", mode).putExtra("hop", hop);
        startForegroundService(i);
    }

    private boolean ensurePerms() {
        List<String> need = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED) {
                need.add(Manifest.permission.NEARBY_WIFI_DEVICES);
            }
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                need.add(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
        if (need.isEmpty()) return true;
        requestPermissions(need.toArray(new String[0]), 7);
        return false;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code != 7) return;
        boolean core = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (Build.VERSION.SDK_INT >= 33) {
            core = core && checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED;
        }
        if (core) {
            toggleRelay();
        } else {
            Toast.makeText(this, "Location / Nearby devices permission is needed for Wi-Fi Direct", Toast.LENGTH_LONG).show();
        }
    }

    private static String rate(double bytesPerSec) {
        double mbps = bytesPerSec * 8 / 1e6;
        if (mbps >= 1) return String.format(Locale.US, "%.1f Mbps", mbps);
        return String.format(Locale.US, "%.0f Kbps", bytesPerSec * 8 / 1e3);
    }

    private void updateRelay() {
        boolean run = RelayService.running;
        btnStart.setText(run ? "Stop relay" : "Start relay");
        setBtnColor(btnStart, run ? RED : ACCENT);
        setEnabledAll(!run);

        StringBuilder sb = new StringBuilder();
        sb.append("Status   : ").append(RelayService.phase).append('\n');
        if (run) {
            String ip = RelayService.goIp.isEmpty() ? "192.168.49.1" : RelayService.goIp;
            sb.append("Network  : ").append(RelayService.ssid).append('\n');
            sb.append("Password : ").append(RelayService.pass).append('\n');
            sb.append("Proxy    : ").append(ip).append(':').append(RelayService.PORT).append('\n');
            sb.append("Phones   : ").append(RelayService.clients);
            if (!RelayService.clientNames.isEmpty()) sb.append(" (").append(RelayService.clientNames).append(')');
            sb.append('\n');
            String src = "sim".equals(RelayService.mode) ? "SIM data" : "Wi-Fi";
            sb.append("Internet : ").append(src).append(RelayService.upstreamReady ? " ✓ ready" : " … waiting");
            if (!RelayService.hopInfo.isEmpty()) sb.append(" via ").append(RelayService.hopInfo);
            sb.append('\n');
            long now = System.currentTimeMillis();
            long d = RelayService.bytesDown.get(), u = RelayService.bytesUp.get();
            if (prevT > 0 && now > prevT) {
                double s = (now - prevT) / 1000.0;
                sb.append("Traffic  : ↓ ").append(rate((d - prevDown) / s)).append("  ↑ ")
                        .append(rate((u - prevUp) / s)).append('\n');
            }
            prevT = now;
            prevDown = d;
            prevUp = u;
            sb.append("Links    : ").append(RelayService.activeConns.get()).append(" active, ")
                    .append(RelayService.totalConns.get()).append(" total");
        } else {
            prevT = 0;
        }
        if (!RelayService.error.isEmpty()) sb.append("\n\n⚠ ").append(RelayService.error);
        tvStatus.setText(sb.toString());
        tvStatus.setTextColor(RelayService.error.isEmpty() ? TEXT : Color.parseColor("#FFB4AE"));
    }

    private void setBtnColor(Button b, int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(14));
        b.setBackground(g);
    }

    private void setEnabledAll(boolean on) {
        etName.setEnabled(on);
        etPass.setEnabled(on);
        etHop.setEnabled(on);
        for (int i = 0; i < rgBand.getChildCount(); i++) rgBand.getChildAt(i).setEnabled(on);
        for (int i = 0; i < rgSource.getChildCount(); i++) rgSource.getChildAt(i).setEnabled(on);
    }

    // =========================================================== monitor card

    private void buildMonitorCard(LinearLayout root) {
        LinearLayout c = card(root, "2 · Signal monitor");
        c.addView(tv("Walk from room to room with this screen open. Put a relay phone where the signal is still Good.", 12, MUTED, false), lp(4));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        tvDbm = tv("-- dBm", 34, TEXT, true);
        top.addView(tvDbm);
        tvVerdict = tv("", 18, MUTED, true);
        tvVerdict.setPadding(dp(14), 0, 0, 0);
        top.addView(tvVerdict);
        c.addView(top, lp(10));

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        c.addView(bar, lp(4));

        graph = new SignalGraph(this);
        c.addView(graph, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(130)));

        tvDetails = tv("", 13, TEXT, false);
        c.addView(tvDetails, lp(8));
        tvStats = tv("", 12, MUTED, false);
        c.addView(tvStats, lp(4));

        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        a.rightMargin = dp(6);
        r.addView(btn("Mark this room", ACCENT, v -> markRoom()), a);
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        a2.rightMargin = dp(6);
        r.addView(btn("Speed test", Color.parseColor("#2C3642"), v -> speedTest()), a2);
        r.addView(btn("Reset", Color.parseColor("#2C3642"), v -> resetStats()), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.7f));
        c.addView(r, lp(10));

        tvSpeed = tv("", 13, TEXT, false);
        c.addView(tvSpeed, lp(6));

        c.addView(btn("Scan nearby networks", Color.parseColor("#2C3642"), v -> scanNearby()), lp(8));
        tvScan = tv("", 12, TEXT, false);
        tvScan.setTypeface(Typeface.MONOSPACE);
        c.addView(tvScan, lp(6));
    }

    private static String verdict(int r) {
        if (r >= -55) return "Excellent";
        if (r >= -65) return "Good";
        if (r >= -72) return "Fair";
        if (r >= -80) return "Weak";
        return "Very weak";
    }

    private static int levelColor(int r) {
        if (r >= -60) return Color.parseColor("#34C759");
        if (r >= -70) return Color.parseColor("#A3D93B");
        if (r >= -80) return Color.parseColor("#FF9F0A");
        return Color.parseColor("#FF453A");
    }

    private static int pct(int r) {
        return Math.max(0, Math.min(100, (r + 100) * 2));
    }

    @SuppressWarnings("deprecation")
    private void sampleSignal() {
        WifiInfo wi;
        try {
            wi = wm.getConnectionInfo();
        } catch (Exception e) {
            wi = null;
        }
        if (wi == null || wi.getNetworkId() == -1 || wi.getRssi() <= -126) {
            lastRssi = -127;
            tvDbm.setText("-- dBm");
            tvDbm.setTextColor(MUTED);
            tvVerdict.setText("Not connected to Wi-Fi");
            tvVerdict.setTextColor(MUTED);
            bar.setProgress(0);
            tvDetails.setText("Connect this phone to the Wi-Fi you want to measure.");
            return;
        }
        int rssi = wi.getRssi();
        lastRssi = rssi;
        int freq = wi.getFrequency();
        int tx = wi.getTxLinkSpeedMbps();
        int rx = wi.getRxLinkSpeedMbps();
        lastSpeed = wi.getLinkSpeed();
        String s = wi.getSSID();
        if (s == null || s.contains("unknown ssid")) s = "(name hidden - allow Location)";
        s = s.replace("\"", "");

        recent.add(rssi);
        if (recent.size() > 5) recent.remove(0);
        if (cnt == 0 || rssi < minR) minR = rssi;
        if (cnt == 0 || rssi > maxR) maxR = rssi;
        sumR += rssi;
        cnt++;

        int col = levelColor(rssi);
        tvDbm.setText(rssi + " dBm");
        tvDbm.setTextColor(col);
        tvVerdict.setText(verdict(rssi));
        tvVerdict.setTextColor(col);
        bar.setProgress(pct(rssi));
        bar.setProgressTintList(ColorStateList.valueOf(col));
        graph.push(rssi);

        String band = freq > 5900 ? "6 GHz" : freq > 4900 ? "5 GHz" : "2.4 GHz";
        int ch = freq > 5900 ? (freq - 5950) / 5 : freq > 4900 ? (freq - 5000) / 5 : (freq - 2407) / 5;
        StringBuilder sb = new StringBuilder();
        sb.append("Network : ").append(s).append('\n');
        sb.append("Band    : ").append(band).append("  (channel ").append(ch).append(", ").append(freq).append(" MHz)\n");
        sb.append("Link    : ").append(lastSpeed).append(" Mbps");
        if (tx > 0 || rx > 0) sb.append("  (tx ").append(tx).append(" / rx ").append(rx).append(")");
        sb.append("\nQuality : ").append(pct(rssi)).append('%');
        tvDetails.setText(sb.toString());
        tvDetails.setTypeface(Typeface.MONOSPACE);
        tvStats.setText(String.format(Locale.US, "Since reset: min %d · avg %d · max %d dBm (%d samples)", minR, sumR / cnt, maxR, cnt));
    }

    private void resetStats() {
        recent.clear();
        cnt = 0;
        sumR = 0;
        minR = 0;
        maxR = -200;
        graph.clear();
        tvStats.setText("");
    }

    private void speedTest() {
        tvSpeed.setText("Testing download speed…");
        new Thread(() -> {
            String res;
            try {
                URL u = new URL("https://speed.cloudflare.com/__down?bytes=10000000");
                HttpURLConnection c = (HttpURLConnection) u.openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(15000);
                long t0 = System.nanoTime();
                InputStream in = c.getInputStream();
                byte[] b = new byte[65536];
                long total = 0;
                int n;
                while ((n = in.read(b)) != -1) {
                    total += n;
                    if (System.nanoTime() - t0 > 12_000_000_000L) break;
                }
                in.close();
                double sec = (System.nanoTime() - t0) / 1e9;
                res = String.format(Locale.US, "Speed: %.1f Mbps  (%.1f MB in %.1f s)", total * 8 / 1e6 / sec, total / 1e6, sec);
            } catch (Exception e) {
                res = "Speed test failed: " + e.getMessage();
            }
            final String out = res;
            h.post(() -> tvSpeed.setText(out));
        }).start();
    }

    @SuppressWarnings("deprecation")
    private void scanNearby() {
        tvScan.setText("Scanning…");
        try {
            wm.startScan();
        } catch (Exception ignored) {
        }
        h.postDelayed(() -> {
            try {
                List<ScanResult> list = new ArrayList<>(wm.getScanResults());
                Collections.sort(list, (a, b) -> b.level - a.level);
                StringBuilder sb = new StringBuilder();
                int n = 0;
                for (ScanResult r : list) {
                    String name = r.SSID == null || r.SSID.isEmpty() ? "(hidden)" : r.SSID;
                    String band = r.frequency > 5900 ? "6G" : r.frequency > 4900 ? "5G" : "2.4G";
                    String mark = name.startsWith("DIRECT-") ? "★ " : "  ";
                    sb.append(mark).append(String.format(Locale.US, "%-22s %4d dBm %s\n", trim(name, 22), r.level, band));
                    if (++n >= 12) break;
                }
                tvScan.setText(sb.length() == 0 ? "No networks found (turn Location on and allow the permission)." : sb.toString());
            } catch (SecurityException e) {
                tvScan.setText("Allow the Location permission to scan.");
            }
        }, 2500);
    }

    private static String trim(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n - 1) + "…";
    }

    // =========================================================== rooms card

    private void buildRoomsCard(LinearLayout root) {
        LinearLayout c = card(root, "3 · Room log");
        c.addView(tv("Tap \"Mark this room\" in each room to compare signal room by room.", 12, MUTED, false), lp(4));
        tvRooms = tv("", 13, TEXT, false);
        tvRooms.setTypeface(Typeface.MONOSPACE);
        c.addView(tvRooms, lp(8));
        c.addView(btn("Clear log", Color.parseColor("#2C3642"), v -> {
            sp.edit().remove("rooms").apply();
            showRooms();
        }), lp(8));
        showRooms();
    }

    private void markRoom() {
        if (lastRssi <= -126 || recent.isEmpty()) {
            Toast.makeText(this, "Connect to Wi-Fi first", Toast.LENGTH_SHORT).show();
            return;
        }
        long sum = 0;
        for (int r : recent) sum += r;
        final int avg = (int) (sum / recent.size());
        final int speed = lastSpeed;
        String old = sp.getString("rooms", "");
        int count = old.isEmpty() ? 0 : old.split("\n").length;
        final EditText e = et("Room name", "Room " + (count + 1), false);
        new AlertDialog.Builder(this)
                .setTitle("Name this room")
                .setView(e)
                .setPositiveButton("Save", (d, w) -> {
                    String nm = e.getText().toString().replace("|", " ").replace("\n", " ").trim();
                    if (nm.isEmpty()) nm = "Room";
                    String cur = sp.getString("rooms", "");
                    String line = nm + "|" + avg + "|" + speed;
                    sp.edit().putString("rooms", cur.isEmpty() ? line : cur + "\n" + line).apply();
                    showRooms();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showRooms() {
        String s = sp.getString("rooms", "");
        if (s.isEmpty()) {
            tvRooms.setText("No rooms marked yet.");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (String line : s.split("\n")) {
            String[] p = line.split("\\|");
            if (p.length < 3) continue;
            int r = Integer.parseInt(p[1]);
            sb.append(String.format(Locale.US, "%-12s %4d dBm  %4s Mbps  %s\n", trim(p[0], 12), r, p[2], verdict(r)));
        }
        tvRooms.setText(sb.toString());
    }

    // =========================================================== tips card

    private void buildTipsCard(LinearLayout root) {
        LinearLayout c = card(root, "How to chain phones");
        c.addView(tv("1. Phone A (near the router): connected to the home Wi-Fi → Internet source: Wi-Fi → Start relay.\n\n"
                + "2. Phone B (middle room, where signal is still Good): connect to A's network in Wi-Fi settings. "
                + "Here choose Internet source: Wi-Fi, tap Auto next to \"Next relay phone\", then Start relay.\n\n"
                + "3. Brother's phone: connect to B's network and set the proxy to B's proxy address.\n\n"
                + "Each extra phone roughly halves the speed, so use at most two relay phones. "
                + "Use SIM data as the source on a relay phone that has no Wi-Fi in range.\n\n"
                + "Some phones cannot run Wi-Fi Direct while connected to Wi-Fi. If it fails, try SIM data as source, "
                + "or switch Wi-Fi off/on and retry. Keep the relay phones plugged in.", 12, MUTED, false), lp(8));
        c.addView(btn("Open system hotspot settings", Color.parseColor("#2C3642"), v -> {
            try {
                startActivity(new Intent("android.settings.TETHER_SETTINGS"));
            } catch (Exception e) {
                try {
                    startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS));
                } catch (Exception e2) {
                    Toast.makeText(this, "Cannot open settings", Toast.LENGTH_SHORT).show();
                }
            }
        }), lp(10));
    }

    // =========================================================== lifecycle

    @Override
    protected void onResume() {
        super.onResume();
        h.post(tick);
    }

    @Override
    protected void onPause() {
        h.removeCallbacks(tick);
        super.onPause();
    }

    // =========================================================== graph view

    static class SignalGraph extends View {
        private final float[] data = new float[90];
        private int count = 0;
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);

        SignalGraph(Context c) {
            super(c);
            float d = c.getResources().getDisplayMetrics().density;
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(2.5f * d);
            line.setStrokeJoin(Paint.Join.ROUND);
            grid.setColor(Color.parseColor("#26303B"));
            grid.setStrokeWidth(1f * d);
            txt.setColor(Color.parseColor("#6E7B8A"));
            txt.setTextSize(10f * d);
        }

        void push(float v) {
            if (count < data.length) {
                data[count++] = v;
            } else {
                System.arraycopy(data, 1, data, 0, data.length - 1);
                data[data.length - 1] = v;
            }
            invalidate();
        }

        void clear() {
            count = 0;
            invalidate();
        }

        private float y(float v, float h) {
            float t = (v + 100f) / 70f;
            t = Math.max(0f, Math.min(1f, t));
            return h * (1f - t);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth(), hh = getHeight();
            int[] marks = {-40, -55, -70, -85};
            for (int m : marks) {
                float yy = y(m, hh);
                cv.drawLine(0, yy, w, yy, grid);
                cv.drawText(String.valueOf(m), 4, yy - 3, txt);
            }
            if (count < 2) return;
            Path p = new Path();
            float step = w / (data.length - 1f);
            for (int i = 0; i < count; i++) {
                float x = i * step;
                float yy = y(data[i], hh);
                if (i == 0) p.moveTo(x, yy);
                else p.lineTo(x, yy);
            }
            int last = (int) data[count - 1];
            line.setColor(levelColor(last));
            cv.drawPath(p, line);
        }
    }
}
