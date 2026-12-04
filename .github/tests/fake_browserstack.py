#!/usr/bin/env python3
"""CORE-25: a local fake of the BrowserStack endpoints our scripts call, so they can be rehearsed with no account.

REST (App Automate): /app-automate/plan.json, /devices.json, /espresso/v2/app, /espresso/v2/test-suite,
/espresso/v2/build, /espresso/v2/builds/<id>[/sessions/<sid>], /upload.
WebDriver (Appium hub, /wd/hub/...): just enough W3C for forcestop.py: session, source, find/click element,
lock, terminate/activate/query app, execute, delete. The phone is a tiny state machine: lock -> ringing mission,
terminate -> gone, activate -> ring back (or the force-closed banner when FAKE_RING_BACK=0).

Behaviour is set per server (env, or `Fake.cfg` in tests):
  FAKE_STATES   comma list of build states returned by successive polls (default "running,passed")
  FAKE_RESULT   test case status in the session report (default "passed")
  FAKE_LIMIT    "<path substring>=<error text>": that call answers HTTP 403 with that text (trial-guard tests)
  FAKE_MINUTES  minutes_left in plan.json (default 100; "" = field absent)
  FAKE_RING_BACK 1 (default) or 0
Every request is logged in `Fake.log` (method, path) so tests can assert "no further request".
Run standalone: fake_browserstack.py PORT  (prints "ready" when listening).
"""
import json
import os
import sys
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

DEVICES = os.path.join(os.path.dirname(__file__), "fixtures", "bs-devices.json")


class Fake:
    log = []
    cfg = {}
    polls = 0
    phone = "idle"

    @classmethod
    def reset(cls, **cfg):
        cls.log, cls.cfg, cls.polls, cls.phone = [], cfg, 0, "idle"

    @classmethod
    def get(cls, key, default):
        return cls.cfg.get(key, os.environ.get(key, default))


SOURCE = {
    "idle": '<hierarchy><node text="Test alarm in 1 minute"/></hierarchy>',
    "locked": "<hierarchy><node text=\"Sunrex\"/></hierarchy>",
    "ringing": '<hierarchy><node text="Solve this to shut me up"/></hierarchy>',
    "stopped": "<hierarchy><node text=\"Launcher\"/></hierarchy>",
    "banner": '<hierarchy><node text="Your phone force-closed Sunrex"/></hierarchy>',
}


