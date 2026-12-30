# Makes the soundtracks of the video studio from nothing but sums: our own work, no samples and no outside melodies.
import numpy as np, subprocess, wave, os, sys, hashlib, json
R=44100
def f(m): return 440*2**((m-69)/12)
class Song:
    def __init__(s,bpm,bars,seed,beats=4): s.b=60/bpm; s.n=int(round(bars*beats*s.b*R)); s.dry=np.zeros((s.n,2)); s.wet=np.zeros((s.n,2)); s.r=np.random.default_rng(seed); s.beats=beats; s.bars=bars
    def put(s,x,at,vol=1,pan=0,wet=.3):
        i=int(at*R)%s.n; L=np.cos((pan+1)*np.pi/4)*vol; Q=np.sin((pan+1)*np.pi/4)*vol
        idx=(i+np.arange(len(x)))%s.n; st=np.stack([x*L,x*Q],1)
        np.add.at(s.dry,idx,st*(1-wet)); np.add.at(s.wet,idx,st*wet)
    def out(s,rev=2.2,bright=6000):
        t=np.arange(int(rev*1.6*R))/R; ir=s.r.normal(size=(len(t),2))*np.exp(-t*6.9/rev)[:,None]; k=np.fft.rfftfreq(len(t),1/R)
        ir=np.fft.irfft(np.fft.rfft(ir,axis=0)*(1/(1+(k/bright)**2))[:,None],len(t),axis=0); ir/=np.sqrt((ir**2).sum(0))
        z=np.zeros((s.n,2)); m=min(s.n,len(t)); z[:m]=ir[:m]; w=np.fft.irfft(np.fft.rfft(s.wet,axis=0)*np.fft.rfft(z,axis=0),s.n,axis=0)
        x=s.dry+w*.9; x-=x.mean(0); K=np.fft.rfftfreq(s.n,1/R); x=np.fft.irfft(np.fft.rfft(x,axis=0)*(K**2/(K**2+35**2))[:,None],s.n,axis=0)
        x/=np.sqrt((x**2).mean())/0.13; return np.tanh(x*1.1)/1.1*0.92
