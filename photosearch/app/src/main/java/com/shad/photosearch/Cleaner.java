package com.shad.photosearch;

import android.app.AlertDialog;
import android.content.ContentUris;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.provider.Settings;
import android.content.ContentResolver;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.bumptech.glide.Glide;

import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Finds duplicates, big videos, old screenshots, APK files and big files, and removes the ones you pick. */
class Cleaner {

    static class Item {
        Uri uri;
        String name, path, mime;
        long size, modified;
        int type;
        boolean picked;
    }

    static class Group {
        String title, about;
        List<Item> items = new ArrayList<>();
        long size() { long s = 0; for (Item i : items) s += i.size; return s; }
    }

    private final ToolActivity a;
    private final List<Group> groups = new ArrayList<>();
    private Group open;
    private List<Item> pendingFiles = new ArrayList<>();

    Cleaner(ToolActivity a) { this.a = a; }

    void start() { scan(); }

    private void scan() {
        a.setPrimary(null, null);
        a.body.removeAllViews();
        a.showBusy("Looking through your phone…", -1);
        a.worker.execute(() -> {
            List<Group> found = find();
            a.main.post(() -> {
                groups.clear();
                groups.addAll(found);
                a.hideBusy();
                overview();
            });
        });
    }

    private List<Group> find() {
        List<Item> all = new ArrayList<>();
        String[] cols = {"_id", "media_type", "mime_type", "_display_name", "relative_path", "_size", "date_modified"};
        Bundle q = new Bundle();
        q.putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "_size > 0");
        try (Cursor c = a.getContentResolver().query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), cols, q, null)) {
            while (c != null && c.moveToNext()) {
                Item i = new Item();
                long id = c.getLong(0);
                i.type = c.getInt(1);
                i.mime = c.getString(2) == null ? "" : c.getString(2);
                i.name = c.getString(3) == null ? "" : c.getString(3);
                i.path = c.getString(4) == null ? "" : c.getString(4);
                i.size = c.getLong(5);
                i.modified = c.getLong(6) * 1000;
                Uri base = i.type == 1 ? MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                        : i.type == 3 ? MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                        : i.type == 2 ? MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                        : MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL);
                i.uri = ContentUris.withAppendedId(base, id);
                all.add(i);
            }
        } catch (Exception ignored) { }

        Group dup = new Group(), bigVideo = new Group(), shots = new Group(), apks = new Group(), bigFiles = new Group();
        dup.title = "Duplicate photos and videos";
        dup.about = "Exact copies. The oldest copy of each is kept and not ticked.";
        bigVideo.title = "Big videos";
        bigVideo.about = "Videos over 100 MB. Compress video can shrink them first.";
        shots.title = "Old screenshots";
        shots.about = "Screenshots older than 30 days.";
        apks.title = "APK files";
        apks.about = "App installer files that are usually not needed after installing.";
        bigFiles.title = "Big files";
        bigFiles.about = "Documents and other files over 50 MB.";
        long monthAgo = System.currentTimeMillis() - 30L * 24 * 3600 * 1000;

        Map<Long, List<Item>> bySize = new HashMap<>();
        for (Item i : all) {
            String n = i.name.toLowerCase(Locale.ROOT), p = i.path.toLowerCase(Locale.ROOT);
            boolean media = i.type == 1 || i.type == 3;
            if (media && i.size > 20_000) bySize.computeIfAbsent(i.size, k -> new ArrayList<>()).add(i);
            if (i.type == 3 && i.size > 100L << 20) bigVideo.items.add(i);
            if (i.type == 1 && p.contains("screenshot") && i.modified < monthAgo) shots.items.add(i);
            if (n.endsWith(".apk") || i.mime.equals("application/vnd.android.package-archive")) apks.items.add(i);
            else if (!media && i.type != 2 && i.size > 50L << 20) bigFiles.items.add(i);
        }
        for (List<Item> same : bySize.values()) {
            if (same.size() < 2) continue;
            Map<String, List<Item>> byHash = new HashMap<>();
            for (Item i : same) {
                String h = hash(i);
                if (h != null) byHash.computeIfAbsent(h, k -> new ArrayList<>()).add(i);
            }
            for (List<Item> copies : byHash.values()) {
                if (copies.size() < 2) continue;
                copies.sort((x, y) -> Long.compare(x.modified, y.modified));
                for (int k = 0; k < copies.size(); k++) {
                    copies.get(k).picked = k > 0;
                    dup.items.add(copies.get(k));
                }
            }
        }
        for (Item i : bigVideo.items) i.picked = false;
        for (Item i : shots.items) i.picked = true;
        for (Item i : apks.items) i.picked = true;
        List<Group> out = new ArrayList<>();
        out.add(dup);
        out.add(bigVideo);
        out.add(shots);
        out.add(apks);
        out.add(bigFiles);
        return out;
    }

    /** Fingerprint from the first and last 64 KB, enough to tell exact copies apart. */
    private String hash(Item i) {
        try (ParcelFileDescriptor pfd = a.getContentResolver().openFileDescriptor(i.uri, "r")) {
            if (pfd == null) return null;
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            try (FileInputStream in = new FileInputStream(pfd.getFileDescriptor()); FileChannel ch = in.getChannel()) {
                ByteBuffer buf = ByteBuffer.allocate(65536);
                ch.read(buf, 0);
                buf.flip();
                md.update(buf);
                buf.clear();
                ch.read(buf, Math.max(0, i.size - 65536));
                buf.flip();
                md.update(buf);
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private void overview() {
        open = null;
        a.body.removeAllViews();
        a.setPrimary(null, null);
        long total = 0;
        for (Group g : groups) for (Item i : g.items) if (i.picked) total += i.size;
        a.body.addView(a.note("Nothing is removed until you choose. Photos and videos go to Recently Deleted for 30 days first."));
        if (!Environment.isExternalStorageManager()) {
            a.body.addView(a.bigButton("!", "Allow all files access", "Needed to find APK and big files", Tools.COLORS[Tools.CLEAN], v ->
                    a.startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:" + a.getPackageName())))));
        }
        for (Group g : groups) {
            String sub = g.items.isEmpty() ? "Nothing found" : g.items.size() + (g.items.size() == 1 ? " file" : " files") + " · " + Tools.size(g.size());
            a.body.addView(a.bigButton(String.valueOf(g.items.size()), g.title, sub, Tools.COLORS[groups.indexOf(g) % Tools.COLORS.length], v -> {
                if (!g.items.isEmpty()) show(g);
            }));
        }
        a.body.addView(a.bigButton("↻", "Look again", "Scan the phone once more", Tools.COLORS[Tools.SCAN], v -> scan()));
    }

    private void show(Group g) {
        open = g;
        a.body.removeAllViews();
        a.body.addView(a.heading(g.title));
        a.body.addView(a.note(g.about));
        LinearLayout row = new LinearLayout(a);
        row.addView(a.smallButton("‹ All groups", v -> overview()));
        row.addView(new View(a), new LinearLayout.LayoutParams(a.dp(8), 1));
        row.addView(a.smallButton("Tick all", v -> { for (Item i : g.items) i.picked = true; show(g); }));
        row.addView(new View(a), new LinearLayout.LayoutParams(a.dp(8), 1));
        row.addView(a.smallButton("Untick all", v -> { for (Item i : g.items) i.picked = false; show(g); }));
        a.body.addView(row);
        int shown = 0;
        for (Item i : g.items) {
            if (shown++ >= 400) { a.body.addView(a.note("Showing the first 400.")); break; }
            a.body.addView(line(i));
        }
        updateButton();
    }

    private View line(Item i) {
        LinearLayout l = new LinearLayout(a);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(a.dp(10), a.dp(8), a.dp(10), a.dp(8));
        l.setBackground(Ui.panel(a, a.dp(16)));
        ImageView t = new ImageView(a);
        t.setScaleType(ImageView.ScaleType.CENTER_CROP);
        t.setBackground(Ui.aurora(a.dp(10)));
        t.setClipToOutline(true);
        if (i.type == 1 || i.type == 3) Glide.with(a).load(i.uri).centerCrop().into(t);
        l.addView(t, new LinearLayout.LayoutParams(a.dp(52), a.dp(52)));
        LinearLayout words = new LinearLayout(a);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(a.dp(12), 0, a.dp(6), 0);
        TextView n = Ui.text(a, i.name, 14, Ui.fg(a), true);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        words.addView(n);
        words.addView(Ui.text(a, Tools.size(i.size) + " · " + i.path, 12, Ui.grey(a), false));
        l.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        CheckBox box = new CheckBox(a);
        box.setChecked(i.picked);
        box.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.BLUE));
        box.setOnCheckedChangeListener((b, on) -> { i.picked = on; updateButton(); });
        l.addView(box);
        l.setOnClickListener(v -> box.toggle());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, a.dp(4), 0, a.dp(4));
        l.setLayoutParams(lp);
        return l;
    }

    private void updateButton() {
        if (open == null) return;
        int n = 0;
        long s = 0;
        for (Item i : open.items) if (i.picked) { n++; s += i.size; }
        if (n == 0) a.setPrimary(null, null);
        else a.setPrimary("Remove " + n + " · " + Tools.size(s), this::remove);
    }

    private void remove() {
        List<Uri> media = new ArrayList<>();
        pendingFiles = new ArrayList<>();
        for (Item i : open.items) {
            if (!i.picked) continue;
            if (i.type == 1 || i.type == 3 || i.type == 2) media.add(i.uri);
            else pendingFiles.add(i);
        }
        if (!media.isEmpty()) {
            // Photos, videos and audio go to Recently Deleted; Android asks you to confirm.
            a.askSystem(MediaStore.createTrashRequest(a.getContentResolver(), media, true));
        } else {
            afterDelete(true);
        }
    }

    void afterDelete(boolean ok) {
        if (!ok || pendingFiles.isEmpty()) {
            if (ok) scan();
            return;
        }
        long s = 0;
        for (Item i : pendingFiles) s += i.size;
        new AlertDialog.Builder(a).setTitle("Delete " + pendingFiles.size() + (pendingFiles.size() == 1 ? " file?" : " files?"))
                .setMessage(Tools.size(s) + ". These files cannot be brought back.")
                .setPositiveButton("Delete", (d, w) -> {
                    int failed = 0;
                    for (Item i : pendingFiles) {
                        boolean gone = false;
                        try { gone = a.getContentResolver().delete(i.uri, null, null) > 0; } catch (Exception ignored) { }
                        if (!gone) {
                            File f = new File(Environment.getExternalStorageDirectory(), i.path + i.name);
                            gone = f.delete();
                        }
                        if (!gone) failed++;
                    }
                    if (failed > 0) a.toast(failed + " could not be deleted. Allow all files access and try again.");
                    pendingFiles.clear();
                    scan();
                })
                .setNegativeButton("Cancel", (d, w) -> scan()).show();
    }
}
