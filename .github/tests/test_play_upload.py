"""CORE-26: play_upload.py against a fake Play session (no key, no network)."""
import os
import sys

import pytest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
import play_upload as pu  # noqa: E402


class R:
    def __init__(self, code=200, body=None, text=None, method="POST", url="u"):
        import json
        self.status_code, self._b = code, body or {}
        self.text = text if text is not None else json.dumps(self._b)
        self.request, self.url = type("Q", (), {"method": method})(), url

    def json(self):
        return self._b


class FakePlay:
    def __init__(self, known=True, codes=(8,)):
        self.calls, self.known, self.codes = [], known, list(codes)

    def _r(self, m, url, **kw):
        tail = url.split("applications/")[1]
        self.calls.append((m, tail))
        if not self.known:
            return R(404, {"error": {"message": "Package not found: spry.sunrex."}})
        if m == "POST" and tail == "spry.sunrex/edits":
            return R(200, {"id": "e1"})
        if tail.endswith("/bundles") and m == "GET":
            return R(200, {"bundles": [{"versionCode": c} for c in self.codes]})
        if "bundles?uploadType" in tail:
            return R(200, {"versionCode": 12})
        return R(200, {})

    def post(self, url, **kw):
        return self._r("POST", url, **kw)

    def put(self, url, **kw):
        self.last_put = kw.get("json")
        return self._r("PUT", url, **kw)

    def get(self, url, **kw):
        return self._r("GET", url, **kw)

    def delete(self, url, **kw):
        return self._r("DELETE", url, **kw)


@pytest.fixture(autouse=True)
def env(monkeypatch, tmp_path):
    monkeypatch.setenv("PACKAGE", "spry.sunrex")
    monkeypatch.setenv("PLAY_SA_JSON", "{}")
    monkeypatch.setenv("GITHUB_RUN_NUMBER", "9")
    (tmp_path / "a.aab").write_bytes(b"aab")
    (tmp_path / "notes.txt").write_text("Rings louder.\n")
    monkeypatch.chdir(tmp_path)


def test_validate_only_validates_and_deletes_never_commits(capsys):
    p = FakePlay()
    assert pu.main(["internal", "a.aab", "notes.txt", "--validate-only"], p) == 0
    tails = [c[1] for c in p.calls]
    assert "spry.sunrex/edits/e1:validate" in tails and ("DELETE", "spry.sunrex/edits/e1") in p.calls
    assert not any(t.endswith(":commit") for t in tails)
    assert p.last_put["releases"][0]["releaseNotes"][0]["text"] == "Rings louder."
    assert "VALID: versionCode 12" in capsys.readouterr().out


def test_real_upload_commits():
    p = FakePlay()
    pu.main(["internal", "a.aab", "notes.txt"], p)
    assert p.calls[-1] == ("POST", "spry.sunrex/edits/e1:commit")
    assert not any(t.endswith(":validate") for _, t in p.calls)


def test_unknown_app_says_upload_by_hand_and_exits_0(capsys):
    p = FakePlay(known=False)
    assert pu.main(["internal", "a.aab", "notes.txt", "--validate-only"], p) == 0
    assert "FIRST bundle must be uploaded by hand" in capsys.readouterr().out and len(p.calls) == 1


@pytest.mark.parametrize("codes,want", [((8,), 9), ((8, 15), 16), ((), 9)])
def test_next_code_never_goes_down(codes, want):
    assert pu.next_code(FakePlay(codes=codes)) == want


def test_next_code_without_key_or_app(monkeypatch):
    assert pu.next_code(FakePlay(known=False)) == 9
    monkeypatch.delenv("PLAY_SA_JSON")
    assert pu.next_code() == 9


def test_notes_fallback(tmp_path):
    assert pu.notes_text(str(tmp_path / "missing.txt")) == "Fixes and improvements."
