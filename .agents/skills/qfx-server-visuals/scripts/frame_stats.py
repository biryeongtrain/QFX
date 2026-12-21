#!/usr/bin/env python3
"""Report render-loop frame times. Input CSV is unix_ms,frame_ns (header optional)."""
import argparse
import csv
import json
from pathlib import Path


def percentile(sorted_values, pct):
    low, remainder = divmod((len(sorted_values) - 1) * pct, 100)
    high = min(low + 1, len(sorted_values) - 1)
    return round((sorted_values[low] * (100 - remainder) + sorted_values[high] * remainder) / 100e6, 3)


def report(samples):
    values = sorted(samples)
    if not values:
        raise ValueError("empty sample")
    return {
        "frames": len(values),
        "fps": round(1e9 * len(values) / sum(values), 2),
        "ms": {f"p{p}": percentile(values, p) for p in (50, 95, 99, 100)},
        "over_1_60s": sum(v * 60 > 1_000_000_000 for v in values),
        "over_1_30s": sum(v * 30 > 1_000_000_000 for v in values),
    }


def read(path):
    data = []
    with path.open(newline="", encoding="utf-8-sig") as stream:
        for i, row in enumerate(csv.reader(stream), 1):
            if i == 1 and row == ["unix_ms", "frame_ns"]:
                continue
            if len(row) != 2:
                raise ValueError(f"line {i} should contain unix_ms,frame_ns")
            time, interval = map(int, row)
            if interval <= 0 or (data and time < data[-1][0]):
                raise ValueError(f"check frame interval and clock at line {i}")
            data.append((time, interval))
    return data


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("csv", type=Path)
    parser.add_argument("--start-ms", type=int, help="scene start in Unix milliseconds")
    parser.add_argument("--entry-ms", type=int, default=5000)
    parser.add_argument("--steady-ms", type=int, default=20000)
    args = parser.parse_args()
    try:
        frames = read(args.csv)
        if args.start_ms is None:
            result = {"all": report(n for _, n in frames)}
        else:
            start = args.start_ms
            split = start + args.entry_ms
            end = split + args.steady_ms
            if not (frames and frames[0][0] <= start < split < end <= frames[-1][0]):
                raise ValueError("incomplete measurement window, include frames before and after the scene")
            result = {"start_ms": start, "entry_ms": args.entry_ms, "steady_ms": args.steady_ms,
                      "entry": report(n for t, n in frames if start < t <= split),
                      "steady": report(n for t, n in frames if split < t <= end)}
        print(json.dumps(result, indent=2))
    except (OSError, ValueError) as error:
        parser.error(str(error))
