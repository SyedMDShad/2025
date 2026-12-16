#!/bin/bash
# Short check of SYED Gold on the emulator: opens each screen once, loads the live price,
# adds one jewellery piece, updates the app over itself to check the data stays, and looks for crashes.
mkdir -p shots
PKG=bd.shad.gold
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
    ours='SYED Gold' in who[1]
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

adb install -r syed-gold.apk || exit 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
# Let the emulator settle after boot (it shows "not responding" boxes for its own apps at first).
for i in $(seq 1 8); do nag; sleep 4; done
adb logcat -c
launch
for i in $(seq 1 25); do adb logcat -d -s SyedGold:I | grep -qE "BAJUS ok|web view text|BAJUS page read|spot ok|spot backup" && has "Checked" && break; sleep 2; done
sleep 3
ensure_app "Rates"; sleep 3
shot 01_rates
check "rates screen opens" "22 KARAT GOLD"
check "a live price loaded" "Tk [0-9]"
adb logcat -d -s SyedGold:* > shots/applog_start.txt
sleep 1; adb logcat -d -s SyedGold:* > shots/applog_start.txt
if grep -q "BAJUS ok" shots/applog_start.txt; then echo "PASS BAJUS price read" >> $RES
else echo "NOTE BAJUS page not read on the CI machine (world estimate shown)" >> $RES; fi
grep -q "spot ok\|spot backup ok" shots/applog_start.txt && echo "PASS world price read" >> $RES || echo "NOTE world price not read" >> $RES
up; shot 02_rates_more
up; shot 03_rates_end
down
tap "Per gram"; sleep 1; shot 04_per_gram
check "per gram view" "per gram"
tap "Per vori"

ensure_app "Chart"; tap "Chart"; sleep 12; shot 10_chart
check "chart screen" "Price Chart"
tap "1Y"; sleep 15; shot 11_chart_year
up; shot 12_chart_more; down

ensure_app "Calculator"; tap "Calculator"; sleep 1
check "calculator" "TOTAL PRICE"
type_in "Ana" "4"
shot 20_calc
up; shot 21_calc_total
check "calculator total" "Making charge"
down

ensure_app "Jewellery"; tap "Jewellery"; sleep 1; shot 30_jewel_empty
check "jewellery empty state" "No jewellery yet"
tap "Add jewellery"; sleep 1.5
check "add jewellery page" "Price paid"
type_in "Name" "Test%schain"
type_in "Vori" "1"
type_in "Ana" "8"
shot 31_jewel_form
up; up
tap "Save"; sleep 1.5
shot 32_jewel_list
check "jewellery saved" "Test chain"
check "jewellery value" "VALUE TODAY"

ensure_app "Settings"; tap "Settings"; sleep 1; shot 40_settings
tap "Price alerts"; sleep 1; shot 41_alerts
check "alerts page" "When BAJUS changes the price"
back
for i in 1 2 3 4 5 6; do up; has "Developed by Syed MD Shad" && break; done
shot 42_settings_end
check "update section" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"
down; down
tap "Dark"; sleep 1
tap "Rates"; sleep 1.5; shot 50_rates_dark
tap "Jewellery"; sleep 1; shot 51_jewel_dark
tap "Settings"; sleep 1; tap "Phone"

# Update over the old one keeps the data.
adb install -r syed-gold.apk >/dev/null
launch
tap "Jewellery"; sleep 1.5
check "data kept after update" "Test chain"
shot 60_after_update

adb shell dumpsys jobscheduler | grep -c "$PKG" > shots/jobs.txt
[ "$(cat shots/jobs.txt)" -gt 0 ] && echo "PASS background price check is scheduled" >> $RES || echo "FAIL background check not scheduled" >> $RES
adb logcat -d -s SyedGold:* > shots/applog.txt
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d -b main,system,crash | grep -iE "anr in|bd\.shad\.gold|render process|chromium.*(crash|gone)|lowmemorykiller|has died" | tail -80 > shots/system.txt
grep -q "ours:" shots/dialogs.txt 2>/dev/null && echo "FAIL SYED Gold stopped responding (see dialogs.txt)" >> $RES
cat $RES
CR=$(grep -c "FATAL EXCEPTION" shots/crash.txt)
echo "crashes: $CR"
if [ "$CR" -gt 0 ]; then cat shots/crash.txt; exit 1; fi
if grep -q FAIL $RES; then exit 1; fi
exit 0
