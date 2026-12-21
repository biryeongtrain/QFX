"""Evaluate first uses without excluding the first frame, teleport or dimension transition."""
from pathlib import Path
import sys,re,json
from report import rows,values,add


def evaluate(folder):
    events=(folder/'events.txt' if (folder/'events.txt').exists() else folder/'server.log').read_text()
    marks=[(s,int(t)) for s,t in re.findall(r'mark (status|enter) 0 tick=\d+ utc=(\d+)',events)]
    assert [m[0] for m in marks[:3]]==['status','enter','status']
    frames=values(folder/'frames.csv')
    view=rows(folder/'qfx-view.csv')
    timers={int(r['total']):r for r in rows(folder/'qfx-slow.csv')}
    ticks=rows(folder/'ticks.csv')
    prime=re.findall(r'prime (start|high|cast|show|secondary|end) utc=(\d+)',events)
    windows=[('water',marks[0][1],5000),('arena',marks[1][1],6500)]
    if prime: windows.insert(0,('loading',int(prime[0][1]),2000))
    data={}
    for tag,b,ms in windows:
        e=b+ms
        fs=[(t,ns) for t,ns in frames if b<=t<e]
        vs=[r for r in view if b<=int(r['utc'])<e]
        assert [t for t,ns in fs]==[int(v['utc']) for v in vs]
        assert frames[-1][0]>=e
        tx=[(j,r) for j,r in enumerate(ticks[:-1]) if b<=int(r['utc'])<e]
        visible=[ns for (t,ns),v in zip(fs,vs) if v.get('overlay')=='false' and v.get('screen')=='false']
        result=dict(begin=b,end=e,count=len(fs),over16=sum(ns>16700000 for t,ns in fs),active=sum(v['active']=='true' for v in vs),
                    overlay=sum(v.get('overlay')=='true' for v in vs),screen=sum(v.get('screen')=='true' for v in vs),
                    peakInteractive=max(visible,default=0)/1e6 if visible else None)
        assert all(v['width']=='1920' and v['height']=='1080' and v['limit']=='260' for v in vs)
        assert len(set(v['limiterCalls'] for v in vs))==1
        add(result,'frame',[ns for t,ns in fs])
        add(result,'server',[int(ticks[j+1]['prev_vanilla_ns']) for j,r in tx])
        long=[]
        for (t,ns),v in zip(fs,vs):
            if ns<=16700000:continue
            timer=timers.get(ns,{})
            phases={k:round(int(s)/1e6,4) for k,s in timer.items() if k not in ['utc','total']}
            long.append(dict(after=t-b,ms=ns/1e6,dominant=max(phases,key=phases.get) if phases else 'unknown',phases=phases,
                             overlay=v.get('overlay'),screen=v.get('screen'),dimension=v.get('dimension'),entities=v.get('entities'),pollMs=int(v['pollNs'])/1e6 if 'pollNs' in v else None))
        result['long']=long
        data[tag]=result
    return data

if __name__=='__main__':
    for arg in sys.argv[1:]:
        folder=Path(arg)
        data=evaluate(folder)
        (folder/'entry.json').write_text(json.dumps(data,indent=2)+'\n')
        for label,d in data.items():
            print(folder.name,label,d['count'],d['frame95'],d['frame100'],d['over16'],d['server100'],d['peakInteractive'],
                  [(a['after'],round(a['ms'],1),a['dominant'],a['overlay'],a['screen']) for a in d['long'][:6]])
