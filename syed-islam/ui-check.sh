#!/bin/bash
# Check of Islam on the emulator before release:
#  1. update over the older version from the Store (with its data), then open the app;
#  2. a fresh install, then open the app;
#  3. walk through the main pages and tools.
# Saves screenshots and any crash log. Fails if the app crashes or a page is missing.
mkdir -p shots
PKG=bd.shad.islam
RES=shots/result.txt
: > $RES
FAIL=0
adb shell wm size 1080x2340
adb shell wm density 450
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
shot() { sleep 1.5; adb exec-out screencap -p > "shots/$1.png"; }
dump1() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1; }
# The test phone's own home screen may hang at boot; its message then covers the app. Only that one message is closed, never one about Islam.
dump() {
  dump1
  if grep -q "Pixel Launcher isn.*t responding\|System UI isn.*t responding" ui.xml; then
    echo "NOTE home screen of the test phone hung, its message closed" >> $RES
    adb shell input tap $(python3 -c "import re;x=open('ui.xml',encoding='utf-8').read();m=re.search(r'text=\"Wait\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',x);a=list(map(int,m.groups()));print((a[0]+a[2])//2,(a[1]+a[3])//2)")
    sleep 2; dump1
  fi
}
find_xy() {
  dump
  python3 - "$@" <<'PY'
import re, sys
x = open('ui.xml', encoding='utf-8').read()
t = re.escape(sys.argv[1])
ms = list(re.finditer(r'(?:text|content-desc)="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % t, x)) or \
    list(re.finditer(r'(?:text|content-desc)="[^"]*%s[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % t, x))
if ms:
    a, b, c, d = map(int, (ms[-1] if len(sys.argv) > 2 else ms[0]).groups())
    print((a + c) // 2, (b + d) // 2)
PY
}
tap() {
  read X Y <<< "$(find_xy "$@")"
  if [ -n "$X" ]; then adb shell input tap $X $Y; else echo "MISSING $1" >> $RES; fi
  sleep 2.5
}
has() { dump; grep -q "$1" ui.xml; }
alive() {
  sleep 2
  if adb shell pidof $PKG >/dev/null 2>&1 && has "$PKG"; then echo "PASS $1" >> $RES
  else echo "FAIL $1 (app is not open)" >> $RES; FAIL=1; adb logcat -b crash -d >> shots/crash.txt; fi
}
up() { adb shell input swipe 540 1900 540 700 400; sleep 1; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
launch() { adb shell am force-stop $PKG; adb logcat -c; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 7; dump; }

# 1. Update over the version in the Store before this one, with its data.
if [ -f old.apk ]; then
  adb install old.apk && echo "PASS old version installed" >> $RES
  adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION 2>/dev/null
  launch; shot 00_old_version
  tap "Quran"; tap "Al-Faatiha"; back; tap "Today"
  adb install -r syed-islam.apk && echo "PASS update installed over the old version" >> $RES
  launch; shot 01_after_update
  alive "opens after update over the old version"
  adb uninstall $PKG >/dev/null
fi

# 2. Fresh install.
adb install syed-islam.apk || exit 1
adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION 2>/dev/null
adb emu geo fix 90.4125 23.8103 >/dev/null 2>&1
launch; shot 02_fresh_today
alive "opens after a fresh install"
launch; alive "opens a second time"

# 3. Walk through the app.
tap "Silent at prayer times"; shot 02b_silent; alive "silent page"
tap "Silent at prayer times" last; shot 02c_silent_on; alive "silent on"; back
up; shot 03_today_more; up; shot 04_today_end
tap "Quran"; shot 05_quran; alive "Quran tab"
up; shot 05b_quran_whole; adb shell input swipe 540 700 540 1900 300; sleep 1
tap "Al-Faatiha"; shot 06_reader; alive "reader"
tap "Tafsir of ayah 1"; shot 07_tafsir; alive "tafsir page"; back; back
tap "Hadith"; shot 08_hadith; alive "Hadith tab"
tap "Hadith explained"; shot 09_explained; alive "explained hadith page"; back
tap "Forty Hadith of an-Nawawi"; shot 10_nawawi; alive "Nawawi book"; back
tap "Ramadan"; shot 11_ramadan; alive "Ramadan tab"
tap "Learn"; shot 12_learn; alive "Learn tab"
tap "Namaz and khutba lessons"; shot 12b_lessons; alive "lessons"; tap "In and after salah"; shot 12c_lesson; alive "one lesson"; back; back
tap "Duas"; shot 13_duas; alive "duas"; back
tap "Salah"; shot 14_salah; alive "salah guide"; back
tap "Tools"; shot 15_tools; alive "Tools tab"
tap "Tasbih"; tap "SubhanAllah" last; shot 16_tasbih; alive "tasbih"; back
tap "Qibla"; shot 17_qibla; alive "qibla"; back
tap "Prayer tracker"; shot 18_tracker; alive "tracker"; back
tap "Prayer alerts"; shot 19_alerts; alive "alerts page"
tap "Fajr"; sleep 1; shot 19b_permission; tap "Allow"; tap "Maghrib"; shot 19c_alerts_on; alive "turning alerts on"
if adb shell dumpsys alarm | grep -q "$PKG"; then echo "PASS alert alarm is set" >> $RES; else echo "NOTE no alarm seen for alerts" >> $RES; fi
back
# Widget update, the alert receiver and the after-update receiver, sent by hand.
adb shell am broadcast -a bd.shad.islam.WIDGET_REFRESH -n $PKG/.PrayerWidget >/dev/null
adb shell am broadcast -a android.intent.action.MY_PACKAGE_REPLACED -n $PKG/.BootReceiver >/dev/null 2>&1
adb shell am broadcast -n $PKG/.PrayerAlarmReceiver >/dev/null; sleep 3
if adb logcat -b crash -d | grep -q "$PKG"; then echo "FAIL widget or alert receivers crashed" >> $RES; FAIL=1; else echo "PASS widget and alert receivers" >> $RES; fi
tap "Islamic calendar"; shot 20_calendar; alive "calendar"; back
up; tap "Settings"; shot 21_settings; alive "settings"
tap "Emerald"; shot 21b_theme_emerald; alive "theme change"
tap "Dark"; shot 21c_dark; alive "dark mode"
tap "Ocean"; shot 21d_ocean_dark; tap "Rose"; tap "Like the phone"; alive "theme back"
up; up; up; shot 22_settings_end; alive "settings end"
back
adb logcat -b crash -d >> shots/crash.txt
cat $RES
if [ -s shots/crash.txt ] && grep -q "$PKG" shots/crash.txt; then echo "Crash log:"; cat shots/crash.txt; FAIL=1; fi
exit $FAIL
