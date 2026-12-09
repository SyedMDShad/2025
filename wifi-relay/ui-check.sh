#!/bin/bash
# Installs the APK on the emulator and saves screenshots of the real screen.
mkdir -p shots
PKG=bd.shad.hotspotrelay
adb install -r hotspot-relay.apk || exit 1
for p in ACCESS_FINE_LOCATION NEARBY_WIFI_DEVICES POST_NOTIFICATIONS; do
  adb shell pm grant $PKG android.permission.$p
done
shot() { adb exec-out screencap -p > "shots/$1.png"; }
launch() { adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity; sleep 6; }
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  adb pull /sdcard/ui.xml ui.xml >/dev/null
  python3 - "$1" <<'PY' > tap.txt
import re, sys
x = open('ui.xml', encoding='utf-8').read()
m = re.search(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(sys.argv[1]), x)
if m:
    a, b, c, d = map(int, m.groups())
    print((a + c) // 2, (b + d) // 2)
PY
  read X Y < tap.txt
  [ -n "$X" ] && adb shell input tap $X $Y
}
launch
shot 1_home
adb shell input swipe 540 1900 540 500 400; sleep 1
shot 2_home_scrolled
adb shell input swipe 540 500 540 1900 400; sleep 1
tap_text "Turn ON"; sleep 8
shot 3_after_turn_on
adb shell input swipe 540 1900 540 500 400; sleep 1
shot 4_running_scrolled
adb shell input swipe 540 500 540 1900 400; sleep 1
adb shell input swipe 540 1900 540 500 400; sleep 1
tap_text "Start walk test"; sleep 8
shot 5_walk_test
# small / large-font phone
adb shell wm size 720x1440
adb shell wm density 300
adb shell settings put system font_scale 1.3
launch
shot 6_small_screen
adb shell input swipe 360 1300 360 300 400; sleep 1
shot 7_small_scrolled
adb shell wm size reset; adb shell wm density reset; adb shell settings put system font_scale 1.0
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb pull /sdcard/ui.xml shots/ui.xml
exit 0
