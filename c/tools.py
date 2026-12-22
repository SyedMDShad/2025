install('apk/new.apk'); install('apk/torch-a.apk'); launch(); wait_dialog(); grant(); 
adb('push','apk/torch-b.apk','/sdcard/Download/torch.apk'); adb('push','apk/gps.jpg','/sdcard/Download/gps.jpg'); sh('am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/gps.jpg; cmd media_provider scan /sdcard/Download 2>/dev/null; content call --method scan_volume --uri content://media --arg external_primary'); sha=sh('sha256sum /sdcard/Download/gps.jpg').split()[0]; launch(); time.sleep(3)
def pickf(name):
    time.sleep(2)
    for i in range(3):
        ns=nodes()
        for a in ns:
            if name in a[0]+a[1]: d.click((a[2][0]+a[2][2])//2,(a[2][1]+a[2][3])//2); time.sleep(1.5); return True
        if i==0: d.press('back') if False else None
        if d(description='Show roots').exists: d(description='Show roots').click(); time.sleep(1); 
        if d(text='Downloads').exists: d(text='Downloads').click(); time.sleep(1.5)
    shot('picker'); return False
go('apk'); shot('apk start'); w=words(); b=[x for x in w if x.startswith('Choose')]; tap(b[0]) if b else log('note '+str(w)); ok('picked the APK',pickf('torch')); time.sleep(4); w=page('apk result',3,6)
t=' | '.join(w); ok('APK check names the app','Torch Pro' in t); ok('APK check sees another signature','Signed by someone else' in t); ok('APK check sees accessibility','accessibility' in t); ok('APK check finds 3 trackers','Google AdMob' in t and 'AppsFlyer' in t and 'Flurry' in t,[x for x in w if 'AdMob' in x or 'Flurry' in x or 'Apps' in x]); ok('APK check says High','Risk: High' in t,[x for x in w if x.startswith('Risk')])
go('leak')
def pw(p):
    if not d(className='android.widget.EditText').exists: return ''
    d(className='android.widget.EditText').click(); time.sleep(.5); sh(f"input text '{p}'"); time.sleep(.5); sh('input keyevent 111'); time.sleep(.5); go_=tap('Check',scroll=0); time.sleep(6); return ' | '.join(words())
r=pw('password123'); ok('a known leaked password is found','Leaked, seen' in r,re.findall(r'Leaked[^|]*',r)); r=pw('zQ7vRk2mX9wLp4TnB6cY'); ok('a random password is not','Not in the known leaks' in r,r[:160])
ok('password is nowhere on the phone','password123' not in sh(f'grep -rl password123 /data/data/{PKG} ; logcat -d | grep -v "input text" | grep password123'))
sh('screencap -p /sdcard/x.png')
go('photo'); tap('Choose photos'); ok('picked the photo',pickf('gps')); 
for x in ('Select','SELECT','Open','OPEN'):
    if d(text=x).exists: d(text=x).click(); break
time.sleep(4); shot('photo done'); w=words(); ok('says the place was found and removed',any('had a place inside' in x for x in w),[x for x in w if 'place' in x or 'clean' in x][:4]); tap('Save to gallery',scroll=1); time.sleep(3); ok('saved',any('Saved in the gallery' in x for x in words()))
f=sh('ls /sdcard/Pictures/*Clean*/').split(); c=[x for x in f if x.endswith('.jpg')]
if c:
    adb('pull','/sdcard/Pictures/SYED Clean Photos/'+c[-1],'/tmp/c.jpg'); import piexif; from PIL import ImageChops; e=piexif.load('/tmp/c.jpg'); ok('the copy has no place and no phone maker',not e['GPS'] and not e['0th'],e['0th']); ok('the copy has the same pixels',ImageChops.difference(Image.open('/tmp/c.jpg').convert('RGB'),Image.open('apk/gps.jpg').convert('RGB')).getbbox() is None)
else: ok('clean copy found',False,f)
ok('the original is unchanged',sh('sha256sum /sdcard/Download/gps.jpg').split()[0]==sha)
# trackers and the page of one app
pref('sec_open_trackers','true','boolean'); launch(); go('privacy'); ok('Check all apps',tap('Check all apps',scroll=8)); time.sleep(6); w=page('trackers',0,12); t=' | '.join(w); ok('Trackers lists Torch Pro','AppsFlyer' in t); shot('trackers'); ok('app page opens',tap('Torch Pro',scroll=6)); page('app page',3,6)
# every other page
for k in ('speedtest','dns','band','report'): go(k); time.sleep(1.5); page(k,2,6)
go('speedtest'); 
for s in ('Start','Start test','Run test','Test speed'): 
    if tap(s,scroll=0): break
time.sleep(32); shot('speed test done'); alive('speed test'); log('note speed: '+' | '.join(words())[:300])
go('home'); tap('Settings',scroll=0); w=page('Settings',4,9); nomac('Settings, apart from its own switch',w,('MacBook',))
b=[x for x in w if 'Mac' in x]; log('note Mac words in Settings: '+str(b)[:300])
for s in ('Hide apps','Notifications by app'): pass
topp(); ok('Widgets page opens',tap('Widgets',scroll=3)); time.sleep(5); w=page('Widgets',5,40); ns=[x for x in w if x.startswith('Picture of the')]; ok('all widgets listed (33 without Mac)',len(set(ns))>=33,len(set(ns))); nomac('Widgets',w)
sheet('tools')
# put widgets on the home screen
def pin(name):
    topp()
    for i in range(45):
        ns=nodes(); tt=[a for a in ns if a[0]==name and a[4]==PKG]
        if tt:
            y=(tt[0][2][1]+tt[0][2][3])//2; ad=[a for a in ns if a[0]=='Add' and abs((a[2][1]+a[2][3])//2-y)<60]
            if ad and 200<y<2150:
                d.click((ad[0][2][0]+ad[0][2][2])//2,y); time.sleep(2)
                for t in ('Add to home screen','Add automatically','ADD AUTOMATICALLY','Add'):
                    e=d(text=t); 
                    if e.exists and e.info.get('packageName')!=PKG: e.click(); time.sleep(1.5); return True
                shot('pin '+name); d.press('back'); return False
        d.swipe(540,1700,540,1000,0.2); time.sleep(.4)
    return False
traffic()
for n in ('Speed graph','Live speed','Data today','App check','Top apps today','Everything','Tools','Speed test','Last 7 days','Top speed','Camera, mic and files','Sudden heavy use'):
    if not any('Widgets' in x for x in words()[:4]): go('home'); tap('Settings',scroll=0); tap('Widgets',scroll=3); time.sleep(3)
    ok('add widget '+n,pin(n))
d.press('home'); time.sleep(6); 
for i in range(5): shot(f'home screen {i+1}'); d.swipe(900,1200,150,1200,0.15); time.sleep(3.5)
n=sh('dumpsys appwidget'); bound=n.split('Widgets:')[-1] if 'Widgets:' in n else n; log('note widgets placed: '+str(len(set(re.findall(r'id=(\d+)',bound)))))
for i in range(6): d.swipe(150,1200,900,1200,0.15); time.sleep(.5)
# resize the first widget found: hold, then drag its lower handle
d.press('home'); time.sleep(1); d.swipe(900,1200,150,1200,0.15); time.sleep(2)
try:
    a=[x for x in d.dump_hierarchy().split('<node') if PKG in x and 'bounds' in x][0]; b=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]+)"',a)[1]))); cx,cy=(b[0]+b[2])//2,(b[1]+b[3])//2; d.long_click(cx,cy,1.0); time.sleep(1); shot('resize start'); d.swipe(cx,b[3],cx,b[3]+500,0.6); time.sleep(1); d.click(540,2250) ; time.sleep(3); shot('resized')
