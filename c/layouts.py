ok('install',install('apk/new.apk')==True); sh('input keyevent 3')
log(f'note first open {launch()} ms'); shot('first open'); w=words(); log('note first texts: '+' | '.join(w)[:300])
if any('notif' in a[0].lower() for a in nodes() if a[4]!=PKG): 
    for a in nodes():
        if 'allow' in a[0].lower() and 'don' in a[0].lower(): d.click((a[2][0]+a[2][2])//2,(a[2][1]+a[2][3])//2); time.sleep(1)
install('apk/torch-a.apk')
for st,n in ((0,'Classic'),(1,'Compact'),(2,'Dashboard')):
    pref('look_style',st); grant(False); launch()
    for k in ('home','privacy','more'): go(k); w=page(f'{n} no access {k}',1,6 if k=='home' else 4)
grant(); traffic(); time.sleep(12)
for st,n in ((0,'Classic'),(1,'Compact'),(2,'Dashboard')):
    pref('look_style',st); pref('sec_open_trackers','true','boolean'); log(f'note {n} opens in {launch()} ms'); time.sleep(6)
    for k in ('home','privacy','more'):
        go(k); time.sleep(1.5); w=page(f'{n} {k}',4,14); nomac(f'{n} {k}',w)
        if k=='home':
            sp=[x for x in w if re.search(r'\d (KB|MB|B)/s|Mbps',x)]; ok(f'{n}: live speed shows a number',any((re.search(r'([\d.]+) (MB|KB)/s',x) and float(re.search(r'([\d.]+) (MB|KB)/s',x)[1])>0) for x in sp),sp[:3])
        open('out/texts.txt','a').write(f'== {n} {k}\n'+'\n'.join(dict.fromkeys(w))+'\n')
    if st==2:
        for k,cnt in (('home',9),('privacy',5),('more',12)):
            seen=set()
            for s in range(5):
                go(k,1.2); topp(); [ (d.swipe(540,1700,540,900,0.3),time.sleep(.5)) for _ in range(s) ]
                for a in [x for x in nodes() if x[1] and x[5]=='android.view.View' and x[4]==PKG and x[2][3]-x[2][1]>250]:
                    nm=a[1].split(',')[0]
                    if nm in seen or not 200<a[2][1]<1900: continue
                    seen.add(nm); d.click((a[2][0]+a[2][2])//2,min(a[2][1]+120,1950)); time.sleep(1.8); w=words(); shot(f'tile {nm}'); ok(f'tile {k}/{nm} opens a page',any('Back' in x for x in w) and len(w)>3,' | '.join(w)[:90]); alive('tile '+nm); go(k,1.2); topp(); [ (d.swipe(540,1700,540,900,0.3),time.sleep(.5)) for _ in range(s) ]
# totals: the phone's own number, the bars and the page More must agree
pref('look_style',0); launch(); time.sleep(4); go('home'); 
topp(); w=[]
for i in range(3): w+=words(); d.swipe(540,1700,540,1000,0.25); time.sleep(.6)
dn=up=None
for i,x in enumerate(w):
    if x=='Downloaded' and dn is None: dn=num(w[i+1])
    if x=='Uploaded' and up is None: up=num(w[i+1])
go('more'); w2=words(); wi=[x for x in w2 if num(x)]; ns=sh('dumpsys netstats | grep -A3 "Dev stats" | head -5'); dev=sum(int(l.split()[1])+int(l.split()[9]) for l in sh('cat /proc/net/dev').splitlines() if re.match(r'\s*(wlan0|eth0|rmnet|radio0)',l) and len(l.split())>9)
tot=(dn or 0)+(up or 0); ok('Home total is near what the phone itself counted',dn is not None and 0.6<tot/max(dev,1)<1.4,f'app {tot/1e6:.1f} MB, phone since start {dev/1e6:.1f} MB'); log('note More first numbers: '+str(wi[:6]))
sheet('layouts')
