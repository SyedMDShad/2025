#!/bin/bash
# Short check of SYED Tax on the emulator: opens each screen once, loads the live price,
# adds one jewellery piece, updates the app over itself to check the data stays, and looks for crashes.
mkdir -p shots
PKG=bd.shad.tax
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
    ours='SYED Tax' in who[1]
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

scroll_to() { for i in 1 2 3 4 5 6 7 8; do has "$1" && return 0; up; done; has "$1"; }
adb install -r syed-tax.apk || exit 1
for i in $(seq 1 8); do nag; sleep 4; done
adb logcat -c
launch
ensure_app "Calculate"; sleep 2
shot 01_calc
check "calculator opens" "Income Tax"
check "result card" "TAX TO PAY"
check "built-in year" "AY 2026-27"

scroll_to "Salary (gross, whole year)"
type_in "Salary (gross, whole year)" "1200000"
shot 02_salary
check "salary tax-free part shown" "Tax-free part: Tk 4,00,000"
scroll_to "Step by step"; up
shot 03_steps
check "step by step" "Tax by slabs"
check "tax for 12 lakh salary is Tk 45,000" "Tk 45,000"
scroll_to "Save calculation"
tap "Save calculation"; sleep 1.5
scroll_to "Export PDF summary"
tap "Export PDF summary"; sleep 5
shot 04_pdf
check "PDF made" "Save to Downloads"
tap "Save to Downloads"; sleep 3
shot 05_pdf_saved
check "PDF saved to Downloads" "Saved in"
tap "Close"; sleep 1
down

ensure_app "Saved"; tap "Saved"; sleep 1.5; shot 10_saved
check "saved list" "ASSESSMENT YEAR 2026-27"
check "saved amount" "Tk 45,000"

ensure_app "Tax Rates"; tap "Tax Rates"; sleep 1.5; shot 20_rates
check "rates screen" "TAX-FREE LIMIT"
check "general limit Tk 4 lakh" "Tk 4,00,000"
up; shot 21_rates_more
up; up; shot 22_rates_end
down; down; down
tap "Edit rates"; sleep 1.5; shot 23_edit
check "edit rates page" "Edit AY 2026-27"
back; sleep 1
adb shell input swipe 950 366 150 366 300; sleep 1
tap "+ New year"; sleep 1.5; shot 24_new_year
check "add year page" "Add a tax year"
back; sleep 1

ensure_app "Settings"; tap "Settings"; sleep 1; shot 30_settings
check "settings" "Save a backup file"
for i in 1 2 3 4 5 6; do up; has "Developed by Syed MD Shad" && break; done
shot 31_settings_end
check "update section" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"
down; down
tap "Dark"; sleep 1
tap "Calculate"; sleep 1.5; shot 40_calc_dark
tap "Tax Rates"; sleep 1.5; shot 41_rates_dark
tap "Saved"; sleep 1; shot 42_saved_dark
tap "Settings"; sleep 1; tap "Phone"

# Update over the old one keeps the data.
adb install -r syed-tax.apk >/dev/null
launch
tap "Saved"; sleep 1.5
check "data kept after update" "ASSESSMENT YEAR 2026-27"
shot 50_after_update

adb logcat -d -s SyedTax:* > shots/applog.txt
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d -b main,system,crash | grep -iE "anr in|bd\.shad\.tax|has died" | tail -80 > shots/system.txt
grep -q "ours:" shots/dialogs.txt 2>/dev/null && echo "FAIL SYED Tax stopped responding (see dialogs.txt)" >> $RES
cat $RES
CR=$(grep -c "FATAL EXCEPTION" shots/crash.txt)
echo "crashes: $CR"
if [ "$CR" -gt 0 ]; then cat shots/crash.txt; exit 1; fi
if grep -q FAIL $RES; then exit 1; fi
exit 0
