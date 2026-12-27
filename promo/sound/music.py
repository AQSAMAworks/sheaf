"""The film's score, sound effects and mix, written in numpy. Every cue is a time in the film.

    python music.py <bloodshot checkout> <out.wav>
"""
import numpy as np, soundfile as sf, sys, pathlib
from scipy.signal import butter, sosfilt, fftconvolve, lfilter
from scipy.ndimage import maximum_filter1d, uniform_filter1d
HERE=pathlib.Path(__file__).parent; B=sys.argv[1]+"/assets/sfx/"
SR=48000; DUR=67.6; N=int(SR*DUR); rng=np.random.default_rng(7)
music=np.zeros((N,2)); fx=np.zeros((N,2)); wet=np.zeros((N,2))
def T(d): return np.arange(int(d*SR))/SR
def lp(x,f,o=2): return sosfilt(butter(o,min(f,23000)/(SR/2),output="sos"),x,axis=0)
def hp(x,f,o=2): return sosfilt(butter(o,f/(SR/2),"high",output="sos"),x,axis=0)
def bp(x,a,b): return sosfilt(butter(2,[a/(SR/2),b/(SR/2)],"band",output="sos"),x,axis=0)
def put(bus,x,at,g=1.,pan=0.,send=0.):
    i=int(round(at*SR))
    if i<0: x=x[-i:]; i=0
    if x.ndim==1: x=np.stack([x*np.cos((pan+1)*np.pi/4),x*np.sin((pan+1)*np.pi/4)],1)*1.414
    n=min(len(x),N-i)
    if n<=0: return
    bus[i:i+n]+=x[:n]*g
    if send: wet[i:i+n]+=x[:n]*g*send
def m(n): return 440*2**((n-69)/12)
def saw(f,t,d=.0,ph=None):
    p=(f*(1+d)*t+(rng.random() if ph is None else ph))%1; return 2*p-1
def env(t,a,d,D):
    e=np.minimum(1,t/max(a,1e-4))*np.exp(-t/d); r=np.minimum(1,(D-t)/.01).clip(0); return e*r
# ---------- instruments
def kick(g=1): t=T(.42); return np.tanh(2.2*np.sin(2*np.pi*(47*t+ 118*.034*(1-np.exp(-t/.034))))*np.exp(-t/.16))*np.minimum(1,(.42-t)/.03)
def heart(): 
    t=T(.36); return lp(np.sin(2*np.pi*(44*t+60*.03*(1-np.exp(-t/.03))))*np.exp(-t/.085)*np.minimum(1,t/.004),240)
def clap():
    t=T(.32); n=rng.normal(size=(len(t),2)); e=sum(np.exp(-np.maximum(t-k,0)/.008)*(t>=k) for k in(0,.011,.022))*.5+np.exp(-t/.075)*(t>.03)*.7
    return bp(n*e[:,None],900,6500)*.8
def hat(d=.03): t=T(d*5); return hp(rng.normal(size=len(t))*np.exp(-t/d),7800)
def pluck(n,d=.22,br=3200):
    t=T(d*4); x=saw(m(n),t,.002)+saw(m(n),t,-.002)+.5*np.sign(np.sin(2*np.pi*m(n)*t)); hi=lp(x,br); lo=lp(x,700); k=np.exp(-t/(d*.35))
    return (hi*k+lo*(1-k))*env(t,.002,d,d*4)*.33
def bell(n,d=.9): t=T(d*3); f=m(n); return (np.sin(2*np.pi*f*t+1.6*np.exp(-t/.12)*np.sin(2*np.pi*f*3.01*t))+.3*np.sin(2*np.pi*f*2*t))*env(t,.002,d,d*3)*.4
def pad(notes,d,cut=1100,a=.05,r=.25,w=.006):
    t=T(d); L=np.zeros(len(t)); R=L.copy()
    for n in notes:
        for k,dt in enumerate((-w,-w/2.3,w/2.7,w)):
            s=saw(m(n),t,dt); 
            if k%2: L+=s; R+=.35*s
            else: R+=s; L+=.35*s
    x=lp(np.stack([L,R],1)/len(notes)*.30,cut); e=np.minimum(1,t/a)*np.clip((d-t)/r,0,1); return x*e[:,None]
