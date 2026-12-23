ok('install',install('apk/new.apk')==True); launch(); grant(); launch(); traffic(); time.sleep(8)
def back(): d.press('back'); time.sleep(.9)
def sett(): go('home',1.2); tap('Settings',scroll=0); time.sleep(.8)
def walk(tag,shots):
    for k in ('home','privacy','more'): go(k,1.6); page(f'{tag} {k}',shots,10)
for g in ('speedtest','dns','band','report','apk','leak','photo'): go(g,1.8); page(g,3,8)

for st,look,mode in ((3,'pastel',1),(2,'chalk',2),(4,'glass',2),(3,'neon',2)): pref('look_style',st); pref('look_id',look,'string'); pref('look_mode',mode); launch(); time.sleep(4); walk(f'{st} {look}',4)
sheet('looks')
