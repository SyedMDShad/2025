#!/bin/bash
# Short check of SYED Kitchen on the emulator: opens each screen once, tries the main features
# (scale a recipe, shopping list, timer, halal check, new recipe), updates the app over itself
# to check the data stays, and looks for crashes.
mkdir -p shots
PKG=bd.shad.kitchen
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
    ours='SYED Kitchen' in who[1]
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
note() { nag; if has "$2"; then echo "PASS $1" >> $RES; else echo "NOTE $1 not seen (no '$2')" >> $RES; fi; }
up() { adb shell input swipe 540 1800 540 700 400; sleep 1; }
down() { adb shell input swipe 540 900 540 2100 300; adb shell input swipe 540 900 540 2100 300; sleep 0.5; adb shell cmd statusbar collapse; sleep 1; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
hidekb() { adb shell dumpsys input_method | grep -q "mInputShown=true" && back; }
type_in() { tap "$1" last; adb shell input text "$2"; sleep 1; hidekb; }
type_first() { tap "$1"; adb shell input text "$2"; sleep 1; hidekb; }

adb install -r syed-kitchen.apk || exit 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
for i in $(seq 1 8); do nag; sleep 4; done
adb logcat -c
launch
# Bangla is the default language.
shot 00_bangla_recipes
check "Bangla by default" "আজকের রেসিপি"
check "Bangla recipe names" "রেসিপি"
tap "আজকের রেসিপি"; sleep 2
up; shot 00_bangla_detail
check "Bangla ingredients" "চামচ"
check "two people by default" "মূল রেসিপি"
back; sleep 1.5
tap "হালাল"; sleep 1.5
dump; read X Y <<< "$(python3 -c "import re;x=open('ui.xml',encoding='utf-8').read();m=re.search(r'class=\"android.widget.EditText\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x);a,b,c,d=map(int,m.groups()) if m else (538,825,538,825);print((a+c)//2,(b+d)//2)")"
adb shell input tap $X $Y; sleep 1; adb shell input text E120; sleep 1; hidekb
tap "যাচাই করুন"; sleep 1.5
shot 00_bangla_halal
check "Bangla halal result" "হারাম"
tap "মুছুন"; sleep 1
tap "সেটিংস"; sleep 1.5
shot 00_bangla_settings
check "language switch" "ভাষা"
tap "English"; sleep 1.5
check "switched to English" "Settings"
tap "Recipes" last; sleep 1.5
ensure_app "Recipes"
shot 01_recipes
check "recipes screen opens" "TODAY'S PICK"
check "built-in recipes listed" "recipes"
up; shot 02_recipes_more; down

# Open a recipe, change servings, send it to the shopping list.
type_first "Search recipes" "ilish"
sleep 1; shot 03_search
check "search finds hilsa" "Shorshe Ilish"
tap "Shorshe Ilish" last; sleep 1.5
shot 04_detail
check "recipe page" "INGREDIENTS"
tap "More"; sleep 1
check "servings change the amounts" "amounts set for 3"
up; shot 05_detail_ingredients
tap "Add to shopping list"; sleep 1
check "added to shopping list" "to your shopping list"
up; shot 06_detail_steps
check "step timer button" "timer"
back; sleep 1
tap "Clear" 2>/dev/null

ensure_app "Shopping"; tap "Shopping"; sleep 1.5; shot 10_shopping
check "shopping list has the recipe items" "hilsa"
type_first "Add an item" "1%skg%sonions"
tap "Add item"; sleep 1
check "item added by hand" "1 kg onions"
shot 11_shopping_added

ensure_app "Timers"; tap "Timers"; sleep 1.5
tap "5 min"; sleep 2
shot 20_timer
check "timer runs" "Pause"
check "timer shows time" "04:"
tap "Pause"; sleep 1
check "timer pauses" "Resume"
tap "Stop"; sleep 1

ensure_app "Halal"; tap "Halal"; sleep 1.5; shot 30_halal
check "halal screen" "Halal Check"
check "halal disclaimer" "guidance only"
type_first "Type an E-number" "E120"
tap "Check"; sleep 1.5
shot 31_halal_e120
check "E120 is haram" "Haram"
tap "Clear"; sleep 1
type_first "Type an E-number" "E471,%sfish%sgelatin,%sE330"
tap "Check"; sleep 1.5
up; shot 32_halal_list
check "ingredient list checked" "Doubtful (mushbooh)"
down
tap "Clear"; sleep 1
type_first "Type an E-number" "3017620422003"
tap "Check"; sleep 12
shot 33_halal_barcode
note "online barcode lookup" "Barcode 3017620422003"
tap "E-number list"; sleep 1.5
shot 34_enumbers
check "E-number list page" "food additives"
back

# Write a new recipe.
ensure_app "Recipes"; tap "Recipes"; sleep 1
tap "New recipe"; sleep 1.5
check "new recipe page" "New recipe"
type_in "Name" "Test%sdal"
up
type_first "One per line" "1%scup%slentils"
up; up
shot 40_new_recipe
tap "Save recipe"; sleep 1.5
shot 41_saved
check "new recipe saved" "Test dal"
back

ensure_app "Settings"; tap "Settings"; sleep 1; shot 50_settings
for i in 1 2 3 4 5 6; do up; has "Developed by Syed MD Shad" && break; done
shot 51_settings_end
check "update section" "Version 1.0"
check "developer credit" "Developed by Syed MD Shad"
down; down
tap "Dark"; sleep 1
tap "Recipes"; sleep 1.5; shot 60_recipes_dark
tap "Halal"; sleep 1; shot 61_halal_dark
tap "Settings"; sleep 1; tap "Phone"

# Update over the old one keeps the data.
adb install -r syed-kitchen.apk >/dev/null
launch
tap "Shopping"; sleep 1.5
check "shopping list kept after update" "1 kg onions"
check "English kept after update" "Shopping"
tap "Recipes"; sleep 1
tap "My recipes"; sleep 1
check "own recipe kept after update" "Test dal"
shot 70_after_update

adb logcat -d -s SyedKitchen:* > shots/applog.txt
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d -b main,system,crash | grep -iE "anr in|bd\.shad\.kitchen|has died" | tail -80 > shots/system.txt
grep -q "ours:" shots/dialogs.txt 2>/dev/null && echo "FAIL SYED Kitchen stopped responding (see dialogs.txt)" >> $RES
cat $RES
CR=$(grep -c "FATAL EXCEPTION" shots/crash.txt)
echo "crashes: $CR"
if [ "$CR" -gt 0 ]; then cat shots/crash.txt; exit 1; fi
if grep -q FAIL $RES; then exit 1; fi
exit 0
