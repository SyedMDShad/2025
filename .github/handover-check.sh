#!/bin/bash
# Puts marked data into each old app, opens the new app, and looks for that data in it.
# Runs: Dec 25 2026 (Sports and Cam passed), again with Islam 1.1 and Silent 1.2.
FAIL=0
adb root; sleep 4
adb shell settings put global hide_error_dialogs 1 # the test phone's own home screen hangs; crashes still show in the log below
D=/data/data
ok() { if [ "$1" = 0 ]; then echo "PASS $2"; else echo "FAIL $2"; FAIL=1; fi; }
start() { adb shell monkey -p $1 -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep $2; }
own() { adb shell "chown \$(stat -c %u:%g $D/$1) $2; restorecon $2; chmod 660 $2"; }
put() { # package, file name, xml body
  printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>%s</map>\n' "$3" > p.xml
  adb shell mkdir -p $D/$1/shared_prefs; adb push p.xml $D/$1/shared_prefs/$2.xml >/dev/null
  adb shell "chown \$(stat -c %u:%g $D/$1) $D/$1/shared_prefs; chmod 771 $D/$1/shared_prefs"; own $1 $D/$1/shared_prefs/$2.xml; }
for a in sports live cam cctv silent islam; do adb install $a.apk >/dev/null || echo "install $a failed"; done
for p in ACCESS_COARSE_LOCATION CAMERA RECORD_AUDIO POST_NOTIFICATIONS ACCESS_FINE_LOCATION; do for a in live cctv islam cam sports; do adb shell pm grant bd.shad.$a android.permission.$p 2>/dev/null; done; done

put bd.shad.sports sports '<string name="favourites">[{"sport":"football","id":"83","name":"Barcelona","abbr":"BAR","logo":"","league":"esp.1"}]</string><boolean name="a_goals" value="false" /><boolean name="onboarded" value="true" />'
start bd.shad.live 14
adb shell cat $D/bd.shad.live/shared_prefs/sports.xml > o1.xml; grep -q Barcelona o1.xml && grep -q 'name="a_goals" value="false"' o1.xml && grep -q moved_in o1.xml; ok $? "sports teams and alert choices are in Live Sports & TV"
adb shell cat $D/bd.shad.sports/shared_prefs/sports.xml | grep -q Barcelona; ok $? "SYED Sports still has its own copy"

start bd.shad.cam 6; adb shell am force-stop bd.shad.cam
put bd.shad.cam settings '<string name="pin">424242</string><string name="token">testtoken12345678</string><string name="camName">Gate</string><int name="limitGb" value="12" />'
echo '[{"id":"abc","name":"Baby room","host":"192.168.1.9","port":8765,"pin":"111111","alerts":false,"listen":false}]' > c.json
adb shell mkdir -p $D/bd.shad.cam/files/data; adb push c.json $D/bd.shad.cam/files/data/cameras.json >/dev/null; own bd.shad.cam $D/bd.shad.cam/files/data/cameras.json
head -c 3000000 /dev/urandom > v.mp4; E=/data/media/0/Android/data/bd.shad.cam/files/clips
adb shell mkdir -p $E; adb push v.mp4 $E/CCTV_20261220_101500_L.mp4 >/dev/null
adb shell "chown -R \$(stat -c %u $D/bd.shad.cam):ext_data_rw $E; chmod -R 770 $E"
adb shell am start -W -n bd.shad.cctv/bd.shad.cam.MainActivity >/dev/null; sleep 15
adb shell cat $D/bd.shad.cctv/shared_prefs/settings.xml > o2.xml; grep -q 424242 o2.xml && grep -q testtoken12345678 o2.xml && grep -q Gate o2.xml; ok $? "SYED Cam name, PIN and id are in CCTV"
adb shell cat $D/bd.shad.cctv/files/data/cameras.json | grep -q "Baby room"; ok $? "saved cameras are in CCTV"
A=$(md5sum < v.mp4); B=$(adb shell cat /data/media/0/Android/data/bd.shad.cctv/files/clips/CCTV_20261220_101500_L.mp4 | md5sum); [ "$A" = "$B" ]; ok $? "a recording is in CCTV, unchanged"

# Old Silent without "done": Islam must offer the button, get the last version by itself, then bring the times over.
txt() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1; }
tap() { local xy; for k in 1 2 3 4 5 6; do txt; xy=$(python3 - "$1" <<'PY'
import re,sys
x=open('ui.xml',encoding='utf-8').read()
def at(t):
    m=re.search(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%t,x)
    return m and tuple(map(int,m.groups()))
b=(at('Close app') if 'Pixel Launcher isn' in x else None)
if b: print('W',(b[0]+b[2])//2,(b[1]+b[3])//2)
else:
    b=at(sys.argv[1])
    if b: print('T',(b[0]+b[2])//2,(b[1]+b[3])//2)
PY
); set -- "$1" $xy; if [ -n "$3" ]; then adb shell input tap $3 $4; sleep 3; [ "$2" = T ] && return 0; fi; sleep 3; done; echo "NOT FOUND $1"; grep -o 'text="[^"]*"' ui.xml | sort -u | head -40; return 1; }
adb shell am force-stop bd.shad.islam
adb uninstall bd.shad.silent >/dev/null; adb install silent-old.apk >/dev/null
adb shell appops set bd.shad.islam REQUEST_INSTALL_PACKAGES allow
put bd.shad.silent mp '<boolean name="as_on" value="true" /><string name="as_ranges">22:00-23:30</string><int name="as_fx_az_dhuhr" value="780" /><int name="as_fx_jm_dhuhr" value="810" /><int name="as_before" value="5" /><int name="as_after" value="20" />'
start bd.shad.islam 20
adb shell cat $D/bd.shad.islam/shared_prefs/silent.xml | grep -q moved_in; [ $? != 0 ]; ok $? "with the older Silent nothing is half moved"
tap "Silent at prayer times"; tap "Update SYED Silent"; sleep 12; tap "(?:Update|UPDATE|Install|INSTALL)"; sleep 15
adb shell dumpsys package bd.shad.silent | grep -m1 versionName | grep -q 1.2; ok $? "the button put the last SYED Silent on the phone"
adb shell cat $D/bd.shad.islam/shared_prefs/silent.xml > o3.xml; grep -q '1320-1410' o3.xml && grep -q 'f:775:830' o3.xml && grep -q 'name="on" value="true"' o3.xml; ok $? "silent times are in Islam and it is on"
adb shell cat $D/bd.shad.silent/shared_prefs/mp.xml | grep -q 'name="as_on" value="false"'; ok $? "SYED Silent is switched off, so only one app changes the sound"
sed 's/first/f/' o3.xml | cut -c1-1500
adb logcat -d -b crash | head -40
adb logcat -d | grep -i 'handover' | head -20
exit $FAIL
