"""CORE-25: rehearse espresso.py / forcestop.py against the local fake BrowserStack, so a script bug can't waste trial
minutes on the first real run. Every trial-guard phrase must stop with exit 3 and send no further request."""
import json
import os
import subprocess
import sys

import pytest

HERE = os.path.dirname(__file__)
sys.path.insert(0, HERE)
import fake_browserstack as fb  # noqa: E402

BS = os.path.join(HERE, "..", "browserstack")
PHRASES = ["Your free trial has expired", "0 minutes remaining", "Monthly quota reached", "Plan limit reached",
           "Parallel limit reached for your plan", "Usage exceeded"]


@pytest.fixture(scope="module")
def server():
    s, url = fb.start()
    yield url
    s.shutdown()


def run(script, tmp_path, url, *args, **env):
    for n in ("app.apk", "test.apk"):
        (tmp_path / n).write_bytes(b"PK fake apk")
    e = {k: v for k, v in os.environ.items() if not k.startswith(("GITHUB_", "BROWSERSTACK_"))}
    e.update(BROWSERSTACK_USERNAME="u", BROWSERSTACK_ACCESS_KEY="k", BS_API=url, HUB=url + "/wd/hub",
             POLL_SECS="0", WAIT_SCALE="0.02", APP=str(tmp_path / "app.apk"), SUITE=str(tmp_path / "test.apk"),
             DEVICES="vivo:newest", TESTS="RealPhoneRingTest#ringsWithTheScreenOff", ROWS=str(tmp_path / "rows.jsonl"),
             GITHUB_STEP_SUMMARY=str(tmp_path / "summary.md"))
    e.update(env)
    p = subprocess.run([sys.executable, os.path.join(BS, script), *args], capture_output=True, text=True, env=e,
                       cwd=tmp_path, timeout=120)
    rows = [json.loads(x) for x in (tmp_path / "rows.jsonl").read_text().splitlines()] \
        if (tmp_path / "rows.jsonl").exists() else []
    return p, rows


def test_pass_uploads_builds_polls_and_reports(tmp_path, server):
    fb.Fake.reset(FAKE_STATES="queued,running,passed")
    p, rows = run("espresso.py", tmp_path, server)
    assert p.returncode == 0, p.stdout + p.stderr
    paths = [x[1] for x in fb.Fake.log]
    assert paths[:4] == ["/app-automate/devices.json", "/app-automate/espresso/v2/app",
                         "/app-automate/espresso/v2/test-suite", "/app-automate/espresso/v2/build"]
    assert paths.count("/app-automate/espresso/v2/builds/fakebuild1") == 3
    assert fb.Fake.cfg["_devices"] == ["Vivo V40-15.0"]  # newest Android, compared as numbers (15 > 9)
    assert rows == [dict(rows[0], device="Vivo V40", android="15.0", result="pass", source="BrowserStack")]
    assert "sessions/fakesession1" in rows[0]["video"]
    assert "ringsWithTheScreenOff: passed" in (tmp_path / "summary.md").read_text()


@pytest.mark.parametrize("spec,want", [("samsung:newest", "Samsung Galaxy S25-16.0"),
                                       ("xiaomi:newest", "Xiaomi Redmi Note 13-14.0"),
                                       ("Vivo V30-14.0", "Vivo V30-14.0")])
def test_device_pick(tmp_path, server, spec, want):
    fb.Fake.reset()
    p, _ = run("espresso.py", tmp_path, server, DEVICES=spec)
    assert p.returncode == 0 and fb.Fake.cfg["_devices"] == [want]


def test_no_such_brand_starts_nothing(tmp_path, server):
    fb.Fake.reset()
    p, _ = run("espresso.py", tmp_path, server, DEVICES="oppo:newest")
    assert p.returncode != 0 and [x[1] for x in fb.Fake.log] == ["/app-automate/devices.json"]


def test_failed_test_is_parsed(tmp_path, server):
    fb.Fake.reset(FAKE_STATES="running,failed", FAKE_RESULT="failed")
    p, rows = run("espresso.py", tmp_path, server)
    assert p.returncode == 1 and rows[0]["result"] == "failed" and "ringsWithTheScreenOff: failed" in rows[0]["detail"]


def test_error_state(tmp_path, server):
    fb.Fake.reset(FAKE_STATES="error")
    p, rows = run("espresso.py", tmp_path, server)
    assert p.returncode == 1 and rows[0]["result"] == "error"


def test_poll_timeout_is_reported(tmp_path, server):
    fb.Fake.reset(FAKE_STATES="running")
    p, rows = run("espresso.py", tmp_path, server, MAX_POLLS="3")
    assert p.returncode == 1 and rows[0]["result"] == "timeout"
    assert "Timed out" in (tmp_path / "summary.md").read_text()


@pytest.mark.parametrize("where", ["devices.json", "espresso/v2/app", "espresso/v2/build", "builds/fakebuild1"])
@pytest.mark.parametrize("phrase", PHRASES)
def test_every_limit_phrase_stops_everything(tmp_path, server, where, phrase):
    fb.Fake.reset(FAKE_LIMIT=f"{where}={phrase}")
    p, rows = run("espresso.py", tmp_path, server)
    assert p.returncode == 3, p.stdout + p.stderr
    assert where in fb.Fake.log[-1][1]  # the refused call was the last one: nothing started after it
    assert (tmp_path / "browserstack-limit-hit").exists()
    assert "BROWSERSTACK LIMIT HIT" in (tmp_path / "summary.md").read_text()
    assert rows[-1]["result"] == "BROWSERSTACK LIMIT HIT"


