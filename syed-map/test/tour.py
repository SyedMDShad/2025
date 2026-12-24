"""Uses BD Map on a test phone the way a person does, and keeps pictures, films and the phone's log.
python3 tour.py update|use     needs apk/old.apk, apk/a.apk and apk/b.apk (b is the newer one of the test server)"""
import json, os, random, re, subprocess, sys, threading, time
import uiautomator2 as u2
PKG = 'bd.shad.map'
OUT = 'out/' + sys.argv[1]
os.makedirs(OUT, exist_ok=True)
here = os.path.dirname(os.path.abspath(__file__))
n = 0
bad = []

def sh(*a, t=60):
    try: return subprocess.run(['adb', *a], capture_output=True, text=True, timeout=t, errors='replace').stdout
    except subprocess.TimeoutExpired: return 'timeout'
def say(*a):
    line = ' '.join(str(x) for x in a)
    print(time.strftime('%H:%M:%S'), line, flush=True)
    open(OUT + '/story.txt', 'a').write(time.strftime('%H:%M:%S ') + line + '\n')
def shot(name):
    global n
    n += 1
    f = '%s/%02d-%s.png' % (OUT, n, name)
    with open(f, 'wb') as o: subprocess.run(['adb', 'exec-out', 'screencap', '-p'], stdout=o, timeout=60)
    crash(name)
def crash(where):
    t = sh('logcat', '-b', 'crash', '-d')
    if PKG in t:
        say('CRASH at', where); bad.append('crash ' + where)
        open(OUT + '/crash.txt', 'a').write('=== ' + where + '\n' + t); sh('logcat', '-b', 'crash', '-c')
def step(f):
    # The test phone's own home screen sometimes hangs just after it starts
    q = d(text='Close app')
    if q.exists: say('closing:', d(textContains='responding').get_text()); shot('other-app-hangs'); q.click(); time.sleep(2)
    try:
        say('--', f.__name__); f()
    except Exception as e:
        say('FAILED', f.__name__, repr(e)[:300]); bad.append(f.__name__)
        try: shot('failed-' + f.__name__); open(OUT + '/failed-%s.xml' % f.__name__, 'w').write(d.dump_hierarchy())
        except Exception as x: say(repr(x)[:200])
        sh('shell', 'am', 'force-stop', PKG); open_app(6)
def film(name, sec):
    """Films the screen while the caller goes on. Returns what waits for the end."""
    p = subprocess.Popen(['adb', 'shell', 'screenrecord', '--time-limit', str(sec), '--bit-rate', '12000000', '--size', '720x1560', '/sdcard/%s.mp4' % name])
    time.sleep(1.2)
    def end():
        p.wait(timeout=sec + 30); time.sleep(1)
        sh('pull', '/sdcard/%s.mp4' % name, '%s/%s.mp4' % (OUT, name)); sh('shell', 'rm', '/sdcard/%s.mp4' % name)
    return end
def tap(text, wait=12, **k):
    q = d(textStartsWith=text, **k) if not k else d(**k)
    if not q.wait(timeout=wait): raise Exception('not on the screen: ' + text)
    q.click(); time.sleep(1.2)
def there(text, wait=10): return d(textContains=text).wait(timeout=wait)
def gps(la, lo, kmh=0): sh('emu', 'geo', 'fix', str(lo), str(la), '8', '10', '%.1f' % (kmh / 1.852))
def open_app(wait=6): sh('shell', 'am', 'start', '-W', '-n', PKG + '/.MainActivity'); time.sleep(wait)
def version(): return re.findall(r'versionName=(\S+)', sh('shell', 'dumpsys', 'package', PKG))[:1]
def allow():
    for p in ('ACCESS_FINE_LOCATION', 'ACCESS_COARSE_LOCATION', 'POST_NOTIFICATIONS'): sh('shell', 'pm', 'grant', PKG, 'android.permission.' + p)

def install(apk, *more):
    r = sh('install', '-g', *more, 'apk/' + apk, t=240); say('install', apk, r.strip()[-60:], version())
def get_map():
    tap('Download'); time.sleep(4); shot('map-downloading')
    t = time.time()
    while time.time() - t < 600:
        time.sleep(5)
        s = sh('shell', 'su', '0', 'ls', '/data/data/%s/files/bd' % PKG)
        if 'ready.json' in s: break
    else: raise Exception('the map did not come')
    say('map here after', int(time.time() - t), 's'); time.sleep(8); shot('map-ready')

