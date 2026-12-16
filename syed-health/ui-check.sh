#!/bin/bash
# Short check of SYED Health on the emulator: opens each screen once, checks the main features,
# makes a medicine alarm ring while the phone sleeps in Doze, and saves a screenshot of each step.
mkdir -p shots
PKG=bd.shad.health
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
start_app() { adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 5; nag; }
launch() { adb shell am force-stop $PKG; start_app; }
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
    print((a + c) // 2, (b + d) // 2, a, b, c, d)
PY
}
tap() {
  read X Y _ <<< "$(find_xy "$@")"
  if [ -n "$X" ]; then adb shell input tap $X $Y; else echo "not found: $1" >> shots/missing.txt; fi
  sleep 1.5
}
has() { dump; grep -q "$1" ui.xml; }
check() { if has "$2"; then echo "PASS $1" >> $RES; else echo "FAIL $1 (no '$2')" >> $RES; fi; }
up() { adb shell input swipe 540 1900 540 700 400; sleep 1; }
down() { adb shell input swipe 540 600 540 2000 300; adb shell input swipe 540 600 540 2000 300; sleep 1; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
put() { adb push "$1" /data/local/tmp/put.tmp >/dev/null; adb shell "cat /data/local/tmp/put.tmp | run-as $PKG sh -c 'mkdir -p \$(dirname $2); cat > $2'"; }

# =============== Part 1: the real app (release build), new user
adb install -r syed-health.apk || exit 1
launch
shot 01_welcome
check "welcome screen" "SYED Health"
up; shot 02_welcome_more
tap "Get started"; sleep 2
shot 03_first_person
check "add first person opens" "Add a person"
back
tap "Medicines"; shot 04_meds_empty
tap "Family"; shot 05_family_empty
tap "Med Info"; shot 06_info
check "medicine info list loads" "Paracetamol"
tap "More"; shot 07_more
tap "Settings"; shot 08_settings
for i in 1 2 3 4 5; do up; has "Developed by Syed MD Shad" && break; done
shot 09_settings_end
check "update section" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"
adb logcat -d -s AndroidRuntime:E > shots/crash_release.txt
adb uninstall $PKG >/dev/null

# =============== Part 2: test build with a family, medicines and readings
adb logcat -c
adb install -r syed-health-test.apk || exit 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG SCHEDULE_EXACT_ALARM allow >/dev/null 2>&1
adb shell appops set $PKG USE_FULL_SCREEN_INTENT allow >/dev/null 2>&1
NOW=$(adb shell date +%s | tr -d '\r')
python3 - "$NOW" <<'PY'
import json, sys, random, datetime
random.seed(3)
now = int(sys.argv[1]) * 1000
dt = datetime.datetime.utcfromtimestamp(now / 1000)  # emulator clock runs on UTC
minute = dt.hour * 60 + dt.minute + 3
day0 = now - now % 86400000
epochDay = now // 86400000
P = "abba00000000000a"
people = [dict(id=P, name="Abba", relation="Father", birthYear=1958, gender="Male", blood="B+",
               allergies="Penicillin", conditions="Diabetes, high blood pressure", notes="", color=0, created=now - 30*86400000),
          dict(id="me00000000000000", name="Shad", relation="Me", birthYear=1995, gender="Male", blood="O+",
               allergies="", conditions="", notes="", color=2, created=now - 30*86400000)]
meds = [dict(id="napa000000000000", personId=P, name="Napa", strength="500 mg", form="Tablet", amount=1, times=[minute % 1440],
             days=0, meal="After meal", startDay=0, endDay=0, stock=20, refillAt=5, notes="", active=True, created=now - 20*86400000),
        dict(id="seclo00000000000", personId=P, name="Seclo", strength="20 mg", form="Capsule", amount=1, times=[30],
             days=0, meal="Before meal", startDay=0, endDay=0, stock=3, refillAt=5, notes="", active=True, created=now - 20*86400000),
        dict(id="metf000000000000", personId=P, name="Metformin", strength="500 mg", form="Tablet", amount=1, times=[60, 1260],
             days=0, meal="With meal", startDay=0, endDay=epochDay + 10, stock=-1, refillAt=5, notes="", active=True, created=now - 20*86400000)]
logs = []
for b in range(1, 15):
    at = day0 - b*86400000 + 30*60000
    if b % 5 != 0: logs.append(dict(medId="seclo00000000000", at=at, status="taken", doneAt=at + 600000))
readings = []
for b in range(14):
    t = now - b*86400000 - 7200000
    readings.append(dict(id="bp%014d" % b, personId=P, type="bp", at=t, v1=random.randint(125, 158), v2=random.randint(78, 96), v3=random.randint(68, 88), tag="", note=""))
    readings.append(dict(id="su%014d" % b, personId=P, type="sugar", at=t, v1=round(random.uniform(5.6, 9.2), 1), v2=0, v3=0, tag="Fasting", note=""))
doctors = [dict(id="doc0000000000000", name="Dr. Rahman", specialty="Medicine", phone="01700000000", chamber="City Clinic",
                address="Dhanmondi, Dhaka", schedule="Sat-Thu 5pm-9pm", fee="1000", notes="")]
visits = [dict(id="vis0000000000000", personId=P, at=now - 10*86400000, doctorId="doc0000000000000", doctorName="",
               reason="Sugar check", notes="Keep walking every day", photos=[], nextVisit=now + 5*86400000)]
json.dump(dict(version=1, people=people, meds=meds, logs=logs, readings=readings, visits=visits, records=[], doctors=doctors, eyes=[]), open("seed.json", "w"))
open("prefs.xml", "w").write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n    <boolean name=\"setupDone\" value=\"true\" />\n    <string name=\"mainPerson\">%s</string>\n</map>\n" % P)
print("Napa due at minute", minute)
PY
put seed.json files/data/health.json
put prefs.xml shared_prefs/settings.xml
launch
shot 20_today
check "seeded medicines show on Today" "Napa"
check "low stock warning" "Seclo"
up; shot 21_today_more; down
tap "Medicines"; shot 22_meds
tap "Seclo"; sleep 1; shot 23_med_detail
check "medicine detail" "14 days"
back
tap "Family"; shot 24_family
tap "Abba"; sleep 1; shot 25_person
check "allergy shows" "Penicillin"
up; shot 26_person_more
tap "Blood pressure"; sleep 1; shot 27_bp_chart
check "BP chart" "mmHg"
back; back; down
tap "Med Info"; sleep 1
tap "Napa"; sleep 1; shot 28_info_napa
check "Bangla medicine info" "ডাক্তারের"
back
tap "More"; shot 29_more
tap "Doctors"; shot 30_doctors
tap "Dr. Rahman"; shot 31_doctor
back; back
tap "Eye test"; shot 32_eye
back
tap "Dose history"; shot 33_history
back
tap "Alarm check"; shot 34_alarm_check
back
tap "Backup and restore"; shot 35_backup
back
adb shell dumpsys alarm | grep -A3 "$PKG" > shots/alarm_set.txt
grep -q "$PKG" shots/alarm_set.txt && echo "PASS alarm is set with the system" >> $RES || echo "FAIL no alarm set" >> $RES

