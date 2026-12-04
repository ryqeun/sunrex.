#!/usr/bin/env python3
"""CORE-16: run the Espresso real-phone tests on BrowserStack App Automate from CI (REST API, no connector).

Env: BROWSERSTACK_USERNAME, BROWSERSTACK_ACCESS_KEY, DEVICES ("vivo:newest, samsung:newest" or exact
"Vivo V30-14.0"), TESTS (comma list, Class or Class#method), APP, SUITE (APK paths). Writes a summary to
$GITHUB_STEP_SUMMARY. Trial guard: any response that mentions minutes/trial/quota/plan limit stops everything with
"BROWSERSTACK LIMIT HIT" (exit 3), before anything else is started.
"""
import base64, json, os, re, sys, time, urllib.request, uuid

API = "https://api-cloud.browserstack.com/app-automate"
LIMIT = re.compile(r"minute|trial|quota|plan limit|parallel limit|exceeded", re.I)
AUTH = "Basic " + base64.b64encode(f"{os.environ['BROWSERSTACK_USERNAME']}:{os.environ['BROWSERSTACK_ACCESS_KEY']}".encode()).decode()


def summary(line):
    print(line)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as f:
            f.write(line + "\n")


def guard(text):
    if LIMIT.search(text):
        summary(f"**BROWSERSTACK LIMIT HIT**: {text[:300]}")
        summary("Nothing more was started. Left untested: everything after this call.")
        open("browserstack-limit-hit", "w").write(text[:300])  # the workflow's later steps start nothing then
        sys.exit(3)


def call(method, path, body=None, files=None):
    url = path if path.startswith("http") else API + path
    headers = {"Authorization": AUTH}
    data = None
    if files:
        b = uuid.uuid4().hex
        parts = []
        for name, p in files.items():
            parts.append(f"--{b}\r\nContent-Disposition: form-data; name=\"{name}\"; filename=\"{os.path.basename(p)}\"\r\n"
                         "Content-Type: application/vnd.android.package-archive\r\n\r\n".encode() + open(p, "rb").read() + b"\r\n")
        data = b"".join(parts) + f"--{b}--\r\n".encode()
        headers["Content-Type"] = f"multipart/form-data; boundary={b}"
    elif body is not None:
        data = json.dumps(body).encode()
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=300) as r:
            text = r.read().decode()
    except urllib.error.HTTPError as e:
        text = e.read().decode()
        guard(text)
        sys.exit(f"{method} {path}: HTTP {e.code}: {text[:500]}")
    out = json.loads(text) if text.strip() else {}
    if isinstance(out, dict) and (out.get("error") or out.get("message")):  # error bodies only, not device lists
        guard(text)
    return out


def pick(spec, devices):
    """'vivo:newest' -> newest Android of that brand; anything else is passed through as BrowserStack spells it."""
    if ":" not in spec:
        return spec
    brand, _ = spec.split(":", 1)
    c = [d for d in devices if d.get("os") == "android" and d["device"].lower().startswith(brand.lower())]
    if not c:
        summary(f"no {brand} phone on offer: skipped")
        return None
    d = max(c, key=lambda d: [int(x) for x in re.findall(r"\d+", d["os_version"])] or [0])
    return f"{d['device']}-{d['os_version']}"


def main():
    devices = call("GET", "/devices.json")
    wanted = [p for p in (pick(s.strip(), devices) for s in os.environ["DEVICES"].split(",") if s.strip()) if p]
    if not wanted:
        sys.exit("no device to run on")
    summary(f"### BrowserStack Espresso\nDevices: {', '.join(wanted)}\n")
    app = call("POST", "/espresso/v2/app", files={"file": os.environ["APP"]})["app_url"]
    suite = call("POST", "/espresso/v2/test-suite", files={"file": os.environ["SUITE"]})["test_suite_url"]
    tests = [t.strip() for t in os.environ["TESTS"].split(",") if t.strip()]
    build = call("POST", "/espresso/v2/build", {
        "app": app, "testSuite": suite, "devices": wanted, "project": "Sunrex", "video": True, "deviceLogs": True,
        "class": [t if t.startswith("com.") else "com.runes.sunrex." + t for t in tests],
    })
    bid = build.get("build_id") or sys.exit(f"no build id: {build}")
    summary(f"Build `{bid}`: https://app-automate.browserstack.com/dashboard/v2/builds/{bid}\n")
    for _ in range(90):  # ~45 min
        b = call("GET", f"/espresso/v2/builds/{bid}")
        if b.get("status") not in ("running", "queued", None):
            break
        time.sleep(30)
    ok = b.get("status") == "passed"
    summary(f"Build status: **{b.get('status')}** (duration {b.get('duration')} s)\n")
    for dev in b.get("devices", []):
        for s in dev.get("sessions", []):
            sid = s.get("id")
            d = call("GET", f"/espresso/v2/builds/{bid}/sessions/{sid}")
            cases = d.get("testcases", {}).get("data", [])
            summary(f"- {dev.get('device')} {dev.get('os_version')}: **{s.get('status')}**, video: "
                    f"https://app-automate.browserstack.com/dashboard/v2/builds/{bid}/sessions/{sid}")
            for grp in cases:
                for t in grp.get("testcases", []):
                    summary(f"  - {grp.get('class')}#{t.get('name')}: {t.get('status')}")
    sys.exit(0 if ok else 1)


def appium_prep():
    """For forcestop.py: prints DEVICE=<first resolved device> and APP_URL=<bs:// of APP in the Appium store>."""
    devices = call("GET", "/devices.json")
    first = next(p for p in (pick(s.strip(), devices) for s in os.environ["DEVICES"].split(",") if s.strip()) if p)
    url = call("POST", "/upload", files={"file": os.environ["APP"]})["app_url"]
    print(f"DEVICE={first}\nAPP_URL={url}")


if __name__ == "__main__":
    appium_prep() if sys.argv[1:] == ["--appium-prep"] else main()
