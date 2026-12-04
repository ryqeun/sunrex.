"""CORE-38: .github/budget.sh fails a release APK over baseline + 5 % and passes one at the limit."""
import pathlib
import re
import subprocess

ROOT = pathlib.Path(__file__).resolve().parents[2]


def baseline():
    return int(re.search(r"^release-apk-bytes: (\d+)$", (ROOT / "docs/BUDGETS.md").read_text(), re.M).group(1))


def run(tmp_path, size):
    apk = tmp_path / "a.apk"
    apk.write_bytes(b"\0" * size)
    return subprocess.run(["bash", str(ROOT / ".github/budget.sh"), "apk", str(apk)], capture_output=True, text=True)


def test_at_limit_passes(tmp_path):
    assert run(tmp_path, baseline() * 105 // 100).returncode == 0


def test_one_byte_over_fails(tmp_path):
    r = run(tmp_path, baseline() * 105 // 100 + 1)
    assert r.returncode == 1 and "over its budget" in r.stdout


def test_usage_error():
    assert subprocess.run(["bash", str(ROOT / ".github/budget.sh")], capture_output=True).returncode == 2
