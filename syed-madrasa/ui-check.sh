#!/bin/bash
# Updates the Store version, filled with made-up records, to the new app and uses it like a person would.
API=${1:-34}; PART=${2:-1}; PKG=bd.shad.madrasa; mkdir -p shots; RES=shots/result.txt; : > $RES
adb shell wm size 1080x2340; adb shell wm density 450
adb shell settings put system screen_off_timeout 1800000; adb shell svc power stayon true
adb shell settings put global hidden_api_policy 1
adb shell settings put global hide_error_dialogs 1 # the emulator's own home screen may freeze; its message must not cover the app
shot() { sleep 1; adb exec-out screencap -p > "shots/$1.png"; }
step() { echo "-- $1 $(date +%T)"; }
dump() { rm -f ui.xml; adb shell rm -f /sdcard/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1; [ -s ui.xml ] || { sleep 1.5; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1; }; [ -f ui.xml ] || echo "<none/>" > ui.xml; }
xy() { dump; python3 - "$@" <<'PY'
import re, sys
x = open('ui.xml', encoding='utf-8').read(); t = re.escape(sys.argv[1]); last = len(sys.argv) > 2
b = r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'
ms = list(re.finditer(r'(?:text|content-desc)="' + t + b, x)) or list(re.finditer(r'(?:text|content-desc)="[^"]*' + t + r'[^"]*' + b, x))
ms = [m for m in ms if int(m[4]) > int(m[2])]
if ms: m = ms[-1 if last else 0]; a, c, d, e = map(int, m.groups()); print((a + d) // 2, (c + e) // 2)
PY
}
tap() { read X Y <<< "$(xy "$@")"; if [ -n "$X" ]; then adb shell input tap $X $Y; sleep 1.2; return 0; fi; echo "FAIL not found: $1" >> $RES; return 1; }
seek() { local k; for k in $(seq 1 14); do read X Y <<< "$(xy "$1")"; if [ -n "$X" ] && [ "$Y" -lt 2220 ] && [ "$Y" -gt 200 ]; then adb shell input tap $X $Y; sleep 1.2; return 0; fi; adb shell input swipe 540 1800 540 700 350; sleep 0.7; done; echo "FAIL not found: $1" >> $RES; return 1; }
check() { dump; if grep -qF "$2" ui.xml; then echo "PASS $1" >> $RES; else echo "FAIL $1 (no '$2')" >> $RES; shot "fail_$(echo $1 | tr ' ' '_')"; fi; }
wait_for() { local k; for k in $(seq 1 20); do dump; grep -qF "$1" ui.xml && return 0; sleep 1; done; return 1; }
text() { dump; if grep -qE "text=\"$2\"" ui.xml; then echo "PASS $1" >> $RES; else echo "FAIL $1 (no '$2' alone)" >> $RES; shot "fail_$(echo $1 | tr ' ' '_')"; fi; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1; }
launch() { adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 2; for k in 1 2 3; do read X Y <<< "$(xy Wait)"; [ -n "$X" ] && grep -q "responding" ui.xml && adb shell input tap $X $Y && sleep 3 || break; done; }
printed() { # the print window with a preview
  local k; for k in $(seq 1 15); do adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" | grep -q printspooler && break; sleep 1; done
  sleep 7; shot "$1"
  if adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" | grep -q printspooler; then echo "PASS print opens: $1" >> $RES; back; else echo "FAIL print did not open: $1" >> $RES; adb logcat -d | grep -iE "MadrasaPrint|chromium|printspooler" | grep -v nativeloader | cut -c1-200 | tail -20 >> $RES; fi
  for k in 1 2 3 4 5 6; do adb shell dumpsys window | grep -E "mCurrentFocus" | grep -q "$PKG/" && break; sleep 1; done; [ "$k" = 6 ] && echo "note: the app was not in front after $1" >> $RES
}
adb root >/dev/null; sleep 3; adb wait-for-device
# a freshly started emulator is busy with itself for a while: wait until its screen can be read
for k in $(seq 1 25); do adb shell uiautomator dump /sdcard/ui.xml 2>&1 | grep -q "dumped to" && break; adb shell am force-stop com.google.android.apps.nexuslauncher; adb shell input keyevent KEYCODE_HOME; sleep 3; done; echo "emulator ready after $k"
adb logcat -c

if [ "$PART" = 5 ]; then # ---- an early copy finds and installs the published version by itself
  NEW=$(curl -sfL https://raw.githubusercontent.com/SyedMDShad/2025/store-index/index.json | python3 -c "import json,sys; print(max([int(r['tag_name'][14:]) for r in json.load(sys.stdin) if r['tag_name'].startswith('madrasa-build-')] or [0]))")
  echo "published: $NEW" >> $RES; adb install -r early.apk; adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow; launch
  tap "Student" last || true; launch; tap "Students" last; tap "Add student"; read X Y <<< "$(xy Name)"; adb shell input tap $X $((Y + 110)); sleep 1; adb shell input text "Abdul%sKarim"; adb shell input keyevent KEYCODE_ESCAPE; sleep 1; tap "Choose"; sleep 1; tap "Hifz" last; tap "Save"; sleep 1.5; shot 49_saved
  launch; tap "Students" last; check "the student is there before the update" "Abdul Karim"; tap "Settings"; for k in 1 2 3 4; do adb shell input swipe 540 1700 540 700 250; done; sleep 1; tap "Look for an update"; sleep 6; shot 50_look
  if [ "$NEW" -gt 5 ]; then
    tap "Update now"; sleep 3; shot 51_downloading; sleep 7; shot 52_ask; for b in Update UPDATE Install INSTALL; do read X Y <<< "$(xy $b)"; [ -n "$X" ] && grep -q packageinstaller ui.xml && adb shell input tap $X $Y && break; done; sleep 12; shot 53_after
    V=$(adb shell dumpsys package $PKG | grep -o 'versionCode=[0-9]*' | head -1); [ "$V" = "versionCode=$NEW" ] && echo "PASS updated from inside to $NEW" >> $RES || echo "FAIL still $V" >> $RES
    launch; tap "Students" last; shot 54_students; check "the records are still there" "Abdul Karim"
  else check "no newer version yet" "newest version"; fi
  adb logcat -d -s AndroidRuntime:E Madrasa:E > shots/crash.txt; cat $RES; grep -q "$PKG" shots/crash.txt && exit 1; grep -q "^FAIL" $RES && exit 1; exit 0
fi

# ---- the Store version with records in it
adb install -r old.apk || exit 1
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 4; adb shell am force-stop $PKG
D=/data/data/$PKG/files; U=$(adb shell stat -c %U /data/data/$PKG | tr -d '\r')
adb exec-out screencap -p > p.png
adb shell "rm -f $D/data/*; mkdir -p $D/data $D/photos"; for f in olddata/*.json; do adb push "$f" $D/data/ >/dev/null; done; adb push p.png $D/photos/photo_1.jpg >/dev/null
adb shell "chown -R $U:$U $D && restorecon -RF $D"
launch; shot 00_old_app; check "old app shows the records" "Annual Waz Mahfil"
adb shell am force-stop $PKG

# ---- the update
adb install -r syed-madrasa.apk || { echo "FAIL the update did not install over the old app" >> $RES; cat $RES; exit 1; }
adb shell am start -W -n $PKG/.MainActivity >/dev/null; wait_for "Your records are here"; shot 01_moved; check "records came over" "Your records are here"
seek "Go on"; shot 02_home; check "home knows the madrasa" "Darul Uloom Test Madrasa"; text "home counts the students" "44"
case $PART in
1)
tap "Students" last; shot 03_students; check "students are there" "Abdur Rahim"
tap "Abdur Rahim"; shot 04_student; check "a student's page" "of 30 paras"
tap "ID card"; printed 05_print_idcard; shot 05b_after_print; check "back on the student after printing" "Take a fee"
tap "Take a fee"; shot 06_fee; tap "Take ৳"; sleep 1; shot 07_fee_saved; back; back
launch; tap "Money"; shot 08_money; check "money adds up" "Came in"
tap "Tools"; shot 09_tools; tap "Attendance"; shot 10_attendance; tap "Everybody else is present: save"; sleep 1.5; check "attendance says saved" "A tap on a mark changes it"; shot 10b_attendance_saved; launch; text "attendance is saved" "1/5"
# ---- the records as they are on the phone
adb shell am force-stop $PKG; for f in madrasa.db madrasa.db-wal; do adb pull $D/$f . >/dev/null 2>&1; done; adb shell ls -l $D > shots/files.txt
python3 - >> $RES <<'PY'
import sqlite3
c = sqlite3.connect('madrasa.db'); q = lambda s: c.execute(s).fetchone()[0]
def ok(n, a, b): print(('PASS' if a == b else 'FAIL'), n, a, '' if a == b else 'wanted %s' % b)
ok('integrity', q('pragma integrity_check'), 'ok'); ok('links', len(c.execute('pragma foreign_key_check').fetchall()), 0)
ok('students', q('select count(*) from student'), 45); ok('receipts', q('select count(*) from receipt'), 30); ok('donations in poisha', q('select sum(amount) from receipt'), sum(i * 500 for i in range(1, 31)) * 100)
ok('staff', q('select count(*) from staff'), 5); ok('photo kept', q("select count(*) from student where photo='photo_1.jpg'"), 1); ok('hifz lessons', q('select count(*) from hifz_log'), 30); print('attendance days', q('select count(*) from att_day'))
PY

;;
2)
launch; tap "Tools"; seek "Exams and marks"; tap "2026"; shot 11_exam; tap "Results"; shot 12_results; tap "All marksheets"; printed 13_print_marksheets
launch; tap "Tools"; seek "Donation receipts"; tap "Donor 9"; shot 14_receipt; tap "Print receipt"; printed 15_print_receipt
launch; tap "Tools"; seek "Posters"; tap "বার্ষিক"; sleep 2; shot 16_poster; back; back
launch; tap "Tools"; seek "Seal maker"; sleep 1; shot 17_seal; tap "Save picture"; shot 18_seal_saved; sleep 1; n=$(adb shell "find /sdcard/Pictures /sdcard/Download -name '*.png' -size +2k 2>/dev/null" | tr -d "\r" | head -1); [ -n "$n" ] && echo "PASS picture saved: $n" >> $RES || echo "FAIL no picture saved" >> $RES
launch; tap "Tools"; seek "Certificates"; tap "Abdur Rahim"; tap "Print"; printed 19_print_sanad

;;
3)
# ---- a backup into Downloads, a change, and the backup back
launch; tap "Settings"; seek "Backup and restore"; shot 20_backup; tap "Save a backup now"; sleep 4; shot 21_save_window
tap "SAVE" || tap "Save"; sleep 4; shot 22_backup_saved
ls_zip=$(adb shell "find /sdcard/Download /sdcard/Documents -name 'Madrasa*.zip' 2>/dev/null" | tr -d '\r' | head -1); if [ -n "$ls_zip" ]; then echo "PASS backup file: $ls_zip" >> $RES; adb pull "$ls_zip" shots/backup.zip >/dev/null; else echo "FAIL no backup file" >> $RES; fi
launch; tap "Students"; tap "Tanvir Hasan"; tap "More"; tap "Delete"; sleep 1; shot 23_delete; tap "Delete everything"; sleep 1; launch; text "one student less" "43"
tap "Settings"; seek "Backup and restore"; tap "Restore a backup"; sleep 4; shot 24_open_window; tap "Madrasa 20" last; sleep 3; shot 25_ask; tap "Put it back"; sleep 4; shot 26_restored; launch; text "the backup brought the student back" "44"

;;
4)
# ---- night, large text, settings, update check
adb shell cmd uimode night yes; launch; shot 30_night; adb shell cmd uimode night no
adb shell settings put system font_scale 1.3; launch; shot 31_large; adb shell settings put system font_scale 1.0
launch; tap "Settings"; for k in 1 2 3 4; do adb shell input swipe 540 1700 540 700 250; done; sleep 1; shot 32_settings_end; check "credit" "Developed by Syed MD Shad"
tap "Look for an update"; sleep 6; shot 33_update; check "update check answers" "newest version"

# ---- a new person: the app with nothing in it
adb uninstall $PKG >/dev/null; adb install -r syed-madrasa.apk; launch; shot 40_new; check "new app opens" "What is your madrasa called?"
tap "Student" last || true; launch; tap "Students" last; tap "Add student"; read X Y <<< "$(xy Name)"; adb shell input tap $X $((Y + 110)); sleep 1; adb shell input text "Abdul%sKarim"; adb shell input keyevent KEYCODE_ESCAPE; sleep 1; shot 41_form; tap "Choose"; sleep 1; shot 42_pick; tap "Hifz" last; tap "Save"; sleep 1.5; shot 43_saved; check "a new student is saved" "Abdul Karim"

;;
esac

adb logcat -d -s AndroidRuntime:E Madrasa:E > shots/crash.txt; adb logcat -d > shots/log.txt
cat $RES
if grep -q "$PKG" shots/crash.txt; then echo "The app crashed"; cat shots/crash.txt; exit 1; fi
if grep -q "^FAIL" $RES; then exit 1; fi
exit 0
