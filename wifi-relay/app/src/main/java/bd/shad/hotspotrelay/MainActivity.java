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
import android.net.Uri;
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
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int BG = Color.parseColor("#0B0F14");
    private static final int CARD = Color.parseColor("#151B23");
    private static final int ACCENT = Color.parseColor("#2EA3FF");
    private static final int TEXT = Color.parseColor("#F2F5F8");
    private static final int MUTED = Color.parseColor("#8B97A5");
    private static final int RED = Color.parseColor("#FF453A");
    private static final int GREY = Color.parseColor("#2C3642");
    private static final String DEFAULT_PASS = "88888888";
    private static final String RELEASES = "https://api.github.com/repos/SyedMDShad/2025/releases?per_page=60";

    private final Handler h = new Handler(Looper.getMainLooper());
    private SharedPreferences sp;
    private WifiManager wm;

    private EditText etName, etPass;
    private Switch swPass;
    private TextView tvPassFixed, tvStatus, tvDbm, tvVerdict, tvLink;
    private Button btnPower, btnUpdate;
    private ProgressBar bar;
    private SignalGraph graph, speedGraph;
    private TextView tvSpeedNow, tvReal, tvTable;
    private final long[] linkN = new long[5];
    private final double[] linkSum = new double[5];
    private Button btnWalk;
    private volatile boolean walking = false;
    private volatile int curRssi = -127;
    private final long[] bucketN = new long[5];
    private final double[] bucketSum = new double[5];
    private static final String[] BUCKET = {"Better than -50", "-50 to -60", "-60 to -70", "-70 to -80", "Below -80"};

    private String updateUrl = null;
    private int updateBuild = 0;
    private boolean checked = false;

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

    private TextView tv(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout.LayoutParams lp(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(top);
        return p;
    }

    private LinearLayout card(LinearLayout root) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(16));
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(20));
        c.setBackground(g);
        root.addView(c, lp(14));
        return c;
    }

    private void paint(Button b, int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(16));
        b.setBackground(g);
    }

    private Button btn(String text, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(14);
        b.setSingleLine(false);
        b.setMinHeight(dp(48));
        b.setMinimumHeight(dp(48));
        b.setPadding(dp(10), dp(8), dp(10), dp(8));
        paint(b, color);
        b.setOnClickListener(l);
        return b;
    }

    private EditText et(String hint, String val) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(val);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setTextSize(17);
        e.setBackgroundTintList(ColorStateList.valueOf(ACCENT));
        return e;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("syedhs", MODE_PRIVATE);
        wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(36), dp(16), dp(24));
        sv.addView(root);
        setContentView(sv);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = tv("SYED Hotspot", 28, TEXT, true);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button gear = btn("⚙", GREY, v -> showSettings());
        top.addView(gear, new LinearLayout.LayoutParams(dp(56), ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(top);

        btnUpdate = btn("", Color.parseColor("#34C759"), v -> downloadUpdate());
        btnUpdate.setVisibility(View.GONE);
        root.addView(btnUpdate, lp(10));

        // ---- relay card
        LinearLayout c = card(root);
        c.addView(tv("Name", 12, MUTED, false));
        etName = et("SYED", sp.getString("name", "SYED"));
        c.addView(etName);

        swPass = new Switch(this);
        swPass.setText("Use my own password");
        swPass.setTextColor(TEXT);
        swPass.setChecked(sp.getBoolean("custom", false));
        swPass.setOnCheckedChangeListener((v, on) -> applyPassMode());
        c.addView(swPass, lp(14));

        etPass = et("Password (8+ characters)", sp.getString("pass", DEFAULT_PASS));
        c.addView(etPass);
        tvPassFixed = tv("Password: " + DEFAULT_PASS, 16, TEXT, false);
        c.addView(tvPassFixed, lp(6));
        applyPassMode();

        btnPower = btn("Turn ON", ACCENT, v -> toggleRelay());
        c.addView(btnPower, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) btnPower.getLayoutParams()).topMargin = dp(18);

        LinearLayout opts = new LinearLayout(this);
        opts.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams o1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        o1.rightMargin = dp(8);
        opts.addView(btn("Own hotspot", GREY, v -> openSystemHotspot()), o1);
        opts.addView(btn("Copy proxy", GREY, v -> copyProxy()), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c.addView(opts, lp(10));

        tvStatus = tv("", 14, TEXT, false);
        c.addView(tvStatus, lp(12));

        // ---- signal + speed card
        LinearLayout s = card(root);
        s.addView(tv("Signal & speed", 14, MUTED, false));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        tvDbm = tv("-- dBm", 32, TEXT, true);
        row.addView(tvDbm);
        tvVerdict = tv("", 17, MUTED, true);
        tvVerdict.setPadding(dp(12), 0, 0, 0);
        row.addView(tvVerdict);
        s.addView(row, lp(4));
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        s.addView(bar, lp(4));
        graph = new SignalGraph(this, true);
        s.addView(graph, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(100)));
        tvLink = tv("", 12, MUTED, false);
        s.addView(tvLink, lp(6));

        tvSpeedNow = tv("Link speed: --", 18, TEXT, true);
        s.addView(tvSpeedNow, lp(16));
        tvReal = tv("Real speed: tap Start walk test and walk room to room", 14, MUTED, false);
        s.addView(tvReal, lp(4));
        speedGraph = new SignalGraph(this, false);
        LinearLayout.LayoutParams sg = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(100));
        sg.topMargin = dp(10);
        s.addView(speedGraph, sg);
        LinearLayout wrow = new LinearLayout(this);
        wrow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams w1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        w1.rightMargin = dp(8);
        btnWalk = btn("Start walk test", ACCENT, v -> toggleWalk());
        wrow.addView(btnWalk, w1);
        wrow.addView(btn("Reset", GREY, v -> resetWalk()), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.6f));
        s.addView(wrow, lp(10));
        tvTable = tv("", 12, TEXT, false);
        tvTable.setTypeface(Typeface.MONOSPACE);
        s.addView(tvTable, lp(10));
        s.addView(tv("Link = Wi-Fi speed between your phone and the Wi-Fi (free, live). Real = actual internet speed; Start walk test downloads data continuously to measure it. Walk from near to far to see how speed drops.", 11, MUTED, false), lp(6));
        showTable();

        TextView credit = tv("Developed by Syed MD Shad\nShad.Linux@Gmail.Com\n+8801756684429", 12, MUTED, false);
        credit.setGravity(Gravity.CENTER);
        root.addView(credit, lp(24));
    }

    private void openSystemHotspot() {
        Toast.makeText(this, "Set name SYED and password " + DEFAULT_PASS
                + " there. If Wi-Fi stays connected, other phones need no proxy.", Toast.LENGTH_LONG).show();
        String[] actions = {"android.settings.TETHER_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS};
        for (String a : actions) {
            try {
                startActivity(new Intent(a));
                return;
            } catch (Exception ignored) {
            }
        }
        Toast.makeText(this, "Cannot open settings", Toast.LENGTH_SHORT).show();
    }

    private void copyProxy() {
        String ip = RelayService.goIp.isEmpty() ? "192.168.49.1" : RelayService.goIp;
        String v = ip + ":" + RelayService.PORT;
        ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("proxy", v));
        Toast.makeText(this, "Copied " + v, Toast.LENGTH_SHORT).show();
    }

    private void applyPassMode() {
        boolean custom = swPass.isChecked();
        etPass.setVisibility(custom ? View.VISIBLE : View.GONE);
        tvPassFixed.setVisibility(custom ? View.GONE : View.VISIBLE);
    }

    private static String cleanName(String s) {
        StringBuilder sb = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (Character.isLetterOrDigit(ch) || ch == '-' || ch == '_') sb.append(ch);
            if (sb.length() >= 20) break;
        }
        return sb.toString();
    }

    // ------------------------------------------------------------- relay on / off

    private void toggleRelay() {
        if (RelayService.running) {
            startService(new Intent(this, RelayService.class).setAction(RelayService.ACTION_STOP));
            return;
        }
        String name = cleanName(etName.getText().toString());
        if (name.isEmpty()) name = "SYED";
        boolean custom = swPass.isChecked();
        String pw = custom ? etPass.getText().toString() : DEFAULT_PASS;
        if (pw.length() < 8) {
            Toast.makeText(this, "Password must be at least 8 characters", Toast.LENGTH_LONG).show();
            return;
        }
        if (!wm.isWifiEnabled()) {
            Toast.makeText(this, "Turn Wi-Fi on first (needed even when using SIM data)", Toast.LENGTH_LONG).show();
            return;
        }
        if (!ensurePerms()) return;
        sp.edit().putString("name", name).putBoolean("custom", custom).putString("pass", custom ? pw : DEFAULT_PASS).apply();
        startForegroundService(new Intent(this, RelayService.class).putExtra("name", name).putExtra("pass", pw));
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
        if (core) toggleRelay();
        else Toast.makeText(this, "Please allow Location / Nearby devices", Toast.LENGTH_LONG).show();
    }

    private void updateRelay() {
        boolean run = RelayService.running;
        btnPower.setText(run ? "Turn OFF" : "Turn ON");
        paint(btnPower, run ? RED : ACCENT);
        etName.setEnabled(!run);
        etPass.setEnabled(!run);
        swPass.setEnabled(!run);

        StringBuilder sb = new StringBuilder();
        if (!run) {
            sb.append("Off");
        } else {
            sb.append(RelayService.phase).append('\n');
            sb.append("Connected devices: ").append(RelayService.clients);
            if (!RelayService.clientNames.isEmpty()) sb.append("  (").append(RelayService.clientNames).append(')');
            sb.append("\nInternet: ").append(RelayService.upstreamDesc);
            String ip = RelayService.goIp.isEmpty() ? "192.168.49.1" : RelayService.goIp;
            sb.append("\n\nOn the other phone: connect to \"").append(RelayService.ssid)
                    .append("\", then Wi-Fi proxy → Manual → ").append(ip).append(" : ").append(RelayService.PORT);
        }
        if (!RelayService.error.isEmpty()) sb.append("\n\n⚠ ").append(RelayService.error);
        tvStatus.setText(sb.toString());
        tvStatus.setTextColor(RelayService.error.isEmpty() ? TEXT : Color.parseColor("#FFB4AE"));
    }

    // ------------------------------------------------------------- signal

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
            curRssi = -127;
            tvDbm.setText("-- dBm");
            tvSpeedNow.setText("Link speed: --");
            tvDbm.setTextColor(MUTED);
            tvVerdict.setText("No Wi-Fi connected");
            tvVerdict.setTextColor(MUTED);
            bar.setProgress(0);
            tvLink.setText("Connect this phone to Wi-Fi to see the signal. Walk to the other room to check where it gets weak.");
            return;
        }
        int rssi = wi.getRssi();
        curRssi = rssi;
        int col = levelColor(rssi);
        tvDbm.setText(rssi + " dBm");
        tvDbm.setTextColor(col);
        tvVerdict.setText(verdict(rssi));
        tvVerdict.setTextColor(col);
        bar.setProgress(pct(rssi));
        bar.setProgressTintList(ColorStateList.valueOf(col));
        graph.push(rssi);
        int rx = wi.getRxLinkSpeedMbps();
        int tx = wi.getTxLinkSpeedMbps();
        int link = wi.getLinkSpeed();
        if (rx <= 0) rx = link;
        if (tx <= 0) tx = link;
        tvSpeedNow.setText("Link speed: ↓ " + rx + "  ↑ " + tx + " Mbps");
        speedGraph.push((float) rx);
        int bi = bucketOf(rssi);
        linkN[bi]++;
        linkSum[bi] += rx;
        showTable();
        int freq = wi.getFrequency();
        String band = freq > 5900 ? "6 GHz" : freq > 4900 ? "5 GHz" : "2.4 GHz";
        tvLink.setText(String.format(Locale.US, "%s · link %d Mbps (max, real is lower) · %d%%", band, wi.getLinkSpeed(), pct(rssi)));
    }

    // ------------------------------------------------------------- settings + update

    private int currentBuild() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    private void showSettings() {
        new AlertDialog.Builder(this)
                .setTitle("Settings")
                .setMessage("SYED Hotspot\nVersion 1." + currentBuild())
                .setPositiveButton("Check for update", (d, w) -> checkUpdate(true))
                .setNegativeButton("Close", null)
                .show();
    }

    private void checkUpdate(final boolean manual) {
        if (manual) Toast.makeText(this, "Checking…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String err = null;
            int best = 0;
            String url = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(RELEASES).openConnection();
                c.setConnectTimeout(10000);
                c.setReadTimeout(15000);
                c.setRequestProperty("Accept", "application/vnd.github+json");
                InputStream in = c.getInputStream();
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1) bo.write(buf, 0, n);
                in.close();
                JSONArray arr = new JSONArray(bo.toString("UTF-8"));
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject r = arr.getJSONObject(i);
                    String tag = r.optString("tag_name");
                    if (!tag.startsWith("hotspot-relay-build-")) continue;
                    int bn = Integer.parseInt(tag.substring("hotspot-relay-build-".length()));
                    JSONArray assets = r.optJSONArray("assets");
                    if (assets == null || bn <= best) continue;
                    for (int j = 0; j < assets.length(); j++) {
                        JSONObject a = assets.getJSONObject(j);
                        if (a.optString("name").endsWith(".apk")) {
                            best = bn;
                            url = a.optString("browser_download_url");
                            break;
                        }
                    }
                }
            } catch (Exception e) {
                err = e.getMessage();
            }
            final String fe = err;
            final int fb = best;
            final String fu = url;
            h.post(() -> {
                if (fe != null) {
                    if (manual) Toast.makeText(this, "Could not check: " + fe, Toast.LENGTH_LONG).show();
                    return;
                }
                if (fu != null && fb > currentBuild()) {
                    updateUrl = fu;
                    updateBuild = fb;
                    btnUpdate.setText("Update available (1." + fb + ") — tap to install");
                    btnUpdate.setVisibility(View.VISIBLE);
                    if (manual) Toast.makeText(this, "New version found", Toast.LENGTH_SHORT).show();
                } else {
                    btnUpdate.setVisibility(View.GONE);
                    if (manual) Toast.makeText(this, "You have the latest version", Toast.LENGTH_SHORT).show();
                }
            });
        }).start();
    }

    private void downloadUpdate() {
        if (updateUrl == null) return;
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(this, "Allow \"Install unknown apps\" for this app, then tap update again", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            return;
        }
        btnUpdate.setEnabled(false);
        btnUpdate.setText("Downloading…");
        final String url = updateUrl;
        new Thread(() -> {
            String err = null;
            try {
                File dir = new File(getCacheDir(), "upd");
                dir.mkdirs();
                File f = new File(dir, "update.apk");
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(30000);
                int total = c.getContentLength();
                InputStream in = c.getInputStream();
                FileOutputStream out = new FileOutputStream(f);
                byte[] buf = new byte[32768];
                int n;
                long done = 0;
                long last = 0;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    done += n;
                    long now = System.currentTimeMillis();
                    if (total > 0 && now - last > 400) {
                        last = now;
                        final int p = (int) (done * 100 / total);
                        h.post(() -> btnUpdate.setText("Downloading… " + p + "%"));
                    }
                }
                out.close();
                in.close();
            } catch (Exception e) {
                err = e.getMessage();
            }
            final String fe = err;
            h.post(() -> {
                btnUpdate.setEnabled(true);
                btnUpdate.setText("Update available (1." + updateBuild + ") — tap to install");
                if (fe != null) {
                    Toast.makeText(this, "Download failed: " + fe, Toast.LENGTH_LONG).show();
                } else {
                    Intent i = new Intent(Intent.ACTION_VIEW);
                    i.setDataAndType(Uri.parse("content://" + ApkProvider.AUTH + "/update.apk"), "application/vnd.android.package-archive");
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                }
            });
        }).start();
    }

    // ------------------------------------------------------------- walk test (speed vs signal)

    private static int bucketOf(int r) {
        if (r >= -50) return 0;
        if (r >= -60) return 1;
        if (r >= -70) return 2;
        if (r >= -80) return 3;
        return 4;
    }

    private void toggleWalk() {
        if (walking) {
            stopWalk();
            return;
        }
        walking = true;
        btnWalk.setText("Stop test");
        paint(btnWalk, RED);
        tvReal.setText("Real speed: measuring…");
        new Thread(() -> {
            byte[] buf = new byte[65536];
            while (walking) {
                HttpURLConnection c = null;
                try {
                    c = (HttpURLConnection) new URL("https://speed.cloudflare.com/__down?bytes=50000000").openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    InputStream in = c.getInputStream();
                    long winStart = System.nanoTime();
                    long winBytes = 0;
                    int n;
                    while (walking && (n = in.read(buf)) != -1) {
                        winBytes += n;
                        long now = System.nanoTime();
                        if (now - winStart >= 1_000_000_000L) {
                            final double mbps = winBytes * 8 / 1e6 / ((now - winStart) / 1e9);
                            final int r = curRssi;
                            winStart = now;
                            winBytes = 0;
                            h.post(() -> recordSpeed(mbps, r));
                        }
                    }
                    in.close();
                } catch (Exception e) {
                    final String m = e.getMessage();
                    h.post(() -> tvReal.setText("Real speed: no internet for the test (" + m + ")"));
                    try {
                        Thread.sleep(2000);
                    } catch (InterruptedException ignored) {
                    }
                } finally {
                    if (c != null) c.disconnect();
                }
            }
        }).start();
    }

    private void stopWalk() {
        walking = false;
        btnWalk.setText("Start walk test");
        paint(btnWalk, ACCENT);
    }

    private void recordSpeed(double mbps, int rssi) {
        if (!walking) return;
        tvReal.setText(String.format(Locale.US, "Real speed now: %.1f Mbps", mbps));
        if (rssi > -126) {
            int i = bucketOf(rssi);
            bucketN[i]++;
            bucketSum[i] += mbps;
            showTable();
        }
    }

    private void resetWalk() {
        for (int i = 0; i < 5; i++) {
            bucketN[i] = 0;
            bucketSum[i] = 0;
            linkN[i] = 0;
            linkSum[i] = 0;
        }
        speedGraph.clear();
        showTable();
    }

    private void showTable() {
        StringBuilder sb = new StringBuilder(String.format(Locale.US, "%-15s %6s %7s\n", "Signal (dBm)", "Link", "Real"));
        for (int i = 0; i < 5; i++) {
            String l = linkN[i] > 0 ? String.format(Locale.US, "%.0f", linkSum[i] / linkN[i]) : "--";
            String r = bucketN[i] > 0 ? String.format(Locale.US, "%.1f", bucketSum[i] / bucketN[i]) : "--";
            sb.append(String.format(Locale.US, "%-15s %6s %7s\n", BUCKET[i], l, r));
        }
        sb.append("(Mbps, average while you walk)");
        tvTable.setText(sb.toString());
    }

    // ------------------------------------------------------------- lifecycle

    @Override
    protected void onResume() {
        super.onResume();
        h.post(tick);
        if (!checked) {
            checked = true;
            checkUpdate(false);
        }
    }

    @Override
    protected void onPause() {
        h.removeCallbacks(tick);
        if (walking) stopWalk();
        super.onPause();
    }

    static class SignalGraph extends View {
        private final float[] data = new float[90];
        private int count = 0;
        private final boolean signalMode;
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);

        SignalGraph(Context c, boolean signalMode) {
            super(c);
            this.signalMode = signalMode;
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

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth(), hh = getHeight();
            float dn = getResources().getDisplayMetrics().density;
            float top = 16f * dn, bottom = hh - 6f * dn;
            float max = 10f;
            if (!signalMode) {
                for (int i = 0; i < count; i++) max = Math.max(max, data[i] * 1.2f);
            }
            float[] marks = signalMode ? new float[]{-40, -55, -70, -85} : new float[]{max, max / 2f};
            for (float m : marks) {
                float yy = signalMode ? yOf(m, top, bottom) : bottom - (bottom - top) * (m / max);
                cv.drawLine(0, yy, w, yy, grid);
                String label = signalMode ? String.valueOf((int) m) : ((int) m) + " Mbps";
                cv.drawText(label, w - txt.measureText(label) - 4, yy - 3, txt);
            }
            if (count < 2) return;
            Path p = new Path();
            float step = w / (data.length - 1f);
            for (int i = 0; i < count; i++) {
                float x = i * step;
                float yy = signalMode ? yOf(data[i], top, bottom) : bottom - (bottom - top) * Math.min(1f, data[i] / max);
                if (i == 0) p.moveTo(x, yy);
                else p.lineTo(x, yy);
            }
            line.setColor(signalMode ? levelColor((int) data[count - 1]) : ACCENT);
            cv.drawPath(p, line);
        }

        private static float yOf(float v, float top, float bottom) {
            float t = Math.max(0f, Math.min(1f, (v + 95f) / 60f));
            return bottom - (bottom - top) * t;
        }
    }
}
