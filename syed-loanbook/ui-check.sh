#!/bin/bash
# Short check of SYED Loan Book on the emulator: opens each screen once, adds a person and a loan,
# adds a repayment, checks the totals, updates the app over itself to check the book stays, and looks for crashes.
mkdir -p shots
PKG=bd.shad.loanbook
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
m=re.search(r'text=\"(?:Wait|Close app)\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x)
print('' if not m else '%d %d'%((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2))")
  if [ -n "$P" ]; then adb shell input tap $P; sleep 2; fi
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
check() { if has "$2"; then echo "PASS $1" >> $RES; else echo "FAIL $1 (no '$2')" >> $RES; fi; }
up() { adb shell input swipe 540 1800 540 700 400; sleep 1; }
down() { adb shell input swipe 540 600 540 2000 300; adb shell input swipe 540 600 540 2000 300; sleep 1; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
hidekb() { adb shell dumpsys input_method | grep -q "mInputShown=true" && back; }
type_in() { tap "$1" last; adb shell input text "$2"; sleep 1; hidekb; }

adb install -r syed-loanbook.apk || exit 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb logcat -c
launch
shot 01_home_empty
check "home opens" "THEY OWE YOU"
check "empty book note" "Your book is empty"

# Add a loan from the home screen: gave Tk 5000 to a new person, due in 1 week.
tap "I gave money"; sleep 1.5
check "new loan page" "New loan"
type_in "Person" "Test%sRahim"
type_in "Amount" "5000"
tap "1 week"
shot 10_new_loan
up
type_in "Note (optional)" "Shop%sstock"
up
tap "Save"; sleep 2
shot 11_loan_page
check "loan saved" "THEY STILL OWE YOU"
check "loan amount" "Tk 5,000"

# Repayment of 2000.
tap "They paid back"; sleep 1.5
shot 12_pay_dialog
tap "Amount" last
adb shell input keyevent KEYCODE_MOVE_END
for i in 1 2 3 4 5 6; do adb shell input keyevent KEYCODE_DEL; done
adb shell input text "2000"; sleep 1; hidekb
tap "Save" last; sleep 2
shot 13_after_payment
check "repayment saved" "Tk 3,000"

# Took Tk 1200 from the same person.
back
tap "Loans"; sleep 1
shot 20_loans
check "loans list" "Test Rahim"
tap "Add loan"; sleep 1.5
tap "I took money"
type_in "Person" "Test"
tap "Test Rahim"
type_in "Amount" "1200"
up
tap "Save"; sleep 2
check "second loan saved" "YOU STILL OWE"
back

tap "People"; sleep 1.5
shot 30_people
check "people list" "Test Rahim"
check "person net" "Tk 1,800"
tap "Test Rahim"; sleep 1.5
shot 31_person
check "person page" "OWES YOU"
up; up; shot 32_person_more
check "running balance" "RUNNING BALANCE"
back

tap "Home"; sleep 1.5
shot 40_home
check "home total owed" "Tk 3,000"
check "home total owe" "Tk 1,200"
check "due soon list" "Due in 7 days"

tap "Loans"; sleep 1
type_in "Search name, note, amount or date" "stock"
shot 41_search
check "search finds note" "Shop stock"
tap "Home"

tap "Settings"; sleep 1.5; shot 50_settings
check "reminders section" "Remind me"

# Exports go through the phone's own "save file" screen.
savefile() {
  sleep 4; shot "$1"
  if has 'text="SAVE"'; then tap "SAVE"; elif has 'text="Save"'; then tap "Save" last; else echo "not found: save button ($1)" >> shots/missing.txt; fi
  sleep 3
}
up
tap "Export PDF report"; savefile 52_pdf_picker
check "PDF report export" "PDF report saved."
tap "Export spreadsheet (CSV)"; savefile 53_csv_picker
check "CSV export" "Spreadsheet saved."
tap "Save a backup file"; savefile 54_backup_picker
check "backup file export" "Backup saved."
tap "Daily copies on this phone"; sleep 1.5; shot 55_daily_copies
check "daily copy exists" "$(date +%Y-%m-%d)"
back
for i in 1 2 3 4 5 6; do up; has "Developed by Syed MD Shad" && break; done
shot 51_settings_end
check "update section" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"
down; down
tap "Dark"; sleep 1
tap "Home"; sleep 1.5; shot 60_home_dark
tap "People"; sleep 1; tap "Test Rahim"; sleep 1.5; shot 61_person_dark; back
tap "Settings"; sleep 1; tap "Phone"

# The daily reminder check is an alarm set when the app opens.
adb shell dumpsys alarm | grep -q "$PKG" && echo "PASS daily reminder alarm is set" >> $RES || echo "FAIL daily reminder alarm not set" >> $RES

# Update over the old one keeps the book.
adb install -r syed-loanbook.apk >/dev/null
launch
tap "People"; sleep 1.5
check "book kept after update" "Test Rahim"
shot 70_after_update

adb logcat -d -s SyedLoanBook:* > shots/applog.txt
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
cat $RES
CR=$(grep -c "FATAL EXCEPTION" shots/crash.txt)
echo "crashes: $CR"
if [ "$CR" -gt 0 ]; then cat shots/crash.txt; exit 1; fi
if grep -q FAIL $RES; then exit 1; fi
exit 0
