#!/bin/bash
# Short check of SYED Browser on the emulator: opens each screen once, the main features, and the crash log.
# Checks that need the internet are SOFT (they never fail the build); the rest must pass.
mkdir -p shots
PKG=bd.shad.browser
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
# The emulator's Google services update themselves after boot and Android then closes every app that uses
# their fonts (all web views). That is not this app's fault: note it, open the app again and go on.
alive() {
  if adb shell pidof $PKG >/dev/null; then echo "PASS app still running ($1)" >> $RES
  elif adb logcat -d | grep -q "Killing .*$PKG.*depends on provider"; then
    echo "SOFT app closed by Android when Google services restarted ($1)" >> $RES; start_app
  else echo "FAIL app not running ($1)" >> $RES; start_app; fi
}
soft() { if has "$2"; then echo "PASS $1" >> $RES; else echo "SOFT $1 (no '$2')" >> $RES; fi; }
view() { adb shell am start -a android.intent.action.VIEW -d "$1" -n $PKG/.MainActivity >/dev/null; sleep "${2:-8}"; nag; }
menu() { adb shell pidof $PKG >/dev/null || alive "before menu"; tap "Menu"; sleep 1; tap "$1"; sleep 2; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }

sleep 45
adb install -r syed-browser.apk || exit 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
adb logcat -c
launch
shot 01_start
check "start page shows" "SYED Browser"
check "search box" "Search box"
adb logcat -d | grep -q "ad block ready rules=[1-9]" && echo "PASS ad block lists loaded: $(adb logcat -d | grep -o 'ad block ready rules=[0-9]*' | tail -1)" >> $RES || echo "FAIL ad block lists not loaded" >> $RES

# typing an address
tap "Search box"; sleep 1.5; shot 02_typing
check "address editor opens" "Cancel"
adb shell input text "example.com"; sleep 1
adb shell input keyevent 66; sleep 8; nag
shot 03_example
soft "typed address opens page" "example.com"
alive "after opening a page"

# bookmark it
menu "Add bookmark"; shot 04_menu
check "menu opens" "Saved logins"
back

# ad block on a page full of ad domains
view "https://www.w3schools.com/html/" 25
shot 05_adblock_page
alive "after the ad page"
adb logcat -d -s SyedBrowser:I | grep -q "blocked [0-9]* on" && echo "PASS ads blocked: $(adb logcat -d -s SyedBrowser:I | grep -c 'blocked [0-9]* on') batches" >> $RES || echo "SOFT no ads blocked seen (needs internet)" >> $RES
tap "Ad block"; sleep 1.5; shot 06_shield
check "ad block sheet" "Block ads on this site"
back

# a download (a small PDF the web engine can't show)
view "https://codeload.github.com/octocat/Hello-World/zip/refs/heads/master" 8
shot 07_download_ask
soft "download question" "Download file?"
tap "Download"; sleep 6
menu "Downloader"; sleep 2; shot 08_downloads
check "downloader screen" "Paste a link"
soft "file in downloads" "Hello-World"
tap "https://"; sleep 1
adb shell input text "https://youtu.be/abc123"; sleep 1
adb shell input keyevent 66; sleep 3; shot 08b_youtube_link
check "youtube link refused" "YouTube links are not supported"
back; back

# split screen and floating window
menu "Split screen"; sleep 1
tap "2 on screen"; sleep 3; shot 08c_split
alive "after split screen"
menu "Split screen"; sleep 1
tap "1 on screen"; sleep 2
menu "Floating window"; sleep 3; shot 08d_float
check "floating window" "Move window"
tap "Close window"; sleep 2
alive "after floating window"

# bookmarks and history
menu "Bookmarks"; shot 09_bookmarks
check "bookmarks screen" "Search bookmarks"
soft "bookmark saved" "example.com"
back
menu "History"; shot 10_history
check "history screen" "Search history"
soft "history saved" "TODAY"
back

# tabs and incognito
tap "Tabs"; sleep 1.5; shot 11_tabs
check "tabs screen" "New tab"
tap "New tab"; sleep 2
menu "Incognito tab"; shot 12_incognito
check "incognito tab" "Incognito"
tap "Tabs"; sleep 1.5; shot 13_incognito_tabs
back

# saved logins (no screen lock on the emulator, so it opens straight away)
menu "Saved logins"; shot 14_logins
check "saved logins screen" "Offer to save passwords"
back

# settings
menu "Settings"; shot 15_settings
check "update card" "App update"
up; shot 16_settings_more; up; up; shot 17_settings_end
check "developer credit" "Developed by Syed MD Shad"
down; back

# update over the top: everything stays
adb install -r syed-browser.apk || exit 1
launch
menu "Bookmarks"; shot 18_after_update
soft "bookmark kept after update" "example.com"
back
tap "Tabs"; sleep 1.5; shot 19_tabs_after_update
check "tabs kept after update" "Tabs ("
back

# dark mode
adb shell cmd uimode night yes; sleep 2
launch; shot 20_dark
view "https://example.com" 6; shot 21_dark_page
menu "Settings"; shot 22_dark_settings; back
adb shell cmd uimode night no

adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d | grep -E "SyedBrowser|chromium" | tail -300 > shots/applog.txt || true
adb logcat -d -b all > shots/all.txt; gzip -f shots/all.txt
adb logcat -d -b main,system,crash | grep -iE "bd\.shad\.browser|lowmemorykiller|DEBUG +:|Fatal signal" | tail -200 > shots/process.txt || true
cat $RES
cat shots/missing.txt 2>/dev/null
if grep -A2 "FATAL EXCEPTION" shots/crash.txt | grep -q "Process: $PKG"; then echo "App crashed"; cat shots/crash.txt; exit 1; fi
if grep -q "^FAIL" $RES; then echo "Some checks failed"; exit 1; fi
exit 0
