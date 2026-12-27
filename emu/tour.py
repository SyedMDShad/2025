"""Drives the real app on the test phone. Every check leaves a line in results.txt and a picture."""
import json, subprocess, sys, time, re, os, traceback, hashlib, io, xml.etree.ElementTree as ET
PKG = 'com.shad.photosearch'; PART = sys.argv[1]; OUT = f'out/{PART}'; os.makedirs(OUT, exist_ok=True); RES = open(f'{OUT}/results.txt', 'w'); T0 = time.time(); N = [0]
def log(*a): s = f'[{time.time() - T0:5.0f}] ' + ' '.join(str(x) for x in a); print(s, flush=True); RES.write(s + '\n'); RES.flush()
def adb(*a, t=90, raw=False):
    try: r = subprocess.run(['adb', *a], capture_output=True, timeout=t)
    except subprocess.TimeoutExpired: return b'' if raw else 'TIMEOUT'
    return r.stdout if raw else (r.stdout + r.stderr).decode('utf8', 'replace').strip()
def sh(c, t=90): return adb('shell', c, t=t)
def check(name, ok, note=''): log('PASS' if ok else 'FAIL', name, '' if ok and not note else f'| {str(note)[:300]}'); return ok
U = [None]
def u():
    if U[0] is None:
        import uiautomator2 as u2; U[0] = u2.connect()
    return U[0]
def shot(n):
    N[0] += 1; b = adb('exec-out', 'screencap', '-p', raw=True, t=40)
    try:
        from PIL import Image; im = Image.open(io.BytesIO(b)).convert('RGB'); im.thumbnail((620, 1400)); im.save(f'{OUT}/{N[0]:02d}-{re.sub("[^a-z0-9]+", "-", n.lower())[:40]}.jpg', quality=70)
    except Exception as e: log('no picture', n, e)
class V:
    def __init__(s, e): s.t = e.get('text') or ''; s.d = e.get('content-desc') or ''; s.c = e.get('class') or ''; s.p = e.get('package'); s.on = e.get('checked') == 'true'; s.b = [int(x) for x in re.findall(r'-?\d+', e.get('bounds') or '0 0 0 0')]; s.scroll = e.get('scrollable') == 'true'; s.x = (s.b[0] + s.b[2]) // 2; s.y = (s.b[1] + s.b[3]) // 2; s.name = s.t or s.d
def views():
    for k in range(3):
        try: return [V(e) for e in ET.fromstring(u().dump_hierarchy()).iter('node')]
        except Exception as e: err = e; time.sleep(1); U[0] = None if k else U[0]
    log('cannot read the screen', err); return []
def words(): return [v.name for v in views() if v.name and v.p != 'com.android.systemui']
def find(t, l=None, part=False):
    l = l or views(); a = [v for v in l if v.t == t or v.d == t]; a = a or [v for v in l if v.name.lower() == t.lower()]
    if not a and part: a = [v for v in l if t.lower() in v.name.lower()]
    a = [v for v in a if v.b[3] > v.b[1] and v.b[2] > v.b[0]]; return a[-1] if a else None
def tap(x, y): sh(f'input tap {x} {y}')
NAV = [False]
def go(t, wait=1.6, part=False, scroll=0, must=True, first=False):
    for k in range(scroll + 1):
        for w in range(1 if scroll else 4):
            v = find(t, part=part)
            if v and first: v = min((x for x in views() if x.name == t and x.b[3] > x.b[1]), key=lambda x: x.y, default=v)
            if v and (v.y < 2720 or t in ('Photos', 'Albums', 'Tools') or not NAV[0]): tap(v.x, v.y); NAV[0] = NAV[0] and t in ('Photos', 'Albums', 'Tools'); time.sleep(wait); return True
            time.sleep(0.7)
        if k < scroll: down()
    if must: check(f'find "{t}"', False, words()[:45]); shot('missing-' + t)
    return False
LYING = [False]
def down(k=1):
    for _ in range(k): sh('input swipe 700 2100 700 900 350' if LYING[0] is False else 'input swipe 1500 1200 1500 500 350'); time.sleep(0.9)
def up(k=1):
    for _ in range(k): sh('input swipe 700 900 700 2300 200'); time.sleep(0.5)
def back(k=1, w=1.0):
    for _ in range(k): sh('input keyevent 4'); time.sleep(w)
def seen(t, wait=8, part=True):
    e = time.time() + wait
    while time.time() < e:
        if find(t, part=part): return True
        time.sleep(0.8)
    return False
BAD = set()
def crashes(where):
    s = adb('logcat', '-b', 'crash', '-d', '-v', 'brief'); l = [x for x in re.split(r'(?=E/AndroidRuntime\(\s*\d+\): FATAL EXCEPTION|F/DEBUG\s*\(\s*\d+\): \*\*\*)', s) if PKG in x]; new = [x for x in l if x not in BAD]
    for x in new: BAD.add(x); check('no crash: ' + where, False, 'CRASH'); RES.write(x[:3500] + '\n')
    for x in sh('logcat -d -s ActivityManager:E | grep "ANR in"').splitlines():
        if PKG in x and x not in BAD: BAD.add(x); shot('anr-' + where); check('no hang: ' + where, False, x)
    return not new
def http(link, way, path, body=None):
    # the phone has no curl; its nc is enough
    ip, port = link.split(':'); q = f'{way} {path} HTTP/1.1\r\nHost: {link}\r\nContent-Length: {len(body or b"")}\r\nConnection: close\r\n\r\n'.encode() + (body or b''); f = f'/tmp/q{time.time()}'; open(f, 'wb').write(q); adb('push', f, '/data/local/tmp/q'); return sh(f'(cat /data/local/tmp/q; sleep 4) | nc -w 6 {ip} {port} | head -c 2500', 60)
def quick(*l):
    # several touches within a moment, as a finger makes them
    open('/tmp/m', 'w').write('type= raw events\ncount= 1\nspeed= 1.0\nstart data >>\n' + '\n'.join(l) + '\n'); adb('push', '/tmp/m', '/data/local/tmp/m'); log(sh('monkey -f /data/local/tmp/m 1 2>&1 | tail -2'))
def alive(): return bool(sh(f'pidof {PKG}').strip())
def install(f, grant=True):
    r = adb('install', '-r', *(['-g'] if grant else []), f, t=300); log('install', f, r[-120:]); 
    if grant: sh(f'appops set {PKG} MANAGE_EXTERNAL_STORAGE allow')
    return 'Success' in r
def opened(wait=5): sh(f'am start -n {PKG}/.MainActivity'); time.sleep(wait)
def fresh(f='apk/SyedGallery.apk', things=True):
    if things: push()
    ok = check('install ' + f, install(f)); opened(9); return ok
def push():
    adb('push', 'things/.', '/sdcard/', t=200); sh('content call --uri content://media --method scan_volume --arg external_primary', 120); time.sleep(3)
    n = sh('content query --uri content://media/external/images/media --projection _id | wc -l'); log('pictures the phone knows', n)
def home(tab=None):
    """back to the first page, whatever is open"""
    for k in range(7):
        l = views()
        if find('Albums', l) and find('Tools', l) and find('Photos', l): break
        if not any(v.p == PKG for v in l): opened(3)
        else: back()
    if tab: go(tab)
    NAV[0] = True
def finish():
    crashes('end'); s = adb('logcat', '-d', '-v', 'time', t=60); open(f'{OUT}/log.txt', 'w').write('\n'.join(x for x in s.splitlines() if re.search(r'SyedGallery|PhotoSearch|AndroidRuntime|ActivityManager: (ANR|Killing.*photosearch)|StrictMode|avc.*photosearch', x))[-150_000:])
    a = sh('dumpsys dropbox --print data_app_anr; dumpsys dropbox --print data_app_crash; dumpsys dropbox --print system_server_watchdog', 60); open(f'{OUT}/anr.txt', 'w').write(a[:400_000]); log(sh(f'dumpsys activity exit-info {PKG} | grep -E "reason=|description=" | head -30')); log('done')

def slide(x0, y0, x1, y1, ms=500): sh(f'input swipe {int(x0)} {int(y0)} {int(x1)} {int(y1)} {ms}')
def wide():
    v = views(); r = max((x.b[2] for x in v), default=1440); h = max((x.b[3] for x in v), default=3120); return r, h
