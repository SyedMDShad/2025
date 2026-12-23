import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import java.io.File;
import java.io.FileOutputStream;

/** Runs with app_process on an emulator: draws the launcher icon of every APK in args[0] to args[1]/<name>.webp. */
public class IconDump {
    static final int SIZE = 192;
    static final float RADIUS = 0.27f;

    public static void main(String[] args) throws Exception {
        Looper.prepareMainLooper();
        Class<?> at = Class.forName("android.app.ActivityThread");
        Object thread = at.getMethod("systemMain").invoke(null);
        Context ctx = (Context) at.getMethod("getSystemContext").invoke(thread);
        PackageManager pm = ctx.getPackageManager();
        File[] apks = new File(args[0]).listFiles((d, n) -> n.endsWith(".apk"));
        int bad = 0;
        for (File apk : apks) {
            String id = apk.getName().substring(0, apk.getName().length() - 4);
            try {
                String kind = one(pm, apk, new File(args[1], id + ".webp"));
                System.out.println("ICON_OK " + id + " " + kind);
            } catch (Throwable t) {
                bad++;
                System.out.println("ICON_FAIL " + id + " " + t);
            }
        }
        System.out.println("ICON_DONE " + apks.length + " apps, " + bad + " failed");
        System.out.flush();
        System.exit(0);
    }

    static String one(PackageManager pm, File apk, File out) throws Exception {
        String path = apk.getAbsolutePath();
        PackageInfo pi = pm.getPackageArchiveInfo(path, 0);
        if (pi == null) throw new Exception("Android can't read this APK");
        ApplicationInfo ai = pi.applicationInfo;
        ai.sourceDir = path;
        ai.publicSourceDir = path;
        if (ai.icon == 0) throw new Exception("no icon in the manifest");
        Resources res = pm.getResourcesForApplication(ai);
        Resources.Theme theme = res.newTheme();
        if (ai.theme != 0) theme.applyStyle(ai.theme, true);
        Drawable d = res.getDrawableForDensity(ai.icon, 640, theme);
        if (d == null) throw new Exception("icon is empty");

        Bitmap bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        String kind;
        if (d instanceof AdaptiveIconDrawable) {
            kind = "adaptive";
            AdaptiveIconDrawable a = (AdaptiveIconDrawable) d;
            // Layers are 108dp, launchers show the middle 72dp.
            int extra = Math.round(SIZE * AdaptiveIconDrawable.getExtraInsetFraction());
            Bitmap full = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(full);
            for (Drawable layer : new Drawable[]{a.getBackground(), a.getForeground()}) {
                if (layer == null) continue;
                layer.setBounds(-extra, -extra, SIZE + extra, SIZE + extra);
                layer.draw(c);
            }
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new BitmapShader(full, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            new Canvas(bmp).drawRoundRect(0, 0, SIZE, SIZE, SIZE * RADIUS, SIZE * RADIUS, p);
        } else {
            kind = "plain " + d.getClass().getSimpleName();
            d.setFilterBitmap(true);
            d.setBounds(0, 0, SIZE, SIZE);
            d.draw(new Canvas(bmp));
        }
        int[] px = new int[SIZE * SIZE];
        bmp.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE);
        boolean flat = true;
        for (int y = SIZE / 4; y < SIZE * 3 / 4 && flat; y++)
            for (int x = SIZE / 4; x < SIZE * 3 / 4; x++)
                if (px[y * SIZE + x] != px[SIZE / 2 * SIZE + SIZE / 2]) { flat = false; break; }
        if (flat) throw new Exception("icon came out blank");
        try (FileOutputStream o = new FileOutputStream(out)) {
            if (!bmp.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, o)) throw new Exception("could not write webp");
        }
        return kind;
    }
}
