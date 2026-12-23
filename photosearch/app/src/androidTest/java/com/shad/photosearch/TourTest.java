package com.shad.photosearch;

import static org.junit.Assert.*;

import android.app.Instrumentation;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.*;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.OutputStream;
import java.util.*;
import java.util.regex.Pattern;

/** Goes through the points the owner listed, one after the other. A step that fails does not stop the next one. */
@RunWith(AndroidJUnit4.class)
public class TourTest {
    final Instrumentation in = InstrumentationRegistry.getInstrumentation();
    final UiDevice d = UiDevice.getInstance(in);
    final Context c = in.getTargetContext();
    final File root = Environment.getExternalStorageDirectory(), cam = new File(root, "DCIM/Camera");
    final StringBuilder bad = new StringBuilder();
    int shot;

    interface Step { void go() throws Exception; }

    void step(String name, Step s) {
        try { s.go(); Log.i("TOUR", "PASS " + name); in.sendStatus(0, bundle("TOUR PASS " + name)); }
        catch (Throwable t) { Log.i("TOUR", "FAIL " + name + ": " + t, t); in.sendStatus(0, bundle("TOUR FAIL " + name + ": " + t)); bad.append(name).append(": ").append(t.getMessage()).append("\n"); pic("fail"); }
    }
    static android.os.Bundle bundle(String s) { android.os.Bundle b = new android.os.Bundle(); b.putString("tour", s); return b; }
    void pic(String n) { d.waitForIdle(1200); sleep(350); File f = new File(c.getExternalFilesDir("tour"), String.format(Locale.US, "%02d-%s.png", ++shot, n)); d.takeScreenshot(f); }
    static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) { } }
    UiObject2 see(BySelector s) { UiObject2 o = d.wait(Until.findObject(s), 7000); assertNotNull("not on the screen: " + s, o); return o; }
    void tap(String text) { see(By.text(text)).click(); sleep(350); }
    void tapDesc(String x) { see(By.desc(x)).click(); sleep(350); }
    void gone(BySelector s) { assertTrue("still on the screen: " + s, d.wait(Until.gone(s), 9000)); }
    void start() { c.startActivity(new Intent(c, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)); d.wait(Until.hasObject(By.pkg(c.getPackageName())), 8000); sleep(1200); }
    /** the bar at the bottom takes the finger itself */
    void tab(int i) { int w = d.getDisplayWidth(); UiObject2 b = see(By.desc(new String[]{"Photos", "Albums", "Search", "Tools"}[i])); Rect r = b.getVisibleBounds(); d.click(r.centerX(), r.centerY()); sleep(700); }
    static final Pattern CELL = Pattern.compile("(Photo|Video) .*");
    List<UiObject2> cells() { see(By.desc(CELL)); List<UiObject2> l = d.findObjects(By.desc(CELL)); List<UiObject2> out = new ArrayList<>(); for (UiObject2 o : l) { Rect r = o.getVisibleBounds(); if (r.width() > 60 && Math.abs(r.width() - r.height()) < 12 && r.bottom < d.getDisplayHeight() * 0.84) out.add(o); } return out; }
    int count(String chip) { return Integer.parseInt(see(By.text(Pattern.compile(chip + "  [\\d,]+"))).getText().replaceAll("\\D", "")); }

    void make(String dir, String name, int n, long when) throws Exception {
        Bitmap b = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888); Canvas k = new Canvas(b); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float h = n * 37 % 360; p.setShader(new LinearGradient(0, 0, 0, 900, Color.HSVToColor(new float[]{h, .35f, .95f}), Color.HSVToColor(new float[]{(h + 40) % 360, .6f, .55f}), Shader.TileMode.CLAMP)); k.drawRect(0, 0, 1200, 900, p); p.setShader(null);
        p.setColor(0xFFFFF3C4); k.drawCircle(900, 220, 90, p); p.setColor(Color.HSVToColor(new float[]{(h + 90) % 360, .5f, .4f})); Path m = new Path(); m.moveTo(0, 900); m.lineTo(350, 420); m.lineTo(620, 700); m.lineTo(860, 480); m.lineTo(1200, 900); k.drawPath(m, p);
        p.setColor(Color.WHITE); p.setTextSize(170); p.setFakeBoldText(true); k.drawText("" + n, 60, 210, p);
        ContentValues v = new ContentValues(); v.put("_display_name", name); v.put("mime_type", "image/jpeg"); v.put("relative_path", dir); v.put("datetaken", when);
        Uri u = c.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v); try (OutputStream o = c.getContentResolver().openOutputStream(u)) { b.compress(Bitmap.CompressFormat.JPEG, 90, o); }
        new File(root, dir + "/" + name).setLastModified(when);
    }

    @Test public void tour() throws Exception {
        long day = 86400_000L, now = System.currentTimeMillis();
        for (int i = 1; i <= 110; i++) make("DCIM/Camera", "cam" + i + ".jpg", i, now - i * day / 3);
        for (int i = 1; i <= 7; i++) make("Pictures/Screenshots", "Screenshot_" + i + ".jpg", 200 + i, now - i * day);

        step("opens, all pictures", () -> { start(); see(By.desc(CELL)); pic("photos"); assertTrue(count("All") >= 117); });
        step("filters", () -> {
            tap(see(By.text(Pattern.compile("Videos  .*"))).getText()); pic("videos"); for (UiObject2 o : cells()) assertTrue(o.getContentDescription().startsWith("Video"));
            tap(see(By.text(Pattern.compile("Screenshots  .*"))).getText()); pic("screenshots"); assertEquals(7, count("Screenshots")); for (UiObject2 o : cells()) assertTrue(o.getContentDescription(), o.getContentDescription().contains("Screenshot"));
            tap(see(By.text(Pattern.compile("All  .*"))).getText()); });
        step("keeps its place", () -> {
            int x = d.getDisplayWidth() / 2, h = d.getDisplayHeight(); for (int i = 0; i < 2; i++) { d.swipe(x, (int) (h * .8), x, (int) (h * .3), 25); sleep(900); }
            String at = cells().get(5).getContentDescription(); int y = cells().get(5).getVisibleBounds().top; pic("scrolled");
            cells().get(5).click(); sleep(1500); pic("viewer"); d.pressBack(); sleep(1200); UiObject2 o = d.findObject(By.desc(at)); assertNotNull("jumped after back", o); assertTrue("moved after back", Math.abs(o.getVisibleBounds().top - y) < 12);
            d.pressHome(); sleep(800); start(); pic("reopened"); o = d.findObject(By.desc(at)); assertNotNull("jumped after opening again", o); assertTrue("moved after opening again by " + (o.getVisibleBounds().top - y), Math.abs(o.getVisibleBounds().top - y) < 30);
            for (int i = 0; i < 4; i++) d.swipe(x, (int) (h * .35), x, (int) (h * .85), 12); sleep(900); });
        step("one finger chooses many", () -> { tapDesc("Choose pictures"); List<UiObject2> l = cells(); Rect a = l.get(0).getVisibleBounds(), z = l.get(6).getVisibleBounds();
            d.swipe(new Point[]{new Point(a.centerX(), a.centerY()), new Point(a.centerX() + a.width() * 2, a.centerY()), new Point(z.centerX(), z.centerY())}, 30); sleep(500); pic("dragged"); String s = see(By.text(Pattern.compile("\\d+ chosen"))).getText(); assertTrue(s, Integer.parseInt(s.split(" ")[0]) >= 5); tapDesc("Stop choosing"); });
        step("delete to the bin and back", () -> { int before = count("All"); UiObject2 one = cells().get(0); String name = one.getContentDescription().substring(6); one.longClick(); sleep(500); pic("choosing"); tap("Delete"); pic("ask delete"); assertTrue(new File(cam, name).exists() || new File(root, "Pictures/Screenshots/" + name).exists()); tap("Move to bin"); sleep(2000); assertEquals(before - 1, count("All"));
            tab(1); pic("albums"); tap("Bin"); sleep(600); pic("bin"); cells().get(0).longClick(); sleep(500); tap("Bring back"); sleep(2000); d.pressBack(); sleep(500); tab(0); assertEquals(before, count("All")); });
        step("move, copy and rename", () -> { cells().get(1).longClick(); sleep(400); cells().get(2).click(); sleep(300); tap("Move"); pic("move to"); tap("New album"); see(By.clazz("android.widget.EditText")).setText("Trip"); tap("Make"); sleep(2500); File t = new File(root, "Pictures/Trip"); assertNotNull(t.list()); assertEquals(2, t.list().length); int all = count("All");
            cells().get(0).click(); sleep(900); tapDesc2("More"); pic("viewer more"); scrollTo("Copy to an album"); tap("Copy to an album"); scrollTo("Trip"); tap("Trip"); sleep(2500); assertEquals(3, t.list().length); d.pressBack(); sleep(900); assertEquals(all + 1, count("All"));
            tab(1); scrollTo("Trip"); tap("Trip"); cells().get(0).click(); sleep(900); tapDesc2("More"); scrollTo("Rename"); tap("Rename"); see(By.clazz("android.widget.EditText")).setText("My new name"); d.findObjects(By.text("Rename")).get(d.findObjects(By.text("Rename")).size() - 1).click(); sleep(2500); assertTrue(new File(t, "My new name.jpg").exists()); d.pressBack(); sleep(600); d.pressBack(); sleep(600); });
        step("hide behind the PIN and unhide", () -> { tab(1); scrollTo("Trip"); tap("Trip"); int had = new File(root, "Pictures/Trip").list().length; cells().get(0).longClick(); sleep(400); tap("More"); tap("Hide"); for (int k = 0; k < 1; k++) { pin("1234"); tap("Continue"); pin("1234"); } sleep(1500); pic("hide info"); tap("Hide them"); tap("Private"); sleep(2500);
            assertEquals(had - 1, new File(root, "Pictures/Trip").list().length); File p = new File(root, ".SYED Gallery Private/Private"); assertEquals(1, p.list().length); assertEquals(0, query(p.list()[0]));
            d.pressBack(); sleep(600); scrollUp(); tap("Private"); sleep(900); pic("private"); tap("Private"); d.waitForIdle(); sleep(700); pic("private album"); cells().get(0).longClick(); sleep(400); tap("Unhide"); sleep(2500); assertEquals(had, new File(root, "Pictures/Trip").list().length); assertEquals(0, p.list().length); start(); });
        step("search and forget", () -> { tab(2); UiObject2 f = see(By.clazz("android.widget.EditText")); f.click(); f.setText("screenshot"); sleep(1500); d.pressEnter(); sleep(500); pic("search"); assertTrue(cells().size() >= 4); f = see(By.clazz("android.widget.EditText")); f.setText("cam12"); sleep(900); f.click(); d.pressEnter(); sleep(400); see(By.clazz("android.widget.EditText")).setText(""); sleep(900); pic("search history"); tapDesc("Forget cam12"); assertNull(d.findObject(By.text("cam12"))); tap("Clear all"); assertNull(d.findObject(By.text("screenshot"))); });
        step("photo editor", () -> { start(); scrollUp(); openPicture("astronaut"); tap("Edit"); sleep(2500); pic("editor"); tap("Auto"); sleep(700); pic("editor auto"); tap("Filters"); sleep(2500); pic("editor filters"); tapDesc("Filter Golden"); sleep(600); pic("editor golden"); tap("Crop"); sleep(500); tap("4:5"); pic("editor crop"); tap("Draw"); sleep(400); tap("Hide with blocks"); int w = d.getDisplayWidth(), h = d.getDisplayHeight(); d.swipe(w / 3, h * 45 / 100, w * 2 / 3, h * 45 / 100, 20); tap("Pen"); d.swipe(w / 3, h * 30 / 100, w * 2 / 3, h * 35 / 100, 20); pic("editor draw");
            int had = files("Syed Gallery"); tap("Save"); sleep(6000); pic("edited"); assertEquals(had + 1, files("Syed Gallery")); });
        step("background remover", () -> { start(); scrollUp(); openPicture("astronaut"); tapDesc2("More"); tap("Remove the background"); UiObject2 k = d.wait(Until.findObject(By.text("Keep")), 95000); assertNotNull("no result", k); sleep(1200); pic("cutout"); tapDesc("Sunset"); pic("cutout sunset"); int had = files("Syed Gallery"); tapDesc("Save"); sleep(5000); assertEquals(had + 1, files("Syed Gallery")); });
        step("video plays", () -> { start(); tap(see(By.text(Pattern.compile("Videos  .*"))).getText()); cells().get(0).click(); sleep(900); tapDesc("Play"); sleep(2500); pic("video"); d.pressBack(); sleep(700); tap(see(By.text(Pattern.compile("All  .*"))).getText()); });
        step("wallpaper and profile picture", () -> { start(); scrollUp(); cells().get(0).click(); sleep(900); tapDesc2("More"); tap("Set as wallpaper"); int was = id(); tap("Home screen"); sleep(4000); assertTrue("the wallpaper is the same", id() != was); tapDesc2("More"); tap("Set as profile picture"); sleep(1800); pic("use as"); d.pressBack(); sleep(500); });
        step("auto wallpaper", () -> { start(); tab(3); pic("tools"); tap("Auto wallpaper"); sleep(500); tap("Change now"); tap("Trip"); sleep(800); int was = id(); tap("Change now"); sleep(4500); pic("wallpaper"); assertTrue("did not change", id() != was); });
        step("settings, icon", () -> { start(); tapDesc("Settings"); pic("settings"); tap("App icon"); sleep(400); pic("icons"); tapDesc("Icon Mosaic"); sleep(1500); assertNotNull(c.getPackageManager().getLaunchIntentForPackage(c.getPackageName())); assertTrue(c.getPackageManager().getLaunchIntentForPackage(c.getPackageName()).getComponent().getClassName().endsWith("Icon3")); tapDesc("Icon Glass album"); sleep(1500); assertTrue(c.getPackageManager().getLaunchIntentForPackage(c.getPackageName()).getComponent().getClassName().endsWith("MainActivity")); });
        step("styles", () -> { start(); tapDesc("Settings"); tap("Appearance"); sleep(400); pic("appearance"); tap("Dark"); sleep(1500); pic("dark"); tap("Bento"); sleep(1500); tap("Dashboard"); sleep(1500); start(); pic("dashboard photos"); tab(3); pic("dashboard tools"); tapDesc("Settings"); tap("Appearance"); tap("Bento"); sleep(1500); start(); tab(1); pic("bento albums"); tapDesc("Settings"); tap("Appearance"); tap("Pastel"); sleep(1200); tap("Light"); sleep(1200); });
        step("app lock", () -> { start(); tapDesc("Settings"); scrollTo("Lock the app"); UiObject2 s = d.findObjects(By.clazz("android.widget.Switch")).get(0); UiObject2 lab = see(By.text("Lock the app")); for (UiObject2 q : d.findObjects(By.clazz("android.widget.Switch"))) if (Math.abs(q.getVisibleCenter().y - lab.getVisibleCenter().y) < 60) s = q; s.click(); sleep(800); if (d.hasObject(By.text("Enter your PIN"))) pin("1234"); sleep(1200); d.pressHome(); sleep(2000); c.startActivity(new Intent(c, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); see(By.text("Enter your PIN")); pin("9999"); sleep(1000); see(By.text("That is not the PIN")); pin("1234"); gone(By.text("Enter your PIN")); });
        assertEquals("", bad.toString());
    }
    void tapDesc2(String x) { List<UiObject2> l = d.findObjects(By.text(x)); if (l.isEmpty()) { d.click(d.getDisplayWidth() / 2, d.getDisplayHeight() / 2); sleep(700); } tap(x); }
    int id() { return android.app.WallpaperManager.getInstance(c).getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM); }
    int files(String f) { String[] l = new File(root, "Pictures/" + f).list(); int n = 0; if (l != null) for (String s : l) if (!s.startsWith(".")) n++; return n; }
    int query(String name) { try (android.database.Cursor q = c.getContentResolver().query(MediaStore.Files.getContentUri("external"), new String[]{"_id"}, "_display_name=?", new String[]{name}, null)) { return q == null ? 0 : q.getCount(); } }
    void pin(String s) { sleep(700); for (char k : s.toCharArray()) { see(By.text("" + k)).click(); sleep(130); } sleep(900); }
    void scrollUp() { int x = d.getDisplayWidth() / 2, h = d.getDisplayHeight(); for (int i = 0; i < 3; i++) d.swipe(x, (int) (h * .35), x, (int) (h * .85), 10); sleep(800); }
    void scrollTo(String t) { int x = d.getDisplayWidth() / 2, h = d.getDisplayHeight(); for (int i = 0; i < 9 && !d.hasObject(By.text(t)); i++) { d.swipe(x, (int) (h * .75), x, (int) (h * .5), 20); sleep(500); } see(By.text(t)); }
    /** through the search page, by its name */
    void openPicture(String name) { tab(2); see(By.clazz("android.widget.EditText")).setText(name); sleep(1800); d.pressBack(); sleep(500); if (d.findObject(By.text(name)) == null) { see(By.clazz("android.widget.EditText")).setText(name); sleep(1500); } cells().get(0).click(); sleep(1300); }
}
