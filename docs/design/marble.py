# Mathematical marbling (ink drops and comb strokes), rendered by inverse mapping.
import numpy as np, random, math, sys
from PIL import Image
def rgb(h): return [int(h[i:i+2],16) for i in (1,3,5)]
def render(w,h,ops,base,palette,path,ss=2,out=None,q=86):
    W,H=w*ss,h*ss
    x=(np.tile(np.arange(W,dtype=np.float32),H)+0.5)/ss
    y=(np.repeat(np.arange(H,dtype=np.float32),W)+0.5)/ss
    idx=np.arange(W*H); col=np.full(W*H,-1,dtype=np.int16)
    for op in reversed(ops):
        k=op[0]
        if k=='drop':
            _,cx,cy,r,c=op
            dx=x-cx; dy=y-cy; d2=dx*dx+dy*dy
            inside=d2<r*r
            col[idx[inside]]=c
            keep=~inside
            x,y,idx,dx,dy,d2=x[keep],y[keep],idx[keep],dx[keep],dy[keep],d2[keep]
            f=np.sqrt(1-r*r/d2); x=cx+dx*f; y=cy+dy*f
        elif k=='comb':
            _,mx,my,sp,off,alpha,lam=op
            n=x*(-my)+y*mx-off
            d=np.abs(n-sp*np.round(n/sp)) if sp else np.abs(n)
            s=alpha*lam/(d+lam); x=x-s*mx; y=y-s*my
        elif k=='gel':   # alternating strokes
            _,mx,my,sp,off,alpha,lam=op
            n=x*(-my)+y*mx-off
            m=np.round(n/sp); d=np.abs(n-sp*m); sign=1-2*(m.astype(np.int32)&1)
            s=sign*alpha*lam/(d+lam)*np.clip(1-(d/(sp*0.5))**4,0,1); x=x-s*mx; y=y-s*my
        elif k=='wave':
            _,amp,per,ph,axis=op
            if axis=='y': y=y-amp*np.sin(x*2*math.pi/per+ph)
            else: x=x-amp*np.sin(y*2*math.pi/per+ph)
        elif k=='vortex':
            _,cx,cy,alpha,lam=op
            dx=x-cx; dy=y-cy; d=np.sqrt(dx*dx+dy*dy)
            th=-alpha*lam/(d+lam)
            c,s=np.cos(th),np.sin(th); x=cx+dx*c-dy*s; y=cy+dx*s+dy*c
    col[idx]=base(x,y)
    pal=np.array([rgb(c) for c in palette],dtype=np.uint8)
    im=Image.fromarray(pal[col].reshape(H,W,3))
    im=im.resize(out or (w,h),Image.LANCZOS)
    im.save(path,quality=q,optimize=True,subsampling=0)

def bands(seed,weights,lo,hi,axis='y'):
    rnd=random.Random(seed); edges=[-3000.0]; cols=[]; last=-1
    while edges[-1]<7000:
        c=last
        while c==last: c=rnd.choices(range(len(weights)),weights)[0]
        last=c; cols.append(c); edges.append(edges[-1]+rnd.uniform(lo,hi))
    e=np.array(edges[1:],dtype=np.float32); cols=np.array(cols+[cols[-1]],dtype=np.int16)
    return lambda x,y: cols[np.searchsorted(e,y if axis=='y' else x)]
def drops(seed,n,w,h,rmin,rmax,weights):
    rnd=random.Random(seed)
    return [('drop',rnd.uniform(-60,w+60),rnd.uniform(-60,h+60),rnd.uniform(rmin,rmax),rnd.choices(range(len(weights)),weights)[0]) for _ in range(n)]
