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
# the released version, with a year of steps, walks and a goal in km
print(sh('install', '-g', '--abi', 'arm64-v8a', 'apk/old.apk', t=300)); s(f'am start -W -n {P}/.MainActivity'); time.sleep(8); s(f'am force-stop {P}')
random.seed(3); t0 = datetime.date.fromisoformat(today()); had = {str(t0 - datetime.timedelta(days=i)): float(random.randint(100, 9000)) for i in range(1, 400)}; had[str(t0)] = 27.0
now = int(s('date +%s')) * 1000; up_ = float(s('cat /proc/uptime').split()[0]) * 1000
push(f'{D}/steps.json', json.dumps({'days': had, 'counter': 9000.0, 'boot': int(now - up_)}))
hrs = {str(d.day): {'h': [0] * 7 + [300, 500, 100, 0, 0, 200, 50, 0, 0, 900, 400] + [0] * 6, 'a': 31, 'b': 12} for d in [t0 - datetime.timedelta(days=i) for i in range(1, 25)] if d.month == t0.month}
push(f'{D}/hours-{str(t0)[:7]}.json', json.dumps(hrs)); W = [{'s': now - 86400000 * i, 'e': now - 86400000 * i + 1500000, 'n': 2500 + i, 'm': i % 2 == 0} for i in range(1, 9)]; push(f'{D}/walks.json', json.dumps({'items': W}))
push(f'/data/data/{P}/shared_prefs/mp.xml', '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map><string name="st_goals">{&quot;2026-01-01&quot;:-2000}</string><boolean name="st_eve" value="true" /><boolean name="wx_used" value="true" /></map>'); s(f'touch {D}/want_pics')
# update
s(f'am start -W -n {P}/.MainActivity'); time.sleep(5); s('input keyevent 3'); time.sleep(2)   # a closed app, not a stopped one: Android tells only that one about its update
print(sh('install', '-r', '-g', 'apk/new.apk', t=300), s(f'dumpsys package {P} | grep versionName')); s(f'dumpsys deviceidle whitelist +{P}'); counter(9000)
ok('counts again after the update without opening', until(service)); s(f'am start -W -n {P}/.MainActivity'); time.sleep(8); shot('01-map')
x = dump(); names = [n for n in ('Map', 'Bus, train', 'Steps', 'Tools', 'More', 'Saved') if f'text="{n}"' in x]; ok('menu', names == ['Map', 'Bus, train', 'Steps', 'Tools', 'More'], names)
tap('Map data © OpenStreetMap contributors'); shot('02-credit'); tap('Close')
tap('Steps'); time.sleep(3); shot('03-steps'); goalless('steps 1'); x = dump(); ok('opens with history, no Today tab', 'content-desc="History"' in x and 'content-desc="Today"' not in x and 'text="Days"' in x and 'text="27 steps"' in x)
d = days(); ok('all days kept', all(d.get(k) == v for k, v in had.items()), len(d)); ok('walks kept', len(js('walks.json').get('items', [])) >= 8)
swipe(); shot('04-steps-2'); goalless('steps 2'); swipe(); shot('05-steps-3'); goalless('steps 3'); swipe(); shot('06-steps-4'); swipe(); shot('06-steps-5'); up(); ok('scrolling over the bars chooses no day', 'text="27 steps"' in dump())
c = 9000
for i in range(6): c += 45; counter(c); time.sleep(1.1)
ok('live number', until(lambda: 'text="297 steps"' in dump(), 20)); shot('07-live')
tap('Calendar'); shot('08-calendar'); tap('Bars')
for q in ('Weeks', 'Months', 'Years', 'All'): tap(q); shot('09-' + q.lower()); goalless(q); swipe(); shot('09-' + q.lower() + '-2'); up()
s('input keyevent 4'); time.sleep(1); ok('back goes to today first', 'text="297 steps"' in dump())
tap('Walks'); shot('10-walks'); tap('Records'); shot('11-records'); goalless('records'); swipe(2); shot('12-records-2'); goalless('records 2'); up()
tap('Settings'); shot('13-settings'); goalless('settings'); tap('Body and step length'); shot('14-body'); goalless('body'); s('input keyevent 4'); time.sleep(1); tap('Reminder'); shot('15-reminder'); goalless('reminder'); s('input keyevent 4'); time.sleep(1); tap('Counting check'); shot('16-check'); goalless('check'); s('input keyevent 4'); time.sleep(1); s('input keyevent 4'); time.sleep(1)
for i in range(4):
    if 'text="Bus, train"' in dump(): break
    s('input keyevent 4'); time.sleep(1.5)
