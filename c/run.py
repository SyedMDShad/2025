import subprocess,sys,time,re,os,json,hashlib,threading,glob
import uiautomator2 as u2
from PIL import Image,ImageDraw
JOB=sys.argv[1]; PKG='bd.shad.privacy'; R=open('out/result.txt','w'); SH=[]
def log(s): print(s,flush=True); R.write(s+'\n'); R.flush()
def ok(n,c,x=''): log(('PASS ' if c else 'FAIL ')+n+(' | '+str(x)[:300] if x!='' else '')); return c
def sh(c,t=90):
    try: return subprocess.run(['adb','shell',c],capture_output=True,text=True,timeout=t,errors='replace').stdout
    except subprocess.TimeoutExpired: return 'TIMEOUT'
def adb(*a,t=180): p=subprocess.run(['adb',*a],capture_output=True,text=True,timeout=t,errors='replace'); return p.stdout+p.stderr
subprocess.run(['adb','root']); time.sleep(4); adb('wait-for-device')
for c in ('wm size 1080x2340','wm density 450','settings put system screen_off_timeout 1800000','svc power stayon true','settings put global window_animation_scale 0','settings put global transition_animation_scale 0','settings put secure immersive_mode_confirmations confirmed','settings put global hide_error_dialogs 1','settings put global cached_apps_freezer disabled','device_config put activity_manager_native_boot use_freezer false'): sh(c)
time.sleep(15); d=u2.connect(); d.settings['wait_timeout']=6
def shot(n,keep=True):
    try: im=d.screenshot(); im=im.convert('RGB').resize((360,780)); SH.append((n,im))
    except Exception as e: log('note shot '+n+' '+repr(e)[:80])
