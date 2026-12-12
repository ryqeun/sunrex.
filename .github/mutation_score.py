#!/usr/bin/env python3
"""L3 (CORE-43): mutation score from pitest's mutations.xml files (one per CI group).

Kills: status KILLED only (timeouts and survivors are not kills). Two scores are printed:
- raw: every mutant;
- app code: leaves out the three kinds of mutant that only touch code the Kotlin compiler generates and that can't
  change what the app does, so no test can ever kill them:
  1. a removed call to kotlin/jvm/internal/Intrinsics (the compiler's own null checks of parameters and Java values),
  2. a removed call to kotlin/ResultKt::throwOnFailure (coroutine resume plumbing),
  3. "return null" in a coroutine block's invokeSuspend (its Unit result is never read).
Each left-out mutant is counted and listed by kind, so the adjustment is visible.
Usage: mutation_score.py mutations.xml... (prints Markdown).
"""
import collections
import sys
import xml.etree.ElementTree as ET


def generated(m):
    d = m.findtext("description") or ""
    if "kotlin/jvm/internal/Intrinsics::" in d:
        return "Kotlin null check"
    if "kotlin/ResultKt::throwOnFailure" in d:
        return "coroutine resume check"
    if (m.findtext("mutatedMethod") == "invokeSuspend" and "NullReturnVals" in (m.findtext("mutator") or "")):
        return "coroutine block result"
    return None


def main(paths):
    rows = []
    for p in paths:
        rows += ET.parse(p).getroot().findall("mutation")
    per = collections.defaultdict(lambda: collections.Counter())
    left_out = collections.Counter()
    for m in rows:
        cls = (m.findtext("mutatedClass") or "").split("$")[0].rsplit(".", 1)[-1]
        killed = m.get("status") == "KILLED"
        per[cls]["total"] += 1
        per[cls]["killed"] += killed
        g = generated(m)
        if g:
            left_out[g] += 1
            per[cls]["generated"] += 1
        else:
            per[cls]["app"] += 1
            per[cls]["app_killed"] += killed
    tot = sum(c["total"] for c in per.values())
    kil = sum(c["killed"] for c in per.values())
    app = sum(c["app"] for c in per.values())
    app_k = sum(c["app_killed"] for c in per.values())
    pct = lambda a, b: 100 * a / max(b, 1)
    print(f"### Mutation score (app code): {app_k}/{app} killed = {pct(app_k, app):.1f} %")
    print(f"Raw, every mutant: {kil}/{tot} = {pct(kil, tot):.1f} %. Left out as compiler-generated: "
          + (", ".join(f"{n} {k}" for k, n in left_out.most_common()) or "none") + ".\n")
    print("| class | killed (app) | app mutants | % app | raw % |\n|---|---|---|---|---|")
    for c, s in sorted(per.items()):
        print(f"| {c} | {s['app_killed']} | {s['app']} | {pct(s['app_killed'], s['app']):.1f} | {pct(s['killed'], s['total']):.1f} |")
    statuses = collections.Counter(m.get("status") for m in rows)
    print(f"\nAll statuses: {dict(statuses)}")
    return pct(app_k, app)


if __name__ == "__main__":
    main(sys.argv[1:])
