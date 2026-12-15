#!/bin/bash
# Installs SYED Seba on the emulator, walks through every screen and saves screenshots.
mkdir -p shots
PKG=bd.shad.seba
adb install -r syed-seba.apk || exit 1
# Same screen as an S25 Ultra on its default setting (FHD+, 1080 x 2340).
adb shell wm size 1080x2340
adb shell wm density 450
shot() { sleep 1; adb exec-out screencap -p > "shots/$1.png"; }
# The emulator sometimes shows "isn't responding" for its own launcher; press Wait so the test can go on.
nag() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb pull /sdcard/ui.xml ui.xml >/dev/null
  P=$(python3 -c "
import re
x=open('ui.xml',encoding='utf-8').read()
m=re.search(r'text=\"Wait\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x)
print('' if not m else '%d %d'%((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2))")
  if [ -n "$P" ]; then adb shell input tap $P; sleep 2; fi
}
launch() { adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity; sleep 7; nag; nag; }
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  adb pull /sdcard/ui.xml ui.xml >/dev/null
  python3 - "$@" <<'PY' > tap.txt
import re, sys
x = open('ui.xml', encoding='utf-8').read()
t = re.escape(sys.argv[1])
last = len(sys.argv) > 2
ms = list(re.finditer(r'(?:text|content-desc)="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % t, x)) or \
    list(re.finditer(r'(?:text|content-desc)="[^"]*%s[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % t, x))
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
down() { adb shell input swipe 540 600 540 2000 300; adb shell input swipe 540 600 540 2000 300; sleep 1; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1; }

launch
shot 01_bus_home
up; shot 02_bus_home_more
down
tap "Choose where to go"
adb shell input text "zzqq"; sleep 2
shot 03a_picker_nothing_found
back; sleep 1
tap "Choose where to go"
adb shell input text "Farmgate"; sleep 2
shot 03_stop_picker
tap "Farmgate" last
shot 04_home_filled
tap "Metro"; tap "Bus"; shot 04b_after_tab_switch
tap "Find buses"; shot 05_results
up; shot 06_results_more
tap "stops apart" last; shot 07_bus_detail
tap "Back"; down; tap "Back"
up; tap "New company buses"; shot 08_new_buses
tap "Back"
up; tap "All buses"; shot 09_all_buses
tap "13 No."; shot 10_all_buses_detail
tap "Back"; tap "Back"
tap "Mohakhali"; shot 11_results_mohakhali
tap "Back"
tap "Settings"; shot 12_settings
up; shot 13_settings_credit
tap "Update data now"; sleep 6; shot 14_settings_after_update
down; tap "Back"
tap "Metro"; shot 15_metro
up; tap "Farmgate"; shot 16_metro_farmgate
up; shot 17_metro_more
up; shot 18_metro_hours
tap "Services"; shot 19_services
up; shot 20_services_helplines
down
tap "New voter registration (NID)"; shot 21_service_detail
up; shot 22_service_detail_more
tap "Back"
tap "Land"; shot 23_services_land

# dark mode
adb shell cmd uimode night yes
launch
shot 24_dark_bus
tap "Metro"; shot 25_dark_metro
tap "Services"; shot 26_dark_services
adb shell cmd uimode night no

# small phone with big text
adb shell wm size 720x1440
adb shell wm density 300
adb shell settings put system font_scale 1.3
launch
shot 27_small_bus
tap "Metro"; shot 28_small_metro
tap "Services"; shot 29_small_services
adb shell wm size reset; adb shell wm density reset; adb shell settings put system font_scale 1.0

adb logcat -d -s AndroidRuntime:E > shots/crash.txt
if grep -q "FATAL EXCEPTION" shots/crash.txt; then echo "App crashed"; cat shots/crash.txt; exit 1; fi
exit 0
