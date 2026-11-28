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
import android.widget.Button;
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

    static final double RED_BELOW = 100;
    static final double ORANGE_BELOW = 250;

    // Residential LT-A slabs (monthly units) and rates in Tk/unit, from June 2026
    static final double[] LIM = {50, 75, 200, 300, 400, 600, Double.MAX_VALUE};
    static final double[] RATE = {4.63, 5.26, 8.50, 9.10, 9.62, 15.01, 17.35};
    static final String[] SLAB_NAME = {"০–৫০", "৫১–৭৫", "৭৬–২০০", "২০১–৩০০", "৩০১–৪০০", "৪০১–৬০০", "৬০০+"};
    static final String[] BN_MONTHS = {"জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
            "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"};
    static final String[] BN_DOW = {"র", "সো", "ম", "বু", "বৃ", "শু", "শ"};

    private static final int GREEN = 0xFF2E7D32;
    private static final int ORANGE = 0xFFEF6C00;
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
    private LinearLayout[] cardViews;
    private TextView[] cardBal, cardStatus;
    private LinearLayout detailBox;
    private TextView refreshBtn, totalBal, totalSub;
    private int selected = 0;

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
        cardViews = new LinearLayout[METERS.length];
        cardBal = new TextView[METERS.length];
        cardStatus = new TextView[METERS.length];
        for (int i = 0; i < METERS.length; i++) {
            states[i] = new MeterState();
            states[i].name = METERS[i][0];
            states[i].cust = METERS[i][1];
        }

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFFF4F6F8);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(16), dp(14), dp(28));
        sv.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // header
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("⚡ বিদ্যুৎ ব্যালেন্স");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(NAVY);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        refreshBtn = new TextView(this);
        refreshBtn.setText("⟳ রিফ্রেশ");
        refreshBtn.setTextSize(14);
        refreshBtn.setTextColor(Color.WHITE);
        refreshBtn.setTypeface(Typeface.DEFAULT_BOLD);
        refreshBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        refreshBtn.setBackground(rounded(BLUE, 18));
        refreshBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!busy) loadAll();
            }
        });
        head.addView(refreshBtn);
        root.addView(head);

        // combined total card (top)
        LinearLayout tot = new LinearLayout(this);
        tot.setOrientation(LinearLayout.VERTICAL);
        tot.setGravity(Gravity.CENTER_HORIZONTAL);
        tot.setPadding(dp(12), dp(14), dp(12), dp(14));
        tot.setBackground(rounded(NAVY, 18));
        TextView tl = text(13, 0xFFC5CAE9, false);
        tl.setText("দুই মিটার মিলিয়ে মোট ব্যালেন্স");
        tot.addView(tl);
        totalBal = text(30, Color.WHITE, true);
        totalBal.setText("...");
        tot.addView(totalBal);
        totalSub = text(12, 0xFFC5CAE9, false);
        totalSub.setGravity(Gravity.CENTER);
        tot.addView(totalSub);
        LinearLayout.LayoutParams totLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        totLp.topMargin = dp(12);
        root.addView(tot, totLp);

        // two meter cards side by side
        LinearLayout cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams cardsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardsLp.topMargin = dp(12);
        root.addView(cards, cardsLp);
        for (int i = 0; i < METERS.length; i++) {
            final int idx = i;
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            c.setPadding(dp(8), dp(14), dp(8), dp(14));
            TextView n = text(16, DARK, true);
            n.setText(states[i].name);
            n.setGravity(Gravity.CENTER);
            c.addView(n);
            TextView cn = text(13, GRAY, false);
            cn.setText(states[i].cust);
            cn.setGravity(Gravity.CENTER);
            c.addView(cn);
            TextView b = text(24, 0xFF607D8B, true);
            b.setText("...");
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, dp(8), 0, 0);
            c.addView(b);
            TextView s = text(12, GRAY, true);
            s.setGravity(Gravity.CENTER);
            c.addView(s);
            c.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    select(idx);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = dp(i == 0 ? 0 : 6);
            lp.rightMargin = dp(i == METERS.length - 1 ? 0 : 6);
            cards.addView(c, lp);
            cardViews[i] = c;
            cardBal[i] = b;
            cardStatus[i] = s;
        }
        styleCards();

        detailBox = new LinearLayout(this);
        detailBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(detailBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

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
        root.addView(web, new LinearLayout.LayoutParams(1, 1));

        setContentView(sv);
        renderDetail();
        loadAll();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!busy && lastLoad > 0 && System.currentTimeMillis() - lastLoad > 10 * 60 * 1000L) {
            loadAll();
        }
    }

    private void select(int i) {
        selected = i;
        calSel = null;
        calYear = 0;
        styleCards();
        renderDetail();
    }

    private void styleCards() {
        for (int i = 0; i < cardViews.length; i++) {
            GradientDrawable g = rounded(Color.WHITE, 18);
            if (i == selected) g.setStroke(dp(3), BLUE);
            else g.setStroke(dp(1), 0xFFCFD8DC);
            cardViews[i].setBackground(g);
        }
    }

    private void updateTotal() {
        double sum = 0, mtd = 0, yTk = 0;
        boolean any = false, yAny = false;
        for (MeterState st : states) {
            if (st.status == OK && !Double.isNaN(st.bal)) {
                sum += st.bal;
                any = true;
                if (st.dayKey != null) {
                    TreeMap<String, double[]> h = hist.get(st.cust);
                    if (h != null && h.get(st.dayKey) != null) {
                        mtd += Math.max(0, h.get(st.dayKey)[0] - baseL(st, st.dayKey));
                    }
                    DayUse d = dayUse(st, st.dayKey, false);
                    if (d != null) {
                        yTk += d.tk;
                        yAny = true;
                    }
                }
            }
        }
        if (!any) {
            totalBal.setText("...");
            totalSub.setText("");
            return;
        }
        totalBal.setText("৳ " + f2(sum));
        totalBal.setTextColor(sum < RED_BELOW ? 0xFFFF8A80 : Color.WHITE);
        String sub = "এ মাসে মোট কেটেছে ৳ " + f2(mtd) + " (প্রায় " + f2(unitsFor(mtd)) + " ইউনিট, আলাদা আলাদা হিসাবে মিলিয়ে: "
                + f2(sumUnits()) + ")";
        sub = "এ মাসে দুই মিটারে মোট কেটেছে ৳ " + f2(mtd) + " • প্রায় " + f2(sumUnits()) + " ইউনিট";
        if (yAny) sub += "\nগতকাল মোট ৳ " + f2(yTk);
        totalSub.setText(sub);
    }

    private double sumUnits() {
        double u = 0;
        for (MeterState st : states) {
            if (st.status == OK && st.dayKey != null) {
                TreeMap<String, double[]> h = hist.get(st.cust);
                if (h != null && h.get(st.dayKey) != null) {
                    u += unitsFor(Math.max(0, h.get(st.dayKey)[0] - baseL(st, st.dayKey)));
                }
            }
        }
        return u;
    }

    private void updateCard(int i) {
        updateTotal();
        MeterState st = states[i];
        if (st.status == LOADING) {
            cardBal[i].setText("...");
            cardBal[i].setTextColor(0xFF607D8B);
            cardStatus[i].setText("লোড হচ্ছে");
            cardStatus[i].setTextColor(GRAY);
        } else if (st.status == ERROR) {
            cardBal[i].setText("—");
            cardBal[i].setTextColor(0xFF607D8B);
            cardStatus[i].setText("আনা যায়নি");
            cardStatus[i].setTextColor(RED);
        } else if (Double.isNaN(st.bal)) {
            cardBal[i].setText("—");
            cardBal[i].setTextColor(0xFF607D8B);
            cardStatus[i].setText("এখনো আপডেট হয়নি");
            cardStatus[i].setTextColor(GRAY);
        } else {
            int color = colorFor(st.bal);
            cardBal[i].setText("৳ " + f2(st.bal));
            cardBal[i].setTextColor(color);
            cardStatus[i].setText(statusFor(st.bal));
            cardStatus[i].setTextColor(color);
        }
    }

    static int colorFor(double bal) {
        return bal < RED_BELOW ? RED : (bal < ORANGE_BELOW ? ORANGE : GREEN);
    }

    static String statusFor(double bal) {
        return bal < RED_BELOW ? "এখনই রিচার্জ দিন" : (bal < ORANGE_BELOW ? "শীঘ্রই রিচার্জ দিন" : "ব্যালেন্স ঠিক আছে");
    }

    // ================================================================ loading queue

    private void loadAll() {
        busy = true;
        lastLoad = System.currentTimeMillis();
        refreshBtn.setAlpha(0.5f);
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
            refreshBtn.setAlpha(1f);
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
        if (idx == selected) renderDetail();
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
        if (idx == selected) renderDetail();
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

    // ================================================================ detail UI

    private void renderDetail() {
        detailBox.removeAllViews();
        MeterState st = states[selected];
        if (st.status == LOADING) {
            TextView t = text(16, GRAY, false);
            t.setText("তথ্য আনা হচ্ছে... একটু অপেক্ষা করুন");
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(28), 0, 0);
            detailBox.addView(t);
            return;
        }
        if (st.status == ERROR) {
            TextView t = text(16, RED, true);
            t.setText("তথ্য আনা যায়নি। ইন্টারনেট আছে কিনা দেখে ⟳ রিফ্রেশ চাপুন।");
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(28), 0, 0);
            detailBox.addView(t);
            return;
        }
        buildDetails(st);
    }

    private void buildDetails(MeterState st) {
        // balance timestamp note
        TextView upd = text(12, GRAY, false);
        upd.setGravity(Gravity.CENTER);
        upd.setPadding(0, dp(12), 0, 0);
        upd.setText((st.asOf.length() > 0 ? "ব্যালেন্স আপডেট: " + bn(st.asOf) + "\n" : "")
                + "সাইটে ব্যালেন্স দিনে একবার, রাত ১২টায় আপডেট হয়। এখনকার আসল ব্যালেন্স মিটারের স্ক্রিনে দেখুন।");
        detailBox.addView(upd);

        // dues
        if (st.dues.length() > 0) {
            LinearLayout dc = newCard();
            TextView d = text(15, RED, true);
            d.setText("⚠ পুরনো পোস্টপেইড বকেয়া নোটিশ আছে: ৳ " + bn(st.dues)
                    + "\nঅফিসে যোগাযোগ করুন। বকেয়া ঠিক না হলে পরের রিচার্জ থেকে কাটতে পারে।");
            dc.addView(d);
        }

        int curSlab = -1;
        if (st.dayKey != null && !Double.isNaN(st.bal)) {
            double[] cur = hist.get(st.cust).get(st.dayKey);
            double mtdTk = Math.max(0, cur[0] - baseL(st, st.dayKey));
            double mtdUnits = unitsFor(mtdTk);
            curSlab = slabIndex(mtdUnits);
            Calendar cons = Calendar.getInstance();
            try {
                cons.setTime(kf.parse(st.dayKey));
            } catch (Exception ignored) {
            }
            int m = cons.get(Calendar.MONTH), y = cons.get(Calendar.YEAR);

            // this month
            LinearLayout c = newCard();
            heading(c, BN_MONTHS[m] + " মাসের হিসাব");
            row(c, "এ পর্যন্ত বিদ্যুৎ কাটা", "৳ " + f2(mtdTk), DARK, true);
            row(c, "ব্যবহার (আনুমানিক)", f2(mtdUnits) + " ইউনিট", DARK, true);
            row(c, "এখন যে রেট চলছে", "৳ " + f2(RATE[curSlab]) + " /ইউনিট", BLUE, true);
            if (curSlab < LIM.length - 1) {
                row(c, "এই স্ল্যাবে আর বাকি", f2(LIM[curSlab] - mtdUnits) + " ইউনিট", DARK, false);
                row(c, "তারপর রেট হবে", "৳ " + f2(RATE[curSlab + 1]) + " /ইউনিট", ORANGE, false);
            }
            note(c, "স্ল্যাব " + SLAB_NAME[curSlab] + " ইউনিট। মাস বদলালে গোনা আবার ০ থেকে শুরু।");

            // what the remaining balance buys
            Calendar now = Calendar.getInstance();
            boolean sameMonth = now.get(Calendar.YEAR) == y && now.get(Calendar.MONTH) == m;
            List<double[]> p = plan(sameMonth ? mtdUnits : 0, st.bal);
            if (!p.isEmpty()) {
                LinearLayout e = newCard();
                heading(e, "বাকি ৳ " + f2(st.bal) + " কোন রেটে যাবে");
                double totalUnits = 0;
                for (double[] seg : p) {
                    row(e, f2(seg[0]) + " ইউনিট × ৳ " + f2(seg[1]), "৳ " + f2(seg[2]), DARK, false);
                    totalUnits += seg[0];
                }
                divider(e);
                row(e, "মোট চলবে প্রায়", f2(totalUnits) + " ইউনিট", GREEN, true);
                note(e, sameMonth
                        ? "এই মাসের এখন পর্যন্ত ব্যবহার ধরে হিসাব। নতুন মাসের প্রথম রিচার্জে ডিমান্ড চার্জ ও রেন্ট কাটবে।"
                        : "নতুন মাসে গোনা ০ থেকে শুরু ধরে হিসাব। প্রথম রিচার্জে ডিমান্ড চার্জ ও রেন্ট কাটবে।");
            }
        }

        // recharge breakdown
        if (!st.rcs.isEmpty()) {
            LinearLayout c = newCard();
            heading(c, "রিচার্জের হিসাব — প্রতিটা টাকা কোথায় গেছে");
            int shown = Math.min(st.rcs.size(), 6);
            for (int i = 0; i < shown; i++) {
                Rc rc = st.rcs.get(i);
                if (i > 0) divider(c);
                TextView t = text(15, NAVY, true);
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
                    note(c, bn(trimZeros(rc.amount)) + " টাকার মধ্যে বিদ্যুতে গেছে "
                            + bn(String.valueOf(pct)) + "%, বাকিটা চার্জ ও ভ্যাটে।");
                }
            }
            if (st.rcs.size() > shown) note(c, "আরও পুরনো রিচার্জ সাইটে দেখা যাবে।");
            boolean fixed = false;
            for (Rc rc : st.rcs) if (rc.demand > 0 || rc.rent > 0) fixed = true;
            if (fixed) note(c, "ডিমান্ড চার্জ আর মিটার রেন্ট মাসে একবারই কাটে (মাসের প্রথম রিচার্জে)। তাই ওই রিচার্জে ইউনিট কম মেলে।");
        }

        // slab chart
        LinearLayout sc = newCard();
        heading(sc, "স্ল্যাব রেট (প্রতি মাসে ০ থেকে গোনা শুরু)");
        for (int i = 0; i < LIM.length; i++) {
            boolean cur = (i == curSlab);
            row(sc, (cur ? "▶ " : "") + SLAB_NAME[i] + " ইউনিট", "৳ " + f2(RATE[i]) + " /ইউনিট",
                    cur ? BLUE : DARK, cur);
        }
        note(sc, "এর বাইরে ডিমান্ড চার্জ, মিটার রেন্ট আর ৫% ভ্যাট আলাদা। রেয়াত ০.৫%।");

        // ---- daily usage (always last)
        LinearLayout dcard = newCard();
        heading(dcard, "প্রতিদিনের খরচ");
        DayUse last = st.dayKey == null ? null : dayUse(st, st.dayKey, true);
        if (last != null) {
            String label = dayLabel(st.dayKey);
            TextView h2 = text(14, DARK, true);
            h2.setText(last.gap == 1 ? "গতকাল (" + label + ")" + (last.partial ? " — রিচার্জের পর থেকে" : "")
                    : "গত " + bn(String.valueOf(last.gap)) + " দিনে (শেষ দিন " + label + ")");
            dcard.addView(h2);
            row(dcard, "ব্যালেন্স থেকে কেটেছে", "৳ " + f2(last.tk), DARK, true);
            row(dcard, "ব্যবহার (আনুমানিক)", f2(last.units) + " ইউনিট", DARK, true);
            if (last.units > 0.001) {
                row(dcard, "ধরা রেট (গড়)", "৳ " + f2(last.tk / last.units) + " /ইউনিট", BLUE, false);
            }
            if (last.gap > 1) row(dcard, "গড় প্রতিদিন", "৳ " + f2(last.tk / last.gap), DARK, false);
            if (!last.partial) {
                double avgDaily = last.tk / last.gap;
                if (avgDaily > 0.5 && !Double.isNaN(st.bal)) {
                    row(dcard, "এই হারে ব্যালেন্সে চলবে", "প্রায় " + bn(String.valueOf(Math.round(st.bal / avgDaily))) + " দিন", GREEN, true);
                }
            } else {
                note(dcard, "আজ প্রথম হিসাব। কাল থেকে পুরো দিনের খরচ দেখাবে।");
            }
        } else {
            note(dcard, "অ্যাপ প্রতিবার ব্যালেন্স মনে রাখে। কাল আবার খুললে আগের দিন কত টাকা, কত ইউনিট, কোন রেটে কেটেছে দেখাবে।");
        }

        // calendar
        LinearLayout cal = newCard();
        heading(cal, "ক্যালেন্ডার — তারিখ চাপলে সেই দিনের হিসাব");
        final LinearLayout calBox = new LinearLayout(this);
        calBox.setOrientation(LinearLayout.VERTICAL);
        cal.addView(calBox);
        if (calYear == 0) {
            Calendar c0 = Calendar.getInstance();
            try {
                if (st.dayKey != null) c0.setTime(kf.parse(st.dayKey));
            } catch (Exception ignored) {
            }
            calYear = c0.get(Calendar.YEAR);
            calMonth = c0.get(Calendar.MONTH);
        }
        renderCalendar(calBox, st);
    }

    private void renderCalendar(final LinearLayout box, final MeterState st) {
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
                renderCalendar(box, st);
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
                renderCalendar(box, st);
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
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1f);
                lp.setMargins(dp(2), dp(2), dp(2), dp(2));
                if (d >= 1 && d <= days) {
                    Calendar dc = Calendar.getInstance();
                    dc.clear();
                    dc.set(calYear, calMonth, d);
                    final String key = kf.format(dc.getTime());
                    cell.setText(bn(String.valueOf(d)));
                    boolean has = dayUse(st, key, false) != null;
                    boolean sel = key.equals(calSel);
                    if (has) {
                        cell.setTypeface(Typeface.DEFAULT_BOLD);
                        cell.setTextColor(sel ? Color.WHITE : BLUE);
                        cell.setBackground(rounded(sel ? BLUE : 0xFFE3F2FD, 12));
                        cell.setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                calSel = key;
                                renderCalendar(box, st);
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
            DayUse u = dayUse(st, calSel, false);
            if (u != null) {
                divider(box);
                TextView h = text(15, NAVY, true);
                h.setPadding(0, dp(10), 0, dp(4));
                h.setText(dayLabelFull(calSel));
                box.addView(h);
                row(box, "ব্যালেন্স থেকে কেটেছে", "৳ " + f2(u.tk), DARK, true);
                row(box, "ব্যবহার (আনুমানিক)", f2(u.units) + " ইউনিট", DARK, true);
                if (u.units > 0.001) row(box, "ধরা রেট (গড়)", "৳ " + f2(u.tk / u.units) + " /ইউনিট", BLUE, false);
                row(box, "ওই দিন পর্যন্ত মাসের ব্যবহার", f2(u.mtdUnits) + " ইউনিট", DARK, false);
                row(box, "দিন শেষে ব্যালেন্স", "৳ " + f2(u.bal), GREEN, false);
                if (u.partial) note(box, "এটা রিচার্জের পরের আংশিক দিন।");
            }
        } else {
            note(box, "নীল রঙের তারিখে হিসাব আছে। সেটা চাপুন।");
        }
    }

    // ================================================================ view helpers

    private LinearLayout newCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(rounded(Color.WHITE, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        detailBox.addView(c, lp);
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

    private TextView text(int sp, int color, boolean bold) {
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
