ok('install',install('apk/new.apk')==True); launch(); grant(); launch(); traffic(); time.sleep(8)
def back(): d.press('back'); time.sleep(.9)
def sett(): go('home',1.2); tap('Settings',scroll=0); time.sleep(.8)
def walk(tag,shots):
    for k in ('home','privacy','more'): go(k,1.6); page(f'{tag} {k}',shots,10)
# pages behind the boxes
def find(nm):
    for a in nodes():
        if a[4]==PKG and a[1].split(',')[0]==nm and len(a[2])==4 and a[2][3]-a[2][1]>150 and 230<a[2][1]<1700: return a[2]
def into(k,nm):
    go(k,1.4); topp()
    for i in range(14):
        b=find(nm)
        if b: d.click((b[0]+b[2])//2,b[1]+50); time.sleep(1.8); return 'Back' in words()
        sh('input swipe 540 1500 540 1050 350'); time.sleep(.5)
    return False
for k,l in (('home',['Live speed','Top speed','Data today','Sudden heavy use','Background upload','This month','Top apps today']),('more',['Network','Hotspot data','Last 7 days'])):
    for nm in l: ok(f'{k}: {nm} opens',into(k,nm)); page(nm,4,6); alive(nm)
into('home','Data today'); ok('Mobile data opens',tap('Mobile data',scroll=2)); page('mobile',3,5)
for t in ('Week','Month','Year','All time'): ok('period '+t,tap(t,scroll=0)); shot('mobile '+t)
into('home','Data today'); ok('Wi-Fi opens',tap('Wi-Fi',scroll=2)); tap('Month',scroll=0); time.sleep(1); page('wifi month',3,5)
into('home','Top apps today'); ok('an app opens',tap('Torch Pro',exact=False,scroll=4)); page('one app',4,10)
sheet('pages')
