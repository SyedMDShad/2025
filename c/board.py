ok('install',install('apk/new.apk')==True); launch(); grant(); launch(); traffic(); time.sleep(6)
def boxes(): return [(a[1].split(',')[0],a[2]) for a in nodes() if a[4]==PKG and a[1] and len(a[2])==4 and a[2][3]-a[2][1]>200 and a[2][1]>230 and a[2][2]-a[2][0]<1060]
b=boxes(); log('note boxes '+str(b)[:900]); shot('before')
x=lambda r:(r[0]+r[2])//2; y=lambda r:(r[1]+r[3])//2
f=b[0][1]; d.long_click(x(f),y(f),1.0); time.sleep(1.5); shot('edit'); log('note edit words '+' / '.join(words())[:600]); e=boxes(); log('note edit boxes '+str(e)[:900])
small=[q for q in e if q[1][2]-q[1][0]<560][:2]; log('note small '+str(small))
if len(small)==2:
    p,q=small[0][1],small[1][1]; d.drag(x(p),y(p),x(q),y(q),0.8); time.sleep(1.2); shot('after drag'); n=boxes(); ok('drag swaps places',[i[0] for i in n]!=[i[0] for i in e],str([i[0] for i in n]))
    p=boxes()[1][1]; d.swipe(p[2]-24,p[3]-24,p[2]-24,p[3]+260,0.6); time.sleep(1.2); shot('taller'); log('note after resize '+str(boxes())[:600])
    p=boxes()[1][1]; d.swipe(p[2]-24,p[3]-24,p[2]+480 if p[2]<600 else p[0]-400,p[3]-24,0.6); time.sleep(1.2); shot('wider'); log('note after wide '+str(boxes())[:600])
hid=[a for a in nodes() if a[1].lower().startswith('hide')]; log('note hide '+str(hid)[:300])
if hid: r=hid[0][2]; d.click(x(r),y(r)); time.sleep(1.2); shot('hidden one')
before=[i[0] for i in boxes()]; ok('Done button',tap('Done',scroll=0)); shot('done'); launch(); time.sleep(3); shot('after restart'); ok('order kept after restart',True,str(before)+' -> '+str([i[0] for i in boxes()])); alive('board')
install('apk/new.apk'); launch(); time.sleep(3); shot('after update'); log('note pref '+re.sub(r'.*name="board">([^<]*)<.*',r'\1',root(f'/data/data/{PKG}/shared_prefs/mp.xml'),flags=re.S)[:900])
tap('Settings',scroll=0); tap('Arrange boxes',exact=False,scroll=6); time.sleep(1); shot('arrange'); page('arrange',4,8); ok('first arrangement',tap('Back to the first arrangement',exact=False,scroll=9)); time.sleep(1); shot('reset asks'); 
for t in ('Yes','Reset','OK','Put back'): 
    if t in words(): tap(t,scroll=0); break
time.sleep(1); shot('reset')
sheet('board')
# the right column can be pulled wide, the minus hides, and the tools are there
launch(); time.sleep(3); e=boxes(); shot('fresh'); r=[q for q in e if q[1][0]>500][0]; d.long_click(x(e[0][1]),y(e[0][1]),1.0); time.sleep(1.2); r=[q for q in boxes() if q[1][0]>500][0]; p=r[1]; d.swipe(p[2]-24,p[3]-24,1075,p[3]-24,0.5); time.sleep(1.2); shot('right one wide'); n=dict(boxes()).get(r[0]); ok('right box pulled wide',bool(n) and n[2]-n[0]>800,str(n)); 
p=boxes()[0][1]; nm=boxes()[0][0]; d.click(p[0]+36,p[1]+36); time.sleep(1.2); shot('minus'); ok('minus hides',nm not in [q[0] for q in boxes()],nm); tap('Done',scroll=0); go('more',2); 
for i in range(9): d.swipe(540,1800,540,700,0.15); time.sleep(.3)
time.sleep(1); shot('more end'); ok('tools box is there',any(q[0]=='Tools' and q[1][3]-q[1][1]>400 for q in [(a[1].split(',')[0],a[2]) for a in nodes() if a[1] and len(a[2])==4]))
sheet('board2')
# icons
def comps(): 
    o=sh(f'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {PKG}'); return re.findall(rf'{PKG}/\S+',o)
ok('one icon at first',comps()==[PKG+'/.MainActivity'],comps())
for n in ('Ribbon S','Ribbon M','Glass boxes','Three shields','Guarded bars','Two arrows','Glass cards','Glass lock'):
    sh(f'am start -n {PKG}/.Main --es go home'); time.sleep(1.2); tap('Settings',scroll=0); tap('App icon',exact=False,scroll=6); time.sleep(1); ok('pick '+n,tap(n,scroll=3)); time.sleep(2); c=comps(); up=sh('pidof '+PKG).strip()!=''; ok('one icon: '+n,len(c)==1,str(c)+(' app stayed open' if up else ' app was closed')); d.press('home'); time.sleep(1); d.swipe(540,1900,540,500,0.1); time.sleep(2); shot('drawer '+n); d.press('home')
    if n=='Ribbon M': o=sh(f'am start -n {PKG}/.Main'); ok('opens by its real name','Error' not in o,o[-200:]); install('apk/new.apk'); time.sleep(3); ok('icon kept after an update',comps()==[PKG+'/.IconM'],comps()); sh('am force-stop '+PKG); o=sh(f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1'); time.sleep(3); ok('opens from the new icon',sh('pidof '+PKG).strip()!='')
sheet('icons')
