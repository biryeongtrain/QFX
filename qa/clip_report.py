"""Read a selected 60-second clip test captured with the same server/client loggers."""
from pathlib import Path
import csv,sys
from report import rows,values,add
base=Path(sys.argv[1])
ticks=rows(base/'extra-ticks.csv')
frames=values(base/'extra-frames.csv')
result=[]
for clip,startidx,period in [('aster/hover',55992,60),('orbit/turn',int(sys.argv[2]),80)]:
    i=next(i for i,t in enumerate(ticks) if int(t['tick'])==startidx)+240
    section=ticks[i:i+1200]
    assert len(section)==1200 and all(int(t['age'])==idx%period and int(t['viewers'])==1 and t['tier']=='HIGH' for idx,t in enumerate(section))
    start,end=int(ticks[i]['utc']),int(ticks[i+1200]['utc'])
    sample=[ns for ts,ns in frames if start<=ts<end]
    item=dict(clip=clip,start=start,end=end,count=len(sample))
    add(item,'frame',sample)
    add(item,'server',[int(t['prev_vanilla_ns']) for t in ticks[i+1:i+1201]])
    add(item,'qfx',[int(t['qfx_ns']) for t in section])
    print(clip,'p95 ms',item['frame95'],item['server95'],item['qfx95'])
    result.append(item)
with (base/'clips.csv').open('w',newline='') as f:
    w=csv.DictWriter(f,fieldnames=result[0].keys());w.writeheader();w.writerows(result)

