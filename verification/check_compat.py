"""Replay the UAF 0.8.4c1 and DME 1.9gHijacked compatibility mission."""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).parent


def check(path):
    log = path.read_text(errors="replace").rsplit("[SWL] START ", 1)[-1]
    assert "[SWL] END result=PASS shots=22 impacts=10 ranges=12 crossings=8 staleFlux=0 failures=0" in log
    assert "[SWL-14] AUDIT failures=0 pending=0" in log
    assert "[SWL-14] FAILED" not in log and "[SWL-14] REJECT" not in log

    def rows(tag):
        return [dict(re.findall(r"(\w+)=(\S+)", line)) for line in log.splitlines() if "[SWL-14] " + tag in line]

    sources = {r["source"]: r for r in rows("CAT")}
    for source, expected in {
        "vanilla": (163, 153, 108, 0, 0, 0),
        "uaf": (336, 176, 115, 176, 1, 8),
        "istl_dassaultmikoyan": (177, 167, 107, 167, 21, 0),
    }.items():
        row = sources[source]
        assert row["search"] == row["total"], row
        assert tuple(int(row[k]) for k in ("total", "editable", "direct", "roundtrips", "beams", "zero")) == expected, row
    shots = rows("SHOT")
    assert len(shots) == 6
    for weapon, rounds, base in (("uaf_pd_reina_ii", 2, (450, 40, 13)), ("istl_NTKcannon", 1, (700, 75, 90))):
        series = [r for r in shots if r["id"] == weapon]
        assert len(series) == 3
        for phase, row in enumerate(series):
            assert int(row["phase"]) == phase and int(row["rounds"]) == rounds, row
            assert row["modified"] == str(phase == 1).lower(), row
            expected = (999, 109 * rounds, 43 * rounds) if phase == 1 else base
            assert tuple(float(row[k]) for k in ("range", "damage", "flux")) == expected, row
    assert "[SWL-14] Exported 2 IDs" in log
    print("UAF and DME passed 343 edit/reset checks, six live volleys, export and vanilla control.")


def check_campaign():
    log = (ROOT / "compat014-ui.log").read_text()
    assert re.findall(r"READY overrides=(\d+) weapons=676", log)[-2:] == ["2", "4"]
    for weapon, baseline, edit in (("istl_NTKcannon", 700, 973), ("uaf_fw_155mm_class_iii", 750, 927)):
        events = re.findall(r"\[SWL-CAM\] (\w+) id=" + weapon +
                            r" .*live=Values\[damage=[^,]+, range=([.0-9]+).*shots=(\d+)", log)
        assert [event for event, _, _ in events] == ["APPLY", "LEAVE", "LOAD", "RESET_ALL"], events
        assert [float(value) for _, value, _ in events] == [edit, baseline, edit, baseline], events
        if weapon.startswith("uaf"):
            assert all(shots == "0" for _, _, shots in events), events
    report = (ROOT / "compat014-campaign.txt").read_text()
    assert 'CSV "range"  700 -> 973' in report and 'CSV "range"  750 -> 927' in report
    assert 'CSV "burst size"' not in report and report.count("[id=") == 4
    print("Campaign export, save switching, native zero burst and Reset All passed.")


if __name__ == "__main__":
    check(Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "release1-packs.log")
    if len(sys.argv) == 1:
        check_campaign()
        before = (ROOT / "compat014-before.log").read_text()
        assert before.count("[SWL-14] REJECT") == 8
        report = (ROOT / "compat014-example.txt").read_text()
        assert "Origin: United Aurora Federation [uaf]" in report
        assert "Origin: Dassault-Mikoyan Engineering [istl_dassaultmikoyan]" in report
        assert report.count('CSV "range"') == report.count('CSV "energy/shot"') == 2
