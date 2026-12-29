#!/bin/bash
# build.sh <commit> <name>: two test builds of that version, one for the sharing phone (id ...s) and one for the watching phone (id ...v),
# with the stand-in mailbox in place of the real one. The code of the link itself is not touched.
set -e
HERE=$(cd "$(dirname "$0")" && pwd); OUT=$HERE/out; mkdir -p $OUT
rm -rf /tmp/lt-$2; git worktree add -f /tmp/lt-$2 $1 >/dev/null; cd /tmp/lt-$2/syed-cctv
M=app/src/main/java/bd/shad/cctv
cp $HERE/LinkTest.kt $M/LinkTest.kt
sed -i '/getBooleanExtra("selftest"/a\        LinkTest.handle(applicationContext, i)' $M/MainActivity.kt
grep -q LinkTest $M/MainActivity.kt
F=$(grep -rl 'BASE = "https://ntfy.sh/"' $M)
for k in s:8098 v:8099; do
  cp $F /tmp/box.kt
  sed -i "s#https://ntfy.sh/#http://10.0.2.2:${k#*:}/#g" $F
  sed -i "s/applicationId = \"[^\"]*\"/applicationId = \"bd.shad.cctv.${k%:*}\"/" app/build.gradle.kts
  gradle assembleRelease -q --no-daemon -PverCode=${3:-999}
  cp app/build/outputs/apk/release/app-release.apk $OUT/$2-${k%:*}.apk
  cp /tmp/box.kt $F
done