def first_open():
    gps(23.8517, 90.4085)
    open_app(8); shot('first-open')
def my_place():
    d(description='My position').click(); time.sleep(6); shot('my-position')
def save_place():
    d.long_click(W * .5, H * .4, 1.2); time.sleep(3); shot('held')
    tap('Save'); time.sleep(1); shot('save-dialog')
    f = d(className='android.widget.EditText')
    if f.exists: f.set_text('Test place')
    q = [x for x in d(text='Save')]
    q[-1].click(); time.sleep(1.5); shot('saved')
    d.press('back'); time.sleep(1)
def has_place():
    tap('Saved'); ok = there('Test place'); shot('saved-page'); say('saved place there:', ok)
    if not ok: bad.append('saved place lost')
    tap('Map')
def over():
    install('a.apk', '-r'); allow(); open_app(8); shot('after-update')
    s = sh('shell', 'su', '0', 'ls', '/data/data/%s/files/bd' % PKG); say('map kept:', 'ready.json' in s)
def inside():
    if not there('is here', 30): raise Exception('no card')
    shot('update-card')
    tap('Update', wait=5); time.sleep(3); shot('update-1')
    if d(textContains='Allow from this source').wait(timeout=6):
        d(textContains='Allow from this source').click(); time.sleep(1.5); shot('update-allowed')
        d.press('back'); time.sleep(4); shot('update-2')
    for i in range(20):
        for t in ('Update', 'UPDATE', 'Install'):
            q = d(text=t, packageName='com.google.android.packageinstaller')
            if not q.exists: q = d(text=t, packageName='com.android.packageinstaller')
            if q.exists: shot('installer'); q.click(); say('pressed', t); break
        else:
            time.sleep(2); continue
        break
    time.sleep(12); shot('installed'); say('now', version())
    if version() == ['1.0.' + os.environ['OLD']]: raise Exception('still the old one')
    open_app(8); shot('new-one'); say('card gone:', not d(textContains='is here').exists)
def newest():
    tap('More'); time.sleep(2)
    d(scrollable=True).scroll.to(text='Check for update'); tap('Check for update'); time.sleep(5); shot('newest'); say('newest said:', d(textContains='newest version').exists); tap('Map')

def moves():
    say('drag, throw, pinch')
    end = film('moves', 40)
    for i in range(4): d.swipe(W * .8, H * .45, W * .2, H * .45, .25); time.sleep(.9)
    for i in range(3): d.swipe(W * .3, H * .3, W * .7, H * .6, .12); time.sleep(1.2)
    for i in range(3): pinch(1); time.sleep(.6)
    for i in range(6): pinch(-1); time.sleep(.6)
    for i in range(3): pinch(1); time.sleep(.6)
    d.swipe(W * .5, H * .6, W * .5, H * .3, 1.5)
    end(); shot('moved')
def pinch(way):
    """Two fingers apart (1) or together (-1), in 0.45 s."""
    cx, cy = W * .5, H * .45
    a, b = (.06, .32) if way > 0 else (.32, .06)
    p = lambda k, r: (int(cx + k * W * r), int(cy + k * H * r / 3))
    d(className='android.widget.FrameLayout', instance=0).gesture(p(-1, a), p(1, a), p(-1, b), p(1, b), 45)
def follow():
    my_place()
    end = film('follow', 45)
    for la, lo in P[:42]: gps(la, lo, 43); time.sleep(1 - .06)
    end(); shot('followed')
def trip():
    tap('From, to'); shot('from-to')
    tap('To: '); time.sleep(1); shot('to')
    d(className='android.widget.EditText').set_text('motijheel'); time.sleep(3); shot('to-search')
    d(textStartsWith='Motijheel').click(); time.sleep(5); shot('ways')
def guide():
    tap('Start'); time.sleep(4); shot('guide')
    end = film('guide', 60)
    for la, lo in P[42:98]: gps(la, lo, 43); time.sleep(1 - .06)
    end(); shot('guided')
    d(description='Whole trip').click(); time.sleep(3); shot('whole-trip')
    tap('Back to me'); time.sleep(3); shot('back-to-me')
    tap('End'); time.sleep(1)
    if d(text='The guide stops.').exists: shot('end'); q = d(text='End'); q[len(q) - 1].click()
    time.sleep(2); shot('trip-ended')
