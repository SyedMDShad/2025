package com.shad.photosearch;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.database.Cursor;
import android.view.Gravity;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.OptIn;
import androidx.media3.common.Effect;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.audio.ChannelMixingAudioProcessor;
import androidx.media3.common.audio.ChannelMixingMatrix;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.Brightness;
import androidx.media3.effect.Contrast;
import androidx.media3.effect.HslAdjustment;
import androidx.media3.effect.Presentation;
import androidx.media3.effect.RgbAdjustment;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;
import androidx.media3.transformer.VideoEncoderSettings;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Video editor, video compressor and audio editor, all built on Media3 Transformer. No length limit. */
@OptIn(markerClass = UnstableApi.class)
public class MediaTools {

    public static class Clip {
        Uri uri;
        String name = "";
        long dur, start, end, bytes;
        int w, h;
        boolean video, sound;
        Bitmap thumb;
        /** the marked part is taken out instead of kept; soft beginning and end in ms */
        boolean out;
        long soft0, soft1;
        Runnable told;
    }

    private final ToolActivity a;
    private final boolean audio, compress;
    private final List<Clip> clips = new ArrayList<>();
    private LinearLayout list;
    private TextView estimate;
    private ExoPlayer player;
    private TextureView surface;
    private Transformer transformer;
    private final ProgressHolder progress = new ProgressHolder();

    // Settings
    private int crop = 0, quality = 1, brightness = 0, contrast = 0, glow = 0, volume = 100, compressLevel = 1;
    private boolean mute;
    /** step of CutCard.RATES; -1 until the first file is known */
    private int rate = -1;
    private Clip playing;
    private boolean raw;
    private int queue;
    private long savedBefore, savedAfter;

    static final String[] CROPS = {"Original", "9:16", "1:1", "4:5", "16:9"};
    static final float[] CROP_VALUES = {0, 9f / 16f, 1f, 4f / 5f, 16f / 9f};
    static final String[] QUALITY = {"Same as video", "1080p", "720p", "480p"};
    static final int[] SHORT_SIDE = {0, 1080, 720, 480};
    static final String[] LEVELS = {"High (1080p)", "Balanced (720p)", "Small (480p)"};

    MediaTools(ToolActivity a) {
        this.a = a;
        audio = a.tool == Tools.AUDIO;
        compress = a.tool == Tools.COMPRESS;
    }

    void start() {
        a.body.removeAllViews();
        a.setPrimary(null, null);
        if (audio) {
            a.body.addView(a.note("Cut to the tenth of a second, join, fade, change the volume, or take the sound out of a video."));
            a.body.addView(a.bigButton("♫", "Add audio or video files", "Pick one or many", Tools.COLORS[Tools.AUDIO], v -> a.pickAudio()));
        } else if (compress) {
            a.body.addView(a.note("The smaller video is saved as a copy. The original stays."));
            a.body.addView(a.bigButton("⇲", "Choose videos", "One or many", Tools.COLORS[Tools.COMPRESS], v -> a.pickMedia("video/*", 50)));
        } else {
            a.body.addView(a.note("Join clips, cut each one, crop the shape, brighten, add skin glow and change the sound. No length limit. Saved as a new video."));
            a.body.addView(a.bigButton("▶", "Add videos", "Pick one or many, in order", Tools.COLORS[Tools.VIDEO], v -> a.pickMedia("video/*", 50)));
        }
    }

    void picked(List<Uri> uris) {
        a.showBusy("Reading " + uris.size() + (uris.size() == 1 ? " file…" : " files…"), -1);
        a.worker.execute(() -> {
            List<Clip> found = new ArrayList<>();
            for (Uri u : uris) {
                Clip c = probe(u);
                if (c != null) found.add(c);
            }
            a.main.post(() -> {
                a.hideBusy();
                if (found.isEmpty()) { a.toast("Could not read those files."); return; }
                clips.addAll(found);
                screen();
            });
        });
    }

