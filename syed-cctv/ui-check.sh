#!/bin/bash
# Short start check on the emulator: the version before the join, then this one over it; both parts must open and stay open.
mkdir -p shots
PKG=bd.shad.cctv
curl -fsSL -o old.apk "https://github.com/SyedMDShad/2025/releases/download/cctv-build-17/syed-cctv.apk" && adb install old.apk && \
  { adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 6; adb shell am force-stop $PKG; }
adb logcat -c
adb install -r syed-cctv.apk || exit 1
for p in POST_NOTIFICATIONS CAMERA RECORD_AUDIO; do adb shell pm grant $PKG android.permission.$p; done
dump() { for i in 1 2 3; do adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1 && return; sleep 1; done; }
tap() { dump; read X Y <<< "$(python3 -c "
import re,sys
m=re.search(r'(?:text|content-desc)=\"'+re.escape(sys.argv[1])+r'\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',open('ui.xml',encoding='utf-8').read())
print(*( ((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2) if m else ()))" "$1")"; [ -n "$X" ] && adb shell input tap $X $Y || echo "not found: $1"; }
check() { sleep "$1"; adb exec-out screencap -p > "shots/$2.png"
  adb logcat -d > shots/log.txt
  if grep -A25 "FATAL EXCEPTION" shots/log.txt | grep -q "$PKG" || ! adb shell pidof $PKG >/dev/null; then grep -A30 "FATAL EXCEPTION" shots/log.txt | head -60; echo "FAILED at $2"; exit 1; fi; }
adb shell am start -W -n $PKG/.MainActivity; check 10 1-home
tap "Phone cameras"; check 6 2-phone-cameras
dump; grep -q "Recordings" ui.xml || { echo "FAILED: Phone cameras did not open"; exit 1; }
tap "Watch"; check 4 3-watch
echo "start check passed"
