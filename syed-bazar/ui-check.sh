#!/bin/bash
# Short check that SYED Bazar opens and each tab shows without a crash. Fails the build if the app crashes.
mkdir -p shots
PKG=bd.shad.bazar
adb shell wm size 1080x2340
adb shell wm density 450
adb shell svc power stayon true
shot() { sleep 2; adb exec-out screencap -p > "shots/$1.png"; }
tapxy() { adb shell input tap $1 $2; sleep 2; }
# Close any "isn't responding" box from the emulator's launcher so taps reach the app.
nag() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1 || return
  P=$(python3 -c "
import re
x=open('ui.xml',encoding='utf-8').read()
m=re.search(r'text=\"(?:Wait|Close app)\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x)
print('' if not m else '%d %d'%((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2))")
  if [ -n "$P" ]; then adb shell input tap $P; sleep 2; fi
}
adb install -r syed-bazar.apk || exit 1
adb logcat -c
adb shell am start -n $PKG/.MainActivity >/dev/null
sleep 12
nag; nag
shot 01_market
# bottom bar: 4 tabs across 1080px, near the bottom
for i in 2 3 4; do
  X=$(( (i * 2 - 1) * 1080 / 8 )); nag; tapxy $X 2235; shot 0${i}_tab
done
tapxy 135 2235
adb shell input tap 540 1200; sleep 3; shot 05_item
adb logcat -d > shots/logcat.txt
if grep -q "FATAL EXCEPTION" shots/logcat.txt || ! adb shell pidof $PKG >/dev/null; then
  echo "CRASH"; grep -A 30 "FATAL EXCEPTION" shots/logcat.txt | head -60; exit 1
fi
echo "App opened and every tab showed without a crash."