def bass(n,d,cut=420): t=T(d); f=m(n); x=.75*np.sin(2*np.pi*f*t)+lp(saw(f,t,0,.0)+saw(f,t,.004,.3),cut)*.45; return np.tanh(1.5*x)*np.minimum(1,t/.004)*np.clip((d-t)/.02,0,1)*.6
def boom(d=2.2): t=T(d); x=np.sin(2*np.pi*(33*t+90*.07*(1-np.exp(-t/.07))))*np.exp(-t/(d*.28)); n=lp(rng.normal(size=len(t))*np.exp(-t/.10),900)*.8; return np.tanh(1.9*(x+n))*np.clip((d-t)/.1,0,1)
def whoosh(d,up=True,f0=300,f1=7000):
    t=T(d); n=rng.normal(size=(len(t),2)); k=t/d if up else 1-t/d; out=np.zeros_like(n); bands=np.geomspace(f0,f1,7)
    for i in range(6): c=(i+.5)/6; out+=bp(n,bands[i],bands[i+1])*np.exp(-((k-c)/.2)**2)[:,None]
    e=(t/d)**1.6 if up else (1-t/d)**1.6; return out*e[:,None]*np.clip((d-t)/.012,0,1)[:,None]*.9
def riser(d,n=50): 
    t=T(d); f=m(n)*2**(t/d*1.0); p=np.cumsum(f)/SR; x=(2*(p%1)-1)+(2*((p*1.008)%1)-1); return lp(x*.25,2600)*(t/d)**2.2*np.clip((d-t)/.01,0,1)
def load(n):
    x,_=sf.read(B+n+".wav"); return x if x.ndim==2 else np.stack([x,x],1)
W={k:load(k) for k in("click","confirm","send","shutter","swoosh","thock")}
def pitch(x,r): idx=np.arange(0,len(x)-1,r); return np.stack([np.interp(idx,np.arange(len(x)),x[:,c]) for c in(0,1)],1)
def key(at,g=.34): put(fx,pitch(W["thock"],rng.uniform(.92,1.25)),at,2.2*g*rng.uniform(.75,1.1),0,.05)
def square(f,t,duty=.5): return np.where((f*t)%1<duty,1.,-1.)*.25

# ---------- act one
P=60/72
for k in range(0,int(31.3/P)+1):                       # the heart, in step with the picture
    at=k*P
    if 18.6<at<20.4 or 28.6<at<30.3 and k%2: continue
    g=.95 if at<3.4 else .75
    put(music,heart(),at,g); put(music,heart(),at+.28*P,g*.62)
def drone(a,b,n,g,c0,c1):
    t=T(b-a); x=np.stack([saw(m(n),t,-.003)+saw(m(n+12),t,.002)*.4+saw(m(n+7),t,.001)*.25,saw(m(n),t,.003)+saw(m(n+12),t,-.002)*.4+saw(m(n+7),t,-.001)*.25],1)*.3
    k=np.linspace(0,1,len(t))[:,None]; x=lp(x,c0)*(1-k)+lp(x,c1)*k
    put(music,x*(np.minimum(1,t/.6)*np.clip((b-a-t)/.05,0,1)*(.8+.2*np.sin(2*np.pi*.6*t)))[:,None],a,g,0,.15)
drone(0,3.40,26,.40,150,240); drone(3.40,10.0,26,.55,220,420); drone(10.0,15.94,26,.62,380,900)
put(music,pad([50,53,57],6.5,520,.8,.3),3.4,.35,0,.3); put(music,pad([50,53,58],3.9,700,.4,.2),10.0,.40,0,.3); put(music,pad([49,52,58,61],2.05,1100,.2,.03),13.9,.5,0,.3)
for k,at in enumerate(np.arange(3.4167,15.9,P/4)):       # a pulse that never quite arrives
    lvl=np.interp(at,[3.4,10,13.9,15.9],[.10,.22,.34,.52]); 
    if 11.72<at<13.9 and k%4 in(1,3): continue
    put(music,bass([38,38,41,38,38,36,38,40][k%8]-0,P/4*.8,np.interp(at,[3.4,15.9],[240,1200])),at,lvl)
    if at>7.6: put(music,hat(.012),at,.055*np.interp(at,[7.6,15.9],[.4,1.2]),.3*(-1)**k)
