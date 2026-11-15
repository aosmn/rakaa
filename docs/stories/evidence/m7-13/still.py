import numpy as np
exec(open('/tmp/claude-1000/-home-alaa-projects-rakaa/ac42f78e-700d-49b7-932f-e7d0734b811d/scratchpad/m713/analyse.py').read().split('rows=[]')[0])
import glob,os
STILL=1.0; MIN=0.5
def segments(t,dyn,a,b):
    m=(t>=a)&(t<=b); tt=t[m]; still=dyn[m]<STILL
    # smooth: a sample counts as moving if any moving within 0.1 s
    segs=[];start=None
    for i in range(len(tt)):
        if still[i] and start is None: start=tt[i]
        if (not still[i] or i==len(tt)-1) and start is not None:
            end=tt[i]
            if end-start>=MIN: segs.append((start,end))
            start=None
    return segs
print("per pair: still segments (start-end, length) between first sujood start-2s and second sujood end; J = overlaps the phone's jalsa gap")
summary=[]
for f in sorted(glob.glob(f'{TR}/*_phone_spells.csv')):
    tid=os.path.basename(f).replace('_phone_spells.csv','')
    t,acc,suj=load(tid); g=gravity(t,acc); dyn=np.linalg.norm(acc-g,axis=1)
    for (n1,s1,e1),(n2,s2,e2) in zip(suj,suj[1:]):
        if s2-e1>8: continue
        segs=segments(t,dyn,s1-2,e2)
        out=[];jlen=0;other=[]
        for a,b in segs:
            ov=min(b,s2)-max(a,e1)
            tag='J' if ov>0.5*(b-a) else ('1' if b<=e1+0.3 else '2' if a>=s2-0.3 else '?')
            if tag=='J': jlen=max(jlen,b-a)
            elif a>=s1-0.2: other.append(b-a)
            out.append(f"{a:.1f}-{b:.1f}({b-a:.1f}){tag}")
        summary.append((tid[-10:],f"{n1}-{n2}",jlen,max(other) if other else 0))
        print(f"{tid[-10:]} {n1}-{n2} jalsa {e1:.1f}-{s2:.1f}: "+"  ".join(out))
print("\npair: longest still in jalsa vs longest still inside the two sujood")
for s in summary: print(f"  {s[0]} {s[1]}: jalsa {s[2]:.1f}s, inside sujood {s[3]:.1f}s  {'OK' if s[2]>s[3] else 'X'}")
