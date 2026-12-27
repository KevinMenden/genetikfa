#!/usr/bin/env bash
# Gibt die UDID eines verfügbaren Simulators aus.
#   scripts/pick-simulator.sh iPad    (bevorzugt iPad Pro 13")
#   scripts/pick-simulator.sh iPhone  (bevorzugt iPhone 17 Pro bzw. neuestes Pro)
set -euo pipefail
KIND="${1:-iPad}"
xcrun simctl list devices available -j | KIND="$KIND" python3 -c '
import json, os, re, sys
kind = os.environ["KIND"]
data = json.load(sys.stdin)["devices"]
def ver(rt):
    m = re.search(r"iOS-(\d+)-(\d+)", rt)
    return tuple(map(int, m.groups())) if m else (0, 0)
def num(name):
    m = re.search(r"(\d+)", name)
    return int(m.group(1)) if m else 0
best = None
for rt, devs in data.items():
    if "iOS" not in rt:
        continue
    for d in devs:
        n = d["name"]
        if not n.startswith(kind):
            continue
        if kind == "iPad":
            score = (ver(rt), "Pro" in n, "13" in n, 0)
        else:
            score = (ver(rt), "Pro" in n and "Max" not in n, num(n), "Plus" not in n)
        if best is None or score > best[0]:
            best = (score, d["udid"], n, rt)
if best is None:
    sys.exit("Kein %s-Simulator gefunden" % kind)
print("Simulator: %s (%s)" % (best[2], best[3]), file=sys.stderr)
print(best[1])
'
