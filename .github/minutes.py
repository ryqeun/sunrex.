#!/usr/bin/env python3
"""Z4: Actions minutes used this month (sum of every job rounded up to the minute, as GitHub bills Linux runners).
Not needed while the repo is public (standard runners are free since 2026-12-04, CORE-6); kept for when it goes private again.
Usage: python3 .github/minutes.py [YYYY-MM]   (needs gh; counts this repo only)."""
import datetime, json, math, subprocess, sys

REPO = "ryqeun/sunrex."
month = sys.argv[1] if len(sys.argv) > 1 else datetime.date.today().strftime("%Y-%m")
def gh(path):
    return json.loads(subprocess.run(["gh", "api", path], check=True, capture_output=True, text=True).stdout)
def t(s):
    return datetime.datetime.fromisoformat(s.replace("Z", "+00:00"))

total, by_wf, page = 0, {}, 1
while True:
    runs = gh(f"repos/{REPO}/actions/runs?created=>={month}-01&per_page=100&page={page}")["workflow_runs"]
    runs = [r for r in runs if r["created_at"].startswith(month)]
    if not runs:
        break
    for r in runs:
        for j in gh(f"repos/{REPO}/actions/runs/{r['id']}/jobs?per_page=100")["jobs"]:
            if j.get("started_at") and j.get("completed_at") and j["conclusion"] != "skipped":
                m = math.ceil(max((t(j["completed_at"]) - t(j["started_at"])).total_seconds(), 1) / 60)
                total += m
                by_wf[r["name"]] = by_wf.get(r["name"], 0) + m
    page += 1
for k, v in sorted(by_wf.items(), key=lambda x: -x[1]):
    print(f"{v:5d}  {k}")
print(f"{total:5d}  TOTAL {month}")
