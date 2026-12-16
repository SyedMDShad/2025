#!/bin/bash
# Short check of SYED Build on the emulator: opens each screen once, runs each calculator, adds a log entry,
# a worker with attendance and a room plan, updates the app over itself to check the data stays, and looks for crashes.
mkdir -p shots
PKG=bd.shad.build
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
    ours='SYED Build' in who[1]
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

adb install -r syed-build.apk || exit 1
for i in $(seq 1 8); do nag; sleep 4; done
adb logcat -c
launch
ensure_app "Home"; sleep 2
shot 01_home
check "home opens" "My House"
check "quick tools" "QUICK TOOLS"
up; shot 02_home_more; down

# Calculators
ensure_app "Calculate"; tap "Calculate" last; sleep 1.5
shot 10_paint
upto "Save to project"; shot 11_paint_result
check "paint result" "Save to project"
tap "Save to project"; sleep 1; tap "Save"; sleep 1
check "estimate saved" "Saved to"
down; down
tap "Tiles"; sleep 1; upto "Save to project"; shot 12_tiles
check "tiles result" "Save to project"
down; down
tap "Material"; sleep 1; upto "Save to project"; shot 13_bricks
check "brick result" "Save to project"
down; down; tap "Concrete"; sleep 1; upto "Save to project"; shot 14_concrete
check "concrete result" "Save to project"
down; down; tap "Plaster"; sleep 1; up; shot 15_plaster
down; down; tap "Rod"; sleep 1; upto "Save to project"; shot 16_rod
check "rod result" "Save to project"
down; down

# Log
ensure_app "Log"; tap "Log" last; sleep 1.5; shot 20_log_empty
tap "Add log entry"; sleep 1.5
check "log form" "Money spent"
type_in "What" "Cement%s10%sbags"
type_in "Money spent" "5600"
shot 21_log_form
up; tap "Save"; sleep 1.5
shot 22_log_list
check "log entry saved" "Cement 10 bags"

# Labour
ensure_app "Labour"; tap "Labour" last; sleep 1.5; shot 30_labour_empty
tap "Add worker"; sleep 1.5
type_in "Name" "Karim"
type_in "Daily wage" "900"
up; tap "Save"; sleep 1.5
check "worker saved" "Karim"
tap "Full"; sleep 1
shot 31_attendance
check "attendance counts wage" "1 day of work"
tap "Karim" last; sleep 1.5; shot 32_worker
check "worker page" "Pay Karim"
back

# Room designer
ensure_app "Design"; tap "Design" last; sleep 1.5; shot 40_design_empty
tap "New plan"; sleep 2.5; shot 41_plan
check "plan editor" "Furniture"
tap "Add Room"; sleep 1.5; shot 42_room_added
check "room editor" "Width (ft)"
tap "Done editing"; sleep 1
tap "Add Furniture"; sleep 1; tap "Sofa"; sleep 1.5; shot 43_sofa
back; sleep 1.5
shot 44_plans
check "plan saved" "2 rooms"

# Home with totals, PDF made for sharing
ensure_app "Home"; tap "Home" last; sleep 1.5; shot 50_home_filled
check "home spent" "Tk 5,600"
check "estimate on home" "1 saved"
for i in 1 2 3; do up; has "Share report" && break; done
shot 51_home_export
tap "Share report"; sleep 3; shot 52_share
back; sleep 1

# Settings
down; down; tap "Settings"; sleep 1.5; shot 60_settings
check "settings rates" "MATERIAL RATES"
for i in 1 2 3 4 5 6 7; do up; has "Developed by Syed MD Shad" && break; done
shot 61_settings_end
check "update section" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"
down; down
tap "Dark"; sleep 1; back; sleep 1.5; shot 70_home_dark
tap "Log" last; sleep 1; shot 71_log_dark
tap "Design" last; sleep 1; shot 72_design_dark
tap "Home" last; sleep 1; tap "Settings"; sleep 1; tap "Phone"; back

# Update over the old one keeps the data.
adb install -r syed-build.apk >/dev/null
launch
tap "Log" last; sleep 1.5
check "data kept after update" "Cement 10 bags"
shot 80_after_update

adb logcat -d -s SyedBuild:* > shots/applog.txt
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d -b main,system,crash | grep -iE "anr in|bd\.shad\.build|has died" | tail -80 > shots/system.txt
grep -q "ours:" shots/dialogs.txt 2>/dev/null && echo "FAIL SYED Build stopped responding (see dialogs.txt)" >> $RES
cat $RES
CR=$(grep -c "FATAL EXCEPTION" shots/crash.txt)
echo "crashes: $CR"
if [ "$CR" -gt 0 ]; then cat shots/crash.txt; exit 1; fi
if grep -q FAIL $RES; then exit 1; fi
exit 0
