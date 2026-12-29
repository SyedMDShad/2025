#!/usr/bin/env python3
"""Short run on a test phone: the update over the released app, steps, notification, menu. Needs apk/old.apk and apk/new.apk. Pictures and dumps go to out/."""
import datetime, json, os, random, re, subprocess, time
P = 'bd.shad.map'; D = f'/data/data/{P}/files'; OUT = 'out'; os.makedirs(OUT, exist_ok=True); bad = []
def sh(*a, t=120):
    try: r = subprocess.run(['adb', *a], capture_output=True, text=True, timeout=t, errors='replace'); return (r.stdout + r.stderr).strip()
    except subprocess.TimeoutExpired: return 'timeout'
def s(c, **k): return sh('shell', c, **k)
def ok(name, good, info=''): print(('PASS ' if good else 'FAIL ') + name, str(info)[:600], flush=True); good or bad.append(name)
def push(path, text):
    open('/tmp/x', 'w').write(text); sh('push', '/tmp/x', '/data/local/tmp/x'); u = s(f'stat -c %u /data/data/{P}'); d = os.path.dirname(path)
    s(f'mkdir -p {d}; cp /data/local/tmp/x {path}; chown {u}:{u} {path} {d}; restorecon -R {d}')
def js(p):
    try: return json.loads(s(f'cat {D}/{p}'))
    except Exception: return {}
def days(): return js('steps.json').get('days', {})
def today(): return s('date +%F')
def shot(n): time.sleep(1.2); open(f'{OUT}/{n}.png', 'wb').write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True, timeout=60).stdout)
def dump(): s('uiautomator dump /sdcard/d.xml'); return s('cat /sdcard/d.xml')
def tap(text, last=False):
    for _ in range(3):
        m = [q for q in re.findall(r'<node[^>]*>', dump()) if f'text="{text}"' in q or f'content-desc="{text}"' in q]
        if m: break
        time.sleep(2)
    else: ok('find ' + text, False); shot('missing-' + re.sub(r'\W', '', text)); return
    a = list(map(int, re.findall(r'\d+', re.search(r'bounds="([^"]*)"', m[-1 if last else 0]).group(1)))); s(f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}'); time.sleep(1.5)
def swipe(n=1):
    for _ in range(n): s('input swipe 540 1900 540 600 300'); time.sleep(1)
def up():
    for _ in range(5): s('input swipe 540 700 540 2000 120')
    time.sleep(.6)
def until(f, sec=60):
    e = time.time() + sec
    while time.time() < e:
        if f(): return True
        time.sleep(2)
    return False
def counter(v): push(f'{D}/fake_counter', str(v))
def service(): return 'isForeground=true' in s(f'dumpsys activity services {P}/bd.shad.steps.CountService')
def notes():
    t = s('dumpsys notification --noredact'); r = []
    for q in t.split('NotificationRecord(')[1:]:
        if f'pkg={P}' in q[:200]: r.append(q[:6000])
    return r
def goalless(where): x = dump(); g = [w for w in re.findall(r'(?:text|content-desc)="([^"]*)"', x) if re.search('goal|to go', w, re.I)]; ok('no goal on ' + where, not g, g)

sh('wait-for-device'); sh('root'); time.sleep(3); sh('wait-for-device')
s('setprop persist.sys.timezone Asia/Dhaka; cmd alarm set-timezone Asia/Dhaka; settings put global hide_error_dialogs 1; settings put secure immersive_mode_confirmations confirmed; settings put global stay_on_while_plugged_in 7'); sh('logcat', '-c')
# the released version, with a year of steps and walks
print(sh('install', '-g', '--abi', 'arm64-v8a', 'apk/old.apk', t=300)); s(f'am start -W -n {P}/.MainActivity'); time.sleep(8); s(f'am force-stop {P}')
random.seed(3); t0 = datetime.date.fromisoformat(today()); had = {str(t0 - datetime.timedelta(days=i)): float(random.randint(100, 9000)) for i in range(1, 400)}; had[str(t0)] = 27.0
now = int(s('date +%s')) * 1000; up_ = float(s('cat /proc/uptime').split()[0]) * 1000
push(f'{D}/steps.json', json.dumps({'days': had, 'counter': 9000.0, 'boot': int(now - up_)}))
hrs = {str(d.day): {'h': [0] * 7 + [300, 500, 100, 0, 0, 200, 50, 0, 0, 900, 400] + [0] * 6, 'a': 31, 'b': 12} for d in [t0 - datetime.timedelta(days=i) for i in range(1, 25)] if d.month == t0.month}
push(f'{D}/hours-{str(t0)[:7]}.json', json.dumps(hrs)); W = [{'s': now - 86400000 * i, 'e': now - 86400000 * i + 1500000, 'n': 2500 + i, 'm': i % 2 == 0} for i in range(1, 9)]; push(f'{D}/walks.json', json.dumps({'items': W}))
push(f'/data/data/{P}/shared_prefs/mp.xml', '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map><string name="st_goals">{&quot;2026-01-01&quot;:-2000}</string><boolean name="st_eve" value="true" /><boolean name="wx_used" value="true" /></map>'); 

