#!/usr/bin/env python3
"""Split e2e matrix entries into parallel shards (one fresh emulator each) so a full run takes ~12 min, not ~45.

Usage: shard.py RUNS_JSON DEFAULT_SCENARIOS [split]
  RUNS_JSON          the matrix list built in e2e.yml ([{"api":..,"variant":..,"scenarios"?:..,"ram"?:..}, ...])
  DEFAULT_SCENARIOS  what an entry without "scenarios" runs (the dispatch input, else "all")
  split              "false" keeps one job per entry (old behaviour, for debugging)

Nothing is dropped: every scenario of every entry runs in exactly one shard (checked by --self-test).
Weights are measured minutes on API 34 (run 47347772278 + tz run 47348471590); unknown names count 3 min.
"""
import json
import math
import sys

# run.sh's "all" (upgrade is gated on "all" or being listed, so it is listed explicitly here)
ALL = ["upgrade", "perms", "tz", "flow", "overlay", "two", "doze", "monkey", "screenoff", "escape", "fuzz", "backup", "oldapk", "dnd", "a11y", "rearm", "queue", "resume", "reboot", "extras"]
WEIGHT = {"upgrade": 1.1, "perms": 1.4, "tz": 10.0, "flow": 2.8, "overlay": 0.9, "two": 3.7, "doze": 2.4,
          "monkey": 6.7, "screenoff": 4.2, "escape": 3.5, "fuzz": 2.0, "backup": 2.5, "oldapk": 9.0, "dnd": 2.0, "a11y": 2.5, "rearm": 4.0, "queue": 9.0, "resume": 4.3, "reboot": 4.5, "extras": 2.7,
          "restrict": 7.8, "screens": 9.0}  # CORE-34, run 47452734688 (not in "all": > 5 min)
# Long manual/weekly scenarios: never share an emulator (each is its own measurement).
SOLO = {"chaos", "soak", "longring", "idle", "user2", "instr", "memlimit", "faults", "perf", "profilegen"}
TARGET = 10.0  # minutes of scenarios per shard (plus ~2 min emulator start)


def expand(words):
    out = []
    for w in words:
        for x in (ALL if w == "all" else [w]):
            if x not in out:
                out.append(x)
    return out


def split(names):
    solo = [[n] for n in names if n in SOLO]
    rest = [n for n in names if n not in SOLO]
    if not rest:
        return solo
    w = lambda n: WEIGHT.get(n, 3.0)
    k = max(1, math.ceil(sum(map(w, rest)) / TARGET))
    bins = [[] for _ in range(k)]
    load = [0.0] * k
    for n in sorted(rest, key=w, reverse=True):  # longest first into the least loaded shard
        i = load.index(min(load))
        bins[i].append(n)
        load[i] += w(n)
    return [b for b in bins if b] + solo


def shard(runs, default, do_split=True):
    out = []
    for e in runs:
        names = expand((e.get("scenarios") or default or "all").split())
        groups = split(names) if do_split else [names]
        for i, g in enumerate(groups, 1):
            # keep run.sh's own order inside a shard (reboot last, etc.)
            g = [n for n in ALL if n in g] + [n for n in g if n not in ALL]
            x = dict(e, scenarios=" ".join(g))
            x["shard"] = f"{i}of{len(groups)}" if len(groups) > 1 else "1of1"
            out.append(x)
    return out


def self_test():
    runs = [{"api": 26, "variant": "release"}, {"api": 34, "variant": "debug", "scenarios": "flow extras"},
            {"api": 34, "variant": "release", "scenarios": "chaos"}, {"api": 28, "scenarios": "flow two monkey soak"}]
    out = shard(runs, "all")
    for e in runs:
        want = sorted(expand((e.get("scenarios") or "all").split()))
        got = sorted(n for x in out if x["api"] == e["api"] and x.get("variant") == e.get("variant")
                     and x.get("ram") == e.get("ram") for n in x["scenarios"].split())
        assert got == want, (e, got, want)  # nothing lost, nothing doubled
    for x in out:
        s = x["scenarios"].split()
        assert sum(WEIGHT.get(n, 3) for n in s if n not in SOLO) <= 10.5 or len(s) == 1, x
        assert not (set(s) & SOLO) or len(s) == 1, x
    assert len([x for x in out if x["api"] == 26]) == 8  # 79.2 min of "all" / 10 per shard (A1 rearm, A4 queue, L2 oldapk, L6 dnd, L7 a11y)
    print("shard.py self-test OK:", len(out), "jobs")


if __name__ == "__main__":
    if sys.argv[1:] == ["--self-test"]:
        self_test()
        sys.exit(0)
    print(json.dumps(shard(json.loads(sys.argv[1]), sys.argv[2] if len(sys.argv) > 2 else "all",
                           (sys.argv[3] if len(sys.argv) > 3 else "true") != "false")))
