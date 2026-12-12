"""CORE-23/25: the secrets doctor against the fake BrowserStack server and a fake gcloud (no real account)."""
import json
import os
import subprocess
import sys

import pytest

HERE = os.path.dirname(__file__)
sys.path.insert(0, HERE)
import fake_browserstack as fb  # noqa: E402

DOCTOR = os.path.join(HERE, "..", "secrets_doctor.py")
SECRET_NAMES = ["BROWSERSTACK_USERNAME", "BROWSERSTACK_ACCESS_KEY", "FIREBASE_SA_JSON", "FIREBASE_PROJECT", "PLAY_SA_JSON"]


@pytest.fixture(scope="module")
def server():
    s, url = fb.start()
    yield url
    s.shutdown()


def run(tmp_path, groups=(), **env):
    e = {k: v for k, v in os.environ.items() if k not in SECRET_NAMES and not k.startswith("GITHUB_")}
    e.update(DOCTOR_JSON=str(tmp_path / "d.json"), GITHUB_OUTPUT=str(tmp_path / "out"), **env)
    p = subprocess.run([sys.executable, DOCTOR, *groups], capture_output=True, text=True, env=e)
    assert p.returncode == 0, p.stderr
    return json.load(open(tmp_path / "d.json")), (tmp_path / "out").read_text(), p.stdout


def test_all_missing(tmp_path):
    res, out, _ = run(tmp_path)
    assert {k: v["state"] for k, v in res.items()} == {"browserstack": "missing", "firebase": "missing", "play": "missing"}
    assert "browserstack=missing" in out and "bs_minutes=\n" in out


def test_browserstack_ok_prints_minutes_and_never_the_key(tmp_path, server):
    fb.Fake.reset(FAKE_MINUTES="42")
    res, out, stdout = run(tmp_path, ["browserstack"], BS_API=server, BROWSERSTACK_USERNAME="u1",
                           BROWSERSTACK_ACCESS_KEY="sekretkey123")
    assert res["browserstack"]["state"] == "ok" and res["browserstack"]["minutes_left"] == 42
    assert "bs_minutes=42" in out and "sekretkey123" not in stdout + json.dumps(res) + out
    assert fb.Fake.log == [("GET", "/app-automate/plan.json")]  # nothing that spends minutes


def test_browserstack_minutes_unknown(tmp_path, server):
    fb.Fake.reset(FAKE_MINUTES="")
    res, out, _ = run(tmp_path, ["browserstack"], BS_API=server, BROWSERSTACK_USERNAME="u", BROWSERSTACK_ACCESS_KEY="k")
    assert res["browserstack"]["minutes_left"] is None and "bs_minutes=\n" in out


def test_browserstack_bad_key_is_invalid(tmp_path, server):
    fb.Fake.reset(FAKE_LIMIT="plan.json=Invalid username or access key sekret")
    res, _, stdout = run(tmp_path, ["browserstack"], BS_API=server, BROWSERSTACK_USERNAME="u",
                         BROWSERSTACK_ACCESS_KEY="sekret")
    assert res["browserstack"]["state"] == "invalid" and "HTTP 403" in res["browserstack"]["detail"]
    assert "sekret" not in stdout  # scrubbed to ***
    assert "***" in res["browserstack"]["detail"]


def test_firebase_not_a_key(tmp_path):
    res, _, _ = run(tmp_path, ["firebase"], FIREBASE_SA_JSON="{oops", FIREBASE_PROJECT="p")
    assert res["firebase"]["state"] == "invalid"


SA = json.dumps({"type": "service_account", "client_email": "x@p.iam.gserviceaccount.com", "private_key": "k"})
MODELS = [
    {"id": "oriole", "name": "Pixel 6", "manufacturer": "Google", "form": "PHYSICAL", "supportedVersionIds": ["31", "33"]},
    {"id": "tokay", "name": "Pixel 9", "manufacturer": "Google", "form": "PHYSICAL", "supportedVersionIds": ["35", "37"]},
    {"id": "e3q", "name": "Galaxy S24 Ultra", "manufacturer": "Samsung", "form": "PHYSICAL", "supportedVersionIds": ["34"]},
    {"id": "PD2324", "name": "vivo X100", "manufacturer": "vivo", "form": "PHYSICAL", "supportedVersionIds": ["34", "35"]},
    {"id": "2201117TG", "name": "Redmi Note 11", "manufacturer": "Xiaomi", "form": "PHYSICAL", "supportedVersionIds": ["33"]},
    {"id": "MediumPhone.arm", "name": "Medium", "manufacturer": "Generic", "form": "VIRTUAL", "supportedVersionIds": ["36"]},
]


def fake_gcloud(tmp_path, auth_ok=True, list_ok=True):
    (tmp_path / "models.json").write_text(json.dumps(MODELS))
    g = tmp_path / "gcloud"
    g.write_text("#!/bin/sh\n"
                 f'case "$1" in auth) exit {0 if auth_ok else 1} ;; esac\n'
                 + (f'cat {tmp_path / "models.json"}\n' if list_ok else 'echo "PERMISSION_DENIED" >&2; exit 1\n'))
    g.chmod(0o755)
    return str(g)


def test_firebase_ok_lists_newest_pixel_and_samsung(tmp_path):
    res, out, _ = run(tmp_path, ["firebase"], FIREBASE_SA_JSON=SA, FIREBASE_PROJECT="p", GCLOUD=fake_gcloud(tmp_path))
    fbres = res["firebase"]
    assert fbres["state"] == "ok", fbres
    assert fbres["models"]["pixel"] == {"id": "tokay", "name": "Pixel 9", "api": 37}
    assert fbres["models"]["samsung"]["api"] == 34 and "firebase=ok" in out
    assert fbres["models"]["china"] == {"id": "PD2324", "name": "vivo X100", "api": 35} # newest of the listed OEM phones


def test_firebase_auth_refused(tmp_path):
    res, _, _ = run(tmp_path, ["firebase"], FIREBASE_SA_JSON=SA, FIREBASE_PROJECT="p",
                    GCLOUD=fake_gcloud(tmp_path, auth_ok=False))
    assert res["firebase"]["state"] == "invalid" and "auth" in res["firebase"]["detail"]


def test_firebase_test_lab_refused(tmp_path):
    res, _, _ = run(tmp_path, ["firebase"], FIREBASE_SA_JSON=SA, FIREBASE_PROJECT="p",
                    GCLOUD=fake_gcloud(tmp_path, list_ok=False))
    assert res["firebase"]["state"] == "invalid" and "Test Lab refused" in res["firebase"]["detail"]


def test_play_not_a_key(tmp_path):
    pytest.importorskip("google.oauth2")
    res, _, _ = run(tmp_path, ["play"], PLAY_SA_JSON='{"type": "service_account"}')
    assert res["play"]["state"] == "invalid"
