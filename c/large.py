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
pref('look_style',4); pref('look_id','pastel','string'); pref('look_mode',1); sh('settings put system font_scale 1.3'); launch(); time.sleep(3); walk('large text',4); sett(); page('large settings',2); tap('Arrange boxes',exact=False); page('large arrange',2); into('home','Data today'); tap('Mobile data',scroll=3); page('large mobile',3); sh('settings put system font_scale 1.0')
sheet('large')
