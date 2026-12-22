"""CORE-24/25: Test Lab result parser (fake JUnit XML) and the REALPHONE.md / HANDOFF writer."""
import json
import os
import pathlib
import shutil
import subprocess
import sys

HERE = os.path.dirname(__file__)
GH = os.path.join(HERE, "..")
sys.path.insert(0, GH)
sys.path.insert(0, HERE)


def test_the_real_handoff_has_the_heading_the_report_writes_under():
    """It was lost in December: the real-phone job would have failed at its last step."""
    import realphone_report
    assert realphone_report.NOTES in (pathlib.Path(__file__).resolve().parents[2] / "docs/HANDOFF.md").read_text()


def test_testlab_parser(tmp_path, monkeypatch):
    monkeypatch.setenv("ROWS", str(tmp_path / "rows.jsonl"))
    for dev in ("tokay-37-en_US-portrait", "SC-51A-34-en_US-portrait"):
        (tmp_path / "res" / dev).mkdir(parents=True)
        shutil.copy(os.path.join(HERE, "fixtures", "testlab-oriole-37.xml"), tmp_path / "res" / dev / "test_result_1.xml")
    import testlab_results
    rows = testlab_results.parse(str(tmp_path / "res"), "gs://test-lab-x/sunrex-9", {"tokay": "Pixel 9"})
    by = {(r["device"], r["check"]): r for r in rows}
    assert len(rows) == 6
    r = by[("Pixel 9", "RealPhoneRingTest#ringsWithTheScreenOff")]
    assert r["result"] == "pass" and r["android"] == "37" and r["source"] == "Test Lab"
    assert r["video"] == "https://storage.cloud.google.com/test-lab-x/sunrex-9/tokay-37-en_US-portrait/video.mp4"
    f = by[("SC-51A", "RealPhoneHardeningTest#hardeningEnable")]
    assert f["result"] == "fail" and f["android"] == "34" and "player muted" in f["detail"]
    assert by[("Pixel 9", "RealPhoneHardeningTest#memoryLimiter")]["result"] == "skipped"
    assert len((tmp_path / "rows.jsonl").read_text().splitlines()) == 6


def test_testlab_cli_exit_codes(tmp_path):
    p = subprocess.run([sys.executable, os.path.join(GH, "testlab_results.py"), str(tmp_path)], capture_output=True,
                       text=True, env=dict(os.environ, ROWS=str(tmp_path / "r.jsonl")))
    assert p.returncode == 1 and "no Test Lab result" in p.stdout  # nothing parsed is not a pass


def test_report_writes_table_and_handoff_note(tmp_path):
    (tmp_path / "docs").mkdir()
    (tmp_path / "docs" / "HANDOFF.md").write_text("# H\n\n## Notes to chat Claude (from code)\n\n_Open:_\n\n- old note\n")
    (tmp_path / "rows").mkdir()
    rows = [{"date": "d", "sha": "abc1234", "source": "BrowserStack", "device": "Vivo V40", "android": "15.0",
             "check": "screen-off ring (Espresso)", "result": "pass", "video": "https://v/1", "minutes_left": 93,
             "detail": "ringsWithTheScreenOff: passed"},
            {"date": "d", "sha": "abc1234", "source": "BrowserStack", "device": "Vivo V40", "android": "15.0",
             "check": "force-stop mid-ring (Appium)", "result": "fail", "video": "", "minutes_left": "",
             "detail": "rang True | ring back False"}]
    (tmp_path / "rows" / "bs.jsonl").write_text("\n".join(json.dumps(r) for r in rows) + "\n")
    doctor = {"browserstack": {"state": "ok", "title": "BrowserStack", "minutes_left": 97, "detail": ""},
              "firebase": {"state": "missing", "title": "Firebase Test Lab", "detail": ""}}
    (tmp_path / "d.json").write_text(json.dumps(doctor))
    env = dict(os.environ, GITHUB_RUN_ID="123", GITHUB_SHA="abc1234def", GITHUB_REPOSITORY="o/r")
    for _ in range(2):  # a second run goes on top, the first stays
        subprocess.run([sys.executable, os.path.join(GH, "realphone_report.py"), str(tmp_path / "rows"),
                        str(tmp_path / "d.json"), "--repo", str(tmp_path)], check=True, env=env, capture_output=True)
    md = (tmp_path / "docs" / "REALPHONE.md").read_text()
    assert md.startswith("# Real-phone results") and md.count("run [123](https://github.com/o/r/actions/runs/123)") == 2
    assert "| BrowserStack | Vivo V40 | 15.0 | screen-off ring (Espresso) | **pass** | [video](https://v/1) | 93 |" in md
    assert "rang True / ring back False" in md  # a | in the detail can't break the table
    assert "minutes left before the run: 97" in md
    h = (tmp_path / "docs" / "HANDOFF.md").read_text()
    assert h.index("[ci] **Real phones run 123**") < h.index("- old note")
    assert "1 pass, 1 not passed" in h and "Not run (secret missing/invalid): Firebase Test Lab." in h
    assert "force-stop mid-ring (Appium): **fail**" in h


def test_testlab_device_flags(tmp_path):
    from test_secrets_doctor import MODELS
    (tmp_path / "m.json").write_text(json.dumps(MODELS))
    p = subprocess.run([sys.executable, os.path.join(GH, "testlab_results.py"), "--device-flags", str(tmp_path / "m.json")],
                       capture_output=True, text=True, check=True)
    assert p.stdout.split() == ["--device=model=tokay,version=37", "--device=model=e3q,version=34",
                                "--device=model=PD2324,version=35"]


def test_testlab_oldest_flag(tmp_path):
    from test_secrets_doctor import MODELS
    (tmp_path / "m.json").write_text(json.dumps(MODELS))
    p = subprocess.run([sys.executable, os.path.join(GH, "testlab_results.py"), "--oldest-flag", str(tmp_path / "m.json")],
                       capture_output=True, text=True, check=True)
    assert p.stdout.strip() == "--device=model=oriole,version=33"  # first of the API-33 phones; the virtual one is left out
