package com.saad.apps;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Consumer;

/** Finds large and identical files. Only files reported by the last scan can be deleted. */
class Scanner {
    private final Map<String, File> known = new HashMap<>();
    private File root;

    synchronized JSONObject scan(File top, long min, Consumer<String> progress) throws Exception {
        root = top;
        known.clear();
        List<File> files = new ArrayList<>();
        Deque<File> dirs = new ArrayDeque<>();
        dirs.push(top);
        while (!dirs.isEmpty()) {
            File[] children = dirs.pop().listFiles();
            if (children == null) continue;
            for (File f : children) {
                if (f.getName().startsWith(".") || java.nio.file.Files.isSymbolicLink(f.toPath())) continue;
                if (f.isDirectory()) { if (!f.equals(new File(top, "Android"))) dirs.push(f); }
                else files.add(f);
            }
        }
        Map<Long, List<File>> bySize = new HashMap<>();
        for (File f : files) if (f.length() > 0) bySize.computeIfAbsent(f.length(), k -> new ArrayList<>()).add(f);
        Map<String, List<File>> same = new HashMap<>();
        int done = 0;
        byte[] buf = new byte[1 << 16];
        for (List<File> g : bySize.values()) {
            if (g.size() < 2) continue;
            for (File f : g) {
                if (++done % 50 == 0) progress.accept("মিলিয়ে দেখা হচ্ছে: " + done);
                try (InputStream in = new FileInputStream(f)) {
                    MessageDigest md = MessageDigest.getInstance("SHA-256");
                    for (int n; (n = in.read(buf)) > 0; ) md.update(buf, 0, n);
                    same.computeIfAbsent(f.length() + ":" + Arrays.toString(md.digest()), k -> new ArrayList<>()).add(f);
                } catch (java.io.IOException unreadable) { /* skip */ }
            }
        }
        List<List<File>> groups = new ArrayList<>();
        for (List<File> g : same.values()) if (g.size() > 1) groups.add(g);
        groups.sort((a, b) -> Long.compare(b.get(0).length() * (b.size() - 1), a.get(0).length() * (a.size() - 1)));
        JSONArray jg = new JSONArray();
        for (List<File> g : groups.subList(0, Math.min(200, groups.size()))) {
            JSONArray a = new JSONArray();
            for (File f : g) a.put(entry(f));
            jg.put(a);
        }
        files.sort((a, b) -> Long.compare(b.length(), a.length()));
        JSONArray big = new JSONArray();
        for (File f : files) {
            if (f.length() < min || big.length() >= 200) break;
            big.put(entry(f));
        }
        return new JSONObject().put("groups", jg).put("big", big).put("total", files.size());
    }

    private JSONObject entry(File f) throws JSONException {
        String rel = f.getAbsolutePath().substring(root.getAbsolutePath().length() + 1);
        known.put(rel, f);
        return new JSONObject().put("path", rel).put("size", f.length());
    }

    synchronized JSONObject delete(JSONArray paths) throws JSONException {
        JSONArray ok = new JSONArray();
        int failed = 0;
        for (int i = 0; i < paths.length(); i++) {
            String p = paths.getString(i);
            File f = known.get(p);
            if (f != null && f.delete()) ok.put(p);
            else failed++;
        }
        return new JSONObject().put("deleted", ok).put("failed", failed);
    }
}
