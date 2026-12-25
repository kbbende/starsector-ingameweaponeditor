"""Replay a complete --battle-probe range log or both archived 0.12 runs."""
from pathlib import Path
import re
import sys
import check_live


def check(path):
    check_live.check(path)
    log = path.read_text(errors="replace").rsplit("[SWL] START ", 1)[-1]
    assert "[SWL-AI] START id=lightag distance=1050 stock=true mode=STANDARD" in log
    assert "[SWL-AI] FAILED" not in log
    rows = [dict(re.findall(r"(\w+)=(\S+)", line)) for line in log.splitlines() if "[SWL-AI] SAMPLE" in line]
    assert len(rows) == 8
    modes = ["STANDARD", "STANDARD", "ONLY", "ONLY", "DEFENSE", "DUAL", "STANDARD", "STANDARD"]
    last = 0
    for phase, (row, mode) in enumerate(zip(rows, modes)):
        assert int(row["phase"]) == phase and row["mode"] == mode, row
        assert row["auto"] == "true" and row["only"] == str(mode == "ONLY").lower(), row
        assert float(row["range"]) == (700 if phase in (0, 7) else 1350), row
        tracked, missiles, decisions, shots = (int(row[k]) for k in ("tracked", "missiles", "decisions", "shots"))
        assert (tracked > 0) == (phase in (1, 4, 5, 6)), row
        assert (missiles > 0) == (phase == 3), row
        assert (decisions > 0) == (shots > 0) == (phase not in (0, 2, 7)), row
        flux = float(row["flux"])
        assert abs(flux - last - 30 * shots) < .1, row
        last = flux
    print(f"{path.name} passed stock AI range, ship and missile targeting, flux charges and Reset")


def check_ui():
    root = Path(__file__).parent
    mode = r"\[SWL-CAM\] (\w+) id=pulselaser .*PD_MODE=(\d)\.0"
    campaign = (root / "ai012-ui.log").read_text()
    assert re.findall(mode, campaign) == [("APPLY", "3"), ("APPLY", "0"), ("LOAD", "3"), ("RESET", "0")]
    assert "LOAD id=lightac base=Values[damage=65.0" in campaign
    assert "EDIT campaign=true id=pulselaser modified=0" in campaign
    assert "CLOSE paused=true elapsed=0.0" in campaign and "RETURN modified=0" in campaign
    report = (root / "ai012-example.txt").read_text()
    assert "Origin: Vanilla (Starsector)" in report and 'CSV "hints"  none -> PD_ONLY' in report
    vanilla = (root / "ai012-release.log").read_text().split("OPEN campaign=false")[-1]
    assert "EDIT campaign=false id=pulselaser modified=1" in vanilla
    assert "CLOSE paused=true elapsed=0.0" in vanilla
    assert re.findall(mode, vanilla) == [("APPLY", "0"), ("LEAVE", "3"), ("LEAVE", "0"), ("LOAD", "3")]
    assert "LOAD id=lightac base=Values[damage=50.0" in vanilla
    print("Map, refit, export, paused campaign and simulation restoration passed")


if __name__ == "__main__":
    if not sys.argv[1:]:
        check_ui()
    for path in sys.argv[1:] or ("ai012-vanilla.log", "ai012-modded.log"):
        check(Path(path) if sys.argv[1:] else Path(__file__).with_name(path))
