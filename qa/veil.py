"""Build the offline before/after viewer from the original framebuffer PNGs and frame log."""
import base64,csv,json,sys
from pathlib import Path
from raid_entry import inspect
from raid_report import read

def source(path):
    return 'data:image/png;base64,'+base64.b64encode(Path(path).read_bytes()).decode('ascii')

def timeline(location):
    root=Path(location)
    info=inspect(root)
    overall=read(root)
    data={}
    for key,t in [('first_second',info['command']),('first_live_second',info['first_active'])]:
        with (root/'frames.csv').open() as raw:
            series=[[int(utc)-t,round(int(n)/1e6,3)] for utc,n in csv.reader(raw) if t<=int(utc)<t+1000]
        window=info[key]
        assert len(series)==window['n']
        data[key]=dict(samples=series,fps=window['fps'],maximum=window['maximum'],miss=window['over16'])
    return dict(data,delay=info['activation_ms'],avg=overall['server_ms']['mean'],p99=overall['server_ms']['p99'])

if __name__=='__main__':
    out,before,after,old,new=sys.argv[1:]
    html=Path(__file__).with_suffix('.html').read_text()
    values=json.dumps([timeline(old),timeline(new)],separators=(',',':'))
    html=html.replace('/*SAMPLES*/[]',values).replace('__BEFORE__',source(before)).replace('__AFTER__',source(after))
    Path(out).write_text(html)

