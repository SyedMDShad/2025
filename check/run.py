"""Opens the real APK on an emulator: update over the last release, alerts, background check, widget, back, offline."""
import re, subprocess, sys, time
import uiautomator2 as u2
PKG = 'com.saad.systoolsapp'; ACT = PKG + '/com.saad.systools.MainActivity'; bad = []; log = open('out/result.txt', 'w')
def adb(*a): return subprocess.run(['adb', *a], capture_output=True, text=True, timeout=120).stdout
def sh(c): return adb('shell', c)
def ok(name, good, info=''):
    line = f"{'PASS' if good else 'FAIL'} {name} {info}"; print(line, flush=True); log.write(line + '\n'); log.flush()
    if not good: bad.append(name)
def note(x): print('note', x, flush=True); log.write(f'note {x}\n'); log.flush()
d = None
def words():
    x = d.dump_hierarchy(); return [w for p in re.findall(r'text="([^"]*)"[^>]*content-desc="([^"]*)"', x) for w in p if w]
def wait(text, sec=40):
    end = time.time() + sec
    while time.time() < end:
        w = words()
        if any(text in x for x in w): return w
        time.sleep(1.5)
    return None
def shot(n): d.screenshot().convert('RGB').resize((540, 1170)).save(f'out/{n}.jpg', quality=82)
def front(): return PKG in sh('dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity"')
def tap(text):
    for i in range(4): # the page can redraw a button in the moment of the tap
        try:
            e = d(text=text)
            if not e.exists: e = d(textContains=text)
            if e.exists: e.click(); time.sleep(1.5); return True
            return False
        except Exception as x: note('tap again: ' + repr(x)[:80]); time.sleep(1)
    return False
def settings():
    for i in range(3):
        for e in (d(text='Settings', className='android.widget.Button'), d(description='Settings'), d(text='Settings')):
            if e.exists: e.click(); time.sleep(1.5); break
        if any(x == 'Appearance' for x in words()): return True
        for j in range(4): d.swipe(540, 900, 540, 1900, .1)
        time.sleep(1)
    return False
def find(text):
    for i in range(12):
        try:
            e = d(text=text)
            if e.exists and 200 < e.info['bounds']['top'] < 2700: e.click(); time.sleep(1.5); return True
        except Exception as x: note('find again: ' + repr(x)[:80])
        d.swipe(540, 1900, 540, 1400, .2); time.sleep(.6)
    return False
def launch(): sh(f'am force-stop {PKG}'); sh(f'am start -W -n {ACT}'); time.sleep(3)
def crashed(): return re.findall(r'FATAL EXCEPTION.*(?:\n.*){0,12}', '\n'.join(l for l in adb('logcat', '-d', '-b', 'crash').splitlines()))