def rides():
    tap('Bus, train'); time.sleep(2); shot('bus')
    d.swipe(W * .5, H * .75, W * .5, H * .25, .3); time.sleep(1.5); shot('bus-news')
    d.swipe(W * .5, H * .25, W * .5, H * .85, .2); time.sleep(1.5)
    tap('New company buses'); time.sleep(1); shot('new-buses'); d.press('back')
    tap('Metro'); time.sleep(1); shot('metro')
    for i in range(3): d.swipe(W * .5, H * .8, W * .5, H * .2, .3); time.sleep(1.2); shot('metro-times')
    for i in range(4): d.swipe(W * .5, H * .25, W * .5, H * .85, .15); time.sleep(.8)
    tap('Train'); time.sleep(1); shot('train')
    tap('From which station'); d(className='android.widget.EditText').set_text('dhaka'); time.sleep(1.5); shot('train-from')
    d(textStartsWith='Dhaka (Kam').click(); time.sleep(1.5); tap('To which station')
    d(className='android.widget.EditText').set_text('pabna'); time.sleep(1.5); d(text='Pabna').click(); time.sleep(2); shot('dhaka-pabna')
    tap('Pabna Godhuli'); shot('pabna-train'); d.press('back')
    tap('Map')
def finds():
    d(description='Search').click(); time.sleep(1); d(className='android.widget.EditText').set_text('sanuhar'); time.sleep(3); shot('search')
    d(textStartsWith='Sanuhar').click(); time.sleep(5); shot('found'); d.press('back'); time.sleep(1); d.press('back'); time.sleep(1); open_app(2)
def dark():
    sh('shell', 'cmd', 'uimode', 'night', 'yes'); time.sleep(5); shot('dark'); sh('shell', 'cmd', 'uimode', 'night', 'no'); time.sleep(3)
def bigger():
    sh('shell', 'settings', 'put', 'system', 'font_scale', '1.3'); time.sleep(6); shot('big-letters')
    d.swipe(W * .8, H * .45, W * .2, H * .45, .25); time.sleep(2); shot('big-letters-moved')
    sh('shell', 'settings', 'put', 'system', 'font_scale', '1.0'); time.sleep(5)
def away():
    d.press('home'); time.sleep(3); open_app(4); shot('back-in-app')
    d.press('recent'); time.sleep(2); d.press('home'); sh('shell', 'am', 'kill', PKG); time.sleep(1); open_app(7); shot('opened-again')
def offline():
    sh('shell', 'svc', 'wifi', 'disable'); sh('shell', 'svc', 'data', 'disable'); time.sleep(3)
    sh('shell', 'am', 'force-stop', PKG); open_app(8); shot('offline'); moves_short()
def moves_short():
    for i in range(3): d.swipe(W * .8, H * .5, W * .2, H * .4, .2); time.sleep(1)
    shot('offline-moved')
def wild():
    """Many quick touches, as in a pocket. Looks only for crashes."""
    random.seed(3)
    sh('shell', 'monkey', '-p', PKG, '-s', '7', '--throttle', '60', '--pct-touch', '45', '--pct-motion', '30', '--pct-pinchzoom', '20', '--pct-syskeys', '0', '--pct-appswitch', '5', '4000', t=420)
    shot('after-monkey')

P = json.load(open(here + '/drive.json'))
sh('wait-for-device'); sh('root'); time.sleep(3)
d = u2.connect(); d.settings['wait_timeout'] = 12
W, H = d.window_size(); say('screen', W, H)
sh('shell', 'settings', 'put', 'global', 'stay_on_while_plugged_in', '7'); sh('logcat', '-c')
if sys.argv[1] == 'update':
    install('old.apk', '--abi', 'arm64-v8a'); allow()
    for f in (first_open, get_map, save_place, has_place, over, has_place, inside, has_place, newest): step(f)
else:
    install('b.apk'); allow()
    for f in (first_open, get_map, my_place, moves, follow, trip, guide, finds, rides, save_place, has_place, dark, bigger, away, offline, wild): step(f)
crash('end')
open(OUT + '/log.txt', 'w').write('\n'.join(l for l in sh('logcat', '-d').splitlines() if re.search(PKG + r'|AndroidRuntime|libc\s|vtm|oscim|ANR|DEBUG', l))[-400000:])
open(OUT + '/anr.txt', 'w').write(sh('shell', 'su', '0', 'ls', '-la', '/data/anr'))
open(OUT + '/mem.txt', 'w').write(sh('shell', 'dumpsys', 'meminfo', PKG))
say('NOT GOOD:' if bad else 'ALL WENT WELL', bad)
