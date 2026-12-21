"""Export a self-contained top-down replay of actual encounter positions."""
import json,sys
from pathlib import Path
from raid_report import read

def route(directory):
    meta=read(directory)
    t0,t1=meta['utc']
    lines=(Path(directory)/'server.log').read_text().split('utc='+str(t0),1)[1].split('utc='+str(t1),1)[0].splitlines()
    samples=[];cues=[]
    for line in lines:
        if 'VESPER route ' in line:
            r=line.split('VESPER route ',1)[1].split()
            cues.append([int(r[0]),r[1],*[round(float(n),4) for n in r[2:]]])
        if 'VESPER step ' in line:
            r=line.split('VESPER step ',1)[1].split()
            samples.append([int(r[0]),*[round(float(r[i]),3) for i in [11,12,9,8,10]],int(r[3]),int(r[5])])
    # An interrupt can publish two poses on one encounter tick. Keep the post-transition pose.
    samples=list({s[0]:s for s in samples}.values())
    assert len(cues[0])==11 and len(samples)>1 and samples==sorted(samples)
    return dict(size=meta['size'],ticks=meta['ticks'],result=meta['result'],motion=meta['motion'],cues=cues,p=samples)
if __name__=='__main__':
    out=Path(sys.argv[1])
    data=[route(Path(s)) for s in sys.argv[2:]]
    content=Path(__file__).with_name('routes.html').read_text()
    out.write_text(content.replace('/*REPLAY*/[]',json.dumps(data,separators=(',',':')).replace('<',r'\u003c')))
    print(out,out.stat().st_size)
