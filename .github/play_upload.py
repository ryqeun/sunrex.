"""I2: upload the signed bundle to Play's internal track, or promote the internal release to closed testing.

Usage: play_upload.py internal <aab> <notes-file>   |   play_upload.py promote
Needs env PLAY_SA_JSON (service-account key JSON, from a secret; never printed) and PACKAGE.
Only google-auth + requests; the key stays in memory.
"""
import json
import os
import sys

from google.auth.transport.requests import AuthorizedSession
from google.oauth2 import service_account

API = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/"
UPLOAD = "https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications/"
CLOSED = "alpha"  # Play's id for the default closed-testing track


def session():
    info = json.loads(os.environ["PLAY_SA_JSON"])
    creds = service_account.Credentials.from_service_account_info(
        info, scopes=["https://www.googleapis.com/auth/androidpublisher"])
    return AuthorizedSession(creds)


def ok(r):
    if r.status_code >= 300:
        sys.exit(f"Play API {r.request.method} {r.url.split('?')[0]} -> {r.status_code}: {r.text[:500]}")
    return r.json() if r.text else {}


def main():
    pkg = os.environ["PACKAGE"]
    s = session()
    edit = ok(s.post(f"{API}{pkg}/edits"))["id"]
    base = f"{API}{pkg}/edits/{edit}"
    if sys.argv[1] == "internal":
        aab, notes = sys.argv[2], open(sys.argv[3], encoding="utf-8").read().strip()[:500]
        with open(aab, "rb") as f:
            code = ok(s.post(f"{UPLOAD}{pkg}/edits/{edit}/bundles?uploadType=media", data=f,
                             headers={"Content-Type": "application/octet-stream"}))["versionCode"]
        release = {"versionCodes": [str(code)], "status": "completed",
                   "releaseNotes": [{"language": "en-US", "text": notes or "Fixes and improvements."}]}
        ok(s.put(f"{base}/tracks/internal", json={"track": "internal", "releases": [release]}))
        print(f"uploaded versionCode {code} to internal testing")
    elif sys.argv[1] == "promote":
        releases = ok(s.get(f"{base}/tracks/internal")).get("releases", [])
        done = [r for r in releases if r.get("status") == "completed"]
        if not done:
            sys.exit("No completed internal release to promote.")
        r = max(done, key=lambda x: max(int(v) for v in x["versionCodes"]))
        release = {"versionCodes": r["versionCodes"], "status": "completed", "releaseNotes": r.get("releaseNotes", [])}
        ok(s.put(f"{base}/tracks/{CLOSED}", json={"track": CLOSED, "releases": [release]}))
        print(f"promoted versionCode {', '.join(r['versionCodes'])} to closed testing")
    else:
        sys.exit("internal or promote")
    ok(s.post(f"{base}:commit"))


if __name__ == "__main__":
    main()
