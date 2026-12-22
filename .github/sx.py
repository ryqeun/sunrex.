#!/usr/bin/env python3
"""One command for each chore Claude used to do by hand, printing only what matters (docs/CONTEXT.md, "Commands").

  sx.py status             one screen: main, releases, open PRs and issues, security switches
  sx.py wait [REF]         wait for every CI run of a commit or branch (default: this commit)
  sx.py why RUN_ID         why a run failed: job, step and the telling log lines
  sx.py e2e [SCENARIOS]    start the emulator tests on this branch (default: all)
  sx.py ship "Title"       every gate, push, PR, wait, merge. Stops at the first thing that isn't green
  sx.py shots [FILTER]     render the screens and put them on one picture

wait and ship stop after --minutes (default 9) with exit code 3 = still running: run the same command again.
Needs only python3 and gh (shots also needs Pillow). Never prints secrets, never deletes, never forces."""
import argparse, json, pathlib, re, subprocess, sys, time

REPO = "ryqeun/sunrex."
API = f"repos/{REPO}"
ROOT = pathlib.Path(__file__).resolve().parents[1]
OK = {"success", "skipped", "neutral"}
RUNNING = 3
SAFETY, BUILD, E2E = "Public repo safety", "Android build", "Emulator e2e"
HANDOFF_MAX = 30_000  # every session reads this file: it once grew to 178 KB, about 45 000 tokens a time
TELLING = re.compile(r"FAILED|AssertionError|::error|##\[error\]|^e: |\bseed \d|Exception:|\bFAIL\b|429 Too Many|^Error\b|failed resolution|no candidates|over its budget")
NOISE = re.compile(r"echo |Task :.*(UP-TO-DATE|NO-SOURCE)|org\.gradle\.|\[36;1m")


def sh(*cmd, check=True):
    r = subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True)
    if check and r.returncode:
        sys.exit(f"{' '.join(cmd[:4])}: {(r.stderr or r.stdout).strip()[:400]}")
    return r.stdout.strip()


def gh(path, *args):
    out = sh("gh", "api", f"{API}{path}", *args)
    return json.loads(out) if out else None


def gh_or_none(path):
    r = subprocess.run(["gh", "api", f"{API}{path}"], capture_output=True, text=True)
    return json.loads(r.stdout) if r.returncode == 0 and r.stdout else None


# ---- rules (pure, tested in .github/tests/test_sx.py) ----
def is_docs(path):
    return path.startswith("docs/") or path.endswith(".md")


def kind(files):
    """docs: nothing the app or CI uses. ci: scripts and workflows. app: anything that can change the app or how it is tested."""
    rest = [f for f in files if not is_docs(f)]
    if not rest:
        return "docs"
    return "ci" if all(f.startswith(".github/") and not f.startswith(".github/e2e/") for f in rest) else "app"


def required(what):
    """(workflow, event) pairs that must exist and be green. A run that hasn't shown up yet is not a pass."""
    need = {(SAFETY, "push"), (SAFETY, "pull_request")}
    if what != "docs":
        need.add((BUILD, "pull_request"))
    return need


def newest(runs):
    """The latest run of each workflow and event."""
    best = {}
    for r in runs:
        k = (r["name"], r["event"])
        if k not in best or r["id"] > best[k]["id"]:
            best[k] = r
    return best


def verdict(runs, need=()):
    """(state, lines): green, red or wait."""
    best = newest(runs)
    bad = [r for r in best.values() if r["status"] == "completed" and r["conclusion"] not in OK]
    if bad:
        return "red", [f"RED {r['name']} ({r['event']}): {r['conclusion']}  ->  sx.py why {r['id']}" for r in bad]
    missing = [f"{n} ({e}): not started" for n, e in sorted(need) if (n, e) not in best]
    busy = [f"{r['name']} ({r['event']}): {r['status']}" for r in best.values() if r["status"] != "completed"]
    if missing or busy or not best:
        return "wait", missing + busy or ["no runs yet"]
    return "green", [f"green: {len(best)} runs"]


def telling(log, limit=25):
    """The lines of a job log that say what went wrong, without timestamps and repeats."""
    out = []
    for line in log.splitlines():
        line = re.sub(r"^\S+Z ", "", line).strip()
        if TELLING.search(line) and not NOISE.search(line) and line[:220] not in out:
            out.append(line[:220])
    return out[:limit]


# ---- commands ----
def runs_of(sha):
    return gh(f"/actions/runs?head_sha={sha}&per_page=100")["workflow_runs"]


def poll(sha, need, minutes, run_id=None):
    end = time.time() + minutes * 60
    while True:
        runs = runs_of(sha)
        extra = set(need)
        if run_id and not any(r["id"] == run_id for r in runs):
            runs.append(gh(f"/actions/runs/{run_id}"))
        state, lines = verdict(runs, extra)
        if state != "wait" or time.time() > end:
            print("\n".join(lines))
            return state
        time.sleep(20)


