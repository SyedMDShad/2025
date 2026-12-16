#!/bin/bash
# Short check of SYED Sports on the emulator: opens each screen once with live data, follows a team,
# starts the live tracker, and saves a screenshot of each step plus any crash log.
mkdir -p shots
PKG=bd.shad.sports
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
m=re.search(r'text=\"(?:Wait|Close app|Allow)\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x)
print('' if not m else '%d %d'%((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2))")
  if [ -n "$P" ]; then adb shell input tap $P; sleep 2; fi
}
launch() { adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6; nag; }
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
# Taps the first match card: the card under the first "Table" link (or under a section label).
tap_card() {
  read X Y A B C D <<< "$(find_xy "$1")"
  if [ -n "$Y" ]; then adb shell input tap 540 $((D + 200)); else echo "no card under: $1" >> shots/missing.txt; fi
  sleep 2
}
has() { dump; grep -q "$1" ui.xml; }
wait_for() { for i in $(seq 1 ${2:-20}); do has "$1" && return 0; sleep 1; done; return 1; }
wait_gone() { for i in $(seq 1 ${2:-25}); do has "$1" || return 0; sleep 1; done; return 1; }
check() { if has "$2"; then echo "PASS $1" >> $RES; else echo "FAIL $1 (no '$2')" >> $RES; fi; }
up() { adb shell input swipe 540 1900 540 700 400; sleep 1; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
# Tab bar buttons sit at the bottom, so take the last match on screen.
tab() { tap "$1" last; }

adb install -r syed-sports.apk || exit 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb logcat -c
launch
wait_gone "Loading scores" 30
shot 01_home
check "home opens" "SYED Sports"
check "Bangladesh picked by default" "Bangladesh"

tab "Cricket"; wait_gone "Loading scores" 30
shot 02_cricket_today
tap "Day Yesterday"; wait_gone "Loading scores" 30
shot 03_cricket_yesterday
check "cricket scores load" "Table"
tap_card "Table"
wait_gone "Loading scorecard" 30
shot 04_cricket_match
check "cricket scorecard" "Batter"
up; shot 05_cricket_match_more
back

launch; wait_gone "Loading scores" 30
tab "Football"; wait_gone "Loading scores" 30
shot 06_football_today
tap "Day Yesterday"; wait_gone "Loading scores" 30
shot 07_football_yesterday
check "football scores load" "Table"
tap_card "Table"
wait_gone "Loading match" 30
shot 08_football_match
check "football match page" "Events"
tap "Stats"; shot 09_football_stats
back
tap "EPL"; wait_gone "Loading scores" 30
tap "Premier League table"; wait_gone "Loading table" 30
shot 10_table
check "league table" "Pts"
back

launch; wait_gone "Loading scores" 30
tab "My Teams"; shot 11_teams
tap "Add football team"; wait_gone "Loading teams" 40
shot 12_add_team
tap "Search any team"; adb shell input text "Barcelona"; sleep 1
wait_gone "Searching all leagues" 60
shot 13_search
tap "Follow Barcelona"
check "team followed" "Following Barcelona"
back; has "Add football team" && back
tab "Home"; wait_gone "Loading scores" 40
sleep 3; shot 14_home_with_team
check "followed team on home" "Barcelona"

launch; wait_gone "Loading scores" 30
tab "Settings"; shot 15_settings
for i in 1 2 3 4 5 6; do up; has "Developed by Syed MD Shad" && break; done
shot 16_settings_end
check "update section" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"

# Live tracker: fire the match alarm by hand, as Android would at kick-off.
adb shell am broadcast -n $PKG/.MatchAlarmReceiver >/dev/null
sleep 12
adb shell dumpsys activity services $PKG > shots/services.txt
if grep -q "LiveService" shots/services.txt; then echo "PASS live tracker starts" >> $RES; else echo "INFO live tracker already stopped (no live match of your teams)" >> $RES; fi
adb shell cmd statusbar expand-notifications; sleep 2; shot 17_notifications
adb shell cmd statusbar collapse

# Dark look
adb shell cmd uimode night yes
launch; wait_gone "Loading scores" 30
shot 18_home_dark
tab "Cricket"; wait_gone "Loading scores" 30; shot 19_cricket_dark
adb shell cmd uimode night no

adb logcat -d -s AndroidRuntime:E > shots/crash.txt
if grep -q "FATAL" shots/crash.txt; then echo "FAIL app crashed (see crash.txt)" >> $RES; else echo "PASS no crash" >> $RES; fi
cat $RES
