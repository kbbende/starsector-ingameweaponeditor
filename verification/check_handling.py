"""Check the three refit simulator runs from the 0.7 reproduction guide."""
from pathlib import Path
import re
import sys


def require(condition, message):
    if not condition:
        raise ValueError(message)


def near(value, expected, tolerance=.05):
    require(abs(float(value) - expected) <= tolerance, f"expected {expected} ± {tolerance}, measured {value}")


def flight(sample, distance, speed, fade):
    near(sample["range"], distance)
    near(sample["speed"], speed, .5)
    near(sample["lastBright"], distance, 30)
    near(sample["firstFade"], distance, 30)
    near(sample["fadeAt"], distance / speed)
    near(float(sample["goneAt"]) - float(sample["fadeAt"]), fade)


def parse(run):
    records = {}
    for line in run.splitlines():
        if " test=" not in line:
            continue
        header, trace = line.split(" time/spread/angle/flux=")
        sample = dict(re.findall(r"(\w+)=(\S+)", header))
        sample["trace"] = [[float(v) for v in group.split("/")] for group in trace.split()]
        key = sample["id"], sample["test"]
        require(key not in records, f"duplicate sample {key}")
        records[key] = sample
    require(len(records) == 12, f"expected 12 samples, found {len(records)}")
    return records


def check(run, stage):
    reset, blocked = stage == "reset", stage == "conditional"
    records = parse(run)
    mortar = "heavymortar"
    laser = "taclaser"
    for test in ("flight", "bonus"):
        row = records[mortar, test]
        multiplier = 1.25 if test == "bonus" else 1
        velocity = (500 if reset else 1000) * (1 if stage == "edited" else multiplier)
        flight(row, 700 if reset else 900, velocity, .3 if reset else .5)
        near(row["min"], 0 if reset else 2)
        near(row["max"], 20 if reset else 12)
        near(row["final"], 0 if reset else 2)
        near(row["decay"], 5 if reset else 6, .25)
        near(row["rotation"], 150 if reset else 300, 1)
        near(row["mass"], 12 if reset else 90)
        near(row["launchEmp"], 0 if reset else 80)
        require(row["survived45"] == ("false" if reset else "true"), "unexpected projectile durability")
        trace = row["trace"]
        require(len(trace) >= 8 and len(trace) == int(row["shots"]), "missing projectile launches")
        near(trace[0][1], 5 if reset else 8)
        near(trace[1][1], 10 if reset else 12, .25)
        near(trace[1][0] - trace[0][0], .3 / multiplier)
        near(trace[2][0] - trace[0][0], (1 if reset else .8) / multiplier)
        for _, _, angle, _ in trace:
            require(abs((angle + 180) % 360 - 180) <= (10.1 if reset else 6.1), "shot outside spread cap")
        near(row["flux"], len(trace) * 90)
    near(records[mortar, "track"]["activeRotation"], 30 if reset else 60, 1)
    hit = records[mortar, "hit"]
    require(hit["type"] == hit["launchType"] == ("HIGH_EXPLOSIVE" if reset else "KINETIC"), "mortar damage type")
    near(hit["hull"], 220)
    near(hit["emp"], 0 if reset else 160)
    near(hit["flux"], 180)
    near(hit["firstHit"], .63 if reset else .33, .07)
    for obstacle in ("fighter", "missile"):
        row = records[mortar, obstacle]
        require(float(row[obstacle + "Damage"]) > 0, f"mortar missed {obstacle}")
        behind = float(row["hull"])
        if reset or blocked and obstacle == "fighter":
            require(behind < 220, f"mortar did not stop at {obstacle}")
        else:
            near(behind, 220)
    beam = records[laser, "flight"]
    near(beam["speed"], 2400 if reset else 1200, 1)
    near(beam["beamReach"], 1000, 2)
    near(beam["rotation"], 100 if reset else 225, 1)
    near(records[laser, "track"]["activeRotation"], 20 if reset else 45, 1)
    near(beam["mass"], 0 if reset else 25)
    near(beam["launchEmp"], 0 if reset else 50)
    near(beam["flux"], 120, 3)
    direct = records[laser, "hit"]
    require(direct["type"] == beam["launchType"] == ("ENERGY" if reset else "KINETIC"), "laser damage type")
    require(float(direct["hull"]) > 150, "laser failed to hit target")
    near(direct["emp"], 0 if reset else 90, 8)
    for obstacle in ("fighter", "missile"):
        row = records[laser, obstacle]
        require(float(row[obstacle + "Damage"]) > 0, f"laser missed {obstacle}")
        stops = reset if obstacle == "fighter" else blocked
        require(float(row["hull"]) == 0 if stops else float(row["hull"]) > 150, f"laser piercing {obstacle}")
    control = records["lightac", "flight"]
    flight(control, 810, 800, .15)
    near(control["flux"], len(control["trace"]) * 58)
    near(control["max"], 8)
    require(control["launchType"] == "KINETIC" and float(control["launchEmp"]) == 0, "control payload changed")
    print(f"{stage} — {len(records)} simulator samples passed")


if __name__ == "__main__":
    path = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("handling.log")
    data = path.read_text(errors="replace")
    runs = re.findall(r"\[SWL-HANDLING\] START(.*?)\[SWL-HANDLING\] END", data, re.DOTALL)
    require(len(runs) >= 3, "run edited, conditional and reset simulations first")
    for run, stage in zip(runs[-3:], ["edited", "conditional", "reset"]):
        check(run, stage)
