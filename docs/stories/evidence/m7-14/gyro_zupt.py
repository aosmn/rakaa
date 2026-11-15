import numpy as np, glob, os
exec(open(__import__('os').path.join(__import__('os').path.dirname(__file__), '..', 'm7-13', 'still.py')).read().split('print("per pair')[0])
def rot(R,w,dt):
    th=np.linalg.norm(w)*dt
    if th<1e-12: return R
    k=w/np.linalg.norm(w); K=np.array([[0,-k[2],k[1]],[k[2],0,-k[0]],[-k[1],k[0],0]])
    return R@(np.eye(3)+np.sin(th)*K+(1-np.cos(th))*K@K)
def move_height(t,acc,tg,gy,a,b):
    """Vertical displacement (cm, +up) of the wrist over a move from still-end a to still-start b."""
    pre=(t>=a-0.4)&(t<=a); post=(t>=b)&(t<=b+0.4)
    g0=acc[pre].mean(0); gmag=np.linalg.norm(g0)
    # world frame: z = up = direction of the specific-force reading at rest
    z=g0/gmag; x=np.cross([0,1,0],z); x/=np.linalg.norm(x); y=np.cross(z,x)
    R=np.vstack([x,y,z])          # device -> world
    m=(t>=a)&(t<=b); tt=t[m]; A=acc[m]
    W=np.vstack([np.interp(tt,tg,gy[:,i]) for i in range(3)]).T
    az=[];Rc=R.copy()
    for i in range(len(tt)):
        if i>0: Rc=Rc@rot(np.eye(3),W[i],tt[i]-tt[i-1]).T.T  # body rotation
        az.append((Rc@A[i])[2]-gmag)
    az=np.array(az)
    v=np.concatenate([[0],np.cumsum((az[1:]+az[:-1])/2*np.diff(tt))])
    v-=np.linspace(0,v[-1],len(v))
    d=np.concatenate([[0],np.cumsum((v[1:]+v[:-1])/2*np.diff(tt))])
    # end orientation check: predicted gravity at end vs measured
    up_end=Rc.T@np.array([0,0,1.0]); g1=acc[post].mean(0)/np.linalg.norm(acc[post].mean(0))
    err=np.degrees(np.arccos(np.clip(up_end@g1,-1,1)))
    return d[-1]*100,err
J_in=[];J_out=[];within=[];errs=[]
print("trace      pair  moves (cm, +up) with orientation-check error in degrees")
for f in sorted(glob.glob(f'{TR}/*_gyro.csv')):
    tid=os.path.basename(f).replace('_gyro.csv','')
    if not os.path.exists(f'{TR}/{tid}_phone_spells.csv'): continue
    t,acc,suj=load(tid); t0=np.loadtxt(f'{TR}/{tid}_accel.csv',delimiter=',',skiprows=1,max_rows=1)[0]
    G=np.loadtxt(f,delimiter=',',skiprows=1); tg=(G[:,0]-t0)/1e9; gy=G[:,1:4]
    g=gravity(t,acc); dyn=np.linalg.norm(acc-g,axis=1)
    for (n1,s1,e1),(n2,s2,e2) in zip(suj,suj[1:]):
        if s2-e1>8: continue
        segs=segments(t,dyn,s1-3,e2+0.5)
        def tag(x0,x1):
            if min(x1,s2)-max(x0,e1)>0.5*(x1-x0): return 'J'
            return 'F'
        out=[]
        for (a0,a1),(b0,b1) in zip(segs,segs[1:]):
            d,err=move_height(t,acc,tg,gy,a1,b0); errs.append(err)
            ta,tb=tag(a0,a1),tag(b0,b1)
            if tb=='J' and ta=='F': J_in.append(d)
            elif ta=='J' and tb=='F': J_out.append(d)
            elif ta=='F' and tb=='F': within.append(d)
            out.append(f"{ta}->{tb}:{d:+.0f}({err:.0f}°)")
        print(f"{tid[-10:]} {n1}-{n2}  "+"  ".join(out))
print(f"\ninto the sitting (expect ~+20..30): {sorted(round(x) for x in J_in)}")
print(f"out of the sitting (expect ~-20..30): {sorted(round(x) for x in J_out)}")
print(f"floor-to-floor moves (expect ~0): {sorted(round(x) for x in within)}")
print(f"orientation check error: median {np.median(errs):.1f}°, max {max(errs):.1f}°")
