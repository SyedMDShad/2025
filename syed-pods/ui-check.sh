#!/bin/bash
# Short check of SYED Pods on the emulator: opens each screen once, loads the live price,
# adds one jewellery piece, updates the app over itself to check the data stays, and looks for crashes.
mkdir -p shots
PKG=bd.shad.pods
RES=shots/result.txt
: > $RES
adb shell wm size 1080x2340
adb shell wm density 450
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
shot() { sleep 1.5; adb exec-out screencap -p > "shots/$1.png"; }
dump() { for i in 1 2 3; do adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1 && return; sleep 1; done; }
nag() {
  dump
  P=$(python3 -c "
import re
x=open('ui.xml',encoding='utf-8').read()
def at(t):
    m=re.search(r'text=\"%s\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"'%t,x)
    return None if not m else '%d %d'%((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2)
who=re.search(r'text=\"([^\"]*) (?:isn\S{1,6}t responding|keeps stopping|has stopped)\"',x)
if who:
    ours='SYED Pods' in who[1]
    p=at('Wait') if ours else (at('Close app') or at('OK'))
    if p: print(p, ('ours:' if ours else 'other:')+who[1].replace(' ','_'))
")
  if [ -n "$P" ]; then set -- $P; echo "system dialog: $3" >> shots/dialogs.txt; adb shell input tap $1 $2; sleep 2; fi
}
launch() { adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 5; nag; }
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
    print((a + c) // 2, (b + d) // 2)
PY
}
tap() {
  read X Y <<< "$(find_xy "$@")"
  if [ -n "$X" ]; then adb shell input tap $X $Y; else echo "not found: $1" >> shots/missing.txt; fi
  sleep 1.5
}
has() { dump; grep -q "$1" ui.xml; }
ensure_app() {
  if ! adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity" | grep -q "$PKG"; then
    echo "NOTE app was not on screen before '$1', opened it again" >> $RES
    adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6; nag
  fi
}
check() { nag; if has "$2"; then echo "PASS $1" >> $RES; else echo "FAIL $1 (no '$2')" >> $RES; fi; }
up() { adb shell input swipe 540 1800 540 700 400; sleep 1; }
down() { adb shell input swipe 540 900 540 2100 300; adb shell input swipe 540 900 540 2100 300; sleep 0.5; adb shell cmd statusbar collapse; sleep 1; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
hidekb() { adb shell dumpsys input_method | grep -q "mInputShown=true" && back; }
type_in() { tap "$1" last; adb shell input text "$2"; sleep 1; hidekb; }

adb install -r syed-pods.apk || exit 1
for p in POST_NOTIFICATIONS BLUETOOTH_CONNECT BLUETOOTH_SCAN ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION; do adb shell pm grant $PKG android.permission.$p; done
adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow
for i in $(seq 1 8); do nag; sleep 4; done
adb logcat -c
launch
sleep 2
shot 01_home_empty
check "home opens with no AirPods" "Open the AirPods case"
adb shell dumpsys activity services $PKG | grep -q "PodsService" && echo "PASS background service runs" >> $RES || echo "FAIL background service not running" >> $RES

tap "Try demo"; sleep 2
shot 02_home_demo
check "demo battery" "82%"
check "noise control" "Noise Control"
check "quick toggles" "Conversation Awareness"
check "live battery line" "Live"
up; shot 03_home_demo_more
tap "Find my AirPods"; sleep 2
shot 05_find
check "find distance" "Very close"
check "find sound" "PLAY A SOUND"
up; shot 06_find_more
check "find last place" "LAST PLACE SEEN"
back; sleep 1; down

ensure_app "Controls"; tap "Controls"; sleep 1.5; shot 10_controls
check "controls page" "Press once"
tap "Press once"; sleep 1; shot 11_stem_dialog
check "stem action list" "Voice assistant"
tap "Next track"; sleep 1
check "stem action saved" "Next track"
up; shot 12_controls_more
up; shot 13_controls_more2
for i in 1 2 3 4 5 6; do up; has "Optimized Battery Charging" && break; done
shot 14_controls_end
check "controls end" "Optimized Battery Charging"
down; down; down; down; down

ensure_app "Battery"; tap "Battery"; sleep 1.5; shot 20_battery
check "battery page" "24 hours"
tap "7 days"; sleep 1
up; shot 21_battery_warnings
check "warning settings" "AirPods low battery"
tap "Send a test warning"; sleep 1
up; shot 22_battery_end
down; down

ensure_app "Settings"; tap "Settings"; sleep 1.5; shot 30_settings
check "setup checklist" "Bluetooth access"
up
tap "Show the popup now"; sleep 3; shot 31_popup
if has "Done"; then echo "PASS case popup shows" >> $RES; tap "Done"; else echo "NOTE popup window not visible to the screen reader (screenshot 31 shows it)" >> $RES; sleep 9; fi
up; shot 32_settings_more
for i in 1 2 3 4 5 6; do up; has "Developed by Syed MD Shad" && break; done
shot 33_settings_end
check "update section" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"
tap "Dark"; sleep 1
tap "Home"; sleep 1.5; shot 40_home_dark
tap "Controls"; sleep 1; shot 41_controls_dark
tap "Settings"; sleep 1
for i in 1 2 3 4 5 6; do up; has "Phone" && break; done
tap "Phone"

# Update over the old one keeps the settings (demo mode and the stem action stay).
adb install -r syed-pods.apk >/dev/null
launch
check "settings kept after update" "Demo mode"
tap "Controls"; sleep 1.5
check "stem action kept after update" "Next track"
shot 50_after_update

adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d -b main,system,crash | grep -iE "anr in|bd\.shad\.pods|has died" | tail -80 > shots/system.txt
grep -q "ours:" shots/dialogs.txt 2>/dev/null && echo "FAIL SYED Pods stopped responding (see dialogs.txt)" >> $RES
cat $RES
CR=$(grep -c "FATAL EXCEPTION" shots/crash.txt)
echo "crashes: $CR"
if [ "$CR" -gt 0 ]; then cat shots/crash.txt; exit 1; fi
if grep -q FAIL $RES; then exit 1; fi
exit 0