except Exception as e: log('note resize: '+repr(e)[:120])
alive('widgets')
# MacBook on
sh('am start -n '+PKG+'/.MainActivity'); time.sleep(2); go('home'); tap('Settings',scroll=0)
def sw(name):
    for i in range(8):
        ns=nodes(); t=[a for a in ns if a[0]==name and a[4]==PKG]
        if t and 200<t[0][2][1]<2000:
            y=t[0][2][1]; s=[a for a in ns if a[5].endswith('Switch') or a[1] in ('on','off','On','Off')]; s=sorted(s,key=lambda a:abs((a[2][1]+a[2][3])/2-y)); x=((s[0][2][0]+s[0][2][2])//2,(s[0][2][1]+s[0][2][3])//2) if s and abs((s[0][2][1]+s[0][2][3])/2-y)<160 else (960,y+40); d.click(*x); time.sleep(1.5); return True
        d.swipe(540,1700,540,1000,0.2); time.sleep(.5)
topp(); sw('MacBook'); shot('Mac switch'); go('more'); w=page('More with Mac',2,8); ok('MacBook shows after it is turned on',any(MAC.search(x) for x in w)); go('home'); tap('Settings',scroll=0); topp(); sw('MacBook'); go('more'); w=page('More Mac off again',1,8); nomac('More, turned off again',w)
sheet('widgets',6)
