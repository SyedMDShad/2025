#!/bin/bash
# Short check of SYED Cloud on the emulator: makes a lock code, opens each screen once, turns on demo mode,
# makes a folder, uploads a picture through the file picker, opens it, updates the app over itself to check
# the files stay, and looks for crashes.
mkdir -p shots
PKG=bd.shad.cloud
RES=shots/result.txt
CODE=cloud12345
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
    ours='SYED Cloud' in who[1]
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

scroll_to() { for i in 1 2 3 4 5 6 7 8; do has "$1" && return 0; up; done; has "$1"; }

pick_file() {
  # The system file picker: try the file directly, then through the Downloads place.
  sleep 3
  if has "sample.png"; then tap "sample.png"; return; fi
  tap "Show roots"; sleep 1.5; tap "Downloads"; sleep 2
  if has "sample.png"; then tap "sample.png"; else echo "NOTE file picker didn't show sample.png" >> $RES; back; fi
}

python3 -c "
import zlib,struct
w,h=320,200
raw=b''.join(b'\x00'+b''.join(bytes([x*255//w,y*255//h,200]) for x in range(w)) for y in range(h))
def ch(t,d): return struct.pack('>I',len(d))+t+d+struct.pack('>I',zlib.crc32(t+d)&0xffffffff)
open('sample.png','wb').write(b'\x89PNG\r\n\x1a\n'+ch(b'IHDR',struct.pack('>IIBBBBB',w,h,8,2,0,0,0))+ch(b'IDAT',zlib.compress(raw))+ch(b'IEND',b''))
"
adb push sample.png /sdcard/Download/sample.png >/dev/null
adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null 2>&1

adb install -r syed-cloud.apk || exit 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
for i in $(seq 1 8); do nag; sleep 4; done
adb logcat -c
launch
shot 01_setup
check "first screen asks for a lock code" "Make a lock code"
type_in "Lock code" "$CODE"
type_in "Type it again" "$CODE"
tap "Create lock code"; sleep 10; nag
shot 02_after_setup
check "Telegram section opens" "Telegram"
check "Telegram asks for API key" "API ID"
up; shot 03_tg_setup; down

ensure_app "Drive"; tap "Drive" last; sleep 1.5; shot 10_drive_empty
check "Drive section opens" "Join your Gmail accounts"
up; shot 11_drive_setup; down

ensure_app "Transfers"; tap "Transfers" last; sleep 1; shot 20_transfers_empty
check "transfers screen" "No uploads or downloads"

ensure_app "Settings"; tap "Settings" last; sleep 1.5; shot 30_settings
check "settings" "Bring back files from the cloud"
scroll_to "Demo mode"; shot 31_settings_mid
tap "Demo mode"; sleep 1
for i in 1 2 3 4 5 6; do up; has "Developed by Syed MD Shad" && break; done
shot 32_settings_end
check "update section" "SYED Cloud 1.0"
check "developer credit" "Developed by Syed MD Shad"
down; down; down; down
tap "Storage summary"; sleep 1.5; shot 33_stats
check "storage summary" "Telegram has no total limit"
back

ensure_app "Telegram"; tap "Telegram" last; sleep 2; shot 40_demo_tg
check "demo Telegram" "Demo mode: files stay on this phone"
tap "Add"; sleep 1; tap "New folder"; sleep 1
adb shell input text "Photos"; sleep 1; hidekb
tap "Create"; sleep 2
check "new folder made" "Photos"
tap "Add"; sleep 1; tap "Upload files"
pick_file
sleep 12; nag
shot 41_uploaded
check "file uploaded" "sample.png"
tap "sample.png"; sleep 5; shot 42_preview
check "preview opens" "sample.png"
back; sleep 1
tap "Grid view"; sleep 1; shot 43_grid
tap "List view"; sleep 1
tap "Search"; sleep 1; adb shell input text "sample"; sleep 2; hidekb; shot 44_search
check "search finds the file" "sample.png"
back; back; sleep 1

ensure_app "Drive"; tap "Drive" last; sleep 2; shot 50_demo_drive
check "demo Drive pool" "demo.one@gmail.com"
check "two accounts pooled" "free of 30"

ensure_app "Transfers"; tap "Transfers" last; sleep 1; shot 60_transfers
check "upload listed" "Uploaded to Telegram"

ensure_app "Settings"; tap "Settings" last; sleep 1; scroll_to "Dark"; tap "Dark"; sleep 1
tap "Telegram" last; sleep 1.5; shot 70_tg_dark
tap "Drive" last; sleep 1.5; shot 71_drive_dark
tap "Settings" last; sleep 1; shot 72_settings_dark; scroll_to "Phone setting"; tap "Phone setting"; sleep 1

# Update over the old one keeps the data (the app asks for the lock code again).
adb install -r syed-cloud.apk >/dev/null
launch
shot 80_locked
check "locked after restart" "SYED Cloud is locked"
type_in "Lock code" "$CODE"
tap "Unlock"; sleep 6; nag
tap "Telegram" last; sleep 2
shot 81_after_update
check "files kept after update" "sample.png"

adb logcat -d -s SyedCloud:* > shots/applog.txt
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d -b main,system,crash | grep -iE "anr in|bd\.shad\.cloud|has died" | tail -80 > shots/system.txt
grep -q "ours:" shots/dialogs.txt 2>/dev/null && echo "FAIL SYED Cloud stopped responding (see dialogs.txt)" >> $RES
cat $RES
CR=$(grep -c "FATAL EXCEPTION" shots/crash.txt)
echo "crashes: $CR"
if [ "$CR" -gt 0 ]; then cat shots/crash.txt; exit 1; fi
if grep -q FAIL $RES; then exit 1; fi
exit 0
