package bd.shad.shots;
import android.app.Instrumentation; import android.content.Context; import android.graphics.Bitmap; import android.os.Bundle; import java.io.*; import java.lang.reflect.*; import java.util.*;
public class R extends Instrumentation {
  public void onCreate(Bundle b) { super.onCreate(b); start(); }
  static Object fld(Object o, String n) throws Exception { Field f = o.getClass().getDeclaredField(n); f.setAccessible(true); return f.get(o); }
  public void onStart() { Bundle r = new Bundle(); StringBuilder log = new StringBuilder(); try {
    final Context c = getTargetContext().getApplicationContext(); Thread.sleep(6000); ClassLoader l = c.getClassLoader();
    Class<?> wc = l.loadClass("bd.shad.privacy.W"), pc = l.loadClass("bd.shad.privacy.WPaint"); Object w = wc.getField("INSTANCE").get(null), p = pc.getField("INSTANCE").get(null);
    List<?> all = (List<?>) wc.getMethod("getALL").invoke(w); Method face = null, draw = null;
    for (Method m : wc.getDeclaredMethods()) if (m.getName().equals("face") && m.getParameterTypes().length == 2) face = m; for (Method m : pc.getDeclaredMethods()) if (m.getName().equals("widget")) draw = m; face.setAccessible(true); draw.setAccessible(true);
    int[][] z = {{0,0},{75,75},{160,75},{160,160},{250,60},{330,110},{330,160},{330,250},{160,330}}; File d = new File(c.getFilesDir(), "shots"); d.mkdirs();
    for (Object s : all) { String n = (String) fld(s, "name"); Object f = face.invoke(w, c, s); int i = 0; for (int[] q : z) { int W = q[0] == 0 ? (Integer) fld(s, "w") : q[0], H = q[0] == 0 ? (Integer) fld(s, "h") : q[1]; try { Bitmap b = (Bitmap) draw.invoke(p, c, fld(s, "cls"), f, W, H, 1.5f); FileOutputStream o = new FileOutputStream(new File(d, n.replaceAll("[^A-Za-z0-9]", "_") + "-" + (i++) + "-" + W + "x" + H + ".png")); b.compress(Bitmap.CompressFormat.PNG, 90, o); o.close(); } catch (Throwable e) { Throwable k = e.getCause() == null ? e : e.getCause(); StringWriter sw = new StringWriter(); k.printStackTrace(new PrintWriter(sw)); log.append(n + " " + W + "x" + H + ": " + sw.toString().substring(0, Math.min(500, sw.toString().length())) + "\n"); } } }
    log.append("widgets " + all.size());
  } catch (Throwable e) { StringWriter sw = new StringWriter(); e.printStackTrace(new PrintWriter(sw)); log.append(sw); } r.putString("log", log.toString()); finish(-1, r); }
}
