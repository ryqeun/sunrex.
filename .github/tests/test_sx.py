"""sx.py decides what may be merged: these are its rules."""
import pathlib
import sys

import pytest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))
import sx  # noqa: E402


def run(i, name=sx.SAFETY, event="push", status="completed", conclusion="success"):
    return {"id": i, "name": name, "event": event, "status": status, "conclusion": conclusion}


@pytest.mark.parametrize("files, want", [
    (["docs/HANDOFF.md", "README.md"], "docs"),
    ([".github/sx.py", "docs/CONTEXT.md"], "ci"),
    ([".github/e2e/run.sh"], "app"),
    (["app/src/main/AndroidManifest.xml", "docs/X.md"], "app"),
    (["gradle.properties"], "app"),
    (["somewhere/new.txt"], "app"),  # unknown = the strictest gate
])
def test_kind(files, want):
    assert sx.kind(files) == want


def test_a_run_that_has_not_started_is_not_a_pass():
    state, lines = sx.verdict([run(1)], sx.required("docs"))
    assert state == "wait" and "not started" in lines[0]
    assert sx.verdict([])[0] == "wait"


def test_docs_need_safety_only_and_code_needs_the_build():
    both = [run(1), run(2, event="pull_request")]
    assert sx.verdict(both, sx.required("docs"))[0] == "green"
    assert sx.verdict(both, sx.required("ci"))[0] == "wait"
    assert sx.verdict(both + [run(3, sx.BUILD, "pull_request")], sx.required("app"))[0] == "green"


@pytest.mark.parametrize("conclusion", ["failure", "cancelled", "timed_out", "startup_failure", "action_required", None])
def test_anything_but_success_is_red(conclusion):
    assert sx.verdict([run(1), run(2, sx.BUILD, conclusion=conclusion)])[0] == "red"


def test_newer_run_replaces_the_older_one():
    assert sx.verdict([run(5), run(4, conclusion="cancelled")])[0] == "green"
    assert sx.verdict([run(4), run(5, conclusion="failure")])[0] == "red"


def test_red_wins_over_still_running():
    assert sx.verdict([run(1, status="in_progress", conclusion=None), run(2, sx.E2E, conclusion="failure")])[0] == "red"


def test_telling_lines_only():
    log = "\n".join([
        "2026-12-18T16:35:00.2535344Z [36;1mecho \"seed 1 FAILED\"",
        "2026-12-18T16:37:35.6561344Z RingLifecyclePropertyTest > rules FAILED",
        "2026-12-18T16:37:35.6562435Z     seed 4610442: ring 3 came due and neither rang nor was reported missed",
        "2026-12-18T16:37:35.6562435Z     seed 4610442: ring 3 came due and neither rang nor was reported missed",
        "2026-12-22T15:26:01.1Z Error during extraction: failed resolution for requirements.txt",
        "2026-12-18T16:37:36.1Z > Task :app:compile UP-TO-DATE",
    ])
    assert sx.telling(log) == ["RingLifecyclePropertyTest > rules FAILED", "seed 4610442: ring 3 came due and neither rang nor was reported missed",
                               "Error during extraction: failed resolution for requirements.txt"]


@pytest.mark.parametrize("text", ["", "x [skip ci]"])
def test_ship_refuses_main(monkeypatch, text):
    monkeypatch.setattr(sx, "sh", lambda *a, **k: "main")
    with pytest.raises(SystemExit, match="not from main"):
        sx.main(["ship", "t" + text])