def clock():
    for k in range(3):
        l = views(); v = find('Where the film stands', l) or find('Where the song stands', l)
        c = [x.t for x in l if re.fullmatch(r'\d+:\d\d(:\d\d)?', x.t)]
        if c: a = [int(z) for z in c[0].split(':')]; return sum(z * 60 ** i for i, z in enumerate(reversed(a)))
        w, h = wide(); tap(w // 2, h * 3 // 10); time.sleep(1.2)
    return -1
def chrome():
    # the buttons go away by themselves while a film runs, so it is stopped first
    for k in range(4):
        sh('input keyevent 127'); time.sleep(0.6); l = views()
        if find('Rotate', l) and find('Play', l): return True
        w, h = wide(); tap(w // 2, h * 3 // 10); time.sleep(0.6); l = views()
        if find('Rotate', l) and find('Play', l): return True
    return False
def on(): sh('input keyevent 126'); time.sleep(0.8)
def runs():
    # starts it again and tells whether it moves
    chrome(); a = clock(); on(); time.sleep(5); chrome(); b = clock(); return b > a, (a, b)
def film():
    fresh(); home(); go('Videos', 3); shot('videos'); w, h = wide()
    v = find('Video The.Matrix.1999.1080p.BluRay.mkv') or find('Matrix', part=True); check('the film is in the list', bool(v), [x.name for x in views()][:40])
    if not v: return
    tap(v.x, v.y); time.sleep(3); shot('viewer'); go('Play', 6); crashes('film opens'); w, h = wide(); LYING[0] = w > h; check('a wide film turns the screen', w > h, (w, h)); shot('film'); time.sleep(5); shot('film without buttons')
    chrome(); t0 = clock(); shot('film buttons'); log(words()); log('at', t0)
    if go('10 seconds on', 1): t1 = clock(); check('ten seconds on', t1 >= t0 + 9, (t0, t1)); go('10 seconds back', 1); t0 = clock(); check('ten seconds back', t0 <= t1 - 9, (t1, t0))
    tap(w // 2, h * 3 // 10); time.sleep(1); quick(f'DispatchPointer(0,0,0,{w * 0.85},{h // 2},1,1,0,1,1,0,0)', f'DispatchPointer(0,0,1,{w * 0.85},{h // 2},1,1,0,1,1,0,0)', 'UserWait(90)', f'DispatchPointer(0,0,0,{w * 0.85},{h // 2},1,1,0,1,1,0,0)', f'DispatchPointer(0,0,1,{w * 0.85},{h // 2},1,1,0,1,1,0,0)'); shot('double tap'); chrome(); t2 = clock(); check('two touches jump', t2 == t0 + 10, (t0, t2))
    tap(w // 2, h * 3 // 10); time.sleep(1); slide(w * .8, h * .75, w * .8, h * .35, 900); shot('louder'); log(words()[:6]); slide(w * .2, h * .3, w * .2, h * .75, 900); shot('darker'); log(words()[:6]); log(sh('dumpsys audio | grep -A8 "STREAM_MUSIC" | grep -E "Current|streamVolume" | head -3'))
    chrome(); a = clock(); tap(w // 2, h * 3 // 10); time.sleep(1); slide(w * .3, h * .5, w * .6, h * .5, 900); shot('sideways'); chrome(); b = clock(); check('a finger to the side goes on', b > a + 20, (a, b)); crashes('fingers')
    crashes('film')
def begin():
    fresh(); home(); go('Videos', 3); v = find('Video The.Matrix.1999.1080p.BluRay.mkv') or find('Matrix', part=True); tap(v.x, v.y); time.sleep(3); go('Play', 6); w, h = wide(); LYING[0] = w > h; crashes('begin'); chrome()
def subs():
    # words beside the film, inside it, from the web, early and late
    begin(); go('Subtitles', 2.5); shot('subtitles'); down(); shot('subtitles 2'); log(words()); check('the file beside the film is chosen', any('The.Matrix' in x for x in words())); back(); time.sleep(1); chrome()
    go('Subtitles', 2.5); go('English', 3, scroll=2, must=False); time.sleep(1); log('runs', runs()); shot('words inside'); chrome(); go('Subtitles', 2.5); go('Search online', 16, scroll=2); shot('online'); log(words()[:40])
    v = next((x for x in views() if x.name == 'English'), None); check('the web has words for it', bool(v))
    if v: tap(v.x, v.y); time.sleep(4); shot('files'); log(words()[:30]); v = next((x for x in views() if re.match(r'File \d+$', x.name)), None); log(v and v.name)
    if v: tap(v.x, v.y); time.sleep(9); shot('online words'); log(words()[:20])
    for k in range(3):
        if find('Rotate') or not find('Search'): break
        back(); time.sleep(1.5)
    crashes('online'); chrome(); shot('after the web'); go('Subtitles', 2.5); shot('subtitles 3'); down(2); shot('subtitles 4'); go('Too early or too late?', 2, scroll=2); shot('late'); go('+0.5 s', 1); shot('late 2'); back(); time.sleep(1); chrome(); go('Subtitles', 2.5); down(2); go('Size, colour and place', 2, scroll=2); shot('looks'); go('Yellow', 1, scroll=2); back(); time.sleep(1); shot('yellow'); crashes('subs'); back(); time.sleep(1); back(); time.sleep(2); sh('input keyevent 126'); time.sleep(14); shot('button without a song'); check('a button without a song', crashes('a button without a song'))
def film2():
    begin()
    chrome(); go('Size', 2); shot('size'); go('Full screen', 1.5); back(); time.sleep(1); shot('full screen')
    chrome(); go('Sound', 2.5); shot('sound'); log(words()); check('two languages', bool(find('Bangla', part=True) or find('Bengali', part=True)) and bool(find('English', part=True)))
    (go('Bangla', 5, must=False) or go('Bengali', 5, must=False)); ok, n = runs(); check('Dolby sound plays on', ok, n); crashes('dolby'); chrome(); go('Speed', 2); shot('speed'); go('1.5×', 1); back(); chrome(); go('Equalizer', 3); shot('equalizer'); go('Film', 2); shot('equalizer film'); back()
    chrome(); go('Rotate', 4); w, h = wide(); LYING[0] = w > h; check('turned upright', h > w, (w, h)); shot('upright'); chrome(); go('More', 2.5); shot('more'); down(); shot('more 2'); back(); time.sleep(1); chrome(); go('Lock the screen', 2); shot('locked'); back(); check('back does not leave while locked', bool(find('Unlock'))); go('Unlock', 2, must=False)
    chrome(); go('Small window over other apps', 5); shot('small window'); s = sh('dumpsys activity activities | grep -iE "mode=pinned|windowingMode=pinned|pinned" | head -3'); check('the small window is there', 'inned' in s, s); sh('input keyevent 3'); time.sleep(4); shot('small window at home'); crashes('small window')
    opened(5); shot('back in the app'); sh(f'am force-stop {PKG}'); opened(8); home(); go('Videos', 3); shot('go on row'); check('begun films stand above', bool(find('Go on watching'))); v = find('Go on with', part=True)
    if v: tap(v.x, v.y); time.sleep(6); shot('goes on'); check('it says where it goes on', bool(find('Start over', part=True)), words()[:12]); log(clock()); on(); sh('input keyevent 3'); time.sleep(4); shot('home key'); s = sh('dumpsys activity activities | grep -iE "pinned" | head -3'); check('leaving makes the small window', 'inned' in s, s)
    crashes('film')
def blind(on):
    # the test tool and the helper cannot run together: with the helper on there are only touches and pictures
    if on:
        u().stop_uiautomator() if hasattr(u(), 'stop_uiautomator') else None; sh('am force-stop com.github.uiautomator'); sh('pkill -f uiautomator; pkill -f u2.jar'); sh(f'settings put secure enabled_accessibility_services {PKG}/{PKG}.CaptureTouch; settings put secure accessibility_enabled 1'); time.sleep(4); s = sh('dumpsys accessibility | grep -i -A3 "Bound services"'); check('the helper runs', 'Capture' in s, s[:200])
    else: sh('settings put secure enabled_accessibility_services ""'); time.sleep(1); U[0] = None
def shots(): return sorted(x for x in sh('ls /sdcard/Pictures/Screenshots').split() if x.startswith('Screenshot'))
def turned(k): sh(f'settings put system accelerometer_rotation 0; settings put system user_rotation {k}'); time.sleep(4)
def lie():
    # a game or a film on its side, and then the phone upright again: the place must still be there
    a = shots(); turned(1); shot('lying'); sh('input tap 1338 720'); time.sleep(6); b = shots(); shot('lying shot'); check('the place works on its side', len(b) == len(a) + 1, (len(a), len(b))); time.sleep(5)
    turned(3); shot('other side'); log(sh('dumpsys window displays | grep -m1 -o "mCurrentRotation=[A-Z_0-9]*"'), sh('dumpsys window windows | grep -E "Window #|frame=|mAttrs" | grep -A3 -i "photosearch" | head -24')); log(sh('logcat -d -s SyedGallery | tail -5')); sh(f'input tap {3120 - 1338} 720'); time.sleep(6); c = shots(); check('and on the other side', len(c) == len(b) + 1, (len(b), len(c))); shot('other side after'); time.sleep(5)
    turned(0); sh('input tap 720 1338'); time.sleep(6); d = shots(); shot('upright again'); check('and upright again', len(d) == len(c) + 1, (len(c), len(d))); crashes('lying')
def ticks():
    s = sh(f'cat /proc/$(pidof {PKG})/stat').split(); return int(s[13]) + int(s[14]) if len(s) > 20 else -1
def quietly():
    fresh(); home(); go('Videos', 3); v = find('Matrix', part=True)
    if v: tap(v.x, v.y); time.sleep(8); w = sh('dumpsys window displays | grep -m1 -o "mCurrentRotation=[A-Z_0-9]*"'); shot('film stays upright'); check('the film does not turn the phone', w.endswith('_0') or w.endswith('=0'), w); crashes('film'); back(2)
    opened(4); home('Settings') if False else None; home(); v = find('Camera'); tap(v.x, v.y) if v else tap(1240, 2850); time.sleep(8); shot('camera'); log(words()[:40]); go('Megapixels', 2, must=False); shot('sizes'); log(words()[:30]); back(2)
    opened(4); home('Tools'); go('Capture', 3, scroll=6); blind(True); sh('dumpsys battery unplug; dumpsys battery set level 60'); opened(5); shot('left open'); sh('input keyevent 3'); time.sleep(25); a = ticks(); time.sleep(40); b = ticks(); check('it rests in the background', 0 <= b - a < 40, (a, b)); log(sh(f'top -H -b -n 1 -p $(pidof {PKG}) | head -20')); sh('dumpsys battery reset'); crashes('rest')
def plays():
    fresh(); log(sh('dumpsys media.camera | grep -iE "BLOB|jpeg|33 .*OUTPUT" | head -30')); s = sh('dumpsys media.camera'); k = s.find('availableStreamConfigurations'); log(s[k:k + 1500]); log('capabilities', s[s.find('availableCapabilities'):][:200])
    rot = lambda: sh('dumpsys window displays | grep -m1 -o "mCurrentRotation=[A-Z_0-9]*"').strip()
    home(); go('Videos', 3); v = find('Matrix', part=True); tap(v.x, v.y); time.sleep(4); tap(720, 1560); time.sleep(9); shot('film plays'); a = rot(); log(sh('dumpsys window | grep mCurrentFocus')); check('the film stays upright', 'ROTATION_0' in a, a); sh('input tap 720 1000; sleep 1; input tap 318 2919'); time.sleep(5); shot('rotated'); b = rot(); check('rotate turns it', 'ROTATION_90' in b or 'ROTATION_270' in b, b); crashes('plays'); back(2)
    home(); v = find('Camera'); tap(v.x, v.y); time.sleep(8); l = views(); log([x.name for x in l if x.name and x.y < 400]); go('Shape', 3, must=False); shot('shape'); log(words()[:60]); go('Megapixels', 3, must=False); go('Picture size', 3, must=False); shot('sizes'); log(words()[:60]); crashes('sizes')
def sizes():
    fresh(); home(); v = find('Camera'); tap(v.x, v.y); time.sleep(8); go('Turn the camera around', 6, must=False); shot('front'); log(sh('logcat -d -s SyedGallery | tail -20')); go('Megapixels', 3, must=False); shot('sizes'); w = words(); log(w[:40]); check('the sizes show', any('MP' in str(x) for x in w), ''); go("More, with the phone's camera", 5, must=False); log(sh('dumpsys window | grep mCurrentFocus')); shot('own camera'); crashes('sizes')
MACHOME = '/tmp/machome'
def macserver():
    # answers the way SyedPlus on a Mac does: 6 numbers give a key, files lie in folders
    import http.server, threading, urllib.parse, shutil
    shutil.rmtree(MACHOME, ignore_errors=True); os.makedirs(MACHOME + '/Downloads'); os.makedirs(MACHOME + '/Desktop'); shutil.copy('things/DCIM/Camera/IMG_000.jpg', MACHOME + '/Downloads/from the mac.jpg'); open(MACHOME + '/Desktop/letter.txt', 'w').write('hello ' * 5000)
    class S(http.server.BaseHTTPRequestHandler):
        protocol_version = 'HTTP/1.1'
        def log_message(self, *a): pass
        def say(self, c, b, ty='application/json'): b = b if isinstance(b, bytes) else json.dumps(b).encode(); self.send_response(c); self.send_header('Content-Type', ty); self.send_header('Content-Length', str(len(b))); self.end_headers(); self.wfile.write(b)
        def do(self):
            u = urllib.parse.urlparse(self.path); q = dict(urllib.parse.parse_qsl(u.query)); n = int(self.headers.get('Content-Length') or 0); MACLOG.append((self.command, u.path)); item = lambda f: dict(name=os.path.basename(f), path=f, dir=os.path.isdir(f), size=os.path.getsize(f), mtime=os.path.getmtime(f))
            if u.path == '/api/upload':
                with open(os.path.join(q['dir'], q['name']), 'wb') as o:
                    while n > 0: b = self.rfile.read(min(n, 65536)); o.write(b); n -= len(b)
                return self.say(200, dict(ok=True))
            body = self.rfile.read(n) if n else b''
            if u.path == '/api/pair': return self.say(200, dict(token='abc', mac='Test Mac', home=MACHOME)) if q.get('k') == '123456' else self.say(403, {})
            if q.get('t') != 'abc': return self.say(403, {})
            if u.path == '/api/app/version': return self.say(200, dict(version='8.3'))
            if u.path == '/api/fs': return self.say(200, dict(path=q['path'], items=[item(os.path.join(q['path'], x)) for x in os.listdir(q['path'])]) if os.path.isdir(q['path']) else dict(error='no such folder'))
            if u.path == '/api/recent': return self.say(200, dict(items=[item(os.path.join(d, f)) for d, _, l in os.walk(MACHOME) for f in l]))
            if u.path == '/api/mkdir': j = json.loads(body); os.makedirs(os.path.join(j['dir'], j['name']), exist_ok=True); return self.say(200, dict(ok=True))
            if u.path == '/api/file': return self.say(200, open(q['path'], 'rb').read(), 'application/octet-stream')
            self.say(404, {})
        do_GET = do_POST = do_PUT = do
    s = http.server.ThreadingHTTPServer(('0.0.0.0', 47800), S); threading.Thread(target=s.serve_forever, daemon=True).start()
MACLOG = []
def mac():
    macserver(); fresh(); home('Tools'); go('Send and receive', 3); shot('page'); v = find('6 numbers') or find('6 numbers from the MacBook')
    if not check('the field for the numbers', v, words()[:30]): return
    tap(v.x, v.y); time.sleep(1); sh('input text 111111'); time.sleep(14); shot('wrong numbers'); check('wrong numbers are told', any('did not fit' in x for x in words()), words()[:30]); v = next((x for x in views() if '111111' in (x.t or '')), v); tap(v.x, v.y); sh('input keyevent 123; ' + 'input keyevent 67;' * 6); sh('input text 123456'); time.sleep(14); shot('connected'); w = words(); check('connected', 'Connected' in w, w[:30]); log(MACLOG[:8]); crashes('pair')
    go('Get from it', 5, must=False); shot('files of the mac'); go('from the mac.jpg', 2, must=False); shot('ticked'); v = next((x for x in views() if x.name.startswith('Get 1 file')), None); (tap(v.x, v.y) if v else None); time.sleep(8); shot('got'); f = sh("find /sdcard/Pictures/Received -name 'from*'"); check('the file came', 'from the mac' in f, f); check('and whole', bool(f) and hashlib.sha256(open(MACHOME + '/Downloads/from the mac.jpg', 'rb').read()).hexdigest() in sh(f"sha256sum '{f.splitlines()[0]}'")); go('Downloads', 4, must=False); shot('folder'); crashes('get')
    back(2); time.sleep(2); shot('received'); go('Send to it', 2, must=False); go('Any files', 5, must=False); shot('choose'); l = [x for x in views() if x.name.lower().endswith('.jpg')]; (tap(l[0].x, l[0].y) if l else None); time.sleep(1); v = next((x for x in views() if x.name.startswith('Send 1 file')), None); (tap(v.x, v.y) if v else None); time.sleep(9); shot('sent'); d = MACHOME + '/Downloads/Gallery'; check('it is on the mac', os.path.isdir(d) and os.listdir(d), words()[:20]); crashes('send')
    opened(4); home('Tools'); go('Send and receive', 6); shot('still connected'); check('still connected', 'Connected' in words()); go('Clear history', 2, scroll=6); shot('asks'); l = [x for x in views() if x.name == 'Clear history']; tap(l[-1].x, l[-1].y); time.sleep(3); shot('cleared'); check('the history is empty', not find('Received')); check('the file stays', 'from the mac' in sh("find /sdcard/Pictures/Received -name 'from*'")); crashes('clear')
def seven():
    fresh(); sh(f'pm grant {PKG} android.permission.CAMERA; pm grant {PKG} android.permission.RECORD_AUDIO'); home('Albums'); down(); shot('albums'); go('People', 4, scroll=3, must=False); shot('people'); go('Order', 2, must=False); shot('orders'); back(); home('Settings') if False else None
    opened(4); home('Tools'); shot('tools'); down(3); shot('tools end'); check('Google Photos is in Tools', bool(find('Google Photos'))); check('Google Drive too', bool(find('Google Drive'))); up(4); go('Settings', 3, must=False); down(2); shot('settings end'); check('not in Settings', not find('Google Drive')); back()
    home('Tools'); go('Capture', 3, scroll=6); shot('capture top'); check('nothing to start at the top', not find('Start now')); down(8); shot('capture end'); check('start is at the end', bool(find('Start now')));  l = [x for x in views() if x.name == 'Audio']; tap(l[-1].x, l[-1].y); time.sleep(3); go('Record now, with the notice', 5, must=False); up(9); shot('records'); go('Stop and save', 4, must=False); log(sh('ls -l /sdcard/Recordings/Capture')); check('the sound is in Recordings', '.m4a' in sh('ls /sdcard/Recordings/Capture')); down(8); shot('list'); go('Clear history', 2, must=False); l = [x for x in views() if x.name == 'Clear history']; (tap(l[-1].x, l[-1].y) if l else None); time.sleep(3); down(3); shot('cleared'); check('the list is empty', not find('Recordings')); check('the sound stays', '.m4a' in sh('ls /sdcard/Recordings/Capture')); crashes('capture')
    up(2); go('Buttons for the home screen', 1, scroll=4, must=False); shot('buttons'); l = [x for x in views() if x.name == 'Audio']; (tap(l[-1].x, l[-1].y) if l else None); time.sleep(4); shot('pin audio'); log(words()[:12]); log([v.name for v in views()][:20]); crashes('pin')
def folk():
    # one free portrait, bent into nine people, three pictures of each
    subprocess.run([sys.executable, '-m', 'pip', 'install', '-q', 'scikit-image'], timeout=200)
    from skimage import data, transform, io as sio; import numpy as np
    a = data.astronaut(); d = 'things/DCIM/Folk'; os.makedirs(d, exist_ok=True)
    for i, (sx, sy, sh_, sw) in enumerate([(1, 1, 0, 0), (.62, 1, 0, 0), (1.6, 1, 0, 0), (1, 1, .45, 0), (1, 1, -.45, 0), (1.25, 1, .3, 1.2), (.75, 1, -.3, -1.2), (1, 1, 0, 1.6), (1, 1, 0, -1.6)]):
        b = a[0:330, 60:400] / 255.; b = transform.swirl(b, center=(165, 120), strength=sw, radius=230) if sw else b; m = transform.AffineTransform(matrix=np.array([[1, sh_, -sh_ * 120], [0, 1, 0], [0, 0, 1]])); b = transform.warp(b, m); b = transform.resize(b, (int(900 * sy), int(900 * sx)))
        if i % 2: b = b[:, ::-1]
        for k in range(3): c = b[k * 9:, k * 7:] * (1 - .06 * k); sio.imsave(f'{d}/p{i}{k}.jpg', (c * 255).astype('uint8'), check_contrast=False)
    import shutil; shutil.rmtree('things/DCIM/Camera', ignore_errors=True)
    fresh(); home('Albums'); go('People', 4, scroll=3); go('Look now', 3, must=False)
    for k in range(12):
        time.sleep(20); w = words(); log(k, w[7:9])
        if any('1,' in x or x == 'Add a name' for x in w): break
    time.sleep(15); shot('people'); w = words(); log(w[:40]); home(); home('Albums'); down(); shot('nine'); go('People', 4, scroll=3); shot('page')
    v = next((x for x in views() if x.name == 'No, two people'), None); log('asked', bool(v)); q = 0
    while v and q < 8: tap(v.x, v.y); time.sleep(3); shot(f'after no {q}'); q += 1; v = next((x for x in views() if x.name == 'No, two people'), None)
    check('the questions end', not v, q); crashes('folk')
def last():
    macserver(); fresh(); home('Tools'); go('Settings', 3); up(2); down(3); shot('settings'); w = words(); check('not in Settings', 'Google Drive' not in w and 'Google Photos backup' not in w and any('Developed by' in x for x in w), w); back()
    home('Tools'); go('Send and receive', 3); v = find('6 numbers') or find('6 numbers from the MacBook'); tap(v.x, v.y); time.sleep(1); sh('input text 123456'); time.sleep(12); shot('connected'); go('Send to it', 2, must=False); go('Any files', 5, must=False); l = [x for x in views() if x.name.lower().endswith('.mkv')]; (tap(l[0].x, l[0].y) if l else None); time.sleep(1); v = next((x for x in views() if x.name.startswith('Send 1 file')), None); (tap(v.x, v.y) if v else None); time.sleep(1.5); shot('sending'); time.sleep(12); shot('sent'); check('it says where it is', any('Test Mac now' in x for x in words()), words()); crashes('send')
    opened(4); home('Tools'); go('Capture', 3, scroll=6); down(8); y = next((x.y for x in views() if x.name == 'Start now'), 9999); l = [x for x in views() if x.name == 'Audio' and x.y < y]; (tap(l[-1].x, l[-1].y) if l else None); time.sleep(4); shot('pin audio'); log([(v.name, v.p) for v in views() if v.name][:20]); v = find('Add to home screen') or find('Add automatically') or find('Add'); (tap(v.x, v.y) if v else None); time.sleep(3); sh('input keyevent 3'); time.sleep(3); shot('home'); l = [x for x in views() if 'Audio' in x.name]; check('the button is on the home screen', l, words()[:20])
    if l: sh(f'pm grant {PKG} android.permission.RECORD_AUDIO'); sh(f'cmd notification set_dnd off'); tap(l[0].x, l[0].y); time.sleep(5); shot('touched once'); sh('input keyevent 3'); time.sleep(2); l = [x for x in views() if 'Audio' in x.name or 'Stop' in x.name]; (tap(l[0].x, l[0].y) if l else None); time.sleep(4); shot('touched again'); sh('input keyevent 3'); time.sleep(2); log([x.name for x in views()][:20]); shot('home again'); l = [x for x in views() if 'Stop' in x.name]; (tap(l[0].x, l[0].y) if l else None); time.sleep(4); log(sh('ls -l /sdcard/Recordings/Capture')); check('it recorded', '.m4a' in sh('ls /sdcard/Recordings/Capture'))
    crashes('widget')
def touch():
    fresh(); sh(f'pm grant {PKG} android.permission.CAMERA; pm grant {PKG} android.permission.RECORD_AUDIO'); home('Tools'); go('Capture', 3, scroll=6); shot('capture'); down(); shot('capture 2'); down(); shot('capture 3'); down(2); shot('capture 4'); log(words()[:60]); up(6); go('Where to touch', 3, scroll=6)
    blind(True); sh('input keyevent 3'); time.sleep(1); opened(4); shot('spot'); slide(720, 2060, 720, 2500, 900); time.sleep(1.5); shot('spot moved'); slide(720, 2060, 720, 2460, 900); time.sleep(1.5); shot('spot moved 2'); sh('input keyevent 4'); time.sleep(2); shot('page again'); a = shots(); sh('input tap 720 1338'); time.sleep(7); b = shots(); shot('after the touch'); check('the moved place takes a screenshot', len(b) == len(a) + 1, (len(a), len(b))); crashes('spot'); lie()
    blind(False); opened(4); home('Tools'); go('Capture', 3, scroll=6); go('Small tools in the corner', 1.5, scroll=6); shot('tools on'); up(6); go('Where to touch', 3, scroll=6); go('A floating button', 2)
    blind(True); sh('input keyevent 3'); time.sleep(1); opened(4); shot('floating'); slide(1350, 1400, 300, 1000, 900); time.sleep(1); shot('floating moved'); sh('input keyevent 4'); time.sleep(1); sh('am start -a android.settings.SETTINGS'); time.sleep(5); shot('a long page'); a = shots(); sh('input tap 300 1000'); time.sleep(3.5); shot('tools'); y = 2934
    sh(f'input tap 454 {y}'); time.sleep(14); shot('long'); sh(f'input tap 321 {y}'); time.sleep(12); shot('long 2'); sh(f'input tap 587 {y}'); time.sleep(30); shot('long 3'); sh(f'input tap 720 {y}'); time.sleep(3); shot('long done'); time.sleep(6)
    b = shots(); new = [x for x in b if x not in a]; check('the long screenshot is there', len(new) == 1, new); crashes('long')
    for x in new: adb('pull', f'/sdcard/Pictures/Screenshots/{x}', f'{OUT}/long-result.{x.split(".")[-1]}'); log(sh(f'ls -l "/sdcard/Pictures/Screenshots/{x}"'))
    sh('input tap 300 1000'); time.sleep(3.5); sh(f'input tap 321 {y}'); time.sleep(8); shot('edit'); log(sh('dumpsys window | grep mCurrentFocus')); crashes('edit'); sh('input keyevent 3'); time.sleep(1); sh('input tap 300 1000'); time.sleep(3.5); sh(f'input tap 720 {y}'); time.sleep(4); shot('deleted'); sh('input tap 300 1000'); time.sleep(12); shot('gone by itself'); crashes('tools')
def record():
    fresh(); sh(f'pm grant {PKG} android.permission.CAMERA; pm grant {PKG} android.permission.RECORD_AUDIO'); home('Tools'); go('Capture', 3, scroll=6); go('Other', 2, scroll=6); shot('own length'); v = find('Minutes'); tap(v.x, v.y) if v else None; time.sleep(1); sh('input text 1'); go('Save', 2); shot('one minute'); up(6); go('Audio', 3, first=True); shot('led to the switch'); go('Record now, with the notice', 4, must=False); shot('records'); check('it records', bool(find('Stop and save'))); sh('cmd statusbar expand-notifications'); time.sleep(3); shot('notice'); check('one line shows', bool(find('Recording a sound'))); sh('cmd statusbar collapse'); time.sleep(62); shot('after a minute'); check('it stopped by itself', not find('Stop and save')); log(sh('ls -l /sdcard/Music/Capture')); crashes('length')
    go("Open the phone's page", 4, scroll=6); shot('phone page'); log(words()[:20]); v = find('Show notifications') or find('Recording'); tap(v.x, v.y) if v else None; time.sleep(2); shot('phone page 2'); back(); time.sleep(2); up(6); go('Video', 5, first=True); sh('cmd statusbar expand-notifications'); time.sleep(3); shot('no notice'); check('no line shows', not find('Recording a video')); sh('cmd statusbar collapse'); time.sleep(2); check('it records a video', bool(find('Stop and save'))); go('Stop and save', 4); log(sh('ls -l /sdcard/Movies/Capture')); shot('stopped'); crashes('quiet')
def links():
    fresh(); home('Tools'); go('Video player', 3, scroll=6); shot('player page')
    for n, u in (('file', 'https://www.w3schools.com/html/mov_bbb.mp4'), ('page', 'https://www.w3schools.com/html/html5_video.asp'), ('youtube', 'https://www.youtube.com/watch?v=aqz-KE-bpKQ')):
        v = find('Link of a video') or next((x for x in views() if x.t.startswith('http')), None)
        if not v: check('the field is there ' + n, False, words()[:20]); opened(4); home('Tools'); go('Video player', 3, scroll=6); v = find('Link of a video')
        if not v: continue
        tap(v.x, v.y); time.sleep(1); sh('input keyevent 123; ' + 'input keyevent 67;' * 3); sh("input keycombination 113 29; input keyevent 67"); sh(f"input text '{u}'"); time.sleep(1); shot('typed ' + n); sh('input keyevent 66'); time.sleep(14); shot('link ' + n); log(n, words()[:14]); crashes('link ' + n)
        if n == 'youtube': check('youtube is refused in words', any('YouTube' in x for x in words())); back(); continue
        if n != 'file': LYING[0] = True
        c0 = chrome(); check('plays ' + n, c0, words()[:14]); shot('buttons ' + n); ok, k = runs(); check('it runs ' + n, ok, k); back(); time.sleep(2)
        for _ in range(2):
            if not find('Paste'): back(); time.sleep(1.5)
    LYING[0] = False; shot('played before'); crashes('links'); sh("am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'https://www.w3schools.com/html/mov_bbb.mp4' -n com.shad.photosearch/.LinkActivity"); time.sleep(12); shot('shared link'); check('a shared link plays', bool(chrome())); crashes('shared link'); back()
    LYING[0] = True; sh("am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'https://devstreaming-cdn.apple.com/videos/streaming/examples/bipbop_4x3/bipbop_4x3_variant.m3u8' -n com.shad.photosearch/.LinkActivity"); time.sleep(16); shot('stream'); check('a stream plays', bool(chrome()), words()[:14]); ok, k = runs(); check('the stream runs', ok, k); shot('stream 2'); crashes('stream'); back(); LYING[0] = False
def drive():
    fresh(); home('Tools'); go('Google Drive', 3, scroll=6); shot('drive'); go('All videos', 3); shot('drive videos'); log(words()[:30]); go('Tick all', 1.5); shot('ticked'); go('Albums', 3); shot('drive albums'); go('Music and sound', 3); shot('drive sound'); go('All videos', 2); go('Tick all', 1)
    v = find('Upload', part=True); tap(v.x, v.y) if v else None; time.sleep(8); shot('drive opens'); log(sh('dumpsys window | grep mCurrentFocus')); crashes('drive'); back(); sh('input keyevent 3'); opened(5); shot('drive after'); check('they can come back', bool(find('Did they not go up?'))); go('Did they not go up?', 2, must=False); shot('they are back'); back(); home('Photos'); v = next((x for x in views() if x.name.startswith('Photo IMG')), None); tap(v.x, v.y) if v else None; NAV[0] = False; time.sleep(4); go('More', 3); shot('menu of a photo'); check('drive is in the menu', bool(find('Upload to Drive'))); go('Upload to Drive', 6, must=False); shot('one photo'); log(sh('dumpsys window | grep mCurrentFocus')); crashes('one'); sh('input keyevent 3'); opened(4); home('Settings') if False else None; go('Settings', 3, must=False); up(3); down(3); shot('settings'); check('no list of parts', not find('Open source parts'))
def song():
    fresh(); home('Tools'); go('Music', 5, scroll=6); shot('music'); log(words()[:40]); check('songs are there', bool(find('Morning light'))); go('Folders', 2); shot('folders'); [tap(v.x, v.y) for v in [min((x for x in views() if x.name == 'Albums'), key=lambda x: x.y)]]; time.sleep(3); shot('albums'); go('First album', 2); shot('album'); go('Evening rain', 5); shot('plays'); crashes('song starts'); go('Open the player', 4); shot('player'); log(words()); a = clock(); time.sleep(4); b = clock(); check('it plays', b != a, (a, b)); shot('player 2')
    sh('input keyevent 85'); time.sleep(1.5); a = clock(); go('10 seconds on', 1.5); b = clock(); go('10 seconds back', 1.5); c = clock(); check('ten seconds on and back', b == a + 10 and abs(c - a) < 2, (a, b, c)); sh('input keyevent 85')
    go('Song before', 3); go('Song before', 3); shot('song before')
    for k in range(3):
        if find('Morning light'): break
        go('Next song', 3)
    go('Words', 6); shot('words'); check('the words are there', bool(find('Line of the song', part=True))); go('Next', 3); shot('queue'); go('Next', 2); go('Equalizer', 3); shot('equalizer'); go('Bass', 2); shot('bass'); v = find('Equalizer', [x for x in views() if x.b[3] - x.b[1] > 300]); log(v and v.b)
    if v: slide(v.b[0] + (v.b[2] - v.b[0]) * 6.5 / 11, v.y, v.b[0] + (v.b[2] - v.b[0]) * 6.5 / 11, v.y - 150, 600); shot('own sound'); check('a slider moves', bool(find('Your own')), words()[:14])
    back(); go('Speed', 2); shot('speed'); go('1.25×', 1); back(); go('Timer', 2); shot('timer'); go('30 minutes', 1); back(); shot('player 3'); go('More', 2); shot('more'); back(); crashes('player')
    go('Song before', 2); sh('input keyevent 3'); time.sleep(5); s = sh('dumpsys media_session | grep -E "state=PlaybackState|package=" | head -8'); check('it plays on in the background', 'state=PLAYING(3)' in s or 'state=3' in s, s); sh('cmd statusbar expand-notifications'); time.sleep(3); shot('notification'); sh('cmd statusbar collapse'); opened(4); home('Tools'); go('Music', 4, scroll=6); go('Songs', 2); go('Friday talk', 6); go('Open the player', 3); v = find('Where the song stands')
    if v: tap(v.b[0] + (v.b[2] - v.b[0]) // 2, v.y); time.sleep(3); shot('in the middle'); a = clock(); check('the bar goes to the middle', 600 < a < 700, a)
    sh('input keyevent 85'); time.sleep(3); sh(f'am force-stop {PKG}'); opened(8); home('Tools'); go('Music', 6, scroll=6); shot('music again'); check('the last song is still there', bool(find('Open the player')), words()[:20]); go('Songs', 2); check('how much is left', bool(find('left', part=True)), words()[:30]); go('Lists', 2); go('New list', 3); sh('input text Mine'); go('Make', 3); shot('list'); go('Options', 2); shot('options'); back(); crashes('song')

def pages():
    push(); check('install without permissions', install('apk/SyedGallery.apk', False)); opened(6); shot('first'); log(words()[:40]); go('Allow all', 4, must=False); shot('allowed'); log(words()[:40])
    sh(f'pm grant {PKG} android.permission.READ_MEDIA_IMAGES; pm grant {PKG} android.permission.READ_MEDIA_VIDEO; pm grant {PKG} android.permission.POST_NOTIFICATIONS; appops set {PKG} MANAGE_EXTERNAL_STORAGE allow'); home(); time.sleep(5); shot('photos'); l = views(); check('no Lists on the Photos page', not find('Lists', l)); log([v.name for v in l if v.name][:60])
    row = [v for v in l if v.t in ('All', 'Recent', 'Biggest', 'Photos', 'Videos', 'Screens', 'Loved')]; log([(v.t, v.b) for v in row]); crashes('first page')
    for t in ('Biggest', 'Biggest', 'Videos', 'All', 'Order'): go(t); shot('photos ' + t); crashes(t)
    back(); go('Recent'); shot('recent'); back(); home('Albums'); shot('albums'); down(); shot('albums 2'); crashes('albums')
    home('Tools'); shot('tools'); l = views(); a = find('Notes and lists', l); b = find('Send and receive', l); f = find('Files and PDF', l); check('notes stand first in Tools', a and b and f and a.y < b.y and abs(b.y - f.y) < 60, [(v.name, v.b) for v in (a, b, f) if v]); down(); shot('tools 2')
    home('Photos'); up(3)
    # a picture
    v = next((x for x in views() if x.name.startswith('Photo IMG')), None); tap(v.x, v.y) if v else None; time.sleep(3); shot('viewer'); log(words()[:30]); sh('input swipe 1200 1500 200 1500 200'); time.sleep(1.5); shot('viewer next'); crashes('viewer')
    if go('More', must=False): shot('viewer more'); back()
    if go('Delete', must=False): shot('delete asks'); log('delete', words()[-8:]); back()
    home(); crashes('delete'); v = next((x for x in views() if x.name.startswith('Photo IMG')), None); sh(f'input swipe {v.x} {v.y} {v.x + 1} {v.y} 900') if v else None; time.sleep(1.5); shot('hold selects'); log(words()[:25]); back(); home()
    go('Search'); time.sleep(1); sh('input text Friday'); time.sleep(4); shot('search'); log(words()[:20]); crashes('search'); home()
    go('Settings'); shot('settings'); log(words()[:60]); down(); shot('settings 2'); down(); shot('settings 3'); down(2); shot('settings end'); check('credit at the end of Settings', any('Syed MD Shad' in w for w in words())); crashes('settings'); home()
    home('Tools'); up(2); go('Notes and lists'); shot('notes'); log(words()[:20])
    if go('New list', must=False) or go('List', must=False) or go('New', must=False): time.sleep(1); shot('new list'); sh('input text Rice'); time.sleep(1); shot('list text'); log(words()[:20])
    crashes('notes'); home()
    time.sleep(2); sh('cmd uimode night yes'); time.sleep(3); shot('dark'); sh('cmd uimode night no'); time.sleep(2); sh('settings put system accelerometer_rotation 0; settings put system user_rotation 1'); time.sleep(4); shot('landscape'); crashes('landscape'); sh('settings put system user_rotation 0'); time.sleep(3); crashes('turning')

def tools():
    fresh(); names = ['Notes and lists', 'Send and receive', 'Files and PDF', 'Edit a photo', 'Video studio', 'Collage', 'Auto wallpaper', 'Make videos smaller', 'Audio editor', 'Music', 'Scan text and codes', 'Clean up', 'Electricity', 'Capture', 'Clean voice', 'Paper printer']
    for n in names:
        home('Tools'); up(2)
        if not go(n, 3.5, scroll=3): continue
        shot(n); log(n, words()[:40]); crashes(n)
        if n in ('Edit a photo', 'Video studio', 'Collage', 'Make videos smaller', 'Audio editor', 'Clean voice', 'Paper printer'):
            if n in ('Clean voice', 'Paper printer'): v = [x for x in views() if x.t.startswith('Choose') or x.t.startswith('Pick') or 'voice' == x.t.lower()]; (tap(v[0].x, v[0].y) if v else None); time.sleep(3); shot(n + ' choose'); log(words()[:30])
            tap(200, 900); time.sleep(3); shot(n + ' 2'); log(words()[:40]); crashes(n + ' 2')
        else: down(); shot(n + ' 2')
        crashes(n)
    home('Tools')

def near():
    fresh(); home('Tools'); go('Send and receive', 3); shot('page'); l = views(); s = [v for v in l if 'Switch' in v.c or v.d.lower() in ('receive', 'off', 'on')]; r = find('Receive', l); log([(v.c, v.name, v.b) for v in l if v.name or 'Switch' in v.c][:30])
    tap(1300, r.y + 25 if r else 1400); time.sleep(4); shot('receive on'); w = words(); log(w); link = next((x for x in w if re.fullmatch(r'\d+\.\d+\.\d+\.\d+:\d+', x)), None); code = next((x.split()[-1] for x in w if x.startswith('Code  ')), None); crashes('receive')
    if not check('receiving shows an address and a code', link and code, w[:30]): return
    img = open('things/DCIM/Camera/IMG_000.jpg', 'rb').read(); size = len(img); s = hashlib.sha256(img).hexdigest()
    a = http(link, 'GET', '/'); check('the page for a browser', '200' in a[:20] and '<' in a, a[:200]); a = http(link, 'GET', '/info?k=0000'); check('a wrong code is refused', 'not right' in a, a); log(http(link, 'GET', f'/info?k={code}')); j = http(link, 'POST', f'/new?k={code}&name=arrived.jpg&size={size}&time=0&from=test'); log(j); m = re.search(r'"u":"(\w+)"', j)
    if check('a file may start', m, j):
        log('piece', http(link, 'POST', f'/piece?k={code}&u={m[1]}&c=0&sum={s}', img)); log('end', http(link, 'POST', f'/end?k={code}&u={m[1]}')); time.sleep(3); shot('arrived'); f = sh("find /sdcard/ -name 'arrived*'"); log(f); check('the file is on the phone', 'arrived' in f); check('and whole', s in sh(f"sha256sum '{f.splitlines()[0]}'") if f else False)
    # as another phone with Gallery sends it: the owner is asked
    import threading; r = []; q = f'POST /nearby?from=Other%20phone&fid=abc&n=1&total={size}&name=second.jpg HTTP/1.1\r\nHost: {link}\r\nContent-Length: {size}\r\nConnection: close\r\n\r\n'.encode() + img; open('/tmp/q2', 'wb').write(q); adb('push', '/tmp/q2', '/data/local/tmp/q2'); h = threading.Thread(target=lambda: r.append(sh(f'(cat /data/local/tmp/q2; sleep 40) | nc -w 45 {link.replace(":", " ")} | head -c 600', 80))); h.start()
    ok = seen('wants to send you', 12); shot('asks'); check('the owner is asked', ok); log(words()[-14:]); go('Accept', 4, must=False) or go('Take', 4, must=False) or go('Receive', 4); h.join(80); a = r[0] if r else 'no answer'
    check('a phone sends', '"ok":true' in a and s in a, a); shot('second'); crashes('near'); home('Tools'); go('Send and receive', 3); go('Photos and videos', 4); shot('choose pictures'); log(words()[:20]); tap(200, 900); time.sleep(1); shot('chosen'); log(words()[:20]); crashes('send')
    (go('Send', 4, must=False) or go('Next', 4, must=False) or go('Done', 4, must=False)); shot('sending'); log(words()[:25]); crashes('sending')

def new(d='/sdcard/'): return [x for x in sh(f"find {d} -newer /data/local/tmp/mark -type f -not -path '*/Android/*' -not -path '*/.Gallery*' 2>/dev/null").split('\n') if x.strip()]
def mark(): sh('touch /data/local/tmp/mark'); time.sleep(1.1)
def cell(n): 
    # the picture with this number in a page of pictures
    l = [v for v in views() if v.name.startswith(('Photo ', 'Video ')) and v.b[3] - v.b[1] > 150]; 
    if len(l) > n: tap(l[n].x, l[n].y); NAV[0] = False; time.sleep(0.8); return True
    log('no picture', n, len(l)); return False
def step(n): shot(n); log(n, words()[:45]); crashes(n)
def swipe():
    fresh(); home('Photos'); up(2); cell(3); time.sleep(8); W = lambda: next((w for w in words() if ' of ' in w), '')[-8:]; log('at', W())
    for ms in (900, 600, 350, 200, 120, 80): sh(f'input swipe 1150 1500 250 1500 {ms}'); time.sleep(5); log('input', ms, W())
    def hand(steps, hold): 
        c = 'input motionevent DOWN 1150 1500; ' + ''.join(f'input motionevent MOVE {1150 - 900 * k // steps} 1500; ' for k in range(1, steps + 1)); sh(c); time.sleep(hold); shot(f'mid {steps}'); sh('input motionevent UP 250 1500'); time.sleep(4); log('by hand', steps, W())
    hand(6, 1); hand(12, 1)
    for d in (0.1, 0.3, 0.8): u().swipe(1150, 1500, 250, 1500, d); time.sleep(4); log('u2', d, W())
    sh('settings put global animator_duration_scale 1; settings put global transition_animation_scale 1; settings put global window_animation_scale 1'); time.sleep(1)
    for ms in (600, 350, 200): sh(f'input swipe 1150 1500 250 1500 {ms}'); time.sleep(5); log('with animations', ms, W())
    # the pager of the camera page and of a plain list, to compare
    back(); time.sleep(2); sh('input swipe 700 2100 700 900 350'); time.sleep(2); shot('list')

def rest():
    fresh(); home('Photos'); up(2); cell(3); time.sleep(3); W = lambda: next((w for w in words() if ' of ' in w), ''); log('at', W())
    for ms in (350, 200, 120, 80): sh(f'input swipe 1150 1500 250 1500 {ms}'); time.sleep(1.8); log('after a swipe of', ms, W())
    check('a swipe shows the next picture', ' 4 of' not in W(), W()); shot('swiped'); go('More', 2.5); step('viewer more'); back(); go('Details', 3); step('details'); back(); home()
    # themes
    go('Settings', 3); go('Appearance', 3); step('looks'); down(); step('looks 2'); (go('Bangladesh', 4, scroll=4)); step('bangladesh'); home(); shot('bangladesh photos'); home('Tools'); shot('bangladesh tools'); home('Albums'); shot('bangladesh albums')
    # private: a PIN, hide one, take it back
    home('Albums'); go('Private', 4); step('private'); 
    for k in range(2):
        for x in '2580': go(x, 0.6, must=False)
        go('Continue', 3, must=False) or go('Save', 3, must=False); log(f'pin {k}', words()[:20]); crashes('pin')
    step('private open'); home('Photos'); up(2); v = next((x for x in views() if x.name.startswith('Photo IMG')), None); n = v.name.split()[-1]; sh(f'input swipe {v.x} {v.y} {v.x} {v.y} 900'); time.sleep(1.5); NAV[0] = False; go('More', 2.5); step('hide menu'); go('Hide in Private', 3, must=False) or go('Hide', 3, must=False, part=True) or go('Move to Private', 3, must=False); step('hide asks'); l = [v for v in views() if v.name and v.p == PKG]; log([v.name for v in l][-3:]); tap(l[-1].x, l[-1].y); time.sleep(3); v = next((x for x in views() if x.t == 'Private' and x.y > 2000), None); (tap(v.x, v.y) if v else None); time.sleep(5); step('hidden'); log(sh("ls -la '/sdcard/.SYED Gallery Private' | head")); check('the picture left the gallery', n not in ' '.join(sh('ls /sdcard/DCIM/Camera').split()) , n); check('and is in the private folder', n in sh("find '/sdcard/.SYED Gallery Private' -type f"), sh("find '/sdcard/.SYED Gallery Private' -type f"))
    home(); home('Albums'); go('Private', 4); [go(x, 0.6, must=False) for x in '2580']; go('Continue', 3, must=False); log('private with one', words()[:20])
    home()

def work():
    fresh(); T = lambda n, w=3.5: (home('Tools'), up(2), go(n, w, scroll=3))
    T('Edit a photo'); cell(1); time.sleep(6); step('editor'); go('Filters', 3); step('filters'); cells = [v for v in views() if v.y > 2300]; log([(v.name, v.b) for v in cells][:12]); go('Enhance', 2, must=False); go('Strong', 4, must=False); step('strong'); mark(); go('Save', 3); step('save asks'); go('Save as a copy', 6, must=False) or go('As a copy', 6, must=False) or go('Save a copy', 6, must=False) or go('Copy', 6, must=False); step('saved'); check('the edited photo is saved', new(), new()); home()
    T('Collage'); [cell(k) for k in (0, 1, 3)]; go('Done', 6); step('collage'); mark(); go('Save', 7); step('collage saved'); check('the collage is saved', new(), new()); home()
    T('Video studio'); go('Video VID_1.mp4', 1); go('Done', 9); step('studio'); mark(); go('Save', 4, must=False) or go('Export', 4, must=False); step('studio save'); go('720p', 4); step('studio saving'); time.sleep(50); step('studio saved'); check('the film is saved', any('.mp4' in x for x in new()), new()); home()
    T('Make videos smaller'); go('Choose videos', 4); step('choose a video'); go('Video VID_1.mp4', 2, must=False) or cell(0); go('Done', 4, must=False); step('smaller'); mark(); go('Compress 1 video', 4, scroll=2); time.sleep(40); step('smaller done'); check('a smaller video is saved', any('.mp4' in x for x in new()), new()); home()
    T('Clean voice'); mark(); go('A sound', 5); step('choose a sound'); go('voice', 5, must=False) or go('voice.m4a', 5, must=False); time.sleep(20); step('clean voice done'); f = new(); check('a clean sound is saved', any(x.endswith('.m4a') for x in f), f)
    for x in f[:2]: adb('pull', x, OUT + '/')
    home(); T('Paper printer'); step('printer'); 
    T('Files and PDF'); go('paper.pdf', 6); step('pdf open'); back(); go('list.txt', 5); step('text open'); back(); v = [x for x in views() if x.name == 'More']; (tap(v[-1].x, v[-1].y) if v else None); time.sleep(2); step('pdf more'); go('Print', 6, must=False); step('print'); back(2); home()
    T('Scan text and codes', 5); go('From gallery', 4); go('Photo code.jpg', 6, must=False) or cell(2); step('scan from gallery'); check('the code is read', any('example.com' in w for w in words())); home()
    T('Notes and lists'); go('New', 3); step('new note'); go('List', 3, must=False) or go('Shopping list', 3, must=False) or go('New list', 3, must=False); step('list'); sh('input text Bazar'); sh('input keyevent 66'); sh('input text Rice'); time.sleep(1); step('rice'); sh('input keyevent 66'); sh('input text Oil'); time.sleep(1); step('list written'); back(2); step('notes with one'); check('the list is kept', any('Bazar' in w for w in words())); home()
    # delete asks twice, the bin gives it back
    home('Photos'); up(3); n = [v.name for v in views() if v.name.startswith('Photo ')][0]; log(n); go(n, 4); go('Delete', 2.5); step('delete once'); go('Delete', 2.5, must=False) or go('Move to bin', 2.5, must=False); step('delete twice'); w = words(); check('it asks a second time', any('sure' in x.lower() for x in w), w[-8:]); go('Move to bin', 5); step('deleted'); home('Albums'); go('Bin', 3); step('bin'); check('it is in the bin', any(n.split()[-1] in x or x.startswith(('Photo ', '1 ')) for x in words())); cell(0); time.sleep(2); step('bin open'); go('Restore', 3, must=False) or go('Bring back', 3, must=False); step('restored'); home()
    # people
    home('Albums'); go('People', 4, scroll=1); step('people'); home()
    home('Photos'); v = next((x for x in views() if x.name.startswith('Photo IMG')), None); sh(f'input swipe {v.x} {v.y} {v.x} {v.y} 900'); time.sleep(1); step('selected'); log(words()[:12]); check('holding selects', any('1 ' in w and ('chosen' in w or 'selected' in w) for w in words()), words()[:12]); go('More', 2, must=False); step('selected more')

def capture():
    fresh(); home('Tools'); go('Capture', 3, scroll=3); shot('page'); down(); shot('page 2'); up(2)
    def files(): return set(sh("find /sdcard/ -newer /data/local/tmp/mark -type f \\( -name '*.mp4' -o -name '*.m4a' -o -name '*.png' -o -name '*.aac' \\) 2>/dev/null").split('\n')) - {''}
    sh('touch /data/local/tmp/mark'); time.sleep(1); go('Audio', 3, first=True); (go('While using the app', 3, must=False), go('Allow', 5, must=False)); time.sleep(5); shot('audio on'); log(words()[:12]); go('Stop and save', 4); shot('audio saved'); f = files(); check('a sound was saved', any(x.endswith('.m4a') for x in f), f); crashes('audio')
    up(2); go('Video', 9, first=True); shot('video on'); log(words()[:12]); go('Stop and save', 6); shot('video saved'); g = files() - f; check('a video was saved', any(x.endswith('.mp4') for x in g), g); crashes('video')
    for x in g | f: adb('pull', x, f'{OUT}/'); log(subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'stream=codec_name,width,height,duration', '-of', 'csv', f'{OUT}/' + os.path.basename(x)], capture_output=True, text=True).stdout.replace('\n', ' / ') if x.strip() else '')
    up(2); go('3 times', scroll=2); shot('power 3'); w = words(); log(w[-30:])
    # the helper; from here on without the reader of the screen, because Android stops helpers while that runs
    u().stop_uiautomator() if hasattr(u(), 'stop_uiautomator') else None; sh('am force-stop com.github.uiautomator'); sh('pkill -f uiautomator; pkill -f u2.jar'); sh(f'settings put secure enabled_accessibility_services {PKG}/{PKG}.CaptureTouch; settings put secure accessibility_enabled 1'); time.sleep(3)
    sh('input keyevent 3'); time.sleep(2); s = sh('dumpsys accessibility | grep -i -A3 "Bound services"'); log(s[:400]); check('the helper runs', 'Capture' in s, s[:300]); log(sh('dumpsys display | grep -o "DisplayCutout{[^}]*}" | head -1'))
    a = files(); tap(720, 40); time.sleep(5); shot('after one touch'); b = files() - a; check('one touch makes a screenshot', any(x.endswith('.png') for x in b), b)
    a = files(); quick('Tap(720,40,30)', 'UserWait(90)', 'Tap(720,40,30)'); time.sleep(6); shot('after two touches'); log(sh('dumpsys window | grep -E "mCurrentFocus|mFocusedApp|topFullscreen|mStatusBar.*isVisible" | head -6; dumpsys activity activities | grep topResumed; dumpsys statusbar | grep -iE "disable1|mSystemUiVis|appearance" | head -5')); s = sh(f'dumpsys activity services {PKG} | grep -c "CaptureService"'); log('service', s); quick('Tap(720,40,30)', 'UserWait(90)', 'Tap(720,40,30)'); time.sleep(4); b = files() - a; check('two touches make a sound', any(x.endswith('.m4a') for x in b), b); crashes('two touches')
    a = files(); sh('input swipe 720 40 720 40 900'); time.sleep(8); shot('after holding'); log(sh('dumpsys window | grep -E "mCurrentFocus|mFocusedApp|topFullscreen|mStatusBar.*isVisible" | head -6; dumpsys activity activities | grep topResumed; dumpsys statusbar | grep -iE "disable1|mSystemUiVis|appearance" | head -5')); sh('input swipe 720 40 720 40 900'); time.sleep(5); b = files() - a; check('holding makes a video', any(x.endswith('.mp4') for x in b), b); crashes('holding')
    a = files(); sh('input swipe 720 20 720 1400 200'); time.sleep(2); shot('pulled down'); back()
    sh('settings put secure lockscreen.disabled 1; locksettings set-disabled true'); sh('input keyevent 26; sleep 0.3; input keyevent 26; sleep 0.3; input keyevent 26'); time.sleep(8); shot('after power'); log(sh(f'dumpsys activity services {PKG} | grep "ServiceRecord"')); sh('input keyevent 26; sleep 0.3; input keyevent 26; sleep 0.3; input keyevent 26'); time.sleep(6); b = files() - a; check('three presses make a video', any(x.endswith('.mp4') for x in b), b); crashes('power')
    # with the screen off
    sh('input keyevent 224; wm dismiss-keyguard'); sh(f'settings put secure enabled_accessibility_services ""'); time.sleep(1); U[0] = None; opened(4); home('Tools'); go('Electricity', 3, scroll=3); shot('electricity'); go('Make one now', 45); shot('electricity made'); w = words(); log(w); f = sh("ls -la /sdcard/Pictures/Electricity"); check('a picture of the balance', '.jpg' in f, f + str(w[:12])); crashes('electricity')
    x = re.findall(r'\S+\.jpg', f); 
    if x: adb('pull', '/sdcard/Pictures/Electricity/' + x[-1], f'{OUT}/balance.jpg')
    log(subprocess.run('curl -s -m 25 -o /dev/null -w "%{http_code} %{time_total}" https://customer.nesco.gov.bd/pre/panel', shell=True, capture_output=True, text=True).stdout); sw = find('Every day by itself')
    if sw: tap(1300, sw.y + 30); time.sleep(2); shot('electricity on'); log(sh(f'dumpsys jobscheduler | grep -A12 "{PKG}/.PowerJob" | head -30'))

def keep():
    push(); old = 'apk/v68.apk'; check('the older version 1.0.68', install(old)); opened(10); shot('old'); home('Tools'); go('Notes and lists', 3); shot('old notes'); log(words()[:20]); home('Albums'); shot('old albums'); go('Settings', 3, must=False); shot('old settings')
    sh('dumpsys battery set ac 1; dumpsys battery set level 100'); time.sleep(20); check('the new version goes over it', install('apk/SyedGallery.apk')); log(sh(f'dumpsys package {PKG} | grep versionCode')); opened(10); shot('new'); crashes('after the update'); home('Tools'); shot('new tools')
    # reading everything, then remove and install again
    def db(q): return sh(f"ls -la '/sdcard/.Gallery Backup' 2>/dev/null")
    home(); go('Settings', 3); log(words()[:70]); found = False
    for k in range(6):
        v = next((x for x in views() if re.search(r'read (everything|all|now)|start reading|scan (now|all|everything)', x.name.lower())), None)
        if v: log('found', v.name); tap(v.x, v.y); found = True; time.sleep(3); shot('reading'); break
        if go('Search inside photos', 2, must=False) or go('Text in pictures', 2, must=False): shot('text page'); log(words()[:40])
        down()
    for k in range(30):
        s = db(''); log('backup', re.sub(r'\s+', ' ', s)[-300:])
        if 'info.json' in s: break
        time.sleep(12)
    check('the hidden backup is there', 'info.json' in s, s); log(sh("cat '/sdcard/.Gallery Backup/info.json'")); log(sh("cat '/sdcard/.Gallery Backup/settings.json'")[:600]); 
    for k in range(20):
        if '"done":75' in sh("cat '/sdcard/.Gallery Backup/info.json'"): break
        time.sleep(10)
    check('all 75 are in the backup', '"done":75' in sh("cat '/sdcard/.Gallery Backup/info.json'"), sh("cat '/sdcard/.Gallery Backup/info.json'")); shot('before removing'); was = sh("cat '/sdcard/.Gallery Backup/info.json'")
    log(adb('uninstall', PKG)); sh('logcat -c'); check('install again', install('apk/SyedGallery.apk')); opened(5); shot('coming back'); time.sleep(8); shot('again'); log(words()[:20]); time.sleep(25); s = adb('logcat', '-d', '-s', 'SyedGallery', 'PhotoSearch'); log(s[-1500:]); shot('again 2'); home(); go('Search', 2); sh('input text Friday'); time.sleep(5); shot('search after coming back'); w = words(); log(w[:20]); log(was, sh("cat '/sdcard/.Gallery Backup/info.json'")); crashes('coming back')

def update():
    check('1.0.76 as it is on his phone', install('apk/v76.apk')); push(); opened(9); log(sh(f'dumpsys package {PKG} | grep versionName')); shot('start'); l = words(); offered = any('is ready' in w for w in l); log('offered by itself', offered, l[:12])
    if not offered: home(); go('Settings', 3); go('Update', 6, scroll=5)
    shot('offer'); log(words()[-10:]); go('Update', 4); shot('allow'); log(words()[-10:])
    if go('Open settings', 4, must=False): shot('settings page'); log(words()[:20]); v = next((x for x in views() if 'Switch' in x.c), None) or find('Allow from this source'); (tap(v.x, v.y) if v else None); time.sleep(2); back(1, 3)
    for k in range(40):
        s = sh(f'dumpsys package {PKG} | grep versionName'); 
        if k % 4 == 0: shot(f'getting {k}'); log(s, words()[-6:])
        if '1.0.76' not in s and 'versionName' in s: break
        if find('Update') and k > 3 and find('Cancel'): shot('phone asks'); go('Update', 3, must=False)
        time.sleep(5)
    check('it brought itself up to date', '1.0.76' not in s and 'versionName' in s, s); time.sleep(4); shot('after'); opened(6); shot('opened again'); home(); crashes('update')

def camera():
    fresh(); sh('mkdir -p /data/local/tmp/q'); log(adb('emu', 'virtualscene-image', 'wall', os.path.abspath('/tmp/qr.png'))); log(adb('emu', 'virtualscene-image', 'table', os.path.abspath('/tmp/qr.png'))); home(); l = views(); v = find('Camera', l); (tap(v.x, v.y) if v else tap(1240, 2850)); time.sleep(8); shot('camera'); log(words()[:50]); crashes('camera'); sh('touch /data/local/tmp/mark'); new = lambda: sh("find /sdcard/DCIM/ -newer /data/local/tmp/mark -type f 2>/dev/null")
    for t in ('Take the picture',):
        v = find(t)
        if v and v.d: tap(v.x, v.y); break
    else: tap(720, 2700)
    time.sleep(7); shot('taken'); check('a photo was saved', '.jpg' in new() or '.heic' in new(), new())
    w = [x for x in views() if x.name]; log([(x.name, x.b) for x in w][:60])
    for t in ('Read', 'Portrait', 'Pro', 'Night', 'Looks', 'Filters', 'Video', 'Photo', 'Find codes and text by itself', 'Default', 'Turn the camera around', 'MP'):
        v = find(t, part=(t == 'MP'))
        if v: tap(v.x, v.y); time.sleep(3.5); shot('cam ' + t); log(t, words()[:40]); crashes('cam ' + t); (back() if t == 'MP' else None)
        if not sh('dumpsys activity activities | grep -m1 topResumed').count('CameraActivity'): opened(3); home(); v = find('Camera'); (tap(v.x, v.y) if v else tap(1240, 2850)); time.sleep(5)
    back(); time.sleep(2); crashes('leaving the camera'); shot('after camera')

def monkey():
    fresh(); sh('settings put global policy_control immersive.full=*')
    for s in (4, 7, 8, 9, 4):
        r = sh(f'monkey -p {PKG} -s {s * 17} --throttle 90 --pct-syskeys 0 --pct-flip 0 --pct-appswitch 3 --pct-trackball 0 --ignore-security-exceptions 1800 2>&1 | tail -4', 400); log(s, r[-260:].replace('\n', ' ')); crashes(f'wild touches {s}'); shot(f'after {s}'); sh(f'am force-stop {PKG}'); sh('settings put system user_rotation 0'); opened(4)

def soft():
    # the real 1.7 with an older theme first, then the new one over it
    sh('settings put global animator_duration_scale 1')
    push(); check('install 1.7', install('apk/v132.apk')); opened(9); home(); go('Settings', 3); go('Appearance', 3); go('Bangladesh', 4, scroll=3); home(); shot('before 1.7 bangladesh')
    check('update to the new one', install('apk/SyedGallery.apk')); opened(9); home(); shot('photos soft dark'); crashes('first start')
    home('Albums'); shot('albums'); home('Tools'); shot('tools'); down(); shot('tools 2'); crashes('tools')
    def held(n, x, y, x2=None, y2=None, ms=2600, wait=1.3):
        p = subprocess.Popen(['adb', 'shell', f'input swipe {x} {y} {x2 or x} {y2 or y} {ms}']); time.sleep(wait); shot(n); p.wait(); time.sleep(1.2)
    def speed(n):
        home('Photos'); up(2); sh(f'dumpsys gfxinfo {PKG} reset'); [sh('input swipe 700 2300 700 700 250') for _ in range(6)]; time.sleep(1); log(n, re.findall(r'(Total frames rendered: \d+|Janky frames: [^\n]+|\d+th percentile: \S+)', sh(f'dumpsys gfxinfo {PKG}'))[:6]); up(4)
    speed('scroll soft'); home(); go('Settings', 3); shot('settings'); go('Appearance', 3); l = views(); check('all styles are there', all(find(t, l) for t in ('Soft', 'Soft glass', 'Glass', 'Bangladesh')), words()); shot('appearance')
    go('Soft glass', 4); shot('soft glass at rest'); v = find('Light'); held('glass on Light', v.x, v.y); shot('after Light'); home(); shot('photos glass light'); v = find('Albums'); held('glass on the bar', v.x, v.y, wait=0.9); home('Tools'); v = find('Files and PDF'); held('glass on a box', v.x, v.y, ms=420, wait=0.25); home()
    v = find('Camera'); held('glass on the camera', v.x, v.y, v.x + 400 if v.x < 900 else v.x - 500, v.y - 700, ms=3000, wait=0.7); home(); go('Settings', 3); go('Viewing and updates', 3); v = next((x for x in views() if x.c == 'android.widget.Switch'), None); held('glass on a switch', v.x, v.y) if v else None; shot('viewing'); back(); go('Appearance', 3); go('Dark', 4); home()
    speed('scroll soft glass'); v = find('Photos'); held('dark glass on the bar', v.x, v.y); go('Order', 3); shot('order sheet'); back(); home('Tools'); go('Music', 5); shot('music'); v = next((x for x in views() if x.y > 700 and re.search('mp3|Song|Track|m4a|ogg', x.name)), None); log(words()[:40]); (tap(v.x, v.y), time.sleep(4), shot('music bar'), go('Open the player', 4, must=False), shot('song'), go('Equalizer', 3, must=False), shot('equalizer'), back(), back()) if v else None; crashes('music')
    home('Tools'); go('Notes and lists', 3); shot('notes'); home(); home('Tools'); go('Capture', 3, scroll=2); shot('capture'); go('Where to touch', 3, scroll=1, must=False); shot('sliders'); home(); crashes('soft')
    sh(f'am force-stop {PKG}'); opened(6); shot('opened again'); home(); go('Settings', 3); check('the choice stayed', find('Soft glass') is not None, words()[:12]); go('Appearance', 3); go('Neon', 4, scroll=2); home(); shot('neon'); speed('scroll neon'); crashes('end of soft')

def v24():
    """2.4: which way is up in the grid, erasing on a real picture, the camera's filters, makeup and stickers, the camera pack, Studio"""
    from PIL import Image; import piexif, pillow_heif, skimage.data as D; pillow_heif.register_heif_opener(); d = '/tmp/v24'; os.makedirs(d, exist_ok=True)
    cat = Image.fromarray(D.chelsea()).resize((1350, 900)); flip = {1: None, 3: 180, 6: 90, 8: 270}
    def stored(o): return cat if o == 1 else cat.rotate(flip[o], expand=True)
    def small(im): im = im.copy(); im.thumbnail((320, 320)); b = io.BytesIO(); im.save(b, 'JPEG', quality=80); return b.getvalue()
    def jpg(n, im, o, th=None): im.save(f'{d}/{n}.jpg', quality=92, exif=piexif.dump({'0th': {piexif.ImageIFD.Orientation: o}, '1st': ({piexif.ImageIFD.Compression: 6} if th else {}), 'thumbnail': th}))
    for o in (3, 6, 8): jpg(f'a-plain-turn{o}', stored(o), o); jpg(f'b-own-small-turn{o}', stored(o), o, small(stored(o))); jpg(f'c-small-already-up-turn{o}', stored(o), o, small(cat)); jpg(f'd-turned-by-an-app-old-small{o}', cat, 1, small(stored(o)))
    jpg('e-nothing', cat, 1)
    for o in (3, 6, 8): stored(o).save(f'{d}/f-heic-turn{o}.heic', quality=85, exif=piexif.dump({'0th': {piexif.ImageIFD.Orientation: o}}))
    sh('mkdir -p /sdcard/Pictures/Turns /sdcard/Pictures/Rub'); adb('push', d + '/.', '/sdcard/Pictures/Turns/'); Image.fromarray(D.coffee()).resize((2400, 1600), Image.LANCZOS).save('/tmp/coffee.jpg', quality=93); adb('push', '/tmp/coffee.jpg', '/sdcard/Pictures/Rub/coffee.jpg')
    face = Image.open('emu/v24/face.webp').convert('RGB').crop((60, 100, 540, 640)).resize((960, 1080)); face.save('/tmp/face.png'); log(adb('emu', 'virtualscene-image', 'wall', '/tmp/face.png')); log(adb('emu', 'virtualscene-image', 'table', '/tmp/face.png'))
    sh('content call --uri content://media --method scan_volume --arg external_primary', 120); time.sleep(3)
    def turns(n): home('Albums'); go('Turns', 5, scroll=4); shot(n); down(); shot(n + ' 2')
    check('install 2.3', install('apk/v167.apk')); opened(9); turns('turns before'); check('update', install('apk/SyedGallery.apk')); opened(9); turns('turns after'); crashes('turns')
    # erase: a spot on the table, then the spoon
    home('Tools'); go('Studio', 4, scroll=3); shot('studio'); home('Tools'); go('Erase', 4, scroll=2); shot('pick'); log(words()[:40]); v = find('coffee.jpg') or find('coffee', part=True)
    if v: tap(v.x, v.y)
    else: go('Rub', 3, must=False); shot('pick 2'); l = [x for x in views() if x.b[2] - x.b[0] > 250 and x.y > 500]; tap(l[0].x, l[0].y) if l else None
    time.sleep(5); shot('erase'); go('Download, 93 MB', 5, must=False)
    for k in range(40):
        if find('Rub over what should go', part=True): break
        time.sleep(4)
    v = find('Rub over what should go'); shot('ready'); log(words()[:20]); sh('input swipe 330 1330 420 1340 500'); sh('input swipe 420 1360 330 1355 500'); shot('rubbed'); go('Erase', 2); 
    for k in range(110):
        time.sleep(4)
        if not find('Erasing', part=True): break
    shot('erased'); sh('input swipe 760 1240 1130 1500 700'); sh('input swipe 1130 1520 760 1270 700'); shot('rubbed 2'); go('Erase', 2)
    for k in range(110):
        time.sleep(4)
        if not find('Erasing', part=True): break
    shot('erased 2'); crashes('erase'); go('Save', 4, must=False); shot('save question'); sh(f'am force-stop {PKG}')
    f = sh("ls -t /sdcard/Pictures/Rub | head -3"); log(f)

def v24cam():
    """a drawn face in front of the camera: beauty, makeup, stickers live and in the photo; the camera pack"""
    from PIL import Image
    fresh(things=False); home(); v = find('Camera'); tap(v.x, v.y) if v else tap(1240, 2850); time.sleep(12); shot('camera')
    NAV[0] = False
    def photo(n):
        go('Take the picture', 14); f = sh('ls -t /sdcard/DCIM/Camera | head -1').strip(); b = adb('exec-out', 'cat', f'/sdcard/DCIM/Camera/{f}', raw=True)
        if len(b) < 9000: return check('photo ' + n, False, f)
        im = Image.open(io.BytesIO(b)).convert('RGB'); im.thumbnail((900, 1200)); im.save(f'{OUT}/photo-{n}.jpg', quality=88); log('photo', n, f)
    photo('plain'); go('Beauty', 4); go('Under eyes', 1, must=False); go('Face', 3); go('Slim', 4); go('Eyes', 3); go('Bigger', 4); shot('slim and bigger'); photo('slim-bigger'); go('Reset this page', 2)
    go('Makeup', 4); go('Lips', 3); go('Red', 4); go('Eye color', 3); go('Gold', 3); go('Liner', 3); go('Wing', 4); time.sleep(6); shot('makeup live'); photo('makeup'); go('Stickers', 4); go('Bunny', 8); shot('bunny live'); photo('bunny')
    sh('input swipe 700 1620 700 900 700'); time.sleep(4); shot('all stickers'); check('all stickers opens', seen('Get the other 45 at once'), words()[:30]); go('Get the other 45 at once', 6, must=False); shot('pack'); go('Download', 15, must=False); shot('pack after'); check('the pack came', seen('On this phone'), words()[:30]); back(1, 5); shot('camera with the pack'); go('Glasses', 4); go('Sunglasses', 9); shot('sunglasses'); photo('sunglasses'); crashes('faces')
    back(1, 3); back(1, 3); shot('closed'); sh('input swipe 900 900 250 900 200'); time.sleep(4); shot('next filter'); crashes('camera')

def v24chips():
    """the groups on the big sheet of the camera"""
    from PIL import Image, ImageOps
    fresh(things=False); home(); v = find('Camera'); tap(v.x, v.y) if v else tap(1240, 2850); time.sleep(12); NAV[0] = False
    go('Stickers', 5); sh('input swipe 700 1620 700 900 700'); time.sleep(4)
    for k in range(2):
        for n, w in (('Glasses', 'Sunglasses'), ('Eid', 'Crescent band'), ('Hot', 'Bunny')):
            x = find(n); log(n, x and x.b); go(n, 5); check(f'{n} opens {k}', seen(w), [t for t in words() if t not in ('Close', 'Flash')][5:30]); shot(f'{n} {k}')
        if not k: go('Get the other', 6, part=True); go('Download', 14); back(1, 12)
    go('Glasses', 5); go('Sunglasses', 9); shot('sunglasses'); back(1, 4); go('Take the picture', 14)
    f = sh('ls -t /sdcard/DCIM/Camera | head -1').strip(); b = adb('exec-out', 'cat', f'/sdcard/DCIM/Camera/{f}', raw=True); im = ImageOps.exif_transpose(Image.open(io.BytesIO(b))).convert('RGB'); im.thumbnail((900, 1200)); im.save(f'{OUT}/photo-sunglasses.jpg', quality=88); crashes('chips')

try:
    sh('settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global animator_duration_scale 0; settings put secure immersive_mode_confirmations confirmed; svc power stayon true; settings put global hide_error_dialogs 1; locksettings set-disabled true; settings put global verifier_verify_adb_installs 0'); log(sh('wm size; wm density; getprop ro.product.cpu.abilist')); sh('input keyevent 82'); time.sleep(25); sh('input keyevent 3')
    globals()[PART]()
except Exception: log('FAIL the test itself broke'); RES.write(traceback.format_exc()); shot('broke')
finally: finish()
