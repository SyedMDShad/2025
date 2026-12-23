#!/bin/bash
# One pass over the app on an emulator. The pictures and the results go to emu-out.
set -x
P=com.shad.photosearch; O=emu-out; mkdir -p $O; A=photosearch/app/build/outputs/apk
adb install -r -g $A/debug/app-debug.apk || exit 1
adb install -r -g $A/androidTest/debug/app-debug-androidTest.apk || exit 1
adb shell appops set $P MANAGE_EXTERNAL_STORAGE allow
adb shell settings put global window_animation_scale 0.5; adb shell settings put secure immersive_mode_confirmations confirmed
curl -fsSL -o /tmp/astronaut.png https://raw.githubusercontent.com/scikit-image/scikit-image/v0.22.0/skimage/data/astronaut.png
ffmpeg -v error -y -f lavfi -i testsrc=size=720x1280:rate=30:duration=6 -f lavfi -i sine=440:duration=6 -c:v libx264 -pix_fmt yuv420p -c:a aac /tmp/clip.mp4
adb shell mkdir -p /sdcard/DCIM/Camera; adb push /tmp/astronaut.png /tmp/clip.mp4 /sdcard/DCIM/Camera/
for f in astronaut.png clip.mp4; do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/DCIM/Camera/$f; done
adb logcat -c
timeout 1100 adb shell am instrument -w -r -e class $P.TourTest $P.test/androidx.test.runner.AndroidJUnitRunner | tee $O/result.txt
adb logcat -d -v brief | grep -E "AndroidRuntime|SyedGallery|TOUR|FATAL" | tail -300 > $O/log.txt
adb pull /sdcard/Android/data/$P/files/tour $O/ || true
for f in $O/tour/*.png; do convert "$f" -resize 33% -quality 80 "${f%.png}.jpg" && rm "$f"; done 2>/dev/null
grep -q "OK (" $O/result.txt
