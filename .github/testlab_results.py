#!/usr/bin/env python3
"""CORE-24: Test Lab JUnit results -> one realphone row per test case.

Usage: testlab_results.py RESULTS_DIR [GS_URL [MODELS_JSON]]  |  testlab_results.py --device-flags|--oldest-flag MODELS_JSON
RESULTS_DIR holds what `gsutil cp -r gs://<bucket>/<dir>` downloads: one folder per device, named
<model>-<api>-<locale>-<orientation>, each with test_result_*.xml (+ video.mp4). GS_URL (gs://bucket/dir) makes
the video link. Prints a summary line per case; exit 1 if any case failed or errored.
"""
import glob
import os
import sys
import xml.etree.ElementTree as ET

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import realphone_rows  # noqa: E402


def parse(results_dir, gs_url="", models=None):
    """models: optional {model id: name} from `models list` for readable device names."""
    out = []
    for f in sorted(glob.glob(os.path.join(results_dir, "**", "test_result_*.xml"), recursive=True)):
        dev_dir = os.path.basename(os.path.dirname(f))
        parts = dev_dir.rsplit("-", 3)  # <model>-<api>-<locale>-<orientation>; a model id may hold a "-"
        model, api = (parts[0], parts[1]) if len(parts) == 4 else (dev_dir, "?")
        name = (models or {}).get(model, model)
        video = ""
        if gs_url.startswith("gs://"):
            video = "https://storage.cloud.google.com/" + gs_url[5:].rstrip("/") + f"/{dev_dir}/video.mp4"
        for tc in ET.parse(f).getroot().iter("testcase"):
            check = f"{tc.get('classname', '').rsplit('.', 1)[-1]}#{tc.get('name')}"
            bad = tc.find("failure") if tc.find("failure") is not None else tc.find("error")
            if bad is not None:
                result, detail = "fail", (bad.text or bad.get("message") or "").strip().splitlines()[0]
            elif tc.find("skipped") is not None:
                result, detail = "skipped", (tc.find("skipped").get("message") or "assumption (see logcat)")
            else:
                result, detail = "pass", ""
            out.append(realphone_rows.add("Test Lab", name, api, check, result, video, detail=detail))
    return out


def device_flags(models_json):
    """`models list --format=json` -> --device flags for the newest physical Pixel and Samsung (newest API each)."""
    import json
    import secrets_doctor
    picks = secrets_doctor.newest_models(json.load(open(models_json)))
    return " ".join(f"--device=model={m['id']},version={m['api']}" for m in picks.values())


def oldest_flag(models_json):
    """--device flag for the physical phone whose newest Android is the oldest (Test Lab lists no RAM: the closest to
    a cheap low-RAM phone), at that Android; empty if none."""
    import json
    best = None
    for m in json.load(open(models_json)):
        vs = [int(v) for v in m.get("supportedVersionIds", []) if str(v).isdigit()]
        if m.get("form", "PHYSICAL") == "PHYSICAL" and vs and (best is None or max(vs) < best[1]):
            best = (m["id"], max(vs))
    return f"--device=model={best[0]},version={best[1]}" if best else ""


if __name__ == "__main__":
    if sys.argv[1] in ("--device-flags", "--oldest-flag"):
        print(device_flags(sys.argv[2]) if sys.argv[1] == "--device-flags" else oldest_flag(sys.argv[2]))
        sys.exit(0)
    names = {}
    if len(sys.argv) > 3 and os.path.exists(sys.argv[3]):  # models.json from `models list`: readable names
        import json
        names = {m["id"]: m.get("name", m["id"]) for m in json.load(open(sys.argv[3]))}
    rows = parse(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else "", names)
    for r in rows:
        print(f"{r['device']} API {r['android']}: {r['check']}: {r['result']} {r['detail']}")
    if not rows:
        print("no Test Lab result XML found")
    sys.exit(1 if any(r["result"] == "fail" for r in rows) or not rows else 0)
