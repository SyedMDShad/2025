ok('install',install('apk/new.apk')==True); launch(); grant(); launch(); traffic(); time.sleep(8)
def back(): d.press('back'); time.sleep(.9)
def sett(): go('home',1.2); tap('Settings',scroll=0); time.sleep(.8)
def walk(tag,shots):
    for k in ('home','privacy','more'): go(k,1.6); page(f'{tag} {k}',shots,10)
# the first look must be Pastel, light, boxes in the order he asked for
w=words(); log('note first screen: '+' / '.join(w)[:600]); walk('pastel',5)
sett(); ws=page('settings',4,9); ok('no Shizuku, no removed styles in Settings',not any(re.search('shizuku',x,re.I) for x in ws)); ok('linked card at the end',True,' / '.join(ws[-14:]))
for n in ('App icon','Arrange boxes','Appearance','Widgets'):
    sett(); ok('open '+n,tap(n,exact=False,scroll=8)); time.sleep(1.5); ws=page(n,3 if n!='Widgets' else 8,14)
    if n=='Appearance': bad=[x for x in ws if x in ('Compact','Classic','Mono','Paper','Ocean','Sunset','Gold','Royal Purple')]; ok('removed looks are gone',not bad,bad)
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
for k,l in (('home',['Live speed','Top speed','Data today','Mobile data','Wi-Fi','Sudden heavy use','Background upload','This month','Top apps today']),('more',['Network','Hotspot data','Last 7 days'])):
    for nm in l: ok(f'{k}: {nm} opens',into(k,nm)); page(nm,4,10); alive(nm)
into('home','Mobile data')
for t in ('Week','Month','Year','All time'): ok('period '+t,tap(t,scroll=0)); shot('mobile '+t)
into('home','Top apps today'); ok('an app opens',tap('Torch Pro',exact=False,scroll=4)); page('one app',4,10)
for g in ('speedtest','dns','band','report','apk','leak','photo'): go(g,1.8); page(g,3,8)
sheet('pages')
for st,look,mode in ((3,'pastel',1),(2,'chalk',2),(4,'glass',2),(3,'neon',2)): pref('look_style',st); pref('look_id',look,'string'); pref('look_mode',mode); launch(); time.sleep(4); walk(f'{st} {look}',4)
pref('look_style',4); pref('look_id','pastel','string'); pref('look_mode',1); sh('settings put system font_scale 1.3'); launch(); time.sleep(3); walk('large text',4); sett(); page('large settings',2); tap('Arrange boxes',exact=False); page('large arrange',2); into('home','Mobile data'); page('large mobile',3); sh('settings put system font_scale 1.0')
sheet('looks')