def test_plan_prints_minutes_and_spends_none(tmp_path, server):
    fb.Fake.reset(FAKE_MINUTES="7.5")
    p, _ = run("espresso.py", tmp_path, server, "--plan")
    assert p.stdout.strip() == "MINUTES=7.5" and fb.Fake.log == [("GET", "/app-automate/plan.json")]


def test_appium_prep(tmp_path, server):
    fb.Fake.reset()
    p, _ = run("espresso.py", tmp_path, server, "--appium-prep")
    assert "DEVICE=Vivo V40-15.0" in p.stdout and "APP_URL=bs://fakeappium" in p.stdout


@pytest.mark.parametrize("ring_back,why", [("1", "ring back True"), ("0", "banner True")])
def test_forcestop_passes_on_ring_back_or_banner(tmp_path, server, ring_back, why):
    pytest.importorskip("appium")
    fb.Fake.reset(FAKE_RING_BACK=ring_back)
    p, rows = run("forcestop.py", tmp_path, server, DEVICE="Vivo V40-15.0", APP_URL="bs://fakeappium")
    assert p.returncode == 0, p.stdout + p.stderr
    assert rows[0]["result"] == "pass" and why in rows[0]["detail"]
    scripts = [x[1] for x in fb.Fake.log if x[0] == "SCRIPT"]
    assert "mobile: terminateApp" in scripts and "mobile: activateApp" in scripts  # really force-stopped and reopened


@pytest.mark.parametrize("phrase", PHRASES)
def test_forcestop_limit_phrase(tmp_path, server, phrase):
    pytest.importorskip("appium")
    fb.Fake.reset(FAKE_LIMIT=f"/wd/hub/session={phrase}")
    p, rows = run("forcestop.py", tmp_path, server, DEVICE="Vivo V40-15.0", APP_URL="bs://fakeappium")
    assert p.returncode == 3, p.stdout + p.stderr
    assert len(fb.Fake.log) == 1 and rows[0]["result"] == "BROWSERSTACK LIMIT HIT"


def seq(tmp_path, server, **env):
    for n in ("app.apk", "test.apk"):
        (tmp_path / n).write_bytes(b"PK fake apk")
    e = {k: v for k, v in os.environ.items() if not k.startswith(("GITHUB_", "BROWSERSTACK_"))}
    e.update(BROWSERSTACK_USERNAME="u", BROWSERSTACK_ACCESS_KEY="k", BS_API=server, HUB=server + "/wd/hub",
             POLL_SECS="0", WAIT_SCALE="0.02", APP=str(tmp_path / "app.apk"), SUITE=str(tmp_path / "test.apk"),
             TESTS="RealPhoneRingTest#ringsWithTheScreenOff", ROWS=str(tmp_path / "rows.jsonl"),
             GITHUB_STEP_SUMMARY=str(tmp_path / "summary.md"))
    e.update(env)
    p = subprocess.run(["bash", os.path.join(BS, "sequence.sh")], capture_output=True, text=True, env=e, timeout=300,
                       cwd=tmp_path)
    return p, [json.loads(x) for x in (tmp_path / "rows.jsonl").read_text().splitlines()]


def test_sequence_all_four_when_minutes_left(tmp_path, server):
    pytest.importorskip("appium")
    fb.Fake.reset(FAKE_MINUTES="60")
    p, rows = seq(tmp_path, server)
    assert p.returncode == 0, p.stdout + p.stderr
    assert [(r["check"], r["result"]) for r in rows] == [("screen-off ring (Espresso)", "pass"),
                                                         ("force-stop mid-ring (Appium)", "pass"),
                                                         ("screen-off ring (Espresso)", "pass"),
                                                         ("screen-off ring (Espresso)", "pass")]
    assert [r["device"] for r in rows] == ["Vivo V40", "Vivo V40", "Samsung Galaxy S25", "Xiaomi Redmi Note 13"]
    assert [x for x in fb.Fake.log if x[1].endswith("plan.json")] == [("GET", "/app-automate/plan.json")] * 2


@pytest.mark.parametrize("minutes,why", [("", "no minutes count"), ("4", "4.0 minutes left < 5")])
def test_sequence_extra_phones_only_with_minutes(tmp_path, server, minutes, why):
    pytest.importorskip("appium")
    fb.Fake.reset(FAKE_MINUTES=minutes)
    p, rows = seq(tmp_path, server)
    assert p.returncode == 0, p.stdout + p.stderr
    assert [r["result"] for r in rows] == ["pass", "pass", "not started", "not started"]
    assert why in rows[2]["detail"] and rows[3]["device"] == "xiaomi:newest"
    assert sum(1 for x in fb.Fake.log if x[1].endswith("/espresso/v2/build")) == 1  # only the Vivo build started


def test_sequence_limit_stops_all_browserstack_steps(tmp_path, server):
    fb.Fake.reset(FAKE_LIMIT="espresso/v2/build=Your trial minutes are used up")
    p, rows = seq(tmp_path, server)
    assert p.returncode == 1 and "no more BrowserStack steps" in p.stdout
    assert not any("/wd/hub" in x[1] or x[1].endswith("/upload") or x[1].endswith("plan.json") for x in fb.Fake.log)
    assert [r["result"] for r in rows] == ["BROWSERSTACK LIMIT HIT"]
