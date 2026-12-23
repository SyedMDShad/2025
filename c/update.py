# 1.1 beside SYED Internet, then straight to the new version; then 2.1 to the new version
def files(): return {f:root(f'/data/data/{PKG}/files/{f}') for f in sh(f'ls /data/data/{PKG}/files').split() if f.endswith('.json') and 'copy' not in f}
def plant(name,obj): 
    own=sh(f'stat -c %U /data/data/{PKG}').strip(); open('/tmp/x.json','w').write(json.dumps(obj)); adb('push','/tmp/x.json','/data/local/tmp/x.json')
    for f in (name+'.json',name+'-copy.json'): sh(f'cp /data/local/tmp/x.json /data/data/{PKG}/files/{f}; chown {own}:{own} /data/data/{PKG}/files/{f}; restorecon /data/data/{PKG}/files/{f}')
now=int(time.time()*1000)
ok('install SYED Internet 1.0',install('apk/internet.apk')==True); sh('appops set bd.shad.internet GET_USAGE_STATS allow'); sh('am start -n bd.shad.internet/.MainActivity'); time.sleep(6)
real=PKG; PKG='bd.shad.internet'; sh('am force-stop bd.shad.internet'); plant('speedtests',{'items':[{'t':now-86400000*9,'d':91.5,'u':22.5,'p':18}]}) ; PKG=real
sh('am start -n bd.shad.internet/.MainActivity'); time.sleep(4)
log('note Internet files: '+' '.join(sh('ls /data/data/bd.shad.internet/files').split()))
for old in ('p11','p21'):
    if old=='p21': adb('uninstall',PKG); sh('logcat -b all -c')
    ok('install '+old,install(f'apk/{old}.apk')==True); grant(); log(f'note {old} opens in {launch()} ms'); shot(old+' before'); time.sleep(6); sh('am force-stop '+PKG)
    f=files(); log(f'note {old} files: '+' '.join(sorted(f)))
    plant('privacylog',{'items':[{'t':now-86400000*20,'k':'camera','p':'com.android.chrome','x':'Keptmark camera used by Chrome'}]+(json.loads(f['privacylog.json'])['items'] if 'privacylog.json' in f else [])})
    if old=='p21': plant('usage',{'phone':{'2026-08-05':[111000000,222000000,0],**(json.loads(f['usage.json']).get('phone',{}) if 'usage.json' in f else {})},'mac':{'2026-08-05':333000000}})
    if old=='p21': pref('look_id','gold','string'); pref('look_mode',2); pref('look_style',0)
    launch(); time.sleep(3); sh('am force-stop '+PKG); b=files(); pb=root(f'/data/data/{PKG}/shared_prefs/mp.xml'); log('note log now: '+b.get('privacylog.json','-')[:160])
    ok(f'update {old} to new',install('apk/new.apk')==True); t=launch(); log(f'note new opens in {t} ms after the update'); alive('open after update'); time.sleep(8); shot('new after '+old); sh('input keyevent 3'); time.sleep(1); sh('am force-stop '+PKG); a=files(); pa=root(f'/data/data/{PKG}/shared_prefs/mp.xml')
    lost=[]
    for k,v in b.items():
        try: x=json.loads(v); y=json.loads(a.get(k,'null'))
        except Exception as e: lost.append(k+' unreadable'); continue
        if isinstance(x,dict) and isinstance(x.get('items'),list): x=x['items']; y=(y or {}).get('items')
        if isinstance(x,list): lost+=[f'{k} {json.dumps(i)[:80]}' for i in x if i not in y][:3] if isinstance(y,list) else [k]
        elif isinstance(x,dict): lost+=[f'{k}:{i}' for i in x if i not in (y or {})][:3]
    ok(f'all kept data still there after {old}',not lost,lost if lost else f'{len(b)} files')
    ok('planted log line kept','Keptmark' in a.get('privacylog.json','')+''.join(a.values()))
    miss=[k for k in re.findall(r'name="([^"]+)"',pb) if f'name="{k}"' not in pa]; ok(f'settings kept after {old}',not miss,miss if miss else '')
    if old=='p21': log('note look: '+str(re.findall(r'<[^>]*name="look_[^>]*>[^<]*',pa)))
    if old=='p21': u=json.loads(a['usage.json']); ok('old usage day kept',u['phone'].get('2026-08-05',[0])[0]==111000000 and u['mac'].get('2026-08-05')==333000000)
    if old=='p11': log('note files after: '+' '.join(sorted(a))); ok('SYED Internet speed test came over','91.5' in a.get('speedtests.json',''),a.get('speedtests.json','-')[:120])
    sh('am start -n '+PKG+'/.MainActivity'); time.sleep(3); go('more'); w=page('More after '+old,1); 
    if old=='p21': nomac('More after 2.1 with old Mac data',w)
sh('logcat -c'); o=sh(f'cmd package compile -m verify -f {PKG}',200); v=[l for l in sh('logcat -d').splitlines() if re.search(r'(Verifier rejected|failed to verify|Verification error).*bd.shad|(Verifier rejected|failed to verify).*com.shad',l)]; ok('Android accepts every class of the app','Success' in o and not v,(o.strip()+' '+' '.join(v))[:600])
sheet('update')
