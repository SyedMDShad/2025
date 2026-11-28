package bd.nesco.balance;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * NESCO prepaid balance checker for elders: one tap per meter, no typing.
 * A hidden WebView opens the public NESCO panel, fills the consumer number,
 * submits the form and reads the balance and recharge history back.
 * Daily usage is worked out from balance snapshots the app keeps on the phone.
 */
public class MainActivity extends Activity {

    static final String PANEL_URL = "https://customer.nesco.gov.bd/pre/panel";

    // { button text, consumer number, meter number } -- edit here to add or rename meters
    static final String[][] METERS = {
            {"আব্বুর মিটার", "21004406", "32021047176"},
            {"সায়াদের মিটার", "21902119", "32021058659"},
    };

    static final double RED_BELOW = 100;
    static final double ORANGE_BELOW = 250;

    // Residential LT-A slabs (monthly units) and rates in Tk/unit, from June 2026
    static final double[] LIM = {50, 75, 200, 300, 400, 600, Double.MAX_VALUE};
    static final double[] RATE = {4.63, 5.26, 8.50, 9.10, 9.62, 15.01, 17.35};
    static final String[] SLAB_NAME = {"০–৫০", "৫১–৭৫", "৭৬–২০০", "২০১–৩০০", "৩০১–৪০০", "৪০১–৬০০", "৬০০+"};
    static final String[] BN_MONTHS = {"জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
            "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"};

    private static final int GREEN = 0xFF2E7D32;
    private static final int ORANGE = 0xFFEF6C00;
    private static final int RED = 0xFFC62828;
    private static final int BLUE = 0xFF1565C0;
    private static final int NAVY = 0xFF1A237E;
    private static final int GRAY = 0xFF546E7A;
    private static final int DARK = 0xFF263238;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView web;
    private Button[] buttons;
    private LinearLayout resultBox;
    private TextView tvMsg;
    private ProgressBar bar;
    private SharedPreferences prefs;

    private String pendingCust = null;
    private String pendingName = null;
    private String pendingMeterNo = null;
    private boolean submitted = false;

    private final Runnable timeout = new Runnable() {
        @Override
        public void run() {
            if (pendingCust != null) {
                finishLoading();
                showMessage("তথ্য আনা যায়নি। ইন্টারনেট আছে কিনা দেখে আবার বাটন চাপুন।");
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("nesco", MODE_PRIVATE);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFFF4F6F8);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(20), dp(16), dp(28));
        sv.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("⚡ বিদ্যুৎ ব্যালেন্স");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(NAVY);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("মিটারের বাটন চাপুন");
        sub.setTextSize(13);
        sub.setTextColor(GRAY);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(2), 0, dp(2));
        root.addView(sub);

