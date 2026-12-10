package bd.nesco.balance;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ValueCallback;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

/**
 * NESCO prepaid balance checker for elders. The home screen shows colour blocks for both
 * meters; "বিস্তারিত তথ্য" shows a slip-style page. Daily usage is worked out from a history of
 * balance snapshots kept on the phone and (when a token was baked in at build time) synced
 * through a JSON file in the GitHub repo. New builds are found through GitHub releases and
 * installed from inside the app.
 */
public class MainActivity extends Activity {

    static final String PANEL_URL = "https://customer.nesco.gov.bd/pre/panel";

    // { meter label, consumer number, sanctioned load in kW } -- edit here to add or rename meters
    static final String[][] METERS = {
            {"আব্বুর মিটার", "21004406", "4"},
            {"সায়াদের মিটার", "21902119", "2"},
    };

    // Shared history file in GitHub (read is public, write needs the build-time token)
    static final String GH_OWNER = "SyedMDShad";
    static final String GH_REPO = "2025";
    static final String GH_BRANCH = "2025";
    static final String GH_PATH = "nesco-data/history.json";

    static final double RED_BELOW = 150;
    static final double YELLOW_BELOW = 250;

    // Residential LT-A slabs (monthly units) and rates in Tk/unit, from June 2026
    static final double[] LIM = {50, 75, 200, 300, 400, 600, Double.MAX_VALUE};
    static final double[] RATE = {4.63, 5.26, 8.50, 9.10, 9.62, 15.01, 17.35};
    static final String[] SLAB_TXT = {"০ থেকে ৫০ ইউনিট", "৫১ থেকে ৭৫ ইউনিট", "৭৬ থেকে ২০০ ইউনিট",
            "২০১ থেকে ৩০০ ইউনিট", "৩০১ থেকে ৪০০ ইউনিট", "৪০১ থেকে ৬০০ ইউনিট", "৬০০ ইউনিটের বেশি"};
    static final String[] BN_MONTHS = {"জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
            "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"};

    /** Developer credit; the contact address comes from the build (NESCO_CREDIT_EMAIL). */
    static String creditText() {
        return "Developed by Syed MD Shad\nShad.Linux@Gmail.Com / +8801756684429";
    }

    private static final int GREEN = 0xFF2E7D32;
    private static final int YELLOW = 0xFFE08A00;
    private static final int RED = 0xFFC62828;
    private static final int BLUE = 0xFF1565C0;
    private static final int NAVY = 0xFF1A237E;
    private static final int GRAY = 0xFF546E7A;
    private static final int DARK = 0xFF263238;

    private static final int LOADING = 0, OK = 1, ERROR = 2;
    private static final int U_NONE = 0, U_AVAIL = 1, U_ASK = 2, U_DOWN = 3, U_FAIL = 4;

    private static class Rc {
        double rent, demand, pfc, vat, debt, rebate, energy, amount, units;
        String medium, dateStr;
        long time;
    }

    private static class MeterState {
        String name, cust;
        double kw;
        int idx;
        int status = LOADING;
        double bal = Double.NaN;
        String asOf = "", dues = "", dayKey = null;
        Date asOfDate;
        String err = "";
        List<Rc> rcs = new ArrayList<Rc>();
        long firstRc = Long.MAX_VALUE;
    }

    private static class DayUse {
        double tk, units, mtdTk, mtdUnits, bal;
        int gap = 1;
        boolean partial;
    }

    /** Everything the home and details screens need for one meter. */
    private static class M {
        boolean ok, yHas, mHas, daysHas, hasUsed;
        double bal, yTk, yU, mTk, mU, rate, left, avg, units, usedTk, usedU;
        long days;
        int slab;
        Rc rc;
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat kf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    private SharedPreferences prefs;
    private WebView web;
    private MeterState[] states;
    private ScrollView scroll;
    private LinearLayout content;
    private LinearLayout target;
    private TextView refreshBtn;
    private int screen = 0;

    private final HashMap<String, TreeMap<String, double[]>> hist = new HashMap<String, TreeMap<String, double[]>>();
    /** Every recharge ever seen, per consumer number, keyed by date|amount|energy. Never shrinks. */
    private final HashMap<String, TreeMap<String, JSONObject>> rch = new HashMap<String, TreeMap<String, JSONObject>>();

    private int loadingIdx = -1;
    private boolean submitted = false;
    private boolean busy = false;
    private long lastLoad = 0;

    // in-app update state
    private int upState = U_NONE;
    private int upPct = 0;
    private String upUrl = null;
    private File apkFile = null;
    private boolean awaitingPerm = false;
    private TextView upPctTv;
    private View upFill, upRest;

    private final Runnable timeout = new Runnable() {
        @Override
        public void run() {
            if (loadingIdx >= 0) {
                markError(loadingIdx, "সময় শেষ, NESCO সাইট সাড়া দেয়নি");
                nextInQueue();
            }
        }
    };

    // ================================================================ lifecycle / UI

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("nesco", MODE_PRIVATE);
        loadHist();

