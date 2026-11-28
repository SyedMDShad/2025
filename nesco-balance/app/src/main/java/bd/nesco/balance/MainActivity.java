package bd.nesco.balance;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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

import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * NESCO prepaid balance checker for elders: one tap per meter, no typing.
 * A hidden WebView opens the public NESCO panel, fills the consumer number,
 * submits the form and reads the balance back. No login is needed on the site.
 */
public class MainActivity extends Activity {

    static final String PANEL_URL = "https://customer.nesco.gov.bd/pre/panel";

    // { button text, consumer number } -- edit here to add or rename meters
    static final String[][] METERS = {
            {"আব্বুর মিটার", "21004406"},
            {"সাদের মিটার", "21902119"},
    };

    static final double RED_BELOW = 100;
    static final double ORANGE_BELOW = 250;

    private static final int GREEN = 0xFF2E7D32;
    private static final int ORANGE = 0xFFEF6C00;
    private static final int RED = 0xFFC62828;
    private static final int BLUE = 0xFF1565C0;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView web;
    private Button[] buttons;
    private LinearLayout card;
    private TextView tvName, tvBalance, tvStatus, tvInfo, tvDues, tvMsg;
    private ProgressBar bar;

    private String pendingCust = null;
    private String pendingName = null;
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

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFFF4F6F8);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(32), dp(20), dp(32));
        sv.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("⚡ বিদ্যুৎ ব্যালেন্স");
        title.setTextSize(30);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(0xFF1A237E);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("যে মিটারের ব্যালেন্স দেখতে চান, সেটার বাটন চাপুন");
        sub.setTextSize(17);
        sub.setTextColor(0xFF455A64);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(8), 0, dp(8));
        root.addView(sub);

        buttons = new Button[METERS.length];
        for (int i = 0; i < METERS.length; i++) {
            final String name = METERS[i][0];
            final String cust = METERS[i][1];
            Button b = new Button(this);
            b.setText(name);
            b.setTextSize(28);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setTextColor(Color.WHITE);
            b.setAllCaps(false);
            b.setBackground(rounded(BLUE, 24));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(110));
            lp.topMargin = dp(16);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startCheck(name, cust);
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
        barLp.topMargin = dp(24);
        root.addView(bar, barLp);

        tvMsg = new TextView(this);
        tvMsg.setTextSize(20);
        tvMsg.setTextColor(0xFF37474F);
        tvMsg.setGravity(Gravity.CENTER);
        tvMsg.setPadding(0, dp(20), 0, 0);
        tvMsg.setVisibility(View.GONE);
        root.addView(tvMsg);

        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(20), dp(20), dp(20));
        card.setBackground(rounded(Color.WHITE, 24));
        card.setVisibility(View.GONE);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = dp(24);
        root.addView(card, cardLp);

        tvName = text(22, 0xFF37474F, true);
        tvName.setGravity(Gravity.CENTER);
        card.addView(tvName);

        tvBalance = text(52, GREEN, true);
        tvBalance.setGravity(Gravity.CENTER);
        tvBalance.setPadding(0, dp(12), 0, dp(4));
        card.addView(tvBalance);

        tvStatus = text(24, GREEN, true);
        tvStatus.setGravity(Gravity.CENTER);
        card.addView(tvStatus);

        tvInfo = text(16, 0xFF546E7A, false);
        tvInfo.setPadding(0, dp(16), 0, 0);
        card.addView(tvInfo);

        tvDues = text(16, RED, false);
        tvDues.setPadding(0, dp(12), 0, 0);
        card.addView(tvDues);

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

    private void startCheck(String name, String cust) {
        pendingCust = cust;
        pendingName = name;
        submitted = false;
        card.setVisibility(View.GONE);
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
        card.setVisibility(View.GONE);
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
        view.evaluateJavascript(js, new android.webkit.ValueCallback<String>() {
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
                finishLoading();
                showResult(name, o);
            } else if ("form".equals(state) && !submitted) {
                submitted = true;
                view.evaluateJavascript(asset("submit.js").replace("__CUST__", cust), null);
            }
            // otherwise: still loading, wait for the next page event or the timeout
        } catch (Exception e) {
            // ignore, the timeout will report a failure
        }
    }

    private void showResult(String name, JSONObject o) {
        tvMsg.setVisibility(View.GONE);
        tvName.setText(name);

        String balStr = o.optString("balance", "").replace(",", "").trim();
        String asOf = o.optString("asOf", "");
        JSONObject last = o.optJSONObject("last");
        String dues = o.optString("dues", "");

        if (balStr.length() == 0) {
            tvBalance.setText("—");
            tvBalance.setTextColor(0xFF607D8B);
            tvBalance.setTextSize(52);
            tvStatus.setText("ব্যালেন্স এখনো আপডেট হয়নি");
            tvStatus.setTextColor(0xFF607D8B);
        } else {
            double bal = 0;
            try {
                bal = Double.parseDouble(balStr);
            } catch (NumberFormatException ignored) {
            }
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
            tvBalance.setText("৳ " + bn(balStr));
            tvBalance.setTextColor(color);
            tvStatus.setText(status);
            tvStatus.setTextColor(color);
        }

        StringBuilder info = new StringBuilder();
        if (asOf.length() > 0) {
            info.append("ব্যালেন্স আপডেট: ").append(bn(asOf)).append("\n");
        }
        info.append("(সাইটে ব্যালেন্স দিনে একবার, রাত ১২টায় আপডেট হয়। এখনকার আসল ব্যালেন্স মিটারের স্ক্রিনে দেখুন।)");
        if (last != null) {
            info.append("\n\nশেষ রিচার্জ: ")
                    .append(bn(last.optString("amount"))).append(" টাকা, ")
                    .append(bn(last.optString("units"))).append(" ইউনিট\n")
                    .append(bn(last.optString("date")));
            double paid = 0;
            try {
                paid = Double.parseDouble(last.optString("paidDebt", "0").replace(",", ""));
            } catch (NumberFormatException ignored) {
            }
            if (paid > 0) {
                info.append("\nবকেয়া বাবদ কাটা হয়েছে: ").append(bn(last.optString("paidDebt"))).append(" টাকা");
            }
        }
        tvInfo.setText(info.toString());

        if (dues.length() > 0) {
            tvDues.setText("⚠ পুরনো পোস্টপেইড বকেয়া নোটিশ আছে: " + bn(dues) + " টাকা। অফিসে যোগাযোগ করুন।");
            tvDues.setVisibility(View.VISIBLE);
        } else {
            tvDues.setVisibility(View.GONE);
        }
        card.setVisibility(View.VISIBLE);
    }

    // ---- helpers ----

    private String asset(String name) throws IOException {
        InputStream in = getAssets().open(name);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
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
