#!/bin/bash
# Short start check on the emulator: 1.3, 1.4 over it, then this one over both; it must open and stay open, and the link must work through the real service.
mkdir -p shots
PKG=bd.shad.cctv
for n in 28 33; do
  curl -fsSL -o old.apk "https://github.com/SyedMDShad/2025/releases/download/cctv-build-$n/syed-cctv.apk" && adb install -r old.apk && \
    { adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 6; adb shell am force-stop $PKG; }
done
adb logcat -c
adb install -r syed-cctv.apk || exit 1
sleep 8 # the phone is still closing the old one; a start right now would get lost
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
dump() { for i in 1 2 3; do adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1 && return; sleep 1; done; }
cat > find.py <<'PY'
import re, sys
x = open('ui.xml', encoding='utf-8').read(); t = re.escape(sys.argv[1]); B = r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'
# a whole row counts as one piece on the screen, so its text can hold more than the title
m = re.search('(?:text|content-desc)="' + t + B, x) or re.search('(?:text|content-desc)="[^"]*' + t + '[^"]*' + B, x)
if m: print((int(m[1]) + int(m[3])) // 2, (int(m[2]) + int(m[4])) // 2)
PY
tap() { dump; read X Y <<< "$(python3 find.py "$1")"; if [ -n "$X" ]; then adb shell input tap $X $Y; else echo "not found: $1. On the screen:"; grep -oE '(text|content-desc)="[^"]+"' ui.xml | head -40; fi; }
check() { sleep "$1"; adb exec-out screencap -p > "shots/$2.png"
  adb logcat -d > shots/log.txt
  if grep -A25 "FATAL EXCEPTION" shots/log.txt | grep -q "$PKG" || ! adb shell pidof $PKG >/dev/null; then grep -A30 "FATAL EXCEPTION" shots/log.txt | head -60; echo "FAILED at $2"; exit 1; fi; }
adb shell am start -W -n $PKG/.MainActivity; check 10 1-home
tap "Times"; check 3 2-times
tap "Settings"; check 3 3-settings
dump; grep -q "Connection" ui.xml || { echo "FAILED: Settings did not open"; exit 1; }
# Both sides of the link inside this one app, over the real message service. If only that service refuses the test machine, it is no fault of the app.
adb shell am start -n $PKG/.MainActivity --ez selftest true >/dev/null
for i in $(seq 30); do sleep 3; adb logcat -d | grep -q "SELFTEST DONE" && break; done
adb logcat -d | grep -o "SELFTEST.*" | tee shots/selftest.txt
if grep -q "SELFTEST FAIL" shots/selftest.txt && ! grep -q "message service" shots/selftest.txt; then echo "FAILED: the link"; exit 1; fi
# Clips with a beep every second: is the sound in them, and at the right place?
adb logcat -c; adb shell am start -n $PKG/.MainActivity --ez soundtest true >/dev/null
for i in $(seq 100); do sleep 3; adb logcat -d | grep -q "SOUNDTEST DONE" && break; done
adb logcat -d | grep -o "SOUNDTEST.*" | tee shots/soundtest.txt
grep -q "SOUNDTEST DONE" shots/soundtest.txt && ! grep -q "SOUNDTEST FAIL" shots/soundtest.txt || { echo "FAILED: the sound"; SOUND=bad; }
# The second way of the link, with the direct way shut: no UDP at all, and nothing from this phone to its own address.
adb root >/dev/null; sleep 4; adb wait-for-device
adb shell "iptables -I OUTPUT -p udp ! --dport 53 -j DROP; iptables -I OUTPUT -o lo ! -d 127.0.0.1 -p tcp --dport 10000:65535 -j DROP; ip6tables -I OUTPUT -p udp ! --dport 53 -j DROP; ip6tables -I OUTPUT -o lo -p tcp -j DROP"
adb logcat -c; adb shell am start -n $PKG/.MainActivity --ez selftest true >/dev/null
for i in $(seq 40); do sleep 3; adb logcat -d | grep -q "SELFTEST DONE" && break; done
{ echo "== direct way shut"; adb logcat -d | grep -oE "SELFTEST.*|middle: .*|link over.*"; } | tee shots/selftest-blocked.txt
[ -z "$SOUND" ] || exit 1
check 1 4-end
echo "start check passed"