class H(BaseHTTPRequestHandler):
    def log_message(self, *a):  # quiet
        pass

    def send(self, code, obj):
        b = json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(b)))
        self.end_headers()
        self.wfile.write(b)

    def body(self):
        n = int(self.headers.get("Content-Length") or 0)
        return self.rfile.read(n) if n else b""

    def handle_any(self, method):
        p = self.path.split("?")[0]
        raw = self.body()
        Fake.log.append((method, p))
        limit = Fake.get("FAKE_LIMIT", "")
        if limit and "=" in limit:
            where, text = limit.split("=", 1)
            if where in p:
                return self.send(403, {"message": text} if "/wd/hub" not in p else
                                 {"value": {"error": "session not created", "message": text}})
        if not self.headers.get("Authorization", "").startswith("Basic ") and "/wd/hub" not in p:
            return self.send(401, {"message": "Authentication required"})
        if "/wd/hub" in p:
            return self.webdriver(method, p, raw)
        if p.endswith("/plan.json"):
            m = Fake.get("FAKE_MINUTES", "100")
            plan = {"automate_plan": "App Automate Trial", "parallel_sessions_max_allowed": 1,
                    "parallel_sessions_running": 0, "queued_sessions": 0}
            if m != "":
                plan["remaining_minutes"] = float(m)
            return self.send(200, plan)
        if p.endswith("/devices.json"):
            return self.send(200, json.load(open(DEVICES)))
        if p.endswith("/espresso/v2/app"):
            return self.send(200, {"app_url": "bs://fakeapp"})
        if p.endswith("/espresso/v2/test-suite"):
            return self.send(200, {"test_suite_url": "bs://fakesuite"})
        if p.endswith("/upload"):
            return self.send(200, {"app_url": "bs://fakeappium"})
        if p.endswith("/espresso/v2/build"):
            req = json.loads(raw or b"{}")
            Fake.cfg.setdefault("_devices", req.get("devices", []))
            return self.send(200, {"message": "Success", "build_id": "fakebuild1"})
        if "/espresso/v2/builds/" in p and "/sessions/" in p:
            res = Fake.get("FAKE_RESULT", "passed")
            return self.send(200, {"testcases": {"data": [{"class": "com.runes.sunrex.RealPhoneRingTest", "testcases": [
                {"name": "ringsWithTheScreenOff", "status": res}]}]}})
        if "/espresso/v2/builds/" in p:
            states = Fake.get("FAKE_STATES", "running,passed").split(",")
            st = states[min(Fake.polls, len(states) - 1)]
            Fake.polls += 1
            devs = [{"device": d.rsplit("-", 1)[0], "os_version": d.rsplit("-", 1)[1],
                     "sessions": [{"id": "fakesession1", "status": st}]} for d in Fake.cfg.get("_devices", [])]
            return self.send(200, {"build_id": "fakebuild1", "status": st, "duration": 171, "devices": devs})
        return self.send(404, {"message": f"fake: no route {p}"})

    def webdriver(self, method, p, raw):
        tail = p.split("/wd/hub", 1)[1]
        if method == "POST" and tail == "/session":
            return self.send(200, {"value": {"sessionId": "fakewd1", "capabilities": {"platformName": "android"}}})
        if method == "DELETE":
            return self.send(200, {"value": None})
        if tail.endswith("/source"):
            return self.send(200, {"value": SOURCE[Fake.phone]})
        if tail.endswith("/element"):
            return self.send(200, {"value": {"element-6066-11e4-a52e-4f735466cecf": "el1"}})
        if tail.endswith("/click"):
            Fake.phone = "idle"
            return self.send(200, {"value": None})
        if tail.endswith("/appium/device/lock"):
            Fake.phone = "ringing"  # the fake alarm rings at once
            return self.send(200, {"value": None})
        if tail.endswith("/appium/device/terminate_app"):
            Fake.phone = "stopped"
            return self.send(200, {"value": True})
        if tail.endswith("/appium/device/app_state"):
            return self.send(200, {"value": 1 if Fake.phone == "stopped" else 4})
        if tail.endswith("/appium/device/activate_app"):
            Fake.phone = "ringing" if Fake.get("FAKE_RING_BACK", "1") == "1" else "banner"
            return self.send(200, {"value": None})
        if "/execute/" in tail:  # Appium client 5+: lock/terminate/activate/query go through "mobile: ..." scripts
            script = json.loads(raw or b"{}").get("script", "")
            Fake.log.append(("SCRIPT", script.split("{")[0].strip()))
            if script == "mobile: lock":
                Fake.phone = "ringing"
            elif script == "mobile: terminateApp":
                Fake.phone = "stopped"
                return self.send(200, {"value": True})
            elif script == "mobile: queryAppState":
                return self.send(200, {"value": 1 if Fake.phone == "stopped" else 4})
            elif script == "mobile: activateApp":
                Fake.phone = "ringing" if Fake.get("FAKE_RING_BACK", "1") == "1" else "banner"
            return self.send(200, {"value": None})
        return self.send(200, {"value": None})

    def do_GET(self):
        self.handle_any("GET")

    def do_POST(self):
        self.handle_any("POST")

    def do_DELETE(self):
        self.handle_any("DELETE")


def start(port=0):
    s = ThreadingHTTPServer(("127.0.0.1", port), H)
    threading.Thread(target=s.serve_forever, daemon=True).start()
    return s, f"http://127.0.0.1:{s.server_address[1]}"


if __name__ == "__main__":
    srv, url = start(int(sys.argv[1]) if len(sys.argv) > 1 else 8765)
    print("ready", url, flush=True)
    threading.Event().wait()
