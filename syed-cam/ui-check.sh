#!/bin/bash
# Short check of SYED Cam on the emulator: opens each screen once, starts the CCTV camera,
# reads its picture over the network, records a clip, adds the camera in the Watch tab,
# updates the app over itself to check the data stays, and looks for crashes.
mkdir -p shots
PKG=bd.shad.cam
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
    ours='SYED Cam' in who[1]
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


note() { echo "NOTE $1" >> $RES; }
pass() { echo "PASS $1" >> $RES; }
fail() { echo "FAIL $1" >> $RES; }
# Tap something that may be lower on the page.
tapdown() { for i in 1 2 3 4 5; do read X Y <<< "$(find_xy "$1")"; if [ -n "$X" ] && [ "$Y" -lt 2150 ]; then adb shell input tap $X $Y; sleep 1.5; return; fi; up; done; echo "not found: $1" >> shots/missing.txt; }
cell_after() { dump; python3 - "$1" <<'PY'
import re, sys
x = open('ui.xml', encoding='utf-8').read()
t = [m for m in re.findall(r'text="([^"]*)"', x) if m]
k = sys.argv[1]
for i, v in enumerate(t):
    if v == k and i + 1 < len(t):
        print(t[i + 1]); break
PY
}

adb install -r syed-cam.apk || exit 1
for p in CAMERA RECORD_AUDIO POST_NOTIFICATIONS ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION; do adb shell pm grant $PKG android.permission.$p; done
for i in $(seq 1 8); do nag; sleep 4; done
adb logcat -c
launch
shot 01_camera_setup
check "camera tab opens" "Start CCTV"
tap "Baby monitor"; sleep 1; shot 02_baby_picked
check "baby mode can be picked" "Start Baby"
tap "Dashcam"; sleep 1; shot 03_dash_picked
check "dashcam mode can be picked" "Start Dashcam"
tap "CCTV camera"; sleep 1

tapdown "Start CCTV"; sleep 3; nag
for i in $(seq 1 20); do adb logcat -d -s SyedCam:I | grep -q "camera bound" && break; sleep 2; done
sleep 6; nag
shot 04_camera_running
adb logcat -d -s SyedCam:* > shots/applog_start.txt
grep -q "camera bound" shots/applog_start.txt && pass "camera opened" || fail "camera did not open"
check "live picture shown" "LIVE\|REC "
for i in 1 2 3 4; do has 'text="PIN"' && break; up; done
shot 04b_camera_pair
PIN=$(cell_after "PIN")
ADDR=$(cell_after "Wi-Fi address")
for i in 1 2 3 4 5; do has "Stop camera" && break; up; done
check "camera running screen" "Stop camera"
PORT=$(grep -o "server port [0-9]*" shots/applog_start.txt | tail -1 | awk '{print $3}')
echo "pin=$PIN addr=$ADDR port=$PORT" > shots/pair.txt
[ -n "$PORT" ] && [ "$PORT" -gt 0 ] && pass "camera server open on $PORT" || fail "camera server not open"
case "$ADDR" in *:*) pass "Wi-Fi address shown ($ADDR)";; *) note "no Wi-Fi address shown ($ADDR)";; esac

