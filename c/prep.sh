set -e
mkdir -p apk out; pip install -q uiautomator2 pillow piexif
dl() { gh release download "$1" -R SyedMDShad/2025 -p '*.apk' -O "apk/$2"; }
dl internet-build-29963490 internet.apk; cp c/old/*.apk apk/
[ -s c/new.apk ] && cp c/new.apk apk/new.apk
# a small app that carries the names of three trackers and asks for a lot
BT=$(ls -d $ANDROID_HOME/build-tools/*/ | sort -V | tail -1); J=$(ls -d $ANDROID_HOME/platforms/android-3*/android.jar | sort -V | tail -1)
mkdir -p t/src t/o; mk() { d=t/src/$(dirname $1); mkdir -p $d; echo "package $(dirname $1 | tr / .); public class $(basename $1) { }" > t/src/$1.java; }
mk com/google/android/gms/ads/AdView; mk com/appsflyer/AppsFlyerLib; mk com/flurry/android/Agent
mkdir -p t/src/com/example/torchpro; cat > t/src/com/example/torchpro/M.java <<'J'
package com.example.torchpro; import java.io.*; import java.net.*;
public class M extends android.app.Activity {
  static boolean on; static String st = "";
  static void run(final boolean up) { new Thread() { public void run() { byte[] b = new byte[16384]; while (true) { try {
    HttpURLConnection c = (HttpURLConnection) new URL(up ? "https://speed.cloudflare.com/__up" : "https://speed.cloudflare.com/__down?bytes=20000000").openConnection();
    if (up) { c.setDoOutput(true); c.setFixedLengthStreamingMode(6000000); OutputStream o = c.getOutputStream(); int n = 0; while (n < 6000000) { int k = Math.min(b.length, 6000000 - n); o.write(b, 0, k); n += k; Thread.sleep(50); } o.close(); android.util.Log.i("torch", "up " + c.getResponseCode()); }
    else { InputStream i = c.getInputStream(); int n; while ((n = i.read(b)) > 0) Thread.sleep(n / 1500); android.util.Log.i("torch", "down done"); }
    c.disconnect(); } catch (Exception e) { android.util.Log.i("torch", "" + e); try { Thread.sleep(2000); } catch (Exception x) { } } } } }.start(); }
  protected void onCreate(android.os.Bundle b) { super.onCreate(b); if (!on) { on = true; run(false); run(true); } }
}
J
cat > t/src/com/example/torchpro/A.java <<'J'
package com.example.torchpro; public class A extends android.accessibilityservice.AccessibilityService { public void onAccessibilityEvent(android.view.accessibility.AccessibilityEvent e) { } public void onInterrupt() { } }
J
cat > t/AndroidManifest.xml <<'X'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example.torchpro" android:versionCode="1" android:versionName="1.4"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="33"/>
<uses-permission android:name="android.permission.CAMERA"/><uses-permission android:name="android.permission.RECORD_AUDIO"/><uses-permission android:name="android.permission.READ_SMS"/><uses-permission android:name="android.permission.READ_CONTACTS"/><uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW"/><uses-permission android:name="android.permission.INTERNET"/>
<application android:label="Torch Pro"><activity android:name=".M" android:exported="true"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter></activity>
<service android:name=".A" android:exported="true" android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"><intent-filter><action android:name="android.accessibilityservice.AccessibilityService"/></intent-filter></service></application></manifest>
X
javac -source 11 -target 11 -nowarn -cp $J -d t/o $(find t/src -name '*.java') 2>&1 | grep error || true
$BT/d8 --lib $J --output t/ $(find t/o -name '*.class'); $BT/aapt2 link -I $J --manifest t/AndroidManifest.xml -o t/u.apk; (cd t && zip -q u.apk classes.dex)
for k in a b; do $BT/zipalign -f 4 t/u.apk t/z.apk; keytool -genkeypair -keystore t/$k.jks -storetype PKCS12 -storepass android -keypass android -alias k -keyalg RSA -validity 999 -dname CN=$k 2>/dev/null; $BT/apksigner sign --ks t/$k.jks --ks-pass pass:android --out apk/torch-$k.apk t/z.apk; done
python3 - <<'P'
from PIL import Image; import piexif
im=Image.effect_noise((1600,1200),70).convert('RGB'); g={piexif.GPSIFD.GPSLatitudeRef:b'N',piexif.GPSIFD.GPSLatitude:((10,1),(20,1),(30,1)),piexif.GPSIFD.GPSLongitudeRef:b'E',piexif.GPSIFD.GPSLongitude:((20,1),(30,1),(40,1))}
im.save('apk/gps.jpg',quality=92,exif=piexif.dump({'0th':{piexif.ImageIFD.Make:b'TestMaker'},'GPS':g}))
P
ls -l apk
# draws every widget in many sizes, from inside a copy of the app that is signed with the same throwaway key
mkdir -p u/o; javac -source 11 -target 11 -nowarn -cp $J -d u/o c/wt/bd/shad/shots/R.java 2>&1 | grep error || true
$BT/d8 --lib $J --output u/ $(find u/o -name '*.class'); $BT/aapt2 link -I $J --manifest c/wt/AndroidManifest.xml -o u/u.apk; (cd u && zip -q u.apk classes.dex)
$BT/zipalign -f 4 u/u.apk u/z.apk; $BT/apksigner sign --ks t/a.jks --ks-pass pass:android --out apk/shots.apk u/z.apk; $BT/apksigner sign --ks t/a.jks --ks-pass pass:android --out apk/new-t.apk apk/new.apk; ls apk
