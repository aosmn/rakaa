import numpy as np, glob, os, sys
TR='/home/alaa/projects/rakaa/core-detection/src/test/resources/traces'
def load(tid):
    a=np.loadtxt(f'{TR}/{tid}_accel.csv',delimiter=',',skiprows=1)
    meta=dict(l.strip().split(',',1) for l in open(f'{TR}/{tid}_metadata.csv') if ',' in l)
    txt=open(f'{TR}/{tid}_phone_spells.csv').read(); _,sp=txt.split('\n\n')
    rows=[r.split(',') for r in sp.split('\n')[1:] if r]
    fixes=set()
    fp=f'{TR}/{tid}_phone_fixes.csv'
    if os.path.exists(fp): fixes={int(l.split(',')[0]) for l in open(fp).read().split('\n')[1:] if l}
    wa=int(meta['wallClockAnchorMs']); ea=int(meta['elapsedAnchorNanos'])
    t0=a[0,0]
    def tt(w): return (ea+(int(w)-wa)*1e6 - t0)/1e9
    suj=[(int(r[4]),tt(r[1]),tt(r[2])) for r in rows if r[0]=='sujood' and int(r[4]) not in fixes]
    t=(a[:,0]-t0)/1e9; acc=a[:,1:4]
    return t,acc,suj
def gravity(t,acc,tau=0.3):
    g=np.zeros_like(acc); g[0]=acc[0]
    for i in range(1,len(t)):
        dt=t[i]-t[i-1]; al=tau/(tau+dt) if dt>0 else 1
        g[i]=al*g[i-1]+(1-al)*acc[i]
    return g
def unit(v): return v/np.linalg.norm(v,axis=1,keepdims=True)
def ang(a,b): return np.degrees(np.arccos(np.clip(np.dot(a,b)/np.linalg.norm(a)/np.linalg.norm(b),-1,1)))
rows=[]
for f in sorted(glob.glob(f'{TR}/*_phone_spells.csv')):
    tid=os.path.basename(f).replace('_phone_spells.csv','')
    t,acc,suj=load(tid); g=gravity(t,acc); u=unit(g)
    dyn=np.linalg.norm(acc-g,axis=1)
    lag=12 # 0.24 s at 50 Hz
    rot=np.zeros(len(t)); rot[lag:]=np.degrees(np.arccos(np.clip(np.sum(u[lag:]*u[:-lag],axis=1),-1,1)))/(t[lag:]-t[:-lag])
    def seg(a,b): return (t>=a)&(t<=b)
    for (n1,s1,e1),(n2,s2,e2) in zip(suj,suj[1:]):
        gap=s2-e1
        if gap>8 or gap<0: continue
        h1=seg(s1+0.5,e1-0.5); h2=seg(s2+0.5,e2-0.5); J=seg(e1,s2); Jw=seg(e1-0.5,s2+0.5)
        if not (h1.any() and h2.any() and J.any()): continue
        m1=u[h1].mean(0); m2=u[h2].mean(0); mj=u[J].mean(0)
        rows.append(dict(tid=tid[-10:],pair=f'{n1}-{n2}',gap=gap,
            ang_s1_j=ang(m1,mj),ang_j_s2=ang(mj,m2),ang_s1_s2=ang(m1,m2),
            dyn_hold=max(dyn[h1].max(),dyn[h2].max()),dyn_j=dyn[Jw].max(),
            rot_hold=max(rot[h1].max(),rot[h2].max()),rot_j=rot[Jw].max()))
print(f"{'trace':11}{'pair':6}{'gap':>5} | {'angle S1-J':>10}{'J-S2':>6}{'S1-S2':>6} | {'dyn hold':>8}{'dyn jalsa':>10} | {'rot hold':>8}{'rot jalsa':>10}")
for r in rows:
    print(f"{r['tid']:11}{r['pair']:6}{r['gap']:5.1f} | {r['ang_s1_j']:10.1f}{r['ang_j_s2']:6.1f}{r['ang_s1_s2']:6.1f} | {r['dyn_hold']:8.2f}{r['dyn_j']:10.2f} | {r['rot_hold']:8.0f}{r['rot_j']:10.0f}")
