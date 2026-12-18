#!/bin/bash
# Short check of SYED Islam on the emulator: opens each tab and page once, reads a surah, opens a hadith book,
# and saves a screenshot of each step. Fails if the app crashes or a check fails.
mkdir -p shots
PKG=bd.shad.islam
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
    print((a + c) // 2, (b + d) // 2)
PY
}
tap() {
  read X Y <<< "$(find_xy "$@")"
  if [ -n "$X" ]; then adb shell input tap $X $Y; else echo "not found: $1" >> shots/missing.txt; fi
  sleep 2
}
has() { dump; grep -q "$1" ui.xml; }
check() { if has "$2"; then echo "PASS $1" >> $RES; else echo "FAIL $1 (no '$2')" >> $RES; fi; }
up() { adb shell input swipe 540 1900 540 700 400; sleep 1; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }

adb install -r syed-islam.apk || exit 1
# Location: allow it and put the emulator in Dhaka, so "follow my phone" has something to follow.
adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION 2>/dev/null
adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION 2>/dev/null
adb emu geo fix 90.4125 23.8103 >/dev/null 2>&1
nothas() { if has "$2"; then echo "FAIL $1 (still shows '$2')" >> $RES; else echo "PASS $1" >> $RES; fi; }
launch
shot 01_today
check "prayer times" "Maghrib"
check "sehri near top" "Sehri ends"
nothas "no greeting" "Assalamu alaikum"
up; shot 02_today_more

tap "Quran" last; shot 03_quran
check "surah list" "Al-Faatiha"
tap "Al-Faatiha"; sleep 3; shot 04_fatiha
check "pronunciation note" "pronunciation is approximate"
back
tap "Hadith" last; shot 05_hadith
check "hadith search bar" "Search all hadith"
tap "Search all hadith"; sleep 2
adb shell input text "intention"; sleep 6; shot 06_hadith_search
check "hadith search works" "hadith"
back; back
tap "Ramadan" last; sleep 2; shot 07_ramadan
check "ramadan tab" "Sehri ends"
up; up; shot 08_ramadan_more
up; up; shot 09_ramadan_calendar
launch
tap "Ask any Islamic question"; sleep 3
adb shell input text "fasting"; adb shell input keyevent KEYCODE_ENTER; sleep 4; shot 10_ask
check "ask page" "FATWA ANSWERS"
sleep 35; shot 11_ask_done
nothas "fatwa search stops" "Searching the fatwa websites"
up; up; shot 11b_ask_more
launch
tap "Learn" last; shot 12_learn
tap "Duas"; sleep 2; shot 13_duas; back
tap "Tools" last; shot 14_tools
tap "Zakat calculator"; sleep 2; shot 15_zakat; back
tap "Settings"; sleep 2; shot 16_settings
check "language switch" "বাংলা"
tap "বাংলা"; sleep 1
up; up; up; up; up; up; shot 17_settings_end
check "update section" "আপডেট দেখুন"
check "developer credit" "Developed by Syed MD Shad"
back
tap "আজ" last; sleep 2; shot 18_today_bangla
check "bangla today" "মাগরিব"
tap "রমজান" last; sleep 2; shot 19_ramadan_bangla
adb shell cmd uimode night yes
launch; shot 20_dark_today_bangla
adb shell cmd uimode night no

adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d | grep -E "SyedIslam" > shots/applog.txt || true
cat $RES
cat shots/missing.txt 2>/dev/null
if grep -q "FATAL EXCEPTION" shots/crash.txt; then echo "App crashed"; cat shots/crash.txt; exit 1; fi
if grep -q "^FAIL" $RES; then echo "Some checks failed"; exit 1; fi
exit 0
