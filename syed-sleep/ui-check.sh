#!/bin/bash
# Runs SYED Sleep on the emulator like a new user, then with a test sound full of snores, and saves a
# screenshot of every step. Fails if the app crashes or a check fails.
mkdir -p shots
PKG=bd.shad.sleep
RES=shots/result.txt
: > $RES
# Same screen as an S25 Ultra on its default setting (FHD+, 1080 x 2340).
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
home() { adb shell input keyevent KEYCODE_HOME; sleep 2; }
# Writes a file into the app's own storage (works on the test build only).
put() { adb push "$1" /data/local/tmp/put.tmp >/dev/null; adb shell "cat /data/local/tmp/put.tmp | run-as $PKG sh -c 'mkdir -p \$(dirname $2); cat > $2'"; }

# =============== Part 1: the real app (release build), new user
adb install -r syed-sleep.apk || exit 1
launch
shot 01_welcome
check "welcome screen shows" "SYED Sleep"
up; shot 02_welcome_more
tap "Allow"; sleep 2; shot 03_mic_question
tap "While using the app"; sleep 2
shot 04_notification_question
tap "Allow" last; sleep 2
shot 05_welcome_allowed
check "microphone shows allowed" "Microphone allowed"
up
tap "Continue"; sleep 2
shot 06_tonight_first
check "tonight screen" "Start sleep"
tap "Start sleep"; sleep 6
shot 07_sleeping
check "sleeping screen" "I'm awake"
adb shell dumpsys activity services $PKG | grep -q "SleepService" && echo "PASS listening service runs" >> $RES || echo "FAIL listening service not running" >> $RES
adb shell dumpsys notification --noredact | grep -q "Sleeping since" && echo "PASS night notification shows" >> $RES || echo "FAIL no night notification" >> $RES
home
adb shell input keyevent KEYCODE_SLEEP; sleep 20; adb shell input keyevent KEYCODE_WAKEUP; sleep 2; adb shell wm dismiss-keyguard; sleep 2
adb shell dumpsys activity services $PKG | grep -q "SleepService" && echo "PASS still listening after screen off" >> $RES || echo "FAIL listening stopped with screen off" >> $RES
start_app
shot 08_sleeping_again
check "sleeping screen after reopening" "I'm awake"
tap "I'm awake"; shot 09_wake_question
tap "End sleep"; sleep 6
shot 10_night_saved
check "night saved and opened" "Night of"
up; shot 11_night_saved_more; down
adb shell input keyevent KEYCODE_BACK; sleep 2
shot 12_tonight_after
check "last night card" "LAST NIGHT"
tap "History"; shot 13_history_one
tap "Trends"; shot 14_trends_one
tap "Settings"; shot 15_settings
up; shot 16_settings_more; up; shot 17_settings_end
check "update section" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"
down
adb logcat -d -s AndroidRuntime:E > shots/crash_release.txt
adb logcat -d | grep -E "SyedSleep" > shots/applog_release.txt || true
adb uninstall $PKG >/dev/null

# =============== Part 2: test build with 3 weeks of nights and a test sound full of snores
adb logcat -c
adb install -r syed-sleep-test.apk || exit 1
adb shell pm grant $PKG android.permission.RECORD_AUDIO
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1
python3 - <<'PY'
import json, time, random
random.seed(7)
now = int(time.time()*1000)
day = 86400000
nights = []
today0 = now - now % day  # emulator runs on UTC
for back in range(1, 22):
    if back in (6, 13): continue  # two nights with no record
    bed = today0 - back*day + int((22.75 + random.uniform(-0.8, 1.6))*3600000)
    dur = int(random.uniform(5.6, 8.6)*3600000)
    listened = back % 4 != 0
    buckets = []
    snores = 0
    if listened:
        for b in range(dur // 600000 + 1):
            v = max(0, int(random.gauss(3, 4))) if 6 < b < 34 else 0
            buckets.append(v); snores += v
    nights.append(dict(id=bed, start=bed, end=bed+dur, listened=listened, snores=snores,
        snoreMs=snores*5200, buckets=buckets, clips=[], problem="", manual=False, heartbeat=bed+dur))
json.dump(dict(version=1, nights=nights), open('seed.json', 'w'))
open('prefs.xml', 'w').write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n    <boolean name=\"setupDone\" value=\"true\" />\n</map>\n")
print(len(nights), "seed nights")
PY
put seed.json files/data/sleep.json
put prefs.xml shared_prefs/settings.xml
launch
shot 20_tonight_data
check "seeded nights load" "LAST NIGHT"
up; shot 21_tonight_week; down
tap "History"; shot 22_history
up; shot 23_history_more; down
tap "Trends"; shot 24_trends_7
up; shot 25_trends_7_more; up; shot 26_trends_7_end; down
tap "30 days"; shot 27_trends_30
up; shot 28_trends_30_more; up; shot 29_trends_30_end; down
tap "Tonight"; sleep 1

