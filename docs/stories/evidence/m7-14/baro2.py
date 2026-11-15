import numpy as np, glob, os
exec(open(__import__('os').path.join(__import__('os').path.dirname(__file__), '..', 'm7-13', 'still.py')).read().split('print("per pair')[0])
SETTLE=0.5
rows=[];floor_pairs=[]
for f in sorted(glob.glob(f'{TR}/*_pressure.csv')):
    tid=os.path.basename(f).replace('_pressure.csv','')
    if not os.path.exists(f'{TR}/{tid}_phone_spells.csv'): continue
    t,acc,suj=load(tid); t0=np.loadtxt(f'{TR}/{tid}_accel.csv',delimiter=',',skiprows=1,max_rows=1)[0]
    p=np.loadtxt(f,delimiter=',',skiprows=1); tp=(p[:,0]-t0)/1e9; h=-(p[:,1])*840
    g=gravity(t,acc); dyn=np.linalg.norm(acc-g,axis=1)
    def H(a,b):
        m=(tp>=a+SETTLE)&(tp<=b-0.1); return h[m].mean() if m.sum()>=4 else np.nan
    for (n1,s1,e1),(n2,s2,e2) in zip(suj,suj[1:]):
        if s2-e1>8: continue
        segs=[(a,b) for a,b in segments(t,dyn,s1-3,e2+0.5) if b-a>=SETTLE+0.5]
        lab=[]
        for a,b in segs:
            ov=lambda x0,x1: max(0,min(b,x1)-max(a,x0))
            if ov(e1,s2)>0.5*(b-a): lab.append(('J',a,b))
            elif ov(s1-3,e1)>0.5*(b-a): lab.append(('F1',a,b))   # hand on the floor: before/inside sujood 1
            elif ov(s2,e2)>0.5*(b-a): lab.append(('F2',a,b))
        Js=[x for x in lab if x[0]=='J']; F1=[x for x in lab if x[0]=='F1']; F2=[x for x in lab if x[0]=='F2']
        if not Js: rows.append((tid[-10:],f'{n1}-{n2}',None,None,None)); continue
        J=max(Js,key=lambda x:x[2]-x[1]); hJ=H(J[1],J[2])
        hF1=H(*F1[-1][1:]) if F1 else np.nan; hF2=H(*F2[0][1:]) if F2 else np.nan
        rows.append((tid[-10:],f'{n1}-{n2}',hJ-hF1,hJ-hF2,J[2]-J[1]))
        if len(F1)>=2: floor_pairs.append(H(*F1[-1][1:])-H(*F1[-2][1:]))
print(f"{'trace':11}{'pair':6}{'J vs floor before':>18}{'J vs floor after':>17}  (cm, + = sitting higher)")
for r in rows:
    if r[2] is None and r[3] is None: print(f"{r[0]:11}{r[1]:6}  no still sitting found"); continue
    f=lambda v: '   n/a' if v is None or np.isnan(v) else f"{v:+6.1f}"
    print(f"{r[0]:11}{r[1]:6}{f(r[2]):>18}{f(r[3]):>17}")
both=[min(r[2],r[3]) for r in rows if r[2] is not None and not np.isnan(r[2]) and not np.isnan(r[3])]
print(f"\nsitting higher than BOTH neighbouring floor stills: {sum(b>0 for b in both)}/{len(both)}; min {min(both):+.1f}, median {np.median(both):+.1f} cm")
print(f"floor-to-floor still differences (noise, same hand position): {[round(x,1) for x in floor_pairs]}")