        buttons = new Button[METERS.length];
        for (int i = 0; i < METERS.length; i++) {
            final String name = METERS[i][0];
            final String cust = METERS[i][1];
            final String meterNo = METERS[i][2];
            Button b = new Button(this);
            b.setText(name);
            b.setTextSize(24);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setTextColor(Color.WHITE);
            b.setAllCaps(false);
            b.setBackground(rounded(BLUE, 22));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(92));
            lp.topMargin = dp(12);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startCheck(name, cust, meterNo);
                }
            });
            root.addView(b, lp);
            buttons[i] = b;
        }

        bar = new ProgressBar(this);
        bar.setVisibility(View.GONE);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.gravity = Gravity.CENTER_HORIZONTAL;
        barLp.topMargin = dp(20);
        root.addView(bar, barLp);

        tvMsg = new TextView(this);
        tvMsg.setTextSize(18);
        tvMsg.setTextColor(0xFF37474F);
        tvMsg.setGravity(Gravity.CENTER);
        tvMsg.setPadding(0, dp(16), 0, 0);
        tvMsg.setVisibility(View.GONE);
        root.addView(tvMsg);

        resultBox = new LinearLayout(this);
        resultBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(resultBox, new LinearLayout.LayoutParams(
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
                if (request.isForMainFrame() && pendingCust != null) {
                    finishLoading();
                    showMessage("ইন্টারনেট চালু আছে কিনা দেখুন, তারপর আবার বাটন চাপুন।");
                }
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(1, 1));

        setContentView(sv);
    }

    // ---------------------------------------------------------------- loading

    private void startCheck(String name, String cust, String meterNo) {
        pendingCust = cust;
        pendingName = name;
        pendingMeterNo = meterNo;
        submitted = false;
        resultBox.removeAllViews();
        tvMsg.setText("ব্যালেন্স দেখা হচ্ছে... একটু অপেক্ষা করুন");
        tvMsg.setVisibility(View.VISIBLE);
        bar.setVisibility(View.VISIBLE);
        for (Button b : buttons) b.setEnabled(false);
        handler.removeCallbacks(timeout);
        handler.postDelayed(timeout, 35000);
        web.loadUrl(PANEL_URL);
    }

    private void finishLoading() {
        handler.removeCallbacks(timeout);
        pendingCust = null;
        bar.setVisibility(View.GONE);
        for (Button b : buttons) b.setEnabled(true);
    }

    private void showMessage(String m) {
        resultBox.removeAllViews();
        tvMsg.setText(m);
        tvMsg.setVisibility(View.VISIBLE);
    }

    private void onPage(final WebView view) {
        final String cust = pendingCust;
        if (cust == null) return;
        String js;
        try {
            js = asset("read.js").replace("__CUST__", cust);
        } catch (IOException e) {
            finishLoading();
            showMessage("অ্যাপে সমস্যা হয়েছে।");
            return;
        }
        view.evaluateJavascript(js, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                handleRead(view, cust, value);
            }
        });
    }

    private void handleRead(WebView view, String cust, String raw) {
        if (pendingCust == null || !pendingCust.equals(cust) || raw == null) return;
        try {
            Object v = new JSONTokener(raw).nextValue();
            JSONObject o = new JSONObject(String.valueOf(v));
            String state = o.optString("state");
            if ("result".equals(state)) {
                String name = pendingName;
                String meterNo = pendingMeterNo;
                finishLoading();
                showResult(name, cust, meterNo, o);
            } else if ("form".equals(state) && !submitted) {
                submitted = true;
                view.evaluateJavascript(asset("submit.js").replace("__CUST__", cust), null);
            }
            // otherwise: still loading, wait for the next page event or the timeout
        } catch (Exception e) {
            // ignore, the timeout will report a failure
        }
    }

    // ---------------------------------------------------------------- tariff math

    /** Total energy cost for a month's cumulative units. */
    static double costFor(double units) {
        double cost = 0, lo = 0;
        for (int i = 0; i < LIM.length; i++) {
            double hi = Math.min(units, LIM[i]);
            if (hi > lo) cost += (hi - lo) * RATE[i];
            lo = LIM[i];
            if (units <= LIM[i]) break;
        }
        return cost;
    }

    /** Units a month's cumulative energy cost corresponds to. */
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

    /** How a balance would be spent from u0 units onward: rows of {units, rate, cost}. */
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

    // ---------------------------------------------------------------- result UI

    private static class Rc {
        double rent, demand, pfc, vat, debt, rebate, energy, amount, units;
        String medium, dateStr;
        long time;
    }

    private void showResult(String name, String cust, String meterNo, JSONObject o) {
        resultBox.removeAllViews();
        tvMsg.setVisibility(View.GONE);

        String balStr = o.optString("balance", "").replace(",", "").trim();
        String asOf = o.optString("asOf", "");
        String dues = o.optString("dues", "");

        double bal = Double.NaN;
        if (balStr.length() > 0) {
            try {
                bal = Double.parseDouble(balStr);
            } catch (NumberFormatException ignored) {
            }
        }
        Date asOfDate = parseAsOf(asOf);

        List<Rc> rcs = new ArrayList<Rc>();
        JSONArray arr = o.optJSONArray("recharges");
        double totalCredit = 0;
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
                totalCredit += rc.energy;
                rcs.add(rc);
            }
        }
        Collections.sort(rcs, new Comparator<Rc>() {
            @Override
            public int compare(Rc a, Rc b) {
                return a.time < b.time ? 1 : (a.time > b.time ? -1 : 0);
            }
        });

        // ---- hero card: who, ids, balance
        LinearLayout hero = newCard();
        TextView tvName = text(22, DARK, true);
        tvName.setGravity(Gravity.CENTER);
        tvName.setText(name);
        hero.addView(tvName);

        TextView tvIds = text(13, GRAY, false);
        tvIds.setGravity(Gravity.CENTER);
        tvIds.setPadding(0, dp(4), 0, 0);
        tvIds.setText("কনজ্যুমার নং " + bn(cust) + "  •  মিটার নং " + bn(meterNo));
        hero.addView(tvIds);

        TextView tvBal = text(48, GREEN, true);
        tvBal.setGravity(Gravity.CENTER);
        tvBal.setPadding(0, dp(10), 0, dp(2));
        hero.addView(tvBal);
        TextView tvStatus = text(22, GREEN, true);
        tvStatus.setGravity(Gravity.CENTER);
        hero.addView(tvStatus);

        if (Double.isNaN(bal)) {
            tvBal.setText("—");
            tvBal.setTextColor(0xFF607D8B);
            tvStatus.setText("ব্যালেন্স এখনো আপডেট হয়নি");
            tvStatus.setTextColor(0xFF607D8B);
        } else {
            int color;
            String status;
            if (bal < RED_BELOW) {
                color = RED;
                status = "এখনই রিচার্জ দিন";
            } else if (bal < ORANGE_BELOW) {
                color = ORANGE;
                status = "শীঘ্রই রিচার্জ দিন";
            } else {
                color = GREEN;
                status = "ব্যালেন্স ঠিক আছে";
            }
            tvBal.setText("৳ " + f2(bal));
            tvBal.setTextColor(color);
            tvStatus.setText(status);
            tvStatus.setTextColor(color);
        }

        String upd = asOf.length() > 0 ? "ব্যালেন্স আপডেট: " + bn(asOf) + "\n" : "";
        TextView tvUpd = text(12, GRAY, false);
        tvUpd.setGravity(Gravity.CENTER);
        tvUpd.setPadding(0, dp(10), 0, 0);
        tvUpd.setText(upd + "সাইটে ব্যালেন্স দিনে একবার, রাত ১২টায় আপডেট হয়। এখনকার আসল ব্যালেন্স মিটারের স্ক্রিনে দেখুন।");
        hero.addView(tvUpd);

        // ---- usage analytics (needs balance and its timestamp)
        int curSlab = -1;
        if (!Double.isNaN(bal) && asOfDate != null) {
            curSlab = analytics(bal, asOfDate, rcs, totalCredit, cust);
        }

        // ---- recharge breakdown
        if (!rcs.isEmpty()) {
            LinearLayout c = newCard();
            heading(c, "রিচার্জের হিসাব — প্রতিটা টাকা কোথায় গেছে");
            int shown = Math.min(rcs.size(), 6);
            for (int i = 0; i < shown; i++) {
                Rc rc = rcs.get(i);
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
            if (rcs.size() > shown) note(c, "আরও পুরনো রিচার্জ সাইটে দেখা যাবে।");
            boolean fixed = false;
            for (Rc rc : rcs) if (rc.demand > 0 || rc.rent > 0) fixed = true;
            if (fixed) note(c, "ডিমান্ড চার্জ আর মিটার রেন্ট মাসে একবারই কাটে (মাসের প্রথম রিচার্জে)। তাই ওই রিচার্জে ইউনিট কম মেলে।");
        }

        // ---- slab chart
        LinearLayout sc = newCard();
        heading(sc, "স্ল্যাব রেট (প্রতি মাসে ০ থেকে গোনা শুরু)");
        for (int i = 0; i < LIM.length; i++) {
            boolean cur = (i == curSlab);
            row(sc, (cur ? "▶ " : "") + SLAB_NAME[i] + " ইউনিট", "৳ " + f2(RATE[i]) + " /ইউনিট",
                    cur ? BLUE : DARK, cur);
        }
        note(sc, "এর বাইরে ডিমান্ড চার্জ, মিটার রেন্ট আর ৫% ভ্যাট আলাদা। রেয়াত ০.৫%।");

        // ---- dues
        if (dues.length() > 0) {
            LinearLayout dc = newCard();
            TextView d = text(15, RED, true);
            d.setText("⚠ পুরনো পোস্টপেইড বকেয়া নোটিশ আছে: ৳ " + bn(dues) + "\nঅফিসে যোগাযোগ করুন। বকেয়া ঠিক না হলে পরের রিচার্জ থেকে কাটতে পারে।");
            dc.addView(d);
        }
    }

    /** Builds the monthly / yesterday / projection cards. Returns the current slab index. */
    private int analytics(double bal, Date asOfDate, List<Rc> rcs, double totalCredit, String cust) {
        double L = totalCredit - bal; // total energy cost consumed since the first recharge
        SimpleDateFormat kf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        String curKey = kf.format(asOfDate);

        JSONObject snaps;
        try {
            snaps = new JSONObject(prefs.getString("snap_" + cust, "{}"));
        } catch (Exception e) {
            snaps = new JSONObject();
        }

        // previous snapshot (before today's)
        String prevKey = null;
        Iterator<String> it = snaps.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (k.compareTo(curKey) < 0 && (prevKey == null || k.compareTo(prevKey) > 0)) prevKey = k;
        }

        // month the balance belongs to = month of the day just before the timestamp
        Calendar cons = Calendar.getInstance();
        cons.setTime(new Date(asOfDate.getTime() - 1));
        int y = cons.get(Calendar.YEAR), m = cons.get(Calendar.MONTH);
        Calendar ms = Calendar.getInstance();
        ms.clear();
        ms.set(y, m, 1);
        String msKey = kf.format(ms.getTime());

        long firstRc = rcs.isEmpty() ? Long.MAX_VALUE : rcs.get(rcs.size() - 1).time;

        String baseKey = null;
        it = snaps.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (k.compareTo(msKey) <= 0 && (baseKey == null || k.compareTo(baseKey) > 0)) baseKey = k;
        }
        double baseL = 0;
        if (baseKey != null) baseL = snaps.optDouble(baseKey, 0);

        double mtdTk = Math.max(0, L - baseL);
        double mtdUnits = unitsFor(mtdTk);
        int slab = slabIndex(mtdUnits);

        // yesterday / since last check
        boolean havePrev = false, partial = false;
        double prevL = 0;
        int gapDays = 1;
        if (prevKey != null) {
            try {
                Date pd = kf.parse(prevKey);
                Date cd = kf.parse(curKey);
                gapDays = (int) Math.max(1, Math.round((cd.getTime() - pd.getTime()) / 86400000.0));
                prevL = snaps.optDouble(prevKey, 0);
                havePrev = true;
            } catch (Exception ignored) {
            }
        } else if (firstRc >= asOfDate.getTime() - 86400000L) {
            havePrev = true;
            partial = true;
            prevL = 0;
            gapDays = 1;
        }

        // save today's snapshot
        try {
            snaps.put(curKey, L);
            if (snaps.length() > 150) {
                String oldest = null;
                Iterator<String> it2 = snaps.keys();
                while (it2.hasNext()) {
                    String k = it2.next();
                    if (oldest == null || k.compareTo(oldest) < 0) oldest = k;
                }
                if (oldest != null) snaps.remove(oldest);
            }
            prefs.edit().putString("snap_" + cust, snaps.toString()).apply();
        } catch (Exception ignored) {
        }

        String monthName = BN_MONTHS[m];

        // ---- this month
        LinearLayout c = newCard();
        heading(c, monthName + " মাসের হিসাব");
        row(c, "এ পর্যন্ত বিদ্যুৎ কাটা", "৳ " + f2(mtdTk), DARK, true);
        row(c, "ব্যবহার (আনুমানিক)", f2(mtdUnits) + " ইউনিট", DARK, true);
        row(c, "এখন যে রেট চলছে", "৳ " + f2(RATE[slab]) + " /ইউনিট", BLUE, true);
        if (slab < LIM.length - 1) {
            double left = LIM[slab] - mtdUnits;
            row(c, "এই স্ল্যাবে আর বাকি", f2(left) + " ইউনিট", DARK, false);
            row(c, "তারপর রেট হবে", "৳ " + f2(RATE[slab + 1]) + " /ইউনিট", ORANGE, false);
        }
        note(c, "স্ল্যাব " + SLAB_NAME[slab] + " ইউনিট। মাস বদলালে গোনা আবার ০ থেকে শুরু।");

        // ---- yesterday
        if (havePrev) {
            double dayTk = L - prevL;
            if (dayTk >= -0.01) {
                dayTk = Math.max(0, dayTk);
                double uNow = unitsFor(mtdTk);
                double uBefore = unitsFor(Math.max(0, mtdTk - dayTk));
                double dayUnits = Math.max(0, uNow - uBefore);

                LinearLayout d = newCard();
                Calendar dc = Calendar.getInstance();
                dc.setTime(new Date(asOfDate.getTime() - 1));
                String dayLabel = bn(String.valueOf(dc.get(Calendar.DAY_OF_MONTH))) + " " + BN_MONTHS[dc.get(Calendar.MONTH)];
                if (gapDays == 1) {
                    heading(d, "গতকালের খরচ (" + dayLabel + ")" + (partial ? " — রিচার্জের পর থেকে" : ""));
                } else {
                    heading(d, "গত " + bn(String.valueOf(gapDays)) + " দিনের খরচ (শেষ দিন " + dayLabel + ")");
                }
                row(d, "ব্যালেন্স থেকে কেটেছে", "৳ " + f2(dayTk), DARK, true);
                row(d, "ব্যবহার (আনুমানিক)", f2(dayUnits) + " ইউনিট", DARK, true);
                if (dayUnits > 0.001) {
                    row(d, "ধরা রেট (গড়)", "৳ " + f2(dayTk / dayUnits) + " /ইউনিট", BLUE, false);
                }
                if (gapDays > 1) {
                    row(d, "গড় প্রতিদিন", "৳ " + f2(dayTk / gapDays), DARK, false);
                }
                if (!partial) {
                    double avgDaily = dayTk / gapDays;
                    if (avgDaily > 0.5) {
                        long days = Math.round(bal / avgDaily);
                        row(d, "এই হারে ব্যালেন্সে চলবে", "প্রায় " + bn(String.valueOf(days)) + " দিন", GREEN, true);
                    }
                }
                if (partial) {
                    note(d, "আজ প্রথম হিসাব। কাল থেকে পুরো দিনের খরচ দেখাবে।");
                }
            }
        } else {
            LinearLayout d = newCard();
            heading(d, "প্রতিদিনের খরচ");
            note(d, "অ্যাপ প্রতিবার ব্যালেন্স মনে রাখে। কাল বা পরের দিন আবার চাপলে আগের দিন কত টাকা, কত ইউনিট, কোন রেটে কেটেছে দেখাবে।");
        }

        // ---- what the remaining balance will buy
        Calendar now = Calendar.getInstance();
        boolean sameMonth = now.get(Calendar.YEAR) == y && now.get(Calendar.MONTH) == m;
        double u0 = sameMonth ? mtdUnits : 0;
        List<double[]> p = plan(u0, bal);
        if (!p.isEmpty()) {
            LinearLayout e = newCard();
            heading(e, "বাকি ৳ " + f2(bal) + " কোন রেটে যাবে");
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
        return slab;
    }

    // ---------------------------------------------------------------- view helpers

    private LinearLayout newCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        c.setBackground(rounded(Color.WHITE, 20));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        resultBox.addView(c, lp);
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

    // ---------------------------------------------------------------- parsing / formatting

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
