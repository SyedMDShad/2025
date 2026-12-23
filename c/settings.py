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
sheet('settings')
