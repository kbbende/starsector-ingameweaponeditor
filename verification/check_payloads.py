"""Verify the baseline, edited and reset simulator runs documented in GUIDE.md."""
from collections import Counter
from pathlib import Path
import re
import sys


def require(condition, message):
    if not condition:
        raise ValueError(message)


def near(value, expected, tolerance=.06):
    require(abs(float(value) - expected) <= tolerance, f"expected {expected} ± {tolerance}, measured {value}")


def fields(line):
    return dict(re.findall(r"(\w+)=(\S+)", line))


def check_run(block, edited):
    records, ships = {}, []
    for line in block.splitlines():
        if "[SWL-OP] ship=" in line:
            row = fields(line)
            slots = line.split("fitted=")[1].strip()
            ships.append((row["ship"], slots, int(row["free"]), int(row["used"])))
        if "[SWL-PAYLOAD] SHOT " not in line:
            continue
        row = fields(line)
        key = row["id"], row["lane"]
        require(key not in records and "missing" not in line, f"duplicate or missing launch for {key}")
        records[key] = row
    require(len(records) == 7, f"found {len(records)} of 7 lanes")
    require(ships, "no fleet OP records")
    for launcher in ("reaper", "typhoon"):
        changed = edited and launcher == "reaper"
        for lane in ("hit", "flight"):
            sample = records[launcher, lane]
            for key, stock, edit in [
                ("damage", 4000, 1300), ("emp", 0, 50), ("flux", 0, 85), ("targetRange", 1200, 1000),
                ("mass", 75, 90), ("flight", 3.5, 2.5), ("armed", .5, .2), ("launch", 100, 200),
                ("radius", 175, 350), ("core", 75, 130), ("edge", 0, 150), ("duration", .1, .3)
            ]:
                near(sample[key], edit if changed else stock)
            near(sample["peak"], 400)
            near(sample["hp"], 500)
        hit, flight = records[launcher, "hit"], records[launcher, "flight"]
        if "blastAge" in hit:
            near(hit["blastAge"], .3 if changed else .1, .045)
        near(hit["hull"], 1300 if changed else 4000)
        near(hit["appliedEmp"], 50 if changed else 0)
        require(hit["type"] == ("KINETIC" if changed else "HIGH_EXPLOSIVE"), f"unexpected type on {launcher}")
        if changed:
            require(150 < float(hit["splash"]) < 1300, "neighbor was outside the edited falloff band")
        else:
            near(hit["splash"], 0)
        near(flight["fizzle"], 2.5 if changed else 3.5, .1)
        near(flight["poweredDistance"], 970 if changed else 1320, 35)
        near(float(flight["gone"]) - float(flight["fizzle"]), 1 if changed else 3, .1)
        near(float(flight["gone"]) - float(flight["fade"]), .25 if changed else .5, .1)
    for lane in ("hit", "flight"):
        sample = records["amsrm", lane]
        for key, stock, edit in [
            ("targetRange", 1200, 900), ("damage", 1000, 700), ("flux", 1000, 560),
            ("launch", 200, 300), ("peak", 1000, 800), ("max", 1000, 800), ("hp", 250, 375),
            ("accel", 2000, 1500), ("brake", 2000, 1400), ("turn", 500, 350),
            ("turnAccel", 2000, 1100), ("flight", 3, 2), ("armed", 0, .1)
        ]:
            near(sample[key], edit if edited else stock)
    near(records["amsrm", "hit"]["hull"], 700 if edited else 1000)
    am = records["amsrm", "flight"]
    if edited:
        near(am["fizzle"], 2, .1)
    else:
        near(am["poweredDistance"], 1200, 50)
        require(float(am["fizzle"]) < float(am["flight"]), "range did not limit the stock SRM")
    breach = records["breach", "hit"]
    near(breach["damage"], 240 if edited else 150)
    near(breach["hull"], 720 if edited else 450)
    near(breach["flux"], 135 if edited else 0)
    return ships


