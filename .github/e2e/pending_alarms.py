#!/usr/bin/env python3
"""Print only the PENDING alarms from `adb shell dumpsys alarm` (stdin), one entry block each.

DAY 1 (c): `dumpsys alarm` also lists delivered alarms (Top Alarms, Alarm Stats, App Alarm history keep the
`*walarm*:com.runes.sunrex.RING` tag after delivery), so grepping the whole dump can't tell an armed alarm from a
past one. The pending lists are, by AOSP's AlarmManagerService.dump:
  API 26-30: "  Pending alarm batches: N" then "Batch{...}:" lines (column 0) with entries under them;
             "      Pending alarms:" (deferred while idle, entries at the header's indent);
             "  Past-due non-wakeup alarms: N".
  API 31+:   "  N pending alarms: " (the alarm store), "Pending user blocked background alarms: ",
             "Past-due non-wakeup alarms: N".
An entry is "<TYPE> #<n>: Alarm{...}" with its details (tag=..., operation=...) indented under it.
Exit 3 when the dump has no pending list at all (an unknown layout must never read as "nothing armed").
Self-test: pending_alarms.py --self-test
"""
import re
import sys

HEADER = re.compile(r"^\s*(Pending alarm batches:|\d+ pending alarms:|Pending alarms:|"
                    r"Past-due non-wakeup alarms:|Pending user blocked background alarms:)")
ENTRY = re.compile(r"^\s*[A-Z_]+ #\d+: Alarm\{")


def indent(line):
    return len(line) - len(line.lstrip(" "))


def pending(dump):
    """(found_a_pending_list, [entry lines]) for every alarm entry inside a pending list."""
    found, out, inside, head, entry_ind = False, [], False, 0, None
    for line in dump.splitlines():
        if HEADER.match(line):
            found, inside, head, entry_ind = True, True, indent(line), None
            continue
        if not inside:
            continue
        ind = indent(line)
        if ENTRY.match(line) and ind >= head:
            entry_ind = ind
            out.append(line)
        elif line.startswith("Batch{"):
            entry_ind = None  # API 26-30: a batch inside "Pending alarm batches"
        elif entry_ind is not None and line.strip() and ind > entry_ind:
            out.append(line)  # the entry's details
        elif line.strip() and ind > head and entry_ind is None:
            continue  # e.g. "Number of delayed alarms" under past-due: not an entry
        else:
            inside, entry_ind = False, None  # blank line or the next section
    return found, out


def main():
    found, lines = pending(sys.stdin.read())
    print("\n".join(lines))
    return 0 if found else 3


SAMPLE_26 = """\
  Next alarm clock information:
    user:0 pendingSend:false time:1700000000000 = 2026-12-05 04:00:00 = +3h

  Pending alarm batches: 2
Batch{1a2b num=1 start=100 end=100 flgs=0x3}:
    RTC_WAKEUP #0: Alarm{3c4d type 0 when 1700000000000 spry.sunrex}
      tag=*walarm*:com.runes.sunrex.RING
      type=0 whenElapsed=+3h when=2026-12-05 04:00:00
      operation=PendingIntent{5e6f: PendingIntentRecord{7a8b spry.sunrex broadcastIntent}}
Batch{9c0d num=1 start=200 end=200 flgs=0x1}:
    ELAPSED_WAKEUP #0: Alarm{1e2f type 2 when 200 android}
      tag=*walarm*:android.intent.action.TIME_TICK

  Past-due non-wakeup alarms: (none)
    Number of delayed alarms: 0, total delay time: 0

  Top Alarms:
    +1s0ms running, 3 wakeups, 3 alarms: u0a80:spry.sunrex
      *walarm*:com.runes.sunrex.RING
  Alarm Stats:
  u0a80:spry.sunrex +1s0ms 3 wakes 3 alarms, last -1m:
    +1s0ms 3 wakes 3 alarms: *walarm*:com.runes.sunrex.RING
"""

SAMPLE_34 = """\
Current Alarm Manager state:
  Next alarm clock information:
    user:0 pendingSend:false time:1700000000000

  3 pending alarms:
    RTC_WAKEUP #3: Alarm{aa type 0 origWhen 1700000000000 window 0 exactAllowReason=policy_permission repeatInterval=0 count=0 flags=0x3 alarmClock=AlarmClockInfo{triggerTime=1700000000000} spry.sunrex}
      policyWhenElapsed: requester=+3h app_standby=-1d
      tag=*walarm*:com.runes.sunrex.RING
      operation=PendingIntent{bb: PendingIntentRecord{cc spry.sunrex broadcastIntent}}
    ELAPSED #2: Alarm{dd type 3 origWhen 1 window 0 android}
      tag=*alarm*:android.intent.action.TIME_TICK
    RTC #1: Alarm{ee type 1 origWhen 2 window 0 com.android.phone}
      tag=*alarm*:something.else
  Stats:
    REBATCH_ALL_ALARMS: count=0, total=0.0ms

Pending user blocked background alarms:
  none

Pending alarms per uid: [1000:2, u0a80:1]

App Alarm history:
  u0a80:spry.sunrex: -1m
Top Alarms:
  +1s running, 3 wakeups, 3 alarms: u0a80:spry.sunrex
    *walarm*:com.runes.sunrex.RING
"""


def self_test():
    ring = "com.runes.sunrex.RING"
    for name, dump in (("26", SAMPLE_26), ("34", SAMPLE_34)):
        found, lines = pending(dump)
        text = "\n".join(lines)
        assert found, name
        assert ring in text, f"{name}: armed RING not seen in the pending list"
        assert "Top Alarms" not in text and "Alarm Stats" not in text and "per uid" not in text, name
        # the same dump with the armed entry gone (delivered or force-stopped): history still names RING
        gone = re.sub(r"\n\s*RTC_WAKEUP #\d+: Alarm\{[^\n]*spry\.sunrex\}(\n {6}[^\n]*)+", "", dump)
        assert ring in gone, f"{name}: sample must keep RING in its history"
        found, lines = pending(gone)
        assert found and ring not in "\n".join(lines), f"{name}: a delivered RING read as armed"
    # deferred while idle (API 26): entries at the header's own indent still count
    idle = "    Idle mode state:\n      Pending alarms:\n      RTC_WAKEUP #0: Alarm{1 type 0 when 5 spry.sunrex}\n" \
           "        tag=*walarm*:com.runes.sunrex.RING\n\n  Next wake from idle: null\n"
    assert ring in "\n".join(pending(idle)[1]), "idle-deferred RING not seen"
    # no pending list at all: unknown layout, must not read as "nothing armed"
    assert pending("Top Alarms:\n  *walarm*:com.runes.sunrex.RING\n") == (False, [])
    print("pending_alarms self-test ok")
    return 0


if __name__ == "__main__":
    sys.exit(self_test() if sys.argv[1:] == ["--self-test"] else main())
