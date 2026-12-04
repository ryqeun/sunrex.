"""I2 / CORE-26: upload the signed bundle to Play's internal track (or only validate it), or promote it.

Usage: play_upload.py internal <aab> <notes-file> [--validate-only]  |  play_upload.py promote  |  play_upload.py next-code
  internal         new edit -> upload bundle -> internal track release -> commit (goes live for internal testers)
  --validate-only  same, then edits.validate and DELETE the edit: proves everything, publishes nothing
  next-code        prints the versionCode to build with: max(GITHUB_RUN_NUMBER, highest code Play has + 1), so it
                   never goes down; just the run number when there is no PLAY_SA_JSON or Play doesn't know the app yet
Needs env PLAY_SA_JSON (service-account key JSON, from a secret; never printed) and PACKAGE.
A Play "package not found" (the app was never uploaded by hand) is reported plainly and exits 0: nothing to do yet.
PLAY_API overrides the endpoint (tests).
"""
import json
import os
import sys

API = os.environ.get("PLAY_API", "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/")
UPLOAD = API.replace("/androidpublisher/v3/", "/upload/androidpublisher/v3/")
CLOSED = "alpha"  # Play's id for the default closed-testing track
FIRST = ("Play doesn't know {pkg} yet: the FIRST bundle must be uploaded by hand in Play Console (the API can't create "
         "an app). Download sunrex-play.aab from the 'play-bundle' release, upload it there, then run this again.")


def session():
    from google.auth.transport.requests import AuthorizedSession
    from google.oauth2 import service_account
    info = json.loads(os.environ["PLAY_SA_JSON"])
    creds = service_account.Credentials.from_service_account_info(
        info, scopes=["https://www.googleapis.com/auth/androidpublisher"])
    return AuthorizedSession(creds)


def unknown_app(r):
    return r.status_code == 404 or (r.status_code >= 400 and "package not found" in r.text.lower())


def ok(r):
    if r.status_code >= 300:
        sys.exit(f"Play API {r.request.method} {r.url.split('?')[0]} -> {r.status_code}: {r.text[:500]}")
    return r.json() if r.text else {}


def notes_text(path):
    text = open(path, encoding="utf-8").read().strip() if path and os.path.exists(path) else ""
    return text[:500] or "Fixes and improvements."


def next_code(s=None):
    run = int(os.environ.get("GITHUB_RUN_NUMBER", "1"))
    if not os.environ.get("PLAY_SA_JSON"):
        return run
    pkg = os.environ["PACKAGE"]
    s = s or session()
    r = s.post(f"{API}{pkg}/edits")
    if unknown_app(r):
        return run
    edit = ok(r)["id"]
    try:
        codes = [int(b["versionCode"]) for b in ok(s.get(f"{API}{pkg}/edits/{edit}/bundles")).get("bundles", [])]
    finally:
        s.delete(f"{API}{pkg}/edits/{edit}")
    return max([run] + [c + 1 for c in codes])


def main(argv, s=None):
    if argv[0] == "next-code":
        print(next_code(s))
        return 0
    pkg = os.environ["PACKAGE"]
    s = s or session()
    r = s.post(f"{API}{pkg}/edits")
    if unknown_app(r):
        print(FIRST.format(pkg=pkg))
        return 0
    edit = ok(r)["id"]
    base = f"{API}{pkg}/edits/{edit}"
    if argv[0] == "internal":
        validate_only = "--validate-only" in argv
        with open(argv[1], "rb") as f:
            code = ok(s.post(f"{UPLOAD}{pkg}/edits/{edit}/bundles?uploadType=media", data=f,
                             headers={"Content-Type": "application/octet-stream"}))["versionCode"]
        release = {"versionCodes": [str(code)], "status": "completed",
                   "releaseNotes": [{"language": "en-US", "text": notes_text(argv[2])}]}
        ok(s.put(f"{base}/tracks/internal", json={"track": "internal", "releases": [release]}))
        if validate_only:
            ok(s.post(f"{base}:validate"))
            s.delete(base)
            print(f"VALID: versionCode {code} would go to internal testing; edit deleted, nothing published")
            return 0
        print(f"uploaded versionCode {code} to internal testing")
    elif argv[0] == "promote":
        releases = ok(s.get(f"{base}/tracks/internal")).get("releases", [])
        done = [r for r in releases if r.get("status") == "completed"]
        if not done:
            sys.exit("No completed internal release to promote.")
        r = max(done, key=lambda x: max(int(v) for v in x["versionCodes"]))
        release = {"versionCodes": r["versionCodes"], "status": "completed", "releaseNotes": r.get("releaseNotes", [])}
        ok(s.put(f"{base}/tracks/{CLOSED}", json={"track": CLOSED, "releases": [release]}))
        print(f"promoted versionCode {', '.join(r['versionCodes'])} to closed testing")
    else:
        sys.exit("internal, promote or next-code")
    ok(s.post(f"{base}:commit"))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
