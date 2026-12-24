package com.shad.photosearch;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.List;

/** One photo or video from the phone. */
public class Media {

    public long id, taken, modified, size, duration, bucket;
    /** When it came onto this phone, in seconds. */
    public long added;
    public int width, height;
    public boolean video, favorite;
    public String name = "", folder = "", album = "", mime = "", path = "";
    /** When Android removes it from the bin, in seconds. */
    public long expires;
    public Uri uri;

    /** Oldest first, the way the library is shown. */
    public static List<Media> load(ContentResolver resolver, boolean trashed) {
        List<Media> out = new ArrayList<>();
        String[] columns = {"_id", "media_type", "mime_type", "_display_name", "relative_path", "bucket_id",
                "bucket_display_name", "datetaken", "date_modified", "_size", "width", "height", "duration",
                "is_favorite", "_data", "date_expires", "date_added"};
        Bundle args = new Bundle();
        args.putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "media_type IN (1,3)");
        if (trashed) args.putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY);
        try (Cursor c = resolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), columns, args, null)) {
            if (c == null) return out;
            while (c.moveToNext()) {
                Media m = new Media();
                m.id = c.getLong(0);
                m.video = c.getInt(1) == 3;
                m.mime = c.getString(2);
                m.name = c.getString(3) == null ? "" : c.getString(3);
                m.folder = c.getString(4) == null ? "" : c.getString(4);
                m.bucket = c.getLong(5);
                m.album = c.getString(6) == null ? "Internal storage" : c.getString(6);
                m.modified = c.getLong(8);
                m.taken = c.getLong(7) > 0 ? c.getLong(7) : m.modified * 1000;
                m.size = c.getLong(9);
                m.width = c.getInt(10);
                m.height = c.getInt(11);
                m.duration = c.getLong(12);
                m.favorite = c.getInt(13) == 1;
                m.path = c.getString(14) == null ? "" : c.getString(14);
                m.expires = c.getLong(15);
                m.added = c.getLong(16);
                if (m.mime == null) m.mime = m.video ? "video/*" : "image/*";
                m.uri = ContentUris.withAppendedId(m.video
                        ? MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                        : MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), m.id);
                out.add(m);
            }
        } catch (SecurityException ignored) {
        }
        out.sort((a, b) -> Long.compare(a.taken, b.taken));
        return out;
    }

    public static String clock(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? String.format(java.util.Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60);
    }
}
