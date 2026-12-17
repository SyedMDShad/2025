#!/bin/bash
# Short check of SYED Fatwa on the emulator: opens each screen once, runs one live search, opens one answer,
# saves it, updates the app over itself to check the data stays, and looks for crashes.
mkdir -p shots
PKG=bd.shad.fatwa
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
    ours='SYED Fatwa' in who[1]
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
has() { dump; grep -qi "$1" ui.xml; }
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

adb install -r syed-fatwa.apk || exit 1
for i in $(seq 1 8); do nag; sleep 4; done
adb logcat -c
launch
shot 01_search_home
check "search screen opens" "Bangla fatwa search"
check "sources listed" "Muslim Bangla Masail"
up; shot 02_search_home_end; down

# Live search through a suggestion chip (adb cannot type Bangla).
tap "নামাযে ভুল"
for i in $(seq 1 45); do has "answers for" && break; has "No answers found" && break; sleep 2; done
sleep 2; shot 10_results
adb logcat -d -s SyedFatwa:* > shots/applog_search.txt
grep "search " shots/applog_search.txt >> shots/engines.txt
if has "answers for"; then echo "PASS live search found answers" >> $RES; else echo "FAIL live search found nothing (see engines.txt)" >> $RES; fi
up; shot 11_results_more; down

# Open the first answer.
if has "answers for"; then
  tap "Hanafi"
  for i in $(seq 1 30); do has "Open original page" && break; has "Could not open this answer" && break; sleep 2; done
  sleep 1; shot 20_answer
  check "answer opens with text" "প্রশ্ন\|উত্তর\|Open original page"
  check "answer shows its source" "muslimbangla.com\|alkawsar.com"
  tap "Bigger text"; sleep 1; shot 21_answer_big
  tap "Smaller text"
  tap "Save"; sleep 1
  for i in $(seq 1 14); do has "trusted local mufti" && break; up; done
  shot 22_answer_end
  check "original page link on answer" "Open original page"
  check "mufti note on answer" "trusted local mufti"
  for i in $(seq 1 4); do down; done
  back
fi

ensure_app "Browse"; tap "Browse"; sleep 2
for i in $(seq 1 25); do adb logcat -d -s SyedFatwa:* | grep -q "latest page 1" && break; sleep 2; done
sleep 2; shot 30_browse
check "browse topics" "Interest &amp; Banking"
up; up; shot 31_browse_latest
adb logcat -d -s SyedFatwa:* | grep "latest page" >> shots/engines.txt
adb logcat -d -s SyedFatwa:* | grep -q "latest page 1: [1-9]" && echo "PASS newest masail loaded" >> $RES || echo "NOTE newest masail list did not load on CI" >> $RES
down; down
tap "Zakat"; sleep 1
for i in $(seq 1 40); do has "answers for" && break; has "No answers found" && break; sleep 2; done
shot 32_topic_zakat
check "topic search runs" "answers for\|No answers found"

ensure_app "Saved"; tap "Saved"; sleep 1; shot 40_saved
check "saved list" "read without internet"
ensure_app "History"; tap "History"; sleep 1; shot 41_history
check "history page" "Recent searches"

ensure_app "Settings"; tap "Settings"; sleep 1; shot 50_settings
check "fatwa websites in settings" "IslamQA Bangla"
for i in 1 2 3 4 5 6; do up; has "Developed by Syed MD Shad" && break; done
shot 51_settings_end
check "update section" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"
down; down
tap "Dark"; sleep 1
tap "Search"; sleep 1.5; shot 60_search_dark
tap "Browse"; sleep 1.5; shot 61_browse_dark
tap "Settings"; sleep 1; tap "Phone"

SAVED_BEFORE=$(grep -c "PASS answer opens" $RES)
# Update over the old one keeps the data.
adb install -r syed-fatwa.apk >/dev/null
launch
tap "History"; sleep 1.5
grep "index" shots/applog.txt > shots/index.txt 2>/dev/null; adb logcat -d -s SyedFatwa:* | grep "index" | tail -3 >> $RES
check "history kept after update" "Recent searches"
if [ "$SAVED_BEFORE" -gt 0 ]; then
  tap "Saved"; sleep 1.5
  check "saved answer kept after update" "1 answers"
  # Open the saved answer with no internet: it must show the copy on the phone.
  adb shell svc wifi disable; adb shell svc data disable; sleep 2
  tap "Hanafi"
  for i in $(seq 1 25); do has "copy kept on this phone" && break; sleep 2; done
  shot 70_offline_answer
  check "saved answer opens offline" "copy kept on this phone"
  adb shell svc wifi enable; adb shell svc data enable
  back
fi
shot 80_after_update

adb logcat -d -s SyedFatwa:* > shots/applog.txt
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d -b main,system,crash | grep -iE "anr in|bd\.shad\.fatwa|render process|chromium.*(crash|gone)|has died" | tail -80 > shots/system.txt
grep -q "ours:" shots/dialogs.txt 2>/dev/null && echo "FAIL SYED Fatwa stopped responding (see dialogs.txt)" >> $RES
cat $RES
cat shots/engines.txt 2>/dev/null
CR=$(grep -c "FATAL EXCEPTION" shots/crash.txt)
echo "crashes: $CR"
if [ "$CR" -gt 0 ]; then cat shots/crash.txt; exit 1; fi
if grep -q FAIL $RES; then exit 1; fi
exit 0
