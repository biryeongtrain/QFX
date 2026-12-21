"""Pair committed pursuits with render intervals, retaining transition stalls."""
from pathlib import Path
import csv,json,re,sys,statistics
from raid_report import read,summary

def measure(folder):
    folder=Path(folder)
    report=read(folder)
    begin,end=report['utc']
    text=(folder/'server.log').read_text()
    cues=[(int(start),name) for name,start in re.findall(
        r'VESPER move \d+ (\w+) [^\n]*? (\d+)\s*$',text,re.M) if begin<=int(start)<=end]
    assert [m for _,m in cues]==report['moves']
    spans=[(t,t1) for (t,m),(t1,_) in zip(cues,cues[1:]+[(end,'')]) if m=='PURSUIT']
    assert spans and all(b>a for a,b in spans)
    def chasing(t):
        return any(a<=t<b for a,b in spans)
    with (folder/'frames.csv').open() as raw:
        intervals=[(int(t),int(dt)/1.e6) for t,dt in csv.reader(raw) if begin<=int(t)<=end]
    # FrameLog timestamps the END of the interval. Keep the historical series
    # for comparison and also include frames that span the exit to an attack.
    # Count each full frame only once even if two pursuits are adjacent.
    frames=[dt for t,dt in intervals if chasing(t)]
    touching=[dt for t,dt in intervals if any(a<t and t-dt<b for a,b in spans)]
    with (folder/'ticks.csv').open() as raw:
        ticks=[int(row['mspt_ns'])/1.e6 for row in csv.DictReader(raw) if chasing(int(row['utc']))]
    return dict(intervals=len(spans),duration_ms=sum(b-a for a,b in spans),
        distance=report['motion']['steps_by_move']['PURSUIT'],fps=round(1000/statistics.mean(frames),2),
        touching=dict(**summary(touching),fps=round(1000/statistics.mean(touching),2),
            over16=sum(dt>1000/60 for dt in touching),over33=sum(dt>1000/30 for dt in touching)),
        frames=summary(frames),ticks=summary(ticks),over16=sum(dt>1000/60 for dt in frames),
        over33=sum(dt>1000/30 for dt in frames),over50=sum(dt>50 for dt in frames))

if __name__=='__main__':
    print(json.dumps({Path(f).name:measure(f) for f in sys.argv[1:]},indent=2))