# The camera phone answers over the network.
adb forward tcp:18765 tcp:${PORT:-8765}
curl -s -m 5 http://127.0.0.1:18765/hello > shots/hello.json
grep -q "token" shots/hello.json && pass "camera answers /hello" || fail "camera did not answer /hello"
CODE=$(curl -s -o /dev/null -w "%{http_code}" -m 5 http://127.0.0.1:18765/status)
[ "$CODE" = "401" ] && pass "PIN is needed" || fail "status without PIN gave $CODE"
curl -s -m 5 "http://127.0.0.1:18765/status?k=$PIN" > shots/status.json
grep -q '"mode"' shots/status.json && pass "status with PIN" || fail "status with PIN failed"
curl -s -m 8 "http://127.0.0.1:18765/snap.jpg?k=$PIN" > shots/snap_from_network.jpg
SZ=$(stat -c %s shots/snap_from_network.jpg 2>/dev/null || echo 0)
[ "$SZ" -gt 2000 ] && pass "picture over the network ($SZ bytes)" || fail "no picture over the network ($SZ bytes)"
curl -s -m 4 "http://127.0.0.1:18765/video?k=$PIN" -o shots/video_part.mjpg
VS=$(stat -c %s shots/video_part.mjpg 2>/dev/null || echo 0)
[ "$VS" -gt 10000 ] && pass "live video stream ($VS bytes in 4 s)" || fail "live video stream too small ($VS bytes)"
curl -s -m 3 "http://127.0.0.1:18765/audio.wav?k=$PIN" -o shots/audio_part.wav
AS=$(stat -c %s shots/audio_part.wav 2>/dev/null || echo 0)
[ "$AS" -gt 20000 ] && pass "live sound stream ($AS bytes in 3 s)" || note "live sound stream small ($AS bytes)"

# Record. CCTV starts recording by itself when it sees movement; stop that, then record by hand.
saved() { adb logcat -d -s SyedCam:I | grep -c "clip saved"; }
if has "Stop rec"; then
  pass "recording started by itself on motion"
  B=$(saved); tapdown "Stop rec"
  for i in $(seq 1 10); do [ "$(saved)" -gt "$B" ] && break; sleep 1; done
  [ "$(saved)" -gt "$B" ] && pass "motion clip saved" || fail "motion clip not saved"
fi
B=$(saved)
tapdown "Record"; sleep 9; nag
shot 05_recording
check "recording shows" "Stop rec"
tapdown "Stop rec"
for i in $(seq 1 10); do [ "$(saved)" -gt "$B" ] && break; sleep 1; done
adb logcat -d -s SyedCam:I | grep "clip saved" > shots/clips_saved.txt
[ "$(saved)" -gt "$B" ] && pass "clip saved ($(tail -1 shots/clips_saved.txt | awk '{print $NF}') bytes)" || fail "clip not saved"
shot 06_after_record
curl -s -m 5 "http://127.0.0.1:18765/clips?k=$PIN" > shots/clips.json
grep -q '"name"' shots/clips.json && pass "clip listed over the network" || fail "clip not listed over the network"

# Watch tab: add this same phone as a camera.
ensure_app "Watch"; tap "Watch"; sleep 1.5; shot 10_watch_empty
check "watch tab" "Add a camera"
tap "Add a camera"; sleep 10; nag; shot 11_add_camera
if has "CCTV camera ·"; then tap "CCTV camera ·"; pass "camera found on the Wi-Fi by itself"
else
  note "camera not found by search on the emulator, typing the address"
  HOST=${ADDR%%:*}
  type_in "Like 192.168.0.12" "$HOST:${PORT:-8765}"
  tap "Connect"; sleep 4
fi
sleep 1.5; shot 12_pin_dialog
if has "Type the PIN"; then
  type_in "PIN" "$PIN"
  tap "Add camera" last; sleep 10; nag
  shot 13_live_view
  check "live view from the camera" "LIVE"
  check "live view controls" "Hold to talk"
  tap "More"; sleep 1; shot 14_more
  back
  sleep 1; back
else
  fail "PIN box did not open in Watch"
fi
ensure_app "Watch list"; tap "Watch"; sleep 3; shot 15_watch_list
check "camera saved in Watch" "ONLINE"

# Recordings tab.
ensure_app "Recordings"; tap "Recordings"; sleep 2; shot 20_recordings
if has "No recordings yet"; then fail "recording not in list"; else pass "recording in list"; fi
tap "Clip options"; sleep 1; shot 21_clip_options; back
tap "Alerts"; sleep 1; shot 22_alerts

# Settings and one mode settings page.
ensure_app "Settings"; tap "Settings"; sleep 1.5; shot 30_settings
for i in 1 2 3 4 5 6 7 8; do up; has "Developed by Syed MD Shad" && break; done
shot 31_settings_end
check "update section" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"
check "developer email" "Shad.Linux@Gmail.Com"
down; down; down
tapdown "Dashcam"; sleep 1.5; shot 32_dash_settings
check "dashcam settings" "Clip length"
back

# Stop the camera.
ensure_app "Camera"; tap "Camera"; sleep 2
tapdown "Stop camera"; sleep 4
shot 40_stopped
check "camera stops" "Start CCTV"

# Update over the old one keeps the data.
adb install -r syed-cam.apk >/dev/null
launch
tap "Recordings"; sleep 2
if has "No recordings yet"; then fail "recording lost after update"; else pass "recording kept after update"; fi
tap "Watch"; sleep 2
shot 50_after_update
check "saved camera kept after update" "OFFLINE\\|ONLINE"

adb logcat -d -s SyedCam:* > shots/applog.txt
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d -b main,system,crash | grep -iE "anr in|bd\.shad\.cam|has died|MediaCodec|CameraX" | tail -120 > shots/system.txt
grep -q "ours:" shots/dialogs.txt 2>/dev/null && fail "SYED Cam stopped responding (see dialogs.txt)"
cat $RES
CR=$(grep -c "FATAL EXCEPTION" shots/crash.txt)
echo "crashes: $CR"
if [ "$CR" -gt 0 ]; then cat shots/crash.txt; exit 1; fi
if grep -q FAIL $RES; then exit 1; fi
exit 0
