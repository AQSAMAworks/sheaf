"""The same shot in Skia: shot.py <assets folder> <out.mp4> <samples> <workers>. Every frame depends on its time alone."""
import sys,math,subprocess,numpy as np,av,skia,time
from multiprocessing import Pool
A=sys.argv[1].rstrip("/")+"/"; W,H,F=1920,1080,120; out,S,N=sys.argv[2],int(sys.argv[3]),int(sys.argv[4])
cl=lambda x:max(0.,min(1.,x)); expo=lambda x:1-2**(-10*cl(x)) if x<1 else 1.
def back(x,s=1.6): x=cl(x)-1; return x*x*((s+1)*x+s)+1
tf=lambda p,s:skia.Font(skia.Typeface.MakeFromFile(A+p),s)
def init():
    global bg,vid,n1,n2,m1,m2
    bg=skia.Image.open(A+"bg.png").resize(W,H); n1,n2,m1,m2=tf("newsreader_bold.ttf",192),tf("newsreader_bold.ttf",330),tf("mono.ttf",40),tf("mono.ttf",28)
    for f in (n1,n2,m1,m2): f.setSubpixel(True); f.setEdging(skia.Font.Edging.kAntiAlias)
    vid=[np.ascontiguousarray(f.to_ndarray(format="rgba")) for _,f in zip(range(F),av.open(A+"search.mp4").decode(video=0))]
def glow(c,txt,x,y,f,col,a=1.):
    for r,k in ((35,.45),(11,.55),(3,.65)):
        p=skia.Paint(Color=skia.ColorSetA(skia.Color(225,16,16),int(255*k*a)),AntiAlias=True); p.setMaskFilter(skia.MaskFilter.MakeBlur(skia.kNormal_BlurStyle,r)); c.drawString(txt,x,y,f,p)
    c.drawString(txt,x,y,f,skia.Paint(Color=skia.ColorSetA(col,int(255*a)),AntiAlias=True))
mix=lambda a,b,k:skia.Color(*[int(a[i]+(b[i]-a[i])*k) for i in range(3)])
def draw(c,t):
    c.drawImage(bg,0,0); e=expo(t/2); w,h=770,1670; cx,cy=1065+w/2,-30+h/2+300*(1-e); ry,rx,rz=math.radians(-20+3*e),math.radians(2),math.radians(1.7)
    R=lambda ax,g:np.array({'x':[[1,0,0],[0,math.cos(g),-math.sin(g)],[0,math.sin(g),math.cos(g)]],'y':[[math.cos(g),0,math.sin(g)],[0,1,0],[-math.sin(g),0,math.cos(g)]],'z':[[math.cos(g),-math.sin(g),0],[math.sin(g),math.cos(g),0],[0,0,1]]}[ax])
    r=R('y',ry)@R('x',rx)@R('z',rz); src=[(0,0),(w,0),(w,h),(0,h)]; dst=[]
    for X,Y in src:
        q=r@np.array([X-w/2,Y-h/2,0]); k=2400/(2400-q[2]); px,py=cx+q[0]-960,cy+q[1]-540; dst.append(skia.Point(960+px*k,540+py*k))
    m=skia.Matrix(); m.setPolyToPoly([skia.Point(*p) for p in src],dst); c.save(); c.concat(m); rr=skia.RRect.MakeRectXY(skia.Rect(0,0,w,h),64,64)
    for s,k in ((30,.6),(9,.8)):
        p=skia.Paint(Color=skia.Color(230,10,10,int(255*k)),AntiAlias=True); p.setMaskFilter(skia.MaskFilter.MakeBlur(skia.kNormal_BlurStyle,s)); c.drawRRect(rr,p)
    c.save(); c.clipRRect(rr,True); c.drawImageRect(skia.Image.fromarray(vid[min(F-1,int(t*60))],copy=False),skia.Rect(0,0,w,h),skia.SamplingOptions(skia.FilterMode.kLinear,skia.MipmapMode.kLinear)); c.restore()
    c.drawRRect(rr,skia.Paint(Color=skia.Color(255,42,42),Style=skia.Paint.kStroke_Style,StrokeWidth=6,AntiAlias=True)); c.restore()
    x=100
    for i,ch in enumerate("2,000 notes"):
        u=(t-.05-.03*i)/.5; adv=n1.measureText(ch)
        if u>0:
            k=back(u); c.save(); c.translate(x+adv/2,330+90*(1-k)); c.rotate(14*(1-k)); glow(c,ch,-adv/2,50,n1,mix((255,216,208),(251,36,36),cl(k)),cl(k)); c.restore()
        x+=adv
    c.drawString("searched before you finish the wo"[:max(0,int((t-.3)/.036))],108,486,m1,skia.Paint(Color=skia.Color(248,228,220),AntiAlias=True))
    u=(t-1.3)/.45
    if u>0:
        k=expo(u); s=1.8-.8*k; c.save(); c.translate(530,690); c.scale(s,s); glow(c,"2.1 ms",-426,110,n2,mix((255,176,168),(251,36,36),k),cl(k)); c.restore()
    a=cl((t-1.6)/.18)
    for i,l in enumerate(("one search in 2,000 notes","project benchmark, 2.3 GHz server CPU")): c.drawString(l,108,904+40*i,m2,skia.Paint(Color=skia.Color(200,99,92,int(255*a)),AntiAlias=True))
def frame(i):
    buf=np.zeros((H,W,4),np.uint8); c=skia.Surface(buf) ; acc=None
    for s in range(S):
        draw(c.getCanvas(),i/60+s/S/120)
        if S>1: acc=buf.astype(np.uint16) if acc is None else acc+buf
    return (buf if S==1 else (acc//S).astype(np.uint8)).tobytes()
if __name__=="__main__":
    t0=time.time(); ff=subprocess.Popen(f"ffmpeg -v error -y -f rawvideo -pix_fmt rgba -s {W}x{H} -r 60 -i - -c:v libx264 -preset medium -crf 14 -pix_fmt yuv420p {out}".split(),stdin=subprocess.PIPE)
    with Pool(N,init) as p:
        for b in p.imap(frame,range(F)): ff.stdin.write(b)
    ff.stdin.close(); ff.wait(); print(out,f"{time.time()-t0:.1f}s")
