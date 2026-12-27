"""Writes blood.cube: every red and pink of the app goes to one blood red, while pale text and gold stay."""
import numpy as np, colorsys
N=33; out=["LUT_3D_SIZE 33"]
ss=lambda x,a,b:(lambda t:t*t*(3-2*t))(min(1,max(0,(x-a)/(b-a))))
for b in range(N):
  for g in range(N):
    for r in range(N):
      R,G,B=r/32,g/32,b/32; h,s,v=colorsys.rgb_to_hsv(R,G,B); hd=h*360
      d=min(abs(hd-8),360-abs(hd-8))
      w=1-ss(d,22,40)            # how red it is
      p=ss(hd,250,265)*(1-ss(hd,335,348))
      w=max(w,p)
      k=ss(s,.10,.30)*w
      s2=s+(max(s,.90)-s)*k
      h2=((hd+180)%360-180); h2=h2+(1-h2)*(1.0 if p>.5 else .8)*k
      v2=v*(1+.35*k*(1-v)) - .06*k*v
      out.append("%.5f %.5f %.5f"%colorsys.hsv_to_rgb((h2%360)/360,min(1,s2),min(1,max(0,v2))))
open("blood.cube","w").write("\n".join(out)+"\n")
