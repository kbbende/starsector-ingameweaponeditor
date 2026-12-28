"""Replay the 1.0 package, catalog, combat and campaign evidence without launching Starsector."""
from hashlib import sha256
from pathlib import Path
import re
import sys
import tempfile

import check_barrels
import check_compat
import payload_coverage

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import lab

DIGEST = "2ccb3eff8c93bba52b558a0cc68be35ea8303c918f83b1cc044aadd9b9802a30"


def package():
    archive = lab.DIST / "SharedWeaponLab-1.0.0.zip"
    assert sha256(archive.read_bytes()).hexdigest() == DIGEST, "Archive differs from the tested release"
    lab.check_package(archive)
    with tempfile.TemporaryDirectory() as work:
        fields = Path(work) / "inventory.csv"
        payload_coverage.export(HERE / "catalog1.log", fields)
        assert fields.read_bytes() == (HERE / "payload-coverage.csv").read_bytes()


def combat(case, lightac):
    path = HERE / f"release1-{case}.log"
    log = path.read_text()
    if case == "standalone":
        assert "[SWL-" not in log and log.count("[SWL] START ") == 1
        assert log.rstrip().endswith("[SWL] END result=PASS shots=22 impacts=10 ranges=12 crossings=8 staleFlux=0 failures=0")
    else:
        check_barrels.check(path)
    rows = [dict(re.findall(r"(\w+)=(\S+)", line)) for line in log.splitlines()
            if "[SWL] BASE " in line or "[SWL] MOUNT " in line]
    assert len(rows) == 18
    shots = [dict(re.findall(r"(\w+)=(\S+)", line)) for line in log.splitlines() if "[SWL] SHOT " in line]
    assert len(shots) == 22
    for weapon, original in (("lightac", lightac), ("lightmortar", (75, 700, 50))):
        for phase in ("BEFORE", "APPLIED", "RESET"):
            damage, reach, flux = (137, 1150, 93) if phase == "APPLIED" and weapon == "lightac" else original
            readings = [row for row in rows if row["phase"] == phase and row["id"] == weapon]
            assert [r.get("side") for r in readings] == [None, "player", "npc"]
            assert float(readings[0]["projectileRange"]) == reach
            volley = [s for s in shots if s["phase"] == phase and s["id"] == weapon]
            assert {s["side"] for s in volley} == {"player", "npc"}
            for s in volley:
                assert (float(s["damage"]), float(s["fluxDelta"])) == (damage, flux), s
            for r in readings:
                npc = r.get("side") == "npc"
                if "side" in r:
                    assert r["sharedSpec"] == "true" and r["itu"] == str(npc).lower()
                assert tuple(float(r[k]) for k in ("damage", "range", "flux")) == (
                    damage, reach * 1.2 if npc else reach, flux), r
    print(case, "passed loaded bases, player, NPC range bonus and unchanged Light Mortar")


def events_for(log, weapon):
    events = []
    for line in log.splitlines():
        if f" id={weapon} base=Values[" not in line:
            continue
        action = line.split("[SWL-CAM] ")[1].split()[0]
        base, live = re.findall(r"Values\[damage=([\d.]+), range=([\d.]+), projectileRange=([\d.]+), flux=([\d.]+)\]", line)
        events.append((action, tuple(map(float, base)), tuple(map(float, live))))
    return events


def campaign():
    log = (HERE / "release1-campaign.log").read_text()
    original = (100, 700, 700, 80)
    edited = (137, 1150, 1150, 93)
    temporary = (179, 1150, 1150, 93)
    events = events_for(log, "pulselaser")
    assert events[0] == ("LOAD", original, original)
    assert events[events.index(("APPLY", original, edited)):] == [
        ("APPLY", original, edited),
        ("LEAVE", original, original), ("LOAD", original, original),
        ("LEAVE", original, original), ("LOAD", original, edited),
        ("APPLY", edited, temporary), ("LEAVE", edited, edited),
        ("RESET", original, original),
    ], events
    assert "RESET_ALL id=heavyac " in log and "Exported 2 IDs" in log
    assert "OPEN campaign=false " in log and "EDIT campaign=false id=pulselaser modified=1" in log
    assert "CLOSE paused=true elapsed=0.0" in log
    report = (HERE / "release1-edits.txt").read_text()
    assert report.count("Origin: Vanilla (Starsector)") == 2
    assert ".wpn barrelMode  ALTERNATING -> LINKED" in report
    for key, change in (("damage/shot", "100 -> 137"), ("range", "700 -> 1150"),
                        ("energy/shot", "80 -> 93"), ("hints", "none -> PD_ONLY")):
        assert f'CSV "{key}"  {change}' in report
    print("Campaign passed older save, export, same-session switching, simulator cleanup and both resets")


def pack_campaign():
    log = (HERE / "release1-packs-ui.log").read_text()
    assert re.findall(r"READY overrides=(\d+) weapons=676", log)[-3:] == ["4", "2", "4"]
    assert "Exported 4 IDs" in log and "CLOSE paused=true elapsed=0.0" in log
    log = log.split("Exported 4 IDs", 1)[1]
    horn = (75, 700, 700, 90)
    saved = (75, 973, 973, 90)
    assert events_for(log, "istl_NTKcannon") == [
        ("APPLY", saved, (75, 1123, 1123, 90)), ("LEAVE", saved, saved),
        ("LEAVE", horn, horn), ("LOAD", horn, saved), ("RESET_ALL", horn, horn),
    ]
    uaf = (100, 750, 750, 100)
    assert events_for(log, "uaf_fw_155mm_class_iii") == [
        ("LEAVE", uaf, uaf), ("LOAD", uaf, (100, 927, 927, 100)), ("RESET_ALL", uaf, uaf),
    ]
    assert all("shots=0," in line for line in log.splitlines() if " id=uaf_fw_155mm_class_iii " in line)
    assert [(action, live[0]) for action, _, live in events_for(log, "pulselaser")] == [
        ("APPLY", 142), ("APPLY", 179), ("LEAVE", 142), ("LEAVE", 100),
        ("LOAD", 137), ("LEAVE", 100), ("LOAD", 100), ("RESET_ALL", 100),
    ]
    print("Combined campaign passed refit, temporary edits, save switching, zero-shot burst and Reset All")


if __name__ == "__main__":
    if not __debug__:
        sys.exit("Run without -O to enable verification assertions.")
    package()
    combat("standalone", (50, 700, 40))
    combat("vanilla", (50, 700, 40))
    combat("modded", (65, 810, 58))
    campaign()
    check_compat.check(HERE / "release1-packs.log")
    pack_campaign()