shot('17-back-on-map'); ok('back from steps to the map', 'text="Bus, train"' in dump())
tap('Tools'); shot('18-tools'); tap('More', last=True); shot('19-more'); tap('Saved places'); shot('20-saved'); s('input keyevent 4'); time.sleep(1); ok('back from saved to more', 'text="Back up saved places"' in dump())
swipe(4); shot('21-more-end'); x = dump(); ok('only his credit at the end', 'Developed by Syed MD Shad' in x and 'OpenStreetMap' not in x)
# closed app, screen off
s('input keyevent 3'); s(f'am kill {P}'); time.sleep(2)
for i in range(3): c += 100; counter(c); time.sleep(3)
ok('counts while closed', until(lambda: days().get(today()) == 597.0), days().get(today()))
s('dumpsys battery unplug; input keyevent 26'); c += 100; counter(c); ok('counts with the screen off', until(lambda: days().get(today()) == 697.0), days().get(today())); s('input keyevent 224; wm dismiss-keyguard; dumpsys battery reset'); time.sleep(2)
n = notes(); open(OUT + '/notes.txt', 'w').write('\n=====\n'.join(n)); one = [q for q in n if 'channel=count' in q or 'mChannelId=count' in q or 'Today:' in q]
t = re.findall(r'android\.title=String \((.*?)\)\n', one[0] + '\n') if one else []; ok('one line in the notification', bool(t) and t[0] == 'Today: 697 steps · 0.52 km' and 'android.text=String' not in one[0] and not re.search(r'android\.progressMax=Integer \([1-9]', one[0]), t)
s('input keyevent 224; wm dismiss-keyguard'); time.sleep(2); s('input keyevent 3'); s('cmd statusbar expand-notifications'); time.sleep(2); shot('22-notification'); s('cmd statusbar collapse')
j = s(f'dumpsys jobscheduler {P}'); open(OUT + '/jobs.txt', 'w').write(j); ok('hourly job', '9200' in j and '+1h' in j, re.findall(r'PERIODIC[^\n]*', j)[:3]); a = s(f'dumpsys alarm | grep -A3 "{P}"'); open(OUT + '/alarms.txt', 'w').write(a); ok('no alarm of the old goal reminder', 'eve' not in re.findall(r'act=(\w+)', a), a[:200])
ok('no wake lock', f'{P}' not in s('dumpsys power | grep -A40 "Wake Locks:"'))
s('settings put system font_scale 1.3'); s(f'am start -W -n {P}/.MainActivity'); time.sleep(8); shot('23-big-letters-map'); tap('Steps'); time.sleep(3); shot('24-big-letters-steps'); s('settings put system font_scale 1.0')
for f in ('ring', 'week', 'low', 'tiny', 'share'): sh('pull', f'{D}/pic-{f}.png', f'{OUT}/pic-{f}.png')
cr = sh('logcat', '-b', 'crash', '-d'); ok('no crash', P not in cr, cr[-1500:]); open(OUT + '/log.txt', 'w').write('\n'.join(l for l in sh('logcat', '-d').splitlines() if P in l or 'AndroidRuntime' in l)[-200000:])
print('NOT GOOD: ' + str(bad) if bad else 'ALL WENT WELL')
