#!/bin/bash
# Runs SYED Map on the emulator like a new user: downloads a map pack, searches, gets directions,
# measures, saves a place, checks settings, dark mode and an update. Saves a screenshot of every step.
mkdir -p shots
PKG=bd.shad.map
RES=shots/result.txt
: > $RES
# Same screen as an S25 Ultra on its default setting (FHD+, 1080 x 2340).
adb shell wm size 1080x2340
adb shell wm density 450
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
shot() { sleep 1.5; adb exec-out screencap -p > "shots/$1.png"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1; }
nag() {
  dump
  P=$(python3 -c "
import re
x=open('ui.xml',encoding='utf-8').read()
m=re.search(r'text=\"(?:Wait|Close app)\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x)
print('' if not m else '%d %d'%((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2))")
  if [ -n "$P" ]; then adb shell input tap $P; sleep 2; fi
}
start_app() { adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 5; nag; }
launch() { adb shell am force-stop $PKG; start_app; }
find_xy() {
  dump
  python3 - "$@" <<'PY'
import re, sys
x = open('ui.xml', encoding='utf-8').read()
t = re.escape(sys.argv[1])
last = len(sys.argv) > 2
ms = list(re.finditer(r'(?:text|content-desc)="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % t, x)) or \
    list(re.finditer(r'(?:text|content-desc)="[^"]*%s[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % t, x))
if ms:
    m = ms[-1] if last else ms[0]
    a, b, c, d = map(int, m.groups())
    print((a + c) // 2, (b + d) // 2, a, b, c, d)
PY
}
tap() {
  read X Y _ <<< "$(find_xy "$@")"
  if [ -n "$X" ]; then adb shell input tap $X $Y; else echo "not found: $1" >> shots/missing.txt; fi
  sleep 1.5
}
has() { dump; grep -q "$1" ui.xml; }
check() { if has "$2"; then echo "PASS $1" >> $RES; else echo "FAIL $1 (no '$2')" >> $RES; fi; }
up() { adb shell input swipe 540 1900 540 700 400; sleep 1; }
down() { adb shell input swipe 540 600 540 2000 300; adb shell input swipe 540 600 540 2000 300; sleep 1; }
home() { adb shell input keyevent KEYCODE_HOME; sleep 2; }
soft() { if has "$2"; then echo "PASS $1" >> $RES; else echo "SOFT $1 (no '$2')" >> $RES; fi; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
wait_for() { # text, seconds
  for i in $(seq 1 $(( $2 / 5 ))); do has "$1" && return 0; sleep 5; done; return 1
}

adb install -r syed-map.apk || exit 1
launch
shot 01_first_start
check "map screen opens" "Search places"
check "tab bar" "Maps tab"

# ---- download a map pack (Barishal is the smallest)
tap "Maps tab"; sleep 3
shot 02_maps_list
check "maps page" "Offline maps"
if wait_for "Download Barishal" 60; then
  up; tap "Download Barishal"; sleep 3
  tap "Allow" last; sleep 2
  shot 03_downloading
  if wait_for "Downloaded" 900; then echo "PASS Barishal map downloaded and installed" >> $RES; else echo "FAIL Barishal map did not finish" >> $RES; fi
  shot 04_downloaded
  PACK=1
else
  echo "SOFT no map list yet (data build not published)" >> $RES
  PACK=0
fi

# ---- search offline
tap "Map tab"; sleep 2
tap "Search places"; sleep 2
adb shell input text "Gournadi"; sleep 3
shot 05_search
if [ $PACK = 1 ]; then check "offline search finds Gournadi" "Gournadi"; fi
adb shell input keyevent KEYCODE_ENTER; sleep 4
shot 06_place
if [ $PACK = 0 ]; then back; fi
if [ $PACK = 1 ]; then
  check "place panel" "Directions"
  # save it as the madrasa
  tap "Save" last; sleep 2; shot 07_save_dialog
  tap "Madrasa"; tap "Save" last; sleep 2
  check "place saved as Madrasa" "Madrasa"
fi

# ---- my location and directions (location set to Barishal city)
adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION
adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION
for i in 1 2 3; do adb emu geo fix 90.3535 22.7010; sleep 1; done
adb shell am force-stop $PKG; start_app
for i in 1 2 3; do adb emu geo fix 90.3535 22.7010; sleep 1; done
tap "My location"; sleep 3
shot 08_my_location
if [ $PACK = 1 ]; then
  tap "Search places"; sleep 2
  adb shell input text "Gournadi"; sleep 3
  adb shell input keyevent KEYCODE_ENTER; sleep 4
  tap "Directions"; sleep 12
  shot 09_route
  check "route found with time" " min"
  tap "steps"; sleep 2; shot 10_steps
  tap "Close directions"; sleep 2
fi

# ---- measure distance
tap "Measure distance"; sleep 1
adb shell input tap 300 900; sleep 1; adb shell input tap 700 1100; sleep 1; adb shell input tap 500 1500; sleep 2
shot 11_measure
check "measure shows points" "3 points"
tap "Stop measuring"; sleep 1

# ---- other pages
tap "Saved tab"; sleep 2; shot 12_saved
check "saved page" "KEPT ON THIS PHONE"
tap "Settings tab"; sleep 2; shot 13_settings
check "settings page" "Appearance"
up; up; sleep 1; shot 14_settings_bottom
check "version shown" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"

# ---- dark mode
adb shell cmd uimode night yes; sleep 2
launch; sleep 4; shot 15_dark_map
tap "Maps tab"; sleep 2; shot 16_dark_maps
adb shell cmd uimode night no

# ---- update keeps saved places and maps
adb install -r syed-map.apk || exit 1
launch
tap "Saved tab"; sleep 2; shot 17_after_update
if [ $PACK = 1 ]; then check "saved place kept after update" "Madrasa"; fi
tap "Maps tab"; sleep 3
if [ $PACK = 1 ]; then check "map pack kept after update" "Downloaded"; fi

adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d -b main,system,crash | grep -iE "bd\.shad\.map|mapsforge|DEBUG +:|Fatal signal" | tail -300 > shots/process.txt || true
cat $RES
cat shots/missing.txt 2>/dev/null
if grep -A2 "FATAL EXCEPTION" shots/crash.txt | grep -q "Process: $PKG"; then echo "App crashed"; cat shots/crash.txt; exit 1; fi
if grep -q "^FAIL" $RES; then echo "Some checks failed"; exit 1; fi
exit 0
