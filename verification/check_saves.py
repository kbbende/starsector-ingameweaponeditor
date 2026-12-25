"""Check the archived 0.9 compatibility fixture and its reload with restored content."""
from pathlib import Path
import re

root = Path(__file__).parent
before = (root / "save90.log").read_text()
after = (root / "save90-return.log").read_text()
report = (root / "ui90-example.txt").read_text()


def sessions(text):
    return re.findall(r"\[SWL-90\] LOAD new=(\w+) modified=(\d+) manageable=(\d+) lightac=Values\[damage=([\d.]+)", text)


assert sessions(before) == [("false", "5", "5", "129.0"), ("false", "4", "4", "65.0"), ("true", "0", "0", "65.0")]
assert sessions(after) == [("false", "5", "5", "129.0")]
assert before.count("REMOVE_INACTIVE id=") == 2
assert "REMOVE_INACTIVE id=fixture_missing_" in before and "REMOVE_INACTIVE id=lightmortar" in before
assert "INACTIVE id=swltestbeam" in before and "LOAD id=swltestbeam" not in before
for log in (before, after):
    assert "LOAD id=lightmortar" not in log and "INACTIVE id=lightmortar" in log
    assert "INACTIVE id=fixture_missing_" in log and "LOAD id=fixture_missing_" not in log
assert "screen scale: 1.25" in after and "READY overrides=5 weapons=1164" in after
assert re.search(r"LOAD id=swltestbeam .*live=Values\[damage=240.0, .*flux=45.0\]", after)
restored = re.findall(r"RESET_ALL id=(\S+) base=(Values\[.*?\]) live=(Values\[.*?\])", after)
assert {name for name, _, _ in restored} == {"lightac", "reaper", "swltestbeam"}
assert all(base == live for _, base, live in restored)
assert report.count("  [id=") == 5 and report.count("Inactive: ") == 2
assert 'CSV "damage/second"  1000 -> 240' in report
print("Save transitions, inactive entries, restored content, export and Reset All passed.")
