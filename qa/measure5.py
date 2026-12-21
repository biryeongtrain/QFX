"""Recompute the 0.5 play, simultaneous caster and live edit evidence.
Usage: python3 qa/measure5.py /path/to/evidence
"""
import json,re,sys,statistics
from pathlib import Path
from report import add,rows,values,report
from trace import render_trace,saves

def condition(d,tag,b,e,orientation):
    data=[r for r in rows(d/'qfx-view.csv') if b<=int(r['utc'])<e]
    assert data and len(data)==len([f for f in values(d/'frames.csv') if b<=f[0]<e])
    assert all(r['width']=='1920' and r['height']=='1080' for r in data),tag
    assert all(abs(abs(float(r['yaw']))-180)<.001 and abs(float(r['pitch'])-orientation)<.001 for r in data),tag
    assert {r['limit'] for r in data}=={'260'} and len(set(r['limiterCalls'] for r in data))==1,tag
    return dict(resolution=[1920,1080],limitCalls=0,focused=sum(r['active']=='true' for r in data))

def surface(d):
    events=(d/'events.txt').read_text()
    marks=[tuple(map(int,m)) for m in re.findall(r'mark status 0 tick=(\d+) utc=(\d+)',events)]
    assert len(marks)==9,marks
    frames=values(d/'frames.csv')
    ticks=rows(d/'ticks.csv')
    sync=[(int(t),int(n)) for n,t in re.findall(r'field SYNC pages=(\d+) packets=\d+ tick=(\d+)',events)]
    results=[]
    for i,(tick,begin) in enumerate(marks):
        tag=['hidden','roof','combined'][i//4]
        ms=60000 if i==8 else 4000
        end=begin+ms
        assert frames[0][0]<begin and frames[-1][0]>end
        samples=[n for t,n in frames if begin<=t<end]
        stats=dict(name=tag,begin=begin,end=end,tick=tick,frames=len(samples),over16=sum(n>16700000 for n in samples))
        if i!=8:
            batch=[(t,n) for t,n in sync if tick<=t<tick+15]
            assert sum(n for t,n in batch)==(2 if i<4 else 4),batch
            stats['pages']=sum(n for t,n in batch)
            stats['lastSyncTicks']=batch[-1][0]-tick
        stats.update(condition(d,tag,begin,end,[10,40,31][i//4]))
        add(stats,'frame',samples)
        block=[r for r in ticks if tick<=int(r['tick'])<=tick+ms//50]
        assert len(block)==ms//50+1
        add(stats,'server',[int(r['prev_vanilla_ns']) for r in block[1:]])
        add(stats,'qfx',[int(r['qfx_ns']) for r in block[:-1]])
        results.append(stats)
    return results

def fight(d):
    ticks=rows(d/'ticks.csv')
    report(ticks,values(d/'frames.csv'),d/'peers',d)
    summary=rows(d/'results.csv')
    assert [int(r['players']) for r in summary]==[1,40,40,40], 'incomplete trial'
    for r in summary:
        i=next(n for n,entry in enumerate(ticks) if entry['utc']==r['begin_ms'])
        actors=4 if d.name=='four' else 1
        viewers=int(r['players'])
        for entry in ticks[i:i+1200]:
            count=7+actors+int(68<=int(entry['age'])<92)
            assert int(entry['nodes'])==count*viewers, ('wrong caster count',d.name,entry['tick'],count*viewers,entry['nodes'])
        assert int(r['wirePeers'])==(39 if viewers==40 else 0)
    windows=[(r['players']+'-'+r['run'],int(r['begin_ms']),int(r['end_ms'])) for r in summary]
    details=render_trace(d,windows)
    for row in details:row.update(condition(d,row['label'],row['start'],row['end'],0))
    return dict(intervals=details,saves=saves(d))

if __name__=='__main__':
    root=Path(sys.argv[1])
    stats={'surface':surface(root/'surface')}
    for scene in ['single','four']:
        if (root/scene/'ticks.csv').exists():stats[scene]=fight(root/scene)
    (root/'measured.json').write_text(json.dumps(stats,indent=2)+'\n')
    for r in stats['surface']:print(r['name'],r['frames'],r['frame95'],r['frame100'],r['over16'],r['server100'])