def finish(state):
    if state == "wait":
        print("still running: same command again")
        sys.exit(RUNNING)
    if state == "red":
        sys.exit(1)


def resolve(ref):
    return gh(f"/commits/{ref}")["sha"] if ref else sh("git", "rev-parse", "HEAD")


def cmd_wait(a):
    finish(poll(resolve(a.ref), (), a.minutes))


def cmd_why(a):
    jobs = gh(f"/actions/runs/{a.run}/jobs?per_page=100")["jobs"]
    bad = [j for j in jobs if j["status"] == "completed" and j["conclusion"] not in OK]
    print(f"{len(bad)} of {len(jobs)} jobs not green")
    for j in bad[:6]:
        steps = [s["name"] for s in j["steps"] if s["conclusion"] not in OK and s["status"] == "completed"]
        print(f"\n== {j['name']} ({j['conclusion']}): {', '.join(steps)}")
        log = subprocess.run(["gh", "api", f"{API}/actions/jobs/{j['id']}/logs"], capture_output=True, text=True).stdout
        print("\n".join(telling(log)) or "no telling line in the log")


def memo():
    return pathlib.Path(sh("git", "rev-parse", "--absolute-git-dir")) / "sx.json"


def recall():
    return json.loads(memo().read_text()) if memo().exists() else {}


def note(**kw):
    memo().write_text(json.dumps({**recall(), **kw}))


def start_e2e(branch, scenarios="all"):
    sha = resolve(None)
    before = {r["id"] for r in gh(f"/actions/workflows/e2e.yml/runs?branch={branch}&per_page=20")["workflow_runs"]}
    sh("gh", "api", "-X", "POST", f"{API}/actions/workflows/e2e.yml/dispatches", "-f", f"ref={branch}", "-F", f"inputs[scenarios]={scenarios}")
    for _ in range(12):
        time.sleep(5)
        for r in gh(f"/actions/workflows/e2e.yml/runs?branch={branch}&per_page=20")["workflow_runs"]:
            if r["id"] not in before and r["head_sha"] == sha:
                print(f"e2e {scenarios}: run {r['id']}")
                return r["id"]
    sys.exit("e2e was asked for but no run on this commit appeared: is the branch pushed?")


def cmd_e2e(a):
    run = start_e2e(sh("git", "branch", "--show-current"), a.scenarios)
    if a.scenarios == "all":
        note(e2e_sha=resolve(None), e2e_run=run)


def cmd_ship(a):
    branch = sh("git", "branch", "--show-current")
    if branch in ("", "main"):
        sys.exit("ship works from a branch, not from main")
    if sh("git", "status", "--porcelain"):
        sys.exit("commit your changes first")
    sh("git", "fetch", "-q", "origin", "main")
    if subprocess.run(["git", "merge-base", "--is-ancestor", "origin/main", "HEAD"], cwd=ROOT).returncode:
        sys.exit("main moved on: merge origin/main first, so what is tested is what gets merged")
    files = sh("git", "diff", "--name-only", "origin/main...HEAD").splitlines()
    if not files:
        sys.exit("nothing to ship")
    if "[skip ci]" in sh("git", "log", "origin/main..HEAD", "--format=%B"):
        sys.exit("a commit says [skip ci]: it would land in the squash message and skip main's CI")
    what, sha, tree = kind(files), resolve(None), sh("git", "rev-parse", "HEAD^{tree}")
    print(f"{what} change, {len(files)} files, {sha[:7]}")
    if what != "docs" and recall().get("local_tree") != tree:
        gate = ["bash", ".github/local-ci.sh"] + (["ci"] if what == "ci" else [])
        r = subprocess.run(gate, cwd=ROOT, capture_output=True, text=True)
        if r.returncode:
            sys.exit("local gate failed:\n" + "\n".join((r.stdout + r.stderr).strip().splitlines()[-25:]))
        note(local_tree=tree)
        print("local gate green")
    sh("git", "-c", "push.negotiate=true", "push", "-q", "-u", "origin", branch)
    prs = gh(f"/pulls?state=open&head={REPO.split('/')[0]}:{branch}")
    pr = prs[0] if prs else gh("/pulls", "-f", f"title={a.title}", "-f", f"head={branch}", "-f", "base=main", "-f", f"body={a.body or a.title}")
    print(f"PR #{pr['number']}")
    run = None
    if what == "app":
        run = recall().get("e2e_run") if recall().get("e2e_sha") == sha else start_e2e(branch)
        note(e2e_sha=sha, e2e_run=run)
    finish(poll(sha, required(what), a.minutes, run))
    if run and gh(f"/actions/runs/{run}")["conclusion"] != "success":
        sys.exit(f"the full e2e {run} is not green")
    m = gh(f"/pulls/{pr['number']}/merge", "-X", "PUT", "-f", "merge_method=squash", "-f", f"sha={sha}", "-f", f"commit_title={a.title} (#{pr['number']})")
    print(f"merged as {m['sha'][:7]}" + ("" if what == "docs" else ". Next: sx.py wait main"))


