"""Prints line coverage per package from the Kover XML report (D2)."""
import sys
import xml.etree.ElementTree as ET

root = ET.parse(sys.argv[1]).getroot()
total = [0, 0]
for pkg in root.findall("package"):
    line = next((c for c in pkg.findall("counter") if c.get("type") == "LINE"), None)
    if line is None:
        continue
    cov, miss = int(line.get("covered")), int(line.get("missed"))
    total[0] += cov
    total[1] += miss
    print(f"{pkg.get('name').replace('/', '.')}: {100 * cov / max(cov + miss, 1):.1f}% lines ({cov}/{cov + miss})")
print(f"alarm + data: {100 * total[0] / max(sum(total), 1):.1f}% lines")
