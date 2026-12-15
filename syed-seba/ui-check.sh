#!/bin/bash
# Installs SYED Seba on the emulator, walks through every screen and saves screenshots.
mkdir -p shots
PKG=bd.shad.seba
adb install -r syed-seba.apk || exit 1
# Same screen as an S25 Ultra on its default setting (FHD+, 1080 x 2340).
adb shell wm size 1080x2340
adb shell wm density 450
shot() { sleep 1; adb exec-out screencap -p > "shots/$1.png"; }
launch() { adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity; sleep 7; }
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  adb pull /sdcard/ui.xml ui.xml >/dev/null
  python3 - "$@" <<'PY' > tap.txt
import re, sys
x = open('ui.xml', encoding='utf-8').read()
t = re.escape(sys.argv[1])
last = len(sys.argv) > 2
ms = list(re.finditer(r'(?:text|content-desc)="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % t, x)) or \
    list(re.finditer(r'(?:text|content-desc)="%s[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % t, x))
if ms:
    m = ms[-1] if last else ms[0]
    a, b, c, d = map(int, m.groups())
    print((a + c) // 2, (b + d) // 2)
PY
  read X Y < tap.txt
  if [ -n "$X" ]; then adb shell input tap $X $Y; else echo "not found: $1" >> shots/missing.txt; fi
  sleep 2
}
up() { adb shell input swipe 540 1900 540 600 400; sleep 1; }

launch
shot 01_bus_from_airport
tap "Choose where to go"
adb shell input text "Farmgate"; sleep 2
shot 02_stop_picker
tap "Farmgate" last
shot 03_airport_to_farmgate
up; shot 04_airport_to_farmgate_more
tap "All routes"; shot 05_all_routes
tap "A-101"; shot 06_route_open
tap "New system"; shot 07_new_system
tap "Metro"; shot 08_metro
up; shot 09_metro_more
tap "Trips"; shot 10_trips
tap "Rangpur"; shot 11_trips_rangpur
tap "Saidpur"; shot 12_trips_nilphamari
tap "SIM"; shot 13_sim
up; shot 14_sim_packs
tap "Govt"; shot 15_govt
tap "New voter registration (NID)"; shot 16_govt_detail
adb shell input keyevent KEYCODE_BACK; sleep 1
tap "Settings"; shot 17_settings
up; shot 18_settings_credit
tap "Update data now"; sleep 6; shot 19_settings_after_update

# small phone with big text
adb shell wm size 720x1440
adb shell wm density 300
adb shell settings put system font_scale 1.3
launch
shot 20_small_bus
tap "Metro"; shot 21_small_metro
adb shell wm size reset; adb shell wm density reset; adb shell settings put system font_scale 1.0

adb logcat -d -s AndroidRuntime:E > shots/crash.txt
if grep -q "FATAL EXCEPTION" shots/crash.txt; then echo "App crashed"; cat shots/crash.txt; exit 1; fi
exit 0
