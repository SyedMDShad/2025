#!/bin/bash
# Runs while the emulator is up. Usage: render.sh <work dir with apks/ and icondump.jar>
set -euo pipefail
W=$1
T=/data/local/tmp/icons
mkdir -p "$W/out"
adb wait-for-device
adb shell "rm -rf $T; mkdir -p $T/apks $T/out"
adb push "$W/icondump.jar" "$T/icondump.jar"
adb push "$W/apks/." "$T/apks/" | tail -1
adb shell "CLASSPATH=$T/icondump.jar app_process / IconDump $T/apks $T/out" 2>&1 | tr -d '\r' | tee "$W/render.log"
adb pull "$T/out/." "$W/out/" | tail -1
grep -q '^ICON_DONE' "$W/render.log"
