# the new layouts, and short films of how they move (made slowly, shown at normal speed)
import random,datetime
def plant(name,obj):
    own=sh(f'stat -c %U /data/data/{PKG}').strip(); open('/tmp/x.json','w').write(json.dumps(obj)); adb('push','/tmp/x.json','/data/local/tmp/x.json')
    for f in (name+'.json',name+'-copy.json'): sh(f'cp /data/local/tmp/x.json /data/data/{PKG}/files/{f}; chown {own}:{own} /data/data/{PKG}/files/{f}; restorecon /data/data/{PKG}/files/{f}')
ok('install',install('apk/new.apk')==True); launch(); grant(); launch(); traffic(); time.sleep(10); sh('am force-stop '+PKG)
random.seed(4); T=datetime.date.today(); apps=[p for p in ('com.google.android.youtube','com.android.chrome','com.google.android.gm','com.google.android.apps.maps','com.google.android.apps.photos','com.google.android.apps.messaging') if 'package:' in sh('pm path '+p)]; log('note apps '+' '.join(apps))
ph={}; tp={}
for i in range(1,100):
    k=(T-datetime.timedelta(days=i)).isoformat(); ph[k]=[random.uniform(.05,1.6)*1e9,random.uniform(.2,3.2)*1e9,0]
    if apps: tp[k]=random.choice(apps+apps[:2]*2)
plant('usage',{'phone':ph,'mac':{}}); plant('daytop',tp)
def style(st,look,mode): pref('look_style',st); pref('look_id',look,'string'); pref('look_mode',mode); pref('pv_tab',0)
def at(t):
    for a in nodes():
        if a[4]==PKG and t.lower() in (a[0]+'|'+a[1]).lower() and len(a[2])==4 and a[2][3]>a[2][1]: return a[2]
def mid(b): return (b[0]+b[2])//2,(b[1]+b[3])//2
def film(name,f,k=4):
    sh(f'settings put global animator_duration_scale {k}; rm -f /sdcard/{name}.mp4'); time.sleep(2.2)
    p=subprocess.Popen(['adb','shell',f'screenrecord --size 720x1560 --bit-rate 10000000 --time-limit 120 /sdcard/{name}.mp4'])
    time.sleep(1.5)
    try: f()
    except Exception as e: log(f'FAIL film {name} | {e!r}'[:300])
    time.sleep(1); sh('pkill -2 screenrecord'); 
    try: p.wait(15)
    except Exception: p.kill()
    time.sleep(1); adb('pull',f'/sdcard/{name}.mp4',f'out/{name}.mp4'); sh('settings put global animator_duration_scale 1'); alive('film '+name)
for n,st,look in (('Bento',3,'chalk'),('Pastel',4,'pastel')):
    for mode in (1,0):
        style(st,look,mode); log(f'note {n} opens in {launch()} ms'); time.sleep(5); w=['light','dark'][mode==0]
        for k in ('home','privacy','more'): go(k); time.sleep(4 if mode else 2.5); page(f'{n} {w} {k}',4 if mode else 3,9)
    style(st,'purple' if st==3 else 'glass',0); launch(); time.sleep(4); shot(f'{n} in other colours')
    style(st,look,1); launch(); time.sleep(4); go('home')
    def play():
        sh('am force-stop '+PKG); sh(f'am start -n {PKG}/.MainActivity'); time.sleep(7)
        b=at('hour by hour')
        if b: y=b[3]-120; sh(f'input swipe {b[0]+140} {y} {b[2]-120} {y} 3500'); time.sleep(3)
        b=at('Top speed')
        if b: x,y=mid(b); sh(f'input tap {x} {y}'); time.sleep(3.5); sh('input keyevent 4'); time.sleep(3)
        d.swipe(540,1500,540,700,0.6); time.sleep(3)
    film(n.lower(),play)
sheet('lively')
# the calendar
style(4,'pastel',1); launch(); time.sleep(3); go('more'); time.sleep(5); b=None
for i in range(6):
    b=at('Used this month')
    if b and b[1]>250 and b[3]<2150: break
    sh('input swipe 540 1500 540 1100 600'); time.sleep(.8)
ok('calendar is there',b is not None,b); shot('calendar')
if b:
    def play():
        ax=b[2]-int(66*450/160); y=b[1]+int(114*450/160)
        sh(f'input tap {ax} {y}'); time.sleep(6); sh(f'input tap {ax} {y}'); time.sleep(6); sh(f'input tap {(b[0]+b[2])//2} {b[1]+int(330*450/160)}'); time.sleep(3); sh(f'input tap {b[2]-int(26*450/160)} {y}'); time.sleep(6)
    film('calendar',play); shot('calendar after'); w=words(); log('note calendar says '+' | '.join(x for x in w if 'Used' in x or 'Most used' in x)[:200])
# the lens
for n,mode in (('glass-dark',0),('glass-light',1)):
    style(2,'glass',mode); launch(); time.sleep(4)
    ns=nodes(); q=[a[2] for a in ns if a[1] in ('Data use','Privacy','More') and a[2][1]>1900]; log(f'note bar {q}')
    if len(q)==3:
        x=[mid(z)[0] for z in q]; y=mid(q[0])[1]
        def play(): sh(f'input swipe {x[0]} {y} {x[2]} {y} 5000'); time.sleep(3); sh(f'input swipe {x[2]} {y} {x[1]} {y} 3500'); time.sleep(3)
        film(n,play)
        p=subprocess.Popen(['adb','shell',f'input swipe {x[0]+10} {y} {x[1]+90} {y} 4000']); time.sleep(2.6); im=d.screenshot(); im.crop((0,1700,1080,2340)).save(f'out/{n}.png'); p.wait(20)
# opening a page from a row in Classic
style(0,'purple',0); launch(); time.sleep(3)
def play():
    for i in range(8):
        b=at('↓') if i>2 else None
        if any('Sorted by' in x for x in words()): break
        sh('input swipe 540 1600 540 700 500'); time.sleep(.5)
    l=[a for a in nodes() if re.match(r'(Google|YouTube|Torch Pro|Chrome|Android)',a[0]) and a[2][1]>500]
    if l: x,y=mid(l[0][2]); sh(f'input tap {x} {y}'); time.sleep(5); w=words(); i=w.index('Downloaded today') if 'Downloaded today' in w else 0; ok('the app page shows today',any(re.search(r'\d (MB|GB)',x) for x in w[i:i+8]),w[i:i+8]); sh('input keyevent 4'); time.sleep(4)
film('classic',play)
# animations off
sh('settings put global animator_duration_scale 0'); style(3,'chalk',1); launch(); time.sleep(3); 
for k in ('home','more'): go(k); page(f'no animations {k}',2,5)
b=at('Data today')
if b: x,y=mid(b); d.click(x,y); time.sleep(1.5); shot('no animations page'); alive('open without animations'); sh('input keyevent 4')
sh('settings put global animator_duration_scale 1'); sheet('lively-b')
