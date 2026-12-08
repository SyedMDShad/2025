package com.shad.photosearch;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.LruCache;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService searcher = Executors.newSingleThreadExecutor();
    private final ExecutorService thumbs = Executors.newFixedThreadPool(3);
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(32 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount() / 1024; }
    };
    private List<Db.Doc> results = new ArrayList<>();
    private EditText box;
    private TextView status, info;
    private Button files;
    private GridView grid;
    private int generation;
    private boolean asked;
    private final Runnable run = this::search;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        int p = dp(12);
        root.setPadding(p, p, p, p);

        box = new EditText(this);
        box.setHint("Type any word, name or number");
        box.setSingleLine(true);
        box.setInputType(InputType.TYPE_CLASS_TEXT);
        box.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                main.removeCallbacks(run);
                main.postDelayed(run, 300);
            }
            public void afterTextChanged(Editable e) { }
        });
        root.addView(box);

        status = new TextView(this);
        status.setPadding(0, dp(4), 0, dp(4));
        root.addView(status);

        LinearLayout buttons = new LinearLayout(this);
        buttons.addView(button("Scan", v -> startScan(null)), weight());
        buttons.addView(button("Pause", v -> {
            if (ScanService.running) startService(new Intent(this, ScanService.class).setAction(ScanService.STOP));
        }), weight());
        buttons.addView(button("Deep Bengali", v -> new AlertDialog.Builder(this)
                .setMessage("Look for Bengali text in every photo, including ones where no text was noticed. This can take hours.")
                .setPositiveButton("Start", (d, w) -> startScan(ScanService.DEEP))
                .setNegativeButton("Cancel", null).show()), weight());
        root.addView(buttons);

        files = button("Allow PDF and document search", v -> {
            if (Build.VERSION.SDK_INT >= 30) {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            }
        });
        root.addView(files);

        info = new TextView(this);
        root.addView(info);

        grid = new GridView(this);
        grid.setNumColumns(3);
        grid.setHorizontalSpacing(dp(4));
        grid.setVerticalSpacing(dp(4));
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((a, v, i, id) -> open(results.get(i)));
        grid.setOnItemLongClickListener((a, v, i, id) -> {
            details(results.get(i));
            return true;
        });
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView credit = new TextView(this);
        credit.setText("Developed by Syed MD Shad\n+8801756684429");
        credit.setGravity(Gravity.CENTER);
        credit.setTextSize(11);
        credit.setAlpha(0.6f);
        root.addView(credit);
        setContentView(root);
    }

    private Button button(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(click);
        return b;
    }

    private LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(0, -2, 1); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private String photoPermission() {
        return Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private boolean allowed() { return checkSelfPermission(photoPermission()) == PackageManager.PERMISSION_GRANTED; }

    private void startScan(String action) {
        if (!allowed()) {
            requestPermissions(Build.VERSION.SDK_INT >= 33
                    ? new String[]{photoPermission(), Manifest.permission.POST_NOTIFICATIONS}
                    : new String[]{photoPermission()}, 1);
            return;
        }
        startForegroundService(new Intent(this, ScanService.class).setAction(action));
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] grants) {
        if (allowed()) startScan(null);
        else Toast.makeText(this, "Photo access is needed. Choose \"Allow all\".", Toast.LENGTH_LONG).show();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            Db db = Db.get(MainActivity.this);
            int total = db.count("1"), ready = db.count("en<>0 AND bn<>0"), english = db.count("en<>0");
            String line = total + " items  |  English ready " + english + "  |  Fully ready " + ready;
            if (!ScanService.status.isEmpty()) line += "\n" + ScanService.status;
            status.setText(line);
            main.postDelayed(this, 1500);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        boolean all = Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
        files.setVisibility(all ? View.GONE : View.VISIBLE);
        main.post(tick);
        // New photos are picked up every time the app is opened.
        if (allowed() || !asked) {
            asked = true;
            startScan(null);
        }
        search();
    }

    @Override protected void onPause() {
        super.onPause();
        main.removeCallbacks(tick);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        searcher.shutdown();
        thumbs.shutdownNow();
    }

    private void search() {
        String q = box.getText().toString();
        int mine = ++generation;
        searcher.execute(() -> {
            List<Db.Doc> found = Db.get(this).search(q);
            main.post(() -> {
                if (mine != generation) return;
                results = found;
                info.setText(q.trim().isEmpty() ? "" : found.size() + " found. Tap to open, hold for details.");
                adapter.notifyDataSetChanged();
            });
        });
    }

    private void open(Db.Doc d) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(d.uri), d.mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (Exception e) {
            Toast.makeText(this, "No app can open this file", Toast.LENGTH_SHORT).show();
        }
    }

    private void details(Db.Doc d) {
        String text = d.text == null ? "" : d.text.trim();
        String words = Db.norm(box.getText().toString());
        int at = words.isEmpty() ? -1 : text.indexOf(words.split(" ")[0]);
        String snippet = at < 0 ? text.substring(0, Math.min(300, text.length()))
                : text.substring(Math.max(0, at - 120), Math.min(text.length(), at + 180));
        new AlertDialog.Builder(this).setTitle(d.name)
                .setMessage(d.folder + "\n" + DateFormat.getDateInstance().format(new Date(d.mtime * 1000))
                        + "\n\n" + snippet)
                .setPositiveButton("Open", (x, w) -> open(d))
                .setNeutralButton("Share", (x, w) -> startActivity(Intent.createChooser(
                        new Intent(Intent.ACTION_SEND).setType(d.mime)
                                .putExtra(Intent.EXTRA_STREAM, Uri.parse(d.uri))
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share")))
                .setNegativeButton("Close", null).show();
    }

    private final BaseAdapter adapter = new BaseAdapter() {
        public int getCount() { return results.size(); }
        public Object getItem(int i) { return results.get(i); }
        public long getItemId(int i) { return results.get(i).id; }

        public View getView(int i, View old, ViewGroup parent) {
            int size = Math.max(dp(80), (grid.getWidth() - dp(8)) / 3);
            FrameLayout cell = (FrameLayout) old;
            if (cell == null) {
                cell = new FrameLayout(MainActivity.this);
                ImageView image = new ImageView(MainActivity.this);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                cell.addView(image, new FrameLayout.LayoutParams(-1, -1));
                TextView label = new TextView(MainActivity.this);
                label.setTextSize(11);
                label.setMaxLines(3);
                label.setTextColor(Color.WHITE);
                label.setBackgroundColor(0x99000000);
                cell.addView(label, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
            }
            cell.setLayoutParams(new GridView.LayoutParams(-1, size));
            Db.Doc d = results.get(i);
            ImageView image = (ImageView) cell.getChildAt(0);
            TextView label = (TextView) cell.getChildAt(1);
            boolean photo = Reader.isImage(d.mime);
            label.setVisibility(photo ? View.GONE : View.VISIBLE);
            label.setText(d.name);
            image.setTag(d.uri);
            image.setImageBitmap(cache.get(d.uri));
            image.setBackgroundColor(0x22888888);
            if (photo && cache.get(d.uri) == null) {
                thumbs.execute(() -> {
                    try {
                        Bitmap b = getContentResolver().loadThumbnail(Uri.parse(d.uri), new Size(360, 360), null);
                        cache.put(d.uri, b);
                        main.post(() -> {
                            if (d.uri.equals(image.getTag())) image.setImageBitmap(b);
                        });
                    } catch (Exception ignored) {
                    }
                });
            }
            return cell;
        }
    };
}
