ok('install',install('apk/new.apk')==True); launch(); grant(); launch(); time.sleep(4)
# put widgets on the home screen
def pin(name):
    for _ in range(10): d.swipe(540,700,540,2100,0.05)
    time.sleep(.6)
    for i in range(60):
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
# how often a live widget is redrawn against the status bar meter
sh('logcat -c'); a=sh('dumpsys gfxinfo com.google.android.apps.nexuslauncher | grep -i "total frames"'); time.sleep(20); b=sh('dumpsys gfxinfo com.google.android.apps.nexuslauncher | grep -i "total frames"'); log('note launcher frames in 20 s: '+a.strip()+' -> '+b.strip()); log('note cpu: '+sh('top -b -n 1 -d 5 | grep '+PKG).strip()[:200])
# resize the first widget found: hold, then drag its lower handle
d.press('home'); time.sleep(1); d.swipe(900,1200,150,1200,0.15); time.sleep(2)
try:
    a=[x for x in d.dump_hierarchy().split('<node') if PKG in x and 'bounds' in x][0]; b=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]+)"',a)[1]))); cx,cy=(b[0]+b[2])//2,(b[1]+b[3])//2; d.long_click(cx,cy,1.0); time.sleep(1); shot('resize start'); d.swipe(cx,b[3],cx,b[3]+500,0.6); time.sleep(1); d.click(540,2250) ; time.sleep(3); shot('resized')
except Exception as e: log('note resize: '+repr(e)[:120])
d.press('home'); time.sleep(1); d.swipe(900,1200,150,1200,0.15); time.sleep(3)
for i in range(6): shot(f'follow {i+1}'); time.sleep(.7)
alive('widgets')

pref('look_style',2); pref('look_id','chalk','string'); pref('look_mode',2); launch(); time.sleep(5); d.press('home'); time.sleep(5)
for i in range(3): shot(f'home in Chalk {i+1}'); d.swipe(900,1200,150,1200,0.15); time.sleep(2)
alive('widgets again'); sheet('home')