# The alarm: Napa is due 3 minutes after the seed time. Put the phone to sleep in Doze and wait.
adb shell input keyevent KEYCODE_HOME; sleep 1
adb shell svc power stayon false
adb shell dumpsys battery unplug
adb shell input keyevent KEYCODE_SLEEP; sleep 5
adb shell dumpsys deviceidle enable all > shots/doze.txt 2>&1
adb shell dumpsys power | grep -m1 mWakefulness >> shots/doze.txt
adb shell dumpsys deviceidle force-idle deep >> shots/doze.txt 2>&1
adb shell dumpsys deviceidle get deep >> shots/doze.txt 2>&1
grep -q "^IDLE" shots/doze.txt && echo "PASS phone in deep Doze before the alarm" >> $RES || echo "NOTE phone did not reach deep Doze on the emulator" >> $RES
for i in $(seq 1 120); do adb logcat -d -s SyedHealth:I | grep -q "alarm ringing" && break; sleep 2; done
sleep 4
adb shell dumpsys activity activities | grep -q "AlarmActivity" && echo "PASS alarm screen opened on its own" >> $RES || echo "FAIL alarm screen did not open with screen off" >> $RES
adb logcat -d -s SyedHealth:* > shots/applog.txt
grep -q "alarm fired" shots/applog.txt && echo "PASS alarm fired in Doze" >> $RES || echo "FAIL alarm did not fire" >> $RES
grep -q "alarm ringing" shots/applog.txt && echo "PASS alarm sound started" >> $RES || echo "FAIL alarm sound did not start" >> $RES
adb shell input keyevent KEYCODE_WAKEUP; sleep 2
adb shell dumpsys deviceidle unforce >/dev/null; adb shell dumpsys battery reset; adb shell svc power stayon true
adb shell wm dismiss-keyguard; sleep 2
shot 40_alarm_screen
if has "I took it"; then echo "PASS alarm screen shows" >> $RES
else adb shell wm dismiss-keyguard; sleep 2; shot 41_alarm_screen_unlocked; check "alarm screen shows" "I took it"; fi
tap "I took it"; sleep 3
adb shell dumpsys activity services $PKG | grep -q "AlarmService" && echo "FAIL alarm still ringing after I took it" >> $RES || echo "PASS alarm stopped" >> $RES
launch
shot 42_today_after
check "dose marked taken" "Taken"

# Update over the old one keeps the data.
adb install -r syed-health-test.apk >/dev/null
launch
check "data kept after update" "Napa"
shot 43_after_update

adb logcat -d -s AndroidRuntime:E > shots/crash_test.txt
cat shots/result.txt
CR=$(cat shots/crash_release.txt shots/crash_test.txt | grep -c "FATAL EXCEPTION")
echo "crashes: $CR"
if [ "$CR" -gt 0 ]; then cat shots/crash_*.txt; exit 1; fi
if grep -q FAIL $RES; then exit 1; fi
exit 0
