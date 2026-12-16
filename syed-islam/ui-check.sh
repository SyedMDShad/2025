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
launch
shot 01_today
check "today screen" "Assalamu alaikum"
check "prayer times" "Maghrib"
up; shot 02_today_more

tap "Quran" last; shot 03_quran
check "surah list" "Al-Faatiha"
tap "Al-Faatiha"; sleep 3; shot 04_fatiha
check "fatiha reader" "Al-Faatiha"
back
tap "Hadith" last; shot 05_hadith
up; up; up
tap "Forty Hadith of an-Nawawi"; sleep 4; shot 06_nawawi
check "nawawi opens" "Forty Hadith"
back
tap "Learn" last; shot 07_learn
tap "Duas"; sleep 2; shot 08_duas; back
tap "99 Names of Allah"; sleep 2; shot 09_names
check "99 names" "Ar-Rahman"
back
tap "Salah"; sleep 2; shot 10_salah; back
tap "Sirah"; sleep 2; shot 11_sirah; back
tap "Arabic words"; sleep 2; shot 12_words; back
tap "Tools" last; shot 13_tools
tap "Zakat calculator"; sleep 2; shot 14_zakat; back
tap "Ramadan"; sleep 2; shot 15_ramadan
check "ramadan table" "Iftar"
back
tap "Settings"; sleep 2; shot 16_settings
up; up; up; shot 17_settings_more
up; up; up; up; shot 17_settings_end
check "update section" "Check for update"
check "developer credit" "Developed by Syed MD Shad"
back

adb shell cmd uimode night yes
launch; shot 18_dark_today
tap "Quran" last; shot 19_dark_quran
adb shell cmd uimode night no

adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d | grep -E "SyedIslam" > shots/applog.txt || true
cat $RES
cat shots/missing.txt 2>/dev/null
if grep -q "FATAL EXCEPTION" shots/crash.txt; then echo "App crashed"; cat shots/crash.txt; exit 1; fi
if grep -q "^FAIL" $RES; then echo "Some checks failed"; exit 1; fi
exit 0
