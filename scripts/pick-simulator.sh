#!/usr/bin/env bash
# Gibt die UDID eines verfügbaren iPad-Simulators aus (bevorzugt iPad Pro 13", neueste iOS-Runtime).
set -euo pipefail
xcrun simctl list devices available -j | python3 -c '
import json, sys, re
data = json.load(sys.stdin)["devices"]
def ver(rt):
    m = re.search(r"iOS-(\d+)-(\d+)", rt)
    return tuple(map(int, m.groups())) if m else (0, 0)
best = None
for rt, devs in data.items():
    if "iOS" not in rt:
        continue
    for d in devs:
        if not d["name"].startswith("iPad"):
            continue
        score = (ver(rt), "Pro" in d["name"], "13" in d["name"])
        if best is None or score > best[0]:
            best = (score, d["udid"], d["name"], rt)
if best is None:
    sys.exit("Kein iPad-Simulator gefunden")
print(f"Simulator: {best[2]} ({best[3]})", file=sys.stderr)
print(best[1])
'
