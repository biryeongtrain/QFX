"""Time repeated edits to the live reflection without PNG/video capture.
The fixture issues two consecutive fills, then a qfx status marker on the same server tick.
Usage: python3 qa/live_bench.py path/to/evidence/edits
"""
import json,re,sys
from pathlib import Path
from report import rows, values, add

def analyze(d):
    console=(d/'events.txt').read_text().splitlines()
    marks=[]
    for i,line in enumerate(console):
        m=re.search(r'mark status 0 tick=(\d+) utc=(\d+)',line)
        if m and i>=2 and 'filled 140 block' in console[i-2] and 'filled 98 block' in console[i-1]:
            marks.append(tuple(map(int,m.groups())))
    assert len(marks)>=4 and all(b[1]-a[1]>4000 for a,b in zip(marks,marks[1:])),marks
    frames=values(d/'frames.csv')
    ticks=rows(d/'ticks.csv')
    view=rows(d/'qfx-view.csv') if (d/'qfx-view.csv').exists() else None
    records=[]
    for tick,t in marks:
        assert frames[0][0]<t and frames[-1][0]>t+4000
        samples=[duration for end,duration in frames if t<=end<t+4000]
        assert len(samples)>100
        # prev_vanilla_ns in the next row is the elapsed MC tick time. Include the command tick.
        # The first tick's world clock can increment after the command.
        block=[r for r in ticks if tick<=int(r['tick'])<tick+80]
        assert len(block)==80 and all(r['viewers']=='0' for r in block)
        info=dict(tick=tick,utc=t,frames=len(samples),over16=sum(n>16700000 for n in samples))
        if view is not None:
            capture=[r for r in view if t<=int(r['utc'])<t+4000]
            assert len(capture)==len(samples)
            info['frames1080p']=sum(r['width']=='1920' and r['height']=='1080' for r in capture)
            info['fixed']=sum(abs(abs(float(r['yaw']))-180)<.001 and abs(float(r['pitch'])-10)<.001 for r in capture)
        add(info,'frame',samples)
        add(info,'server',[int(r['prev_vanilla_ns']) for r in ticks if tick<int(r['tick'])<=tick+80])
        add(info,'qfx',[int(r['qfx_ns']) for r in block])
        records.append(info)
    return records

if __name__=='__main__':
    d=Path(sys.argv[1])
    result=analyze(d)
    for r in result:print(r['tick'],r['frames'],r['over16'],r['frame95'],r['frame100'],r['server100'])
    (d/'measurements.json').write_text(json.dumps(result,indent=2)+'\n')
