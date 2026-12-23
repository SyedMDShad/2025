package com.shad.photosearch;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Library, Albums and Search, with frosted bars over a full screen grid. */
public class MainActivity extends Activity implements GridAdapter.Listener {

    private static final int LIBRARY = 0, ALBUMS = 1, SEARCH = 2, TOOLS = 3;
    private static final int[] LEVELS = {1, 3, 5, 7};

    private static class Album {
        String title;
        List<Media> items = new ArrayList<>();
        boolean trash;

        Album(String t) { title = t; }
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final GridAdapter adapter = new GridAdapter(this);
    private List<Media> all = new ArrayList<>();
    private List<Media> trash = new ArrayList<>();
    private int tab = LIBRARY, level = 1, generation;
    private Album open;
    private boolean asked, scrollToEnd = true;
    private float pinch = 1f;

    private FrameLayout root, content;
    private RecyclerView grid;
    private android.widget.ScrollView albumsView;
    private Glass header, bar, actions;
    private TextView title, subtitle, selectButton, status;
    private ImageView back, more;
    private EditText box;
    private LinearLayout tabs, recent;
    private Insets insets = Insets.NONE;
    private final Runnable searchRun = this::runSearch;

    private final ContentObserver observer = new ContentObserver(main) {
        @Override public void onChange(boolean self) {
            main.removeCallbacks(reloadRun);
            main.postDelayed(reloadRun, 600);
        }
    };
    private final Runnable reloadRun = this::reload;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) tab = state.getInt("tab");
        level = prefs().getInt("level", 1);
        build();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    private SharedPreferences prefs() { return getSharedPreferences("ui", MODE_PRIVATE); }

    private int dp(float v) { return Ui.dp(this, v); }

    // ---------------------------------------------------------------- layout

