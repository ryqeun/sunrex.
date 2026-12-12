#!/usr/bin/env python3
"""CORE-23: secrets doctor. For each secret group: missing / present-but-invalid / OK, spending zero test minutes.

  BrowserStack  BROWSERSTACK_USERNAME + BROWSERSTACK_ACCESS_KEY: GET /app-automate/plan.json (minutes/parallels left)
  Firebase      FIREBASE_SA_JSON + FIREBASE_PROJECT: gcloud auth + `firebase test android models list` (physical
                Pixel/Samsung models and the newest API each has)
  Play (I2)     PLAY_SA_JSON: edits.insert then edits.delete for spry.sunrex (publishes nothing)

Writes a table to $GITHUB_STEP_SUMMARY, `secrets-doctor.json` (no secret in it) and, for later jobs,
$GITHUB_OUTPUT: browserstack=ok|missing|invalid, firebase=..., play=..., bs_minutes=<n or empty>.
Never prints a secret. Exit 0 always (a missing secret is not an error); --strict exits 1 on any "invalid".
Test hooks (CORE-25): BS_API, PLAY_API, GCLOUD override the endpoints / the gcloud binary.
"""
import base64
import json
import os
import subprocess
import sys
import tempfile
import urllib.error
import urllib.request

BS_API = os.environ.get("BS_API", "https://api-cloud.browserstack.com")
PLAY_API = os.environ.get("PLAY_API", "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/")
GCLOUD = os.environ.get("GCLOUD", "gcloud")
PACKAGE = os.environ.get("PACKAGE", "spry.sunrex")


def env(name):
    return (os.environ.get(name) or "").strip()


def _scrub(text, *secrets):
    for s in secrets:
        if s:
            text = text.replace(s, "***")
    return text


def minutes_left(plan):
    """Best guess at App Automate minutes left from plan.json (trial plans name it differently). None if absent."""
    for k in ("remaining_minutes", "minutes_left", "automate_minutes_remaining", "app_automate_minutes_remaining"):
        if isinstance(plan.get(k), (int, float)):
            return plan[k]
    total, used = plan.get("total_minutes"), plan.get("used_minutes")
    if isinstance(total, (int, float)) and isinstance(used, (int, float)):
        return total - used
    return None


def check_browserstack():
    user, key = env("BROWSERSTACK_USERNAME"), env("BROWSERSTACK_ACCESS_KEY")
    if not user or not key:
        return {"state": "missing", "detail": "BROWSERSTACK_USERNAME / BROWSERSTACK_ACCESS_KEY not set"}
    auth = "Basic " + base64.b64encode(f"{user}:{key}".encode()).decode()
    req = urllib.request.Request(BS_API + "/app-automate/plan.json", headers={"Authorization": auth})
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            plan = json.loads(r.read().decode() or "{}")
    except urllib.error.HTTPError as e:
        body = _scrub(e.read().decode(errors="replace")[:200], user, key)
        return {"state": "invalid", "detail": f"plan.json HTTP {e.code}: {body}"}
    except (urllib.error.URLError, ValueError, OSError) as e:
        return {"state": "invalid", "detail": f"plan.json failed: {_scrub(str(e), user, key)[:200]}"}
    keep = {k: v for k, v in plan.items() if isinstance(v, (int, float, str)) and k != "username"}
    left = minutes_left(plan)
    par = plan.get("parallel_sessions_max_allowed")
    detail = f"plan {plan.get('automate_plan', '?')}, parallels {par}, minutes left {left if left is not None else 'n/a'}"
    return {"state": "ok", "detail": detail, "minutes_left": left, "plan": keep}


CHINA_OEMS = ("xiaomi", "redmi", "poco", "oppo", "vivo", "realme", "oneplus")


def newest_models(models):
    """From `models list --format=json`: newest physical Pixel, Samsung and one phone of the Chinese OEMs that stop
    background apps hardest (L8: Xiaomi/Redmi/POCO, OPPO, vivo, realme, OnePlus; whichever Test Lab lists), each with
    its newest API level. Three device runs: inside the Spark plan's 5 physical runs a day."""
    out = {}
    for m in models:
        if m.get("form", "PHYSICAL") != "PHYSICAL":
            continue
        vs = [int(v) for v in m.get("supportedVersionIds", []) if str(v).isdigit()]
        if not vs:
            continue
        b = (m.get("manufacturer") or m.get("brand") or "").lower()
        key = "pixel" if b == "google" else "samsung" if b == "samsung" else "china" if b in CHINA_OEMS else None
        if key and (key not in out or max(vs) > out[key]["api"]):
            out[key] = {"id": m["id"], "name": m.get("name", m["id"]), "api": max(vs)}
    return out


