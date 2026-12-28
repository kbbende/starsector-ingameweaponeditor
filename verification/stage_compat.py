"""Reproduce the two-pack test in build/playtest. No third-party data ships with the editor."""
import argparse
import json
import os
from pathlib import Path
import shutil
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import lab


# Pin the sample directories so a second installed version cannot change the comparison.
SAMPLES = {
    "lw_lazylib": "LazyLib-3.0.0",
    "MagicLib": "MagicLib-1.6.3",
    "ashlib": "Ashlib-2.2.3",
    "shaderLib": "zz GraphicsLib-1.12.4",
    "uaf": "United Aurora Federation-0.8.4c1",
    "istl_dassaultmikoyan": "Dassault-Mikoyan Engineering-1.9gHijacked",
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--game", type=Path, default=os.environ.get("STARSECTOR_HOME", lab.DEFAULT_GAME))
    parser.add_argument("--probe", action="store_true", help="add the disposable firing-range tests")
    parser.add_argument("--play", action="store_true", help="launch after staging")
    args = parser.parse_args()
    game = args.game.expanduser().resolve()
    for name in SAMPLES.values():
        folder = game / "mods" / name
        if not (folder / "mod_info.json").is_file():
            raise SystemExit(f"Test sample missing: {folder}")
        if folder.is_symlink() or any(p.is_symlink() for p in folder.rglob("*")):
            raise SystemExit(f"Use a local copy of {name} for this test.")
    lab.stage(game, lab.build(game), False, False, battle_probe=args.probe)
    dest = lab.PLAYTEST / "mods"
    for name in SAMPLES.values():
        shutil.copytree(game / "mods" / name, dest / name, dirs_exist_ok=True)
    enabled = [*SAMPLES, lab.INFO["id"]]
    if args.probe:
        enabled.append("swl_campaign_probe")
        config = dest / "swl_campaign_probe/data/config/settings.json"
        config.write_text(json.dumps({"plugins": {"swl_compat_probe": "weaponlab.CompatibilityProbe"}}))
    (dest / "enabled_mods.json").write_text(json.dumps({"enabledMods": enabled}) + "\n")
    if args.play:
        os.chdir(lab.PLAYTEST)
        os.execl("/bin/sh", "sh", "./starsector.sh")


if __name__ == "__main__":
    main()
