"""Export per-ID field availability from a payload or autofire probe log."""
import csv
from pathlib import Path
import re
import sys


def export(source, output):
    rows = {}
    missiles = {}
    for line in source.read_text(errors="replace").rsplit(" - Starting Starsector ", 1)[-1].splitlines():
        if "[SWL-FIELDS]" in line:
            key, *columns = line.partition("[SWL-FIELDS] ")[2].split("|")
            rows[key] = columns
        if "[SWL-INVENTORY]" in line:
            info = dict(re.findall(r"(\w+)=(\S+)", line))
            missiles[info["id"]] = info
    if not rows or not missiles:
        raise ValueError("run the firing range with --battle-probe or load a campaign with --payload-probe first")
    with output.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.writer(stream, lineterminator="\n")
        writer.writerow(["Weapon ID", "Family", "Damage model", "Range and flux", "Flight", "Drive and HP",
                         "Damaging blast", "Fitting", "Handling fields and flags", "Shared missile hull with",
                         "Hit / fire / frame scripts", "Original barrel mode", "Barrel mode", "Original AI hints", "Mount restricted",
                         "Point defense", "Initial ammo controls", "Firing cycle"])
        for key, (family, barrel, access, mask, hints, restricted, *extra) in sorted(rows.items()):
            m = missiles.get(key)
            peers = [k for k, v in missiles.items() if m and k != key and m["hull"] != "0" and v["hull"] == m["hull"]]
            direct, functional = access == "direct", family != "decorative"
            base, ammo, cycle = extra or ("true" if functional else "false", "unknown", "unknown")
            fields = set(re.findall(r"[A-Z_]+", mask))
            pd = "editable" if "PD_MODE" in fields else "protected" if extra else "unknown"
            supply = {"true": "editable", "false": "burst mode only", "unknown": "unknown"}[ammo]
            flight = "editable" if "LAUNCH" in mask else "protected" if m else "-"
            drive = "editable" if "TOP_SPEED" in mask else "shared" if peers else "protected" if m else "-"
            blast = "editable" if "RADIUS" in mask else "protected" if m and m["blast"] != "0" else "-"
            writer.writerow([key, family, "editable" if direct else access, "editable" if base == "true" else "-",
                             flight, drive, blast, "editable" if "OP" in fields else "-", mask, ", ".join(sorted(peers)),
                             m["script"] if m else "-", barrel, "editable" if "BARREL_MODE" in fields else "-", hints, restricted,
                             pd if functional else "-", supply if functional else "-", cycle])
    print(f"Exported {len(rows)} weapon IDs and {len(missiles)} missile-based payloads to {output}.")


if __name__ == "__main__":
    export(Path(sys.argv[1]), Path(sys.argv[2]) if len(sys.argv) > 2 else Path(__file__).with_name("payload-coverage.csv"))