# The test sound: 3 minutes with 20 snores, talking and a door, played at 8x speed.
adb shell am broadcast -n $PKG/.TestFeed >/dev/null
sleep 8; shot 30_sleeping_snores
# The test sound plays at about 8x speed; slow emulators need longer, so wait for the end.
for i in $(seq 1 75); do adb logcat -d -s SyedSleep:I | grep -q "night done snores" && break; sleep 2; done
sleep 2; shot 31_sleeping_done
dump; SN=$(python3 -c "
import re; x=open('ui.xml',encoding='utf-8').read(); m=re.search(r'Snores so far (\d+)',x); print(m[1] if m else -1)")
echo "snores heard live: $SN" >> $RES
if [ "$SN" -ge 18 ] && [ "$SN" -le 22 ]; then echo "PASS test sound snores counted ($SN of 20)" >> $RES; else echo "FAIL test sound snores counted ($SN of 20)" >> $RES; fi
tap "I'm awake"; tap "End sleep"; sleep 6
shot 32_night_snores
check "recordings listed" "RECORDINGS"
up; shot 33_night_recordings
tap "Play " ; sleep 2; shot 34_playing
check "recording plays" "Pause "
tap "Pause "; sleep 1
adb shell "run-as $PKG ls -l files/clips" > shots/clips.txt
CL=$(grep -c "\.m4a" shots/clips.txt)
if [ "$CL" -ge 1 ]; then echo "PASS snore clips saved as m4a ($CL)" >> $RES; else echo "FAIL no m4a clips saved" >> $RES; fi
down
tap "Change times"; shot 35_change_times
tap "Went to bed time"; shot 36_time_picker
tap "Cancel" last; tap "Cancel"
adb shell input keyevent KEYCODE_BACK; sleep 2
tap "History"
tap "Add a past night"; shot 37_add_night
tap "Save"; sleep 2; shot 38_history_added
check "added night shows" "21 NIGHTS SAVED"

# An update must keep every night and recording.
BEFORE=$(adb shell "run-as $PKG cat files/data/sleep.json" | md5sum)
adb install -r syed-sleep-test.apk >/dev/null
AFTER=$(adb shell "run-as $PKG cat files/data/sleep.json" | md5sum)
CL2=$(adb shell "run-as $PKG ls files/clips" | grep -c "\.m4a")
if [ "$BEFORE" == "$AFTER" ] && [ "$CL2" == "$CL" ]; then echo "PASS data kept through update" >> $RES; else echo "FAIL data changed by update" >> $RES; fi

# ---- Dark mode
adb shell cmd uimode night yes
launch; shot 40_dark_tonight
tap "History"; shot 41_dark_history
tap "Trends"; shot 42_dark_trends
tap "Settings"; shot 43_dark_settings
tap "Tonight"; tap "→"; sleep 2; shot 44_dark_night
adb shell cmd uimode night no
adb shell input keyevent KEYCODE_BACK; sleep 1

# ---- Small phone, big text
adb shell wm size 720x1440
adb shell wm density 300
adb shell settings put system font_scale 1.3
launch; shot 45_small_tonight
tap "Trends"; shot 46_small_trends
tap "Tonight"; tap "Start sleep"; sleep 4; shot 47_small_sleeping
tap "I'm awake"; tap "Delete this night"; sleep 4
adb shell wm size reset; adb shell wm density reset; adb shell settings put system font_scale 1.0

adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d | grep -E "SyedSleep" > shots/applog.txt || true
cat $RES
cat shots/missing.txt 2>/dev/null
if grep -q "FATAL EXCEPTION" shots/crash.txt shots/crash_release.txt; then echo "App crashed"; cat shots/crash.txt shots/crash_release.txt; exit 1; fi
if grep -q "^FAIL" $RES; then echo "Some checks failed"; exit 1; fi
exit 0