# saved places, a trip and the look of 1.3
push(f'{D}/saved.json', json.dumps([{'id': 'a1', 'name': 'Farm', 'kind': 'other', 'lat': 23.79, 'lon': 90.41, 'note': '', 'created': now}]))
push(f'{D}/trips.json', json.dumps({'items': [{'id': now - 5000000, 'mode': 'Car', 'start': now - 5000000, 'end': now - 3000000, 'dist': 9000, 'top': 60, 'avg': 30, 'moving': 1500, 'notes': ''}]}))
s(f'am start -W -n {P}/.MainActivity'); time.sleep(5); s('input keyevent 3'); time.sleep(2)   # a closed app, not a stopped one: Android tells only that one about its update
print(sh('install', '-r', '-g', 'apk/new.apk', t=300), s(f'dumpsys package {P} | grep versionName')); s(f'dumpsys deviceidle whitelist +{P}'); counter(9000)
ok('counts again after the update without opening', until(service)); s(f'am start -W -n {P}/.MainActivity'); time.sleep(8); shot('01-steps')
FIVE = ['Steps', 'Map', 'Bus, train', 'Tools', 'More']
def bar(where): x = dump(); n = [q for q in FIVE if f'text="{q}"' in x or f'content-desc="{q}' in x]; ok('five tabs on ' + where, n == FIVE, n)
bar('steps'); d = days(); ok('all days kept', all(d.get(k) == v for k, v in had.items()), len(d)); ok('walks kept', len(js('walks.json').get('items', [])) >= 8); ok('trip kept', len(js('trips.json').get('items', [])) == 1); ok('look file', js('look.json') == {'style': 0, 'mode': 0}, js('look.json'))
c = 9000
for i in range(6): c += 45; counter(c); time.sleep(1.1)
ok('live number', until(lambda: '297' in dump(), 20)); swipe(); shot('02-steps'); swipe(2); shot('03-steps'); up()
# 1.5: other times in the first box, report as PDF and picture, wheels, arranging, all by touch
tap('Before'); ok('yesterday', 'Yesterday, ' in dump()); q = re.search(r'content-desc="(Yesterday[^"]*, change)"', dump()); tap(q.group(1) if q else 'Yesterday'); shot('03a-menu'); tap('Month'); shot('03b-month')
s('input keyevent 4'); time.sleep(1); ok('back shows today', 'Today, ' in dump()); tap('Settings'); time.sleep(1); shot('03c-settings'); tap('Body and step length'); tap('Height'); shot('03d-wheel'); tap('Done'); time.sleep(1); shot('03e-body'); ok('height is kept', 'st_in' in s(f'cat /data/data/{P}/shared_prefs/mp.xml')); s('input keyevent 4')
tap('Arrange boxes'); time.sleep(1); m = re.search(r'content-desc="Move Today"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', dump()); ok('grip', m)
if m: x, y = (int(m[1]) + int(m[3])) // 2, (int(m[2]) + int(m[4])) // 2; s(f'input draganddrop {x} {y} {x} {y + 900} 1500'); time.sleep(1.5); shot('03f-moved'); b = s(f'cat /data/data/{P}/shared_prefs/mp.xml'); g = re.findall(r'quot;k&quot;:&quot;(\w+)', b); ok('moved by hand', g and g[0] != 'today' and len(g) == 10, g)
up(); swipe(4); tap('Back to the first order'); time.sleep(1); s('input keyevent 4'); s('input keyevent 4'); time.sleep(1); up(); swipe(5); tap('Share or save', last=True); time.sleep(3); shot('03g-share'); tap('PDF'); time.sleep(4); tap('Picture'); time.sleep(5)
f = s('ls -la "/sdcard/Download/BD Map and Steps" "/sdcard/Pictures/BD Map and Steps"'); ok('PDF and picture saved', '.pdf' in f and '.png' in f, f); sh('pull', '/sdcard/Download/BD Map and Steps', OUT); s('input keyevent 4'); time.sleep(1); up()
# the line in the notifications: swiped away, cleared, service ended
def line(): return any('channel=count' in q or 'steps ·' in q for q in notes())
def once(): return sum('steps ·' in q for q in notes()) == 1
ok('the line is there', until(line, 15)); open(OUT + '/notes.txt', 'w').write('\n====\n'.join(notes()))
def clear(): s('input keyevent 3'); s('cmd statusbar expand-notifications'); time.sleep(2)
clear(); shot('04-line')
m = [q for q in re.findall(r'<node[^>]*>', dump()) if 'steps ·' in q]
if m: a = list(map(int, re.findall(r'\d+', re.search(r'bounds="([^"]*)"', m[0]).group(1)))); y = (a[1] + a[3]) // 2; s(f'input swipe 200 {y} 1300 {y} 120'); time.sleep(3)
ok('back after a swipe', until(once, 20)); shot('05-after-swipe'); s('cmd statusbar collapse'); s('service call notification 1'); time.sleep(3); ok('back after clearing', until(once, 20))
s(f'am kill {P}'); time.sleep(2); c += 100; counter(c); ok('still there with the app closed', until(once, 30)); ok('counts while closed', until(lambda: days().get(today()) == 397.0), days().get(today()))
# map
s(f'am start -W -n {P}/.MainActivity'); time.sleep(4); tap('Map'); time.sleep(8); shot('06-map'); bar('map')
tap('More', last=True); time.sleep(1); bar('more'); shot('07-more'); tap('Offline map', last=True); time.sleep(6); shot('08-offline'); tap('Only on Wi-Fi'); time.sleep(1)
tap('Get Barishal'); ok('a division comes', until(lambda: 'barishal' in s(f'cat {D}/bd/parts.json'), 240), s(f'ls -la {D}/bd; cat {D}/bd/parts.json')); time.sleep(3); shot('09-division'); print(s(f'du -sm {D}/bd; ls -la {D}/bd/*'))
s('input keyevent 4'); time.sleep(1); s(f'am start -a android.intent.action.VIEW -d "geo:22.7010,90.3535?z=15" -p {P}'); time.sleep(9); shot('10-barishal')
s(f'am start -a android.intent.action.VIEW -d "geo:23.7806,90.4074?z=14" -p {P}'); time.sleep(8); shot('11-dhaka-not-here')
s('input keyevent 4'); time.sleep(1); tap('Map look'); time.sleep(1); shot('12-look'); tap('Clear', last=True); time.sleep(4); tap('Done'); time.sleep(5); shot('13-clear')
s(f'am start -a android.intent.action.VIEW -d "geo:23.4420,90.2609?z=13" -p {P}'); time.sleep(8); shot('14-padma')
s('input keyevent 4'); tap('Nearest help'); time.sleep(6); shot('15-help'); s('input keyevent 4')
tap('Bus, train'); time.sleep(2); bar('bus'); tap('Fare check'); time.sleep(2); shot('16-fare'); s('input keyevent 4'); time.sleep(1); tap('Tools'); time.sleep(2); bar('tools'); shot('17-tools')
for n in ('Speed meter', 'Trip replay', 'Fastest trips', 'Trip costs', 'Usual time', 'Jam memory', 'Travel hours', 'Travel year', '64 districts', 'Distances', 'Weather', 'Rain and storm'):
    tap(n); time.sleep(2.5); shot('18-' + n.replace(' ', '-')); s('input keyevent 4'); time.sleep(1.2)
bar('tools again'); s('input keyevent 4'); time.sleep(2); bar('steps again'); ok('back goes to Steps', 'Today, ' in dump()); shot('19-steps')
ok('no wake lock', f'{P}' not in s('dumpsys power | grep -A40 "Wake Locks:"'))
s('settings put system font_scale 1.3'); s(f'am start -W -n {P}/.MainActivity'); time.sleep(6); shot('20-big-letters'); tap('Tools'); time.sleep(2); shot('21-big-letters-tools'); s('settings put system font_scale 1.0')
cr = sh('logcat', '-b', 'crash', '-d'); ok('no crash', P not in cr, cr[-3000:]); open(OUT + '/log.txt', 'w').write('\n'.join(l for l in sh('logcat', '-d').splitlines() if P in l or 'AndroidRuntime' in l)[-200000:])
print('NOT GOOD: ' + str(bad) if bad else 'ALL WENT WELL')
