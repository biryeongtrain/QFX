"""Reproduce fixed 1,200-tick samples. Write per-run rows only, no averaging of percentiles.
Usage: python3 qa/report.py ticks.csv frames.csv [observer CSV folder] [output folder]
"""
import csv,sys,math,statistics,json
from pathlib import Path
def rows(p):
    with open(p) as f:return list(csv.DictReader(f))
def values(p):
    with open(p) as f:return [list(map(int,r)) for r in csv.reader(f) if r]
def rank(x,p):
    return sorted(x)[math.ceil(len(x)*p/100)-1]
def add(summary,k,ns):
    x=[n/1e6 for n in ns]
    for p in (50,95,99,100):
        summary[k+str(p)]=round(rank(x,p),5)
    summary[k+'_mean']=round(statistics.mean(x),5)
def sessions(ticks):
    groups=[]
    for r in ticks:
        key=(r['tier'],int(r['viewers']))
        if not groups or groups[-1][0]!=key:groups.append((key,[]))
        groups[-1][1].append(r)
    return groups
def report(ticks,frames,folder,dest):
    dest.mkdir(exist_ok=True,parents=True)
    allrows=[]
    observer=[values(f) for f in sorted(folder.glob('QuayQA??.csv'))]
    for (tier,pop),rs in sessions(ticks):
        print(tier,pop,len(rs),rs[0]['utc'],rs[-1]['utc'])
        if pop not in [1,40] or tier not in ('SAFE','HIGH','SHOW'):continue
        # First two loops of a tier are warmup. Require one more row for previous-tick measurement.
        for j in range(3 if pop==40 and tier=='HIGH' else 1):
            n=240+j*1200
            if len(rs)<n+1201:break
            block=rs[n:n+1200]
            begin,end=int(block[0]['utc']),int(rs[n+1200]['utc'])
            f=[dur for at,dur in frames if begin<=at<end]
            if len(f)<1000:continue
            assert len(block)==1200 and int(block[-1]['tick'])-int(block[0]['tick'])==1199
            assert all(sum(1 for z in block if int(z['age'])==a)==10 for a in range(120))
            fps=1e9/statistics.mean(f)
            info=dict(tier=tier,players=pop,run=j+1,begin_ms=begin,end_ms=end,seconds=(end-begin)/1000,frames=len(f),fps=round(fps,2),over16_7=sum(t>16700000 for t in f))
            add(info,'frame',f)
            add(info,'server',[int(z['prev_vanilla_ns']) for z in rs[n+1:n+1201]])
            add(info,'qfx',[int(z['qfx_ns']) for z in block])
            info['guardTicks']=sum(z['pressure']=='true' for z in block)
            info['maxNodes']=max(int(z['nodes']) for z in block)
            info['viewPacketsDelta']=int(rs[n+1200]['packets'])-int(block[0]['packets'])
            info['clientTarget']=(info['frame95']<=16.7 and info['frame99']<=25) if tier=='HIGH' else ''
            info['serverTarget']=(info['server95']<=45 and info['server99']<=50 and info['qfx95']<=2) if pop==40 else ''
            wire=[]
            if pop==40:
                for client in observer:
                    buckets=[z for z in client if z[0]*1000>=begin and (z[0]+1)*1000<=end]
                    if len(buckets)>=57:wire.append([statistics.mean(z[k] for z in buckets) for k in (1,2,3,4)])
            info['wirePeers']=len(wire)
            for k,label in enumerate(['wireBps','wirePps','metadataBps','particlesBps']):
                info[label]=round(statistics.mean(x[k] for x in wire),2) if wire else ''
            allrows.append(info)
            print('  ',j+1,info['fps'],'fps / ms p95,99',info['frame95'],info['frame99'],'/ server',info['server95'],info['server99'],'/ qfx', info['qfx95'],'/ peer B/s',info['wireBps'])
    if allrows:
        with (dest/'results.csv').open('w',newline='') as file:
            w=csv.DictWriter(file,fieldnames=allrows[0].keys())
            w.writeheader();w.writerows(allrows)
if __name__=='__main__':
    report(rows(sys.argv[1]),values(sys.argv[2]),Path(sys.argv[3] if len(sys.argv)>3 else 'build'),Path(sys.argv[4] if len(sys.argv)>4 else 'build/bench'))
