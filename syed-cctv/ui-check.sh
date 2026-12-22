#!/bin/bash
# Short check of SYED CCTV on the emulator: opens each screen, takes pictures, looks for crashes,
# and runs the built-in link self test (two sides of the encrypted link on one phone).
mkdir -p shots
PKG=bd.shad.cctv
RES=shots/result.txt
: > $RES
adb shell wm size 1080x2340
adb shell wm density 450
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
shot() { sleep 1.5; adb exec-out screencap -p > "shots/$1.png"; }
dump() { for i in 1 2 3; do adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1 && return; sleep 1; done; }
find_xy() {
  dump
  python3 - "$@" <<'PY'
import re, sys
x = open('ui.xml', encoding='utf-8').read()
t = re.escape(sys.argv[1])
ms = list(re.finditer(r'(?:text|content-desc)="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % t, x)) or \
    list(re.finditer(r'(?:text|content-desc)="[^"]*%s[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % t, x))
if ms:
    a, b, c, d = map(int, ms[0].groups())
    print((a + c) // 2, (b + d) // 2)
PY
}
tap() { read X Y <<< "$(find_xy "$1")"; if [ -n "$X" ]; then adb shell input tap $X $Y; else echo "not found: $1" >> $RES; fi; sleep 2; }
has() { dump; grep -q "$1" ui.xml; }
check() { if has "$2"; then echo "PASS $1" >> $RES; else echo "FAIL $1 (no '$2')" >> $RES; fi; }
up() { adb shell input swipe 540 1800 540 700 400; sleep 1; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
crashed() { adb logcat -d -b crash | grep -q "$PKG"; }

adb install -r syed-cctv.apk || exit 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6
shot 01_home_empty
check "home opens" "Add your recorder"
tap "Find on this Wi-Fi"; sleep 6; shot 02_add
check "add page" "Add recorder"
back
tap "Settings"; shot 03_settings
check "settings" "Add recorder on this Wi-Fi"
for i in 1 2 3 4 5; do up; has "Developed by Syed MD Shad" && break; done
shot 04_settings_end
check "developer credit" "Developed by Syed MD Shad"
check "update section" "Version 1.0"
adb shell input swipe 540 700 540 2000 300; adb shell input swipe 540 700 540 2000 300; sleep 1
tap "Share this place"; shot 05_share
check "share page" "Make a new code"
back
tap "Pair a sharing phone"; shot 06_pair
check "pair page" "Link code"
back; back
tap "Downloads"; shot 07_downloads
check "downloads page" "No downloads yet"
back

# Link self test.
adb shell am start -n $PKG/.MainActivity --ez selftest true >/dev/null
for i in $(seq 1 60); do adb logcat -d -s SyedCctv:I | grep -q "SELFTEST DONE" && break; sleep 3; done
adb logcat -d -s SyedCctv:* > shots/selftest.txt
grep SELFTEST shots/selftest.txt >> $RES
adb logcat -d > shots/logcat.txt
if crashed; then echo "FAIL app crashed" >> $RES; adb logcat -d -b crash > shots/crash.txt; fi
cat $RES
! grep -q "FAIL app crashed\|FAIL home opens" $RES
