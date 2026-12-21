# -*- coding: utf-8 -*-
from PIL import Image, ImageFilter
import numpy as np, os, sys
scr=sys.argv[1]; pkg=sys.argv[2]
At=np.array([0,232,255],np.float32); Wt=np.array([238,243,249],np.float32)
Gw=float(Wt@Wt); Ga=float(At@At); Gwa=float(Wt@At); det=Gw*Ga-Gwa*Gwa

def decompose(img):
    a=np.asarray(img.convert('RGB')).astype(np.float32)
    bg=np.empty_like(a)
    for c in range(3):
        ch=Image.fromarray(a[:,:,c].astype(np.uint8)).filter(ImageFilter.MinFilter(7)).filter(ImageFilter.GaussianBlur(4))
        bg[:,:,c]=np.asarray(ch).astype(np.float32)
    d=a-bg
    bw=d@Wt; ba=d@At
    w=(Ga*bw-Gwa*ba)/det; al=(-Gwa*bw+Gw*ba)/det
    # 非负约束（两变量 NNLS）
    neg_w=w<0; neg_a=al<0
    w1=w.copy(); a1=al.copy()
    w1[neg_w]=0; a1[neg_w]=np.clip(ba[neg_w]/Ga,0,1)
    a1[neg_a]=0; w1[neg_a & ~neg_w]=np.clip(bw[neg_a & ~neg_w]/Gw,0,1)
    w=np.clip(w1,0,1.2); al=np.clip(a1,0,1.2)
    s=w+al; over=s>1.0
    w[over]=w[over]/s[over]; al[over]=al[over]/s[over]
    return bg,w,al

skin_img=Image.open(os.path.join(scr,'skin_pre_night','skin1.bmp'))
boot_img=Image.open(os.path.join(scr,'boot_pre_night','boot1.bmp'))
sbg,sw,sa=decompose(skin_img)
bbg,bw,ba=decompose(boot_img)

def bg_dark_scale(s):  return lambda b: b*np.array(s,np.float32)
def bg_dark_off(s,o):  return lambda b: b*np.array(s,np.float32)+np.array(o,np.float32)
def bg_day(base,k):    return lambda b: np.array(base,np.float32)-b*np.array(k,np.float32)
THEMES={
 7: dict(bg=bg_dark_scale([0.90,0.96,1.06]), W=(238,243,249), A=(144,166,198)),
 8: dict(bg=bg_dark_off([1.05,0.48,0.66],[6,1,3]), W=(245,233,238), A=(236,100,144)),
 9: dict(bg=bg_day([238,246,254],[1.45,0.45,0.22]), W=(16,40,68), A=(0,108,196)),
 10:dict(bg=bg_day([253,249,240],[0.9,0.65,0.72]), W=(52,36,20), A=(186,88,16)),
}
def render(bgT,w,al,t):
    W=np.array(t['W'],np.float32); A=np.array(t['A'],np.float32)
    B=t['bg'](bgT)
    out=B*(1-w-al)[...,None]+w[...,None]*W[None,None,:]+al[...,None]*A[None,None,:]
    return Image.fromarray(np.clip(out+0.5,0,255).astype(np.uint8),'RGB')

for idx,t in THEMES.items():
    sk=render(sbg,sw,sa,t); sk.save(os.path.join(pkg,f'skin{idx}.bmp'),'BMP')
    bt=render(bbg,bw,ba,t); bt.save(os.path.join(pkg,f'boot{idx}.bmp'),'BMP')
    sk.save(os.path.join(scr,f'newskin{idx}.png'))
    bt.save(os.path.join(scr,f'newboot{idx}.png'))
    print('generated',idx)
