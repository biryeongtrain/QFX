"""Pair real framebuffer samples with the authoritative encounter log. No slow samples are discarded."""
import csv, re, json, statistics, sys, math
from pathlib import Path

def summary(values):
    vals=sorted(values)
    def pct(q):return round(vals[min(len(vals)-1,int(q*len(vals)))],3)
    return dict(n=len(vals),mean=round(statistics.mean(vals),3),p50=pct(.5),p95=pct(.95),p99=pct(.99),p999=pct(.999),maximum=round(max(vals),3))

def read(directory):
    p=Path(directory)
    data=(p/'server.log').read_text()
    size,begin=map(int,re.findall(r'VESPER begin size=(\d+) (?:mode=(?:public|ranked)|practice=false) hp=\d+ utc=(\d+)',data)[-1])
    outcome,count,alive,ticks,hp,end=re.findall(r'VESPER ended (\w+) size=(\d+) survivors=(\d+) ticks=(\d+) hp=(\d+) utc=(\d+)',data)[-1]
    end=int(end)
    if end<=begin or int(count)!=size:
        raise ValueError('Latest raid has no matching end event. Wait for the current battle to finish.')
    moves=[x[0] for x in re.findall(r'VESPER move \d+ (\w+) [^\n]* (\d+)\s*$',data,re.M) if begin<=int(x[1])<=end]
    def rows(n):return list(csv.DictReader((p/n).open()))
    table=rows('ticks.csv')
    samples=[(i,row) for i,row in enumerate(table[:-1]) if begin<=int(row['utc'])<=end]
    # The vanilla counter omits some Fabric callbacks. Report both clocks separately.
    vanilla=[int(table[i+1]['prev_vanilla_ns'])/1e6 for i,_ in samples]
    whole=[int(row['mspt_ns'])/1e6 for _,row in samples]
    qfx=[int(row['qfx_ns'])/1e6 for i,row in samples]
    result=dict(size=size,utc=[begin,end],result=outcome,survivors=int(alive),ticks=int(ticks),hp=int(hp),
        tps=round(int(ticks)*1000/(end-begin),3),moves=moves,server_ms=summary(whole),vanilla_ms=summary(vanilla),over50ms=sum(x>50 for x in whole),
        end_hook_ms=summary(qfx),nodes_peak=max(int(r['nodes']) for i,r in samples),visual_packets=max(int(r['packets']) for i,r in samples))
    window=data.split('utc='+str(begin),1)[-1].split('utc='+str(end),1)[0]
    routes=[line.split('VESPER route ')[-1].split() for line in window.splitlines() if 'VESPER route ' in line]
    live=[line.split('VESPER step ')[-1].split() for line in window.splitlines() if 'VESPER step ' in line]
    if routes and live:
        points=[(float(s[11]),float(s[12])) for s in live]
        anchors=[(float(r[2]),float(r[3])) for r in routes]
        targets=[int(r[6]) for r in routes if int(r[6])>=0]
        # Stride routes are straight. Use committed anchors for the path length, including
        # partial strides at a phase transition. Samples give height and actual field coverage.
        def rounded(x):return round(x,3)
        result['motion']=dict(samples=len(points),cues=len(routes),count={m:moves.count(m) for m in sorted(set(moves))},
            targets=sorted(set(targets)),target_changes=sum(a!=b for a,b in zip(targets,targets[1:])),
            distance=rounded(sum(math.dist(a,b) for a,b in zip(anchors,anchors[1:]))),
            peak_radius=rounded(max(math.hypot(*x) for x in points)),
            span_xz=[[rounded(min(v)),rounded(max(v))] for v in zip(*points)],
            peak_pelvis_height=rounded(max(float(s[9]) for s in live)),
            quadrants=len({(x>=0,z>=0) for x,z in points if abs(x)>1 and abs(z)>1}),
            steps_by_move={m:rounded(sum(math.dist(a,b) for r,a,b in zip(routes,anchors,anchors[1:]) if r[1]==m))
                           for m in ('PURSUIT','SWEEP','LANCE','CORE','RETURN','STAR')})
    if (p/'frames.csv').exists():
        fv=[r for r in rows('qfx-view.csv') if begin<=int(r['utc'])<=end]
        live=[int(r['utc']) for r in fv if r['screen']=='false' and r['dimension']=='qfx:vesper' and r['overlay']=='false']
        frames=[(int(t),int(n)/1.e6) for t,n in csv.reader((p/'frames.csv').open()) if begin<=int(t)<=end]
        def frame_summary(a,b):
            values=[dt for t,dt in frames if a<=t<b]
            return dict(**summary(values),fps=round(1000/statistics.mean(values),2),over16=sum(x>1000/60 for x in values),
                over33=sum(x>1000/30 for x in values),over50=sum(x>50 for x in values))
        result.update(resolutions=sorted(set(r['width']+'x'+r['height'] for r in fv)),
            limit_values=sorted({int(r['limit']) for r in fv}),limiter_calls=int(fv[-1]['limiterCalls'])-int(fv[0]['limiterCalls']),
            foreground_pct=round(100*sum(r['active']=='true' for r in fv)/len(fv),3),
            active_delay_ms=live[0]-begin,entry_ms=frame_summary(begin,begin+1000),
            first_live_ms=frame_summary(live[0],live[0]+1000),entire_ms=frame_summary(begin,end+1),
            fight_ms=frame_summary(live[0],end+1),worst_frames_ms=sorted([(round(dt,3),t-begin) for t,dt in frames],reverse=True)[:6])
    return result
if __name__=='__main__':
    print(json.dumps(read(sys.argv[1]),indent=2))
