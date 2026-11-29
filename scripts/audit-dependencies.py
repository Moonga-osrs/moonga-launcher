"""Fail a release if OSV reports a known Maven advisory. Sends coordinates only."""
import argparse
import json
from pathlib import Path
import urllib.request

parser = argparse.ArgumentParser()
parser.add_argument("inventory", type=Path)
parser.add_argument("--report", type=Path)
args = parser.parse_args()
coordinates = sorted(set(line.split(" | ")[0] for line in args.inventory.read_text(encoding="utf-8").splitlines() if line.strip()))
queries = [{"package": {"ecosystem": "Maven", "name": c.rsplit(":", 1)[0]}, "version": c.rsplit(":", 1)[1]} for c in coordinates]
request = urllib.request.Request("https://api.osv.dev/v1/querybatch", json.dumps({"queries": queries}).encode(), {"Content-Type": "application/json"})
with urllib.request.urlopen(request, timeout=60) as response:
    results = json.load(response)["results"]
if len(results) != len(coordinates):
    raise SystemExit("Incomplete vulnerability response; release blocked")
findings = [{"dependency": coordinate, "advisories": [v["id"] for v in result.get("vulns", [])]} for coordinate, result in zip(coordinates, results) if result.get("vulns")]
report = {"dependencies_checked": len(coordinates), "findings": findings}
if args.report:
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
print(json.dumps(report, indent=2))
if findings:
    raise SystemExit("Known dependency advisories require review and remediation before release")
