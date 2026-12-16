#!/bin/bash
# Short check of SYED PDF on the emulator: every screen opens once, the main features work, and nothing crashes.
mkdir -p shots
PKG=bd.shad.pdf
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
start_app() { adb shell am start -n $PKG/.MainActivity "$@" >/dev/null; sleep 5; nag; }
launch() { adb shell am force-stop $PKG; start_app "$@"; }
find_xy() {
  dump
  python3 - "$@" <<'PY'
import re, sys, html
x = open('ui.xml', encoding='utf-8').read()
t = re.escape(html.escape(sys.argv[1], quote=True))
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
has() { dump; grep -qF "$(python3 -c 'import html,sys; print(html.escape(sys.argv[1], quote=True))' "$1")" ui.xml; }
# Scroll down until the text shows, then tap it (lists can be longer than the screen).
tapdown() {
  for i in 1 2 3 4 5; do
    read X Y _ <<< "$(find_xy "$1")"
    if [ -n "$X" ] && [ "$Y" -lt 2150 ]; then adb shell input tap $X $Y; sleep 1.5; return 0; fi
    up
  done
  echo "not found: $1" >> shots/missing.txt; return 1
}
top() { for i in 1 2 3; do adb shell input swipe 540 700 540 1900 300; done; sleep 1; }
check() { if has "$2"; then echo "PASS $1" >> $RES; else echo "FAIL $1 (no '$2')" >> $RES; fi; }
waitfor() { for i in $(seq 1 $2); do has "$1" && return 0; sleep 2; done; return 1; }
up() { adb shell input swipe 540 1900 540 700 400; sleep 1; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }

# =============== Part 1: the real app (release build), new user
adb install -r syed-pdf.apk || exit 1
launch
shot 01_home
check "home screen" "Scan document"
check "tools shown" "Read text"
tap "Merge"; shot 02_pick_merge
check "merge picker" "Choose PDFs to join"
back
tap "Settings"; shot 03_settings
up; up; shot 04_settings_end
check "update section" "SYED PDF 1.0"
check "developer credit" "Developed by Syed MD Shad"
back
tap "Scan document"; sleep 8; shot 05_scan_start
back; back
launch
check "back home after scan" "Scan document"
adb logcat -d -s AndroidRuntime:E > shots/crash_release.txt
adb uninstall $PKG >/dev/null

# =============== Part 2: test build
adb logcat -c
adb install -r syed-pdf-test.apk || exit 1
launch --ez test_selftest true
for i in $(seq 1 180); do adb logcat -d -s SyedPdfTest:I | grep -q "SELFTEST DONE" && break; sleep 2; done
adb logcat -d -s SyedPdfTest:* > shots/selftest.txt
grep -E "SELFTEST (PASS|FAIL)" shots/selftest.txt | sed 's/.*SELFTEST //' >> $RES
grep -q "SELFTEST DONE" shots/selftest.txt || echo "FAIL self test did not finish" >> $RES

# Scan a made-up photo of a paper
start_app --ez test_doc true
sleep 3; shot 10_editor
check "scan editor" "Save PDF"
tap "Crop"; shot 11_crop
check "crop corners" "Adjust the corners"
tap "Done"
tap "B&W"; sleep 3; shot 12_bw
tap "Save PDF"; shot 13_name
tap "Save" last; sleep 6; shot 14_viewer
check "pdf viewer" "1 / 1"
tap "Read text"
tap "English only"
tap "Read text" last
waitfor "INVOICE" 20 && echo "PASS read text from scan" >> $RES || echo "FAIL read text from scan" >> $RES
shot 15_text
back; back
shot 16_home_docs
top
# Locked file asks for the password
if tapdown "Test locked PDF"; then echo "PASS sample files listed" >> $RES; else echo "FAIL sample files listed" >> $RES; fi
shot 17_locked
tap "Password" last
adb shell input text abc123; sleep 1
tap "Open"; sleep 4; shot 18_locked_open
check "locked file opens with password" "1 / 3"
back

# Pages and signature
top; tap "Pages"; tap "Test typed PDF"; sleep 3; shot 19_pages
check "pages screen" "Tap pages to choose them"
back
tap "Sign"; tap "Test typed PDF"; sleep 2
tap "Draw my signature"; sleep 1
read X Y A B C D <<< "$(find_xy "Signature pad")"
if [ -n "$X" ]; then
  adb shell input swipe $((A+150)) $((Y+60)) $((A+450)) $((Y-80)) 300
  adb shell input swipe $((A+450)) $((Y-80)) $((C-150)) $((Y+40)) 300
fi
shot 20_signpad
tap "Save signature"; sleep 3; shot 21_sign
tap "Save"; sleep 1; tap "Save a copy"; sleep 6; shot 22_signed
check "signed copy made" "signed"
back

# Every tool screen once
for T in Split Compress Password; do
  tap "$T"; tap "Test typed PDF"; sleep 2; shot "30_$T"; back
done
check "home after tools" "Scan document"

# An update must keep every file.
BEFORE=$(adb shell "run-as $PKG cat files/library.json" | md5sum)
adb install -r syed-pdf-test.apk >/dev/null
AFTER=$(adb shell "run-as $PKG cat files/library.json" | md5sum)
N=$(adb shell "run-as $PKG ls files/docs" | grep -c "\.pdf")
if [ "$BEFORE" == "$AFTER" ] && [ "$N" -ge 4 ]; then echo "PASS files kept through update ($N)" >> $RES; else echo "FAIL files changed by update" >> $RES; fi

# Dark mode
adb shell cmd uimode night yes
launch; shot 40_dark_home
top; tapdown "Test scanned PDF"; sleep 3; shot 41_dark_viewer
check "dark viewer" "1 / 5"
adb shell cmd uimode night no

adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d | grep -E "SyedPdf" > shots/applog.txt || true
cat $RES
cat shots/missing.txt 2>/dev/null
if grep -q "FATAL EXCEPTION" shots/crash.txt shots/crash_release.txt; then echo "App crashed"; cat shots/crash.txt shots/crash_release.txt; exit 1; fi
if grep -q "^FAIL" $RES; then echo "Some checks failed"; exit 1; fi
exit 0
