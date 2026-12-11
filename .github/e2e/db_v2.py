#!/usr/bin/env python3
"""L2: rewrite a Sunrex database (schema v3) as schema v2, the way an older build left it, so the upgraded app
has to run the v2 -> v3 migration on the emulator. Usage: db_v2.py IN.db OUT.db SCHEMA_V2.json"""
import json
import sqlite3
import sys

src, out, schema = sys.argv[1:4]
spec = json.load(open(schema))["database"]
rows = sqlite3.connect(src).execute("SELECT id, hour, minute, days, label, enabled, sound FROM alarms").fetchall()
db = sqlite3.connect(out)
for e in spec["entities"]:
    db.execute(e["createSql"].replace("${TABLE_NAME}", e["tableName"]))
for q in spec["setupQueries"]:
    db.execute(q)
db.executemany("INSERT INTO alarms (id, hour, minute, days, label, enabled, sound) VALUES (?, ?, ?, ?, ?, ?, ?)", rows)
db.execute(f"PRAGMA user_version = {spec['version']}")
db.commit()
print(f"{len(rows)} alarm(s) written as schema v{spec['version']}")
