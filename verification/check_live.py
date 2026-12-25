"""Recheck both archived 0.10 mission runs, or one new --battle-probe mission log."""
import math
from pathlib import Path
import re
import sys


def near(value, expected, tolerance=.02):
    assert math.isclose(float(value), expected, abs_tol=tolerance), (value, expected, tolerance)


def check(path):
    log = path.read_text(errors="replace").rsplit("[SWL] START ", 1)[-1]
    assert "[SWL] END result=PASS shots=22 impacts=10 ranges=12 crossings=8 staleFlux=0 failures=0" in log
    assert "[SWL-10] FAILED" not in log and " END counts=" in log

    def rows(tag):
        result = []
        for line in log.splitlines():
            if tag in line:
                result.append(dict(re.findall(r"(\w+)=([^ ]+)", line)))
        return result

    base = float(rows("[SWL] BASE ")[0]["flux"])
    assert base in (40, 58)
    for side in ("player", "npc"):
        mounts = [r for r in rows("[SWL] MOUNT ") if r["side"] == side and r["id"] == "lightac"]
        assert [r["phase"] for r in mounts] == ["BEFORE", "APPLIED", "RESET"]
        for m, cost in zip(mounts, (base, 93, base)):
            near(m["flux"], cost)
            near(m["range"], (1150 if cost == 93 else 700 if base == 40 else 810) * (1.2 if side == "npc" else 1))
            for shot in rows("[SWL] SHOT "):
                if shot["side"] == side and shot["phase"] == m["phase"]:
                    near(shot["fluxDelta"], 50 if shot["id"] == "lightmortar" else cost)
    crossings = rows("[SWL] AIRBORNE ")
    assert len(crossings) == 8
    for hit in crossings:
        near(hit["now"], float(hit["launch"]))

    beams = rows(" BEAM phase=")
    assert len(beams) == 3
    for beam, damage, distance, flux in zip(beams, (100, 180, 100), (1000, 1250, 1000), (60, 95, 60)):
        assert beam["same"] == "true"
        near(beam["rate"], flux)
        near(beam["range"], distance)
        near(beam["length"], distance, 2)
        hits = [h for h in rows(" TICK phase=") if h["phase"] == beam["phase"]]
        assert len(hits) >= 8
        for hit in hits:
            assert hit["same"] == "true"
            near(hit["damage"], damage)
            near(hit["hull"], damage / 10, damage * .02)

    def shots(weapon):
        return [r for r in rows(" SHOT id=") if r["id"] == weapon]

    burst = shots("lightdualac")
    assert len(burst) == 7 and "BURST active=true" in log
    for shot, damage, flux in zip(burst, (50, 95, 95, 95, 95, 50, 50), (80, 80, 275, 275, 275, 355, 355)):
        near(shot["damage"], damage)
        near(shot["flux"], flux)
    for i, delay in ((1, .1), (3, .2), (4, .2), (6, .1)):
        near(float(burst[i]["t"]) - float(burst[i - 1]["t"]), delay, .04)
    first, second = rows(" RECOVERY ")
    near((float(first["spread"]) - float(second["spread"])) / (float(second["t"]) - float(first["t"])), 4, .2)
    rail = shots("railgun")
    assert len(rail) == 3 and 0 < float(rows(" CHARGE ")[0]["level"]) < 1
    for shot, t, damage, flux in zip(rail, (.6, 1.5, 3.4), (113, 113, 100), (107, 214, 304)):
        near(shot["t"], t, .055)
        near(shot["damage"], damage)
        near(shot["flux"], flux)
    assert len(shots("arbalest")) == 1
    assert "LIMIT shots=0 room=160.0 cost=184.0" in log and "PAID cost=184.0 overload=false" in log
    ammo = rows(" AMMO stage=")
    assert [(int(a["held"]), int(a["cap"])) for a in ammo] == [(2, 8), (3, 3), (3, 4), (3, 9), (3, 4)]
    near(ammo[0]["progress"], .4)
    near(float(ammo[1]["t"]) - float(ammo[0]["t"]), .6, .04)
    near(ammo[2]["batch"], 1)
    near(ammo[2]["rate"], .5)
    print(f"{path.name} passed: {base:g} -> 93 -> {base:g}, active beam, burst, spread, charge, flux gate and ammo")


if __name__ == "__main__":
    for name in sys.argv[1:] or ("live010-vanilla.log", "live010-modded.log"):
        check(Path(name) if sys.argv[1:] else Path(__file__).with_name(name))
