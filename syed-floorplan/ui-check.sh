#!/bin/bash
# Short check of SYED Floor Plan on the emulator: makes a plan from the house template, draws a room, places
# electric points, a fixture and a door, opens summary, export, floors and settings, updates the app over itself
# to check the plans stay, and looks for crashes.
mkdir -p shots
PKG=bd.shad.floorplan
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
    ours='SYED Floor Plan' in who[1]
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
upto() { for i in 1 2 3 4 5 6; do has "$1" && return; up; done; }
down() { adb shell input swipe 540 900 540 2100 300; adb shell input swipe 540 900 540 2100 300; sleep 0.5; adb shell cmd statusbar collapse; sleep 1; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
hidekb() { adb shell dumpsys input_method | grep -q "mInputShown=true" && back; }
type_in() { tap "$1" last; adb shell input text "$2"; sleep 1; hidekb; }

canvas() { adb shell input tap $1 $2; sleep 1.2; }

adb install -r syed-floorplan.apk || exit 1
for i in $(seq 1 8); do nag; sleep 4; done
adb logcat -c
launch
ensure_app "Home"; sleep 2
shot 01_home_empty
check "home opens" "No plans yet"

# New plan from the house template
tap "New plan"; sleep 1.5
check "new plan dialog" "Start from"
tap "4 rooms + 2 washrooms"; sleep 0.5
shot 02_new_plan
tap "Create"; sleep 3
ensure_app "Editor"
shot 03_editor
check "editor opens" "Ground floor"
check "template area" "1,020 sq ft"

# Pick the hall in the middle and see its sizes
canvas 540 1170
shot 04_selected
check "properties panel" "Width"
tap "Done"

# Draw a room with a finger
tap "Tool Room"
adb shell input swipe 150 1250 470 1520 700; sleep 1.5
shot 05_room_drawn
check "room drawn" "Room 8"
tap "Width" last; sleep 0.5
for i in $(seq 1 8); do adb shell input keyevent KEYCODE_DEL; done
adb shell input text "14%s6"; sleep 1; hidekb
shot 06_room_width
check "room area shown" "Area"
tap "Done"

# Electric points
tap "Tool Electric"; sleep 0.5
canvas 300 1000
tap "Switch board"; sleep 0.5
canvas 360 1000
shot 07_electric
check "electric tool" "Tap to place each switch board"
tap "Tool Wire"; sleep 0.5
canvas 300 1000
canvas 360 1000
shot 08_wire

# A fixture and a door
tap "Tool Fixtures"; sleep 0.5
tap "Commode"; sleep 0.5
canvas 250 900
check "fixture placed" "Rotate"
tap "Done"
tap "Tool Door"; sleep 0.5
canvas 406 930
shot 09_door
check "door placed" "Swing side"
tap "Done"
tap "Undo"; sleep 0.5
tap "Redo"; sleep 0.5

# Summary
tap "More"; sleep 1
tap "Summary"; sleep 2
shot 10_summary
check "summary" "TOTAL AREA"
check "summary electric" "Electric points"
back

# Export a PDF to the share sheet
tap "More"; sleep 1
tap "Export"; sleep 1
shot 11_export
tap "Share PDF"; sleep 4
shot 12_share
adb logcat -d -s SyedFloorPlan:* | grep -q "shared application/pdf" && echo "PASS pdf made and shared" >> $RES || echo "FAIL pdf share (no log line)" >> $RES
back; sleep 1
ensure_app "after share"
back; sleep 1

# Floors
tap "More"; sleep 1
tap "Floors"; sleep 1
tap "Add floor with same walls"; sleep 2
shot 13_first_floor
check "second floor added" "First floor"

# Back to the list
back; sleep 2
shot 14_home_list
check "plan in list" "My House"
check "plan shows floors" "2 floors"

# Settings
tap "Settings"; sleep 1.5
shot 20_settings
check "settings" "NEW PLANS"
for i in 1 2 3 4 5 6 7; do up; has "Developed by Syed MD Shad" && break; done
shot 21_settings_end
check "update section" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"
down; down
tap "Dark"; sleep 1; back; sleep 1.5; shot 30_home_dark
tap "My House" last; sleep 2.5; shot 31_editor_dark
check "editor dark opens" "Ground floor"
back; sleep 1.5
tap "Settings"; sleep 1; tap "Phone"; back

# Update over the old one keeps the plans.
adb install -r syed-floorplan.apk >/dev/null
launch
shot 40_after_update
check "data kept after update" "2 floors"

adb logcat -d -s SyedFloorPlan:* > shots/applog.txt
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d -b main,system,crash | grep -iE "anr in|bd\.shad\.floorplan|has died" | tail -80 > shots/system.txt
grep -q "ours:" shots/dialogs.txt 2>/dev/null && echo "FAIL SYED Floor Plan stopped responding (see dialogs.txt)" >> $RES
cat $RES
CR=$(grep -c "FATAL EXCEPTION" shots/crash.txt)
echo "crashes: $CR"
if [ "$CR" -gt 0 ]; then cat shots/crash.txt; exit 1; fi
if grep -q FAIL $RES; then exit 1; fi
exit 0
