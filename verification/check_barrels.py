"""Check 0.13 on completed --battle-probe runs, including the stock AI and live-edit regressions."""
from pathlib import Path
import csv
import json
import re
import sys
import check_autofire
from check_live import near

ROOT = Path(__file__).parent


def check(path):
    check_autofire.check(path)
    log = path.read_text(errors="replace").rsplit("[SWL] START ", 1)[-1]
    assert "[SWL-13] FAILED" not in log
    modded = "BASE phase=BEFORE id=lightac damage=65.00" in log
    rows = [dict(re.findall(r"(\w+)=(\S+)", line)) for line in log.splitlines() if "[SWL-13]" in line]
    assert len(rows) == 18, len(rows)
    alternate, burst = "ALTERNATING", "ALTERNATING_BURST"
    for weapon, barrels, shots, cycle, damage, flux, original in (
            ("heavyac", 3, 3, 1.4, 100, 80, burst if modded else alternate),
            ("lightdualmg", 2, 5, .6, 25, 3, burst),
            ("swarmer", 4, 4, 5.6, 100, 0, alternate)):
        series = [r for r in rows if r.get("id") == weapon]
        assert len(series) == 5
        for phase, row in enumerate(series):
            mode = (original, "LINKED", "DUAL", burst if original == alternate else alternate, original)[phase]
            assert row["phase"] == str(phase) and row["mode"] == mode, row
            assert row["modified"] == str(phase in (1, 2, 3)).lower(), row
            full_rounds = shots * {"LINKED": barrels, "DUAL": 2}.get(mode, 1)
            for key in ("preview", "dps"):
                near(row[key], full_rounds * damage / cycle)
            count = 0 if weapon == "swarmer" and phase != 1 else full_rounds
            assert int(row["rounds"]) == count, row
            near(row["damage"], count * damage)
            near(row["flux"], count * flux)
            near(row["apiCost"], shots * flux)  # RC9 getter omits the barrel multiplier
            assert int(row["ammo"]) == (count if phase in (1, 2, 3) else 0), row
            muzzles = json.loads(row["muzzles"])
            if count:
                assert len(set(muzzles)) == (1 if mode == burst else barrels), row
                if mode == "LINKED":
                    for i in range(0, count, barrels):
                        assert len(set(muzzles[i:i+barrels])) == barrels, row
                elif mode != burst:
                    assert all(a != b for a, b in zip(muzzles, muzzles[1:])), row
    mid = [r for r in rows if "mid" in r]
    assert len(mid) == 3
    for i, row in enumerate(mid):
        assert int(row["mid"]) == i and row["mode"] == (burst, "LINKED", burst)[i], row
        if i < 2:
            assert row["active"] == "true", row
        count = (1, 3, 5)[i]
        assert int(row["rounds"]) == count, row
        near(row["damage"], 40 * count)
        # Four shots prepaid at 15 flux with the 0.8 ship multiplier.
        near(row["flux"], 48)
    print(f"{path.name} passed barrel patterns, ammo, preview, live flux, mid-burst changes and Reset")


def check_campaign():
    log = (ROOT / "barrel013-ui.log").read_text()
    events = re.findall(r"\[SWL-CAM\] (\w+) id=heavyac .*BARREL_MODE=(\d)\.0.*burstDamage=([\d.]+)", log)
    assert events == [("APPLY", "3", "900.0"), ("LEAVE", "0", "300.0"),
                      ("LOAD", "3", "900.0"), ("APPLY", "0", "300.0")], events
    report = (ROOT / "barrel013-example.txt").read_text()
    assert "Heavy Autocannon  [id=heavyac]\nOrigin: Vanilla (Starsector)\n  .wpn barrelMode  ALTERNATING -> LINKED" in report
    assert "Pulse Laser  [id=pulselaser]" in report and 'CSV "hints"  none -> PD_ONLY' in report
    with (ROOT / "payload-coverage.csv").open(newline="") as stream:
        entries = list(csv.DictReader(stream))
    eligible = [r for r in entries if r["Barrel mode"] == "editable"]
    assert len(entries) == 163 and len(eligible) == 29
    assert sum(r["Family"] == "projectile" for r in eligible) == 14
    assert all(r["Damage model"] == "editable" and r["Original barrel mode"] in
               {"ALTERNATING", "ALTERNATING_BURST", "LINKED", "DUAL"} for r in eligible)
    print("Campaign save switch, row reset, export and 29 eligible IDs passed")


if __name__ == "__main__":
    if not sys.argv[1:]:
        check_campaign()
    for source in sys.argv[1:] or [ROOT / f"barrel013-{case}.log" for case in ("vanilla", "modded")]:
        check(Path(source))
