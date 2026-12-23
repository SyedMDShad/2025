ok('install',install('apk/new-t.apk')==True); ok('install helper',install('apk/shots.apk')==True); launch(); grant(); launch(); traffic(); time.sleep(8)
import shutil
for st,look,mode in ((4,'pastel',1),(3,'pastel',1),(2,'midnight',2),(4,'glass',2)):
    pref('look_style',st); pref('look_id',look,'string'); pref('look_mode',mode); launch(); time.sleep(5); d.press('home')
    log(sh(f'am instrument -w bd.shad.shots/.R',240)[-3000:]); nm=f'{st}{look}{mode}'; adb('pull',f'/data/data/{PKG}/files/shots','/tmp/'+nm)
    fs=sorted(glob.glob(f'/tmp/{nm}/*.png')); by={}
    for f in fs: by.setdefault(os.path.basename(f).split('-')[0],[]).append(f)
    names=list(by); ok('widgets drawn '+nm,len(names)>15,len(names))
    for k in range(0,len(names),6):
        rows=[[Image.open(f).convert('RGBA') for f in by[n]] for n in names[k:k+6]]; W=max(sum(i.width+16 for i in r) for r in rows); H=sum(max(i.height for i in r)+30 for r in rows); o=Image.new('RGBA',(W,H),(110,125,150,255)); dr=ImageDraw.Draw(o); y=0
        for n,r in zip(names[k:k+6],rows):
            dr.text((6,y+4),n,fill='white'); x=8
            for i in r: o.alpha_composite(i,(x,y+20)); x+=i.width+16
            y+=max(i.height for i in r)+30
        o.convert('RGB').save(f'out/w-{nm}-{k//6+1}.jpg',quality=85)