    private Clip probe(Uri u) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(a, u);
            Clip c = new Clip();
            c.uri = u;
            c.dur = parse(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            c.video = "yes".equals(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO));
            c.sound = "yes".equals(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO));
            if (c.video) {
                int w = (int) parse(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                int h = (int) parse(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                long rot = parse(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION));
                c.w = rot == 90 || rot == 270 ? h : w;
                c.h = rot == 90 || rot == 270 ? w : h;
                Bitmap f = r.getScaledFrameAtTime(Math.min(1_000_000, c.dur * 500), MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 320, 320);
                c.thumb = f;
            }
            c.end = c.dur;
            try (Cursor cur = a.getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
                if (cur != null && cur.moveToFirst()) {
                    c.name = cur.getString(0) == null ? "" : cur.getString(0);
                    c.bytes = cur.getLong(1);
                }
            }
            if (c.dur <= 0 || (!c.video && !c.sound)) return null;
            if (!audio && !c.video) return null;
            return c;
        } catch (Exception e) {
            return null;
        } finally {
            try { r.release(); } catch (Exception ignored) { }
        }
    }

    private static long parse(String s) {
        try { return s == null ? 0 : Long.parseLong(s.trim()); } catch (Exception e) { return 0; }
    }

    // ---------------------------------------------------------------- screen

    private void screen() {
        a.body.removeAllViews();
        if (!compress) {
            if (!audio) {
                FrameLayout frame = new FrameLayout(a);
                frame.setBackground(Ui.round(Color.BLACK, a.dp(20)));
                frame.setClipToOutline(true);
                surface = new TextureView(a);
                frame.addView(surface, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
                int w = a.getResources().getDisplayMetrics().widthPixels - a.dp(36);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, w * 9 / 16);
                lp.setMargins(0, a.dp(4), 0, a.dp(8));
                a.body.addView(frame, lp);
                frame.setOnClickListener(v -> { if (player != null) { if (player.isPlaying()) player.pause(); else player.play(); } });
            }
            a.body.addView(a.note(audio ? "Move the two handles, or tap a time and write it. Files are joined in this order."
                    : "Tap a clip to preview it. Tap the video to pause. Clips are joined in this order."));
        }
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        a.body.addView(list);
        drawList();
        a.body.addView(a.bigButton("+", compress ? "Add more videos" : "Add more", "They go at the end",
                Tools.COLORS[a.tool], v -> { if (audio) a.pickAudio(); else a.pickMedia("video/*", 50); }));
        if (compress) {
            a.body.addView(a.heading("Size"));
            a.body.addView(a.chips(LEVELS, compressLevel, v -> { compressLevel = v; updateEstimate(); }));
            estimate = a.note("");
            a.body.addView(estimate);
            updateEstimate();
            a.setPrimary("Compress " + clips.size() + (clips.size() == 1 ? " video" : " videos"), this::compressAll);
            return;
        }
        if (!audio) {
            a.body.addView(a.heading("Shape"));
            a.body.addView(a.chips(CROPS, crop, v -> { crop = v; previewEffects(); }));
            a.body.addView(a.heading("Quality"));
            a.body.addView(a.chips(QUALITY, quality, v -> quality = v));
            a.body.addView(a.heading("Look"));
            a.body.addView(a.slider("Brightness", -50, 50, brightness, v -> { brightness = v; previewEffects(); }));
            a.body.addView(a.slider("Contrast", -50, 50, contrast, v -> { contrast = v; previewEffects(); }));
            a.body.addView(a.slider("Skin glow", 0, 100, glow, v -> { glow = v; previewEffects(); }));
            a.body.addView(a.heading("Sound"));
            a.body.addView(a.chips(new String[]{"Keep sound", "Mute"}, mute ? 1 : 0, v -> mute = v == 1));
        }
        a.body.addView(a.slider("Volume %", 0, 200, volume, v -> { volume = v; if (player != null) player.setVolume(Math.min(1f, v / 100f)); }));
        if (audio) {
            a.body.addView(a.heading("Quality"));
            String[] names = new String[CutCard.RATES.length];
            for (int i = 0; i < names.length; i++) names[i] = CutCard.RATES[i] + " kbps";
            a.body.addView(a.chips(names, rate(), v -> { rate = v; for (Clip c : clips) if (c.told != null) c.told.run(); updateEstimate(); }));
            estimate = a.note("");
            a.body.addView(estimate);
            updateEstimate();
        }
        a.setPrimary(audio ? "Save audio" : "Save video", this::export);
        if (!audio && !clips.isEmpty()) play(clips.get(0));
    }

    private void drawList() {
        list.removeAllViews();
        for (int i = 0; i < clips.size(); i++) list.addView(card(i));
        if (estimate != null) updateEstimate();
        if (compress) a.setPrimary("Compress " + clips.size() + (clips.size() == 1 ? " video" : " videos"), this::compressAll);
    }

    private View card(int index) {
        Clip c = clips.get(index);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(a.dp(12), a.dp(12), a.dp(12), a.dp(8));
        box.setBackground(Ui.panel(a, a.dp(18)));
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView thumb = new ImageView(a);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumb.setBackground(Ui.aurora(a.dp(12)));
        thumb.setClipToOutline(true);
        if (c.thumb != null) thumb.setImageBitmap(c.thumb);
        else thumb.setImageDrawable(new Icon(Icon.PLAY, Color.WHITE));
        top.addView(thumb, new LinearLayout.LayoutParams(a.dp(56), a.dp(56)));
        LinearLayout words = new LinearLayout(a);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(a.dp(12), 0, a.dp(6), 0);
        TextView name = Ui.text(a, (index + 1) + ". " + c.name, 15, Ui.fg(a), true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        words.addView(name);
        TextView info = Ui.text(a, "", 13, Ui.grey(a), false);
        words.addView(info);
        top.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        if (clips.size() > 1 && !compress) {
            top.addView(tiny("↑", v -> { if (index > 0) { Collections.swap(clips, index, index - 1); drawList(); } }));
            top.addView(tiny("↓", v -> { if (index < clips.size() - 1) { Collections.swap(clips, index, index + 1); drawList(); } }));
        }
        top.addView(tiny("✕", v -> { clips.remove(index); if (clips.isEmpty()) start(); else drawList(); }));
        box.addView(top);
        Runnable describe = () -> info.setText(compress
                ? Tools.size(c.bytes) + "  ·  " + c.w + "×" + c.h + "  ·  " + Media.clock(c.dur)
                : audio ? Media.clock(c.dur) + (c.bytes > 0 ? "  ·  " + Tools.size(c.bytes) : "") + (c.video ? "  ·  video" : "")
                : Media.clock(c.start) + " to " + Media.clock(c.end) + "  ·  " + Media.clock(c.end - c.start)
                + (c.video ? "" : "  ·  sound only"));
        describe.run();
        if (!compress) {
            if (audio) box.addView(CutCard.view(a, this, c, this::updateEstimate));
            else {
                box.addView(trim("Start", c, true, describe));
                box.addView(trim("End", c, false, describe));
                box.setOnClickListener(v -> play(c));
            }
            if (audio) {
                LinearLayout row = new LinearLayout(a);
                row.addView(a.smallButton("▶ Play the cut version", v -> play(c)));
                row.addView(new View(a), new LinearLayout.LayoutParams(a.dp(8), 1));
                row.addView(a.smallButton("Pause", v -> { if (player != null) { if (player.isPlaying()) player.pause(); else if (playing == c) player.play(); if (c.told != null) c.told.run(); } }));
                row.setPadding(0, a.dp(4), 0, a.dp(4));
                box.addView(row);
            }
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, a.dp(5), 0, a.dp(5));
        box.setLayoutParams(lp);
        return box;
    }

    private TextView tiny(String label, View.OnClickListener click) {
        TextView t = Ui.text(a, label, 18, Ui.BLUE, true);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(click);
        t.setLayoutParams(new LinearLayout.LayoutParams(a.dp(38), a.dp(44)));
        return t;
    }

    private View trim(String label, Clip c, boolean start, Runnable changed) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = Ui.text(a, label, 13, Ui.grey(a), true);
        row.addView(l, new LinearLayout.LayoutParams(a.dp(44), -2));
        SeekBar s = new SeekBar(a);
        s.setMax(1000);
        s.setProgress((int) ((start ? c.start : c.end) * 1000 / Math.max(1, c.dur)));
        s.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.BLUE));
        s.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.BLUE));
        com.shad.syed.core.Soft.INSTANCE.seek(s);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean user) {
                if (!user) return;
                long t = c.dur * p / 1000;
                if (start) c.start = Math.min(t, c.end - 500);
                else c.end = Math.max(t, c.start + 500);
                c.start = Math.max(0, c.start);
                c.end = Math.min(c.dur, c.end);
                changed.run();
            }
            public void onStartTrackingTouch(SeekBar sb) { }
            public void onStopTrackingTouch(SeekBar sb) {
                if (player != null) { play(c); if (!start) player.seekTo(Math.max(0, c.end - c.start - 2000)); }
            }
        });
        row.addView(s, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    // ---------------------------------------------------------------- preview

    private void play(Clip c) {
        if (player == null) {
            player = new ExoPlayer.Builder(a).build();
            if (surface != null) player.setVideoTextureView(surface);
        }
        player.setVolume(Math.min(1f, volume / 100f));
        player.stop();
        if (!audio) player.setVideoEffects(effects(0, 0));
        playing = c;
        raw = false;
        if (audio && c.out) {
            player.clearMediaItems();
            for (long[] p : parts(c)) player.addMediaItem(item(c, p[0], p[1]));
        } else player.setMediaItem(item(c));
        player.prepare();
        player.play();
        if (c.told != null) c.told.run();
    }

    /** the whole file from one place on, to find the right moment for a cut */
    void from(Clip c, long at) {
        play(c);
        raw = true;
        player.setMediaItem(MediaItem.fromUri(c.uri), at);
        player.prepare();
        player.play();
    }

    /** the place of the file that is heard now; -1 when this file is not the one playing */
    long at(Clip c) {
        if (player == null || playing != c || player.getPlaybackState() != androidx.media3.common.Player.STATE_READY) return -1;
        long p = player.getCurrentPosition();
        if (raw) return p;
        if (!c.out) return c.start + p;
        List<long[]> l = parts(c);
        int i = player.getCurrentMediaItemIndex();
        return i < l.size() ? l.get(i)[0] + p : -1;
    }

    boolean live(Clip c) {
        return player != null && playing == c && player.getPlayWhenReady() && player.getPlaybackState() != androidx.media3.common.Player.STATE_ENDED && player.getPlaybackState() != androidx.media3.common.Player.STATE_IDLE;
    }

    int rate() {
        if (rate < 0 && !clips.isEmpty()) rate = CutCard.fits(clips.get(0).bytes, clips.get(0).dur, clips.get(0).video);
        return Math.max(0, rate);
    }

    /** what stays of a file: one piece, or the two around the part that is taken out */
    static List<long[]> parts(Clip c) {
        List<long[]> l = new ArrayList<>();
        if (!c.out) l.add(new long[]{c.start, c.end});
        else {
            if (c.start >= 50) l.add(new long[]{0, c.start});
            if (c.dur - c.end >= 50) l.add(new long[]{c.end, c.dur});
        }
        return l;
    }

    private void previewEffects() {
        if (player == null || audio) return;
        long at = player.getCurrentPosition();
        boolean playing = player.isPlaying();
        player.stop();
        player.setVideoEffects(effects(0, 0));
        player.prepare();
        player.seekTo(at);
        if (playing) player.play();
    }

    private MediaItem item(Clip c) { return item(c, c.start, c.end); }

    private MediaItem item(Clip c, long from, long to) {
        return new MediaItem.Builder().setUri(c.uri)
                .setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(from).setEndPositionMs(to).build())
                .build();
    }

    /** The colour effects plus, for saving, the final frame size. */
    private List<Effect> effects(int width, int height) {
        List<Effect> fx = new ArrayList<>();
        if (brightness != 0) fx.add(new Brightness(brightness / 100f));
        if (contrast != 0) fx.add(new Contrast(contrast / 100f));
        if (glow > 0) {
            float g = glow / 100f;
            fx.add(new HslAdjustment.Builder().adjustLightness(10 * g).adjustSaturation(-6 * g).build());
            fx.add(new RgbAdjustment.Builder().setRedScale(1 + 0.05f * g).setGreenScale(1 + 0.02f * g).setBlueScale(1 - 0.02f * g).build());
            fx.add(new Brightness(0.05f * g));
        }
        if (width > 0) {
            fx.add(Presentation.createForWidthAndHeight(width, height,
                    crop == 0 ? Presentation.LAYOUT_SCALE_TO_FIT : Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP));
        } else if (crop != 0) {
            fx.add(Presentation.createForAspectRatio(CROP_VALUES[crop], Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP));
        }
        return fx;
    }

    private List<AudioProcessor> volumeFx() {
        List<AudioProcessor> list = new ArrayList<>();
        if (volume != 100) {
            float v = volume / 100f;
            ChannelMixingAudioProcessor p = new ChannelMixingAudioProcessor();
            p.putChannelMixingMatrix(ChannelMixingMatrix.create(1, 1).scaleBy(v));
            p.putChannelMixingMatrix(ChannelMixingMatrix.create(2, 2).scaleBy(v));
            list.add(p);
        }
        return list;
    }

    // ---------------------------------------------------------------- saving

    /** Frame size for the whole video: from the first clip, the chosen shape and quality. Always even numbers. */
    private int[] size(Clip first, int shapeIndex, int shortSide) {
        float aspect = shapeIndex == 0 ? first.w / (float) Math.max(1, first.h) : CROP_VALUES[shapeIndex];
        int own = Math.min(first.w, first.h);
        int s = shortSide <= 0 ? Math.min(own, 2160) : Math.min(shortSide, Math.max(own, 240));
        int w, h;
        if (aspect >= 1) { h = s; w = Math.round(s * aspect); } else { w = s; h = Math.round(s / aspect); }
        return new int[]{w & ~1, h & ~1};
    }

    private void export() {
        if (clips.isEmpty()) return;
        if (player != null) player.pause();
        List<EditedMediaItem> items = new ArrayList<>();
        int[] wh = audio ? new int[]{0, 0} : size(clips.get(0), crop, SHORT_SIDE[quality]);
        long total = 0;
        if (audio) for (Clip c : clips) {
            List<long[]> parts = parts(c);
            for (int i = 0; i < parts.size(); i++) {
                long[] p = parts.get(i);
                long ms = p[1] - p[0];
                total += ms;
                List<AudioProcessor> fx = new ArrayList<>();
                if (volume != 100 || c.soft0 > 0 || c.soft1 > 0)
                    fx.add(new Fades(volume / 100f, i == 0 ? Math.min(c.soft0, ms) : 0, i == parts.size() - 1 ? Math.min(c.soft1, ms) : 0, ms));
                items.add(new EditedMediaItem.Builder(item(c, p[0], p[1])).setRemoveVideo(true)
                        .setEffects(new Effects(fx, new ArrayList<Effect>())).build());
            }
        }
        if (items.isEmpty() && audio) { a.toast("Nothing is left to save. Change the part that is taken out."); return; }
        if (!audio) for (Clip c : clips) {
            EditedMediaItem.Builder b = new EditedMediaItem.Builder(item(c))
                    .setEffects(new Effects(mute ? new ArrayList<AudioProcessor>() : volumeFx(), effects(wh[0], wh[1])));
            if (mute) b.setRemoveAudio(true);
            items.add(b.build());
            total += c.end - c.start;
        }
        Composition.Builder cb = new Composition.Builder(new EditedMediaItemSequence(items));
        if (!audio && !mute) cb.experimentalSetForceAudioTrack(true);
        if (!audio) cb.setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL);
        File out = new File(a.getCacheDir(), (audio ? "Audio_" : "Video_") + Tools.stamp() + (audio ? ".m4a" : ".mp4"));
        int bitrate = audio ? 0 : (int) Math.min(40_000_000, wh[0] * (long) wh[1] * 30 * 0.12);
        run(cb.build(), out, bitrate, (audio ? "Saving audio" : "Saving video") + " (" + Media.clock(total) + ")", file -> {
            try {
                android.net.Uri u = Tools.saveMedia(a, file, audio);
                a.main.post(() -> a.saved(u, audio ? "The audio" : "The video"));
            } catch (Exception e) {
                a.main.post(() -> { a.hideBusy(); a.toast("Could not save: " + e.getMessage()); });
            }
        });
    }

    private void updateEstimate() {
        if (estimate == null) return;
        if (audio) {
            long all = 0, had = 0;
            for (Clip c : clips) { all += CutCard.long_(c); had += c.bytes; }
            estimate.setText("Now " + Tools.size(had) + ". Saved about " + Tools.size(CutCard.about(all, rate())) + ", " + CutCard.time(all) + " long, as a new file. The original stays.");
            return;
        }
        long ms = 0, before = 0;
        for (Clip c : clips) { ms += c.dur; before += c.bytes; }
        long bits = compressBitrate() + 128_000L;
        long after = bits * ms / 8000;
        estimate.setText("Now " + Tools.size(before) + ". After about " + Tools.size(Math.min(after, before)) + ".");
    }

    private int compressBitrate() { return new int[]{4_500_000, 2_000_000, 900_000}[compressLevel]; }

    private void compressAll() {
        if (clips.isEmpty()) return;
        queue = 0;
        savedBefore = 0;
        savedAfter = 0;
        compressNext();
    }

    private void compressNext() {
        if (queue >= clips.size()) {
            a.hideBusy();
            new android.app.AlertDialog.Builder(a).setTitle("Done")
                    .setMessage(clips.size() + (clips.size() == 1 ? " video" : " videos") + " compressed: " + Tools.size(savedBefore)
                            + " became " + Tools.size(savedAfter) + ". New copies are in Movies / " + Tools.FOLDER
                            + ". The originals are unchanged; you can delete them yourself if you want the space.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        Clip c = clips.get(queue);
        int[] wh = size(c, 0, new int[]{1080, 720, 480}[compressLevel]);
        EditedMediaItem item = new EditedMediaItem.Builder(MediaItem.fromUri(c.uri))
                .setEffects(new Effects(new ArrayList<AudioProcessor>(), Collections.<Effect>singletonList(
                        Presentation.createForWidthAndHeight(wh[0], wh[1], Presentation.LAYOUT_SCALE_TO_FIT))))
                .build();
        Composition comp = new Composition.Builder(new EditedMediaItemSequence(Collections.singletonList(item)))
                .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL).build();
        String base = c.name.replaceAll("\\.[^.]*$", "");
        File out = new File(a.getCacheDir(), (base.isEmpty() ? "Video" : base) + "_small_" + Tools.stamp() + ".mp4");
        run(comp, out, compressBitrate(), "Compressing " + (queue + 1) + " of " + clips.size(), file -> {
            long small = file.length();
            String problem = null;
            try { Tools.saveMedia(a, file, false); } catch (Exception e) { problem = e.getMessage(); }
            String why = problem;
            a.main.post(() -> {
                if (why != null) a.toast("Could not save: " + why);
                savedBefore += c.bytes;
                savedAfter += small;
                queue++;
                compressNext();
            });
        });
    }

    interface Done { void on(File f); }

    private void run(Composition comp, File out, int bitrate, String label, Done done) {
        out.getParentFile().mkdirs();
        Transformer.Builder tb = new Transformer.Builder(a).setAudioMimeType(MimeTypes.AUDIO_AAC);
        if (audio) tb.setEncoderFactory(new CutCard.Rate(a, CutCard.RATES[rate()]));
        if (bitrate > 0) {
            tb.setVideoMimeType(MimeTypes.VIDEO_H264);
            tb.setEncoderFactory(new DefaultEncoderFactory.Builder(a)
                    .setRequestedVideoEncoderSettings(new VideoEncoderSettings.Builder().setBitrate(bitrate).build())
                    .setEnableFallback(true).build());
        }
        tb.addListener(new Transformer.Listener() {
            @Override public void onCompleted(Composition c, ExportResult r) {
                transformer = null;
                a.showBusy("Saving the new file…", -1);
                a.worker.execute(() -> done.on(out));
            }

            @Override public void onError(Composition c, ExportResult r, ExportException e) {
                transformer = null;
                out.delete();
                a.hideBusy();
                a.toast("Could not finish: " + e.getMessage());
            }
        });
        transformer = tb.build();
        a.showBusy(label + "…\nKeep this screen open.", 0);
        a.busy.setOnLongClickListener(v -> {
            if (transformer != null) { transformer.cancel(); transformer = null; out.delete(); a.hideBusy(); a.toast("Stopped"); }
            return true;
        });
        transformer.start(comp, out.getAbsolutePath());
        a.main.post(new Runnable() {
            @Override public void run() {
                if (transformer == null) return;
                if (transformer.getProgress(progress) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    a.showBusy(label + "… " + progress.progress + "%\nKeep this screen open. Press and hold to stop.", progress.progress);
                }
                a.main.postDelayed(this, 400);
            }
        });
    }

    void release() {
        if (transformer != null) transformer.cancel();
        if (player != null) player.release();
        player = null;
    }
}
