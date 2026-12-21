"""Compare the live surface against the same pack with /qfx probe off.
Each edit is followed by a four-second window. Use Python 3 and a toggle folder.
"""
from pathlib import Path
import json
import re
import statistics
import sys
from measure5 import condition
from report import add, rows, values


def summarize(samples):
    result = dict(frames=len(samples), over16=sum(ns > 16700000 for ns in samples),
                  fps=round(1e9 / statistics.mean(samples), 2))
    add(result, 'frame', samples)
    return result


def analyze(d):
    events = (d / 'events.txt').read_text()
    marks = [(int(t), int(b)) for t, b in re.findall(r'mark status 0 tick=(\d+) utc=(\d+)', events)]
    sync = [(int(t), int(n)) for n, t in re.findall(r'field SYNC pages=(\d+) packets=\d+ tick=(\d+)', events)]
    assert len(marks) == 16 and events.count('Successfully filled 98 block(s)') == 16
    frames = values(d / 'frames.csv')
    ticks = rows(d / 'ticks.csv')
    windows = []
    groups = {'live': [], 'off': []}
    for i, (tick, begin) in enumerate(marks):
        mode = ('live', 'off', 'off', 'live')[i // 4]
        end = begin + 4000
        assert frames[0][0] < begin and frames[-1][0] > end
        assert not i or marks[i-1][1] + 4000 <= begin
        samples = [ns for t, ns in frames if begin <= t < end]
        groups[mode].extend(samples)
        batch = [(t - tick, n) for t, n in sync if tick <= t < tick + 80]
        pages = sum(n for _, n in batch)
        assert pages == (2 if mode == 'live' else 0), (i, batch)
        stats = dict(mode=mode, tick=tick, start=begin, end=end, pages=pages,
                     lastSyncTicks=batch[-1][0] if batch else None)
        stats.update(summarize(samples))
        stats.update(condition(d, mode, begin, end, 10))
        block = [r for r in ticks if tick < int(r['tick']) <= tick + 80]
        assert len(block) == 80
        add(stats, 'server', [int(r['prev_vanilla_ns']) for r in block])
        windows.append(stats)
    return dict(windows=windows, pooled={k: summarize(ns) for k, ns in groups.items()})


if __name__ == '__main__':
    folder = Path(sys.argv[1])
    results = analyze(folder)
    (folder / 'measurements.json').write_text(json.dumps(results, indent=2) + '\n')
    for w in results['windows']:
        print(*(w[k] for k in ('mode', 'frames', 'fps', 'frame95', 'frame100', 'over16',
                              'server100', 'lastSyncTicks', 'focused')))
    print(results['pooled'])
