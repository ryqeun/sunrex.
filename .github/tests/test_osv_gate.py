"""CORE-37: the OSV gate blocks HIGH/CRITICAL with a fix, notes the rest, and never passes on an empty parse."""
import json
import os
import subprocess
import sys

HERE = os.path.dirname(__file__)
sys.path.insert(0, os.path.join(HERE, ".."))
import osv_gate  # noqa: E402

GRADLE = """
releaseRuntimeClasspath - Runtime classpath of '/release'.
+--- androidx.core:core-ktx:1.13.1
|    +--- androidx.annotation:annotation:1.8.0 -> 1.9.1
|    \\--- org.jetbrains.kotlin:kotlin-stdlib:2.0.0 -> 2.1.0 (*)
+--- androidx.compose:compose-bom:2025.01.00
|    \\--- androidx.compose.ui:ui:1.7.6 (c)
+--- androidx.room:room-runtime -> 2.6.1
+--- project :shared
\\--- com.example:strict:{strictly 1.0} -> 1.0
"""


def vuln(vid, name, severity=None, fixed=None):
    v = {"id": vid, "affected": [{"package": {"name": name}, "ranges": [{"events": [{"introduced": "0"}] +
                                                                           ([{"fixed": fixed}] if fixed else [])}]}]}
    if severity:
        v["database_specific"] = {"severity": severity}
    return v


def report(*vulns, name="a:b", groups=()):
    return {"results": [{"packages": [{"package": {"name": name, "version": "1.0"}, "vulnerabilities": list(vulns),
                                       "groups": list(groups)}]}]}


def test_lockfile_takes_the_resolved_version_and_skips_projects():
    deps = osv_gate.lockfile(GRADLE)
    assert "androidx.annotation:annotation:1.9.1" in deps
    assert "org.jetbrains.kotlin:kotlin-stdlib:2.1.0" in deps
    assert "androidx.room:room-runtime:2.6.1" in deps
    assert "com.example:strict:1.0" in deps
    assert not any(d.startswith("project") for d in deps)
    assert not any("1.8.0" in d for d in deps)


def test_high_with_fix_blocks():
    code, lines = osv_gate.gate(report(vuln("GHSA-1", "a:b", "HIGH", "1.1")))
    assert code == 1 and lines[0].startswith("::error::HIGH GHSA-1")


def test_critical_from_cvss_score_blocks():
    code, _ = osv_gate.gate(report(vuln("CVE-1", "a:b", fixed="2.0"), groups=[{"ids": ["CVE-1"], "max_severity": "9.8"}]))
    assert code == 1


def test_high_without_fix_and_moderate_with_fix_are_notes():
    code, lines = osv_gate.gate(report(vuln("GHSA-2", "a:b", "HIGH"), vuln("GHSA-3", "a:b", "MODERATE", "1.1")))
    assert code == 0
    assert all(l.startswith("::notice::") for l in lines[:2])
    assert lines[-1] == "OSV gate: 0 blocking, 2 noted"


def test_fix_for_another_package_does_not_count():
    code, _ = osv_gate.gate(report(vuln("GHSA-4", "other:pkg", "CRITICAL", "1.1")))
    assert code == 0


def test_empty_gradle_output_fails(tmp_path):
    src = tmp_path / "deps.txt"
    src.write_text("BUILD SUCCESSFUL\n")
    r = subprocess.run([sys.executable, os.path.join(HERE, "..", "osv_gate.py"), "lockfile", str(src),
                        str(tmp_path / "gradle.lockfile")], capture_output=True, text=True)
    assert r.returncode == 1


def test_cli_gate(tmp_path):
    p = tmp_path / "osv.json"
    p.write_text(json.dumps(report(vuln("GHSA-5", "a:b", "CRITICAL", "1.2"))))
    r = subprocess.run([sys.executable, os.path.join(HERE, "..", "osv_gate.py"), "gate", str(p)], capture_output=True,
                       text=True)
    assert r.returncode == 1 and "GHSA-5" in r.stdout