def check(text, archived):
    # RC9 appends previous launches, including earlier builds, to starsector.log.
    text = text.rsplit(" - Starting Starsector ", 1)[-1]
    require("Draft failed" not in text and "FATAL" not in text, "draft or game error in capture")
    blocks = re.findall(r"\[SWL-PAYLOAD\] START(.*?)\[SWL-PAYLOAD\] END", text, re.S)
    require(len(blocks) >= 3, "need baseline, edited and reset runs")
    stock, changed, reset = [check_run(block, i == 1) for i, block in enumerate(blocks[-3:])]
    require(Counter(stock) == Counter(reset), "fleet or OP totals did not reset")
    expected = Counter()
    for ship, slots, free, used in stock:
        saving = 2 * len(re.findall(r":harpoon(?=[,\]])", slots))
        expected[ship, slots, free + saving, used - saving] += 1
    require(expected == Counter(changed), "unexpected loadout or OP changes")
    if archived:
        require("ships=4, mounts=7" in text and "after=-2, blocked=3" in text, "missing over-budget rejection")
        require("launchers=70 direct=25 engines=4 hp=4 blasts=10 fitting=153" in text, "coverage changed")
        require("drafts=153" in text and "checked=108 skipped=0 undefinedEfficiency=1 mismatches=0" in text,
                "catalog rate check is missing")
        ids = {fields(line)["id"]: fields(line) for line in text.splitlines() if "[SWL-INVENTORY]" in line}
        for key in ("hull", "engine"):
            require(ids["reaper"][key] == ids["typhoon"][key], f"expected a shared {key}")
        for key in ("missile", "damage", "blast"):
            require(ids["reaper"][key] != ids["typhoon"][key], f"expected separate {key}")
        loads = re.findall(r"\[SWL-CAM\] READY overrides=(\d+)", text)
        require("424" in "".join(loads), "missing save switch and return")
        require(text.count("before=1, after=-3, blocked=1") >= 2, "missing reset guards")
        require("RESET id=reaper " in text and "RESET_ALL id=harpoon " in text, "missing successful resets")
        snapshots = [fields(line) for line in text.splitlines() if "[SWL-INVENTORY] id=amsrm " in line]
        require([float(s["hp"]) for s in snapshots[:3]] == [375, 250, 375], "missile HP leaked across saves")
        require([s["fizzle"] for s in snapshots[:3]] == ["false", "true", "false"], "flag leaked across saves")
        for key in ("typhoon", "cyclone", "breachpod", "harpoonpod"):
            signatures = [fields(line) for line in text.splitlines() if f"[SWL-INVENTORY] id={key} " in line]
            require(len(signatures) >= 3 and all(s == signatures[0] for s in signatures), f"{key} changed across saves")
    print(f"Payload checks passed: 21 simulator samples, {len(stock)} unchanged loadouts, OP totals and Reset.")


if __name__ == "__main__":
    log = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("payload.log")
    check(log.read_text(errors="replace"), len(sys.argv) == 1)
    if len(sys.argv) == 1:
        replay = log.with_name("payload-replay.log").read_text()
        require(replay.count("lane=hit") == 12 and len(re.findall(r"lane=hit .*blastAge=", replay)) == 6,
                "missing explosion lifetime measurements")
        check(replay, False)
        extra = log.with_name("payload-falloff.log").read_text()
        splashes = [fields(line) for line in extra.splitlines() if "SHOT id=reaper lane=hit" in line]
        require(len(splashes) == 2, "missing falloff trials")
        for hit, (core, edge) in zip(splashes, [(130, 1300), (300, 150)]):
            near(hit["core"], core)
            near(hit["edge"], edge)
            near(hit["radius"], 350)
            near(hit["splash"], 1300)
        require("APPLY id=sabot " in extra and "RESET id=sabot " in extra, "missing special launcher checks")
        print("Additional checks passed for explosion age, both falloff cases, save isolation and OP guards.")