# 01 typing
starts=[1.56,1.77,1.97,2.31,2.48,2.73]; firsts=[0,2,7,14,16,22,27]
for i,s in enumerate(starts):
    for j in range(firsts[i+1]-firsts[i]): key(s+j*.032,.30)
put(fx,whoosh(.5),2.92,.30)
# 02 03 the doors
for at,h,nt in((3.44,4.62,74),(5.62,6.82,73)):
    put(fx,W["swoosh"],at-.06,.35,0,.1); put(fx,whoosh(.34),h-.34,.45)
    put(fx,boom(1.0),h,.55,0,.15); put(fx,W["shutter"],h,.9,0,.2); put(fx,bell(nt,.35),h+.03,.35,.5,.5); put(fx,pitch(W["click"],1.4),h+.42,.4,.0)
put(fx,W["thock"],7.94,1.0,0,.1); put(fx,pitch(W["thock"],.6),7.96,.9); put(fx,whoosh(.7,False,500,6000),9.30,.6,0,.1); put(fx,pitch(W["thock"],.7),9.98,.4)
for k in range(3): put(fx,pitch(W["click"],1.1+.1*k),9.02+.1*k,.18)
put(fx,W["swoosh"],10.02,.4); put(fx,pitch(W["click"],.8),10.84,.5)
for k,n in enumerate([74,72,69,65,62,58,53]): put(fx,bell(n,.18),11.02+.075*k,.34,-.6+.2*k,.35)
for q in np.arange(11.8,13.9,.2): put(fx,pitch(W["click"],1.7),q,.16)
for k,q in enumerate(np.arange(12.9,13.7,.2)): put(fx,bass(38+k,.11,900),q,.8); put(fx,lp(rng.normal(size=4800)*np.hanning(4800),1500),q,.35)
r=13.98; k=0
while r<15.86: put(fx,bell([74,77,81,82,86,79,73][k%7]+(k//7)%2*12,.09),r,.17,rng.uniform(-.8,.8),.25); r+=np.interp(r,[14,15.8],[.13,.028]); k+=1
put(fx,boom(1.0),14.92,.6,0,.2)
# 08 hope, briefly, then 2009
put(music,pad([53,57,60,64,69],2.72,2600,.25,.05),15.94,.85,0,.4); put(music,bass(29,2.6,300),15.96,.7)
for k,n in enumerate([77,81,84,88,89,93]): put(fx,bell(n,.6),16.58+.07*k,.24,-.5+.2*k,.5)
put(fx,W["confirm"],17.0,.7,0,.25)
t=T(.34); put(fx,lp(saw(1,np.cumsum(m(53)*(1-t/.34)**1.6)/SR,0,0),1500)*.5*np.clip(1-t/.34,0,1),18.54,.8)     # the tape stops
put(fx,pitch(W["click"],.7),18.90,.9)
tune=[62,0,65,69,67,65,64,0,62,0,57,0,62,0]
for k,n in enumerate(tune):
    if n: t=T(.088); put(fx,square(m(n+12),t,.25)*np.clip((.088-t)/.01,0,1),18.92+k*.098,.42); t2=T(.09); put(fx,square(m([38,45][k%2]),t2)*np.clip((.09-t2)/.01,0,1),18.92+k*.098,.36)
# 09 the long look
drone(20.36,24.2,26,.6,300,1700); put(music,pad([50,53,57,60],3.86,1600,.3,.1),20.36,.45,0,.3)
for k,at in enumerate(np.arange(20.36,24.15,P/4)):
    g=np.interp(at,[20.4,22.7,24.1],[.35,.6,.3]); put(music,pluck([62,65,69,74,72,69,65,60][k%8]+(12 if k%16>7 else 0),.10,1800),at,g*.8,.5*(-1)**k,.3); put(fx,pitch(W["click"],1.5 if k%2 else 1.9),at,.18)
    put(music,bass([38,38,36,34][(k//4)%4],P/4*.8,700),at,.42)
put(fx,whoosh(3.4,True,200,5000),20.5,.22)
t=T(1.3); f=m(50)*2**(-t/1.3*.6); put(fx,lp((2*((np.cumsum(f)/SR)%1)-1)*.4,1300)*np.minimum(1,t/.05)*np.exp(-t/.8),22.86,.6,0,.3); put(fx,boom(1.2),22.86,.55,0,.2)
# 10 the list: four notes of the theme, played alone
theme=[62,65,69,72]
for at,n in zip((24.28,25.14,25.94,27.26),theme):
    put(fx,W["thock"],at-.10,.9); put(fx,bell(n+12,1.1),at,.55,0,.6); put(music,pad([n-12,n-5],1.7,900,.02,.8),at,.55,0,.4); put(music,bass(n-24,.8,260),at,.5)
# 11
put(music,pad([49,50,56],1.9,600,1.3,.02),28.6,.6,0,.2); put(fx,riser(1.2,44),29.27,.55); put(fx,whoosh(.55),29.93,.6)
put(fx,boom(2.4)[:int(.94*SR)],30.48,1.25,0,.35); put(music,pad([38,45,50,56],.94,2600,.005,.02,.012),30.48,1.0,0,.2); put(fx,W["shutter"],30.48,.7,0,.2)
# 12 nothing but a caret
for at in(31.42,32.37): pass
for at in[32.16,32.21,32.26,32.88,33.06,33.10,33.14,33.18,33.25,33.29,33.33]: key(at,.42)
put(fx,heart(),31.9,.5); put(fx,heart(),32.05,.3); put(fx,heart(),33.62,.5); put(fx,heart(),33.77,.3); put(fx,whoosh(.62),33.62,.7); put(fx,riser(.6,50),33.64,.5)
# ---------- act two
D0=34.24; BPM=111.7; b=60/BPM; bar=4*b
prog=[(34,[58,62,65,69]),(29,[57,60,65,69]),(36,[55,60,64,67]),(38,[57,62,65,69])]          # Bb F C Dm
def lvl(at): # who plays when: kick, hats, arp, pad, bass
    if at<43.05: return (1,1,1,1,1)
    if at<44.40: return (0,0,0,.45,0)
    if at<49.28: return (1,1,1,1,1)
    if at<50.50: return (0,0,.0,.0,0)
    if at<51.68: return (1,1,1,1,1)
    if at<54.40: return (.0,.5,.8,.6,.35)
    if at<56.0: return (1,1,1,1,1)
    if at<60.2: return (1,.9,.55,.8,1)
    if at<62.42: return (0,.4,.7,.7,0)
    return (0,0,0,0,0)
KS=[]; mu=np.zeros((N,2)); dr=np.zeros((N,2)); arp=np.zeros((N,2))
def add(bus,x,at,g,pan=0.): put(bus,x,at,g,pan)
nb=int((62.42-D0)/bar)+1
for i in range(nb):
    s=D0+i*bar; root,ch=prog[i%4]
    for q in range(16):
        at=s+q*b/4
        if at>=62.40: break
        K,H,A,Pd,Bs=lvl(at)
        if q%4==0 and K: KS.append(at); add(dr,kick(),at,.95*K)
        if q in(4,12) and K: add(dr,clap(),at,.30)
        if H: add(dr,hat(.05 if q%4==2 else .018),at,(.105 if q%4==2 else .045)*H,.25*(-1)**q)
        if Bs and q%4!=0: add(mu,bass(root,b/4*.92,520),at,.55*Bs)
        if A: n=ch[[0,2,1,3,2,0,3,1][q%8]]+(12 if (q//4)%2 else 0)+(12 if at>54.4 else 0); add(arp,pluck(n,.12,np.interp(at,[34,49,60],[2200,3800,5200])),at,.50*A,.55*(-1)**q)
    # chords follow the shot: cut into beats so breaks are honoured
    for q in range(4):
        at=s+q*b
        if at<62.40 and lvl(at)[3]: add(mu,pad([root+12]+ch,b*1.02,np.interp(at,[34,43,54,62],[1500,2300,3200,4200]),.012,.03,.008),at,.80*lvl(at)[3])
# side-chain
g=np.ones(N)
for k in KS:
    i=int(k*SR); t=T(.30); n=min(len(t),N-i); g[i:i+n]=np.minimum(g[i:i+n],(1-.72*np.exp(-t/.09))[:n])
mu*=g[:,None]; arp*=(.45+.55*g)[:,None]
d=int(b*.75*SR); dl=np.zeros_like(arp); 
for k in(1,2,3): dl[d*k:]+=arp[:-d*k][:, ::(-1 if k%2 else 1)]*.42**k
# No signal: the music itself loses reception, and stays under the picture
a,bn=int(49.28*SR),int(50.52*SR); ghost=lp(pad([58,62,65,69],1.24,900,.01,.02),700)
crack=bp(rng.normal(size=(bn-a,2))*(rng.random((bn-a,1))>.985),700,4000)*1.2; k=np.linspace(1,.25,bn-a)[:,None]
mu[a:bn]+=(ghost[:bn-a]*.55*k+crack*.35)
music+=mu*.95+dr*.9+arp*.9+dl*.55; wet+=arp*.35+mu*.12
# hits in act two
put(fx,boom(2.6),34.24,1.0,0,.35); put(fx,W["shutter"],34.24,.5); put(fx,whoosh(1.4,False,800,9000),34.24,.35,0,.2); put(fx,bell(86,1.4),34.5,.28,0,.6)
for c in(35.86,37.9,39.0,39.68,40.36,41.28,45.72,49.3,51.7,56.02): put(fx,W["swoosh"],c-.10,.38,0,.1); put(fx,whoosh(.22),c-.22,.28)
ft=lambda f,t0,f0,sp:t0+(f-f0)/60/sp
for f in range(66,150,4): key(ft(f,36.1,66,1.3),.22)
for f in(20,38,56,74):
    a_=ft(f,37.93,16,1.2)
    if 37.9<a_<39: put(fx,W["click"],a_,.55); put(fx,pitch(W["confirm"],1.3),a_+.01,.22)
for f in range(36,108,6): key(ft(f,39.0,34,1.5),.18) if ft(f,39,34,1.5)<39.66 else None
t=T(.5); put(fx,bp(rng.normal(size=len(t)),1800,5200)*(.5+.5*np.sin(2*np.pi*9*t))*.5,39.74,.28); put(fx,bell(81,.4),40.18,.35,0,.4)
put(fx,bell(86,.12),40.40,.3); put(fx,bell(93,.12),40.48,.22)
put(fx,W["confirm"],42.18,.7,0,.2); put(fx,W["thock"],42.72,.5)
put(fx,riser(.9,50),43.5,.45); put(fx,whoosh(.5),43.9,.6); put(fx,boom(2.0),44.42,1.05,0,.3); put(fx,W["shutter"],44.42,.5); put(fx,W["confirm"],44.95,.75,0,.3)
for k in range(32): key(47.05+k*.036,.24)
put(fx,boom(1.3),48.24,.75,0,.25); put(fx,bell(93,.5),48.24,.3,0,.5)
for k,n in enumerate([74,69,65,58]): t=T(.26); put(fx,lp(square(m(n)*(1),t),1600)*np.exp(-t/.10),49.72+.13*k,.8,.5-.2*k,.3)
put(fx,whoosh(.4),50.12,.5); put(fx,boom(1.2),50.53,.6)
for f in range(134,230,5): key(ft(f,49.4,130,.95),.18) if ft(f,49.4,130,.95)<51.6 else None
for f in range(30,83,4): key(54.42+(f-130)/60,.17); 
for f in range(42,61,4): key(54.42+(f-130)/60+.03,.17)
put(fx,whoosh(.45),54.0,.5); put(fx,W["send"],54.0,.5,0,.2)
for k,n in enumerate([74,77,82,86]): put(fx,bell(n,.9),54.42+.05*k,.32,-.4+.27*k,.55)
for h in(56.72,57.92,59.5): put(fx,whoosh(.2),h-.12,.5); put(fx,W["swoosh"],h-.05,.6,0,.1); put(fx,boom(.8),h+.06,.55,0,.15); put(fx,bell(88,.3),h+.06,.18,0,.4)
for j in range(5): put(fx,pitch(W["swoosh"],1.2+.08*j),60.25+.09*j,.34,-.6+.3*j,.1); put(fx,pitch(W["click"],1+.1*j),60.52+.09*j,.3)
put(fx,riser(1.05,57),61.37,.75); put(fx,whoosh(1.0,True,300,9000),61.42,.75)
put(fx,boom(2.8),62.42,1.15,0,.4); put(fx,W["shutter"],62.42,.8,0,.2); put(fx,pitch(W["thock"],.55),62.42,1.2)
for k,n in enumerate([74,78,81,86,90,93]): put(fx,bell(n,1.6),62.46+.055*k,.27,-.5+.2*k,.6)
# home: D major, at last
put(music,pad([38,50,57,62,66,69],1.25,2600,.01,.25,.008),62.42,.95,0,.4); put(music,pad([38,50,57,62,66,69,74],3.9,2300,.02,2.6,.008),63.62,.95,0,.5); put(music,bass(26,2.6,240),63.62,.55); put(fx,boom(1.6),63.62,.55,0,.3)
for k,n in enumerate(theme[:3]+[74]): put(fx,bell([74,78,81,86][k],1.4),64.65+.21*k,.26,-.3+.2*k,.6)
for k in range(4): put(fx,pitch(W["click"],1.6),65.3+k*.952,.10)
put(fx,heart(),66.35,.95); put(fx,heart(),66.35+.233,.6)
# ---------- space
t=T(2.4); ir=rng.normal(size=(len(t),2))*np.exp(-t/.55)[:,None]*np.minimum(1,t/.012)[:,None]; ir=hp(lp(ir,5200),220); ir/=np.sqrt((ir**2).sum(0))
rev=np.stack([fftconvolve(wet[:,c],ir[:,c])[:N] for c in(0,1)],1)*.55
# the dead stop: tails are cut too
cut=np.ones(N); cut[int(31.42*SR):int(31.80*SR)]=0; i=int(31.40*SR); cut[i:int(31.42*SR)]=np.linspace(1,0,int(31.42*SR)-i); cut[int(31.80*SR):int(31.89*SR)]=np.linspace(0,1,int(31.89*SR)-int(31.80*SR))
quiet=np.ones(N); quiet[int(31.42*SR):int(34.0*SR)]=.0
music*=quiet[:,None]; rev*=cut[:,None]; b0=int(32.0*SR); fx[int(31.80*SR):int(31.89*SR)]=0; fx*=cut[:,None]
# ---------- voice and mix
mid=bp(music,300,3400); voicey=1
v,_=sf.read(HERE/"narration.flac"); v=v if v.ndim==1 else v.mean(1); v=v[:N]; v=np.pad(v,(0,N-len(v))); v=hp(v,75); v=v+.18*bp(v,2500,6000)
vr=np.sqrt(np.mean(v[np.abs(v)>.02]**2)); v*=.178/vr
music=music-mid*np.clip(uniform_filter1d(maximum_filter1d(np.abs(v),int(.2*SR)),int(.1*SR))/.1,0,1)[:,None]*.45
fx=fx-bp(fx,350,3400)*np.clip(uniform_filter1d(maximum_filter1d(np.abs(v),int(.2*SR)),int(.1*SR))/.1,0,1)[:,None]*.45
e=uniform_filter1d(maximum_filter1d(np.abs(v),int(.16*SR)),int(.10*SR)); duck=np.clip(e/.10,0,1)
room=fftconvolve(v,ir[:int(.5*SR),0])[:N]*.035
mus=music*(10**(-(9.5*duck)/20))[:,None]; F=fx*(10**(-(7*duck)/20))[:,None]; R=rev*(10**(-(6*duck)/20))[:,None]
act=np.where(np.arange(N)/SR>34.2,.38,.15)*(1-duck); mus*=(1+act)[:,None]
mix=.56*mus+.62*F+.60*R+(v+room)[:,None]
f=np.ones(N); n=int(.6*SR); f[-n:]=np.linspace(1,0,n)**1.5; mix*=f[:,None]; mix=hp(mix,26)
def limit(x,c=.84):
    p=np.abs(x).max(1); g=np.minimum(1,c/np.maximum(p,1e-9)); w=int(.004*SR); from scipy.ndimage import minimum_filter1d
    g=minimum_filter1d(g,2*w+1); r=np.exp(-1/(.08*SR)); out=lfilter([1-r],[1,-r],1-g); g=np.minimum(g,1-out); return x*uniform_filter1d(g,w)[:,None]
G=.97
out=limit(mix*G).clip(-.86,.86); sf.write(sys.argv[2],out,SR,subtype="PCM_24")
