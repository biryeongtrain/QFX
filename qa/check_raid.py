"""Check the recorded 0.9 acceptance conditions without setting a runtime FPS cap."""
from pathlib import Path
import csv,json,re,sys
from raid_entry import inspect
from raid_report import read

def verify(root):
    root=Path(root)
    meta=read(root)
    size=meta['size']
    a,b=meta['utc']
    with (root/'ticks.csv').open() as f:
        rows=[r for r in csv.DictReader(f) if a<=int(r['utc'])<=b]
    assert rows and size in (20,30)
    assert all(r['tier']=='VESPER' and r['pressure']=='false' and int(r['viewers'])==size for r in rows)
    assert meta['limiter_calls']==0 and meta['limit_values']==[260]
    assert meta['foreground_pct']==100 and meta['resolutions']==['1920x1080']
    options=(root/('configuration.txt' if (root/'configuration.txt').exists() else 'options.txt')).read_text().splitlines()
    assert 'enableVsync:false' in options and 'maxFps:260' in options
    assert meta['result']=='VICTORY' and meta['hp']==0
    assert {'PURSUIT','LANCE','CORE','RETURN','SEALS','DEATH'}.issubset(meta['moves'])
    text=(root/'server.log').read_text()
    window=text.split('utc='+str(a),1)[1].split('utc='+str(b),1)[0]
    seats=re.findall(r'VESPER seat \S+ (\d+) ',window)
    assert sorted(map(int,seats))==list(range(size))
    assert f'VESPER assembled {size} utc=' in window
    assert meta['over50ms']==0
    result=dict(size=size,ticks=len(rows),frames=meta['entire_ms']['n'],
        quality_guard_ticks=sum(r['pressure']=='true' for r in rows),
        longest_render_ms=meta['fight_ms']['maximum'],server_max_ms=meta['server_ms']['maximum'])
    if (root/'entry.json').exists():
        entry=inspect(root)
        assert entry==json.loads((root/'entry.json').read_text())
        for key in ['first_second','first_live_second','first_five']:
            assert entry[key]['foreground'] and entry[key]['limiter_calls']==0
        result['first_live_max_ms']=entry['first_live_second']['maximum']
    return result

if __name__=='__main__':
    print(json.dumps({Path(n).name:verify(n) for n in sys.argv[1:]},indent=2))

