"""Inspect every frame and tick from the command marker as well as the first live frame."""
import csv,json,re,sys
from pathlib import Path
from raid_report import summary

def inspect(directory):
    root=Path(directory)
    def rows(name):
        with (root/name).open() as f:return list(csv.DictReader(f))
    text=(root/'server.log').read_text()
    start=int(re.findall(r'VESPER begin size=\d+ (?:mode=(?:public|ranked)|practice=false) hp=\d+ utc=(\d+)',text)[-1])
    marks=[int(t) for t in re.findall(r'mark status .*?utc=(\d+)',text) if int(t)<=start]
    command=marks[-1] if marks and start-marks[-1]<5000 else start
    ticks=rows('ticks.csv')
    frames=[(int(t),int(ns)/1e6) for t,ns in csv.reader((root/'frames.csv').open())]
    views=rows('qfx-view.csv')
    slow={int(r['utc']):r for r in rows('qfx-slow.csv')}
    visible=next(int(r['utc']) for r in views if int(r['utc'])>=command and r['dimension']=='qfx:vesper' and r['screen']==r['overlay']=='false')
    def span(a,b):
        values=[(d,t) for t,d in frames if a<=t<b]
        times=[d for d,_ in values]
        view=[r for r in views if a<=int(r['utc'])<b]
        if not times or not view:return None
        worst,t=max(values)
        worst_view=min(view,key=lambda r:abs(int(r["utc"])-t))
        parts={k:round(int(v)/1e6,3) for k,v in slow.get(t,{}).items() if k!='utc'}
        server=[int(s['mspt_ns'])/1e6 for s in ticks if a<=int(s['utc'])<b]
        return dict(**summary(times),over16=sum(d>1000/60 for d in times),over33=sum(d>1000/30 for d in times),
                    over50=sum(d>50 for d in times),worst_offset=t-a,worst_parts_ms=parts,
                    worst_view={k:worst_view[k] for k in ["dimension","screen","overlay","active"]},
                    fps=round(len(times)*1000/sum(times),2),peak_tick_ms=round(max(server,default=0),3),
                    foreground=all(r['active']=='true' for r in view),
                    limiter_calls=int(view[-1]['limiterCalls'])-int(view[0]['limiterCalls']))
    out=dict(command=command,begin=start,first_active=visible,activation_ms=visible-command,
             first_second=span(command,command+1000),through_first_live_second=span(command,visible+1000),
             first_live_second=span(visible,visible+1000),first_five=span(command,command+5000))
    primed=[int(t) for t in re.findall(r'prime start utc=(\d+)',text) if int(t)<command]
    if primed:
        prime=primed[-1]
        out.update(pack_ack=prime,prime_to_start=span(prime,command))
        normal=next((int(r['utc']) for r in views if prime<=int(r['utc'])<command and r['overlay']==r['screen']=='false'),None)
        if normal:out['lobby_visible']=span(normal,command)
    return out

if __name__=='__main__':print(json.dumps(inspect(sys.argv[1]),indent=2))
