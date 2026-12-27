"""Bakes what the film would otherwise compute on every frame: the backdrop, the glowing rims and the last shot's pages.

    python bake.py <folder with p1..p6.png>
"""
import sys
import numpy as np
from PIL import Image, ImageDraw
from scipy.ndimage import gaussian_filter as gf
A=sys.argv[1].rstrip("/")+"/"; Z=2; SS=3
def rr(W,H,x,y,w,h,r):
    m=Image.new("L",(W*SS,H*SS),0); ImageDraw.Draw(m).rounded_rectangle([x*SS,y*SS,(x+w)*SS-1,(y+h)*SS-1],r*SS,fill=255)
    return np.asarray(m.resize((W,H),Image.LANCZOS),float)/255
def frame(w,h,r,M,name,page=None):
    W,H=int((w+2*M)*Z),int((h+2*M)*Z)
    box=lambda g,rad: rr(W,H,(M-g)*Z,(M-g)*Z,(w+2*g)*Z,(h+2*g)*Z,rad*Z)
    scr=box(0,r); inner=box(7.7,r+7.7); outer=box(9.3,r+9.3) if not page else box(6.3,r+5)
    if page: inner=box(4.7,r+3.6)
    line=np.clip(outer-inner,0,1)
    rgb=np.zeros((H,W,3)); a=np.zeros((H,W))
    def over(c,al):
        nonlocal rgb,a
        al=np.clip(al,0,1); o=al+a*(1-al); k=o>1e-6
        rgb[k]=((np.array(c)*al[...,None]+rgb*(a*(1-al))[...,None])[k])/o[k][:,None]; a=o
    if page:
        over((0,0,0),.85*gf(np.roll(outer,int(8*Z),0),13*Z))
    over((235,16,20),np.clip(1.5*gf(line,3*Z)+2.6*gf(line,9*Z),0,.62))
    if page:
        over((30,4,5),outer)
        im=np.asarray(Image.open(A+page).convert("RGB").resize((w*Z,h*Z),Image.LANCZOS),float)
        full=np.zeros((H,W,3)); full[M*Z:M*Z+h*Z,M*Z:M*Z+w*Z]=im
        k=scr; o=k+a*(1-k); q=o>1e-6; rgb[q]=((full*k[...,None]+rgb*(a*(1-k))[...,None])[q])/o[q][:,None]; a=o
    else: over((24,4,5),np.clip(inner-scr,0,1))
    over((246,34,34),line)
    yy,xx=np.mgrid[0:H,0:W]; e=np.minimum(np.minimum(xx,W-1-xx),np.minimum(yy,H-1-yy))/(20.*Z); e=np.clip(e,0,1); a=a*(e*e*(3-2*e))
    Image.fromarray(np.dstack([np.clip(rgb,0,255),a*255]).round().astype("uint8"),"RGBA").save(A+name)
for i,(w,h,r) in enumerate([(236,508,22),(400,505,30),(380,505,28),(350,505,28),(330,505,26),(560,400,14)]): frame(w,h,r,30,f"f{i}.png")
for p in ["p1","p2","p3","p4","p6"]: frame(168,319,14,30,p+"g.png",p+".png")

W,H=1920,1080; y,x=np.mgrid[0:H,0:W]; r=np.random.default_rng(3); u=(x-W/2)/W; w=y/H
g=np.exp(-((u/.55)**2+((w-1.08)/.42)**2))*.55+np.exp(-((u/.45)**2+((w-.45)/.5)**2))*.16
v=1-.75*np.clip((u*1.7)**2+((w-.5)*1.5)**2,0,1)
a=np.stack([9+62*g*v,1.5+4.5*g*v,2.5+6*g*v],-1)
Image.fromarray(np.clip(a+r.normal(0,1.5,(H,W,1))+r.random((H,W,3))-.5,0,255).astype("uint8")).save(A+"bg.png")