def env(n,a,r): e=np.ones(n); A=max(1,int(a*R)); Q=max(1,int(r*R)); A=min(A,n//2); Q=min(Q,n//2); e[:A]=np.sin(np.linspace(0,np.pi/2,A))**2; e[-Q:]*=np.cos(np.linspace(0,np.pi/2,Q))**2; return e
def pad(m,d,dark=1.6):
    t=np.arange(int(d*R))/R; o=np.zeros(len(t)); w=f(m)
    for det in (-.10,.0,.10):
        for h in range(1,9):
            if w*h<9000: o+=np.sin(2*np.pi*w*h*2**(det/12)*t+h*det*9)/h**dark
    return o*env(len(t),d*.3,d*.35)*.16
def piano(m,d=2.6,v=.8):
    t=np.arange(int(d*R))/R; o=np.zeros(len(t)); w=f(m)
    for h in range(1,11):
        q=w*h*np.sqrt(1+.0004*h*h)
        if q<10000: o+=np.sin(2*np.pi*q*t)*np.exp(-t*(1.1+.55*h)*(w/260)**.4)/h**(1.9-.6*v)
    o[:200]*=np.linspace(0,1,200); return o*env(len(t),.002,.25)*.5
def pluck(m,d=1.8,br=.5):
    n=int(d*R); p=max(2,int(R/f(m))); r=np.random.default_rng(int(m)*7+1); b=r.uniform(-1,1,p); b=np.convolve(np.r_[b,b],np.ones(3)/3,'same')[:p]; o=np.empty(n); i=0
    while i<n: k=min(p,n-i); o[i:i+k]=b[:k]; i+=p; b=(b*(.5+br*.5)+np.roll(b,1)*(.5-br*.5))*.996
    return o*env(n,.002,.2)*.6
def bell(m,d=2.5):
    t=np.arange(int(d*R))/R; w=f(m); return sum(np.sin(2*np.pi*w*a*t)*np.exp(-t*b)*c for a,b,c in((1,1.6,1),(2.76,3.4,.35),(5.4,6,.16)))*env(len(t),.002,.3)*.4
def flute(m,d):
    t=np.arange(int(d*R))/R; w=f(m); vib=np.sin(2*np.pi*4.8*t)*np.clip(t*2-.4,0,1)*.0035; ph=2*np.pi*w*np.cumsum(1+vib)/R; air=np.random.default_rng(int(m)).normal(size=len(t)); air=np.convolve(air,np.ones(9)/9,'same')*.05
    return (np.sin(ph)+.28*np.sin(2*ph)+.1*np.sin(3*ph)+air)*env(len(t),.09,.16)*.34
def bass(m,d): t=np.arange(int(d*R))/R; w=f(m); return (np.sin(2*np.pi*w*t)+.3*np.sin(4*np.pi*w*t)+.1*np.sin(6*np.pi*w*t))*np.exp(-t*.9)*env(len(t),.008,.08)*.6
def kick(v=1): t=np.arange(int(.32*R))/R; return np.sin(2*np.pi*(46*t+42*(1-np.exp(-t*28))/28))*np.exp(-t*11)*v
def hiss(d,lo,dec,seed=3): n=int(d*R); x=np.random.default_rng(seed).normal(size=n); K=np.fft.rfftfreq(n,1/R); x=np.fft.irfft(np.fft.rfft(x)*(K**4/(K**4+lo**4)),n); return x*np.exp(-np.arange(n)/R*dec)
def clap(): x=hiss(.22,900,24,5); k=int(.011*R); y=x.copy(); y[k:]+=x[:-k]*.7; return y*.35
def tom(m): t=np.arange(int(.5*R))/R; w=f(m); return np.sin(2*np.pi*(w*t+w*.5*(1-np.exp(-t*20))/20))*np.exp(-t*7)*.8
PENT=[0,2,4,7,9]; MIN=[0,3,5,7,10]
def tri(root,q): return [root,root+(3 if q=='m' else 4),root+7]
def melody(s,chords,scale,key,play,density,vol,wet=.45,oct=0,step=.5):
    """a small phrase that comes back: A A' B A"""
    r=s.r; per=int(s.beats/step); note=2+int(r.integers(0,3)); ph={}
    for name in 'AB':
        l=[]
        for bar in range(2):
            for i in range(per):
                if (i==0 and r.random()<.9) or r.random()<density: note=int(np.clip(note+r.choice([-2,-1,-1,1,1,2]),-1,8)); l.append((bar*s.beats+i*step,note))
        ph[name]=l
    form='AABA'; tot=s.bars//2
    for p in range(tot):
        if p%8==7: continue
        l=ph[form[p%4]]
        for j,(b,k) in enumerate(l):
            end=l[j+1][0] if j+1<len(l) else 2*s.beats; o,i=divmod(k,5); m=key+12*o+scale[i]+oct; ch=chords[int(p*2+b//s.beats)%len(chords)]
            if b%s.beats==0: m=min((c+12*q for c in ch for q in range(-1,4)),key=lambda c:abs(c-m))
            play(s,m,(p*2*s.beats+b)*s.b,min(end-b,3)*s.b,vol,wet)
P_piano=lambda s,m,t,d,v,w:s.put(piano(m,max(1.4,d*1.5)),t,v,.1,w); P_flute=lambda s,m,t,d,v,w:s.put(flute(m,max(.25,d*.96)),t,v,-.1,w); P_bell=lambda s,m,t,d,v,w:s.put(bell(m),t,v,.25,w); P_pluck=lambda s,m,t,d,v,w:s.put(pluck(m,2),t,v,.15,w)
def chords(k,l): return [tri(k+a,q) for a,q in l]
MAJ1=[(0,'M'),(7,'M'),(9,'m'),(5,'M')]; MAJ2=[(0,'M'),(5,'M'),(9,'m'),(7,'M')]; MAJ3=[(5,'M'),(0,'M'),(7,'M'),(9,'m')]; MIN1=[(0,'m'),(8,'M'),(3,'M'),(10,'M')]; MIN2=[(0,'m'),(5,'m'),(8,'M'),(7,'M')]
def pads(s,ch,vol,oct=0,dark=1.6):
    for b in range(s.bars):
        for i,m in enumerate(ch[b%len(ch)]): s.put(pad(m+oct,s.beats*s.b*1.35,dark),(b*s.beats-.25)*s.b,vol,(i-1)*.6,.5)
def arp(s,ch,play,vol,pat,oct=0,step=.5,swell=True):
    for b in range(s.bars):
        c=ch[b%len(ch)]; c=[*c,c[0]+12,c[1]+12,c[2]+12]
        for i,k in enumerate(pat):
            if k is not None: play(s,c[k]+oct,(b*s.beats+i*step)*s.b,step*2*s.b,vol*(1 if i%2==0 else .75)*(.75+.25*np.sin(np.pi*(b%8)/8) if swell else 1),.3)
def low(s,ch,vol,hits=((0,2),(2,2)),oct=-24):
    for b in range(s.bars):
        for at,d in hits: s.put(bass(ch[b%len(ch)][0]+oct+(12 if ch[b%len(ch)][0]+oct<28 else 0),d*s.b),(b*s.beats+at)*s.b,vol,0,.08)
def beat(s,k=(),c=(),h=(),hv=.09,kv=.9,cv=.6,skip=0):
    K=kick(); C=clap(); H=hiss(.07,6500,70)
    for b in range(s.bars):
        if b%16<skip: continue
        for x in k: s.put(K,(b*s.beats+x)*s.b,kv,0,.04)
        for x in c: s.put(C,(b*s.beats+x)*s.b,cv,.05,.25)
        for x in h: s.put(H,(b*s.beats+x)*s.b,hv*(1 if x%1 else .7),.3,.08)
E8=[i*.5 for i in range(8)]
def sunny(): s=Song(112,24,1); c=chords(60,MAJ1); arp(s,c,P_pluck,.55,[0,2,3,2,4,2,3,1]); low(s,c,.8,((0,1.5),(2,1),(3,1))); beat(s,(0,2),(1,3),E8,skip=2); melody(s,c,PENT,72,P_bell,.42,.32); return s.out(1.2)
def picnic(): s=Song(124,28,12); c=chords(55,MAJ2); arp(s,c,P_pluck,.5,[0,3,2,3,1,3,2,3],oct=5-5); low(s,c,.75,((0,1),(2,1))); beat(s,(0,2.5),(1,3),(.5,1.5,2.5,3.5),.12,skip=4); melody(s,c,PENT,67,P_flute,.45,.42); return s.out(1.1)
def morning(): s=Song(72,16,3); c=chords(57,MAJ2); pads(s,c,.8); arp(s,c,P_piano,.4,[0,2,3,4,3,2,1,2]); melody(s,c,PENT,69,P_piano,.25,.55); low(s,c,.35,((0,3.5),)); return s.out(2.8)
def still(): s=Song(60,14,4); c=chords(53,MAJ3); pads(s,c,1,0,1.9); melody(s,c,PENT,65,P_bell,.14,.35,.7); melody(s,c,PENT,65,P_flute,.08,.25,.6); return s.out(4)
def rise(): s=Song(96,24,5); c=chords(60,MAJ3); pads(s,c,.6); arp(s,c,P_piano,.5,[0,2,3,2,4,3,2,1]); low(s,c,.8,((0,2),(2,1.5),(3.5,.5))); beat(s,(0,1.5,2),(3,),(.5,1,1.5,2.5,3,3.5),.06,.8,.4,skip=8); melody(s,c,PENT,72,P_piano,.3,.5); return s.out(2.2)
def road(): s=Song(104,24,6); c=chords(62,MAJ1); pads(s,c,.55); arp(s,c,P_pluck,.6,[0,2,4,2,5,2,4,2]); low(s,c,.8); beat(s,(0,1,2,3),(1,3),E8,.05,.75,.3,skip=4); melody(s,c,PENT,74,P_flute,.24,.36); return s.out(2)
def tale(): s=Song(78,18,7,3); c=chords(57,MIN1); pads(s,c,.7); arp(s,c,P_pluck,.55,[0,2,3,4,3,2]); low(s,c,.5,((0,2.5),)); melody(s,c,MIN,69,P_flute,.3,.45); return s.out(3)
def secret(): s=Song(70,16,8); c=chords(50,MIN2); pads(s,c,.95,0,1.8); low(s,c,.7,((0,3),(3,1))); arp(s,c,P_bell,.16,[3,None,4,None,5,None,4,None],12); T=tom(38); [s.put(T,(b*4+x)*s.b,.45,0,.5) for b in range(4,16) for x in(0,2.5)]; melody(s,c,MIN,62,P_piano,.14,.4,.6); return s.out(3.6)
def rainy(): s=Song(64,16,9); c=chords(57,MIN1); pads(s,c,.55); arp(s,c,P_piano,.45,[0,2,3,2,4,2,3,2]); melody(s,c,MIN,69,P_piano,.2,.6,.5); return s.out(3.2)
def letter(): s=Song(58,14,10); c=chords(52,MIN2); pads(s,c,.9,0,1.8); melody(s,c,MIN,64,P_flute,.2,.42,.6); arp(s,c,P_piano,.32,[0,None,2,None,3,None,2,None],12); return s.out(3.8)
def go(): s=Song(128,32,11); c=chords(57,MIN1); pads(s,c,.45); arp(s,c,P_pluck,.6,[0,3,2,4,0,3,2,5],0,.5); low(s,c,1,((0,.5),(.5,.5),(1.5,.5),(2,.5),(2.5,.5),(3.5,.5))); beat(s,(0,1,2,3),(1,3),(.5,1.5,2.5,3.5),.14,1,.5,skip=4); melody(s,c,MIN,69,P_bell,.36,.28); return s.out(1)
def drums():
    s=Song(100,24,13); H=hiss(.08,5000,60)
    for b in range(24):
        for x,m,v in((0,36,1),(.75,43,.5),(1.5,43,.55),(2,36,.9),(3,45,.6),(3.5,43,.5)): s.put(tom(m),(b*4+x)*s.b,v,(m-40)*.08,.25)
        if b%8>=4: [s.put(tom(48),(b*4+x)*s.b,.32,.4,.3) for x in(1,2.5,2.75,3.25)]
        [s.put(H,(b*4+x)*s.b,.07,-.4,.1) for x in E8]
        if b%4==0: s.put(tom(29),b*4*s.b,1.1,0,.5)
    return s.out(1.8)
# ── without music ──
def shaped(n,seed,g): r=np.random.default_rng(seed); K=np.fft.rfftfreq(n,1/R); z=np.fft.rfft(r.normal(size=(n,2)),axis=0)*g(np.maximum(K,1))[:,None]; x=np.fft.irfft(z,n,axis=0); return x/np.sqrt((x**2).mean())
def slow(n,seed,parts,lo,hi): r=np.random.default_rng(seed); t=np.arange(n)/n; y=sum(np.sin(2*np.pi*(k*t+r.random()))/k**.5 for k in range(1,parts)); y=(y-y.min())/(y.max()-y.min()); return (lo+(hi-lo)*y)[:,None]
def level(x,v=.1): return np.tanh(x/np.sqrt((x**2).mean())*v*1.1)/1.1
N=50*R
def rain():
    x=shaped(N,21,lambda k:(k/(k+400))*1/(1+(k/7000)**2))*slow(N,22,9,.7,1); r=np.random.default_rng(23)
    for _ in range(2600):
        i=int(r.integers(0,N)); d=int(.02*R); w=r.uniform(1500,5200); t=np.arange(d)/R; y=np.sin(2*np.pi*w*t)*np.exp(-t*r.uniform(200,500))*r.uniform(.2,1.6); p=r.random(); idx=(i+np.arange(d))%N; x[idx,0]+=y*p; x[idx,1]+=y*(1-p)
    return level(x)
def sea():
    x=shaped(N,31,lambda k:1/(1+(k/500)**1.1)); y=shaped(N,32,lambda k:(k/(k+900))/(1+(k/6000)**2)); t=np.arange(N)/N; q=.5+.5*np.sin(2*np.pi*(6*t)+1.2*np.sin(2*np.pi*2*t)); return level(x*(.35+.65*q[:,None]**1.5)+y*.8*np.roll(q,int(.6*R))[:,None]**4,.11)
def wind():
    o=np.zeros((N,2))
    for i,(w,b) in enumerate(((260,90),(480,130),(900,260))): o+=shaped(N,41+i,lambda k:1/(1+((k-w)/b)**2))*slow(N,45+i,12,.05,1)/(i+1)
    return level(o+shaped(N,49,lambda k:1/(1+(k/180)**2))*.4*slow(N,50,8,.3,1))
def stream():
    x=shaped(N,51,lambda k:(k/(k+500))/(1+(k/3500)**2)); r=np.random.default_rng(52)
    for _ in range(3800):
        i=int(r.integers(0,N)); d=int(r.uniform(.02,.07)*R); w=r.uniform(400,1500); t=np.arange(d)/R; y=np.sin(2*np.pi*(w*t+w*r.uniform(1,5)*t*t))*np.hanning(d)*r.uniform(.3,1.7); p=r.random(); idx=(i+np.arange(d))%N; x[idx,0]+=y*p; x[idx,1]+=y*(1-p)
    return level(x)
def birds():
    x=shaped(N,61,lambda k:1/(1+(k/300)**1.3))*.12; r=np.random.default_rng(62); kinds=[(2600,3600,.09,4),(4200,3300,.13,3),(3100,5200,.05,7),(5200,4600,.06,5)]
    for _ in range(46):
        a,b,d,c=kinds[int(r.integers(0,4))]; at=r.uniform(0,49); v=r.uniform(.15,.9); p=r.random(); z=r.uniform(.94,1.06)
        for j in range(c):
            n=int(d*R); t=np.linspace(0,1,n); w=(a+(b-a)*t+180*np.sin(2*np.pi*t*3))*z; y=np.sin(2*np.pi*np.cumsum(w)/R)*np.hanning(n)*v
            for e,g in((0,1),(.09,.25),(.19,.12)): idx=(int((at+j*d*1.5+e)*R)+np.arange(n))%N; x[idx,0]+=y*p*g; x[idx,1]+=y*(1-p)*g
    return level(x,.075)
def night():
    x=shaped(N,71,lambda k:1/(1+(k/400)**1.4))*.18; t=np.arange(N)/R
    for w,rate,g,p in((4300,2,.5,.25),(4700,1.52,.35,.8),(3900,2.6,.22,.5)):
        rate=round(rate*50)/50; ph=(t*rate)%1; e=np.where(ph<.42,np.sin(np.pi*np.clip(ph/.42,0,1))*(.5+.5*np.sin(2*np.pi*ph*rate**-1*32))**2,0); y=np.sin(2*np.pi*w*t)*e*g; x[:,0]+=y*(1-p); x[:,1]+=y*p
    return level(x,.07)
L=[("happy","sunny",sunny),("happy","picnic",picnic),("calm","morning",morning),("calm","still",still),("hope","rise",rise),("hope","road",road),("story","tale",tale),("story","secret",secret),("sad","rainy",rainy),("sad","letter",letter),("strong","go",go),("strong","drums",drums),("nature","rain",rain),("nature","sea",sea),("nature","wind",wind),("nature","stream",stream),("nature","birds",birds),("nature","night",night)]
if __name__=='__main__':
    os.makedirs(sys.argv[1],exist_ok=True)
    for g,n,fn in L:
        x=fn(); p=f'/tmp/w/{n}.wav'; w=wave.open(p,'wb'); w.setnchannels(2); w.setsampwidth(2); w.setframerate(R); w.writeframes((np.clip(x,-1,1)*32000).astype('<i2').tobytes()); w.close(); o=f'{sys.argv[1]}/{n}.m4a'
        subprocess.run(['ffmpeg','-y','-v','error','-i',p,'-c:a','aac','-b:a','112k','-map_metadata','-1','-fflags','+bitexact','-movflags','+faststart',o],check=True); os.remove(p); b=open(o,'rb').read(); print(g,n,len(x)*1000//R,len(b),hashlib.sha256(b).hexdigest(),round(float(np.abs(x).max()),2),round(float(np.sqrt((x**2).mean())),3),flush=True)
