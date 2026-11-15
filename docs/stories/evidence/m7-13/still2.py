import numpy as np, glob, os
exec(open('/tmp/claude-1000/-home-alaa-projects-rakaa/ac42f78e-700d-49b7-932f-e7d0734b811d/scratchpad/m713/still.py').read().split('print("per pair')[0])
rows=[]
for f in sorted(glob.glob(f'{TR}/*_phone_spells.csv')):
    tid=os.path.basename(f).replace('_phone_spells.csv','')
    t,acc,suj=load(tid); g=gravity(t,acc); u=unit(g); dyn=np.linalg.norm(acc-g,axis=1)
    for (n1,s1,e1),(n2,s2,e2) in zip(suj,suj[1:]):
        if s2-e1>8: continue
        segs=segments(t,dyn,s1-3,e2+1)
        prev=None
        for a,b in segs:
            m=(t>=a)&(t<=b); o=u[m].mean(0)
            ov=min(b,s2)-max(a,e1)
            if ov>0.5*(b-a): tag='JALSA'
            elif a>=s1-0.3 and b<=e1+0.3: tag='in-S1'
            elif a>=s2-0.3 and b<=e2+0.3: tag='in-S2'
            elif b<=s1+0.5 or a<s1: tag='pre/S1-edge'
            else: tag='other'
            if prev is not None:
                pa,pb,po=prev
                burst=dyn[(t>pb)&(t<a)].max() if ((t>pb)&(t<a)).any() else 0
                rows.append((tid[-10:],f'{n1}-{n2}',tag,b-a,ang(po,o),burst,a-pb))
            prev=(a,b,o)
print(f"{'trace':11}{'pair':6}{'tag':12}{'len':>5}{'dAngle':>8}{'burst':>7}{'gap':>6}")
for r in rows: print(f"{r[0]:11}{r[1]:6}{r[2]:12}{r[3]:5.1f}{r[4]:8.1f}{r[5]:7.1f}{r[6]:6.1f}")
J=[r for r in rows if r[2]=='JALSA']; O=[r for r in rows if r[2]!='JALSA']
for name,i in [('len',3),('dAngle',4),('burst',5)]:
    print(f"{name}: jalsa {min(r[i] for r in J):.1f}..{max(r[i] for r in J):.1f}   others {min(r[i] for r in O):.1f}..{max(r[i] for r in O):.1f}")
