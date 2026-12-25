"""Add 1,000 long-name weapons only to a private lab.py stage --export-fixture."""
import csv
import json
from pathlib import Path

root = Path(__file__).resolve().parents[1] / "build/playtest/mods"
enabled = root / "enabled_mods.json"
settings = json.loads(enabled.read_text())
assert "swl_test_baseline" in settings["enabledMods"]
source = root / "swl_test_baseline/data/weapons"
template = (source / "swltestbeam.wpn").read_text()
with (source / "weapon_data.csv").open(newline="") as stream:
    row = next(item for item in csv.DictReader(stream) if item["id"] == "swltestbeam")
identifier = "swl_catalog_fixture"
mod = root / identifier
weapons = mod / "data/weapons"
weapons.mkdir(exist_ok=True, parents=True)
(mod / "mod_info.json").write_text(json.dumps(dict(id=identifier, name="Lab catalog test", version="1.0",
    gameVersion="0.98.5a-RC9", description="Private catalog and font scaling stress test", author="Lab")))
# RC9 selects resolution and scale before it reads mod settings. stage copies this file.
config = root.parent / "data/config/settings.json"
assert config.resolve().is_relative_to(root.parent.resolve()) and config.stat().st_nlink == 1
text = config.read_text().replace('"screenScaleOverride":0,', '"screenScaleOverride":1.25,')
config.write_text(text.replace('#"resolutionOverride":"1024x768"', '"resolutionOverride":"1920x1280"'))
with (weapons / "weapon_data.csv").open("w", newline="") as stream:
    writer = csv.DictWriter(stream, fieldnames=row)
    writer.writeheader()
    for i in range(1000):
        name = f"swlstress{i:04d}"
        row.update(id=name, name=f"Extended range {i:04d} experimental heavy anti-fighter tactical phase lance prototype",
                   **{"tech/manufacturer": f"Experimental technology group {i % 20}"})
        writer.writerow(row)
        (weapons / (name + ".wpn")).write_text(template.replace('"swltestbeam"', '"' + name + '"'))
if identifier not in settings["enabledMods"]:
    settings["enabledMods"].append(identifier)
enabled.write_text(json.dumps(settings))
