#!/bin/bash
# Short check of SYED Madrasa on the emulator: a new user, then the test build with sample records.
# Opens every tool once, tries the main actions and prints, saves a screenshot of each and the crash log.
mkdir -p shots
PKG=bd.shad.madrasa
RES=shots/result.txt
: > $RES
adb shell wm size 1080x2340
adb shell wm density 450
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
shot() { sleep 1.5; adb exec-out screencap -p > "shots/$1.png"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1; }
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
    if d > b: print((a + c) // 2, (b + d) // 2)
PY
}
tap() {
  read X Y <<< "$(find_xy "$@")"
  if [ -n "$X" ]; then adb shell input tap $X $Y; sleep 1.5; return 0; fi
  echo "not found: $1" >> shots/missing.txt; return 1
}
up() { adb shell input swipe 540 1800 540 900 400; sleep 1; }
# Scrolls down until the text shows, then taps it.
seek() {
  local k
  for k in 1 2 3 4 5 6 7 8; do
    read X Y <<< "$(find_xy "$1")"
    if [ -n "$X" ] && [ "$Y" -lt 2050 ]; then adb shell input tap $X $Y; sleep 2; return 0; fi
    up
  done
  echo "not found: $1" >> shots/missing.txt; return 1
}
has() { dump; grep -q "$1" ui.xml; }
check() { if has "$2"; then echo "PASS $1" >> $RES; else echo "FAIL $1 (no '$2')" >> $RES; fi; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
# Leaves Android's print screen if it opened.
leave_print() {
  for i in 1 2 3 4 5 6; do
    adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" | grep -q printspooler && break; sleep 1
  done
  shot "$1"
  if adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" | grep -q printspooler; then
    echo "PASS print opens: $1" >> $RES; back; sleep 1
  else
    echo "FAIL print did not open: $1" >> $RES
  fi
  adb shell dumpsys window | grep -E "mCurrentFocus" | grep -q printspooler && back
}
put() { adb push "$1" /data/local/tmp/put.tmp >/dev/null; adb shell "cat /data/local/tmp/put.tmp | run-as $PKG sh -c 'mkdir -p \$(dirname $2); cat > $2'"; }

# =============== Part 1: the real app, new user
adb install -r syed-madrasa.apk || exit 1
launch
shot 01_home_new
check "home opens" "SYED Madrasa"
tap "Students"; shot 02_students_empty
tap "Add student"; sleep 1; shot 03_add_student
tap "Name"; adb shell input text "Abdur%sRahim"; sleep 1
adb shell input keyevent KEYCODE_ESCAPE; sleep 1
seek "Hifz"; tap "Save"; sleep 2
shot 04_student_saved
check "student saved" "Abdur Rahim"
launch; tap "Money"; shot 05_money
tap "Settings"; shot 06_settings
check "update section" "Version 1.0"
up; up; shot 07_settings_end
check "developer credit" "Developed by Syed MD Shad"
adb logcat -d -s AndroidRuntime:E > shots/crash_release.txt
adb uninstall $PKG >/dev/null

# =============== Part 2: test build with sample records
adb logcat -c
adb install -r syed-madrasa-test.apk || exit 1
python3 - <<'PY'
import json, time, datetime, os
os.makedirs('seed', exist_ok=True)
t = datetime.date.today()
d = lambda n: (t + datetime.timedelta(days=n)).isoformat()
m = t.strftime('%Y-%m')
def w(col, items):
    json.dump({"v": 1, "items": [{"id": i, "f": f} for i, f in items]}, open('seed/%s.json' % col, 'w'), ensure_ascii=False)
w("profile", [(1, {"nameEn": "Khankaye Karamatia Sharif Madrasa", "nameBn": "খানকায়ে কারামতিয়া শরীফ মাদ্রাসা",
    "address": "Dhaka, Bangladesh", "phone": "01700000000", "principal": "Maulana Test", "bismillah": "1"})])
w("students", [(101, {"name": "Muas Syed", "nameBn": "মুয়াজ", "cls": "Hifz", "roll": "1", "guardian": "Test Guardian", "phone": "01711111111", "fee": "500", "hifzDone": "12", "status": "Studying"}),
               (102, {"name": "Abdullah", "cls": "Hifz", "roll": "2", "guardian": "Karim", "phone": "01722222222", "fee": "500", "hifzDone": "5"}),
               (103, {"name": "Yusuf", "cls": "Nurani 1", "roll": "1", "guardian": "Rahman", "phone": "01733333333", "fee": "300"})])
w("staff", [(201, {"name": "Hafez Test", "role": "Hifz teacher", "phone": "01744444444", "salary": "12000"})])
w("events", [(301, {"title": "Annual Waz Mahfil 2027", "titleBn": "বার্ষিক ওয়াজ মাহফিল ২০২৭", "kind": "Waz mahfil", "date": d(20), "start": "14:00", "venue": "Madrasa field"})])
w("event_task", [(311, {"event": "301", "task": "Book the sound system", "due": d(10)}), (312, {"event": "301", "task": "Print posters", "done": "1"})])
w("event_cost", [(321, {"event": "301", "item": "Stage", "kind": "Expense", "amount": "15000"})])
w("speakers", [(331, {"event": "301", "name": "Maulana Speaker", "honor": "Maulana", "role": "Main speaker", "status": "Confirmed", "day": d(20), "slot": "20:00"})])
w("volunteers", [(341, {"event": "301", "name": "Volunteer One", "phone": "01755555555"})])
w("receipts", [(401, {"no": "1", "date": t.isoformat(), "donor": "Donor One", "fund": "Madrasa", "amount": "5000", "method": "Cash"}),
               (402, {"no": "2", "date": t.isoformat(), "donor": "Donor Two", "fund": "Building fund", "amount": "20000", "method": "bKash"})])
w("notices", [(501, {"title": "Mahfil holiday", "date": t.isoformat(), "body": "Classes are off on the mahfil day."})])
w("exams", [(601, {"name": "Half-yearly exam", "cls": "Hifz", "year": str(t.year)})])
w("exam_subject", [(611, {"exam": "601", "subject": "Quran Majid", "full": "100", "pass": "33"}), (612, {"exam": "601", "subject": "Tajweed", "full": "100", "pass": "33"})])
w("marks", [(621, {"exam": "601", "student": "101", "s_611": "88", "s_612": "75"}), (622, {"exam": "601", "student": "102", "s_611": "64", "s_612": "AB"})])
w("books", [(701, {"title": "Tafsir Test", "author": "Test"})])
w("stock", [(801, {"item": "Rice", "unit": "kg"})])
print("seeded")
PY
for f in seed/*.json; do put "$f" "files/data/$(basename $f)"; done
launch
shot 10_home_data
check "home shows next event" "Annual Waz Mahfil"
# Every tool once from Home.
i=11
for T in "Event Planner" "Poster Maker" "Speaker List" "Volunteers" "Attendance" "Hifz Tracker" "Guardians" "Marksheet" \
         "Question Paper" "Certificate" "ID Card" "Alumni" "Receipts" "Fees" "Salary Sheet" "Building Fund" \
         "Teachers" "Notice" "Library" "Boarding Meal" "Student Menu" "Kitchen Stock" "Seal Maker"; do
  launch
  if seek "$T"; then sleep 1; shot "${i}_$(echo $T | tr ' &' '__')"; echo "PASS opened $T" >> $RES; fi
  i=$((i+1))
done

# Main actions.
launch; seek "Event Planner"; tap "Annual Waz Mahfil"; shot 40_event
seek "Print program"; leave_print 41_print_program
launch; seek "Event Planner"; tap "Annual Waz Mahfil"; seek "Make poster"; sleep 3; shot 42_poster
check "poster editor opens" "Poster"
launch; seek "Receipts"; tap "Donor One"; seek "Print receipt"; leave_print 43_print_receipt
launch; seek "Marksheet"; tap "Half-yearly exam"; seek "Print marksheets"; leave_print 44_print_marksheets
launch; seek "Marksheet"; tap "Half-yearly exam"; seek "Results"; sleep 2; shot 45_results
check "results show" "Muas Syed"
launch; seek "Hifz Tracker"; tap "Muas Syed"; shot 46_hifz_student
launch; seek "ID Card"; seek "Print ID cards"; leave_print 47_print_idcards
launch; seek "Salary Sheet"; seek "Print salary sheet"; leave_print 48_print_salary
launch; seek "Seal Maker"; up; shot 49_seal
launch; seek "Attendance"; shot 50_attendance
seek "Save"; sleep 1; shot 51_attendance_saved
launch; seek "Fees"; shot 52_fees
launch; tap "Settings"; up; shot 53_settings_data

# An update must keep every record.
BEFORE=$(adb shell "run-as $PKG cat files/data/students.json files/data/receipts.json" | md5sum)
adb install -r syed-madrasa-test.apk >/dev/null
AFTER=$(adb shell "run-as $PKG cat files/data/students.json files/data/receipts.json" | md5sum)
if [ "$BEFORE" == "$AFTER" ]; then echo "PASS records kept through update" >> $RES; else echo "FAIL records changed by update" >> $RES; fi

# Dark mode, one look.
adb shell cmd uimode night yes
launch; shot 60_dark_home
seek "Event Planner"; tap "Annual Waz Mahfil"; shot 61_dark_event
adb shell cmd uimode night no

adb logcat -d -s AndroidRuntime:E > shots/crash.txt
cat $RES
cat shots/missing.txt 2>/dev/null
if grep -q "FATAL EXCEPTION" shots/crash.txt shots/crash_release.txt; then echo "App crashed"; cat shots/crash.txt shots/crash_release.txt; exit 1; fi
if grep -q "^FAIL" $RES; then echo "Some checks failed"; exit 1; fi
exit 0