try:
    adb('wait-for-device'); sh('settings put global window_animation_scale 0'); d = u2.connect(); adb('logcat', '-c')
    note('install old: ' + adb('install', 'old.apk').strip()); launch()
    w = wait('My money', 90); shot('0-old'); ok('old version opens', bool(w), '' if w else ' | '.join(words())[:300])
    # change the money so that kept data can be seen after the update
    if d(text='313.00').exists: d(text='313.00').click(); time.sleep(1.5)
    e = d(className='android.widget.EditText')
    if e.exists: e.click(); e.clear_text(); e.set_text('250'); time.sleep(.5); d.press('back') if d.info.get('currentPackageName') != PKG else None; tap('Save'); time.sleep(2)
    changed = wait('250.00', 8) is not None; note(f'money changed to 250: {changed}')
    out = adb('install', '-r', 'SystemTools.apk'); ok('installs over the last release (same key)', 'Success' in out, out.strip())
    launch(); w = wait('Bitcoin'); ok('new version opens', bool(w)); time.sleep(8); w = words(); shot('1-trade'); note(' | '.join(w)[:500])
    if changed: ok('money kept after the update', any('250.00' in x for x in w))
    ok('tabs are there', all(any(t == x for x in w) for t in ('Trade', 'Coins', 'More')))
    # alerts
    ok('asks to turn on alerts', any('Turn on phone alerts' in x for x in w) or d(textContains='Turn on phone alerts').exists or bool(d(scrollable=True).scroll.to(text='Turn on phone alerts')))
    tap('Turn on phone alerts'); time.sleep(2)
    for t in ('Allow', 'ALLOW'):
        if d(text=t).exists: d(text=t).click(); time.sleep(2); break
    shot('2-battery-question')
    for t in ('Allow', 'ALLOW'):
        if d(text=t).exists: d(text=t).click(); time.sleep(2); break
    n = sh('dumpsys notification --noredact'); ok('first notification is shown', 'Alerts are on' in n)
    j = sh(f'dumpsys jobscheduler | grep -c {PKG}'); ok('background check is scheduled', int(j.strip() or 0) > 0)
    ok('still open after alerts', front()); ok('no crash', not crashed(), crashed()[:1])
    launch(); ok('opens again with alerts on', wait('Bitcoin') is not None)
    # screens and back
    for t in ('Coins', 'More'): tap(t); time.sleep(5); shot('3-' + t.lower())
    tap('Trade'); ok('settings open', settings()); shot('4-settings')
    d.press('back'); time.sleep(1.5); ok('back closes settings, not the app', front() and wait('My money', 6) is not None)
    if d(text='Bitcoin').exists: d(text='Bitcoin').click(); time.sleep(6); shot('5-coin'); ok('coin page opens', any('BTC / USDT' in x for x in words()))
    sh('input swipe 2 1500 700 1500 120'); time.sleep(2); ok('swipe back closes the coin page, not the app', front() and wait('My money', 6) is not None)
    d.press('back'); time.sleep(2); ok('back on the first screen leaves the app', not front())
    # background check
    adb('logcat', '-c'); note(sh(f'cmd jobscheduler run -f {PKG} 7').strip()); time.sleep(25)
    ok('background check does not crash', not crashed(), crashed()[:1])
    sh(f'am start -n {ACT}'); time.sleep(4); ok('settings open again', settings())
    find('Check when the app is closed'); time.sleep(1); w = words(); last = [x for x in w if 'Last check' in x]; shot('6-last-check'); ok('background check finished', bool(last) and 'not yet' not in last[0], last)
    # widget
    find('Home screen widget'); d.swipe(540, 1900, 540, 1500, .2); time.sleep(.6)
    ok('add widget button', find('Add the widget')); time.sleep(3); shot('7-widget-question')
    for t in ('Add to home screen', 'Add automatically', 'Add'):
        if d(text=t).exists and d(text=t).info.get('packageName') != PKG: d(text=t).click(); time.sleep(3); break
    d.press('home'); time.sleep(4); w = words(); shot('8-home'); ok('widget shows Bitcoin and answers', any(x.startswith('BTC ') for x in w) and any(x in ('NO', 'YES') for x in w), [x for x in w if x.startswith('BTC') or x in ('NO', 'YES')][:6])
    # no internet
    sh(f'am force-stop {PKG}'); sh('cmd connectivity airplane-mode enable'); sh('svc wifi disable; svc data disable'); time.sleep(5); sh(f'am start -W -n {ACT}')
    ok('opens without internet', wait('My money', 30) is not None); shot('9-offline'); sh('cmd connectivity airplane-mode disable'); sh('svc wifi enable; svc data enable')
    # first start ever without internet, then the internet comes back
    sh('cmd connectivity airplane-mode enable'); sh('svc wifi disable; svc data disable'); sh(f'pm clear {PKG}'); time.sleep(4); sh(f'am start -W -n {ACT}')
    ok('first start without internet says so', wait('No internet', 25) is not None); shot('10-no-internet')
    sh('cmd connectivity airplane-mode disable'); sh('svc wifi enable; svc data enable'); ok('opens by itself when the internet is back', wait('My money', 90) is not None); shot('11-back-online')
    ok('no crash in the whole run', not crashed(), crashed()[:1])
except Exception as e:
    ok('check finished', False, repr(e)[:300]); 
    try: shot('error')
    except Exception: pass
open('out/crash.txt', 'w').write('\n\n'.join(crashed())); note('failed: ' + ', '.join(bad) if bad else 'all good')
sys.exit(1 if bad else 0)
