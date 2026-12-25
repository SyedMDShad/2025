"""Tries the new Store on the emulator: an app that left the list is gone, also when an old list was saved or GitHub is blocked."""
import subprocess,time,json,re,sys,os,socket
PKG='bd.shad.store'; F=f'/data/data/{PKG}/files/catalog.json'; HERE='syed-store/app/src/main/assets/catalog.json'; bad=[]
def run(*a,t=90): r=subprocess.run(a,capture_output=True,text=True,timeout=t); return (r.stdout+r.stderr).strip()
def sh(c,t=60): return run('adb','shell',c,t=t)
def ok(n,c,more=''): print(('ok   ' if c else 'FAIL ')+n,'' if c else str(more)[:900],flush=True); c or bad.append(n)
def shot(n): open(f'out/{n}.png','wb').write(subprocess.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
def words():
    x=sh('uiautomator dump /sdcard/u.xml >/dev/null 2>&1; cat /sdcard/u.xml'); return [w for w in re.findall(r' (?:text|content-desc)="([^"]+)"',x)]
def put(text):
    open('/tmp/c.json','w').write(text); sh(f'am force-stop {PKG}'); run('adb','push','/tmp/c.json',F); u=sh(f'stat -c %u /data/data/{PKG}'); sh(f'chown {u}:{u} {F}; restorecon {F}')
def look(n,wait):
    """opens the Store, presses its refresh button, reads the whole list"""
    sh(f'am force-stop {PKG}'); sh(f'am start -n {PKG}/.MainActivity'); time.sleep(6)
    x=sh('uiautomator dump /sdcard/u.xml >/dev/null 2>&1; cat /sdcard/u.xml'); m=re.search(r'content-desc="[^"]*(?:efresh|heck)[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
    if m: a=[int(v) for v in m.groups()]; sh(f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}')
    t=time.time(); time.sleep(3); all=words()
    while time.time()-t<wait and any('Checking' in w for w in all): time.sleep(3); all=words()
    print(n,'ready after',int(time.time()-t),'s'); shot(n)
    for k in range(6): sh('input swipe 540 1800 540 700 250'); time.sleep(1); all+=words()
    shot(n+'-end'); return all
def rev(): 
    try: return json.loads(sh(f'cat {F}')).get('rev',0)
    except Exception as e: return -1
def block(on,what):
    for ip in what: subprocess.run(['sudo','ip6tables' if ':' in ip else 'iptables','-I' if on else '-D','OUTPUT','-d',ip,'-p','tcp','--dport','443','-j','REJECT','--reject-with','icmp6-adm-prohibited' if ':' in ip else 'icmp-host-prohibited'],capture_output=True)
def ips(h): return sorted({a[4][0] for a in socket.getaddrinfo(h,443)})
run('adb','root'); time.sleep(3); run('adb','wait-for-device'); now=json.load(open(HERE)); gone=('SYED Seba','SYED Steps','SYED Speedometer','SYED Compass'); stay=('BD Map & Speed Meter','Gallery')
clean=lambda l:[w.replace('&amp;','&') for w in l]
# an old list, as the Store had it on Dec 25: no number, Seba, Steps and Speedometer still on it
old=json.loads(json.dumps(now)); old.pop('rev',None); names={'seba':'SYED Seba','steps':'SYED Steps','speedmeter':'SYED Speedometer','compass':'SYED Compass'}
old['ignore']=[i for i in old['ignore'] if i.replace('-build-','') not in names]
for a in old['apps']:
    if a['id'] in names: i=a['id']; a.update(name=names[i],pkg='bd.shad.'+i,tag=i+'-build-',group='main',no=1,cat='Travel')
OLD=json.dumps(old,ensure_ascii=False)
tag=[r for r in json.loads(run('gh','api','repos/SyedMDShad/2025/releases?per_page=100')) if r['tag_name'].startswith('store-build-') and not r['draft']][0]
url=tag['assets'][0]['browser_download_url']; run('curl','-sSfL','-o','/tmp/old.apk',url); print(tag['tag_name'],run('adb','install','-g','/tmp/old.apk')[-40:])
sh(f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1'); time.sleep(8); sh(f'echo keep > /data/data/{PKG}/files/keep-check'); put(OLD)
raw=['185.199.108.0/22','2606:50c0:8000::/46']; api=ips('api.github.com')+[f'140.82.{a}.{b}' for a in range(112,122) for b in (5,6)]
r=run('adb','install','-r','-g','syed-store.apk',t=150); ok('installs over the old Store','Success' in r,r); ok('data stays',sh(f'cat /data/data/{PKG}/files/keep-check')=='keep')
w=clean(look('1-all-open',40)); ok('old list saved, all open: apps show',all(x in w for x in stay),w); ok('old list saved, all open: left apps are gone',not any(x in w for x in gone),w); ok('the newest list is saved',rev()>=now['rev'],rev())
block(True,raw); block(True,api); print('raw blocked:',subprocess.run(['curl','-sS','-m','8','-o','/dev/null','https://raw.githubusercontent.com'],capture_output=True,text=True).stderr.strip()[:80])
put(OLD); w=clean(look('2-raw-blocked',100)); ok('raw blocked: apps show',all(x in w for x in stay),w); ok('raw blocked: left apps are gone',not any(x in w for x in gone),w); ok('raw blocked: the newest list came by the second way',rev()>=now['rev'],rev()); ok('raw blocked: no warning, the list is the newest',not any('could not be renewed' in x for x in w),w)
new=dict(now,rev=99999999999); put(json.dumps(new,ensure_ascii=False)); w=clean(look('3-newer-saved',100)); ok('an older list never replaces a newer one',rev()==99999999999,rev()); ok('and the page says it',any('could not be renewed' in x for x in w),w)
block(False,raw); block(False,api)
put(OLD); sh('svc wifi disable; svc data disable'); time.sleep(4); w=clean(look('4-no-internet',40)); ok('no internet: left apps are gone',not any(x in w for x in gone),w); ok('no internet: the page says so',any('No connection' in x or 'could not be' in x for x in w),w)
sh('svc wifi enable; svc data enable'); c=sh('logcat -d -b crash'); ok('never stops',PKG not in c,c[-900:]); print(sh('logcat -d -s SyedStore')[-3000:])
print('FAILED: '+', '.join(bad) if bad else 'ALL GOOD'); sys.exit(1 if bad else 0)
