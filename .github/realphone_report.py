#!/usr/bin/env python3
"""CORE-24: turn the real-phone rows of one realphones.yml run into docs/REALPHONE.md + a dated [ci] HANDOFF note.

Usage: realphone_report.py ROWS_DIR DOCTOR_JSON [--repo .]
ROWS_DIR: every *.jsonl in it (one per job). DOCTOR_JSON: secrets-doctor.json (states only, no secret).
Env: GITHUB_RUN_ID, GITHUB_SHA, GITHUB_SERVER_URL, GITHUB_REPOSITORY (run link). Newest run on top in both files.
"""
import datetime
import glob
import json
import os
import sys

HEAD = ("# Real-phone results\n\nWritten by the \"Real phones (one button)\" workflow (`realphones.yml`), newest run on "
        "top. Owner presses Run; chat reads this file. Rows: one per check per phone.\n\n")
NOTES = "## Notes to chat Claude (from code)\n\n_Open:_\n\n"


def load(rows_dir):
    rows = []
    for f in sorted(glob.glob(os.path.join(rows_dir, "**", "*.jsonl"), recursive=True)):
        rows += [json.loads(x) for x in open(f) if x.strip()]
    return rows


def section(rows, doctor, run_id, run_url, sha, today):
    s = [f"## {today}: run [{run_id}]({run_url}) on `{sha}`", ""]
    s.append("Secrets: " + ", ".join(f"{v.get('title', k)} {v['state']}" for k, v in doctor.items()) + "  ")
    left = doctor.get("browserstack", {}).get("minutes_left")
    s.append(f"BrowserStack minutes left before the run: {'unknown' if left is None else left}")
    s.append("")
    if not rows:
        s.append("Nothing ran (no secret group was OK).")
    else:
        s += ["| Source | Device | Android | Check | Result | Video | Minutes left | Detail |",
              "|---|---|---|---|---|---|---|---|"]
        for r in rows:
            vid = f"[video]({r['video']})" if r.get("video") else ""
            det = str(r.get("detail", "")).replace("|", "/").replace("\n", " ")
            s.append(f"| {r['source']} | {r['device']} | {r['android']} | {r['check']} | **{r['result']}** | {vid} | "
                     f"{r.get('minutes_left', '')} | {det} |")
    return "\n".join(s) + "\n\n"


def note(rows, doctor, run_id, sha, today):
    n = {k: sum(1 for r in rows if r["result"] == k) for k in ("pass", "fail", "skipped")}
    other = [r for r in rows if r["result"] not in ("pass", "skipped")]
    missing = [v.get("title", k) for k, v in doctor.items() if v["state"] != "ok" and k != "play"]  # Play: not a phone
    s = (f"- {today} [ci] **Real phones run {run_id}** (`{sha}`): {n['pass']} pass, {len(other)} not passed, "
         f"{n['skipped']} skipped. Table: `docs/REALPHONE.md`.")
    if missing:
        s += " Not run (secret missing/invalid): " + ", ".join(missing) + "."
    for r in other[:8]:
        s += f"\n  - {r['source']} {r['device']} {r['android']}: {r['check']}: **{r['result']}** {r.get('detail', '')[:120]}"
    return s + "\n\n"


def main(argv):
    rows_dir, doctor_json = argv[0], argv[1]
    repo = argv[argv.index("--repo") + 1] if "--repo" in argv else "."
    doctor = json.load(open(doctor_json)) if os.path.exists(doctor_json) else {}
    rows = load(rows_dir)
    run_id = os.environ.get("GITHUB_RUN_ID", "local")
    run_url = f"{os.environ.get('GITHUB_SERVER_URL', 'https://github.com')}/{os.environ.get('GITHUB_REPOSITORY', '')}" \
              f"/actions/runs/{run_id}"
    sha = os.environ.get("GITHUB_SHA", "local")[:7]
    today = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%d")
    md = os.path.join(repo, "docs", "REALPHONE.md")
    old = open(md).read() if os.path.exists(md) else HEAD
    body = old[len(HEAD):] if old.startswith(HEAD) else old
    sec = section(rows, doctor, run_id, run_url, sha, today)
    open(md, "w").write(HEAD + sec + body)
    hf = os.path.join(repo, "docs", "HANDOFF.md")
    h = open(hf).read()
    if NOTES not in h:
        sys.exit("HANDOFF.md: notes heading not found")
    open(hf, "w").write(h.replace(NOTES, NOTES + note(rows, doctor, run_id, sha, today), 1))
    print(sec)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
