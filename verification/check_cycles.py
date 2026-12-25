"""Verify the three simulator runs described in the 0.6 reproduction guide."""
from pathlib import Path
import re
import sys


def require(condition, message):
    if not condition:
        raise ValueError(message)


def near(actual, expected, tolerance=.04):
    require(abs(actual - expected) <= tolerance, f"expected {expected} ± {tolerance}, measured {actual}")


def projectiles(line, count, barrels, damage, charge, interval, cycle, cost, speed, single=False):
    volleys = [[float(v) for v in sample.split("/")]
               for sample in line.split("time/count/damage/flux=")[1].split()]
    require(len(volleys) == count if single else len(volleys) > count, "incomplete firing sequence")
    for _, size, total, _ in volleys:
        near(size, barrels, 0)
        near(total, damage, .01)
    near(volleys[0][0], charge / speed, .055)
    for i in range(1, count):
        near(volleys[i][0] - volleys[i-1][0], interval / speed)
    near(volleys[count-1][3], cost, 1)
    if not single:
        near(volleys[count][0] - volleys[0][0], cycle / speed)


def beam(line, dps, up, down, duration, cooldown, cost, speed):
    def times(key):
        return [float(v) for v in re.findall(key + r"@([\d.]+)", line)]

    def reading(key):
        return float(re.search(key + r"=([-\d.]+)", line)[1])

    near(reading("peakBeamDps"), dps)
    require(reading("hullLoss") > 0 and reading("firstHit") > 0, "missing beam impact")
    full, fall, dark = times("full"), times("down"), times("dark")
    near(full[0], up)
    near(dark[0] - fall[0], down)
    near(float(re.search(r"down@[\d.]+/([\d.]+)", line)[1]), cost, 4)
    if duration is None:
        require(len(full) == 1, "continuous beam cycled")
        near(fall[0], 2)
    else:
        near(fall[0] - full[0], duration)
        near(times("off")[0] - dark[0], cooldown / speed)
        near(full[1] - full[0], up + down + duration + cooldown / speed)


def check(run, stage):
    reset = stage == "reset"
    samples = {}
    for line in run.splitlines():
        match = re.search(r"id=(\w+) test=([\w-]+) speed=([\d.]+) elapsed=", line)
        if not match:
            continue
        require("interrupted=false" in line, "interrupted mount")
        samples[match[1], match[2], float(match[3])] = line
    require(len(samples) == 14, f"{len(samples)} samples, expected 14")
    for speed in [1., 1.25]:
        projectiles(samples["lightac", "hold", speed], 1, 1, 65, 0, 0, .5, 58, speed)
        dual = (2, 2, 100, 0, .1, .7, 160) if reset else (3, 2, 100, 0, .15, 1, 240)
        projectiles(samples["lightdualac", "hold", speed], *dual, speed)
        mortar = (2, 1, 110, 0, .3, 1, 180) if reset else (3, 1, 110, .4, .2, 1.4, 282)
        projectiles(samples["heavymortar", "hold", speed], *mortar, speed)
        tac = (100, .1, .1, None, 0, 120) if reset else (100, .4, .3, .6, .7, 60)
        beam(samples["taclaser", "hold", speed], *tac, speed)
        pd = {"edited": (350, .3, .2, .5, .5, 160), "reset": (350, .1, .1, .3, .1, 80),
              "continuous": (350, .3, .2, None, 0, 400)}[stage]
        beam(samples["pdburst", "hold", speed], *pd, speed)
    for trigger in ["release", "tap"]:
        short = (2, 1, 110, 0, .3, 1, 180) if reset else (1, 1, 110, .4, 0, 0, 102)
        projectiles(samples["heavymortar", trigger, 1.], *short, 1., single=True)
    for flag in ["false", "true"]:
        projectiles(samples["railgun", "tap-" + flag, 1.], 1, 1, 100, .6, 0, .6, 90, 1., single=True)
        require(re.search(r"id=railgun test=tap-" + flag + r" .*spec=.*fullRequired=false", run),
                "recheck the full charge limitation for this game build")
    print(f"{stage} — {len(samples)} simulator samples passed")


if __name__ == "__main__":
    path = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("cycle.log")
    data = path.read_text(errors="replace")
    runs = re.findall(r"\[SWL-CYCLE\] START(.*?)\[SWL-CYCLE\] END", data, re.DOTALL)
    require(len(runs) >= 3, "run edited, reset and continuous simulations first")
    for run, stage in zip(runs[-3:], ["edited", "reset", "continuous"]):
        check(run, stage)