def check_firebase():
    sa, project = env("FIREBASE_SA_JSON"), env("FIREBASE_PROJECT")
    if not sa or not project:
        return {"state": "missing", "detail": "FIREBASE_SA_JSON / FIREBASE_PROJECT not set"}
    try:
        info = json.loads(sa)
        assert info.get("type") == "service_account" and info.get("client_email")
    except (ValueError, AssertionError, AttributeError):
        return {"state": "invalid", "detail": "FIREBASE_SA_JSON is not a service-account key JSON"}
    with tempfile.TemporaryDirectory() as d:
        kf = os.path.join(d, "sa.json")
        fd = os.open(kf, os.O_WRONLY | os.O_CREAT, 0o600)
        with os.fdopen(fd, "w") as f:
            f.write(sa)
        cfg = dict(os.environ, CLOUDSDK_CONFIG=os.path.join(d, "gcloud"), CLOUDSDK_CORE_PROJECT=project)
        a = subprocess.run([GCLOUD, "auth", "activate-service-account", f"--key-file={kf}", "--quiet"],
                           capture_output=True, text=True, env=cfg)
        os.remove(kf)
        if a.returncode:
            return {"state": "invalid", "detail": "gcloud auth refused the key: " + _scrub(a.stderr, sa)[-200:]}
        m = subprocess.run([GCLOUD, "firebase", "test", "android", "models", "list", "--filter=form=PHYSICAL",
                            "--format=json", "--quiet"], capture_output=True, text=True, env=cfg)
    if m.returncode:
        return {"state": "invalid", "detail": "key OK but Test Lab refused (API on? project id? role "
                "'Firebase Test Lab Admin'?): " + _scrub(m.stderr, sa, project)[-200:]}
    picks = newest_models(json.loads(m.stdout or "[]"))
    detail = ", ".join(f"{p['name']} ({p['id']}) API {p['api']}" for p in picks.values()) or "no Pixel/Samsung listed"
    return {"state": "ok", "detail": detail, "models": picks}


def check_play():
    sa = env("PLAY_SA_JSON")
    if not sa:
        return {"state": "missing", "detail": "PLAY_SA_JSON not set"}
    try:
        from google.auth.transport.requests import AuthorizedSession
        from google.oauth2 import service_account
        creds = service_account.Credentials.from_service_account_info(
            json.loads(sa), scopes=["https://www.googleapis.com/auth/androidpublisher"])
    except (ValueError, KeyError, TypeError) as e:
        return {"state": "invalid", "detail": f"PLAY_SA_JSON is not a service-account key JSON ({type(e).__name__})"}
    s = AuthorizedSession(creds)
    try:
        r = s.post(f"{PLAY_API}{PACKAGE}/edits", timeout=60)
    except Exception as e:  # noqa: BLE001 - token refresh errors come in many types
        return {"state": "invalid", "detail": "Google refused the key: " + _scrub(str(e), sa)[:200]}
    if r.status_code == 404 or (r.status_code >= 400 and "not found" in r.text.lower()):
        return {"state": "invalid", "detail": f"key works, but Play doesn't know {PACKAGE}: the FIRST bundle must be "
                "uploaded by hand in Play Console (the API can't create an app). Then run this again."}
    if r.status_code == 403:
        return {"state": "invalid", "detail": "key works, but this service account has no access to the app: invite its "
                "email in Play Console > Users and permissions (Release to testing tracks)."}
    if r.status_code >= 300:
        return {"state": "invalid", "detail": f"edits.insert HTTP {r.status_code}: {r.text[:200]}"}
    edit = r.json()["id"]
    d = s.delete(f"{PLAY_API}{PACKAGE}/edits/{edit}", timeout=60)
    note = "" if d.status_code < 300 else f" (edit delete HTTP {d.status_code}; it expires by itself)"
    return {"state": "ok", "detail": f"edit opened and deleted for {PACKAGE}, nothing published{note}"}


GROUPS = [("BrowserStack", "browserstack", check_browserstack), ("Firebase Test Lab", "firebase", check_firebase),
          ("Google Play (I2)", "play", check_play)]
ICON = {"ok": "OK", "missing": "missing", "invalid": "present but INVALID"}


def main(argv):
    only = set(a for a in argv if not a.startswith("--"))
    res = {}
    for title, key, fn in GROUPS:
        if only and key not in only:
            continue
        try:
            res[key] = fn()
        except Exception as e:  # noqa: BLE001 - the doctor must always finish its table
            res[key] = {"state": "invalid", "detail": f"check crashed: {type(e).__name__}"}
        res[key]["title"] = title
    lines = ["### Secrets doctor (no test minutes spent)", "", "| Group | State | Detail |", "|---|---|---|"]
    lines += [f"| {r['title']} | {ICON[r['state']]} | {r['detail']} |" for r in res.values()]
    text = "\n".join(lines) + "\n"
    print(text)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as f:
            f.write(text)
    with open(os.environ.get("DOCTOR_JSON", "secrets-doctor.json"), "w") as f:
        json.dump(res, f, indent=1)
    if os.environ.get("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a") as f:
            for k, r in res.items():
                f.write(f"{k}={r['state']}\n")
            left = res.get("browserstack", {}).get("minutes_left")
            f.write(f"bs_minutes={'' if left is None else left}\n")
    if "--strict" in argv and any(r["state"] == "invalid" for r in res.values()):
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
