"""Read performance intervals, account for every long frame and the autosave substeps.
Run from the project using python3 qa/trace.py <evidence>. No server needed.
"""
from pathlib import Path
import csv,sys,math,re,statistics,datetime,json
from report import rows,values,add

def render_trace(folder,windows):
    frames=values(folder/'frames.csv')
    phase=rows(folder/'qfx-slow.csv')
    view=rows(folder/'qfx-view.csv') if (folder/'qfx-view.csv').exists() else None
    gc=[]
    for line in (folder/'frame-gc.log').read_text().splitlines():
        info=re.match(r'\[([^\]]+)\].*?Total: (\d+) ns',line)
        if info:gc.append((round(datetime.datetime.fromisoformat(info[1]).timestamp()*1e3),int(info[2])))
    res=[]
    for label,begin,end in windows:
        data=[(t,n) for t,n in frames if begin<=t<end]
        assert len(data)>1000
        result=dict(label=label,start=begin,end=end,count=len(data),over16=sum(n>16700000 for t,n in data))
        add(result,'frame',[n for t,n in data])
        if view is not None:
            capture=[r for r in view if begin<=int(r['utc'])<end]
            assert [int(r['utc']) for r in capture]==[t for t,_ in data], 'incomplete view log'
            result['frames1080p']=sum(r['width']=='1920' and r['height']=='1080' for r in capture)
            result['front']=sum(abs(abs(float(r['yaw']))-180)<.001 and abs(float(r['pitch']))<.001 for r in capture)
            result['windowActive']=sum(r['active']=='true' for r in capture)
        result['long']=[]
        for t,n in data:
            if n<=16700000:continue
            phases=next((r for r in phase if abs(int(r['utc'])-t)<=2 and int(r['total'])==n),None)
            parts={} if phases is None else {k:round(int(v)/1e6,4) for k,v in phases.items() if k not in ('utc','total')}
            if parts:assert abs(sum(parts.values())-n/1e6)<.001
            pauses=[ns/1e6 for j,ns in gc if t-n/1e6-1<=j<=t+1]
            result['long'].append(dict(utc=t,ms=n/1e6,dominant=max(parts,key=parts.get) if parts else 'untraced',phases=parts,safepoints=pauses))
        res.append(result)
    return res

def rig_runs(folder,starts):
    ticks=rows(folder/'ticks.csv')
    windows=[]
    for key,label,start in zip((60,80),('aster/hover','orbit/turn'),starts):
        i=next(i for i,r in enumerate(ticks) if int(r['tick'])==start)+240
        block=ticks[i:i+1200]
        assert len(block)==1200 and all(int(r['viewers'])==1 and r['tier']=='HIGH' and int(r['age'])==j%key for j,r in enumerate(block))
        windows.append((label,int(block[0]['utc']),int(ticks[i+1200]['utc'])))
    return render_trace(folder,windows)

def saves(folder):
    ticks=rows(folder/'ticks.csv')
    result=[]
    for line in (folder/'saves.txt').read_text().splitlines():
        if 'AUTOSAVE utc=' not in line:continue
        info=dict(re.findall(r'(\w+)=([\w]+)',line))
        now=int(info['tick'])
        i=next(i for i,r in enumerate(ticks) if int(r['tick'])==now)
        # Vanilla timing is published in the following row.
        interval=[int(r['prev_vanilla_ns'])/1e6 for r in ticks[i-21:i+2]]
        result.append(dict(tick=now,n=int(info['players']),spread=info['spread']=='true',early=int(info['early']),
            earlyMs=int(info['earlyNs'])/1e6,saveMs=int(info['totalNs'])/1e6,playerMs=int(info['playerNs'])/1e6,
            tickMs=interval[-1],worst23TicksMs=max(interval)))
    return result

def analyze(root):
    results=rows(root/'final/results.csv')
    marks=(root/'models/marks.txt').read_text()
    starts=list(map(int,re.findall(r'mark rig/[^ ]+ tick=(\d+)',marks)))[:2]
    assert len(starts)==2
    data=dict(battle=render_trace(root/'final',[(r['players']+'-'+r['run'],int(r['begin_ms']),int(r['end_ms'])) for r in results]),
              rigs03=rig_runs(root/'repeat03',[67878,69385]),rigs04=rig_runs(root/'models',starts),
              pairedSaves=saves(root/'trial'),timedSave=saves(root/'final'))
    cases=['battle','rigs03','rigs04']
    for name in ['limited','repeat04']:
        if not (root/name/'results.csv').exists():continue
        results=rows(root/name/'results.csv')
        data[name]=render_trace(root/name,[(r['players']+'-'+r['run'],int(r['begin_ms']),int(r['end_ms'])) for r in results])
        data[name+'Saves']=saves(root/name)
        cases.append(name)
    for case in cases:
        for row in data[case]:
            print(case,row['label'],row['count'],row['frame95'],row['frame99'],row['frame100'],row['over16'])
    for event in data['pairedSaves']+data['timedSave']:print('save',event)
    return data
if __name__=='__main__':
    folder=Path(sys.argv[1])
    (folder/'analysis.json').write_text(json.dumps(analyze(folder),indent=2))