def cmd_status(_):
    head = gh("/commits/main")
    state, lines = verdict(runs_of(head["sha"]))
    print(f"main {head['sha'][:7]} {head['commit']['message'].splitlines()[0][:70]}\n  CI {state}: {'; '.join(lines)}")
    for wf in ("android.yml", "e2e.yml"):
        q = "branch=main&per_page=1&status=completed"
        for r in gh(f"/actions/workflows/{wf}/runs?{q}")["workflow_runs"]:
            print(f"  last {r['name']}: {r['conclusion']} ({r['event']}, {r['created_at'][:10]}, {r['head_sha'][:7]})" + ("" if r["conclusion"] in OK else f"  ->  sx.py why {r['id']}"))
    for tag in ("latest", "play-bundle"):
        rel = gh_or_none(f"/releases/tags/{tag}")
        print(f"  {tag}: " + (", ".join(f"{x['name']} {x['size']:,} bytes {x['updated_at'][:10]}" for x in rel["assets"] if not x["name"].endswith(".txt")) + f" from {rel['target_commitish'][:7]}" if rel else "MISSING"))
    issues = gh("/issues?state=open&per_page=50")
    print("open: " + ("; ".join(f"{'PR ' if 'pull_request' in i else ''}#{i['number']} {i['title'][:60]}" for i in issues) or "nothing"))
    repo = gh("")
    sec = repo.get("security_and_analysis") or {}
    want = ("secret_scanning", "secret_scanning_push_protection", "dependabot_security_updates")
    off = [k for k in want if sec.get(k, {}).get("status") != "enabled"]
    pvr = gh_or_none("/private-vulnerability-reporting") or {}
    off += [] if pvr.get("enabled") else ["private vulnerability reporting"]
    rules = {r["type"] for r in gh_or_none("/rules/branches/main") or []}
    off += sorted({"deletion", "non_fast_forward", "pull_request"} - rules)
    alerts = gh_or_none("/dependabot/alerts?state=open")
    print(f"repo {repo['visibility']}, protections: " + ("all on" if not off else "OFF: " + ", ".join(off)) + f", Dependabot alerts: {'can not read' if alerts is None else len(alerts)}")
    size = (ROOT / "docs/HANDOFF.md").stat().st_size
    if size > HANDOFF_MAX:
        print(f"docs/HANDOFF.md is {size:,} bytes: move old notes to docs/HANDOFF-archive.md")


def cmd_shots(a):
    from PIL import Image
    out = ROOT / "app/build/shots"
    for f in out.glob("*.jpg") if out.exists() else []:
        f.unlink()
    r = subprocess.run(["./gradlew", "-q", "testDebugUnitTest", "--tests", "*ScreenshotsTest", "-Pshots"], cwd=ROOT, capture_output=True, text=True)
    files = sorted(f for f in out.glob("*.jpg") if a.filter in f.stem) if out.exists() else []
    if r.returncode or not files:
        sys.exit("no shots:\n" + "\n".join(telling(r.stdout + r.stderr) or ["nothing matches the filter"]))
    w, h, cols = 300, 660, min(6, len(files))
    sheet = Image.new("RGB", (w * cols, h * -(-len(files) // cols)), "white")
    for i, f in enumerate(files):
        im = Image.open(f).convert("RGB")
        im.thumbnail((w - 8, h - 8))
        sheet.paste(im, (i % cols * w, i // cols * h))
    sheet.save(ROOT / "app/build/shots.png")
    print(f"app/build/shots.png: {', '.join(f.stem for f in files)}")


def main(argv=None):
    p = argparse.ArgumentParser(prog="sx.py", description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    s = p.add_subparsers(dest="cmd", required=True)
    s.add_parser("status").set_defaults(run_cmd=cmd_status)
    w = s.add_parser("wait"); w.add_argument("ref", nargs="?"); w.set_defaults(run_cmd=cmd_wait)
    y = s.add_parser("why"); y.add_argument("run", type=int); y.set_defaults(run_cmd=cmd_why)
    e = s.add_parser("e2e"); e.add_argument("scenarios", nargs="?", default="all"); e.set_defaults(run_cmd=cmd_e2e)
    g = s.add_parser("ship"); g.add_argument("title"); g.add_argument("--body", default=""); g.set_defaults(run_cmd=cmd_ship)
    c = s.add_parser("shots"); c.add_argument("filter", nargs="?", default=""); c.set_defaults(run_cmd=cmd_shots)
    for x in (w, g):
        x.add_argument("--minutes", type=float, default=9)
    a = p.parse_args(argv)
    a.run_cmd(a)


if __name__ == "__main__":
    main()
