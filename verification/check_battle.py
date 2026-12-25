"""Check an RC9 campaign battle recorded with --battle-probe --alternate-baseline."""
from collections import Counter
from itertools import product
from pathlib import Path
import math
import argparse

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("log", nargs="?", type=Path)
parser.add_argument("--late", action="store_true", help="check the 0.10 already-deployed ally")
args = parser.parse_args()
archive = "battle010.log" if args.late else "battle90.log"
log = (args.log or Path(__file__).with_name(archive)).read_text(errors="replace")
# Starsector appends across launches. Never fall back to an older successful battle.
log = log.rsplit("[SWL-90] LOAD ", 1)[-1]
# (base damage per projectile or per second, range, flux per shot or per second)
bases = {
    "lightac": ((137, 1150, 93), (65, 810, 58)),
    "lightdualac": ((95, 960, 65), (50, 600, 40)),
    "taclaser": ((180, 1250, 95), (100, 1000, 60)),
    "pdburst": ((500, 800, 250), (350, 550, 200)),
    "lightmortar": ((75, 700, 50), (75, 700, 50)),
}
roles = ("player", "ally", "enemy", "reinforcement")
assert log.count("JOIN separate=true sameSide=true source=true") == 1
if args.late:
    assert "ALLY deployedBeforeLane=true lateApply=true sameMember=true" in log
assert (log.index("[SWL-CAM] APPLY id=lightac ") > log.index("BEGIN wave=0")) == args.late, "Check --late mode"
assert log.index("END wave=0") < log.index("[SWL-CAM] RESET id=lightac ") < log.index("SAMPLE wave=1")
for wave in range(2):
    assert f"BEGIN wave={wave} campaign=true sim=false" in log
    assert f"END wave={wave}" in log
    for weapon in bases:
        assert log.count(f"LATE id={weapon} reserve=true") == 2
        action = ("APPLY", "RESET")[wave]
        assert log.count(f"[SWL-CAM] {action} id={weapon} ") == int(weapon != "lightmortar")

records = Counter()
for line in log.splitlines():
    if "[SWL-90] SAMPLE " not in line:
        continue
    row = dict(field.split("=") for field in line.split(" SAMPLE ")[1].split())
    wave, role, weapon = int(row["wave"]), row["role"], row["id"]
    key = wave, role, weapon
    records[key] += 1
    damage, distance, flux = bases[weapon][wave]
    assert tuple(map(float, row["base"].split("/"))) == bases[weapon][wave], key
    skill = role in ("enemy", "reinforcement")
    itu = role in ("ally", "reinforcement")
    assert row["ally"] == str(role == "ally").lower() and row["itu"] == str(itu).lower(), key
    beam = weapon in ("taclaser", "pdburst")

    def check(field, expected, tolerance=.01):
        actual = float(row[field])
        assert math.isclose(actual, expected, abs_tol=tolerance), (key, field, actual, expected)

    check("owner", int(role == "enemy"))
    check("mounts", 2 if weapon == "lightac" else 1)
    bonus = 1.1 if skill and not beam else 1
    cost = .9 if skill and beam else 1
    check("ballistic", bonus)
    check("energyFlux", cost)
    check("range", distance * (bonus + (0.1 if beam else 0.2) * itu))
    if beam:
        check("damage", damage)
        check("shots", 0)
        burst = weapon == "pdburst"
        # Continuous hold 1s, burst spends flux through charge-up and full power.
        # Allow one 60 Hz frame of flux and beam tick/ramp alignment on hull.
        check("flux", flux * cost * (.4 if burst else 1), flux * cost / 60 + .01)
        check("hull", damage * (.35 if burst else 1), damage * (.04 if burst else .10))
        check("tick", damage * .1, damage * .018)
    else:
        shots = 2 if weapon == "lightdualac" else 1
        check("shots", shots)
        check("damage", damage * shots)
        check("flux", flux * shots)
        check("hull", damage * shots * bonus)
        check("tick", damage * bonus)
        if weapon == "lightac":
            check("secondShots", 1)
            check("secondFlux", flux)
            check("secondHull", damage * bonus)

assert records == Counter(product(range(2), roles, bases)), records
print("40 campaign samples passed, including 8 second mounts, 10 reserve deployments and 8 control samples.")
