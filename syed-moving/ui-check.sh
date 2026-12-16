#!/bin/bash
# Short check of SYED Moving on the emulator: opens each screen once, makes a move with the ready-made checklist,
# adds a task, a box, a cost and a contact, exports the PDFs and a backup, updates the app over itself to check the data stays, and looks for crashes.
mkdir -p shots
PKG=bd.shad.moving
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
has() { dump; grep -qi "$1" ui.xml; }
check() { if has "$2"; then echo "PASS $1" >> $RES; else echo "FAIL $1 (no '$2')" >> $RES; fi; }
up() { adb shell input swipe 540 1800 540 700 400; sleep 1; }
down() { adb shell input swipe 540 600 540 2000 300; adb shell input swipe 540 600 540 2000 300; sleep 1; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
hidekb() { adb shell dumpsys input_method | grep -q "mInputShown=true" && back; }
type_in() { tap "$1" last; adb shell input text "$2"; sleep 1; hidekb; }

savefile() {
  sleep 4; shot "$1"
  if has 'text="SAVE"'; then tap "SAVE"; elif has 'text="Save"'; then tap "Save" last; else echo "not found: save button ($1)" >> shots/missing.txt; fi
  sleep 3
}

adb install -r syed-moving.apk || exit 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb logcat -c
launch
shot 01_home_empty
check "home opens empty" "Plan your first move"

# A new move from Dhaka home to the village home, today, with the ready-made checklist.
tap "New move" last; sleep 1.5
check "new move page" "Add the ready-made checklist"
type_in "Name" "Test%smove"
tap "Where you are moving from"; tap "Dhaka home"
tap "Where you are moving to"; tap "Village home"
tap "Pick the day"; sleep 1; shot 10_day_picker; tap "OK"
type_in "Budget (optional)" "20000"
shot 11_new_move
up
tap "Save" last; sleep 2
shot 12_home
check "move saved" "MOVING DAY"
check "move name" "Test move"
check "up next list" "Up next"

tap "Checklist"; sleep 1.5
shot 20_checklist
check "ready-made checklist added" "4 weeks before"
tap "Add task"; sleep 1.5
type_in "Task" "Buy%spacking%stape"
up
tap "Save" last; sleep 2
shot 21_after_task

tap "Boxes"; sleep 1.5
shot 30_boxes_empty
check "boxes page" "No boxes yet"
tap "Add the first box"; sleep 1.5
check "new box page" "New box"
tap "Pick"; tap "Kitchen"
type_in "What is inside" "Rice%scooker%sand%splates"
shot 31_new_box
up
tap "Save" last; sleep 2
shot 32_box_page
check "box saved" "Rice cooker and plates"
check "box goes to the new home" "Village home"
back
check "box in list" "Kitchen"
up
tap "Export box list (PDF)"; savefile 33_list_pdf
check "box list PDF" "Box list PDF saved."
tap "Box labels to print (PDF)"; savefile 34_labels_pdf
check "box labels PDF" "Box labels PDF saved."
down

tap "Costs"; sleep 1.5
tap "Add a cost"; sleep 1.5
type_in "Amount" "8000"
tap "Truck / pickup"
shot 40_new_cost
up
tap "Save" last; sleep 2
shot 41_costs
check "cost saved" "Tk 8,000"

tap "Home"; sleep 1.5
shot 42_home_filled
tap "Search"; sleep 1.5
type_in "rice cooker" "rice"
shot 43_search
check "search finds box" "Rice cooker and plates"
back
tap "Search"; sleep 1.5
type_in "rice cooker" "packing%stape"
check "own task saved" "Buy packing tape"
back
tap "Search"; sleep 1.5
type_in "rice cooker" "bkash"
shot 44_search_bkash
check "Bangladesh items in checklist" "bKash and Nagad"
back

tap "More"; sleep 1.5
shot 50_more
check "more page" "Daily task reminder"
tap "Contacts" last; sleep 1.5
tap "Add a contact"; sleep 1.5
type_in "Name" "Karim%sTruck"
type_in "Phone" "01700000000"
tap "Labour"
up
tap "Save" last; sleep 2
shot 51_contacts
check "contact saved" "Karim Truck"
back

for i in 1 2 3; do up; has "Save a backup file" && break; done
up
tap "Save a backup file"; savefile 52_backup
check "backup file export" "Backup saved."
tap "Daily copies on this phone"; sleep 1.5; shot 53_daily_copies
check "daily copy exists" "$(date +%Y-%m-%d)"
back
for i in 1 2 3 4 5 6; do up; has "Developed by Syed MD Shad" && break; done
shot 54_more_end
check "update section" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"
down; down; down
tap "Dark"; sleep 1
tap "Home"; sleep 1.5; shot 60_home_dark
tap "Boxes"; sleep 1.5; shot 61_boxes_dark
tap "Checklist"; sleep 1.5; shot 62_checklist_dark
tap "More"; sleep 1; tap "Phone"

# Reminders: one alarm for the next reminder is set.
adb shell dumpsys alarm | grep -q "$PKG" && echo "PASS reminder alarm is set" >> $RES || echo "FAIL reminder alarm not set" >> $RES

# Update over the old one keeps everything.
adb install -r syed-moving.apk >/dev/null
launch
check "move kept after update" "Test move"
tap "Boxes"; sleep 1.5
check "box kept after update" "Kitchen"
shot 70_after_update

adb logcat -d -s SyedMoving:* > shots/applog.txt
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
cat $RES
[ -f shots/missing.txt ] && cat shots/missing.txt
CR=$(grep -c "FATAL EXCEPTION" shots/crash.txt)
echo "crashes: $CR"
if [ "$CR" -gt 0 ]; then cat shots/crash.txt; exit 1; fi
if grep -q FAIL $RES; then exit 1; fi
exit 0
