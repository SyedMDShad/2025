#!/bin/bash
# Short check of SYED Voice on the emulator: opens each screen once, tries the key check, updates over itself to check data stays, looks for crashes.
mkdir -p shots
PKG=bd.shad.voice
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
    ours='SYED Voice' in who[1]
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

adb install -r syed-voice.apk || exit 1
for i in $(seq 1 6); do nag; sleep 4; done
adb logcat -c
launch
sleep 2
shot 01_speak
check "speak screen" "Make voice"
check "key prompt" "Add your ElevenLabs key"
type_in "Type or paste" "Hello%sfrom%sSYED%sVoice"
tap "Make voice"; sleep 1
shot 02_no_key
check "asks for key" "in Settings first"
tap "Laptop (free)"; sleep 1
shot 03_laptop
check "laptop prompt" "Connect your laptop"

ensure_app "History"; tap "History"; sleep 1.5; shot 10_history
check "history empty" "No clips yet"

ensure_app "Settings"; tap "Settings"; sleep 2; shot 20_settings
check "key box" "Save key"
type_in "API key" "test-key-not-real"
tap "Save key"; sleep 6
shot 21_bad_key
if has "did not accept"; then echo "PASS wrong key is refused" >> $RES; else echo "NOTE key check message not seen (network?)" >> $RES; fi
up; tap "Find my laptop"; sleep 12; shot 22_find
check "laptop search runs" "No laptop voice found"
up; shot 23_settings_more
for i in 1 2 3 4 5 6; do up; has "Developed by Syed MD Shad" && break; done
shot 24_settings_end
check "update section" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"
tap "Dark"; sleep 1
tap "Speak"; sleep 1.5; shot 30_speak_dark
tap "Settings"; sleep 1
for i in 1 2 3 4 5 6; do up; has "Light" && break; done
tap "Light"; sleep 1; shot 31_light

# Update over the old one keeps the settings and the typed text.
adb install -r syed-voice.apk >/dev/null
launch
check "engine kept after update" "Free voice on your laptop"
check "text kept after update" "Hello from SYED Voice"
shot 50_after_update

adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d -b main,system,crash | grep -iE "anr in|bd\.shad\.voice|has died" | tail -80 > shots/system.txt
grep -q "ours:" shots/dialogs.txt 2>/dev/null && echo "FAIL SYED Voice stopped responding (see dialogs.txt)" >> $RES
cat $RES
CR=$(grep -c "FATAL EXCEPTION" shots/crash.txt)
echo "crashes: $CR"
if [ "$CR" -gt 0 ]; then cat shots/crash.txt; exit 1; fi
if grep -q FAIL $RES; then exit 1; fi
exit 0
