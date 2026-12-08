package com.shad.photosearch;

import android.app.Activity;
import android.app.PendingIntent;
import android.app.WallpaperManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Insets;
import android.media.ExifInterface;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.bumptech.glide.Glide;
import com.bumptech.glide.signature.ObjectKey;

import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Full screen photos and videos. */
public class ViewerActivity extends Activity {

    private static final int TRASH = 1, FAVORITE = 2;

    private List<Media> list;
    private ViewPager2 pager;
    private LinearLayout top, bottom;
    private TextView day, time;
    private ImageView heart, edit;
    private boolean chrome = true;
    private VideoView playing;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        list = new ArrayList<>(Media.viewing);
        int index = state != null ? state.getInt("index") : getIntent().getIntExtra("index", 0);
        if (list.isEmpty()) {
            finish();
            return;
        }
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        pager = new ViewPager2(this);
        pager.setAdapter(new Pages());
        root.addView(pager);

        top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(0x99000000);
        top.addView(Ui.icon(this, Icon.BACK, Color.WHITE, "Back", v -> finish()), square());
        LinearLayout when = new LinearLayout(this);
        when.setOrientation(LinearLayout.VERTICAL);
        when.setGravity(Gravity.CENTER);
        day = Ui.text(this, "", 15, Color.WHITE, true);
        time = Ui.text(this, "", 12, 0xFFBBBBBB, false);
        when.addView(day);
        when.addView(time);
        top.addView(when, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(Ui.icon(this, Icon.MORE, Color.WHITE, "More", v -> moreMenu()), square());
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        bottom = new LinearLayout(this);
        bottom.setBackgroundColor(0x99000000);
        bottom.addView(Ui.icon(this, Icon.SHARE, Color.WHITE, "Share", v -> share()), weight());
        heart = Ui.icon(this, Icon.HEART, Color.WHITE, "Favorite", v -> request(MediaStore.createFavoriteRequest(
                getContentResolver(), Collections.singletonList(now().uri), !now().favorite), FAVORITE));
        bottom.addView(heart, weight());
        bottom.addView(Ui.icon(this, Icon.INFO, Color.WHITE, "Info", v -> info()), weight());
        edit = Ui.icon(this, Icon.EDIT, Color.WHITE, "Edit",
                v -> startActivity(new Intent(this, EditorActivity.class).setData(now().uri)));
        bottom.addView(edit, weight());
        bottom.addView(Ui.icon(this, Icon.TRASH, Color.WHITE, "Delete", v -> request(MediaStore.createTrashRequest(
                getContentResolver(), Collections.singletonList(now().uri), true), TRASH)), weight());
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        root.setOnApplyWindowInsetsListener((v, w) -> {
            Insets i = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            // Keep the last insets while the bars are hidden so nothing jumps.
            if (i.top > 0 || i.bottom > 0) {
                top.setPadding(Ui.dp(this, 6), i.top, Ui.dp(this, 6), Ui.dp(this, 4));
                bottom.setPadding(0, Ui.dp(this, 4), 0, i.bottom + Ui.dp(this, 4));
            }
            return w;
        });
        setContentView(root);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);

