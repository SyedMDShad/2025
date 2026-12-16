#!/bin/bash
# Short check of SYED Live on the emulator: opens each screen once, the main features, and the crash log.
# Checks that need the internet are SOFT (they never fail the build); the rest must pass.
mkdir -p shots
PKG=bd.shad.live
RES=shots/result.txt
: > $RES
# Same screen as an S25 Ultra on its default setting (FHD+, 1080 x 2340).
adb shell wm size 1080x2340
adb shell wm density 450
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
shot() { sleep 1.5; adb exec-out screencap -p > "shots/$1.png"; }
# uiautomator sometimes dies while reading a web page, so try again until a full screen dump comes back.
dump() {
  for i in 1 2 3 4; do
    rm -f ui.xml; adb shell rm -f /sdcard/ui.xml
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
    if [ -s ui.xml ] && grep -q "</hierarchy>" ui.xml; then return 0; fi
    sleep 1
  done
  touch ui.xml
}
nag() {
  dump
  P=$(python3 -c "
import re
x=open('ui.xml',encoding='utf-8').read()
m=re.search(r'text=\"(?:Wait|Close app)\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x)
print('' if not m else '%d %d'%((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2))")
  if [ -n "$P" ]; then adb shell input tap $P; sleep 2; fi
}
start_app() { adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 5; nag; }
launch() { adb shell am force-stop $PKG; start_app; }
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
    print((a + c) // 2, (b + d) // 2, a, b, c, d)
PY
}
tap() {
  read X Y _ <<< "$(find_xy "$@")"
  if [ -n "$X" ]; then adb shell input tap $X $Y; else echo "not found: $1" >> shots/missing.txt; fi
  sleep 1.5
}
has() { dump; grep -q "$1" ui.xml; }
check() { if has "$2"; then echo "PASS $1" >> $RES; else echo "FAIL $1 (no '$2')" >> $RES; fi; }
up() { adb shell input swipe 540 1900 540 700 400; sleep 1; }
down() { adb shell input swipe 540 600 540 2000 300; adb shell input swipe 540 600 540 2000 300; sleep 1; }
soft() { if has "$2"; then echo "PASS $1" >> $RES; else echo "SOFT $1 (no '$2')" >> $RES; fi; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
alive() { if adb shell pidof $PKG >/dev/null; then echo "PASS app still running ($1)" >> $RES; else echo "FAIL app not running ($1)" >> $RES; start_app; fi; }
log_has() { adb logcat -d -s SYEDLIVE:* | grep -q "$1"; }
# waits up to $2 seconds for a line in the app log
wait_log() { for i in $(seq 1 $2); do log_has "$1" && return 0; sleep 1; done; return 1; }
search() { tap "$1"; sleep 1; adb shell input text "$2"; sleep 2.5; adb shell input keyevent KEYCODE_ESCAPE 2>/dev/null; sleep 1; }

sleep 45
adb install -r syed-live.apk || exit 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
adb logcat -c
launch
shot 01_tv
check "TV tab opens" "Live TV"
if wait_log "catalog loaded channels=[1-9]" 15; then echo "PASS channel list: $(adb logcat -d -s SYEDLIVE:* | grep -o 'catalog loaded.*' | tail -1)" >> $RES; else echo "FAIL channel list did not load" >> $RES; fi
check "Bangladesh channels listed" "ATN Bangla"
up; shot 02_tv_scrolled; down

# play a TV channel: try a few that worked at the last check, until one plays
PLAYED=""
for CH in "Bloomberg TV" "Euronews English" "CGTN" "NHK World-Japan" "ABC News Live"; do
  launch
  WORD=$(echo "$CH" | cut -d' ' -f1)
  search "Search channels" "$WORD"
  adb logcat -c
  tap "$CH"
  sleep 3; shot 03_player
  if wait_log "isPlaying=true kind=tv" 30; then PLAYED="$CH"; break; fi
  echo "note: $CH did not play" >> shots/missing.txt
  adb logcat -d -s SYEDLIVE:* | tail -15 >> shots/missing.txt
done
if [ -n "$PLAYED" ]; then echo "PASS TV plays ($PLAYED)" >> $RES; else echo "FAIL no TV channel played" >> $RES; fi
sleep 4; shot 04_playing
alive "after playing TV"
# favourite it (tap the picture first so the buttons show, then the star in the info card)
tap "to favourites"; sleep 1; shot 05_fav
# small window: going home with a channel playing opens picture-in-picture
adb logcat -c
adb shell input keyevent KEYCODE_HOME; sleep 4
adb exec-out screencap -p > shots/06_pip.png
if wait_log "pip=true" 6; then echo "PASS small window (picture-in-picture)" >> $RES; else echo "SOFT small window did not open on Home" >> $RES; fi
start_app; sleep 2; shot 07_back_from_pip
alive "after small window"
back; back; sleep 1

# radio
launch
tap "Radio tab"; sleep 6; shot 08_radio
check "Radio tab opens" "Search stations"
RPLAYED=""
for ST in "Radio Foorti" "Dhaka FM" "Bangladesh Betar" "TOP" "France Info" "Classic Vinyl HD"; do
  if [ "$ST" = "TOP" ]; then tap "World top"; sleep 6; shot 09_world_top; continue; fi
  has "$ST" || continue
  adb logcat -c
  tap "$ST"; sleep 2
  if wait_log "isPlaying=true kind=radio" 25; then RPLAYED="$ST"; break; fi
  echo "note: radio $ST did not play" >> shots/missing.txt
  back; sleep 1
done
shot 10_radio_now
if [ -n "$RPLAYED" ]; then echo "PASS radio plays ($RPLAYED)" >> $RES; else echo "FAIL no radio station played" >> $RES; fi
check "sleep timer shows" "Sleep timer"
tap "15 min"; sleep 1.5; shot 11_sleep_timer
check "sleep timer set" "Stops in"
tap "Add to favourites"; sleep 1
adb shell cmd notification list 2>/dev/null | grep -i shad > shots/notifications.txt
if adb shell dumpsys notification --noredact | grep -q "pkg=$PKG"; then echo "PASS media notification shows" >> $RES; else echo "SOFT no media notification seen" >> $RES; fi
# radio keeps playing when the app goes to the background
adb shell input keyevent KEYCODE_HOME; sleep 6
if adb shell dumpsys media_session | grep -A12 "$PKG" | grep -q "state=PLAYING\|state=3"; then echo "PASS radio keeps playing in background" >> $RES; else echo "SOFT radio background state unclear" >> $RES; fi
start_app; sleep 2
tap "Stop"; sleep 2
alive "after radio"

# favourites
launch
tap "Favourites tab"; sleep 2; shot 12_favourites
check "Favourites tab opens" "Favourites"
[ -n "$PLAYED" ] && check "TV favourite saved" "$PLAYED"
tap "Radio ·"; sleep 1.5; shot 13_fav_radio
[ -n "$RPLAYED" ] && check "radio favourite saved" "$RPLAYED"

# settings
tap "Settings tab"; sleep 2; shot 14_settings
check "settings opens" "Theme"
up; shot 15_settings_more
check "update card" "Check for updates"
up; up; shot 16_settings_end
check "developer credit" "Developed by Syed MD Shad"
check "developer email" "Shad.Linux@Gmail.Com"

# update over the top: everything stays
adb install -r syed-live.apk || exit 1
launch
tap "Favourites tab"; sleep 2; shot 17_after_update
[ -n "$PLAYED" ] && check "favourite kept after update" "$PLAYED"

# dark mode
adb shell cmd uimode night yes; sleep 2
launch; shot 18_dark
tap "Radio tab"; sleep 3; shot 19_dark_radio
adb shell cmd uimode night no

adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d -s SYEDLIVE:* | tail -300 > shots/applog.txt || true
adb logcat -d -b main,system,crash | grep -iE "bd\.shad\.live|ExoPlayer|DEBUG +:|Fatal signal" | tail -300 > shots/process.txt || true
cat $RES
cat shots/missing.txt 2>/dev/null
if grep -A2 "FATAL EXCEPTION" shots/crash.txt | grep -q "Process: $PKG"; then echo "App crashed"; cat shots/crash.txt; exit 1; fi
if grep -q "^FAIL" $RES; then echo "Some checks failed"; exit 1; fi
exit 0