def sheet(name,cols=8):
    global SH
    for k in range(0,len(SH),cols*3):
        l=SH[k:k+cols*3]; o=Image.new('RGB',(cols*370,-(-len(l)//cols)*805),(128,128,128)); dr=ImageDraw.Draw(o)
        for i,(n,im) in enumerate(l): x=(i%cols)*370; y=i//cols*805; o.paste(im,(x,y+18)); dr.text((x+4,y+3),n,fill=(255,255,255))
        o.save(f'out/{name}-{k//(cols*3)+1}.jpg',quality=82)
    SH=[]
def nodes():
    x=''
    for i in range(3):
        try: x=d.dump_hierarchy(); break
        except Exception as e: time.sleep(1)
    out=[]
    for m in re.finditer(r'<node [^>]*?>',x):
        a=dict(re.findall(r'([\w-]+)="([^"]*)"',m[0])); b=list(map(int,re.findall(r'\d+',a.get('bounds','')))); out.append((a.get('text',''),a.get('content-desc',''),b,m[0].endswith('/>'),a.get('package',''),a.get('class','')))
    return out
def words(n=None): return [t for a in (n or nodes()) if a[4]==PKG for t in (a[0],a[1]) if t]
def alive(w):
    c=sh('logcat -b crash -d'); a=sh('logcat -d -s ActivityManager:E'); bad=PKG in c or 'ANR in '+PKG in a; up=sh('pidof '+PKG).strip()!=''
    if bad or not up:
        ok('no crash: '+w,False,'crash' if PKG in c else 'freeze' if bad else 'not running'); open('out/crash.txt','a').write('=== '+w+'\n'+c[-6000:]+'\n'+a[-3000:]+'\n'); sh('logcat -b all -c'); return False
    return True
def go(k,w=2.0): sh(f'am start -n {PKG}/.MainActivity --es go {k}'); time.sleep(w)
def launch(stop=True):
    if stop: sh('am force-stop '+PKG)
    o=sh(f'am start -W -n {PKG}/.MainActivity'); m=re.search(r'TotalTime: (\d+)',o); time.sleep(4); return int(m[1]) if m else -1
def grant(on=True):
    sh(f'appops set {PKG} GET_USAGE_STATS {"allow" if on else "deny"}'); sh(f'pm {"grant" if on else "revoke"} {PKG} android.permission.POST_NOTIFICATIONS')
def tap(t,exact=True,w=1.2,scroll=6):
    for i in range(scroll+1):
        ns=[a for a in nodes() if a[4]==PKG or not exact]
        for a in reversed(ns):
            if (t in (a[0],a[1])) if exact else (t.lower() in (a[0]+'|'+a[1]).lower()):
                x=(a[2][0]+a[2][2])//2; y=(a[2][1]+a[2][3])//2
                if 150<y<2150 or i==scroll: d.click(x,y); time.sleep(w); return True
        if i<scroll: d.swipe(540,1600,540,900,0.15); time.sleep(.5)
    return False
def topp():
    for i in range(3): d.swipe(540,700,540,2100,0.08)
    time.sleep(.4)
def overlap(ns,w):
    l=[a for a in ns if a[4]==PKG and a[0] and 'Text' in a[5] and len(a[2])==4 and a[2][3]<2050 and a[2][1]>260]; bad=[]
    for i,a in enumerate(l):
        if a[2][2]-a[2][0]<12 or a[2][3]-a[2][1]<12: 
            if a[2][3]<2000 and a[2][1]>300: bad.append('tiny '+a[0][:30])
        for b in l[i+1:]:
            iw=min(a[2][2],b[2][2])-max(a[2][0],b[2][0]); ih=min(a[2][3],b[2][3])-max(a[2][1],b[2][1])
            if iw>6 and ih>8 and iw*ih>0.25*min((a[2][2]-a[2][0])*(a[2][3]-a[2][1]),(b[2][2]-b[2][0])*(b[2][3]-b[2][1])): bad.append(a[0][:25]+' x '+b[0][:25])
    if bad: log(f'FAIL overlap {w} | '+'; '.join(sorted(set(bad))[:5]))
def page(w,shots=2,maxs=9):
    """reads a page from top to bottom"""
    topp(); allw=[]; last=None
    for i in range(maxs):
        ns=nodes(); t=words(ns); overlap(ns,w)
        if i<shots: shot(w+f' {i+1}')
        allw+=t; key=[x for x in t]
        if key==last: break
        last=key; d.swipe(540,1850,540,650,0.25); time.sleep(.5)
    alive(w); return allw
def traffic(on=True):
    install('apk/torch-a.apk'); sh('dumpsys deviceidle whitelist +com.example.torchpro; cmd appops set com.example.torchpro RUN_ANY_IN_BACKGROUND allow'); sh('am start -n com.example.torchpro/.M'); time.sleep(4); sh('am start -n '+PKG+'/.MainActivity'); log('note traffic: '+sh('logcat -d -s torch:I | tail -2').strip()[-200:])
def wait_dialog():
    if d(text='Wait').exists: d(text='Wait').click(); time.sleep(1)
def install(f): o=adb('install','-r','-g' if False else '-r',f); return 'Success' in o or o
def root(p): return sh('cat '+p)
def pref(k,v,ty='int'):
    sh('am force-stop '+PKG); f=f'/data/data/{PKG}/shared_prefs/mp.xml'; x=root(f); x=re.sub(rf'\s*<\w+ name="{k}"[^>]*?(/>|>[^<]*</\w+>)','',x); e=f'<string name="{k}">{v}</string>' if ty=='string' else f'<{ty} name="{k}" value="{v}" />'
    x=x.replace('</map>','    '+e+'\n</map>') if '</map>' in x else "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n    "+e+"\n</map>\n"; open('/tmp/mp.xml','w').write(x); own=sh(f'stat -c %U /data/data/{PKG}').strip(); sh(f'mkdir -p /data/data/{PKG}/shared_prefs'); adb('push','/tmp/mp.xml','/data/local/tmp/mp.xml'); sh(f'cp /data/local/tmp/mp.xml {f}; chown {own}:{own} {f}; chmod 660 {f}; restorecon -R /data/data/{PKG}/shared_prefs')
MAC=re.compile(r'\bmac(book)?\b',re.I)
def nomac(w,ws,allow=()):
    b=sorted({x for x in ws if MAC.search(x) and not any(y in x for y in allow)}); ok('no MacBook text: '+w,not b,b if b else '')
def num(s):
    m=re.search(r'([\d.,]+)\s*(B|KB|MB|GB)\b',s); return float(m[1].replace(',',''))*{'B':1,'KB':1e3,'MB':1e6,'GB':1e9}[m[2]] if m else None
import traceback; wait_dialog()
try: exec(open(f'c/{JOB}.py').read())
except Exception: log('FAIL test script stopped | '+traceback.format_exc()[-600:])
if SH: sheet(JOB+'-rest')
alive('at the end')
e=[l for l in sh('logcat -d').splitlines() if PKG in l and re.search(r'(StrictMode|Skipped [1-9]\d\d+ frames|OutOfMemory|ANR)',l)][:15]
if e: log('note log:\n'+'\n'.join(x[:220] for x in e))
log('DONE '+JOB)
