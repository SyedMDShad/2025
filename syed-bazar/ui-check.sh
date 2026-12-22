#!/bin/bash
# Walks through SYED Bazar on an emulator (light and dark), saving a screenshot of each page. Fails the build on a crash.
mkdir -p shots
PKG=bd.shad.bazar
adb shell wm size 1080x2340
adb shell wm density 450
adb shell svc power stayon true
shot() { sleep 2; adb exec-out screencap -p > "shots/$1.png"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1; }
# Tap the first element whose text or description contains $1.
tapText() {
  dump || return 1
  P=$(python3 - "$1" <<'PY'
import re, sys
x = open('ui.xml', encoding='utf-8').read()
want = sys.argv[1]
for m in re.finditer(r'<node [^>]*>', x):
    n = m.group(0)
    t = re.search(r' text="([^"]*)"', n); d = re.search(r'content-desc="([^"]*)"', n)
    tt = t.group(1) if t else ''; dd = d.group(1) if d else ''
    hit = (tt == want[1:] or dd == want[1:]) if want.startswith('=') else (want in tt + '|' + dd)
    if hit:
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if b: print((int(b[1]) + int(b[3])) // 2, (int(b[2]) + int(b[4])) // 2); break
PY
)
  if [ -n "$P" ]; then adb shell input tap $P; sleep 2; return 0; fi
  echo "not found: $1"; return 1
}
nag() { tapText "Wait" >/dev/null 2>&1 || tapText "Close app" >/dev/null 2>&1 || true; }
start() { adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 12; nag; }

adb install -r syed-bazar.apk || exit 1
adb logcat -c
adb shell cmd uimode night no
start
shot 01_market
tapText "আলু (দেশি)"; shot 02_sheet
tapText "লিস্টে যোগ করুন"; sleep 1
tapText "পেঁয়াজ (দেশি)"; tapText "লিস্টে যোগ করুন"; sleep 1
adb shell input swipe 540 1700 540 900 300; sleep 1
shot 03_market_cart
tapText "লিস্ট দেখুন"; shot 04_cart
tapText "লিস্ট রাখুন"; shot 05_list_detail
adb shell input keyevent KEYCODE_BACK; sleep 1
tapText "=হিসাব"; shot 06_history
tapText "=সেটিংস"; shot 07_settings
tapText "=বাজার"; sleep 1
tapText "=বাজার"; adb shell input tap 300 351; sleep 2; adb shell input text "egg"; sleep 2; shot 08_search; adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell cmd uimode night yes
start
shot 09_dark_market
tapText "পেঁয়াজ (দেশি)"; shot 10_dark_sheet
adb shell input keyevent KEYCODE_BACK; sleep 1
tapText "=লিস্ট"; shot 11_dark_lists
tapText "=সেটিংস"; shot 12_dark_settings
tapText "English"; sleep 1; tapText "=Market"; shot 13_english_market
tapText "=Spending"; shot 14_english_spending
tapText "=Settings"; tapText "বাংলা"; sleep 1
adb logcat -d > shots/logcat.txt
if grep -q "FATAL EXCEPTION" shots/logcat.txt || ! adb shell pidof $PKG >/dev/null; then
  echo "CRASH"; grep -A 30 "FATAL EXCEPTION" shots/logcat.txt | head -60; exit 1
fi
echo "App walked through every page in light and dark without a crash."
