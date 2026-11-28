package bd.nesco.balance;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
 * NESCO prepaid balance checker for elders. Opens with both meters' balances on the home
 * screen; tap a meter for the full details. Daily usage is worked out from a history of
 * balance snapshots kept on the phone and (when a token was baked in at build time)
 * synced through a JSON file in the GitHub repo so every phone shows the same history.
 */
public class MainActivity extends Activity {

    static final String PANEL_URL = "https://customer.nesco.gov.bd/pre/panel";

    // { meter label, consumer number } -- edit here to add or rename meters
    static final String[][] METERS = {
            {"আব্বুর মিটার", "21004406"},
            {"সায়াদের মিটার", "21902119"},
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
    static final String[] SLAB_NAME = {"০–৫০", "৫১–৭৫", "৭৬–২০০", "২০১–৩০০", "৩০১–৪০০", "৪০১–৬০০", "৬০০+"};
    static final String[] BN_MONTHS = {"জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
            "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"};
    static final String[] BN_DOW = {"র", "সো", "ম", "বু", "বৃ", "শু", "শ"};

    private static final int GREEN = 0xFF2E7D32;
    private static final int YELLOW = 0xFFE08A00;
    private static final int RED = 0xFFC62828;
    private static final int BLUE = 0xFF1565C0;
    private static final int NAVY = 0xFF1A237E;
    private static final int GRAY = 0xFF546E7A;
    private static final int DARK = 0xFF263238;

    private static final int LOADING = 0, OK = 1, ERROR = 2;

    private static class Rc {
        double rent, demand, pfc, vat, debt, rebate, energy, amount, units;
        String medium, dateStr;
        long time;
    }

    private static class MeterState {
        String name, cust;
        int idx;
        int status = LOADING;
        double bal = Double.NaN;
        String asOf = "", dues = "", dayKey = null;
        Date asOfDate;
        List<Rc> rcs = new ArrayList<Rc>();
        long firstRc = Long.MAX_VALUE;
    }

    private static class DayUse {
        double tk, units, mtdTk, mtdUnits, bal;
        int gap = 1;
        boolean partial;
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

    private int loadingIdx = -1;
    private boolean submitted = false;
    private boolean busy = false;
    private long lastLoad = 0;

    // calendar state
    private int calYear, calMonth;
    private String calSel = null;

    private final Runnable timeout = new Runnable() {
        @Override
        public void run() {
            if (loadingIdx >= 0) {
                markError(loadingIdx);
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
                    markError(loadingIdx);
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

        render();
        loadAll();
    }

    @Override
    protected void onResume() {
        super.onResume();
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
        if (s == 0 || s == 4) {
            calSel = null;
            calYear = 0;
        }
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
        content.removeAllViews();
        if (screen == 0) home();
        else detail();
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

    private List<double[]> planFor(MeterState st) {
        double u0 = isCurrentMonth(st) ? unitsFor(mtdTk(st)) : 0;
        return plan(u0, st.bal);
    }

    private String monthName(MeterState st) {
        try {
            Calendar c = Calendar.getInstance();
            c.setTime(kf.parse(st.dayKey));
            return BN_MONTHS[c.get(Calendar.MONTH)];
        } catch (Exception e) {
            return "এ";
        }
    }

    // ---------------------------------------------------------------- home

    private void home() {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(19, NAVY, true);
        title.setText("⚡ বিদ্যুৎ ব্যালেন্স");
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        refreshBtn = text(13, Color.WHITE, true);
        refreshBtn.setText("⟳ রিফ্রেশ");
        refreshBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        refreshBtn.setBackground(rounded(BLUE, 18));
        refreshBtn.setAlpha(busy ? 0.5f : 1f);
        refreshBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!busy) loadAll();
            }
        });
        head.addView(refreshBtn);
        content.addView(head);

        // combined total
        double sum = 0, mtd = 0, yTk = 0;
        boolean any = false, yAny = false;
        String asOf = "";
        for (MeterState st : states) {
            if (st.status == OK && !Double.isNaN(st.bal)) {
                sum += st.bal;
                any = true;
                mtd += mtdTk(st);
                if (st.asOf.length() > 0) asOf = st.asOf;
                if (st.dayKey != null) {
                    DayUse d = dayUse(st, st.dayKey, false);
                    if (d != null) {
                        yTk += d.tk;
                        yAny = true;
                    }
                }
            }
        }
        LinearLayout tot = card(content, 0xFFE3F2FD, 10, 12);
        TextView tl = text(12, GRAY, false);
        tl.setText("দুই মিটার মিলিয়ে মোট");
        tl.setGravity(Gravity.CENTER);
        tot.addView(tl);
        TextView tv = text(27, any ? colorFor(sum) : GRAY, true);
        tv.setText(any ? "৳ " + f2(sum) : "...");
        tv.setGravity(Gravity.CENTER);
        tot.addView(tv);
        if (any) {
            TextView ts = text(11, GRAY, false);
            ts.setGravity(Gravity.CENTER);
            ts.setText("এ মাসে কেটেছে ৳ " + f2(mtd) + (yAny ? " • গতকাল ৳ " + f2(yTk) : ""));
            tot.addView(ts);
        }
        if (asOf.length() > 0) {
            TextView ta = text(10.5f, GRAY, false);
            ta.setGravity(Gravity.CENTER);
            ta.setText("ব্যালেন্স আপডেট: " + bn(asOf) + " (দিনে একবার, রাত ১২টায়)");
            ta.setPadding(0, dp(3), 0, 0);
            tot.addView(ta);
        }

        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams colsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        colsLp.topMargin = dp(8);
        content.addView(cols, colsLp);
        for (int i = 0; i < states.length; i++) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = dp(i == 0 ? 0 : 3);
            lp.rightMargin = dp(i == states.length - 1 ? 0 : 3);
            cols.addView(col, lp);
            meterColumn(col, states[i]);
        }
    }

