"""Recalculate all three lengths from the continuous local server and render logs.
No percentage trimming. Reject a run on missing actors, a pressure downgrade,
camera mismatch, FPS limiter invocation or incomplete TCP observer data.
"""
from pathlib import Path
from report import rows,values,add
from statistics import mean
from bisect import bisect_left
import sys,re,json


def window(ticks,frames,views,i,length,actors,mode='battle'):
    start=ticks[i]
    end=int(ticks[i+length]['utc'])
    b=int(start['utc'])
    ts=ticks[i:i+length]
    assert int(ts[-1]['tick'])-int(ts[0]['tick'])==length-1
    if mode=='battle':
        for j,t in enumerate(ts):
            assert int(t['age'])==j%120 and t['viewers']=='40' and t['tier']=='HIGH'
            assert int(t['nodes'])==40*(7+actors+int(68<=j%120<92)),(j,t['tick'],t['nodes'])
    a0=bisect_left(frames,[b])
    a1=bisect_left(frames,[end])
    durations=[n for t,n in frames[a0:a1]]
    vv=[r for r in views if b<=int(r['utc'])<end]
    assert [f[0] for f in frames[a0:a1]]==[int(r['utc']) for r in vv]
    assert len(vv)==len(durations)>3000
    assert all(v['width']=='1920' and v['height']=='1080' and v['limit']=='260' for v in vv)
    assert len({v['limiterCalls'] for v in vv})==1
    assert all(v['overlay']==v['screen']=='false' for v in vv)
    zone,pitch=('qfx:meridian',0) if mode=='battle' else ('minecraft:overworld',38)
    assert all(abs(abs(float(v['yaw']))-180)<.01 and abs(float(v['pitch'])-pitch)<.01 and v['dimension']==zone for v in vv)
    data=dict(start=b,end=end,ticks=length,actors=actors,frames=len(vv),fps=round(1e9/mean(durations),3),
              over16=sum(n>16700000 for n in durations),over25=sum(n>25000000 for n in durations),
              inactive=sum(v['active']!='true' for v in vv),limiterCalls=0,pressure=sum(r['pressure']=='true' for r in ts))
    add(data,'frame',durations)
    server=[int(t['prev_vanilla_ns']) for t in ticks[i+1:i+1+length]]
    add(data,'server',server)
    data['over50']=sum(m>50000000 for m in server)
    add(data,'qfx',[int(t['qfx_ns']) for t in ts])
    assert data['pressure']==0
    return data


def analyze(d,mode):
    events=(d/'events.txt' if (d/'events.txt').exists() else d/'server.log').read_text()
    ticks=rows(d/'ticks.csv')
    frames=values(d/'frames.csv')
    views=rows(d/'qfx-view.csv')
    results=[]
    if mode=='battle':
        peers=[values(p) for p in (d/'peers').glob('QuayQA??.csv')]
        assert len(peers)==39
        marks=[(int(a),int(t)) for a,t in re.findall(r'mark ensemble (\d+) tick=(\d+)',events)]
        assert [a for a,t in marks]==[1,4,16],marks
        for actors,tick in marks:
            first=next(i for i,t in enumerate(ticks) if tick<=int(t['tick'])<tick+4 and t['age']=='0' and t['viewers']=='40' and int(t['nodes'])==(7+actors)*40)
            for run in range(3):
                k=first+240+run*1200
                result=window(ticks,frames,views,k,1200,actors)
                result['run']=run+1
                result['packets']=int(ticks[k+1200]['packets'])-int(ticks[k]['packets'])
                wire=[]
                for peer in peers:
                    batch=[r[1] for r in peer if r[0]*1000>=result['start'] and (r[0]+1)*1000<=result['end']]
                    assert len(batch)>=57
                    wire.append(mean(batch))
                result.update(peerBytesPerSec=round(mean(wire),2))
                results.append(result)
    else:
        mark=int(re.findall(r'mark status 0 tick=(\d+)',events)[-1])
        assert 'scene field=true actors=16 shadows=16' in events
        k=next(i for i,r in enumerate(ticks) if int(r['tick'])==mark)
        results.append(window(ticks,frames,views,k,1200,16,mode))
    slow={int(r['total']):r for r in rows(d/'qfx-slow.csv')}
    for result in results:
        result['long']=[]
        for t,n in frames[bisect_left(frames,[result['start']]):bisect_left(frames,[result['end']])]:
            if n<=16700000:continue
            row=slow.get(n)
            dominant=max(list(row)[2:],key=lambda key:int(row[key])) if row else 'unknown'
            result['long'].append([t,n,dominant])
    return results


if __name__=='__main__':
    for folder in sys.argv[1:]:
        d=Path(folder)
        res=analyze(d,'battle' if (d/'peers').exists() else 'mixed')
        (d/'metrics.json').write_text(json.dumps(res,indent=2)+'\n')
        for run in res:
            print(*(run[k] for k in ('actors','fps','frames','frame95','frame99','frame100','over16','server95','server100','inactive')))
