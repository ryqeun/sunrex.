"""CORE-24: one result row per real-phone check, appended as JSON lines to $ROWS (default realphone-rows.jsonl).

realphone_report.py turns the rows of every job into docs/REALPHONE.md and a dated [ci] note in HANDOFF.
"""
import datetime
import json
import os


def add(source, device, android, check, result, video="", minutes_left=None, detail=""):
    row = {"date": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%d %H:%M UTC"),
           "sha": os.environ.get("GITHUB_SHA", "local")[:7], "source": source, "device": device,
           "android": str(android), "check": check, "result": result, "video": video,
           "minutes_left": "" if minutes_left is None else minutes_left, "detail": detail[:200]}
    with open(os.environ.get("ROWS", "realphone-rows.jsonl"), "a") as f:
        f.write(json.dumps(row) + "\n")
    return row


if __name__ == "__main__":  # realphone_rows.py SOURCE DEVICE ANDROID CHECK RESULT [DETAIL]
    import sys
    a = sys.argv[1:]
    add(a[0], a[1], a[2], a[3], a[4], detail=a[5] if len(a) > 5 else "")
