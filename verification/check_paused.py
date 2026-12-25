"""Replay the release UI logs. The test sequence is described in PAUSED-0.11.md."""

from pathlib import Path
import re

ROOT = Path(__file__).parent


def read(name, campaign):
    data = (ROOT / f"paused011-{name}.log").read_text()
    opened = False
    count = 0
    for event in re.findall(r"\[SWL-UI\] (.*)", data):
        if event.startswith("OPEN"):
            assert not opened and f"campaign={campaign}" in event, event
            opened = True
            count += 1
        elif event.startswith("EDIT"):
            assert opened and f"campaign={campaign}" in event, event
        else:
            assert opened and event == "CLOSE paused=true elapsed=0.0", event
            opened = False
    assert count and not opened
    print(f"{name} passed {count} pause and close checks")
    return data


mission = read("range", "false")
edits = mission.split("[SWL-UI] EDIT")[1:]
assert len(edits) == 4
for section, (damage, reach, flux) in zip(edits, [(50, 700, 40), (137, 1150, 93), (50, 700, 40), (188, 700, 40)]):
    samples = re.findall(r"PRACTICE (\w+) +damage ([\d.]+) +range ([\d.]+) +flux ([\d.]+)", section)
    assert {row[0] for row in samples} == {"player", "npc"}
    for side, d, r, f in samples:
        expected = reach if side == "player" else reach * 1.2
        assert (float(d), float(r), float(f)) == (damage, expected, flux), (side, d, r, f)

assert " RESET id=lightac " in mission and " RESET_ALL id=lightac " in mission
assert "LEAVE id=lightac " in mission.split("PRACTICE complete")[1]
assert mission.rstrip().endswith("live=Values[damage=50.0, range=700.0, projectileRange=700.0, flux=40.0]")
print("Both ships passed Apply, individual reset, bulk reset and temporary cleanup")

campaign = read("campaign", "true")
loads = re.findall(r"LOAD new=false modified=(\d+) manageable=\d+ lightac=Values\[damage=([\d.]+), range=([\d.]+), projectileRange=[\d.]+, flux=([\d.]+)\]", campaign)
default = ("0", "65.0", "810.0", "58.0")
assert loads == [default, default, ("1", "137.0", "1150.0", "93.0")], loads
assert campaign.count("EDIT campaign=true id=lightac modified=1") == 1
assert "MANUAL exit campaign=true sim=false modified=1 lightac=Values[damage=137.0" in campaign
assert "RETURN modified=1" in campaign
print("Campaign edit, original slot and edited slot passed")

simulation = read("sim", "false")
assert "APPLY id=lightac base=Values[damage=137.0, range=1150.0, projectileRange=1150.0, flux=93.0] live=Values[damage=179.0" in simulation
assert "LEAVE id=lightac " in simulation
assert simulation.rstrip().endswith("live=Values[damage=137.0, range=1150.0, projectileRange=1150.0, flux=93.0]")
print("Simulation restored the campaign edit")

release = (ROOT / "paused011-release.log").read_text()
assert release.rstrip().endswith("END result=PASS shots=22 impacts=10 ranges=12 crossings=8 staleFlux=0 failures=0")
for side, reach in [("player", 1150), ("npc", 1380)]:
    assert re.search(fr"MOUNT phase=APPLIED side={side} id=lightac .*range={reach}.00 flux=93.00", release)
    assert re.search(fr"SHOT phase=APPLIED volley=IMPACT side={side} id=lightac .*fluxDelta=93.00", release)
print("Automatic mission passed with the release alone")