        states = new MeterState[METERS.length];
        for (int i = 0; i < METERS.length; i++) {
            states[i] = new MeterState();
            states[i].name = METERS[i][0];
            states[i].cust = METERS[i][1];
            states[i].kw = num(METERS[i][2]);
            states[i].idx = i;
        }

        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        web.setAlpha(0f);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                onPage(view);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame() && loadingIdx >= 0) {
                    markError(loadingIdx, "সাইট খুলছে না (" + error.getDescription() + ")");
                    nextInQueue();
                }
            }
        });

        FrameLayout frame = new FrameLayout(this);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFFF4F6F8);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(10), dp(14), dp(10), dp(28));
        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        frame.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        frame.addView(web, new FrameLayout.LayoutParams(1, 1));
        setContentView(frame);

        FetchJob.Net.bindDirect(this);
        FetchJob.schedule(this, false);
        restoreCached();
        render();
        loadAll();
    }

    /** Shows the last saved data at once (and picks up anything the midnight job saved). */
    private void restoreCached() {
        for (MeterState st : states) {
            String pend = prefs.getString("pend_" + st.cust, null);
            if (pend != null) {
                try {
                    JSONArray a = new JSONArray(pend);
                    for (int i = 0; i < a.length(); i++) onMeterResult(st.idx, a.getJSONObject(i));
                } catch (Exception ignored) {
                }
                prefs.edit().remove("pend_" + st.cust).apply();
            }
            String raw = prefs.getString("raw_" + st.cust, null);
            if (raw != null) {
                try {
                    onMeterResult(st.idx, new JSONObject(raw));
                } catch (Exception ignored) {
                }
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (awaitingPerm) {
            if (Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls()) {
                installApk();
            } else {
                awaitingPerm = false;
                upState = U_AVAIL;
                render();
            }
            return;
        }
        if (!busy && lastLoad > 0 && System.currentTimeMillis() - lastLoad > 10 * 60 * 1000L) {
            loadAll();
        }
    }

    @Override
    public void onBackPressed() {
        if (screen != 0) {
            open(0);
        } else {
            super.onBackPressed();
        }
    }

    private void open(int s) {
        screen = s;
        render();
        scroll.scrollTo(0, 0);
    }

    private void updateCard(int i) {
        render();
    }

    private void renderDetail() {
        render();
    }

    private void render() {
        if (content == null) return;
        target = content;
        upPctTv = null;
        upFill = null;
        upRest = null;
        content.removeAllViews();
        try {
            if (screen == 0) home();
            else detail();
        } catch (Throwable t) {
            content.removeAllViews();
            TextView e = text(14, RED, true);
            StackTraceElement[] st = t.getStackTrace();
            e.setText("পর্দা আঁকতে ভুল হয়েছে। এটা ডেভেলপারকে দেখান:\n" + t + (st.length > 0 ? "\n" + st[0] : "") + (st.length > 1 ? "\n" + st[1] : ""));
            content.addView(e);
        }
    }

    static int colorFor(double bal) {
        return bal < RED_BELOW ? RED : (bal < YELLOW_BELOW ? YELLOW : GREEN);
    }

    // ---------------------------------------------------------------- derived numbers

    private double mtdTk(MeterState st) {
        if (st.dayKey == null) return 0;
        TreeMap<String, double[]> h = hist.get(st.cust);
        if (h == null || h.get(st.dayKey) == null) return 0;
        return Math.max(0, h.get(st.dayKey)[0] - baseL(st, st.dayKey));
    }

    private boolean isCurrentMonth(MeterState st) {
        if (st.dayKey == null) return false;
        try {
            Calendar c = Calendar.getInstance();
            c.setTime(kf.parse(st.dayKey));
            Calendar now = Calendar.getInstance();
            return now.get(Calendar.YEAR) == c.get(Calendar.YEAR) && now.get(Calendar.MONTH) == c.get(Calendar.MONTH);
        } catch (Exception e) {
            return false;
        }
    }

    /** Average daily spend over up to the last 7 recorded days (0 when unknown). */
    private double avgDaily(MeterState st) {
        TreeMap<String, double[]> h = hist.get(st.cust);
        if (h == null || st.dayKey == null) return 0;
        double[] cur = h.get(st.dayKey);
        if (cur == null) return 0;
        String k = st.dayKey;
        int steps = 0;
        while (steps < 7) {
            String p = h.lowerKey(k);
            if (p == null) break;
            k = p;
            steps++;
        }
        try {
            if (steps > 0) {
                long days = Math.round((kf.parse(st.dayKey).getTime() - kf.parse(k).getTime()) / 86400000.0);
                if (days < 1) return 0;
                return Math.max(0, (cur[0] - h.get(k)[0]) / days);
            }
        } catch (Exception e) {
            return 0;
        }
        DayUse d = dayUse(st, st.dayKey, true);
        return d == null ? 0 : d.tk / Math.max(1, d.gap);
    }

    /** Spend and units since the given recharge, using the day-level history. */
    private double[] usedSince(MeterState st, Rc rc) {
        TreeMap<String, double[]> h = hist.get(st.cust);
        if (st.dayKey == null || h == null || h.get(st.dayKey) == null) return null;
        if (st.asOfDate != null && rc.time > st.asOfDate.getTime()) return new double[]{0, 0};
        String bk = h.lowerKey(kf.format(new Date(rc.time)));
        double base = bk == null ? 0 : h.get(bk)[0];
        double used = Math.max(0, h.get(st.dayKey)[0] - base);
        double mt = mtdTk(st);
        double units = Math.max(0, unitsFor(mt) - unitsFor(Math.max(0, mt - used)));
        return new double[]{used, units};
    }

    private M calc(MeterState st) {
        M m = new M();
        if (st.status != OK || Double.isNaN(st.bal)) return m;
        m.ok = true;
        m.bal = st.bal;
        m.rc = st.rcs.isEmpty() ? null : st.rcs.get(0);
        double u0 = 0;
        if (st.dayKey != null) {
            DayUse d = dayUse(st, st.dayKey, true);
            if (d != null && d.gap <= 1) {
                m.yHas = true;
                m.yTk = d.tk;
                m.yU = d.units;
            }
            m.mHas = true;
            m.mTk = mtdTk(st);
            m.mU = unitsFor(m.mTk);
            if (isCurrentMonth(st)) u0 = m.mU;
        }
        m.slab = slabIndex(u0);
        m.rate = RATE[m.slab];
        m.left = m.slab < LIM.length - 1 ? LIM[m.slab] - u0 : 0;
        double tu = 0;
        for (double[] seg : plan(u0, st.bal)) tu += seg[0];
        m.units = tu;
        m.avg = avgDaily(st);
        if (m.avg > 0.5) {
            m.daysHas = true;
            m.days = rnd(st.bal / m.avg);
        }
        if (m.rc != null) {
            double[] u = usedSince(st, m.rc);
            if (u != null) {
                m.hasUsed = true;
                m.usedTk = u[0];
                m.usedU = u[1];
            }
        }
        return m;
    }

    /** Whole taka: under 50 paisa rounds down, 50 paisa or more rounds up. */
    static long rnd(double v) {
        return (long) Math.floor(v + 0.5);
    }

    static String wn(long v) {
        return bn(String.valueOf(v));
    }

    static String f1(double v) {
        return bn(String.format(Locale.US, "%.1f", v));
    }

    /** Money as in a slip: no ".00" unless there is real paisa. */
    static String fm(double v) {
        if (Math.abs(v - Math.rint(v)) < 0.005) return bn(String.valueOf((long) Math.rint(v)));
        return bn(String.format(Locale.US, "%.2f", v));
    }

    // ---------------------------------------------------------------- home

    private void home() {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(19, NAVY, true);
        title.setText("বিদ্যুৎ ব্যালেন্স");
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        refreshBtn = text(13, Color.WHITE, true);
        refreshBtn.setText("রিফ্রেশ");
        refreshBtn.setPadding(dp(14), dp(7), dp(14), dp(7));
        refreshBtn.setBackground(rounded(BLUE, 18));
        refreshBtn.setAlpha(busy ? 0.5f : 1f);
        refreshBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!busy) loadAll();
            }
        });
        if (upState == U_AVAIL || upState == U_FAIL) {
            TextView ub = text(16, Color.WHITE, true);
            ub.setText(upState == U_FAIL ? "!" : "↓");
            ub.setGravity(Gravity.CENTER);
            ub.setBackground(rounded(0xFFD85A30, 18));
            ub.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startDownload();
                }
            });
            LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(dp(36), dp(36));
            ul.rightMargin = dp(8);
            head.addView(ub, ul);
        }
        head.addView(refreshBtn);
        content.addView(head);

        if (!busy) {
            for (MeterState st : states) {
                if (st.err.length() > 0) {
                    TextView er = text(12.5f, RED, true);
                    er.setText(st.name + ": নতুন ডেটা আনা যায়নি। " + st.err + (Double.isNaN(st.bal) ? "" : " (আগের ডেটা দেখাচ্ছে)"));
                    er.setPadding(dp(4), dp(8), dp(4), 0);
                    content.addView(er);
                }
            }
        }

        M[] ms = new M[states.length];
        for (int i = 0; i < states.length; i++) ms[i] = calc(states[i]);
        boolean any = false;
        for (M m : ms) if (m.ok) any = true;

        // 1. balance
        long sBal = 0;
        double sBalRaw = 0, sUnits = 0, sAvg = 0;
        boolean anyAvg = false;
        for (M m : ms) {
            if (!m.ok) continue;
            sBal += rnd(m.bal);
            sBalRaw += m.bal;
            sUnits += m.units;
            if (m.daysHas) {
                sAvg += m.avg;
                anyAvg = true;
            }
        }
        LinearLayout g1 = block(0xFFD7E8F8);
        bigTop(g1, "টাকা আছে", true, any ? taka(wn(sBal), 42, 21, colorFor(sBalRaw)) : dash(42),
                anyAvg && sAvg > 0.5 ? "প্রায় " + wn(rnd(sBalRaw / sAvg)) + " দিন চলবে" : null,
                any ? wn(rnd(sUnits)) + " ইউনিট" : null);
        LinearLayout r1 = cols(g1);
        for (int i = 0; i < states.length; i++) {
            M m = ms[i];
            colHead(r1, i, states[i], m.ok ? taka(wn(rnd(m.bal)), 32, 18, colorFor(m.bal)) : dash(32),
                    m.ok && m.daysHas ? "প্রায় " + wn(m.days) + " দিন" : null,
                    m.ok ? wn(rnd(m.units)) + " ইউনিট" : null);
        }

        // 2. yesterday
        long sY = 0;
        double sYU = 0;
        boolean anyY = false;
        for (M m : ms) {
            if (m.ok && m.yHas) {
                sY += rnd(m.yTk);
                sYU += m.yU;
                anyY = true;
            }
        }
        LinearLayout g2 = block(0xFFFBE8CB);
        bigTop(g2, "কালকের খরচ", true, anyY ? taka(wn(sY), 42, 21, DARK) : dash(42), null, anyY ? f1(sYU) + " ইউনিট" : null);
        LinearLayout r2 = cols(g2);
        for (int i = 0; i < states.length; i++) {
            M m = ms[i];
            boolean has = m.ok && m.yHas;
            colHead(r2, i, states[i], has ? taka(wn(rnd(m.yTk)), 32, 18, DARK) : dash(32), null, has ? f1(m.yU) + " ইউনিট" : null);
        }

        // 3. month
        long sM = 0;
        double sMU = 0;
        boolean anyM = false;
        for (M m : ms) {
            if (m.ok && m.mHas) {
                sM += rnd(m.mTk);
                sMU += m.mU;
                anyM = true;
            }
        }
        LinearLayout g3 = block(0xFFE0DEF7);
        bigTop(g3, "এই মাসের খরচ", true, anyM ? taka(wn(sM), 42, 21, DARK) : dash(42), null, anyM ? f1(sMU) + " ইউনিট" : null);
        LinearLayout r3 = cols(g3);
        for (int i = 0; i < states.length; i++) {
            M m = ms[i];
            boolean has = m.ok && m.mHas;
            colHead(r3, i, states[i], has ? taka(wn(rnd(m.mTk)), 32, 18, DARK) : dash(32), null, has ? f1(m.mU) + " ইউনিট" : null);
        }

        // 4. last recharge
        LinearLayout g4 = block(0xFFCCDCEB);
        bigTop(g4, "শেষ রিচার্জ", false, null, null, null);
        LinearLayout r4 = cols(g4);
        for (int i = 0; i < states.length; i++) {
            Rc rc = ms[i].rc;
            colHead(r4, i, states[i], rc != null ? taka(fm(rc.amount), 32, 18, DARK) : dash(32), null,
                    rc != null && rc.time > 0 ? dayLabel(kf.format(new Date(rc.time))) : null);
        }

        // 5. rate
        LinearLayout g5 = block(0xFFCDEAE1);
        double topRate = 0;
        boolean anyRate = false;
        for (M m : ms) {
            if (m.ok) {
                anyRate = true;
                topRate = Math.max(topRate, m.rate);
            }
        }
        bigTop(g5, "এখন রেট চলছে", false, anyRate ? taka(f2(topRate), 42, 21, DARK) : dash(42), "প্রতি ইউনিট", null);
        LinearLayout r5 = cols(g5);
        for (int i = 0; i < states.length; i++) {
            M m = ms[i];
            colHead(r5, i, states[i], m.ok ? taka(f2(m.rate), 32, 18, DARK) : dash(32), null,
                    m.ok ? (m.slab < LIM.length - 1 ? "আরও " + wn(rnd(m.left)) + " ইউনিট বাকি" : "সবচেয়ে বেশি রেট") : null);
        }
        slabList(g5, ms);

        // 6. daily
        dailyBlock();

        // details button
        LinearLayout btn = new LinearLayout(this);
        btn.setOrientation(LinearLayout.HORIZONTAL);
        btn.setGravity(Gravity.CENTER_VERTICAL);
        btn.setPadding(dp(16), dp(15), dp(16), dp(15));
        btn.setBackground(rounded(Color.WHITE, 14));
        TextView bt = text(16, BLUE, true);
        bt.setText("বিস্তারিত তথ্য দেখুন");
        btn.addView(bt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView ba = text(20, BLUE, true);
        ba.setText("›");
        btn.addView(ba);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                open(1);
            }
        });
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bl.topMargin = dp(14);
        content.addView(btn, bl);

        updateRow();
        credit();
    }

    private void credit() {
        TextView c = text(10.5f, 0xFF90A4AE, false);
        c.setText(creditText());
        c.setGravity(Gravity.CENTER);
        c.setPadding(0, dp(16), 0, 0);
        content.addView(c);
    }

    private LinearLayout block(int bg) {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(rounded(bg, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        content.addView(g, lp);
        return g;
    }

    /** Number with a smaller unit word after a clear gap. */
    private CharSequence taka(String num, int numSp, int unitSp, int color) {
        SpannableStringBuilder b = new SpannableStringBuilder(num);
        b.setSpan(new AbsoluteSizeSpan(numSp, true), 0, b.length(), 0);
        b.setSpan(new ForegroundColorSpan(color), 0, b.length(), 0);
        int s = b.length();
        b.append("   টাকা");
        b.setSpan(new AbsoluteSizeSpan(unitSp, true), s, b.length(), 0);
        b.setSpan(new ForegroundColorSpan(GRAY), s, b.length(), 0);
        b.setSpan(new StyleSpan(Typeface.NORMAL), s, b.length(), 0);
        return b;
    }

    private CharSequence dash(int sp) {
        SpannableStringBuilder b = new SpannableStringBuilder("—");
        b.setSpan(new AbsoluteSizeSpan(sp, true), 0, b.length(), 0);
        b.setSpan(new ForegroundColorSpan(GRAY), 0, b.length(), 0);
        return b;
    }

    private void bigTop(LinearLayout g, String title, boolean both, CharSequence val, String l1, String l2) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(10), dp(12), dp(10), dp(10));
        TextView t = text(16, DARK, true);
        SpannableStringBuilder sb = new SpannableStringBuilder(title);
        if (both) {
            int s = sb.length();
            sb.append(" (২ মিটার মিলে)");
            sb.setSpan(new AbsoluteSizeSpan(12, true), s, sb.length(), 0);
            sb.setSpan(new ForegroundColorSpan(GRAY), s, sb.length(), 0);
            sb.setSpan(new StyleSpan(Typeface.NORMAL), s, sb.length(), 0);
        }
        t.setText(sb);
        t.setGravity(Gravity.CENTER);
        box.addView(t);
        if (val != null) {
            TextView v = text(42, DARK, true);
            v.setText(val);
            v.setGravity(Gravity.CENTER);
            box.addView(v);
        }
        if (l1 != null) {
            TextView a = text(17, DARK, true);
            a.setText(l1);
            a.setGravity(Gravity.CENTER);
            box.addView(a);
        }
        if (l2 != null) {
            TextView b = text(13, GRAY, false);
            b.setText(l2);
            b.setGravity(Gravity.CENTER);
            box.addView(b);
        }
        g.addView(box);
    }

    private LinearLayout cols(LinearLayout g) {
        View line = new View(this);
        line.setBackgroundColor(0x59808080);
        g.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        g.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    private void colHead(LinearLayout row, int i, MeterState st, CharSequence val, String l1, String l2) {
        if (i > 0) {
            View line = new View(this);
            line.setBackgroundColor(0x59808080);
            row.addView(line, new LinearLayout.LayoutParams(1, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(6), dp(10), dp(6), dp(12));
        TextView n = text(15, DARK, true);
        n.setText(st.name);
        n.setGravity(Gravity.CENTER);
        c.addView(n);
        TextView cn = text(12, GRAY, false);
        cn.setText(st.cust);
        cn.setGravity(Gravity.CENTER);
        c.addView(cn);
        if (val != null) {
            TextView v = text(32, DARK, true);
            v.setText(val);
            v.setGravity(Gravity.CENTER);
            c.addView(v);
        }
        if (l1 != null) {
            TextView a = text(15, DARK, true);
            a.setText(l1);
            a.setGravity(Gravity.CENTER);
            c.addView(a);
        }
        if (l2 != null) {
            TextView b = text(12, GRAY, false);
            b.setText(l2);
            b.setGravity(Gravity.CENTER);
            c.addView(b);
        }
        row.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    private void slabList(LinearLayout g, M[] ms) {
        View line = new View(this);
        line.setBackgroundColor(0x59808080);
        g.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(8), dp(12), dp(10));
        TextView h = text(14, DARK, true);
        h.setText("সব স্ল্যাবের রেট");
        h.setGravity(Gravity.CENTER);
        h.setPadding(0, 0, 0, dp(4));
        box.addView(h);
        for (int i = 0; i < LIM.length; i++) {
            boolean on = false;
            for (M m : ms) if (m.ok && m.slab == i) on = true;
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setPadding(dp(8), dp(4), dp(8), dp(4));
            if (on) r.setBackground(rounded(0x4D1D9E75, 8));
            TextView a = text(15, on ? DARK : GRAY, on);
            a.setText(SLAB_TXT[i]);
            r.addView(a, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView b = text(15, DARK, true);
            b.setText(f2(RATE[i]) + " টাকা");
            r.addView(b);
            box.addView(r);
        }
        g.addView(box);
    }

    private TextView cell(CharSequence t, float sp, int color, boolean bold) {
        TextView v = text(sp, color, bold);
        v.setText(t);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(2), dp(7), dp(2), dp(7));
        return v;
    }

    private void dailyBlock() {
        LinearLayout g = block(0xFFF6DDE5);
        bigTop(g, "দিনের খরচ", false, null, null, null);
        float[] w = {0.7f, 1.1f, 1f, 1f};
        String[] hd = {"দিন", "দুই মিটার মিলে", "আব্বু", "সায়াদ"};
        LinearLayout hr = dRow(g);
        for (int i = 0; i < 4; i++) {
            hr.addView(cell(hd[i], 12, GRAY, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w[i]));
        }

        Calendar now = Calendar.getInstance();
        LinearLayout tr = dRow(g);
        tr.addView(dayCell(now), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, w[0]));
        for (int i = 1; i < 4; i++) {
            TextView t = cell("রাতে যোগ হবে", 12, GRAY, false);
            t.setGravity(Gravity.CENTER);
            tr.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, w[i]));
        }

        Calendar c = Calendar.getInstance();
        int shown = 0;
        for (int back = 1; back <= 14 && shown < 3; back++) {
            c.setTime(now.getTime());
            c.add(Calendar.DAY_OF_MONTH, -back);
            String key = kf.format(c.getTime());
            DayUse[] du = new DayUse[states.length];
            boolean any = false;
            for (int i = 0; i < states.length; i++) {
                du[i] = dayUse(states[i], key, false);
                if (du[i] != null) any = true;
            }
            if (!any) continue;
            shown++;
            LinearLayout r = dRow(g);
            r.addView(dayCell(c), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, w[0]));
            boolean all = true;
            long sT = 0;
            double sU = 0;
            for (DayUse d : du) {
                if (d == null) {
                    all = false;
                } else {
                    sT += rnd(d.tk);
                    sU += d.units;
                }
            }
            r.addView(moneyCell(all ? wn(sT) : null, all ? f1(sU) : null),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, w[1]));
            for (int i = 0; i < du.length; i++) {
                r.addView(moneyCell(du[i] == null ? null : wn(rnd(du[i].tk)), du[i] == null ? null : f1(du[i].units)),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, w[2 + i]));
            }
        }
    }

    private LinearLayout dRow(LinearLayout g) {
        View line = new View(this);
        line.setBackgroundColor(0x40808080);
        g.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        g.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    private View dayCell(Calendar c) {
        Calendar now = Calendar.getInstance();
        boolean today = now.get(Calendar.YEAR) == c.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR);
        String mon = BN_MONTHS[c.get(Calendar.MONTH)];
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        TextView a = text(18, DARK, true);
        a.setText(today ? "আজ" : bn(String.valueOf(c.get(Calendar.DAY_OF_MONTH))));
        a.setGravity(Gravity.CENTER);
        v.addView(a);
        TextView b = text(10, GRAY, false);
        b.setText(today ? bn(String.valueOf(c.get(Calendar.DAY_OF_MONTH))) + " " + mon : mon);
        b.setGravity(Gravity.CENTER);
        v.addView(b);
        return v;
    }

    private View moneyCell(String tk, String units) {
        TextView v = text(19, DARK, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(2), dp(6), dp(2), dp(6));
        if (tk == null) {
            v.setText("—");
            v.setTextColor(GRAY);
            return v;
        }
        SpannableStringBuilder b = new SpannableStringBuilder(tk);
        int s = b.length();
        b.append("  টাকা");
        b.setSpan(new AbsoluteSizeSpan(13, true), s, b.length(), 0);
        b.setSpan(new ForegroundColorSpan(GRAY), s, b.length(), 0);
        b.setSpan(new StyleSpan(Typeface.NORMAL), s, b.length(), 0);
        int s2 = b.length();
        b.append("\n" + units + " ইউনিট");
        b.setSpan(new AbsoluteSizeSpan(11, true), s2, b.length(), 0);
        b.setSpan(new ForegroundColorSpan(GRAY), s2, b.length(), 0);
        b.setSpan(new StyleSpan(Typeface.NORMAL), s2, b.length(), 0);
        v.setText(b);
        return v;
    }

    // ---------------------------------------------------------------- update row (bottom of home)

    private void updateRow() {
        if (upState == U_NONE || upState == U_AVAIL || upState == U_ASK) return;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(14), dp(11), dp(14), dp(11));
        row.setBackground(rounded(0xFFFBE0D6, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        content.addView(row, lp);

        if (upState == U_AVAIL || upState == U_FAIL) {
            TextView a = text(16, DARK, true);
            a.setText(upState == U_FAIL ? "আপডেট নামানো যায়নি" : "নতুন আপডেট আছে");
            row.addView(a);
            TextView b = text(13, GRAY, false);
            b.setText(upState == U_FAIL ? "আবার চেষ্টা করুন" : "আপডেট করুন");
            row.addView(b);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    upState = U_ASK;
                    render();
                }
            });
        } else if (upState == U_ASK) {
            TextView a = text(16, DARK, true);
            a.setText("নামিয়ে এখনই ইনস্টল করবেন?");
            row.addView(a);
            LinearLayout bs = new LinearLayout(this);
            bs.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bl.topMargin = dp(8);
            row.addView(bs, bl);
            TextView later = text(15, DARK, true);
            later.setText("পরে");
            later.setGravity(Gravity.CENTER);
            later.setPadding(0, dp(10), 0, dp(10));
            later.setBackground(rounded(Color.WHITE, 10));
            later.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    upState = U_AVAIL;
                    render();
                }
            });
            LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            l1.rightMargin = dp(6);
            bs.addView(later, l1);
            TextView go = text(15, Color.WHITE, true);
            go.setText("আপডেট করুন");
            go.setGravity(Gravity.CENTER);
            go.setPadding(0, dp(10), 0, dp(10));
            go.setBackground(rounded(0xFFD85A30, 10));
            go.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startDownload();
                }
            });
            LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f);
            l2.leftMargin = dp(6);
            bs.addView(go, l2);
        } else {
            upPctTv = text(16, DARK, true);
            upPctTv.setText("আপডেট নামছে " + wn(upPct) + "%");
            row.addView(upPctTv);
            LinearLayout bar = new LinearLayout(this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setBackground(rounded(0x33000000, 4));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8));
            bl.topMargin = dp(8);
            bl.bottomMargin = dp(6);
            row.addView(bar, bl);
            upFill = new View(this);
            upFill.setBackground(rounded(0xFFD85A30, 4));
            upRest = new View(this);
            bar.addView(upFill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, upPct)));
            bar.addView(upRest, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, Math.max(0, 100 - upPct)));
            TextView b = text(13, GRAY, false);
            b.setText("নামা শেষে ইনস্টল শুরু হবে");
            row.addView(b);
        }
    }

    private void showProgress(int p) {
        upPct = p;
        if (upPctTv != null) upPctTv.setText("আপডেট নামছে " + wn(p) + "%");
        if (upFill != null && upRest != null) {
            ((LinearLayout.LayoutParams) upFill.getLayoutParams()).weight = Math.max(1, p);
            ((LinearLayout.LayoutParams) upRest.getLayoutParams()).weight = Math.max(0, 100 - p);
            upFill.requestLayout();
        }
    }

    /** Looks at the GitHub releases for a newer nesco-build-N than this app's version code. */
    private void checkUpdate() {
        if (upState == U_DOWN || upState == U_ASK) return;
        String[] r = http("GET", "https://api.github.com/repos/" + GH_OWNER + "/" + GH_REPO + "/releases?per_page=50", null, null);
        if (!"200".equals(r[0])) return;
        try {
            JSONArray a = new JSONArray(r[1]);
            int best = 0;
            String bestUrl = null;
            for (int i = 0; i < a.length(); i++) {
                JSONObject rel = a.getJSONObject(i);
                String tag = rel.optString("tag_name");
                if (!tag.startsWith("nesco-build-") || rel.optBoolean("draft")) continue;
                int n;
                try {
                    n = Integer.parseInt(tag.substring(12));
                } catch (NumberFormatException e) {
                    continue;
                }
                JSONArray assets = rel.optJSONArray("assets");
                if (assets == null) continue;
                for (int j = 0; j < assets.length(); j++) {
                    JSONObject as = assets.getJSONObject(j);
                    if ("nesco-balance.apk".equals(as.optString("name")) && n > best) {
                        best = n;
                        bestUrl = as.optString("browser_download_url");
                    }
                }
            }
            if (bestUrl != null && best > BuildConfig.VERSION_CODE) {
                upUrl = bestUrl;
                if (upState == U_NONE || upState == U_FAIL) upState = U_AVAIL;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (screen == 0 && upState != U_DOWN) render();
                    }
                });
            }
        } catch (Exception ignored) {
        }
    }

    private void startDownload() {
        if (upUrl == null) return;
        upState = U_DOWN;
        upPct = 0;
        render();
        new Thread(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection c = null;
                try {
                    File dir = new File(getCacheDir(), "upd");
                    dir.mkdirs();
                    File f = new File(dir, "update.apk");
                    c = (HttpURLConnection) new URL(upUrl).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(30000);
                    c.setInstanceFollowRedirects(true);
                    c.setRequestProperty("User-Agent", "nesco-balance-app");
                    if (c.getResponseCode() != 200) throw new IOException("http " + c.getResponseCode());
                    long total = c.getContentLength();
                    InputStream in = c.getInputStream();
                    FileOutputStream out = new FileOutputStream(f);
                    byte[] buf = new byte[16384];
                    long got = 0;
                    int last = -1, n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        got += n;
                        if (total > 0) {
                            final int p = (int) (got * 100 / total);
                            if (p != last) {
                                last = p;
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        showProgress(p);
                                    }
                                });
                            }
                        }
                    }
                    out.close();
                    in.close();
                    if (total > 0 && got < total) throw new IOException("short");
                    apkFile = f;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            showProgress(100);
                            installApk();
                        }
                    });
                } catch (Exception e) {
                    upState = U_FAIL;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            render();
                        }
                    });
                } finally {
                    if (c != null) c.disconnect();
                }
            }
        }).start();
    }

    /** Hands the downloaded APK to Android's installer (it asks the person to confirm). */
    private void installApk() {
        if (apkFile == null || !apkFile.exists()) {
            awaitingPerm = false;
            upState = U_FAIL;
            render();
            return;
        }
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            awaitingPerm = true;
            Intent s = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()));
            startActivity(s);
            return;
        }
        awaitingPerm = false;
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(Uri.parse("content://" + ApkProvider.AUTH + "/update.apk"), "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
            upState = U_AVAIL;
        } catch (Exception e) {
            upState = U_FAIL;
        }
        render();
    }

    // ================================================================ loading queue

    private void loadAll() {
        busy = true;
        lastLoad = System.currentTimeMillis();
        for (int i = 0; i < states.length; i++) {
            if (states[i].status != OK) states[i].status = LOADING;
            updateCard(i);
        }
        renderDetail();
        new Thread(new Runnable() {
            @Override
            public void run() {
                FetchJob.Net.await(2500);
                pullHistory();
                checkUpdate();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        startLoad(0);
                    }
                });
            }
        }).start();
    }

    private void startLoad(int idx) {
        loadingIdx = idx;
        submitted = false;
        handler.removeCallbacks(timeout);
        handler.postDelayed(timeout, 30000);
        web.loadUrl(PANEL_URL);
    }

    private void nextInQueue() {
        handler.removeCallbacks(timeout);
        int next = loadingIdx + 1;
        loadingIdx = -1;
        if (next < states.length) {
            startLoad(next);
        } else {
            busy = false;
            render();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    pushHistory();
                }
            }).start();
        }
    }

    private void markError(int idx) {
        markError(idx, "ব্যালেন্সের পাতা পড়া যায়নি");
    }

    private void markError(int idx, String msg) {
        states[idx].err = msg;
        if (Double.isNaN(states[idx].bal)) states[idx].status = ERROR;
        else states[idx].status = OK;
        updateCard(idx);
        renderDetail();
    }

    private void onPage(final WebView view) {
        final int idx = loadingIdx;
        if (idx < 0) return;
        final String cust = states[idx].cust;
        String js;
        try {
            js = asset("read.js").replace("__CUST__", cust);
        } catch (IOException e) {
            markError(idx);
            nextInQueue();
            return;
        }
        view.evaluateJavascript(js, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                handleRead(view, idx, value);
            }
        });
    }

    private void handleRead(WebView view, int idx, String raw) {
        if (loadingIdx != idx || raw == null) return;
        try {
            Object v = new JSONTokener(raw).nextValue();
            JSONObject o = new JSONObject(String.valueOf(v));
            String state = o.optString("state");
            if ("result".equals(state)) {
                try {
                    onMeterResult(idx, o);
                } catch (Exception e) {
                    markError(idx, "ডেটা সাজাতে ভুল: " + e);
                }
                nextInQueue();
            } else if ("form".equals(state) && !submitted) {
                submitted = true;
                view.evaluateJavascript(asset("submit.js").replace("__CUST__", states[idx].cust), null);
            }
            // otherwise wait for the next page event or the timeout
        } catch (Exception e) {
            // ignore, the timeout reports the failure
        }
    }

    private void onMeterResult(int idx, JSONObject o) {
        MeterState st = states[idx];
        st.err = "";
        prefs.edit().putString("raw_" + st.cust, o.toString()).apply();
        st.rcs.clear();
        st.dues = o.optString("dues", "");
        st.asOf = o.optString("asOf", "");
        st.asOfDate = parseAsOf(st.asOf);
        String balStr = o.optString("balance", "").replace(",", "").trim();
        st.bal = Double.NaN;
        if (balStr.length() > 0) {
            try {
                st.bal = Double.parseDouble(balStr);
            } catch (NumberFormatException ignored) {
            }
        }
        JSONArray arr = o.optJSONArray("recharges");
        st.firstRc = Long.MAX_VALUE;
        synchronized (this) {
            TreeMap<String, JSONObject> store = rch.get(st.cust);
            if (store == null) {
                store = new TreeMap<String, JSONObject>();
                rch.put(st.cust, store);
            }
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject r = arr.optJSONObject(i);
                    if (r != null) store.put(rcKey(r), r);
                }
            }
            prefs.edit().putString("rch", rchToJson().toString()).apply();
        }
        {
            TreeMap<String, JSONObject> store = rch.get(st.cust);
            for (JSONObject r : store.values()) {
                Rc rc = new Rc();
                rc.rent = num(r.optString("rent"));
                rc.demand = num(r.optString("demand"));
                rc.pfc = num(r.optString("pfc"));
                rc.vat = num(r.optString("vat"));
                rc.debt = num(r.optString("debt"));
                rc.rebate = num(r.optString("rebate"));
                rc.energy = num(r.optString("energy"));
                rc.amount = num(r.optString("amount"));
                rc.units = num(r.optString("units"));
                rc.medium = r.optString("medium");
                rc.dateStr = r.optString("date");
                rc.time = parseRcDate(rc.dateStr);
                st.rcs.add(rc);
                if (rc.time > 0 && rc.time < st.firstRc) st.firstRc = rc.time;
            }
        }
        Collections.sort(st.rcs, new Comparator<Rc>() {
            @Override
            public int compare(Rc a, Rc b) {
                return a.time < b.time ? 1 : (a.time > b.time ? -1 : 0);
            }
        });

        st.dayKey = null;
        if (!Double.isNaN(st.bal) && st.asOfDate != null) {
            // energy credited by recharges made before the balance timestamp
            double credit = 0;
            for (Rc rc : st.rcs) {
                if (rc.time <= st.asOfDate.getTime()) credit += rc.energy;
            }
            double L = credit - st.bal;
            st.dayKey = kf.format(new Date(st.asOfDate.getTime() - 1));
            TreeMap<String, double[]> h = hist.get(st.cust);
            if (h == null) {
                h = new TreeMap<String, double[]>();
                hist.put(st.cust, h);
            }
            h.put(st.dayKey, new double[]{round2(L), st.bal});
            saveHist();
        }
        st.status = OK;
        updateCard(idx);
        renderDetail();
    }

    // ================================================================ tariff math

    static double unitsFor(double cost) {
        double units = 0, lo = 0, rem = cost;
        for (int i = 0; i < LIM.length; i++) {
            double span = LIM[i] - lo;
            double segCost = span * RATE[i];
            if (i == LIM.length - 1 || rem <= segCost) return units + rem / RATE[i];
            rem -= segCost;
            units += span;
            lo = LIM[i];
        }
        return units;
    }

    static int slabIndex(double units) {
        for (int i = 0; i < LIM.length; i++) {
            if (units < LIM[i]) return i;
        }
        return LIM.length - 1;
    }

    static List<double[]> plan(double u0, double budget) {
        List<double[]> out = new ArrayList<double[]>();
        double u = u0;
        for (int i = 0; i < LIM.length && budget > 0.005; i++) {
            if (u >= LIM[i]) continue;
            double span = LIM[i] - u;
            double segCost = span * RATE[i];
            if (i < LIM.length - 1 && budget >= segCost) {
                out.add(new double[]{span, RATE[i], segCost});
                budget -= segCost;
                u = LIM[i];
            } else {
                out.add(new double[]{budget / RATE[i], RATE[i], budget});
                budget = 0;
            }
        }
        return out;
    }

    // ================================================================ history

    private double baseL(MeterState st, String key) {
        TreeMap<String, double[]> h = hist.get(st.cust);
        if (h == null) return 0;
        try {
            Calendar c = Calendar.getInstance();
            c.setTime(kf.parse(key));
            c.set(Calendar.DAY_OF_MONTH, 1);
            String first = kf.format(c.getTime());
            String bk = h.lowerKey(first);
            if (bk != null) return h.get(bk)[0];
        } catch (Exception ignored) {
        }
        return 0;
    }

    private DayUse dayUse(MeterState st, String key, boolean allowGap) {
        TreeMap<String, double[]> h = hist.get(st.cust);
        if (h == null) return null;
        double[] cur = h.get(key);
        if (cur == null) return null;
        String pk = h.lowerKey(key);
        double prevL;
        int gap = 1;
        boolean partial = false;
        try {
            if (pk != null) {
                gap = (int) Math.max(1, Math.round((kf.parse(key).getTime() - kf.parse(pk).getTime()) / 86400000.0));
                if (gap > 1 && !allowGap) return null;
                prevL = h.get(pk)[0];
            } else {
                long dayStart = kf.parse(key).getTime();
                if (st.firstRc != Long.MAX_VALUE && st.firstRc >= dayStart) {
                    prevL = 0;
                    partial = true;
                } else {
                    return null;
                }
            }
        } catch (Exception e) {
            return null;
        }
        double tk = cur[0] - prevL;
        if (tk < -0.01) return null;
        tk = Math.max(0, tk);
        double mtdTk = Math.max(0, cur[0] - baseL(st, key));
        DayUse d = new DayUse();
        d.tk = tk;
        d.mtdTk = mtdTk;
        d.mtdUnits = unitsFor(mtdTk);
        d.units = Math.max(0, d.mtdUnits - unitsFor(Math.max(0, mtdTk - tk)));
        d.bal = cur[1];
        d.gap = gap;
        d.partial = partial;
        return d;
    }

    private void loadHist() {
        hist.clear();
        try {
            mergeHist(new JSONObject(prefs.getString("hist", "{}")), false);
        } catch (Exception ignored) {
        }
        try {
            mergeRch(new JSONObject(prefs.getString("rch", "{}")));
        } catch (Exception ignored) {
        }
    }

    private static String rcKey(JSONObject r) {
        return r.optString("date") + "|" + r.optString("amount") + "|" + r.optString("energy");
    }

    private JSONObject rchToJson() {
        JSONObject out = new JSONObject();
        try {
            for (String cust : rch.keySet()) {
                JSONObject c = new JSONObject();
                for (java.util.Map.Entry<String, JSONObject> e : rch.get(cust).entrySet()) c.put(e.getKey(), e.getValue());
                out.put(cust, c);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private synchronized void mergeRch(JSONObject src) {
        Iterator<String> ci = src.keys();
        while (ci.hasNext()) {
            String cust = ci.next();
            JSONObject items = src.optJSONObject(cust);
            if (items == null) continue;
            TreeMap<String, JSONObject> store = rch.get(cust);
            if (store == null) {
                store = new TreeMap<String, JSONObject>();
                rch.put(cust, store);
            }
            Iterator<String> ki = items.keys();
            while (ki.hasNext()) {
                String k = ki.next();
                JSONObject r = items.optJSONObject(k);
                if (r != null && !store.containsKey(k)) store.put(k, r);
            }
        }
    }

    private void saveHist() {
        prefs.edit().putString("hist", histToJson().toString()).putString("rch", rchToJson().toString()).apply();
    }

    private JSONObject histToJson() {
        JSONObject out = new JSONObject();
        try {
            for (String cust : hist.keySet()) {
                JSONObject c = new JSONObject();
                for (String day : hist.get(cust).keySet()) {
                    double[] v = hist.get(cust).get(day);
                    JSONObject e = new JSONObject();
                    e.put("L", v[0]);
                    e.put("b", v[1]);
                    c.put(day, e);
                }
                out.put(cust, c);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** Merge a history JSON into memory. Existing local days win unless overwrite is true. */
    private synchronized void mergeHist(JSONObject src, boolean overwrite) {
        Iterator<String> ci = src.keys();
        while (ci.hasNext()) {
            String cust = ci.next();
            JSONObject days = src.optJSONObject(cust);
            if (days == null) continue;
            TreeMap<String, double[]> h = hist.get(cust);
            if (h == null) {
                h = new TreeMap<String, double[]>();
                hist.put(cust, h);
            }
            Iterator<String> di = days.keys();
            while (di.hasNext()) {
                String day = di.next();
                JSONObject e = days.optJSONObject(day);
                if (e == null) continue;
                if (overwrite || !h.containsKey(day)) {
                    h.put(day, new double[]{e.optDouble("L", 0), e.optDouble("b", 0)});
                }
            }
        }
    }

    // ================================================================ GitHub sync

    private static String[] http(String method, String urlStr, String body, String token) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(urlStr).openConnection();
            c.setRequestMethod(method);
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setRequestProperty("User-Agent", "nesco-balance-app");
            if (token != null && token.length() > 0) {
                c.setRequestProperty("Authorization", "Bearer " + token);
                c.setRequestProperty("Accept", "application/vnd.github+json");
            }
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.getOutputStream().write(body.getBytes("UTF-8"));
                c.getOutputStream().close();
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String s = "";
            if (in != null) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                in.close();
                s = out.toString("UTF-8");
            }
            return new String[]{String.valueOf(code), s};
        } catch (Exception e) {
            return new String[]{"0", ""};
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static final String GH_RC_PATH = "nesco-data/recharges.json";

    /** Public read of the shared history and recharge list; any failure is ignored (phone keeps its own). */
    private void pullHistory() {
        for (int kind = 0; kind < 2; kind++) {
            String url = "https://raw.githubusercontent.com/" + GH_OWNER + "/" + GH_REPO + "/" + GH_BRANCH + "/"
                    + (kind == 0 ? GH_PATH : GH_RC_PATH) + "?t=" + System.currentTimeMillis();
            String[] r = http("GET", url, null, null);
            if ("200".equals(r[0])) {
                try {
                    JSONObject j = new JSONObject(r[1]);
                    if (kind == 0) mergeHist(j, false);
                    else mergeRch(j);
                    saveHist();
                } catch (Exception ignored) {
                }
            }
        }
    }

    /** Writes the merged history back to GitHub. Needs the token baked in at build time. */
    private void pushHistory() {
        pushJson(GH_PATH, 0);
        pushJson(GH_RC_PATH, 1);
    }

    private void pushJson(String path, int kind) {
        String token = BuildConfig.SYNC_TOKEN;
        if (token == null || token.length() == 0) return;
        String api = "https://api.github.com/repos/" + GH_OWNER + "/" + GH_REPO + "/contents/" + path;
        for (int attempt = 0; attempt < 2; attempt++) {
            String[] g = http("GET", api + "?ref=" + GH_BRANCH, null, token);
            String sha = null;
            if ("200".equals(g[0])) {
                try {
                    JSONObject j = new JSONObject(g[1]);
                    sha = j.optString("sha");
                    String content = new String(Base64.decode(j.optString("content").replace("\n", ""), Base64.DEFAULT), "UTF-8");
                    if (kind == 0) mergeHist(new JSONObject(content), false);
                    else mergeRch(new JSONObject(content));
                } catch (Exception ignored) {
                }
            } else if (!"404".equals(g[0])) {
                return;
            }
            String merged;
            synchronized (this) {
                merged = (kind == 0 ? histToJson() : rchToJson()).toString();
            }
            try {
                JSONObject put = new JSONObject();
                put.put("message", "NESCO history update");
                put.put("content", Base64.encodeToString(merged.getBytes("UTF-8"), Base64.NO_WRAP));
                put.put("branch", GH_BRANCH);
                if (sha != null && sha.length() > 0) put.put("sha", sha);
                String[] p = http("PUT", api, put.toString(), token);
                if (p[0].startsWith("2")) {
                    saveHist();
                    return;
                }
                if (!"409".equals(p[0]) && !"422".equals(p[0])) return;
            } catch (Exception e) {
                return;
            }
        }
    }

    // ================================================================ details page (slip style)

    private static final int[] COL_BG = {0xFFD2453D, 0xFFC8E6C9, 0xFFFFE0B2};
    private static final int[] COL_HD = {0xFFB3372F, 0xFFA5D6A7, 0xFFFFCC80};
    static final double DEMAND_PER_KW = 42;
    static final double METER_RENT = 40;

    private void detail() {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = text(16, BLUE, true);
        back.setText("‹ ফিরে যান");
        back.setPadding(dp(6), dp(6), dp(14), dp(6));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                open(0);
            }
        });
        head.addView(back);
        TextView title = text(18, NAVY, true);
        title.setText("বিস্তারিত তথ্য");
        head.addView(title);
        content.addView(head);

        M[] ms = new M[states.length];
        for (int i = 0; i < states.length; i++) ms[i] = calc(states[i]);

        // ---- section 1: last recharge
        String dk = null;
        boolean same = true;
        for (M m : ms) {
            if (m.rc == null || m.rc.time <= 0) continue;
            String k = kf.format(new Date(m.rc.time));
            if (dk == null) dk = k;
            else if (!dk.equals(k)) same = false;
        }
        sectionTitle("শেষ রিচার্জ" + (dk != null && same ? " · " + dayLabel(dk) : ""));
        LinearLayout c1 = slipCard();
        slipHead(c1);
        String[] l0 = {"টাকা মোট রিচার্জ", "টাকা " + states[0].name + "ে ঢুকেছে", "টাকা " + states[1].name + "ে ঢুকেছে"};
        rcRow(c1, ms, 0, l0, 24, true);
        rcRow(c1, ms, 1, lab3("বিদ্যুতের দাম (টাকা)"), 19, true);
        rcRow(c1, ms, 2, lab3("রিবেট, বাদ (টাকা)"), 19, true);
        rcRow(c1, ms, 3, lab3("পূর্বের বকেয়া পরিশোধ (টাকা)"), 19, true);

        String[] dl = new String[3];
        String[] rl = new String[3];
        double totKw = 0;
        for (int i = 0; i < 2; i++) {
            Rc rc = ms[i].rc;
            totKw += states[i].kw;
            String dm = "", rm = "";
            if (rc != null) {
                long dmon = rnd(rc.demand / (DEMAND_PER_KW * Math.max(1, states[i].kw)));
                long rmon = rnd(rc.rent / METER_RENT);
                if (dmon > 1) dm = ", " + wn(dmon) + " মাস";
                if (rmon > 1) rm = " (" + wn(rmon) + " মাস)";
            }
            dl[1 + i] = "ডিমান্ড চার্জ (লোড " + fm(states[i].kw) + " কিলোওয়াট" + dm + ")";
            rl[1 + i] = "মিটার ভাড়া" + rm;
        }
        dl[0] = "ডিমান্ড চার্জ (মোট লোড " + fm(totKw) + " কিলোওয়াট)";
        rl[0] = "মিটার ভাড়া";
        rcRow(c1, ms, 4, dl, 19, true);
        rcRow(c1, ms, 5, rl, 19, true);
        rcRow(c1, ms, 6, lab3("ভ্যাট (টাকা)"), 19, true);
        rcRow(c1, ms, 7, lab3("লোড খারাপ হলে জরিমানা (পিএফসি)"), 19, true);
        rcRow(c1, ms, 8, lab3("ইউনিট পাওয়া গেছে"), 15, false);

        // ---- section 2: after the recharge
        sectionTitle("রিচার্জের পর");
        LinearLayout c2 = slipCard();
        slipHead(c2);
        String[] u = new String[3], t = new String[3], b = new String[3];
        double su = 0, st2 = 0, sb = 0;
        boolean anyU = false, anyB = false;
        for (int i = 0; i < 2; i++) {
            M m = ms[i];
            if (m.ok && m.hasUsed) {
                u[1 + i] = fm(m.usedU);
                t[1 + i] = fm(m.usedTk);
                su += m.usedU;
                st2 += m.usedTk;
                anyU = true;
            } else {
                u[1 + i] = "—";
                t[1 + i] = "—";
            }
            if (m.ok) {
                b[1 + i] = fm(m.bal);
                sb += m.bal;
                anyB = true;
            } else {
                b[1 + i] = "—";
            }
        }
        u[0] = anyU ? fm(su) : "—";
        t[0] = anyU ? fm(st2) : "—";
        b[0] = anyB ? fm(sb) : "—";
        slipRow(c2, u, lab3("ইউনিট ব্যবহার হয়েছে"), 19, true);
        slipRow(c2, t, lab3("টাকা খরচ হয়েছে"), 19, true);
        slipRow(c2, b, lab3("টাকা ব্যালেন্স আছে"), 24, true);

        // ---- section 3: at this rate
        sectionTitle("এই রেটে");
        LinearLayout c3 = slipCard();
        slipHead(c3);
        String[] rt = new String[3], lf = new String[3], nx = new String[3], dy = new String[3];
        double sl = 0, sAvg = 0, sBalRaw = 0;
        boolean anyL = false, anyD = false;
        for (int i = 0; i < 2; i++) {
            M m = ms[i];
            if (!m.ok) {
                rt[1 + i] = lf[1 + i] = nx[1 + i] = dy[1 + i] = "—";
                continue;
            }
            rt[1 + i] = f2(m.rate);
            boolean last = m.slab >= LIM.length - 1;
            lf[1 + i] = last ? "—" : wn(rnd(m.left));
            nx[1 + i] = last ? "—" : f2(RATE[m.slab + 1]);
            if (!last) {
                sl += rnd(m.left);
                anyL = true;
            }
            if (m.daysHas) {
                dy[1 + i] = wn(m.days);
                sAvg += m.avg;
                sBalRaw += m.bal;
                anyD = true;
            } else {
                dy[1 + i] = "—";
            }
        }
        lf[0] = anyL ? wn((long) sl) : "—";
        dy[0] = anyD && sAvg > 0.5 ? wn(rnd(sBalRaw / sAvg)) : "—";
        slipRow(c3, rt, lab3("এখনকার রেট (প্রতি ইউনিট)"), 19, true);
        slipRow(c3, lf, lab3("ইউনিট এই রেটে বাকি"), 19, true);
        slipRow(c3, nx, lab3("এরপর রেট (প্রতি ইউনিট)"), 19, true);
        slipRow(c3, dy, lab3("দিন চলবে প্রায়"), 19, true);

        monthlySection();
        credit();
    }

    /** Month-by-month totals from the saved day history: newest month first, nothing is ever dropped. */
    private void monthlySection() {
        java.util.TreeSet<String> months = new java.util.TreeSet<String>();
        String firstKey = null;
        for (MeterState st : states) {
            TreeMap<String, double[]> h = hist.get(st.cust);
            if (h == null || h.isEmpty()) continue;
            for (String k : h.keySet()) if (k.length() >= 10) months.add(k.substring(0, 7));
            if (firstKey == null || h.firstKey().compareTo(firstKey) < 0) firstKey = h.firstKey();
        }
        if (months.isEmpty()) return;
        sectionTitle("মাসওয়ারি হিসাব");
        for (String ym : months.descendingSet()) {
            int y, mo;
            try {
                y = Integer.parseInt(ym.substring(0, 4));
                mo = Integer.parseInt(ym.substring(5, 7));
            } catch (Exception e) {
                continue;
            }
            String title = BN_MONTHS[Math.max(0, Math.min(11, mo - 1))] + " " + bn(String.valueOf(y));
            if (firstKey != null && firstKey.startsWith(ym) && !firstKey.endsWith("-01")) {
                title += " · " + bn(String.valueOf(Integer.parseInt(firstKey.substring(8, 10)))) + " তারিখ থেকে";
            }
            TextView t = text(15, GRAY, true);
            t.setText(title);
            t.setPadding(dp(4), dp(10), 0, dp(4));
            content.addView(t);
            LinearLayout c = slipCard();
            slipHead(c);
            String[] tk = new String[3], un = new String[3], bl = new String[3];
            double sTk = 0, sU = 0, sB = 0;
            boolean any = false;
            for (int i = 0; i < 2; i++) {
                TreeMap<String, double[]> h = hist.get(states[i].cust);
                String last = h == null ? null : h.floorKey(ym + "-31");
                if (last == null || !last.startsWith(ym)) {
                    tk[1 + i] = un[1 + i] = bl[1 + i] = "—";
                    continue;
                }
                String bk = h.lowerKey(ym + "-01");
                double base = bk == null ? 0 : h.get(bk)[0];
                double spend = Math.max(0, h.get(last)[0] - base);
                double units = unitsFor(spend);
                tk[1 + i] = fm(spend);
                un[1 + i] = fm(units);
                bl[1 + i] = fm(h.get(last)[1]);
                sTk += spend;
                sU += units;
                sB += h.get(last)[1];
                any = true;
            }
            tk[0] = any ? fm(sTk) : "—";
            un[0] = any ? fm(sU) : "—";
            bl[0] = any ? fm(sB) : "—";
            slipRow(c, tk, lab3("টাকা খরচ"), 19, true);
            slipRow(c, un, lab3("ইউনিট ব্যবহার"), 17, true);
            slipRow(c, bl, lab3("মাস শেষে ব্যালেন্স"), 17, true);
            dailyTable(c, ym, y, mo);
        }
        rechargeSection();
    }

    /** Separate card under the month totals: one row per day that has data, newest first. New days add a row by themselves. */
    private void dailyTable(LinearLayout unused, String ym, int y, int mo) {
        java.util.TreeSet<String> days = new java.util.TreeSet<String>();
        for (int i = 0; i < 2; i++) {
            TreeMap<String, double[]> h = hist.get(states[i].cust);
            if (h == null) continue;
            for (String k : h.keySet()) if (k.startsWith(ym)) days.add(k);
        }
        if (days.isEmpty()) return;
        TextView t = text(13, GRAY, true);
        t.setText("দিনওয়ারি খরচ (টাকা)");
        t.setPadding(dp(4), dp(14), 0, dp(4));
        content.addView(t);
        LinearLayout card = slipCard();
        dayRow(card, new String[]{"তারিখ", "দুই মিটার", "আব্বু", "সায়াদ"}, true, 0);
        int n = 0;
        for (String key : days.descendingSet()) {
            String prev = null;
            try {
                Calendar c2 = Calendar.getInstance();
                c2.setTime(kf.parse(key));
                c2.add(Calendar.DAY_OF_MONTH, -1);
                prev = kf.format(c2.getTime());
            } catch (Exception ignored) {
            }
            String[] cells = new String[4];
            cells[0] = wn(Integer.parseInt(key.substring(8, 10)));
            double sum = 0;
            boolean any = false;
            for (int i = 0; i < 2; i++) {
                TreeMap<String, double[]> h = hist.get(states[i].cust);
                double[] cur = h == null ? null : h.get(key);
                double[] pv = (h == null || prev == null) ? null : h.get(prev);
                if (cur != null && pv != null) {
                    double v = Math.max(0, cur[0] - pv[0]);
                    cells[2 + i] = fm(v);
                    sum += v;
                    any = true;
                } else {
                    cells[2 + i] = "—";
                }
            }
            cells[1] = any ? fm(sum) : "—";
            dayRow(card, cells, false, n++ % 2 == 0 ? 1 : 2);
        }
    }

    /** mode 0 = header, 1 and 2 = alternating plain rows. */
    private void dayRow(LinearLayout card, String[] cells, boolean header, int mode) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 4; i++) {
            int fg = header ? GRAY : (i == 1 ? 0xFFB3372F : DARK);
            TextView v = text(header ? 12 : 14, fg, header || i == 1);
            v.setText(cells[i]);
            v.setGravity(Gravity.CENTER);
            v.setPadding(dp(2), dp(header ? 8 : 7), dp(2), dp(header ? 8 : 7));
            v.setBackgroundColor(header ? 0xFFEDEFF2 : (mode == 1 ? Color.WHITE : 0xFFF7F8FA));
            r.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, i == 0 ? 0.7f : 1f));
        }
        card.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** Every recharge ever seen, per consumer number, keyed by date|amount|energy. Never shrinks. */
    private final HashMap<String, TreeMap<String, JSONObject>> rch = new HashMap<String, TreeMap<String, JSONObject>>();

    private int loadingIdx = -1;
    private boolean submitted = false;
    private boolean busy = false;
    private long lastLoad = 0;

    // in-app update state
    private int upState = U_NONE;
    private int upPct = 0;
    private String upUrl = null;
    private File apkFile = null;
    private boolean awaitingPerm = false;
    private TextView upPctTv;
    private View upFill, upRest;

    private final Runnable timeout = new Runnable() {
        @Override
        public void run() {
            if (loadingIdx >= 0) {
                markError(loadingIdx, "সময় শেষ, NESCO সাইট সাড়া দেয়নি");
                nextInQueue();
            }
        }
    };

    // ================================================================ lifecycle / UI

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("nesco", MODE_PRIVATE);
        loadHist();

        states = new MeterState[METERS.length];
        for (int i = 0; i < METERS.length; i++) {
            states[i] = new MeterState();
            states[i].name = METERS[i][0];
            states[i].cust = METERS[i][1];
            states[i].kw = num(METERS[i][2]);
            states[i].idx = i;
        }

        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        web.setAlpha(0f);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                onPage(view);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame() && loadingIdx >= 0) {
                    markError(loadingIdx, "সাইট খুলছে না (" + error.getDescription() + ")");
                    nextInQueue();
                }
            }
        });

        FrameLayout frame = new FrameLayout(this);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFFF4F6F8);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(10), dp(14), dp(10), dp(28));
        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        frame.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        frame.addView(web, new FrameLayout.LayoutParams(1, 1));
        setContentView(frame);

        FetchJob.Net.bindDirect(this);
        FetchJob.schedule(this, false);
        restoreCached();
        render();
        loadAll();
    }

    /** Shows the last saved data at once (and picks up anything the midnight job saved). */
    private void restoreCached() {
        for (MeterState st : states) {
            String pend = prefs.getString("pend_" + st.cust, null);
            if (pend != null) {
                try {
                    JSONArray a = new JSONArray(pend);
                    for (int i = 0; i < a.length(); i++) onMeterResult(st.idx, a.getJSONObject(i));
                } catch (Exception ignored) {
                }
                prefs.edit().remove("pend_" + st.cust).apply();
            }
            String raw = prefs.getString("raw_" + st.cust, null);
            if (raw != null) {
                try {
                    onMeterResult(st.idx, new JSONObject(raw));
                } catch (Exception ignored) {
                }
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (awaitingPerm) {
            if (Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls()) {
                installApk();
            } else {
                awaitingPerm = false;
                upState = U_AVAIL;
                render();
            }
            return;
        }
        if (!busy && lastLoad > 0 && System.currentTimeMillis() - lastLoad > 10 * 60 * 1000L) {
            loadAll();
        }
    }

    @Override
    public void onBackPressed() {
        if (screen != 0) {
            open(0);
        } else {
            super.onBackPressed();
        }
    }

    private void open(int s) {
        screen = s;
        render();
        scroll.scrollTo(0, 0);
    }

    private void updateCard(int i) {
        render();
    }

    private void renderDetail() {
        render();
    }

    private void render() {
        if (content == null) return;
        target = content;
        upPctTv = null;
        upFill = null;
        upRest = null;
        content.removeAllViews();
        try {
            if (screen == 0) home();
            else detail();
        } catch (Throwable t) {
            content.removeAllViews();
            TextView e = text(14, RED, true);
            StackTraceElement[] st = t.getStackTrace();
            e.setText("পর্দা আঁকতে ভুল হয়েছে। এটা ডেভেলপারকে দেখান:\n" + t + (st.length > 0 ? "\n" + st[0] : "") + (st.length > 1 ? "\n" + st[1] : ""));
            content.addView(e);
        }
    }

    static int colorFor(double bal) {
        return bal < RED_BELOW ? RED : (bal < YELLOW_BELOW ? YELLOW : GREEN);
    }

    // ---------------------------------------------------------------- derived numbers

    private double mtdTk(MeterState st) {
        if (st.dayKey == null) return 0;
        TreeMap<String, double[]> h = hist.get(st.cust);
        if (h == null || h.get(st.dayKey) == null) return 0;
        return Math.max(0, h.get(st.dayKey)[0] - baseL(st, st.dayKey));
    }

    private boolean isCurrentMonth(MeterState st) {
        if (st.dayKey == null) return false;
        try {
            Calendar c = Calendar.getInstance();
            c.setTime(kf.parse(st.dayKey));
            Calendar now = Calendar.getInstance();
            return now.get(Calendar.YEAR) == c.get(Calendar.YEAR) && now.get(Calendar.MONTH) == c.get(Calendar.MONTH);
        } catch (Exception e) {
            return false;
        }
    }

    /** Average daily spend over up to the last 7 recorded days (0 when unknown). */
    private double avgDaily(MeterState st) {
        TreeMap<String, double[]> h = hist.get(st.cust);
        if (h == null || st.dayKey == null) return 0;
        double[] cur = h.get(st.dayKey);
        if (cur == null) return 0;
        String k = st.dayKey;
        int steps = 0;
        while (steps < 7) {
            String p = h.lowerKey(k);
            if (p == null) break;
            k = p;
            steps++;
        }
        try {
            if (steps > 0) {
                long days = Math.round((kf.parse(st.dayKey).getTime() - kf.parse(k).getTime()) / 86400000.0);
                if (days < 1) return 0;
                return Math.max(0, (cur[0] - h.get(k)[0]) / days);
            }
        } catch (Exception e) {
            return 0;
        }
        DayUse d = dayUse(st, st.dayKey, true);
        return d == null ? 0 : d.tk / Math.max(1, d.gap);
    }

    /** Spend and units since the given recharge, using the day-level history. */
    private double[] usedSince(MeterState st, Rc rc) {
        TreeMap<String, double[]> h = hist.get(st.cust);
        if (st.dayKey == null || h == null || h.get(st.dayKey) == null) return null;
        if (st.asOfDate != null && rc.time > st.asOfDate.getTime()) return new double[]{0, 0};
        String bk = h.lowerKey(kf.format(new Date(rc.time)));
        double base = bk == null ? 0 : h.get(bk)[0];
        double used = Math.max(0, h.get(st.dayKey)[0] - base);
        double mt = mtdTk(st);
        double units = Math.max(0, unitsFor(mt) - unitsFor(Math.max(0, mt - used)));
        return new double[]{used, units};
    }

    private M calc(MeterState st) {
        M m = new M();
        if (st.status != OK || Double.isNaN(st.bal)) return m;
        m.ok = true;
        m.bal = st.bal;
        m.rc = st.rcs.isEmpty() ? null : st.rcs.get(0);
        double u0 = 0;
        if (st.dayKey != null) {
            DayUse d = dayUse(st, st.dayKey, true);
            if (d != null && d.gap <= 1) {
                m.yHas = true;
                m.yTk = d.tk;
                m.yU = d.units;
            }
            m.mHas = true;
            m.mTk = mtdTk(st);
            m.mU = unitsFor(m.mTk);
            if (isCurrentMonth(st)) u0 = m.mU;
        }
        m.slab = slabIndex(u0);
        m.rate = RATE[m.slab];
        m.left = m.slab < LIM.length - 1 ? LIM[m.slab] - u0 : 0;
        double tu = 0;
        for (double[] seg : plan(u0, st.bal)) tu += seg[0];
        m.units = tu;
        m.avg = avgDaily(st);
        if (m.avg > 0.5) {
            m.daysHas = true;
            m.days = rnd(st.bal / m.avg);
        }
        if (m.rc != null) {
            double[] u = usedSince(st, m.rc);
            if (u != null) {
                m.hasUsed = true;
                m.usedTk = u[0];
                m.usedU = u[1];
            }
        }
        return m;
    }

    /** Whole taka: under 50 paisa rounds down, 50 paisa or more rounds up. */
    static long rnd(double v) {
        return (long) Math.floor(v + 0.5);
    }

    static String wn(long v) {
        return bn(String.valueOf(v));
    }

    static String f1(double v) {
        return bn(String.format(Locale.US, "%.1f", v));
    }

    /** Money as in a slip: no ".00" unless there is real paisa. */
    static String fm(double v) {
        if (Math.abs(v - Math.rint(v)) < 0.005) return bn(String.valueOf((long) Math.rint(v)));
        return bn(String.format(Locale.US, "%.2f", v));
    }

    // ---------------------------------------------------------------- home

    private void home() {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(19, NAVY, true);
        title.setText("বিদ্যুৎ ব্যালেন্স");
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        refreshBtn = text(13, Color.WHITE, true);
        refreshBtn.setText("রিফ্রেশ");
        refreshBtn.setPadding(dp(14), dp(7), dp(14), dp(7));
        refreshBtn.setBackground(rounded(BLUE, 18));
        refreshBtn.setAlpha(busy ? 0.5f : 1f);
        refreshBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!busy) loadAll();
            }
        });
        if (upState == U_AVAIL || upState == U_FAIL) {
            TextView ub = text(16, Color.WHITE, true);
            ub.setText(upState == U_FAIL ? "!" : "↓");
            ub.setGravity(Gravity.CENTER);
            ub.setBackground(rounded(0xFFD85A30, 18));
            ub.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startDownload();
                }
            });
            LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(dp(36), dp(36));
            ul.rightMargin = dp(8);
            head.addView(ub, ul);
        }
        head.addView(refreshBtn);
        content.addView(head);

        if (!busy) {
            for (MeterState st : states) {
                if (st.err.length() > 0) {
                    TextView er = text(12.5f, RED, true);
                    er.setText(st.name + ": নতুন ডেটা আনা যায়নি। " + st.err + (Double.isNaN(st.bal) ? "" : " (আগের ডেটা দেখাচ্ছে)"));
                    er.setPadding(dp(4), dp(8), dp(4), 0);
                    content.addView(er);
                }
            }
        }

        M[] ms = new M[states.length];
        for (int i = 0; i < states.length; i++) ms[i] = calc(states[i]);
        boolean any = false;
        for (M m : ms) if (m.ok) any = true;

        // 1. balance
        long sBal = 0;
        double sBalRaw = 0, sUnits = 0, sAvg = 0;
        boolean anyAvg = false;
        for (M m : ms) {
            if (!m.ok) continue;
            sBal += rnd(m.bal);
            sBalRaw += m.bal;
            sUnits += m.units;
            if (m.daysHas) {
                sAvg += m.avg;
                anyAvg = true;
            }
        }
        LinearLayout g1 = block(0xFFD7E8F8);
        bigTop(g1, "টাকা আছে", true, any ? taka(wn(sBal), 42, 21, colorFor(sBalRaw)) : dash(42),
                anyAvg && sAvg > 0.5 ? "প্রায় " + wn(rnd(sBalRaw / sAvg)) + " দিন চলবে" : null,
                any ? wn(rnd(sUnits)) + " ইউনিট" : null);
        LinearLayout r1 = cols(g1);
        for (int i = 0; i < states.length; i++) {
            M m = ms[i];
            colHead(r1, i, states[i], m.ok ? taka(wn(rnd(m.bal)), 32, 18, colorFor(m.bal)) : dash(32),
                    m.ok && m.daysHas ? "প্রায় " + wn(m.days) + " দিন" : null,
                    m.ok ? wn(rnd(m.units)) + " ইউনিট" : null);
        }

        // 2. yesterday
        long sY = 0;
        double sYU = 0;
        boolean anyY = false;
        for (M m : ms) {
            if (m.ok && m.yHas) {
                sY += rnd(m.yTk);
                sYU += m.yU;
                anyY = true;
            }
        }
        LinearLayout g2 = block(0xFFFBE8CB);
        bigTop(g2, "কালকের খরচ", true, anyY ? taka(wn(sY), 42, 21, DARK) : dash(42), null, anyY ? f1(sYU) + " ইউনিট" : null);
        LinearLayout r2 = cols(g2);
        for (int i = 0; i < states.length; i++) {
            M m = ms[i];
            boolean has = m.ok && m.yHas;
            colHead(r2, i, states[i], has ? taka(wn(rnd(m.yTk)), 32, 18, DARK) : dash(32), null, has ? f1(m.yU) + " ইউনিট" : null);
        }

        // 3. month
        long sM = 0;
        double sMU = 0;
        boolean anyM = false;
        for (M m : ms) {
            if (m.ok && m.mHas) {
                sM += rnd(m.mTk);
                sMU += m.mU;
                anyM = true;
            }
        }
        LinearLayout g3 = block(0xFFE0DEF7);
        bigTop(g3, "এই মাসের খরচ", true, anyM ? taka(wn(sM), 42, 21, DARK) : dash(42), null, anyM ? f1(sMU) + " ইউনিট" : null);
        LinearLayout r3 = cols(g3);
        for (int i = 0; i < states.length; i++) {
            M m = ms[i];
            boolean has = m.ok && m.mHas;
            colHead(r3, i, states[i], has ? taka(wn(rnd(m.mTk)), 32, 18, DARK) : dash(32), null, has ? f1(m.mU) + " ইউনিট" : null);
        }

        // 4. last recharge
        LinearLayout g4 = block(0xFFCCDCEB);
        bigTop(g4, "শেষ রিচার্জ", false, null, null, null);
        LinearLayout r4 = cols(g4);
        for (int i = 0; i < states.length; i++) {
            Rc rc = ms[i].rc;
            colHead(r4, i, states[i], rc != null ? taka(fm(rc.amount), 32, 18, DARK) : dash(32), null,
                    rc != null && rc.time > 0 ? dayLabel(kf.format(new Date(rc.time))) : null);
        }

        // 5. rate
        LinearLayout g5 = block(0xFFCDEAE1);
        double topRate = 0;
        boolean anyRate = false;
        for (M m : ms) {
            if (m.ok) {
                anyRate = true;
                topRate = Math.max(topRate, m.rate);
            }
        }
        bigTop(g5, "এখন রেট চলছে", false, anyRate ? taka(f2(topRate), 42, 21, DARK) : dash(42), "প্রতি ইউনিট", null);
        LinearLayout r5 = cols(g5);
        for (int i = 0; i < states.length; i++) {
            M m = ms[i];
            colHead(r5, i, states[i], m.ok ? taka(f2(m.rate), 32, 18, DARK) : dash(32), null,
                    m.ok ? (m.slab < LIM.length - 1 ? "আরও " + wn(rnd(m.left)) + " ইউনিট বাকি" : "সবচেয়ে বেশি রেট") : null);
        }
        slabList(g5, ms);

        // 6. daily
        dailyBlock();

        // details button
        LinearLayout btn = new LinearLayout(this);
        btn.setOrientation(LinearLayout.HORIZONTAL);
        btn.setGravity(Gravity.CENTER_VERTICAL);
        btn.setPadding(dp(16), dp(15), dp(16), dp(15));
        btn.setBackground(rounded(Color.WHITE, 14));
        TextView bt = text(16, BLUE, true);
        bt.setText("বিস্তারিত তথ্য দেখুন");
        btn.addView(bt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView ba = text(20, BLUE, true);
        ba.setText("›");
        btn.addView(ba);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                open(1);
            }
        });
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bl.topMargin = dp(14);
        content.addView(btn, bl);

        updateRow();
        credit();
    }

    private void credit() {
        TextView c = text(10.5f, 0xFF90A4AE, false);
        c.setText(creditText());
        c.setGravity(Gravity.CENTER);
        c.setPadding(0, dp(16), 0, 0);
        content.addView(c);
    }

    private LinearLayout block(int bg) {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(rounded(bg, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        content.addView(g, lp);
        return g;
    }

    /** Number with a smaller unit word after a clear gap. */
    private CharSequence taka(String num, int numSp, int unitSp, int color) {
        SpannableStringBuilder b = new SpannableStringBuilder(num);
        b.setSpan(new AbsoluteSizeSpan(numSp, true), 0, b.length(), 0);
        b.setSpan(new ForegroundColorSpan(color), 0, b.length(), 0);
        int s = b.length();
        b.append("   টাকা");
        b.setSpan(new AbsoluteSizeSpan(unitSp, true), s, b.length(), 0);
        b.setSpan(new ForegroundColorSpan(GRAY), s, b.length(), 0);
        b.setSpan(new StyleSpan(Typeface.NORMAL), s, b.length(), 0);
        return b;
    }

    private CharSequence dash(int sp) {
        SpannableStringBuilder b = new SpannableStringBuilder("—");
        b.setSpan(new AbsoluteSizeSpan(sp, true), 0, b.length(), 0);
        b.setSpan(new ForegroundColorSpan(GRAY), 0, b.length(), 0);
        return b;
    }

    private void bigTop(LinearLayout g, String title, boolean both, CharSequence val, String l1, String l2) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(10), dp(12), dp(10), dp(10));
        TextView t = text(16, DARK, true);
        SpannableStringBuilder sb = new SpannableStringBuilder(title);
        if (both) {
            int s = sb.length();
            sb.append(" (২ মিটার মিলে)");
            sb.setSpan(new AbsoluteSizeSpan(12, true), s, sb.length(), 0);
            sb.setSpan(new ForegroundColorSpan(GRAY), s, sb.length(), 0);
            sb.setSpan(new StyleSpan(Typeface.NORMAL), s, sb.length(), 0);
        }
        t.setText(sb);
        t.setGravity(Gravity.CENTER);
        box.addView(t);
        if (val != null) {
            TextView v = text(42, DARK, true);
            v.setText(val);
            v.setGravity(Gravity.CENTER);
            box.addView(v);
        }
        if (l1 != null) {
            TextView a = text(17, DARK, true);
            a.setText(l1);
            a.setGravity(Gravity.CENTER);
            box.addView(a);
        }
        if (l2 != null) {
            TextView b = text(13, GRAY, false);
            b.setText(l2);
            b.setGravity(Gravity.CENTER);
            box.addView(b);
        }
        g.addView(box);
    }

    private LinearLayout cols(LinearLayout g) {
        View line = new View(this);
        line.setBackgroundColor(0x59808080);
        g.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        g.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    private void colHead(LinearLayout row, int i, MeterState st, CharSequence val, String l1, String l2) {
        if (i > 0) {
            View line = new View(this);
            line.setBackgroundColor(0x59808080);
            row.addView(line, new LinearLayout.LayoutParams(1, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(6), dp(10), dp(6), dp(12));
        TextView n = text(15, DARK, true);
        n.setText(st.name);
        n.setGravity(Gravity.CENTER);
        c.addView(n);
        TextView cn = text(12, GRAY, false);
        cn.setText(st.cust);
        cn.setGravity(Gravity.CENTER);
        c.addView(cn);
        if (val != null) {
            TextView v = text(32, DARK, true);
            v.setText(val);
            v.setGravity(Gravity.CENTER);
            c.addView(v);
        }
        if (l1 != null) {
            TextView a = text(15, DARK, true);
            a.setText(l1);
            a.setGravity(Gravity.CENTER);
            c.addView(a);
        }
        if (l2 != null) {
            TextView b = text(12, GRAY, false);
            b.setText(l2);
            b.setGravity(Gravity.CENTER);
            c.addView(b);
        }
        row.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    private void slabList(LinearLayout g, M[] ms) {
        View line = new View(this);
        line.setBackgroundColor(0x59808080);
        g.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(8), dp(12), dp(10));
        TextView h = text(14, DARK, true);
        h.setText("সব স্ল্যাবের রেট");
        h.setGravity(Gravity.CENTER);
        h.setPadding(0, 0, 0, dp(4));
        box.addView(h);
        for (int i = 0; i < LIM.length; i++) {
            boolean on = false;
            for (M m : ms) if (m.ok && m.slab == i) on = true;
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setPadding(dp(8), dp(4), dp(8), dp(4));
            if (on) r.setBackground(rounded(0x4D1D9E75, 8));
            TextView a = text(15, on ? DARK : GRAY, on);
            a.setText(SLAB_TXT[i]);
            r.addView(a, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView b = text(15, DARK, true);
            b.setText(f2(RATE[i]) + " টাকা");
            r.addView(b);
            box.addView(r);
        }
        g.addView(box);
    }

    private TextView cell(CharSequence t, float sp, int color, boolean bold) {
        TextView v = text(sp, color, bold);
        v.setText(t);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(2), dp(7), dp(2), dp(7));
        return v;
    }

    private void dailyBlock() {
        LinearLayout g = block(0xFFF6DDE5);
        bigTop(g, "দিনের খরচ", false, null, null, null);
        float[] w = {0.7f, 1.1f, 1f, 1f};
        String[] hd = {"দিন", "দুই মিটার মিলে", "আব্বু", "সায়াদ"};
        LinearLayout hr = dRow(g);
        for (int i = 0; i < 4; i++) {
            hr.addView(cell(hd[i], 12, GRAY, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w[i]));
        }

        Calendar now = Calendar.getInstance();
        LinearLayout tr = dRow(g);
        tr.addView(dayCell(now), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, w[0]));
        for (int i = 1; i < 4; i++) {
            TextView t = cell("রাতে যোগ হবে", 12, GRAY, false);
            t.setGravity(Gravity.CENTER);
            tr.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, w[i]));
        }

        Calendar c = Calendar.getInstance();
        int shown = 0;
        for (int back = 1; back <= 14 && shown < 3; back++) {
            c.setTime(now.getTime());
            c.add(Calendar.DAY_OF_MONTH, -back);
            String key = kf.format(c.getTime());
            DayUse[] du = new DayUse[states.length];
            boolean any = false;
            for (int i = 0; i < states.length; i++) {
                du[i] = dayUse(states[i], key, false);
                if (du[i] != null) any = true;
            }
            if (!any) continue;
            shown++;
            LinearLayout r = dRow(g);
            r.addView(dayCell(c), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, w[0]));
            boolean all = true;
            long sT = 0;
            double sU = 0;
            for (DayUse d : du) {
                if (d == null) {
                    all = false;
                } else {
                    sT += rnd(d.tk);
                    sU += d.units;
                }
            }
            r.addView(moneyCell(all ? wn(sT) : null, all ? f1(sU) : null),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, w[1]));
            for (int i = 0; i < du.length; i++) {
                r.addView(moneyCell(du[i] == null ? null : wn(rnd(du[i].tk)), du[i] == null ? null : f1(du[i].units)),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, w[2 + i]));
            }
        }
    }

    private LinearLayout dRow(LinearLayout g) {
        View line = new View(this);
        line.setBackgroundColor(0x40808080);
        g.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        g.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    private View dayCell(Calendar c) {
        Calendar now = Calendar.getInstance();
        boolean today = now.get(Calendar.YEAR) == c.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR);
        String mon = BN_MONTHS[c.get(Calendar.MONTH)];
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        TextView a = text(18, DARK, true);
        a.setText(today ? "আজ" : bn(String.valueOf(c.get(Calendar.DAY_OF_MONTH))));
        a.setGravity(Gravity.CENTER);
        v.addView(a);
        TextView b = text(10, GRAY, false);
        b.setText(today ? bn(String.valueOf(c.get(Calendar.DAY_OF_MONTH))) + " " + mon : mon);
        b.setGravity(Gravity.CENTER);
        v.addView(b);
        return v;
    }

    private View moneyCell(String tk, String units) {
        TextView v = text(19, DARK, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(2), dp(6), dp(2), dp(6));
        if (tk == null) {
            v.setText("—");
            v.setTextColor(GRAY);
            return v;
        }
        SpannableStringBuilder b = new SpannableStringBuilder(tk);
        int s = b.length();
        b.append("  টাকা");
        b.setSpan(new AbsoluteSizeSpan(13, true), s, b.length(), 0);
        b.setSpan(new ForegroundColorSpan(GRAY), s, b.length(), 0);
        b.setSpan(new StyleSpan(Typeface.NORMAL), s, b.length(), 0);
        int s2 = b.length();
        b.append("\n" + units + " ইউনিট");
        b.setSpan(new AbsoluteSizeSpan(11, true), s2, b.length(), 0);
        b.setSpan(new ForegroundColorSpan(GRAY), s2, b.length(), 0);
        b.setSpan(new StyleSpan(Typeface.NORMAL), s2, b.length(), 0);
        v.setText(b);
        return v;
    }

    // ---------------------------------------------------------------- update row (bottom of home)

    private void updateRow() {
        if (upState == U_NONE || upState == U_AVAIL || upState == U_ASK) return;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(14), dp(11), dp(14), dp(11));
        row.setBackground(rounded(0xFFFBE0D6, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        content.addView(row, lp);

        if (upState == U_AVAIL || upState == U_FAIL) {
            TextView a = text(16, DARK, true);
            a.setText(upState == U_FAIL ? "আপডেট নামানো যায়নি" : "নতুন আপডেট আছে");
            row.addView(a);
            TextView b = text(13, GRAY, false);
            b.setText(upState == U_FAIL ? "আবার চেষ্টা করুন" : "আপডেট করুন");
            row.addView(b);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    upState = U_ASK;
                    render();
                }
            });
        } else if (upState == U_ASK) {
            TextView a = text(16, DARK, true);
            a.setText("নামিয়ে এখনই ইনস্টল করবেন?");
            row.addView(a);
            LinearLayout bs = new LinearLayout(this);
            bs.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bl.topMargin = dp(8);
            row.addView(bs, bl);
            TextView later = text(15, DARK, true);
            later.setText("পরে");
            later.setGravity(Gravity.CENTER);
            later.setPadding(0, dp(10), 0, dp(10));
            later.setBackground(rounded(Color.WHITE, 10));
            later.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    upState = U_AVAIL;
                    render();
                }
            });
            LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            l1.rightMargin = dp(6);
            bs.addView(later, l1);
            TextView go = text(15, Color.WHITE, true);
            go.setText("আপডেট করুন");
            go.setGravity(Gravity.CENTER);
            go.setPadding(0, dp(10), 0, dp(10));
            go.setBackground(rounded(0xFFD85A30, 10));
            go.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startDownload();
                }
            });
            LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f);
            l2.leftMargin = dp(6);
            bs.addView(go, l2);
        } else {
            upPctTv = text(16, DARK, true);
            upPctTv.setText("আপডেট নামছে " + wn(upPct) + "%");
            row.addView(upPctTv);
            LinearLayout bar = new LinearLayout(this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setBackground(rounded(0x33000000, 4));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8));
            bl.topMargin = dp(8);
            bl.bottomMargin = dp(6);
            row.addView(bar, bl);
            upFill = new View(this);
            upFill.setBackground(rounded(0xFFD85A30, 4));
            upRest = new View(this);
            bar.addView(upFill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, upPct)));
            bar.addView(upRest, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, Math.max(0, 100 - upPct)));
            TextView b = text(13, GRAY, false);
            b.setText("নামা শেষে ইনস্টল শুরু হবে");
            row.addView(b);
        }
    }

    private void showProgress(int p) {
        upPct = p;
        if (upPctTv != null) upPctTv.setText("আপডেট নামছে " + wn(p) + "%");
        if (upFill != null && upRest != null) {
            ((LinearLayout.LayoutParams) upFill.getLayoutParams()).weight = Math.max(1, p);
            ((LinearLayout.LayoutParams) upRest.getLayoutParams()).weight = Math.max(0, 100 - p);
            upFill.requestLayout();
        }
    }

    /** Looks at the GitHub releases for a newer nesco-build-N than this app's version code. */
    private void checkUpdate() {
        if (upState == U_DOWN || upState == U_ASK) return;
        String[] r = http("GET", "https://api.github.com/repos/" + GH_OWNER + "/" + GH_REPO + "/releases?per_page=50", null, null);
        if (!"200".equals(r[0])) return;
        try {
            JSONArray a = new JSONArray(r[1]);
            int best = 0;
            String bestUrl = null;
            for (int i = 0; i < a.length(); i++) {
                JSONObject rel = a.getJSONObject(i);
                String tag = rel.optString("tag_name");
                if (!tag.startsWith("nesco-build-") || rel.optBoolean("draft")) continue;
                int n;
                try {
                    n = Integer.parseInt(tag.substring(12));
                } catch (NumberFormatException e) {
                    continue;
                }
                JSONArray assets = rel.optJSONArray("assets");
                if (assets == null) continue;
                for (int j = 0; j < assets.length(); j++) {
                    JSONObject as = assets.getJSONObject(j);
                    if ("nesco-balance.apk".equals(as.optString("name")) && n > best) {
                        best = n;
                        bestUrl = as.optString("browser_download_url");
                    }
                }
            }
            if (bestUrl != null && best > BuildConfig.VERSION_CODE) {
                upUrl = bestUrl;
                if (upState == U_NONE || upState == U_FAIL) upState = U_AVAIL;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (screen == 0 && upState != U_DOWN) render();
                    }
                });
            }
        } catch (Exception ignored) {
        }
    }

    private void startDownload() {
        if (upUrl == null) return;
        upState = U_DOWN;
        upPct = 0;
        render();
        new Thread(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection c = null;
                try {
                    File dir = new File(getCacheDir(), "upd");
                    dir.mkdirs();
                    File f = new File(dir, "update.apk");
                    c = (HttpURLConnection) new URL(upUrl).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(30000);
                    c.setInstanceFollowRedirects(true);
                    c.setRequestProperty("User-Agent", "nesco-balance-app");
                    if (c.getResponseCode() != 200) throw new IOException("http " + c.getResponseCode());
                    long total = c.getContentLength();
                    InputStream in = c.getInputStream();
                    FileOutputStream out = new FileOutputStream(f);
                    byte[] buf = new byte[16384];
                    long got = 0;
                    int last = -1, n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        got += n;
                        if (total > 0) {
                            final int p = (int) (got * 100 / total);
                            if (p != last) {
                                last = p;
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        showProgress(p);
                                    }
                                });
                            }
                        }
                    }
                    out.close();
                    in.close();
                    if (total > 0 && got < total) throw new IOException("short");
                    apkFile = f;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            showProgress(100);
                            installApk();
                        }
                    });
                } catch (Exception e) {
                    upState = U_FAIL;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            render();
                        }
                    });
                } finally {
                    if (c != null) c.disconnect();
                }
            }
        }).start();
    }

    /** Hands the downloaded APK to Android's installer (it asks the person to confirm). */
    private void installApk() {
        if (apkFile == null || !apkFile.exists()) {
            awaitingPerm = false;
            upState = U_FAIL;
            render();
            return;
        }
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            awaitingPerm = true;
            Intent s = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()));
            startActivity(s);
            return;
        }
        awaitingPerm = false;
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(Uri.parse("content://" + ApkProvider.AUTH + "/update.apk"), "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
            upState = U_AVAIL;
        } catch (Exception e) {
            upState = U_FAIL;
        }
        render();
    }

    // ================================================================ loading queue

    private void loadAll() {
        busy = true;
        lastLoad = System.currentTimeMillis();
        for (int i = 0; i < states.length; i++) {
            if (states[i].status != OK) states[i].status = LOADING;
            updateCard(i);
        }
        renderDetail();
        new Thread(new Runnable() {
            @Override
            public void run() {
                FetchJob.Net.await(2500);
                pullHistory();
                checkUpdate();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        startLoad(0);
                    }
                });
            }
        }).start();
    }

    private void startLoad(int idx) {
        loadingIdx = idx;
        submitted = false;
        handler.removeCallbacks(timeout);
        handler.postDelayed(timeout, 30000);
        web.loadUrl(PANEL_URL);
    }

    private void nextInQueue() {
        handler.removeCallbacks(timeout);
        int next = loadingIdx + 1;
        loadingIdx = -1;
        if (next < states.length) {
            startLoad(next);
        } else {
            busy = false;
            render();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    pushHistory();
                }
            }).start();
        }
    }

    private void markError(int idx) {
        markError(idx, "ব্যালেন্সের পাতা পড়া যায়নি");
    }

    private void markError(int idx, String msg) {
        states[idx].err = msg;
        if (Double.isNaN(states[idx].bal)) states[idx].status = ERROR;
        else states[idx].status = OK;
        updateCard(idx);
        renderDetail();
    }

    private void onPage(final WebView view) {
        final int idx = loadingIdx;
        if (idx < 0) return;
        final String cust = states[idx].cust;
        String js;
        try {
            js = asset("read.js").replace("__CUST__", cust);
        } catch (IOException e) {
            markError(idx);
            nextInQueue();
            return;
        }
        view.evaluateJavascript(js, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                handleRead(view, idx, value);
            }
        });
    }

    private void handleRead(WebView view, int idx, String raw) {
        if (loadingIdx != idx || raw == null) return;
        try {
            Object v = new JSONTokener(raw).nextValue();
            JSONObject o = new JSONObject(String.valueOf(v));
            String state = o.optString("state");
            if ("result".equals(state)) {
                try {
                    onMeterResult(idx, o);
                } catch (Exception e) {
                    markError(idx, "ডেটা সাজাতে ভুল: " + e);
                }
                nextInQueue();
            } else if ("form".equals(state) && !submitted) {
                submitted = true;
                view.evaluateJavascript(asset("submit.js").replace("__CUST__", states[idx].cust), null);
            }
            // otherwise wait for the next page event or the timeout
        } catch (Exception e) {
            // ignore, the timeout reports the failure
        }
    }

    private void onMeterResult(int idx, JSONObject o) {
        MeterState st = states[idx];
        st.err = "";
        prefs.edit().putString("raw_" + st.cust, o.toString()).apply();
        st.rcs.clear();
        st.dues = o.optString("dues", "");
        st.asOf = o.optString("asOf", "");
        st.asOfDate = parseAsOf(st.asOf);
        String balStr = o.optString("balance", "").replace(",", "").trim();
        st.bal = Double.NaN;
        if (balStr.length() > 0) {
            try {
                st.bal = Double.parseDouble(balStr);
            } catch (NumberFormatException ignored) {
            }
        }
        JSONArray arr = o.optJSONArray("recharges");
        st.firstRc = Long.MAX_VALUE;
        synchronized (this) {
            TreeMap<String, JSONObject> store = rch.get(st.cust);
            if (store == null) {
                store = new TreeMap<String, JSONObject>();
                rch.put(st.cust, store);
            }
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject r = arr.optJSONObject(i);
                    if (r != null) store.put(rcKey(r), r);
                }
            }
            prefs.edit().putString("rch", rchToJson().toString()).apply();
        }
        {
            TreeMap<String, JSONObject> store = rch.get(st.cust);
            for (JSONObject r : store.values()) {
                Rc rc = new Rc();
                rc.rent = num(r.optString("rent"));
                rc.demand = num(r.optString("demand"));
                rc.pfc = num(r.optString("pfc"));
                rc.vat = num(r.optString("vat"));
                rc.debt = num(r.optString("debt"));
                rc.rebate = num(r.optString("rebate"));
                rc.energy = num(r.optString("energy"));
                rc.amount = num(r.optString("amount"));
                rc.units = num(r.optString("units"));
                rc.medium = r.optString("medium");
                rc.dateStr = r.optString("date");
                rc.time = parseRcDate(rc.dateStr);
                st.rcs.add(rc);
                if (rc.time > 0 && rc.time < st.firstRc) st.firstRc = rc.time;
            }
        }
        Collections.sort(st.rcs, new Comparator<Rc>() {
            @Override
            public int compare(Rc a, Rc b) {
                return a.time < b.time ? 1 : (a.time > b.time ? -1 : 0);
            }
        });

        st.dayKey = null;
        if (!Double.isNaN(st.bal) && st.asOfDate != null) {
            // energy credited by recharges made before the balance timestamp
            double credit = 0;
            for (Rc rc : st.rcs) {
                if (rc.time <= st.asOfDate.getTime()) credit += rc.energy;
            }
            double L = credit - st.bal;
            st.dayKey = kf.format(new Date(st.asOfDate.getTime() - 1));
            TreeMap<String, double[]> h = hist.get(st.cust);
            if (h == null) {
                h = new TreeMap<String, double[]>();
                hist.put(st.cust, h);
            }
            h.put(st.dayKey, new double[]{round2(L), st.bal});
            saveHist();
        }
        st.status = OK;
        updateCard(idx);
        renderDetail();
    }

    // ================================================================ tariff math

    static double unitsFor(double cost) {
        double units = 0, lo = 0, rem = cost;
        for (int i = 0; i < LIM.length; i++) {
            double span = LIM[i] - lo;
            double segCost = span * RATE[i];
            if (i == LIM.length - 1 || rem <= segCost) return units + rem / RATE[i];
            rem -= segCost;
            units += span;
            lo = LIM[i];
        }
        return units;
    }

    static int slabIndex(double units) {
        for (int i = 0; i < LIM.length; i++) {
            if (units < LIM[i]) return i;
        }
        return LIM.length - 1;
    }

    static List<double[]> plan(double u0, double budget) {
        List<double[]> out = new ArrayList<double[]>();
        double u = u0;
        for (int i = 0; i < LIM.length && budget > 0.005; i++) {
            if (u >= LIM[i]) continue;
            double span = LIM[i] - u;
            double segCost = span * RATE[i];
            if (i < LIM.length - 1 && budget >= segCost) {
                out.add(new double[]{span, RATE[i], segCost});
                budget -= segCost;
                u = LIM[i];
            } else {
                out.add(new double[]{budget / RATE[i], RATE[i], budget});
                budget = 0;
            }
        }
        return out;
    }

    // ================================================================ history

    private double baseL(MeterState st, String key) {
        TreeMap<String, double[]> h = hist.get(st.cust);
        if (h == null) return 0;
        try {
            Calendar c = Calendar.getInstance();
            c.setTime(kf.parse(key));
            c.set(Calendar.DAY_OF_MONTH, 1);
            String first = kf.format(c.getTime());
            String bk = h.lowerKey(first);
            if (bk != null) return h.get(bk)[0];
        } catch (Exception ignored) {
        }
        return 0;
    }

    private DayUse dayUse(MeterState st, String key, boolean allowGap) {
        TreeMap<String, double[]> h = hist.get(st.cust);
        if (h == null) return null;
        double[] cur = h.get(key);
        if (cur == null) return null;
        String pk = h.lowerKey(key);
        double prevL;
        int gap = 1;
        boolean partial = false;
        try {
            if (pk != null) {
                gap = (int) Math.max(1, Math.round((kf.parse(key).getTime() - kf.parse(pk).getTime()) / 86400000.0));
                if (gap > 1 && !allowGap) return null;
                prevL = h.get(pk)[0];
            } else {
                long dayStart = kf.parse(key).getTime();
                if (st.firstRc != Long.MAX_VALUE && st.firstRc >= dayStart) {
                    prevL = 0;
                    partial = true;
                } else {
                    return null;
                }
            }
        } catch (Exception e) {
            return null;
        }
        double tk = cur[0] - prevL;
        if (tk < -0.01) return null;
        tk = Math.max(0, tk);
        double mtdTk = Math.max(0, cur[0] - baseL(st, key));
        DayUse d = new DayUse();
        d.tk = tk;
        d.mtdTk = mtdTk;
        d.mtdUnits = unitsFor(mtdTk);
        d.units = Math.max(0, d.mtdUnits - unitsFor(Math.max(0, mtdTk - tk)));
        d.bal = cur[1];
        d.gap = gap;
        d.partial = partial;
        return d;
    }

    private void loadHist() {
        hist.clear();
        try {
            mergeHist(new JSONObject(prefs.getString("hist", "{}")), false);
        } catch (Exception ignored) {
        }
        try {
            mergeRch(new JSONObject(prefs.getString("rch", "{}")));
        } catch (Exception ignored) {
        }
    }

    private static String rcKey(JSONObject r) {
        return r.optString("date") + "|" + r.optString("amount") + "|" + r.optString("energy");
    }

    private JSONObject rchToJson() {
        JSONObject out = new JSONObject();
        try {
            for (String cust : rch.keySet()) {
                JSONObject c = new JSONObject();
                for (java.util.Map.Entry<String, JSONObject> e : rch.get(cust).entrySet()) c.put(e.getKey(), e.getValue());
                out.put(cust, c);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private synchronized void mergeRch(JSONObject src) {
        Iterator<String> ci = src.keys();
        while (ci.hasNext()) {
            String cust = ci.next();
            JSONObject items = src.optJSONObject(cust);
            if (items == null) continue;
            TreeMap<String, JSONObject> store = rch.get(cust);
            if (store == null) {
                store = new TreeMap<String, JSONObject>();
                rch.put(cust, store);
            }
            Iterator<String> ki = items.keys();
            while (ki.hasNext()) {
                String k = ki.next();
                JSONObject r = items.optJSONObject(k);
                if (r != null && !store.containsKey(k)) store.put(k, r);
            }
        }
    }

    private void saveHist() {
        prefs.edit().putString("hist", histToJson().toString()).putString("rch", rchToJson().toString()).apply();
    }

    private JSONObject histToJson() {
        JSONObject out = new JSONObject();
        try {
            for (String cust : hist.keySet()) {
                JSONObject c = new JSONObject();
                for (String day : hist.get(cust).keySet()) {
                    double[] v = hist.get(cust).get(day);
                    JSONObject e = new JSONObject();
                    e.put("L", v[0]);
                    e.put("b", v[1]);
                    c.put(day, e);
                }
                out.put(cust, c);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** Merge a history JSON into memory. Existing local days win unless overwrite is true. */
    private synchronized void mergeHist(JSONObject src, boolean overwrite) {
        Iterator<String> ci = src.keys();
        while (ci.hasNext()) {
            String cust = ci.next();
            JSONObject days = src.optJSONObject(cust);
            if (days == null) continue;
            TreeMap<String, double[]> h = hist.get(cust);
            if (h == null) {
                h = new TreeMap<String, double[]>();
                hist.put(cust, h);
            }
            Iterator<String> di = days.keys();
            while (di.hasNext()) {
                String day = di.next();
                JSONObject e = days.optJSONObject(day);
                if (e == null) continue;
                if (overwrite || !h.containsKey(day)) {
                    h.put(day, new double[]{e.optDouble("L", 0), e.optDouble("b", 0)});
                }
            }
        }
    }

    // ================================================================ GitHub sync

    private static String[] http(String method, String urlStr, String body, String token) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(urlStr).openConnection();
            c.setRequestMethod(method);
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setRequestProperty("User-Agent", "nesco-balance-app");
            if (token != null && token.length() > 0) {
                c.setRequestProperty("Authorization", "Bearer " + token);
                c.setRequestProperty("Accept", "application/vnd.github+json");
            }
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.getOutputStream().write(body.getBytes("UTF-8"));
                c.getOutputStream().close();
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String s = "";
            if (in != null) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                in.close();
                s = out.toString("UTF-8");
            }
            return new String[]{String.valueOf(code), s};
        } catch (Exception e) {
            return new String[]{"0", ""};
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static final String GH_RC_PATH = "nesco-data/recharges.json";

    /** Public read of the shared history and recharge list; any failure is ignored (phone keeps its own). */
    private void pullHistory() {
        for (int kind = 0; kind < 2; kind++) {
            String url = "https://raw.githubusercontent.com/" + GH_OWNER + "/" + GH_REPO + "/" + GH_BRANCH + "/"
                    + (kind == 0 ? GH_PATH : GH_RC_PATH) + "?t=" + System.currentTimeMillis();
            String[] r = http("GET", url, null, null);
            if ("200".equals(r[0])) {
                try {
                    JSONObject j = new JSONObject(r[1]);
                    if (kind == 0) mergeHist(j, false);
                    else mergeRch(j);
                    saveHist();
                } catch (Exception ignored) {
                }
            }
        }
    }

    /** Writes the merged history back to GitHub. Needs the token baked in at build time. */
    private void pushHistory() {
        pushJson(GH_PATH, 0);
        pushJson(GH_RC_PATH, 1);
    }

    private void pushJson(String path, int kind) {
        String token = BuildConfig.SYNC_TOKEN;
        if (token == null || token.length() == 0) return;
        String api = "https://api.github.com/repos/" + GH_OWNER + "/" + GH_REPO + "/contents/" + path;
        for (int attempt = 0; attempt < 2; attempt++) {
            String[] g = http("GET", api + "?ref=" + GH_BRANCH, null, token);
            String sha = null;
            if ("200".equals(g[0])) {
                try {
                    JSONObject j = new JSONObject(g[1]);
                    sha = j.optString("sha");
                    String content = new String(Base64.decode(j.optString("content").replace("\n", ""), Base64.DEFAULT), "UTF-8");
                    if (kind == 0) mergeHist(new JSONObject(content), false);
                    else mergeRch(new JSONObject(content));
                } catch (Exception ignored) {
                }
            } else if (!"404".equals(g[0])) {
                return;
            }
            String merged;
            synchronized (this) {
                merged = (kind == 0 ? histToJson() : rchToJson()).toString();
            }
            try {
                JSONObject put = new JSONObject();
                put.put("message", "NESCO history update");
                put.put("content", Base64.encodeToString(merged.getBytes("UTF-8"), Base64.NO_WRAP));
                put.put("branch", GH_BRANCH);
                if (sha != null && sha.length() > 0) put.put("sha", sha);
                String[] p = http("PUT", api, put.toString(), token);
                if (p[0].startsWith("2")) {
                    saveHist();
                    return;
                }
                if (!"409".equals(p[0]) && !"422".equals(p[0])) return;
            } catch (Exception e) {
                return;
            }
        }
    }

    // ================================================================ details page (slip style)

    private static final int[] COL_BG = {0xFFD2453D, 0xFFC8E6C9, 0xFFFFE0B2};
    private static final int[] COL_HD = {0xFFB3372F, 0xFFA5D6A7, 0xFFFFCC80};
    static final double DEMAND_PER_KW = 42;
    static final double METER_RENT = 40;

    private void detail() {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = text(16, BLUE, true);
        back.setText("‹ ফিরে যান");
        back.setPadding(dp(6), dp(6), dp(14), dp(6));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                open(0);
            }
        });
        head.addView(back);
        TextView title = text(18, NAVY, true);
        title.setText("বিস্তারিত তথ্য");
        head.addView(title);
        content.addView(head);

        M[] ms = new M[states.length];
        for (int i = 0; i < states.length; i++) ms[i] = calc(states[i]);

        // ---- section 1: last recharge
        String dk = null;
        boolean same = true;
        for (M m : ms) {
            if (m.rc == null || m.rc.time <= 0) continue;
            String k = kf.format(new Date(m.rc.time));
            if (dk == null) dk = k;
            else if (!dk.equals(k)) same = false;
        }
        sectionTitle("শেষ রিচার্জ" + (dk != null && same ? " · " + dayLabel(dk) : ""));
        LinearLayout c1 = slipCard();
        slipHead(c1);
        String[] l0 = {"টাকা মোট রিচার্জ", "টাকা " + states[0].name + "ে ঢুকেছে", "টাকা " + states[1].name + "ে ঢুকেছে"};
        rcRow(c1, ms, 0, l0, 24, true);
        rcRow(c1, ms, 1, lab3("বিদ্যুতের দাম (টাকা)"), 19, true);
        rcRow(c1, ms, 2, lab3("রিবেট, বাদ (টাকা)"), 19, true);
        rcRow(c1, ms, 3, lab3("পূর্বের বকেয়া পরিশোধ (টাকা)"), 19, true);

        String[] dl = new String[3];
        String[] rl = new String[3];
        double totKw = 0;
        for (int i = 0; i < 2; i++) {
            Rc rc = ms[i].rc;
            totKw += states[i].kw;
            String dm = "", rm = "";
            if (rc != null) {
                long dmon = rnd(rc.demand / (DEMAND_PER_KW * Math.max(1, states[i].kw)));
                long rmon = rnd(rc.rent / METER_RENT);
                if (dmon > 1) dm = ", " + wn(dmon) + " মাস";
                if (rmon > 1) rm = " (" + wn(rmon) + " মাস)";
            }
            dl[1 + i] = "ডিমান্ড চার্জ (লোড " + fm(states[i].kw) + " কিলোওয়াট" + dm + ")";
            rl[1 + i] = "মিটার ভাড়া" + rm;
        }
        dl[0] = "ডিমান্ড চার্জ (মোট লোড " + fm(totKw) + " কিলোওয়াট)";
        rl[0] = "মিটার ভাড়া";
        rcRow(c1, ms, 4, dl, 19, true);
        rcRow(c1, ms, 5, rl, 19, true);
        rcRow(c1, ms, 6, lab3("ভ্যাট (টাকা)"), 19, true);
        rcRow(c1, ms, 7, lab3("লোড খারাপ হলে জরিমানা (পিএফসি)"), 19, true);
        rcRow(c1, ms, 8, lab3("ইউনিট পাওয়া গেছে"), 15, false);

        // ---- section 2: after the recharge
        sectionTitle("রিচার্জের পর");
        LinearLayout c2 = slipCard();
        slipHead(c2);
        String[] u = new String[3], t = new String[3], b = new String[3];
        double su = 0, st2 = 0, sb = 0;
        boolean anyU = false, anyB = false;
        for (int i = 0; i < 2; i++) {
            M m = ms[i];
            if (m.ok && m.hasUsed) {
                u[1 + i] = fm(m.usedU);
                t[1 + i] = fm(m.usedTk);
                su += m.usedU;
                st2 += m.usedTk;
                anyU = true;
            } else {
                u[1 + i] = "—";
                t[1 + i] = "—";
            }
            if (m.ok) {
                b[1 + i] = fm(m.bal);
                sb += m.bal;
                anyB = true;
            } else {
                b[1 + i] = "—";
            }
        }
        u[0] = anyU ? fm(su) : "—";
        t[0] = anyU ? fm(st2) : "—";
        b[0] = anyB ? fm(sb) : "—";
        slipRow(c2, u, lab3("ইউনিট ব্যবহার হয়েছে"), 19, true);
        slipRow(c2, t, lab3("টাকা খরচ হয়েছে"), 19, true);
        slipRow(c2, b, lab3("টাকা ব্যালেন্স আছে"), 24, true);

        // ---- section 3: at this rate
        sectionTitle("এই রেটে");
        LinearLayout c3 = slipCard();
        slipHead(c3);
        String[] rt = new String[3], lf = new String[3], nx = new String[3], dy = new String[3];
        double sl = 0, sAvg = 0, sBalRaw = 0;
        boolean anyL = false, anyD = false;
        for (int i = 0; i < 2; i++) {
            M m = ms[i];
            if (!m.ok) {
                rt[1 + i] = lf[1 + i] = nx[1 + i] = dy[1 + i] = "—";
                continue;
            }
            rt[1 + i] = f2(m.rate);
            boolean last = m.slab >= LIM.length - 1;
            lf[1 + i] = last ? "—" : wn(rnd(m.left));
            nx[1 + i] = last ? "—" : f2(RATE[m.slab + 1]);
            if (!last) {
                sl += rnd(m.left);
                anyL = true;
            }
            if (m.daysHas) {
                dy[1 + i] = wn(m.days);
                sAvg += m.avg;
                sBalRaw += m.bal;
                anyD = true;
            } else {
                dy[1 + i] = "—";
            }
        }
        lf[0] = anyL ? wn((long) sl) : "—";
        dy[0] = anyD && sAvg > 0.5 ? wn(rnd(sBalRaw / sAvg)) : "—";
        slipRow(c3, rt, lab3("এখনকার রেট (প্রতি ইউনিট)"), 19, true);
        slipRow(c3, lf, lab3("ইউনিট এই রেটে বাকি"), 19, true);
        slipRow(c3, nx, lab3("এরপর রেট (প্রতি ইউনিট)"), 19, true);
        slipRow(c3, dy, lab3("দিন চলবে প্রায়"), 19, true);

        monthlySection();
        credit();
    }

    /** Month-by-month totals from the saved day history: newest month first, nothing is ever dropped. */
    private void monthlySection() {
        java.util.TreeSet<String> months = new java.util.TreeSet<String>();
        String firstKey = null;
        for (MeterState st : states) {
            TreeMap<String, double[]> h = hist.get(st.cust);
            if (h == null || h.isEmpty()) continue;
            for (String k : h.keySet()) if (k.length() >= 10) months.add(k.substring(0, 7));
            if (firstKey == null || h.firstKey().compareTo(firstKey) < 0) firstKey = h.firstKey();
        }
        if (months.isEmpty()) return;
        sectionTitle("মাসওয়ারি হিসাব");
        for (String ym : months.descendingSet()) {
            int y, mo;
            try {
                y = Integer.parseInt(ym.substring(0, 4));
                mo = Integer.parseInt(ym.substring(5, 7));
            } catch (Exception e) {
                continue;
            }
            String title = BN_MONTHS[Math.max(0, Math.min(11, mo - 1))] + " " + bn(String.valueOf(y));
            if (firstKey != null && firstKey.startsWith(ym) && !firstKey.endsWith("-01")) {
                title += " · " + bn(String.valueOf(Integer.parseInt(firstKey.substring(8, 10)))) + " তারিখ থেকে";
            }
            TextView t = text(15, GRAY, true);
            t.setText(title);
            t.setPadding(dp(4), dp(10), 0, dp(4));
            content.addView(t);
            LinearLayout c = slipCard();
            slipHead(c);
            String[] tk = new String[3], un = new String[3], bl = new String[3];
            double sTk = 0, sU = 0, sB = 0;
            boolean any = false;
            for (int i = 0; i < 2; i++) {
                TreeMap<String, double[]> h = hist.get(states[i].cust);
                String last = h == null ? null : h.floorKey(ym + "-31");
                if (last == null || !last.startsWith(ym)) {
                    tk[1 + i] = un[1 + i] = bl[1 + i] = "—";
                    continue;
                }
                String bk = h.lowerKey(ym + "-01");
                double base = bk == null ? 0 : h.get(bk)[0];
                double spend = Math.max(0, h.get(last)[0] - base);
                double units = unitsFor(spend);
                tk[1 + i] = fm(spend);
                un[1 + i] = fm(units);
                bl[1 + i] = fm(h.get(last)[1]);
                sTk += spend;
                sU += units;
                sB += h.get(last)[1];
                any = true;
            }
            tk[0] = any ? fm(sTk) : "—";
            un[0] = any ? fm(sU) : "—";
            bl[0] = any ? fm(sB) : "—";
            slipRow(c, tk, lab3("টাকা খরচ"), 19, true);
            slipRow(c, un, lab3("ইউনিট ব্যবহার"), 17, true);
            slipRow(c, bl, lab3("মাস শেষে ব্যালেন্স"), 17, true);
            dailyTable(c, ym, y, mo);
        }
        rechargeSection();
    }

    /** Day 1 to month-end: money spent on each day for each meter. A day without a saved previous day shows a dash. */
    private void dailyTable(LinearLayout card, String ym, int y, int mo) {
        Calendar cal = Calendar.getInstance();
        cal.clear();
        cal.set(y, mo - 1, 1);
        int dim = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
        String[] hd = {"তারিখ", "দুই মিটার", "আব্বু", "সায়াদ"};
        dayRow(card, hd, true, 0);
        String todayKey = kf.format(new Date());
        for (int d = 1; d <= dim; d++) {
            String key = ym + "-" + (d < 10 ? "0" : "") + d;
            String prev = null;
            try {
                Calendar c2 = Calendar.getInstance();
                c2.setTime(kf.parse(key));
                c2.add(Calendar.DAY_OF_MONTH, -1);
                prev = kf.format(c2.getTime());
            } catch (Exception ignored) {
            }
            String[] cells = new String[4];
            cells[0] = wn(d);
            double sum = 0;
            boolean any = false;
            for (int i = 0; i < 2; i++) {
                TreeMap<String, double[]> h = hist.get(states[i].cust);
                double[] cur = h == null ? null : h.get(key);
                double[] pv = (h == null || prev == null) ? null : h.get(prev);
                if (cur != null && pv != null) {
                    double v = Math.max(0, cur[0] - pv[0]);
                    cells[2 + i] = fm(v);
                    sum += v;
                    any = true;
                } else {
                    cells[2 + i] = "—";
                }
            }
            cells[1] = any ? fm(sum) : "—";
            dayRow(card, cells, false, key.compareTo(todayKey) > 0 ? 2 : 1);
        }
    }

    /** mode 0 = header, 1 = normal day, 2 = future day (faded). */
    private void dayRow(LinearLayout card, String[] cells, boolean header, int mode) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        int[] bg = {0xFFF4F4F4, COL_BG[0], COL_BG[1], COL_BG[2]};
        int[] hbg = {0xFFE0E0E0, COL_HD[0], COL_HD[1], COL_HD[2]};
        for (int i = 0; i < 4; i++) {
            int fg = header ? (i == 1 ? Color.WHITE : DARK) : (i == 1 ? Color.WHITE : DARK);
            TextView v = text(header ? 12 : 13, mode == 2 ? 0x88000000 | (fg & 0xFFFFFF) : fg, header || i == 1);
            v.setText(cells[i]);
            v.setGravity(Gravity.CENTER);
            v.setPadding(dp(2), dp(header ? 6 : 4), dp(2), dp(header ? 6 : 4));
            v.setBackgroundColor(header ? hbg[i] : bg[i]);
            if (!header) v.setAlpha(mode == 2 ? 0.45f : 1f);
            r.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, i == 0 ? 0.7f : 1f));
        }
        card.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** Every recharge ever seen: what was paid, what was cut, and what electricity came in. Newest first. */
    private void rechargeSection() {
        boolean any = false;
        for (int i = 0; i < 2; i++) {
            TreeMap<String, JSONObject> store = rch.get(states[i].cust);
            if (store != null && !store.isEmpty()) any = true;
        }
        if (!any) return;
        sectionTitle("রিচার্জের ইতিহাস");
        for (int i = 0; i < 2; i++) {
            TreeMap<String, JSONObject> store = rch.get(states[i].cust);
            if (store == null || store.isEmpty()) continue;
            java.util.ArrayList<Rc> list = new java.util.ArrayList<Rc>();
            for (JSONObject r : store.values()) {
                Rc rc = new Rc();
                rc.rent = num(r.optString("rent"));
                rc.demand = num(r.optString("demand"));
                rc.pfc = num(r.optString("pfc"));
                rc.vat = num(r.optString("vat"));
                rc.debt = num(r.optString("debt"));
                rc.rebate = num(r.optString("rebate"));
                rc.energy = num(r.optString("energy"));
                rc.amount = num(r.optString("amount"));
                rc.units = num(r.optString("units"));
                rc.dateStr = r.optString("date");
                rc.time = parseRcDate(rc.dateStr);
                list.add(rc);
            }
            Collections.sort(list, new Comparator<Rc>() {
                @Override
                public int compare(Rc a, Rc b) {
                    return a.time < b.time ? 1 : (a.time > b.time ? -1 : 0);
                }
            });
            TextView t = text(15, GRAY, true);
            t.setText(states[i].name);
            t.setPadding(dp(4), dp(10), 0, dp(4));
            content.addView(t);
            double sumPaid = 0, sumCut = 0, sumEnergy = 0;
            for (Rc rc : list) {
                sumPaid += rc.amount;
                sumEnergy += rc.energy;
                sumCut += rc.amount - rc.energy;
                LinearLayout c = slipCard();
                TextView d = text(13, DARK, true);
                d.setText(rc.time > 0 ? dayLabelFull(kf.format(new Date(rc.time))) : rc.dateStr);
                d.setPadding(dp(12), dp(8), dp(12), dp(4));
                c.addView(d);
                rcLine(c, "রিচার্জ করেছেন", fm(rc.amount), true);
                double cut = rc.amount - rc.energy;
                rcLine(c, "কেটে নিয়েছে (মোট)", fm(cut), false);
                if (rc.vat > 0.004) rcLine(c, "   ভ্যাট", fm(rc.vat), false);
                if (rc.demand > 0.004) rcLine(c, "   ডিমান্ড চার্জ", fm(rc.demand), false);
                if (rc.rent > 0.004) rcLine(c, "   মিটার ভাড়া", fm(rc.rent), false);
                if (rc.pfc > 0.004) rcLine(c, "   পিএফসি", fm(rc.pfc), false);
                if (rc.debt > 0.004) rcLine(c, "   বকেয়া", fm(rc.debt), false);
                if (Math.abs(rc.rebate) > 0.004) rcLine(c, "   রিবেট", "−" + fm(Math.abs(rc.rebate)), false);
                rcLine(c, "বিদ্যুৎ পেয়েছেন (টাকা)", fm(rc.energy), true);
                if (rc.units > 0.004) rcLine(c, "ইউনিট", fm(rc.units), false);
            }
            if (list.size() > 1) {
                LinearLayout c = slipCard();
                TextView d = text(13, DARK, true);
                d.setText("সব রিচার্জ মিলিয়ে");
                d.setPadding(dp(12), dp(8), dp(12), dp(4));
                c.addView(d);
                rcLine(c, "মোট রিচার্জ", fm(sumPaid), true);
                rcLine(c, "মোট কেটেছে", fm(sumCut), false);
                rcLine(c, "মোট বিদ্যুৎ পেয়েছেন", fm(sumEnergy), true);
            }
        }
    }

    private void rcLine(LinearLayout card, String label, String value, boolean bold) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(dp(12), dp(3), dp(12), dp(3));
        TextView l = text(13, DARK, bold);
        l.setText(label);
        r.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = text(13, DARK, bold);
        v.setText(value);
        r.addView(v);
        card.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private String[] lab3(String s) {
        return new String[]{s, s, s};
    }

    private void sectionTitle(String s) {
        TextView v = text(17, NAVY, true);
        v.setText(s);
        v.setPadding(dp(4), dp(16), 0, dp(6));
        content.addView(v);
    }

    private LinearLayout slipCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(rounded(Color.WHITE, 14));
        c.setClipToOutline(true);
        content.addView(c, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return c;
    }

    private void slipHead(LinearLayout card) {
        String[] h = {"দুই মিটার", "আব্বু", "সায়াদ"};
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 3; i++) {
            TextView v = text(14, i == 0 ? Color.WHITE : DARK, true);
            v.setText(h[i]);
            v.setGravity(Gravity.CENTER);
            v.setPadding(dp(2), dp(8), dp(2), dp(8));
            v.setBackgroundColor(COL_HD[i]);
            r.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        card.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** One slip row: three coloured cells, each a number with its small label underneath. */
    private void slipRow(LinearLayout card, String[] nums, String[] labels, float sp, boolean bold) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 3; i++) {
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            c.setBackgroundColor(COL_BG[i]);
            View line = new View(this);
            line.setBackgroundColor(0x22000000);
            c.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
            if (nums[i] != null) {
                TextView n = text(sp, i == 0 ? Color.WHITE : DARK, bold);
                n.setText(nums[i]);
                n.setGravity(Gravity.CENTER);
                n.setPadding(dp(3), dp(8), dp(3), 0);
                c.addView(n);
                TextView l = text(11, i == 0 ? 0xFFFFDAD6 : GRAY, false);
                l.setText(labels[i]);
                l.setGravity(Gravity.CENTER);
                l.setPadding(dp(4), 0, dp(4), dp(8));
                c.addView(l);
            }
            r.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }
        card.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static double rcField(Rc rc, int f) {
        switch (f) {
            case 0: return rc.amount;
            case 1: return rc.energy;
            case 2: return -Math.abs(rc.rebate);
            case 3: return rc.debt;
            case 4: return rc.demand;
            case 5: return rc.rent;
            case 6: return rc.vat;
            case 7: return rc.pfc;
            default: return rc.units;
        }
    }

    private static String signedFm(double v) {
        return v < -0.005 ? "−" + fm(-v) : fm(v);
    }

    private void rcRow(LinearLayout card, M[] ms, int f, String[] labels, float sp, boolean bold) {
        String[] n = new String[3];
        double sum = 0;
        boolean any = false;
        for (int i = 0; i < 2; i++) {
            Rc rc = ms[i].rc;
            if (rc == null) {
                n[1 + i] = "—";
            } else {
                double v = rcField(rc, f);
                n[1 + i] = signedFm(v);
                sum += v;
                any = true;
            }
        }
        n[0] = any ? signedFm(sum) : "—";
        slipRow(card, n, labels, sp, bold);
    }

    // ================================================================ view helpers

    private LinearLayout newCard() {
        return card(target, Color.WHITE, 12, 14);
    }

    private LinearLayout card(LinearLayout parent, int bg, int padV, int padH) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(padH), dp(padV), dp(padH), dp(padV));
        c.setBackground(rounded(bg, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        parent.addView(c, lp);
        return c;
    }

    private void heading(LinearLayout c, String t) {
        TextView v = text(16, NAVY, true);
        v.setText(t);
        v.setPadding(0, 0, 0, dp(8));
        c.addView(v);
    }

    private void row(LinearLayout c, String label, String value, int valColor, boolean bold) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(0, dp(4), 0, dp(4));
        TextView l = text(14, GRAY, false);
        l.setText(label);
        r.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = text(15, valColor, bold);
        v.setText(value);
        v.setGravity(Gravity.END);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vp.leftMargin = dp(8);
        r.addView(v, vp);
        c.addView(r);
    }

    private void note(LinearLayout c, String t) {
        TextView v = text(12, GRAY, false);
        v.setText(t);
        v.setPadding(0, dp(8), 0, 0);
        c.addView(v);
    }

    private void divider(LinearLayout c) {
        View v = new View(this);
        v.setBackgroundColor(0xFFECEFF1);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.topMargin = dp(8);
        c.addView(v, lp);
    }

    private TextView text(float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private String asset(String name) throws IOException {
        InputStream in = getAssets().open(name);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }

    // ================================================================ parsing / formatting

    private String dayLabel(String key) {
        try {
            Calendar c = Calendar.getInstance();
            c.setTime(kf.parse(key));
            return bn(String.valueOf(c.get(Calendar.DAY_OF_MONTH))) + " " + BN_MONTHS[c.get(Calendar.MONTH)];
        } catch (Exception e) {
            return key;
        }
    }

    private String dayLabelFull(String key) {
        try {
            Calendar c = Calendar.getInstance();
            c.setTime(kf.parse(key));
            return bn(String.valueOf(c.get(Calendar.DAY_OF_MONTH))) + " " + BN_MONTHS[c.get(Calendar.MONTH)]
                    + " " + bn(String.valueOf(c.get(Calendar.YEAR)));
        } catch (Exception e) {
            return key;
        }
    }

    static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    static double num(String s) {
        if (s == null) return 0;
        try {
            return Double.parseDouble(s.replace(",", "").trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static Date parseAsOf(String s) {
        if (s == null || s.length() == 0) return null;
        try {
            return new SimpleDateFormat("d MMMM yyyy h:mm:ss a", Locale.ENGLISH).parse(s.trim());
        } catch (Exception e) {
            return null;
        }
    }

    static long parseRcDate(String s) {
        try {
            String[] p = s.trim().split("-", 3);
            String mon = p[1].substring(0, 1).toUpperCase(Locale.ENGLISH) + p[1].substring(1).toLowerCase(Locale.ENGLISH);
            String norm = p[0] + "-" + mon + "-" + p[2];
            return new SimpleDateFormat("d-MMM-yyyy h:mm a", Locale.ENGLISH).parse(norm).getTime();
        } catch (Exception e) {
            return 0;
        }
    }

    static String f2(double v) {
        return bn(String.format(Locale.US, "%.2f", v));
    }

    static String trimZeros(double v) {
        if (v == Math.rint(v)) return String.valueOf((long) v);
        return String.format(Locale.US, "%.2f", v);
    }

    static String bn(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') b.append((char) ('০' + (c - '0')));
            else b.append(c);
        }
        return b.toString();
    }
}