    private void build() {
        root = new FrameLayout(this);
        root.setBackground(Ui.backdrop(this));

        content = new FrameLayout(this);
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));

        grid = new RecyclerView(this);
        grid.setClipToPadding(false);
        grid.setItemAnimator(null);
        grid.setAdapter(adapter);
        setColumns();
        content.addView(grid);
        grid.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView r, int x, int y) { redrawGlass(); }
        });
        ScaleGestureDetector zoom = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                pinch *= d.getScaleFactor();
                if (pinch > 1.35f && level > 0) changeLevel(level - 1);
                else if (pinch < 0.75f && level < LEVELS.length - 1) changeLevel(level + 1);
                return true;
            }
        });
        grid.addOnItemTouchListener(new RecyclerView.SimpleOnItemTouchListener() {
            @Override public boolean onInterceptTouchEvent(RecyclerView r, MotionEvent e) {
                zoom.onTouchEvent(e);
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) pinch = 1f;
                return zoom.isInProgress();
            }

            @Override public void onTouchEvent(RecyclerView r, MotionEvent e) { zoom.onTouchEvent(e); }
        });

        albumsView = new android.widget.ScrollView(this);
        albumsView.setClipToPadding(false);
        albumsView.setOnScrollChangeListener((v, a, b, c, d) -> redrawGlass());
        content.addView(albumsView);

        header = new Glass(this);
        header.setBehind(content);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(14), dp(6), dp(14), dp(10));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        back = Ui.icon(this, Icon.BACK, Ui.BLUE, "Back", v -> onBackPressed());
        top.addView(back, new LinearLayout.LayoutParams(dp(40), dp(44)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        title = Ui.text(this, "", 32, Ui.fg(this), true);
        title.setLetterSpacing(-0.02f);
        Ui.shine(title);
        title.setMaxLines(1);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        subtitle = Ui.text(this, "", 13, Ui.grey(this), false);
        names.addView(title);
        names.addView(subtitle);
        top.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        selectButton = Ui.pill(this, "Select", v -> setSelecting(!adapter.selecting));
        top.addView(selectButton);
        more = Ui.icon(this, Icon.MORE, Ui.BLUE, "Search options", v -> searchOptions());
        top.addView(more, new LinearLayout.LayoutParams(dp(44), dp(44)));
        head.addView(top);

        box = new EditText(this);
        box.setHint("Search words inside photos, files, dates");
        box.setSingleLine(true);
        box.setTextSize(16);
        box.setTextColor(Ui.fg(this));
        box.setHintTextColor(Ui.grey(this));
        android.graphics.drawable.GradientDrawable field = Ui.round(Ui.dark(this) ? 0x66272338 : 0xE6FFFFFF, dp(16));
        field.setStroke(dp(1), 0x557B5CFF);
        box.setBackground(field);
        Icon lens = new Icon(Icon.SEARCH, Ui.grey(this));
        lens.setBounds(0, 0, dp(18), dp(18));
        box.setCompoundDrawablesRelative(lens, null, null, null);
        box.setCompoundDrawablePadding(dp(10));
        box.setPadding(dp(14), dp(12), dp(14), dp(12));
        box.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        box.setOnEditorActionListener((v, a, e) -> {
            remember(box.getText().toString());
            hideKeyboard();
            return true;
        });
        box.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
                main.removeCallbacks(searchRun);
                main.postDelayed(searchRun, 250);
            }

            public void afterTextChanged(Editable e) { }
        });
        head.addView(box, new LinearLayout.LayoutParams(-1, -2));
        status = Ui.text(this, "", 12, Ui.grey(this), false);
        status.setPadding(dp(4), dp(6), 0, 0);
        head.addView(status);
        header.addView(head);
        root.addView(header, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        header.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) main.post(this::padContent);
        });

        recent = new LinearLayout(this);
        recent.setOrientation(LinearLayout.VERTICAL);
        content.addView(recent, new FrameLayout.LayoutParams(-1, -2));

        bar = new Glass(this);
        bar.setBehind(content);
        bar.setCorner(dp(32));
        tabs = new LinearLayout(this);
        bar.addView(tabs, new FrameLayout.LayoutParams(-1, -1));
        root.addView(bar);

        actions = new Glass(this);
        actions.setBehind(content);
        actions.setCorner(dp(32));
        LinearLayout row = new LinearLayout(this);
        actions.addView(row, new FrameLayout.LayoutParams(-1, -1));
        actions.setVisibility(View.GONE);
        root.addView(actions);

        root.setOnApplyWindowInsetsListener((v, w) -> {
            insets = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets keyboard = w.getInsets(WindowInsets.Type.ime());
            header.setPadding(insets.left, insets.top, insets.right, 0);
            place(bar, 32);
            place(actions, 32);
            bar.setTranslationY(keyboard.bottom > 0 ? dp(200) : 0);
            padContent();
            return w;
        });
        setContentView(root);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        WindowInsetsController wic = getWindow().getInsetsController();
        int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if (wic != null) wic.setSystemBarsAppearance(Ui.dark(this) ? 0 : light, light);
        buildTabs();
    }

    private void place(Glass g, int side) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, dp(64), Gravity.BOTTOM);
        lp.setMargins(dp(side), 0, dp(side), insets.bottom + dp(18));
        g.setLayoutParams(lp);
    }

    private void padContent() {
        int top = header.getHeight(), bottom = insets.bottom + dp(110);
        grid.setPadding(0, top, 0, bottom);
        albumsView.setPadding(0, top, 0, bottom);
        recent.setPadding(dp(20), top + dp(8), dp(20), 0);
        if (scrollToEnd) toEnd();
        redrawGlass();
    }

    private void redrawGlass() {
        header.invalidate();
        bar.invalidate();
        actions.invalidate();
    }

    private void buildTabs() {
        tabs.removeAllViews();
        String[] names = {"Library", "Albums", "Search", "Tools"};
        int[] icons = {Icon.LIBRARY, Icon.ALBUMS, Icon.SEARCH, Icon.TOOLS};
        for (int i = 0; i < names.length; i++) {
            int index = i, colour = i == tab ? Color.WHITE : Ui.fg(this);
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setGravity(Gravity.CENTER);
            if (i == tab) t.setBackground(Ui.aurora(dp(28)));
            ImageView image = new ImageView(this);
            image.setImageDrawable(new Icon(icons[i], colour));
            t.addView(image, new LinearLayout.LayoutParams(dp(24), dp(24)));
            TextView label = Ui.text(this, names[i], 11, colour, true);
            label.setGravity(Gravity.CENTER);
            t.addView(label);
            t.setContentDescription(names[i] + " tab");
            t.setOnClickListener(v -> showTab(index));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            tabs.addView(t, lp);
        }
    }

    private void buildActions() {
        LinearLayout row = (LinearLayout) actions.getChildAt(0);
        row.removeAllViews();
        if (open != null && open.trash) {
            row.addView(action("Restore", Ui.BLUE, v -> request(MediaStore.createTrashRequest(
                    getContentResolver(), uris(), false))), weight());
            row.addView(action("Delete forever", Ui.RED, v -> request(MediaStore.createDeleteRequest(
                    getContentResolver(), uris()))), weight());
            return;
        }
        row.addView(Ui.icon(this, Icon.SHARE, Ui.BLUE, "Share selected", v -> share()), weight());
        row.addView(Ui.icon(this, Icon.HEART, Ui.BLUE, "Favorite selected", v -> {
            boolean add = false;
            for (Media m : adapter.selected) add |= !m.favorite;
            request(MediaStore.createFavoriteRequest(getContentResolver(), uris(), add));
        }), weight());
        row.addView(Ui.icon(this, Icon.TRASH, Ui.RED, "Delete selected",
                v -> request(MediaStore.createTrashRequest(getContentResolver(), uris(), true))), weight());
    }

    private TextView action(String label, int colour, View.OnClickListener click) {
        TextView t = Ui.text(this, label, 15, colour, true);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(click);
        return t;
    }

    private LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(0, -1, 1); }

    private void setColumns() {
        int columns = LEVELS[level];
        if (tab == SEARCH || tab == TOOLS) columns = 3;
        GridLayoutManager lm = new GridLayoutManager(this, columns);
        lm.setSpanSizeLookup(adapter.spans(columns));
        grid.setLayoutManager(lm);
    }

    private void changeLevel(int next) {
        if (tab == SEARCH) return;
        GridLayoutManager old = (GridLayoutManager) grid.getLayoutManager();
        int first = old.findFirstVisibleItemPosition();
        level = next;
        pinch = 1f;
        scrollToEnd = false;
        prefs().edit().putInt("level", level).apply();
        setColumns();
        if (first >= 0) grid.scrollToPosition(first);
    }

    private void toEnd() {
        if (tab != SEARCH && adapter.getItemCount() > 0) grid.scrollToPosition(adapter.getItemCount() - 1);
    }

    // ---------------------------------------------------------------- screens

    private void showTab(int next) {
        if (next == tab && open == null) {
            if (tab == LIBRARY) toEnd();
            return;
        }
        tab = next;
        open = null;
        scrollToEnd = true;
        hideKeyboard();
        endSelection();
        buildTabs();
        setColumns();
        render();
    }

    private void render() {
        boolean tools = tab == TOOLS;
        boolean albumList = (tab == ALBUMS && open == null) || tools, search = tab == SEARCH;
        back.setVisibility(open != null ? View.VISIBLE : View.GONE);
        box.setVisibility(search ? View.VISIBLE : View.GONE);
        status.setVisibility(search ? View.VISIBLE : View.GONE);
        more.setVisibility(search ? View.VISIBLE : View.GONE);
        selectButton.setVisibility(search || albumList ? View.GONE : View.VISIBLE);
        albumsView.setVisibility(albumList ? View.VISIBLE : View.GONE);
        grid.setVisibility(albumList ? View.GONE : View.VISIBLE);
        recent.setVisibility(View.GONE);
        if (search) {
            title.setText("Search");
            subtitle.setText("");
            runSearch();
        } else if (tools) {
            title.setText("Tools");
            subtitle.setText("Edit, clean up and create. Originals are never changed.");
            renderTools();
        } else if (albumList) {
            title.setText("Albums");
            subtitle.setText("");
            renderAlbums();
        } else {
            List<Media> list = open == null ? all : open.items;
            title.setText(open == null ? "Library" : open.title);
            int videos = 0;
            for (Media m : list) if (m.video) videos++;
            subtitle.setText(allowed() ? (list.size() - videos) + (list.size() - videos == 1 ? " Photo, " : " Photos, ")
                    + videos + (videos == 1 ? " Video" : " Videos")
                    : "Tap here to allow photo access");
            subtitle.setOnClickListener(v -> {
                if (!allowed()) askPermission();
            });
            adapter.set(sections(list));
            if (scrollToEnd) toEnd();
        }
        main.postDelayed(this::redrawGlass, 100);
        main.postDelayed(this::redrawGlass, 700);
    }

    private List<Object> sections(List<Media> list) {
        SimpleDateFormat month = new SimpleDateFormat("MMMM yyyy", Locale.US);
        List<Object> out = new ArrayList<>(list.size() + 32);
        String last = "";
        for (Media m : list) {
            String s = month.format(new Date(m.taken));
            if (!s.equals(last)) out.add(s);
            last = s;
            out.add(m);
        }
        return out;
    }

    private List<Album> albums() {
        Album recents = new Album("Recents"), favorites = new Album("Favorites");
        Map<Long, Album> folders = new LinkedHashMap<>();
        recents.items = all;
        for (int i = all.size() - 1; i >= 0; i--) {
            Media m = all.get(i);
            folders.computeIfAbsent(m.bucket, k -> new Album(m.album)).items.add(m);
        }
        for (Album a : folders.values()) java.util.Collections.reverse(a.items);
        for (Media m : all) if (m.favorite) favorites.items.add(m);
        List<Album> out = new ArrayList<>();
        out.add(recents);
        out.add(favorites);
        out.addAll(folders.values());
        return out;
    }

    private void renderAlbums() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(10), 0, dp(10), 0);
        page.addView(heading("My Albums"));
        int width = (getResources().getDisplayMetrics().widthPixels - dp(20)) / 2;
        LinearLayout row = null;
        List<Album> list = albums();
        for (int i = 0; i < list.size(); i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                page.addView(row);
            }
            Album a = list.get(i);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(6), dp(6), dp(6), dp(10));
            ImageView cover = new ImageView(this);
            cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cover.setBackground(Ui.panel(this, dp(18)));
            cover.setElevation(dp(3));
            cover.setClipToOutline(true);
            if (!a.items.isEmpty()) {
                Glide.with(this).load(a.items.get(a.items.size() - 1).uri).centerCrop().into(cover);
            }
            card.addView(cover, new LinearLayout.LayoutParams(width - dp(12), width - dp(12)));
            TextView name = Ui.text(this, a.title, 15, Ui.fg(this), true);
            name.setPadding(dp(2), dp(8), 0, 0);
            name.setSingleLine(true);
            card.addView(name);
            card.addView(Ui.text(this, String.valueOf(a.items.size()), 13, Ui.grey(this), false));
            card.setOnClickListener(v -> openAlbum(a));
            row.addView(card, new LinearLayout.LayoutParams(width, -2));
        }
        Album videos = new Album("Videos"), shots = new Album("Screenshots"), deleted = new Album("Recently Deleted");
        for (Media m : all) {
            if (m.video) videos.items.add(m);
            else if (m.folder.toLowerCase(Locale.ROOT).contains("screenshot")) shots.items.add(m);
        }
        deleted.items = trash;
        deleted.trash = true;
        page.addView(heading("Media Types"));
        page.addView(line(videos));
        page.addView(line(shots));
        page.addView(heading("Utilities"));
        page.addView(line(deleted));
        albumsView.removeAllViews();
        albumsView.addView(page);
    }

    private TextView heading(String s) {
        TextView t = Ui.text(this, s, 22, Ui.fg(this), true);
        t.setLetterSpacing(-0.01f);
        t.setPadding(dp(6), dp(18), 0, dp(6));
        return t;
    }

    private View line(Album a) {
        LinearLayout l = new LinearLayout(this);
        l.setPadding(dp(14), dp(14), dp(14), dp(14));
        l.setBackground(Ui.panel(this, dp(16)));
        l.addView(Ui.text(this, a.title, 16, Ui.BLUE, false), new LinearLayout.LayoutParams(0, -2, 1));
        l.addView(Ui.text(this, a.items.size() + "  ›", 16, Ui.grey(this), false));
        l.setOnClickListener(v -> openAlbum(a));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(6), dp(3), dp(6), dp(3));
        l.setLayoutParams(lp);
        return l;
    }

    private void openAlbum(Album a) {
        open = a;
        scrollToEnd = true;
        setColumns();
        render();
        if (a.trash && !Environment.isExternalStorageManager()) {
            new AlertDialog.Builder(this)
                    .setMessage("To see deleted photos from other apps, allow \"All files access\".")
                    .setPositiveButton("Allow", (d, w) -> allFiles())
                    .setNegativeButton("Not now", null).show();
        }
    }

    @Override public void onBackPressed() {
        if (adapter.selecting) {
            endSelection();
        } else if (open != null) {
            open = null;
            render();
        } else if (tab != LIBRARY) {
            showTab(LIBRARY);
        } else {
            super.onBackPressed();
        }
    }

    // ---------------------------------------------------------------- selection

    private void setSelecting(boolean on) {
        adapter.selecting = on;
        adapter.selected.clear();
        adapter.notifyDataSetChanged();
        selectButton.setText(on ? "Cancel" : "Select");
        scrollToEnd = false;
        buildActions();
        actions.setVisibility(on ? View.VISIBLE : View.GONE);
        bar.setVisibility(on ? View.INVISIBLE : View.VISIBLE);
    }

    private void endSelection() {
        if (adapter.selecting) setSelecting(false);
    }

    @Override public void click(Object item) {
        scrollToEnd = false;
        if (item instanceof Db.Doc) {
            Db.Doc d = (Db.Doc) item;
            try {
                startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(d.uri), d.mime)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            } catch (Exception e) {
                Toast.makeText(this, "No app can open this file", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        Media m = (Media) item;
        if (adapter.selecting) {
            if (!adapter.selected.remove(m)) adapter.selected.add(m);
            subtitle.setText(adapter.selected.size() + " selected");
            adapter.notifyItemChanged(adapter.items.indexOf(m));
            return;
        }
        if (open != null && open.trash) {
            setSelecting(true);
            click(m);
            return;
        }
        if (tab == SEARCH) remember(box.getText().toString());
        List<Media> list = new ArrayList<>();
        for (Object o : adapter.items) if (o instanceof Media) list.add((Media) o);
        Media.viewing = list;
        startActivity(new Intent(this, ViewerActivity.class).putExtra("index", list.indexOf(m)));
    }

    @Override public void hold(Object item) {
        if (item instanceof Media && tab != SEARCH) {
            if (!adapter.selecting) setSelecting(true);
            click(item);
        }
    }

    private List<Uri> uris() {
        List<Uri> out = new ArrayList<>();
        for (Media m : adapter.selected) out.add(m.uri);
        return out;
    }

    private void share() {
        if (adapter.selected.isEmpty()) return;
        ArrayList<Uri> list = new ArrayList<>(uris());
        Intent i = new Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, list)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(i, "Share"));
    }

    private void request(PendingIntent pending) {
        if (adapter.selected.isEmpty()) return;
        try {
            startIntentSenderForResult(pending.getIntentSender(), 7, null, 0, 0, 0);
        } catch (Exception e) {
            Toast.makeText(this, "Could not do that", Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == 7 && result == RESULT_OK) {
            endSelection();
            reload();
        }
    }

    // ---------------------------------------------------------------- search

    private void runSearch() {
        if (tab != SEARCH) return;
        String q = box.getText().toString();
        int mine = ++generation;
        List<Media> snapshot = all;
        worker.execute(() -> {
            List<Object> found = new ArrayList<>();
            if (!q.trim().isEmpty()) {
                Map<String, Media> byUri = new HashMap<>();
                for (Media m : snapshot) byUri.put(m.uri.toString(), m);
                Map<String, Object> hits = new LinkedHashMap<>();
                // Words written inside photos and documents.
                for (Db.Doc d : Db.get(this).search(q)) {
                    Media m = byUri.get(d.uri);
                    if (m != null) hits.put(d.uri, m);
                    else if (!Reader.isImage(d.mime)) hits.put(d.uri, d);
                }
                // File name, album, month and year, which also covers videos.
                String[] words = Db.norm(q).split(" ");
                SimpleDateFormat date = new SimpleDateFormat("d MMMM yyyy", Locale.US);
                for (int i = snapshot.size() - 1; i >= 0; i--) {
                    Media m = snapshot.get(i);
                    String about = Db.norm(m.name + " " + m.album + " " + date.format(new Date(m.taken))
                            + (m.video ? " video" : ""));
                    boolean match = true;
                    for (String w : words) match &= about.contains(w);
                    if (match) hits.putIfAbsent(m.uri.toString(), m);
                }
                found.addAll(hits.values());
            }
            main.post(() -> {
                if (mine != generation || tab != SEARCH) return;
                adapter.set(found);
                subtitle.setText(q.trim().isEmpty() ? "" : found.size() + (found.size() == 1 ? " result" : " results"));
                showRecent(q.trim().isEmpty());
            });
        });
    }

    private void remember(String q) {
        q = q.trim();
        if (q.isEmpty()) return;
        StringBuilder out = new StringBuilder(q);
        int n = 1;
        for (String old : prefs().getString("recent", "").split("\n")) {
            if (!old.isEmpty() && !old.equalsIgnoreCase(q) && n++ < 6) out.append('\n').append(old);
        }
        prefs().edit().putString("recent", out.toString()).apply();
    }

    private void showRecent(boolean show) {
        recent.setVisibility(show ? View.VISIBLE : View.GONE);
        recent.removeAllViews();
        if (!show) return;
        String saved = prefs().getString("recent", "");
        recent.addView(Ui.text(this, "Type any word written inside a photo, screenshot or document.", 15, Ui.grey(this), false));
        recent.addView(Ui.text(this, "Try", 19, Ui.fg(this), true), topGap(18));
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        for (String s : new String[]{"Receipt", "Bill", "Invoice", "Prescription", "Password", "Ticket", "NID", "Bank", "Screenshots", "Video"}) {
            TextView chip = Ui.pill(this, s, v -> { box.setText(s); box.setSelection(s.length()); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMargins(0, 0, dp(8), 0);
            chips.addView(chip, lp);
        }
        hs.addView(chips);
        recent.addView(hs, topGap(10));
        if (saved.isEmpty()) return;
        recent.addView(Ui.text(this, "Recent searches", 19, Ui.fg(this), true), topGap(22));
        for (String s : saved.split("\n")) {
            TextView t = Ui.text(this, s, 17, Ui.BLUE, false);
            t.setPadding(0, dp(10), 0, dp(10));
            t.setOnClickListener(v -> {
                box.setText(s);
                box.setSelection(s.length());
            });
            recent.addView(t);
        }
    }

    private LinearLayout.LayoutParams topGap(int gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(gap), 0, 0);
        return lp;
    }

    // ---------------------------------------------------------------- tools

    private void renderTools() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), 0, dp(16), 0);
        page.addView(heading("Photos"));
        page.addView(toolRow(Tools.ENHANCE, Tools.BG));
        page.addView(toolRow(Tools.COLLAGE, Tools.SCAN));
        page.addView(heading("Video and audio"));
        page.addView(toolRow(Tools.VIDEO, Tools.COMPRESS));
        page.addView(toolRow(Tools.AUDIO, Tools.CLEAN));
        page.addView(heading("Settings"));
        page.addView(settingLine("App update", "Updates come through SYED Store", v -> Tools.openStore(this)));
        page.addView(settingLine("Search reading", Indexer.running ? "Reading new items now" : "New photos only. The slow part waits for the charger", v -> searchOptions()));
        page.addView(settingLine("All files access", Environment.isExternalStorageManager() ? "On: PDFs and documents are searched" : "Off: tap to search PDFs and documents", v -> allFiles()));
        TextView credit = Ui.text(this, "SYED Gallery " + version() + "\n\nDeveloped by Syed MD Shad\nShad.Linux@Gmail.Com\n+8801756684429", 12, Ui.grey(this), false);
        credit.setGravity(Gravity.CENTER);
        credit.setPadding(0, dp(30), 0, dp(10));
        page.addView(credit);
        albumsView.removeAllViews();
        albumsView.addView(page);
    }

    private String version() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
    }

    private View toolRow(int a, int b) {
        LinearLayout row = new LinearLayout(this);
        row.addView(toolCard(a), toolLp(0));
        row.addView(toolCard(b), toolLp(dp(10)));
        return row;
    }

    private LinearLayout.LayoutParams toolLp(int left) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(132), 1);
        lp.setMargins(left, 0, 0, dp(10));
        return lp;
    }

    private View toolCard(int kind) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(12));
        card.setBackground(Ui.panel(this, dp(22)));
        card.setElevation(dp(2));
        TextView badge = Ui.text(this, Tools.SYMBOL[kind], 18, Color.WHITE, true);
        badge.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, Tools.COLORS[kind]);
        g.setCornerRadius(dp(13));
        badge.setBackground(g);
        card.addView(badge, new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView name = Ui.text(this, Tools.NAMES[kind], 15, Ui.fg(this), true);
        name.setPadding(0, dp(10), 0, dp(2));
        card.addView(name);
        TextView about = Ui.text(this, Tools.ABOUT[kind], 12, Ui.grey(this), false);
        about.setMaxLines(2);
        card.addView(about);
        card.setOnClickListener(v -> startActivity(new Intent(this, ToolActivity.class).putExtra("tool", kind)));
        return card;
    }

    private View settingLine(String name, String note, View.OnClickListener click) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(12), dp(16), dp(12));
        l.setBackground(Ui.panel(this, dp(16)));
        l.addView(Ui.text(this, name, 16, Ui.fg(this), true));
        l.addView(Ui.text(this, note, 13, Ui.grey(this), false));
        l.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(3), 0, dp(5));
        l.setLayoutParams(lp);
        return l;
    }

    private void searchOptions() {
        List<String> names = new ArrayList<>();
        boolean busy = Indexer.running;
        names.add(busy ? "Stop reading" : "Read everything left now (uses battery)");
        names.add("Deep Bengali reading (slow, uses battery)");
        if (!Environment.isExternalStorageManager()) names.add("Allow PDF and document search");
        new AlertDialog.Builder(this).setItems(names.toArray(new String[0]), (d, i) -> {
            if (i == 0 && busy) {
                Indexer.userStop();
            } else if (i == 0) {
                startScan(null);
            } else if (i == 1) {
                startScan(ScanService.DEEP);
            } else {
                allFiles();
            }
        }).show();
    }

    private void allFiles() {
        startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:" + getPackageName())));
    }

    private void hideKeyboard() {
        ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(box.getWindowToken(), 0);
        box.clearFocus();
    }

    // ---------------------------------------------------------------- data

    private boolean granted(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }

    private boolean allowed() {
        return Build.VERSION.SDK_INT >= 33 ? granted(Manifest.permission.READ_MEDIA_IMAGES)
                : granted(Manifest.permission.READ_EXTERNAL_STORAGE);
    }

    private void askPermission() {
        requestPermissions(Build.VERSION.SDK_INT >= 33
                ? new String[]{Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.POST_NOTIFICATIONS}
                : new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 1);
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] grants) {
        if (allowed()) {
            reload();
            readNew();
        }
    }

    /** New photos only, and only while the app is open. What is slow is left for the charger. */
    private void readNew() {
        Context app = getApplicationContext();
        Indexer.stoppedByUser = false;
        Indexer.start(this, Indexer.OPEN, done -> ScanJob.plan(app));
    }

    private void startScan(String action) {
        if (allowed()) startForegroundService(new Intent(this, ScanService.class).setAction(action));
        else askPermission();
    }

    private void reload() {
        if (worker.isShutdown()) return;
        worker.execute(() -> {
            List<Media> now = Media.load(getContentResolver(), false);
            List<Media> gone = Media.load(getContentResolver(), true);
            main.post(() -> {
                boolean first = all.isEmpty();
                all = now;
                trash = gone;
                if (open != null) refreshOpen();
                if (!adapter.selecting) {
                    int at = ((GridLayoutManager) grid.getLayoutManager()).findFirstVisibleItemPosition();
                    if (first) scrollToEnd = true;
                    render();
                    if (!scrollToEnd && at >= 0) grid.scrollToPosition(at);
                }
            });
        });
    }

    private void refreshOpen() {
        if (open.trash) {
            open.items = trash;
            return;
        }
        for (Album a : albums()) {
            if (a.title.equals(open.title)) {
                open.items = a.items;
                return;
            }
        }
        Map<Long, Media> alive = new HashMap<>();
        for (Media m : all) alive.put(m.id, m);
        List<Media> kept = new ArrayList<>();
        for (Media m : open.items) if (alive.containsKey(m.id)) kept.add(alive.get(m.id));
        open.items = kept;
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (tab == SEARCH) {
                Db db = Db.get(MainActivity.this);
                String s = db.count("en<>0 AND gone=0") + " of " + db.count("gone=0") + " ready to search";
                String now = Indexer.status;
                int slow = db.count("en<>0 AND bn=0 AND gone=0");
                if (!now.isEmpty()) s += "  •  " + now;
                else if (slow > 0) s += "  •  Bengali in " + slow + " waits for the charger";
                status.setText(s);
            }
            main.postDelayed(this, 1500);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        getContentResolver().registerContentObserver(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
                true, observer);
        render();
        reload();
        main.post(tick);
        if (allowed()) {
            readNew();
        } else if (!asked) {
            asked = true;
            askPermission();
        }
    }

    @Override protected void onPause() {
        super.onPause();
        getContentResolver().unregisterContentObserver(observer);
        main.removeCallbacks(tick);
    }

    @Override protected void onStop() {
        super.onStop();
        Indexer.stop(Indexer.OPEN);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        worker.shutdown();
    }
}
