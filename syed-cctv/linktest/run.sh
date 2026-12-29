#!/bin/bash
# The two-phone test on one emulator: a sharing app and a watching app, of each version against each other. Prints one table.
cd "$(dirname "$0")"; R=result.txt; : > $R; say() { echo "$*" | tee -a $R; }
python3 standin.py & P=$!; sleep 1
ctl() { curl -sS -X POST --data "$2" http://127.0.0.1:8099/ctl/$1 >/dev/null; }
stats() { curl -sS http://127.0.0.1:8099/ctl/stats | python3 -c "
import json,sys
d=json.load(sys.stdin)
print('   notes sent: watching %d, sharing %d; refused: watching %d, sharing %d%s' % (d['view']['posts'], d['share']['posts'], d['view']['refused'], d['share']['refused'], ''.join('; %s used up its day after %s s' % (k, v['full']) for k, v in d.items() if v['full'])))" | tee -a $R; }
S=bd.shad.cctv.s; V=bd.shad.cctv.v; A=bd.shad.cctv.MainActivity
log() { adb logcat -d -v time -s LTEST:I SyedCctv:D | grep -E 'LTEST|link: |middle: ' | sed -E 's/^[0-9-]+ ([0-9:]+)\.[0-9]+ .\/(LTEST|SyedCctv) *\( *([0-9]+)\): /   \1 \3 /' | tee -a $R; }
way() { bash way.sh $1 | tee -a $R; }
put() { adb install -r "$1" >/dev/null || say "INSTALL FAILED $1"; }
grant() { for p in $S $V; do adb shell pm grant $p android.permission.POST_NOTIFICATIONS 2>/dev/null; adb shell dumpsys deviceidle whitelist +$p >/dev/null; done; }
pair() { # sharing version, watching version, seconds
  say "== sharing $1, watching $2, $3 s"
  adb uninstall $S >/dev/null 2>&1; adb uninstall $V >/dev/null 2>&1; ctl reset; adb logcat -c
  C=$(python3 -c "import random;print(''.join(random.choice('ABCDEFGHJKLMNPQRSTUVWXYZ23456789') for _ in range(24)))")
  put out/$1-s.apk; put out/$2-v.apk; grant
  adb shell am start -W -n $S/$A --es lt share --es code $C >/dev/null; sleep 7
  adb shell am start -W -n $V/$A --es lt view --es code $C >/dev/null
  sleep $3; log; stats; }
adb shell svc power stayon true; adb shell input keyevent 82
pair 15 15 300
for x in "12 15" "15 12" "14 15" "15 14"; do pair $x 60; done

say "== 1.5: the watching phone loses its network for 25 s"
pair 15 15 40; adb logcat -c; adb shell svc wifi disable; adb shell svc data disable; sleep 25; adb shell svc wifi enable; adb shell svc data enable; sleep 80; log; stats

say "== 1.5, the straight way shut: over the free server"
way shut; pair 15 15 150
say "   network gone for 25 s"; adb logcat -c; adb shell svc wifi disable; adb shell svc data disable; sleep 25; adb shell svc wifi enable; adb shell svc data enable; sleep 90; log; stats
say "   the straight way open again"; adb logcat -c; way open; sleep 90; log
say "== the straight way shut, 1.4 shares and 1.5 watches"
way shut; pair 14 15 70; way open

say "== 1.5: the service refuses, then takes notes again"
adb uninstall $S >/dev/null; adb uninstall $V >/dev/null; ctl reset; ctl block 1; adb logcat -c
put out/15-s.apk; put out/15-v.apk; grant; C=ABCDEFGHJKLMNPQRSTUVWXYZ
adb shell am start -W -n $S/$A --es lt share --es code $C >/dev/null; sleep 6
adb shell am start -W -n $V/$A --es lt view --es code $C >/dev/null; sleep 45
adb exec-out screencap -p > out/refused.png; stats; ctl block 0; sleep 150; log; stats

for from in "12" "12 14"; do
  say "== update over $from: paired there, then 1.5 with nothing typed again"
  set -- $from; pair $1 $1 45
  for n in ${2:-} 15; do
    adb logcat -c; put out/$n-s.apk; put out/$n-v.apk; sleep 4
    adb shell am start -W -n $V/$A --es lt watch >/dev/null; say " now $n"; sleep 60; log
  done
done
adb logcat -d | grep -A25 "FATAL EXCEPTION" | head -60 | tee -a $R
kill $P; exit 0
