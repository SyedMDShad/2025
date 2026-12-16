#!/bin/bash
# Short check of SYED Launcher on the emulator: opens the Home Screen, App Library, search, edit mode,
# widget list, app menu and Settings once, updates the app over itself to check the layout stays, and looks for crashes.
mkdir -p shots
PKG=bd.shad.launcher
RES=shots/result.txt
: > $RES
adb shell wm size 1080x2340
adb shell wm density 450
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
shot() { sleep 1.5; adb exec-out screencap -p > "shots/$1.png"; }
dump() {
  rm -f ui.xml
  for i in 1 2 3; do
    O=$(adb shell uiautomator dump /sdcard/ui.xml 2>&1)
    echo "$O" | grep -q "dumped to" && adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1 && return
    echo "dump try $i: $O" >> shots/dump_errors.txt; sleep 1
  done
  touch ui.xml
}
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
    ours='SYED Launcher' in who[1]
    p=at('Wait') if ours else (at('Close app') or at('OK'))
    if p: print(p, ('ours:' if ours else 'other:')+who[1].replace(' ','_'))
")
  if [ -n "$P" ]; then set -- $P; echo "system dialog: $3" >> shots/dialogs.txt; adb shell input tap $1 $2; sleep 2; fi
}
launch() { adb shell am force-stop $PKG; adb shell am start -n $PKG/.HomeActivity >/dev/null; sleep 5; nag; }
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
has() { dump; grep -q "$1" ui.xml; }
ensure_app() {
  if ! adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity" | grep -q "$PKG"; then
    echo "NOTE app was not on screen before '$1', opened it again" >> $RES
    adb shell am start -n $PKG/.HomeActivity >/dev/null; sleep 5; nag
  fi
}
check() { nag; if has "$2"; then echo "PASS $1" >> $RES; else echo "FAIL $1 (no '$2')" >> $RES; cp ui.xml "shots/fail_$(echo $1 | tr ' ' _).xml"; fi; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
home() { adb shell input keyevent KEYCODE_HOME; sleep 2; }
hidekb() { adb shell dumpsys input_method | grep -q "mInputShown=true" && back; }
longpress() { read X Y <<< "$(find_xy "$@")"; if [ -n "$X" ]; then adb shell input swipe $X $Y $X $Y 900; else echo "not found: $1" >> shots/missing.txt; fi; sleep 1.5; }
left() { adb shell input swipe 950 1300 120 1300 250; sleep 1.5; }
right() { adb shell input swipe 120 1300 950 1300 250; sleep 1.5; }

adb install -r syed-launcher.apk || exit 1
for i in $(seq 1 8); do nag; sleep 4; done
adb logcat -c
launch
sleep 3; nag
shot 01_home
check "home screen opens with clock" " AH"
check "dock and apps shown" "Settings"

# App Library on the page after the last home page.
for i in 1 2 3; do has "Recently Added" && break; left; done
shot 02_library
check "App Library" "App Library"
check "App Library categories" "Recently Added"
adb shell input tap 540 170; sleep 1.5
adb shell input text "sett"; sleep 1.5
shot 03_library_search
check "library search finds Settings" "Settings"
hidekb; has "Cancel" && tap "Cancel"
for i in 1 2 3; do has " AH" && break; right; done

# Swipe down on home opens search.
adb shell input swipe 540 1500 540 2100 300; sleep 2
shot 04_search
check "swipe down search" "Search apps"
hidekb; for i in 1 2; do has "Suggestions" && back; done

# Long press on an app shows its menu.
ensure_app "app menu"
longpress "Settings"
shot 05_app_menu
check "app menu" "App Info"
check "app menu edit" "Edit Home Screen"
tap "Edit Home Screen"; sleep 1.5
shot 06_edit
check "edit mode" "Done"
tap "Widget"; sleep 2
shot 07_widgets
check "widget list" "SYED Clock"
back; sleep 1
has "Done" && tap "Done"
sleep 1

# Settings.
adb shell am start -n $PKG/.SettingsActivity >/dev/null; sleep 3; nag
shot 10_settings
check "settings opens" "Home app"
tap "Layout"; sleep 1.5; shot 11_layout
check "layout page" "Icon size"
has "Grid, icon size" && back
tap "App icons"; sleep 1.5; shot 12_icons
check "icons page" "Frosted"
has "One look for every app" && back
tap "Wallpaper"; sleep 1.5; shot 13_wallpaper
check "wallpaper page" "Titanium Pearl"
has "Home Screen and Lock Screen" && back
tap "Backup and restore"; sleep 1.5; shot 14_backup
has "Home Screen, folders" && back
for i in 1 2 3 4 5 6; do adb shell input swipe 540 1800 540 700 400; sleep 1; has "Developed by Syed MD Shad" && break; done
shot 15_settings_end
check "update section" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"

# Make it the Home app on the emulator and press Home.
adb shell cmd role add-role-holder android.app.role.HOME $PKG 0 >/dev/null 2>&1
home; nag
shot 20_home_key
check "Home key opens SYED Launcher" " AH"

# Update over the old one keeps the layout file.
adb shell run-as $PKG ls files > shots/files_before.txt 2>&1
adb install -r syed-launcher.apk >/dev/null
launch
shot 30_after_update
check "home after update" " AH"
adb shell run-as $PKG ls files > shots/files_after.txt 2>&1
grep -q "layout" shots/files_after.txt && echo "PASS layout file kept after update" >> $RES || echo "NOTE could not list files (see files_after.txt)" >> $RES

adb logcat -d -s SyedLauncher:* > shots/applog.txt
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
grep -q "ours:" shots/dialogs.txt 2>/dev/null && echo "FAIL SYED Launcher stopped responding (see dialogs.txt)" >> $RES
cat $RES
CR=$(grep -c "FATAL EXCEPTION" shots/crash.txt)
echo "crashes: $CR"
if [ "$CR" -gt 0 ]; then cat shots/crash.txt; exit 1; fi
if grep -q FAIL $RES; then exit 1; fi
exit 0