        pager.setCurrentItem(Math.max(0, Math.min(index, list.size() - 1)), false);
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override public void onPageSelected(int i) {
                stopVideo();
                update();
            }
        });
        update();
    }

    private LinearLayout.LayoutParams square() {
        return new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46));
    }

    private LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1); }

    private Media now() { return list.get(pager.getCurrentItem()); }

    private void update() {
        Media m = now();
        day.setText(new SimpleDateFormat("d MMMM yyyy", Locale.US).format(new Date(m.taken)));
        time.setText(new SimpleDateFormat("h:mm a", Locale.US).format(new Date(m.taken)));
        heart.setImageDrawable(new Icon(m.favorite ? Icon.HEART_FILLED : Icon.HEART, Color.WHITE));
        edit.setVisibility(m.video ? View.INVISIBLE : View.VISIBLE);
    }

    private void toggleChrome() {
        chrome = !chrome;
        top.setVisibility(chrome ? View.VISIBLE : View.GONE);
        bottom.setVisibility(chrome ? View.VISIBLE : View.GONE);
        if (chrome) getWindow().getInsetsController().show(WindowInsets.Type.systemBars());
        else getWindow().getInsetsController().hide(WindowInsets.Type.systemBars());
    }

    private void share() {
        Media m = now();
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType(m.mime)
                .putExtra(Intent.EXTRA_STREAM, m.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share"));
    }

    private void moreMenu() {
        Media m = now();
        String[] names = m.video ? new String[]{"Open with another app"}
                : new String[]{"Open with another app", "Set as wallpaper"};
        new android.app.AlertDialog.Builder(this).setItems(names, (d, i) -> {
            try {
                if (i == 0) {
                    startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(m.uri, m.mime)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                } else {
                    startActivity(WallpaperManager.getInstance(this).getCropAndSetWallpaperIntent(m.uri));
                }
            } catch (Exception e) {
                Toast.makeText(this, "No app can do that", Toast.LENGTH_SHORT).show();
            }
        }).show();
    }

    private void info() {
        Media m = now();
        StringBuilder s = new StringBuilder(m.name).append('\n').append(m.folder).append('\n')
                .append(new SimpleDateFormat("EEEE, d MMMM yyyy, h:mm a", Locale.US).format(new Date(m.taken)))
                .append('\n').append(m.width).append(" × ").append(m.height).append("  •  ")
                .append(Formatter.formatFileSize(this, m.size));
        if (!m.video) {
            try (InputStream in = getContentResolver().openInputStream(m.uri)) {
                ExifInterface e = new ExifInterface(in);
                String model = e.getAttribute(ExifInterface.TAG_MODEL);
                if (model != null) s.append("\n\nCamera: ").append(model);
                String f = e.getAttribute(ExifInterface.TAG_F_NUMBER);
                if (f != null) s.append("\nAperture: f/").append(f);
                String iso = e.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS);
                if (iso != null) s.append("\nISO: ").append(iso);
                String focal = e.getAttribute(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM);
                if (focal != null) s.append("\nFocal length: ").append(focal).append(" mm");
            } catch (Exception ignored) {
            }
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView details = Ui.text(this, s.toString(), 15, Ui.fg(this), false);
        details.setTextIsSelectable(true);
        box.addView(details);
        String words = Db.get(this).textOf(m.uri.toString());
        if (!words.isEmpty()) {
            TextView heading = Ui.text(this, "Text in this photo", 17, Ui.fg(this), true);
            heading.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 6));
            box.addView(heading);
            box.addView(Ui.pill(this, "Copy all text", v -> {
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("text", words));
                Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
            }), new LinearLayout.LayoutParams(-2, -2));
            TextView body = Ui.text(this, words, 14, Ui.grey(this), false);
            body.setTextIsSelectable(true);
            body.setPadding(0, Ui.dp(this, 8), 0, 0);
            box.addView(body);
        }
        Ui.sheet(this, "Info", box);
    }

    private void request(PendingIntent p, int code) {
        try {
            startIntentSenderForResult(p.getIntentSender(), code, null, 0, 0, 0);
        } catch (Exception e) {
            Toast.makeText(this, "Could not do that", Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (result != RESULT_OK) return;
        if (code == FAVORITE) {
            now().favorite = !now().favorite;
            update();
        } else if (code == TRASH) {
            int at = pager.getCurrentItem();
            list.remove(at);
            if (list.isEmpty()) {
                finish();
                return;
            }
            pager.getAdapter().notifyDataSetChanged();
            pager.setCurrentItem(Math.min(at, list.size() - 1), false);
            update();
        }
    }

    private void stopVideo() {
        if (playing != null) {
            playing.stopPlayback();
            ViewGroup parent = (ViewGroup) playing.getParent();
            if (parent != null) parent.removeView(playing);
            playing = null;
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (pager != null) out.putInt("index", pager.getCurrentItem());
    }

    @Override protected void onPause() {
        super.onPause();
        if (playing != null) playing.pause();
    }

    private class Pages extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override public int getItemCount() { return list.size(); }

        @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
            FrameLayout page = new FrameLayout(ViewerActivity.this);
            page.setLayoutParams(new RecyclerView.LayoutParams(-1, -1));
            return new RecyclerView.ViewHolder(page) { };
        }

        @Override public void onBindViewHolder(RecyclerView.ViewHolder h, int i) {
            FrameLayout page = (FrameLayout) h.itemView;
            page.removeAllViews();
            Media m = list.get(i);
            ZoomView image = new ZoomView(ViewerActivity.this);
            image.setActions(ViewerActivity.this::toggleChrome, ViewerActivity.this::finish);
            image.setContentDescription(m.name);
            page.addView(image, new FrameLayout.LayoutParams(-1, -1));
            Glide.with(image).load(m.uri).signature(new ObjectKey(m.modified)).override(3200, 3200).fitCenter()
                    .into(image);
            if (m.video) {
                ImageView play = Ui.icon(ViewerActivity.this, Icon.PLAY, Color.WHITE, "Play video", v -> {
                    stopVideo();
                    VideoView video = new VideoView(ViewerActivity.this);
                    MediaController controls = new MediaController(ViewerActivity.this);
                    controls.setAnchorView(video);
                    video.setMediaController(controls);
                    video.setVideoURI(m.uri);
                    page.addView(video, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
                    video.setOnPreparedListener(p -> {
                        image.setVisibility(View.INVISIBLE);
                        video.start();
                    });
                    video.setOnCompletionListener(p -> video.seekTo(0));
                    v.setVisibility(View.GONE);
                    playing = video;
                });
                play.setBackground(Ui.round(0x88000000, Ui.dp(ViewerActivity.this, 40)));
                play.setPadding(40, 40, 40, 40);
                int size = Ui.dp(ViewerActivity.this, 72);
                page.addView(play, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
            }
        }
    }
}