    private void meterColumn(LinearLayout col, MeterState st) {
        LinearLayout h = card(col, Color.WHITE, 8, 10);
        h.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView n = text(14, DARK, true);
        n.setText(st.name);
        n.setGravity(Gravity.CENTER);
        h.addView(n);
        TextView cn = text(11, GRAY, false);
        cn.setText(st.cust);
        cn.setGravity(Gravity.CENTER);
        h.addView(cn);
        TextView bv = text(20, GRAY, true);
        bv.setGravity(Gravity.CENTER);
        if (st.status == LOADING) {
            bv.setText("...");
        } else if (st.status == ERROR || Double.isNaN(st.bal)) {
            bv.setText("—");
            TextView er = text(11, RED, true);
            er.setGravity(Gravity.CENTER);
            er.setText(st.status == ERROR ? "আনা যায়নি" : "আপডেট হয়নি");
            h.addView(bv);
            h.addView(er);
            return;
        } else {
            bv.setText("৳ " + f2(st.bal));
            bv.setTextColor(colorFor(st.bal));
        }
        h.addView(bv);
        if (st.status != OK) return;
        if (!st.rcs.isEmpty() && st.asOfDate != null && st.rcs.get(0).time > st.asOfDate.getTime()) {
            TextView nr = text(10.5f, YELLOW, true);
            nr.setGravity(Gravity.CENTER);
            nr.setText("আজ রিচার্জ হয়েছে, ব্যালেন্সে পরে যোগ হবে");
            nr.setPadding(0, dp(2), 0, 0);
            h.addView(nr);
        }

        // month
        LinearLayout b1 = box(col, 1, "মাসের হিসাব");
        if (st.dayKey != null) {
            double mt = mtdTk(st);
            double mu = unitsFor(mt);
            crow(b1, "কাটা", "৳ " + f2(mt), DARK);
            crow(b1, "ব্যবহার", f2(mu) + " ইউ.", DARK);
            crow(b1, "রেট", "৳ " + f2(RATE[slabIndex(mu)]), BLUE);
        } else {
            cnote(b1, "হিসাব জমছে");
        }

        // remaining
        LinearLayout b2 = box(col, 2, "বাকি টাকায় চলবে");
        List<double[]> p = planFor(st);
        double tu = 0;
        int shown = 0;
        for (double[] seg : p) {
            tu += seg[0];
            if (shown < 2) {
                crow(b2, f2(seg[0]) + " × " + f2(seg[1]), "৳ " + Math.round(seg[2]), DARK);
                shown++;
            }
        }
        if (shown == 1) crow(b2, " ", " ", DARK);
        crow(b2, "মোট", f2(tu) + " ইউ.", GREEN);

        // last recharge
        LinearLayout b3 = box(col, 3, "শেষ রিচার্জ");
        if (!st.rcs.isEmpty()) {
            Rc rc = st.rcs.get(0);
            crow(b3, "তারিখ", dayLabel(kf.format(new Date(rc.time))), DARK);
            crow(b3, "মোট", "৳ " + bn(trimZeros(rc.amount)), DARK);
            crow(b3, "বিদ্যুৎ", "৳ " + f2(rc.energy), GREEN);
            crow(b3, "চার্জ ও ভ্যাট", "৳ " + f2(Math.max(0, rc.amount - rc.energy)), DARK);
        } else {
            cnote(b3, "রিচার্জ নেই");
        }

        // yesterday
        LinearLayout b4 = box(col, 4, "গতকাল");
        DayUse d = st.dayKey == null ? null : dayUse(st, st.dayKey, true);
        if (d != null) {
            crow(b4, "কেটেছে", "৳ " + f2(d.tk), DARK);
            crow(b4, "ইউনিট", f2(d.units), DARK);
        } else {
            cnote(b4, "কাল থেকে দেখাবে");
        }
        miniCal(b4, st);
    }

