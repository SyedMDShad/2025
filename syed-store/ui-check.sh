#!/bin/bash
# Short check of SYED Store on the emulator: loads the app list from GitHub, opens each screen once,
# installs one real SYED app through the phone installer, updates the store over itself to check the data stays, and looks for crashes.
mkdir -p shots
PKG=bd.shad.store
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
    ours='SYED Store' in who[1]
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
has() { dump; grep -q "$1" ui.xml; }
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
hidekb() { adb shell dumpsys input_method | grep -q "mInputShown=true" && back; }
type_in() { tap "$1" last; adb shell input text "$2"; sleep 1; hidekb; }

adb install -r syed-store.apk || exit 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow
for i in $(seq 1 8); do nag; sleep 4; done
adb logcat -c
launch
for i in $(seq 1 30); do adb logcat -d -s SyedStore:I | grep -q "releases ok" && break; sleep 2; done
sleep 3
ensure_app "Apps"
shot 01_apps
check "apps screen opens" "All apps"
check "app list loaded from GitHub" "text=\"SYED [A-Z][a-z]"
check "update count card" "ON PHONE"
adb logcat -d -s SyedStore:* > shots/applog_start.txt
up; shot 02_apps_more
# The older-apps section is empty since NetPulse and Hotspot left the store, so it is no longer checked.
for i in 1 2 3 4 5 6 7; do up; done
shot 03_apps_end
check "row shows update date and time" "Updated .*[AP]M"
# The list is long now: scroll all the way back to the search box.
for i in 1 2 3 4 5 6 7 8 9 10; do has "Search apps" && break; down; done

# Search
type_in "Search apps" "gold"
shot 04_search
check "search finds Gold" "SYED Gold"
tap "Search apps" last; adb shell input keyevent KEYCODE_MOVE_END; for i in 1 2 3 4; do adb shell input keyevent KEYCODE_DEL; done; hidekb

# Detail page
tap "SYED Gold"; sleep 3; shot 10_detail
check "detail page" "Newest version"
check "whats new section" "NEW IN"
up; shot 11_detail_more; down

# Install one real app through the phone installer (main feature)
tap "Install"; sleep 2
for i in $(seq 1 40); do
  nag
  dump
  if grep -qE 'package="com\.(google\.)?android\.packageinstaller"' ui.xml; then
    shot 12_install_box
    read X Y <<< "$(find_xy Install last)"
    [ -n "$X" ] && adb shell input tap $X $Y
    echo "NOTE install box shown and confirmed" >> $RES
    break
  fi
  adb shell pm list packages | grep -q "bd.shad.gold" && break
  sleep 2
done
for i in $(seq 1 30); do adb shell pm list packages | grep -q "package:bd.shad.gold$" && break; sleep 2; done
if adb shell pm list packages | grep -q "package:bd.shad.gold$"; then echo "PASS installed SYED Gold through the store" >> $RES; else echo "FAIL SYED Gold was not installed" >> $RES; fi
ensure_app "after install"
sleep 3; shot 13_after_install
check "detail shows Open after install" "Uninstall"
back

ensure_app "Updates"; tap "Updates"; sleep 2; shot 20_updates
check "updates screen" "Updates"
check "latest builds list" "NEWEST FIRST"

ensure_app "Settings"; tap "Settings"; sleep 1.5; shot 30_settings
check "settings screen" "Check for updates by itself"
check "auto update setting" "Update apps automatically"
if adb shell dumpsys package bd.shad.gold | grep -q "installerPackageName=bd.shad.store"; then echo "PASS store is Gold's installer, so Gold can update with no box" >> $RES; else echo "FAIL store is not Gold's installer" >> $RES; fi
tap "Install history"; sleep 1.5; shot 31_history
check "history records the install" "SYED Gold"
back
for i in 1 2 3 4 5 6; do up; has "Developed by Syed MD Shad" && break; done
shot 32_settings_end
check "self update section" "SYED Store 1.0"
check "developer credit" "Developed by Syed MD Shad"
down; down
tap "Dark"; sleep 1
tap "Apps"; sleep 2; shot 40_apps_dark
tap "SYED Gold"; sleep 2; shot 41_detail_dark; back
tap "Settings"; sleep 1; tap "Phone"

# Update the store over itself: settings and history stay.
adb install -r syed-store.apk >/dev/null
launch
tap "Settings"; sleep 1.5
tap "Install history"; sleep 1.5
check "data kept after update" "SYED Gold"
shot 50_after_update

adb shell dumpsys jobscheduler | grep -c "$PKG" > shots/jobs.txt
[ "$(cat shots/jobs.txt)" -gt 0 ] && echo "PASS background update check is scheduled" >> $RES || echo "FAIL background check not scheduled" >> $RES
adb logcat -d -s SyedStore:* > shots/applog.txt
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d -b main,system,crash | grep -iE "anr in|bd\.shad\.store|has died" | tail -80 > shots/system.txt
grep -q "ours:" shots/dialogs.txt 2>/dev/null && echo "FAIL SYED Store stopped responding (see dialogs.txt)" >> $RES
cat $RES
CR=$(grep -c "FATAL EXCEPTION" shots/crash.txt)
echo "crashes: $CR"
if [ "$CR" -gt 0 ]; then cat shots/crash.txt; exit 1; fi
if grep -q FAIL $RES; then exit 1; fi
exit 0
