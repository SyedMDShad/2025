# every tile opens its page, and every button of the tools tile works
ok('install',install('apk/new.apk')==True); launch(); grant(); launch(); traffic(); time.sleep(6)
def find(nm):
    for a in nodes():
        if a[4]==PKG and a[1].split(',')[0]==nm and a[5]=='android.view.View' and len(a[2])==4 and a[2][3]-a[2][1]>200 and 230<a[2][1]<1700: return a[2]
for st,n in ((2,'Dashboard'),(3,'Bento'),(4,'Pastel')):
    pref('look_style',st); launch(); time.sleep(4)
    for k,l in (('home',['Live speed','Top speed','Data today','Today','Sudden heavy use','Background upload','This month','App check','Top apps today']),('privacy',['Camera','App check','Trackers','Apps that may use','Apps to look at']),('more',['Data today','This month','Last 7 days','Last 30 days','Hotspot data','Phone heat','Screen-off data','Night data','Network','Wi-Fi safety'])):
        bad=[]
        for nm in l:
            go(k,1.4); topp(); b=None
            for i in range(14):
                b=find(nm)
                if b: break
                sh('input swipe 540 1500 540 1050 350'); time.sleep(.5)
            if not b: bad.append(nm+' not found'); continue
            time.sleep(.3); b=find(nm) or b; d.click((b[0]+b[2])//2,b[1]+60); time.sleep(1.6); w=words()
            if 'Back' not in w: bad.append(nm); shot(f'{n} {nm}')
            alive(f'{n} {nm}')
        ok(f'{n} {k}: every tile opens its page',not bad,bad)
    if st>2:
        got=[]
        for i,t in enumerate(['Widgets','Speed test','App file check','Password check','Clean photos','Monthly report','DNS changer','Band lock']):
            go('more',1.4); b=None
            for j in range(16):
                b=find('Tools')
                if b and b[3]<2060: break
                b=None; sh('input swipe 540 1500 540 1000 350'); time.sleep(.5)
            if not b: got.append('no tile'); continue
            if i==0: shot(n+' tools')
            s=450/160; d.click(int(b[0]+(b[2]-b[0])*(.27 if i%2==0 else .73)),int(b[1]+(65+56*(i//2))*s)); time.sleep(1.8)
            if t not in words(): got.append(t)
        ok(n+': every tool button works',not got,got)
        go('home',1.5); topp()
        for j in range(12):
            if find('Top apps today'): break
            sh('input swipe 540 1500 540 1000 350'); time.sleep(.5)
        time.sleep(1); shot(n+' top apps')
        go('more',1.5); topp(); shot(n+' more')
sheet('last')