    private void miniCal(LinearLayout parent, MeterState st) {
        if (st.dayKey == null) return;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rl.topMargin = dp(4);
        TreeMap<String, double[]> h = hist.get(st.cust);
        try {
            Calendar c = Calendar.getInstance();
            c.setTime(kf.parse(st.dayKey));
            c.add(Calendar.DAY_OF_MONTH, -4);
            for (int k = 0; k < 7; k++) {
                String key = kf.format(c.getTime());
                TextView t = text(10.5f, 0xFF90A4AE, false);
                t.setGravity(Gravity.CENTER);
                t.setText(bn(String.valueOf(c.get(Calendar.DAY_OF_MONTH))));
                t.setPadding(0, dp(3), 0, dp(3));
                boolean has = h != null && h.containsKey(key);
                if (key.equals(st.dayKey)) {
                    t.setTextColor(Color.WHITE);
                    t.setBackground(rounded(BLUE, 5));
                    t.setTypeface(Typeface.DEFAULT_BOLD);
                } else if (has) {
                    t.setTextColor(BLUE);
                    t.setBackground(rounded(0xFFE3F2FD, 5));
                    t.setTypeface(Typeface.DEFAULT_BOLD);
                }
                row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                c.add(Calendar.DAY_OF_MONTH, 1);
            }
        } catch (Exception ignored) {
        }
        parent.addView(row, rl);
    }

