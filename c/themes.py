install('apk/new.apk'); install('apk/torch-a.apk'); launch(); grant(); launch(); traffic(); time.sleep(4)
N=['Royal Purple','Glass','Midnight','Ocean','Emerald','Sunset','Gold','Neon','Paper','Mono','Rose','Auto','Chalk','Pastel']
def appear():
    if any(x=='Layout' for x in words()): return True
    tap('Settings',scroll=0); time.sleep(.8); tap('Appearance',scroll=2); time.sleep(1); return any(x=='Layout' for x in words())
ok('Appearance opens from Home',appear()); shot('Appearance')
for st in ('Compact','Dashboard','Bento','Pastel','Classic'):
    topp(); ok('choose layout '+st,tap(st,scroll=1)); time.sleep(1.5); alive('layout '+st); ok('still on Appearance after '+st,any(x=='Layout' for x in words())); shot('after '+st)
for mode in ('Dark','Light'):
    topp(); x=tap(mode,scroll=2); time.sleep(1.5); ok('mode '+mode,x)
    for n in N:
        k=False
        for i in range(9):
            a=[a for a in nodes() if a[1] in (n,n+', chosen') and a[2][3]-a[2][1]>480 and 250<(a[2][1]+a[2][3])//2<2150]
            if a: d.click((a[0][2][0]+a[0][2][2])//2,(a[0][2][1]+a[0][2][3])//2); k=True; time.sleep(1.8); break
            if i==0: topp()
            else: d.swipe(540,1700,540,900,0.12); time.sleep(.3)
        ok(f'theme {n} {mode}',k); alive(f'theme {n} {mode}'); go('home',1.8); shot(f'{n} {mode}')
        if n in ('Glass','Paper','Neon','Gold'): go('privacy',1.6); shot(f'{n} {mode} p2')
        if n in ('Glass','Rose'): pref('look_style',2); launch(); time.sleep(2); shot(f'{n} {mode} tiles'); pref('look_style',0); launch()
        go('home',.6); appear()
# fast switching while numbers arrive
for r in range(3):
    for st in ('Compact','Bento','Dashboard','Pastel','Classic'): topp(); tap(st,scroll=1,w=.4)
time.sleep(2); alive('fast layout switching')
# follow the phone
topp(); tap('Phone',scroll=2); time.sleep(1); sh('cmd uimode night no'); time.sleep(4); shot('phone light'); sh('cmd uimode night yes'); time.sleep(4); shot('phone dark'); alive('follow the phone')
im=[i for n,i in SH[-2:]]; br=[sum(i.resize((1,1)).getpixel((0,0))) for i in im]; ok('follows the phone light and dark',br[0]>br[1]+150,br)
# large text
sh('settings put system font_scale 1.3'); 
for st in (0,3,4):
    pref('look_style',st); launch(); time.sleep(3)
    for k in ('home','privacy','more'): go(k,1.5); page(f'large text {st} {k}',3,8)
go('home'); tap('Settings',scroll=0); page('large text settings',3,8); sh('settings put system font_scale 1.0')
# turned phone, and memory pressure
sh('settings put system accelerometer_rotation 0; settings put system user_rotation 1'); time.sleep(3); go('home'); shot('sideways'); alive('sideways'); sh('settings put system user_rotation 0')
sheet('themes')
