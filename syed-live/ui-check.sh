#!/bin/bash
# Short start check on the emulator: the version people have now, then this one over it; it must open and stay open.
mkdir -p shots
PKG=bd.shad.live
curl -fsSL -o old.apk "https://github.com/SyedMDShad/2025/releases/download/live-build-4/syed-live.apk" && adb install old.apk && \
  { adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 6; adb shell am force-stop $PKG; }
adb logcat -c
adb install -r syed-live.apk || exit 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
check() { sleep "$1"; adb exec-out screencap -p > "shots/$2.png"
  adb logcat -d > shots/log.txt
  if grep -A25 "FATAL EXCEPTION" shots/log.txt | grep -q "$PKG" || ! adb shell pidof $PKG >/dev/null; then grep -A30 "FATAL EXCEPTION" shots/log.txt | head -60; echo "FAILED at $2"; exit 1; fi; }
adb shell am start -W -n $PKG/.MainActivity; check 14 1-tv
# a sports notification opens the Sports tab
adb shell am start -W -n $PKG/.MainActivity --es open sports; check 10 2-sports
echo "start check passed"