    /** A tappable box on the home screen: title with an arrow, content added by the caller. */
    private LinearLayout box(LinearLayout col, final int targetScreen, String title) {
        LinearLayout b = card(col, Color.WHITE, 8, 10);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                open(targetScreen);
            }
        });
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.HORIZONTAL);
        TextView a = text(11.5f, BLUE, true);
        a.setText(title);
        t.addView(a, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView ar = text(14, BLUE, true);
        ar.setText("›");
        t.addView(ar);
        b.addView(t);
        return b;
    }

    /** Compact label/value row used inside the narrow home columns. */
    private void crow(LinearLayout c, String label, String value, int valColor) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(0, dp(2), 0, dp(2));
        TextView l = text(11, GRAY, false);
        l.setText(label);
        r.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = text(11.5f, valColor, true);
        v.setText(value);
        v.setGravity(Gravity.END);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vp.leftMargin = dp(4);
        r.addView(v, vp);
        c.addView(r);
    }

    private void cnote(LinearLayout c, String t) {
        TextView v = text(11, GRAY, false);
        v.setText(t);
        v.setPadding(0, dp(3), 0, dp(3));
        c.addView(v);
    }

    // ================================================================ loading queue

    private void loadAll() {
        busy = true;
        lastLoad = System.currentTimeMillis();
        for (int i = 0; i < states.length; i++) {
            states[i].status = LOADING;
            updateCard(i);
        }
        renderDetail();
        new Thread(new Runnable() {
            @Override
            public void run() {
                pullHistory();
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
        states[idx].status = ERROR;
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
                onMeterResult(idx, o);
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
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject r = arr.optJSONObject(i);
                if (r == null) continue;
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
    }

    private void saveHist() {
        prefs.edit().putString("hist", histToJson().toString()).apply();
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

    /** Public read of the shared history; any failure is ignored (phone keeps its own). */
    private void pullHistory() {
        String url = "https://raw.githubusercontent.com/" + GH_OWNER + "/" + GH_REPO + "/" + GH_BRANCH + "/" + GH_PATH
                + "?t=" + System.currentTimeMillis();
        String[] r = http("GET", url, null, null);
        if ("200".equals(r[0])) {
            try {
                mergeHist(new JSONObject(r[1]), false);
                saveHist();
            } catch (Exception ignored) {
            }
        }
    }

    /** Writes the merged history back to GitHub. Needs the token baked in at build time. */
    private void pushHistory() {
        String token = BuildConfig.SYNC_TOKEN;
        if (token == null || token.length() == 0) return;
        String api = "https://api.github.com/repos/" + GH_OWNER + "/" + GH_REPO + "/contents/" + GH_PATH;
        for (int attempt = 0; attempt < 2; attempt++) {
            String[] g = http("GET", api + "?ref=" + GH_BRANCH, null, token);
            String sha = null;
            if ("200".equals(g[0])) {
                try {
                    JSONObject j = new JSONObject(g[1]);
                    sha = j.optString("sha");
                    String content = new String(Base64.decode(j.optString("content").replace("\n", ""), Base64.DEFAULT), "UTF-8");
                    mergeHist(new JSONObject(content), false);
                } catch (Exception ignored) {
                }
            } else if (!"404".equals(g[0])) {
                return;
            }
            String merged;
            synchronized (this) {
                merged = histToJson().toString();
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

    // ================================================================ detail pages

    private void detail() {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = text(22, BLUE, true);
        back.setText("←");
        back.setPadding(dp(6), dp(2), dp(14), dp(2));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                open(0);
            }
        });
        head.addView(back);
        TextView title = text(18, NAVY, true);
        String[] titles = {"", "মাসের হিসাব", "বাকি টাকা কোন রেটে যাবে", "রিচার্জের হিসাব", "দিনের খরচ"};
        title.setText(titles[screen]);
        head.addView(title);
        content.addView(head);

        if (screen == 4) {
            daysScreen();
            return;
        }
        for (MeterState st : states) {
            LinearLayout c = newCard();
            LinearLayout h = new LinearLayout(this);
            h.setOrientation(LinearLayout.HORIZONTAL);
            TextView n = text(16, NAVY, true);
            n.setText(st.name + "\n" + st.cust);
            h.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView bv = text(20, Double.isNaN(st.bal) ? GRAY : colorFor(st.bal), true);
            bv.setText(Double.isNaN(st.bal) ? "—" : "৳ " + f2(st.bal));
            h.addView(bv);
            c.addView(h);
            divider(c);
            if (st.status != OK) {
                note(c, st.status == LOADING ? "তথ্য আনা হচ্ছে..." : "তথ্য আনা যায়নি। রিফ্রেশ করুন।");
                continue;
            }
            if (screen == 1) monthBody(c, st);
            else if (screen == 2) remainBody(c, st);
            else if (screen == 3) rechargeBody(c, st);
        }
        if (screen == 1) {
            LinearLayout sc = newCard();
            heading(sc, "স্ল্যাব রেট (প্রতি মাসে ০ থেকে গোনা শুরু)");
            for (int i = 0; i < LIM.length; i++) {
                row(sc, SLAB_NAME[i] + " ইউনিট", "৳ " + f2(RATE[i]) + " /ইউনিট", DARK, false);
            }
            note(sc, "এর বাইরে ডিমান্ড চার্জ, মিটার রেন্ট আর ৫% ভ্যাট আলাদা। রেয়াত ০.৫%।");
        }
    }

    private void monthBody(LinearLayout c, MeterState st) {
        if (st.dayKey == null) {
            note(c, "হিসাব জমছে। কাল থেকে দেখাবে।");
            return;
        }
        double mt = mtdTk(st);
        double mu = unitsFor(mt);
        int slab = slabIndex(mu);
        heading(c, monthName(st) + " মাস");
        row(c, "এ পর্যন্ত বিদ্যুৎ কাটা", "৳ " + f2(mt), DARK, true);
        row(c, "ব্যবহার (আনুমানিক)", f2(mu) + " ইউনিট", DARK, true);
        row(c, "এখন যে রেট চলছে", "৳ " + f2(RATE[slab]) + " /ইউনিট", BLUE, true);
        if (slab < LIM.length - 1) {
            double lo = slab == 0 ? 0 : LIM[slab - 1];
            double pct = (mu - lo) / (LIM[slab] - lo);
            View bar = new View(this);
            bar.setBackground(rounded(0xFFE3F2FD, 4));
            LinearLayout wrap = new LinearLayout(this);
            wrap.setOrientation(LinearLayout.HORIZONTAL);
            wrap.setBackground(rounded(0xFFECEFF1, 4));
            View fill = new View(this);
            fill.setBackground(rounded(BLUE, 4));
            wrap.addView(fill, new LinearLayout.LayoutParams(0, dp(8), (float) Math.max(0.02, Math.min(1, pct))));
            wrap.addView(new View(this), new LinearLayout.LayoutParams(0, dp(8), (float) Math.max(0.0, 1 - Math.max(0.02, Math.min(1, pct)))));
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(8));
            wl.topMargin = dp(6);
            wl.bottomMargin = dp(4);
            c.addView(wrap, wl);
            row(c, SLAB_NAME[slab] + " স্ল্যাবে আর বাকি", f2(LIM[slab] - mu) + " ইউনিট", DARK, false);
            row(c, "তারপর রেট হবে", "৳ " + f2(RATE[slab + 1]) + " /ইউনিট", YELLOW, false);
        }
        note(c, "মাস বদলালে গোনা আবার ০ থেকে শুরু।");
    }

    private void remainBody(LinearLayout c, MeterState st) {
        List<double[]> p = planFor(st);
        if (p.isEmpty()) {
            note(c, "ব্যালেন্স শেষ।");
            return;
        }
        double tu = 0;
        for (double[] seg : p) {
            row(c, f2(seg[0]) + " ইউনিট × ৳ " + f2(seg[1]), "৳ " + f2(seg[2]), DARK, false);
            tu += seg[0];
        }
        divider(c);
        row(c, "মোট চলবে প্রায়", f2(tu) + " ইউনিট", GREEN, true);
        DayUse d = st.dayKey == null ? null : dayUse(st, st.dayKey, true);
        if (d != null && !d.partial) {
            double avg = d.tk / d.gap;
            if (avg > 0.5) {
                row(c, "গড় খরচের হারে চলবে", "প্রায় " + bn(String.valueOf(Math.round(st.bal / avg))) + " দিন", DARK, false);
            }
        }
        note(c, isCurrentMonth(st)
                ? "এ মাসের এখন পর্যন্ত ব্যবহার ধরে হিসাব। নতুন মাসের প্রথম রিচার্জে ডিমান্ড চার্জ ও রেন্ট আগে কাটবে।"
                : "নতুন মাসে গোনা ০ থেকে শুরু ধরে হিসাব। প্রথম রিচার্জে ডিমান্ড চার্জ ও রেন্ট কাটবে।");
    }

    private void rechargeBody(LinearLayout c, MeterState st) {
        if (st.dues.length() > 0) {
            TextView d = text(13, RED, true);
            d.setText("⚠ পুরনো পোস্টপেইড বকেয়া নোটিশ: ৳ " + bn(st.dues) + "। অফিসে যোগাযোগ করুন।");
            d.setPadding(0, 0, 0, dp(6));
            c.addView(d);
        }
        if (st.rcs.isEmpty()) {
            note(c, "কোনো রিচার্জ পাওয়া যায়নি।");
            return;
        }
        int shown = Math.min(st.rcs.size(), 6);
        for (int i = 0; i < shown; i++) {
            Rc rc = st.rcs.get(i);
            if (i > 0) divider(c);
            TextView t = text(14, NAVY, true);
            t.setPadding(0, dp(i > 0 ? 10 : 2), 0, dp(4));
            t.setText(bn(rc.dateStr) + (rc.medium.length() > 0 ? "  •  " + rc.medium : ""));
            c.addView(t);
            row(c, "মোট রিচার্জ", "৳ " + f2(rc.amount), DARK, true);
            row(c, "বিদ্যুতের দাম (ব্যালেন্সে জমা)", "৳ " + f2(rc.energy), GREEN, true);
            row(c, "  এতে কত ইউনিট", f2(rc.units) + " ইউনিট", GREEN, false);
            if (rc.demand > 0) row(c, "ডিমান্ড চার্জ", "৳ " + f2(rc.demand), DARK, false);
            if (rc.rent > 0) row(c, "মিটার রেন্ট", "৳ " + f2(rc.rent), DARK, false);
            row(c, "ভ্যাট (৫%)", "৳ " + f2(rc.vat), DARK, false);
            if (rc.rebate != 0) row(c, "রেয়াত (০.৫%)", "−৳ " + f2(Math.abs(rc.rebate)), GREEN, false);
            if (rc.debt > 0) row(c, "বকেয়া/জরিমানা বাবদ কাটা", "৳ " + f2(rc.debt), RED, true);
            if (rc.pfc > 0) row(c, "পিএফসি চার্জ", "৳ " + f2(rc.pfc), DARK, false);
            if (rc.amount > 0) {
                int pct = (int) Math.round(rc.energy * 100.0 / rc.amount);
                note(c, bn(trimZeros(rc.amount)) + " টাকার মধ্যে বিদ্যুতে গেছে " + bn(String.valueOf(pct)) + "%, বাকিটা চার্জ ও ভ্যাটে।");
            }
        }
        if (st.rcs.size() > shown) note(c, "আরও পুরনো রিচার্জ সাইটে দেখা যাবে।");
        boolean fixed = false;
        for (Rc rc : st.rcs) if (rc.demand > 0 || rc.rent > 0) fixed = true;
        if (fixed) note(c, "ডিমান্ড চার্জ আর মিটার রেন্ট মাসে একবারই কাটে (মাসের প্রথম রিচার্জে)।");
    }

    // ---- calendar screen: both meters together

    private void daysScreen() {
        LinearLayout last = newCard();
        heading(last, "গতকাল");
        LinearLayout two = new LinearLayout(this);
        two.setOrientation(LinearLayout.HORIZONTAL);
        last.addView(two);
        for (int i = 0; i < states.length; i++) {
            MeterState st = states[i];
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = dp(i == 0 ? 8 : 0);
            two.addView(col, lp);
            DayUse d = st.dayKey == null ? null : dayUse(st, st.dayKey, true);
            dayColumn(col, st, d, d == null ? "" : (d.gap == 1 ? dayLabel(st.dayKey) : "গত " + bn(String.valueOf(d.gap)) + " দিনে"));
        }

        LinearLayout cal = newCard();
        heading(cal, "ক্যালেন্ডার — নীল তারিখ চাপুন");
        final LinearLayout calBox = new LinearLayout(this);
        calBox.setOrientation(LinearLayout.VERTICAL);
        cal.addView(calBox);
        if (calYear == 0) {
            Calendar c0 = Calendar.getInstance();
            try {
                for (MeterState st : states) {
                    if (st.dayKey != null) {
                        c0.setTime(kf.parse(st.dayKey));
                        break;
                    }
                }
            } catch (Exception ignored) {
            }
            calYear = c0.get(Calendar.YEAR);
            calMonth = c0.get(Calendar.MONTH);
        }
        renderCalendar(calBox);
    }

    private void dayColumn(LinearLayout col, MeterState st, DayUse d, String when) {
        TextView n = text(13, NAVY, true);
        n.setText(st.name);
        col.addView(n);
        if (when.length() > 0) cnote(col, when);
        if (d == null) {
            cnote(col, "হিসাব নেই");
            return;
        }
        crow(col, "কেটেছে", "৳ " + f2(d.tk), DARK);
        crow(col, "ইউনিট", f2(d.units), DARK);
        if (d.units > 0.001) crow(col, "রেট", "৳ " + f2(d.tk / d.units), BLUE);
        crow(col, "ব্যালেন্স", "৳ " + f2(d.bal), colorFor(d.bal));
    }

    private boolean anyData(String key) {
        for (MeterState st : states) {
            if (dayUse(st, key, false) != null) return true;
        }
        return false;
    }

    private void renderCalendar(final LinearLayout box) {
        box.removeAllViews();

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        TextView prev = text(22, BLUE, true);
        prev.setText("◀");
        prev.setPadding(dp(14), dp(6), dp(14), dp(6));
        prev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                calMonth--;
                if (calMonth < 0) {
                    calMonth = 11;
                    calYear--;
                }
                renderCalendar(box);
            }
        });
        TextView mt = text(17, DARK, true);
        mt.setText(BN_MONTHS[calMonth] + " " + bn(String.valueOf(calYear)));
        mt.setGravity(Gravity.CENTER);
        TextView next = text(22, BLUE, true);
        next.setText("▶");
        next.setPadding(dp(14), dp(6), dp(14), dp(6));
        next.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                calMonth++;
                if (calMonth > 11) {
                    calMonth = 0;
                    calYear++;
                }
                renderCalendar(box);
            }
        });
        nav.addView(prev);
        nav.addView(mt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        nav.addView(next);
        box.addView(nav);

        LinearLayout dow = new LinearLayout(this);
        dow.setOrientation(LinearLayout.HORIZONTAL);
        for (String s : BN_DOW) {
            TextView t = text(12, GRAY, true);
            t.setText(s);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(6), 0, dp(4));
            dow.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        box.addView(dow);

        Calendar first = Calendar.getInstance();
        first.clear();
        first.set(calYear, calMonth, 1);
        int lead = first.get(Calendar.DAY_OF_WEEK) - 1;
        int days = first.getActualMaximum(Calendar.DAY_OF_MONTH);
        int d = 1 - lead;
        while (d <= days) {
            LinearLayout week = new LinearLayout(this);
            week.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 7; col++, d++) {
                TextView cell = new TextView(this);
                cell.setGravity(Gravity.CENTER);
                cell.setTextSize(15);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1f);
                lp.setMargins(dp(2), dp(2), dp(2), dp(2));
                if (d >= 1 && d <= days) {
                    Calendar dc = Calendar.getInstance();
                    dc.clear();
                    dc.set(calYear, calMonth, d);
                    final String key = kf.format(dc.getTime());
                    cell.setText(bn(String.valueOf(d)));
                    boolean has = anyData(key);
                    boolean sel = key.equals(calSel);
                    if (has) {
                        cell.setTypeface(Typeface.DEFAULT_BOLD);
                        cell.setTextColor(sel ? Color.WHITE : BLUE);
                        cell.setBackground(rounded(sel ? BLUE : 0xFFE3F2FD, 12));
                        cell.setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                calSel = key;
                                renderCalendar(box);
                            }
                        });
                    } else {
                        cell.setTextColor(0xFF90A4AE);
                    }
                }
                week.addView(cell, lp);
            }
            box.addView(week);
        }

        if (calSel != null) {
            divider(box);
            TextView h = text(15, NAVY, true);
            h.setPadding(0, dp(10), 0, dp(4));
            h.setText(dayLabelFull(calSel));
            box.addView(h);
            LinearLayout two = new LinearLayout(this);
            two.setOrientation(LinearLayout.HORIZONTAL);
            box.addView(two);
            for (int i = 0; i < states.length; i++) {
                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.rightMargin = dp(i == 0 ? 8 : 0);
                two.addView(col, lp);
                dayColumn(col, states[i], dayUse(states[i], calSel, false), "");
            }
        } else {
            note(box, "নীল রঙের তারিখে হিসাব আছে। সেটা চাপুন।");
        }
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
