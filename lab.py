#!/usr/bin/env python3
"""Build Shared Weapon Lab from local game libraries or launch an isolated Linux playtest."""

import argparse
import csv
import hashlib
import io
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo


ROOT = Path(__file__).resolve().parent
MOD = ROOT / "mod"
INFO = json.loads((MOD / "mod_info.json").read_text())
BUILD = ROOT / "build"
DIST = ROOT / "dist"
PLAYTEST = BUILD / "playtest"
DEFAULT_GAME = Path.home() / "Applications/Games/Starsector/starsector game"
CLASSPATH = ("starfarer.api.jar", "starfarer_obf.jar", "fs.common_obf.jar", "lwjgl.jar", "lwjgl_util.jar",
             "json.jar", "log4j-1.2.9.jar", "xstream-1.4.10.jar")


def archive(entries):
    buffer = io.BytesIO()
    with ZipFile(buffer, "w") as archive_file:
        for name, content in sorted(entries.items()):
            info = ZipInfo(name, date_time=(2000, 1, 1, 0, 0, 0))
            info.create_system = 3
            info.external_attr = 0o100644 << 16
            archive_file.writestr(info, content, compress_type=ZIP_DEFLATED, compresslevel=9)
    return buffer.getvalue()


def build(game):
    jdk = game / "jre_linux/bin"
    if not (jdk / "javac").is_file() or not (game / "starfarer.api.jar").is_file():
        raise SystemExit("Pass --game the Linux directory containing starfarer.api.jar and jre_linux/bin/javac.")
    if ROOT.is_relative_to(game):
        raise SystemExit("Use a workspace outside the game installation.")
    version = subprocess.check_output([jdk / "javap", "-classpath", game / "starfarer_obf.jar",
                                       "-constants", "com.fs.starfarer.Version"], text=True)
    match = re.search(r'versionOnly = "([^"]+)"', version)
    if not match or match[1] != INFO["gameVersion"]:
        raise SystemExit(f"This release targets {INFO['gameVersion']}. Found {match[1] if match else 'unknown'}.")
    with ZipFile(game / "starfarer.api.jar") as api:
        header = api.read("com/fs/starfarer/api/loading/WeaponSpecAPI.class")[:8]
    target = int.from_bytes(header[6:8], "big") - 44
    print(f"Starsector {match[1]} | Java release {target} | {game}", flush=True)
    sources = sorted((ROOT / "src").rglob("*.java")) + sorted(MOD.rglob("*.java"))
    BUILD.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=BUILD) as temp:
        classes = Path(temp)
        subprocess.run([jdk / "javac", "--release", str(target), "-encoding", "UTF-8",
                        "-g:source,lines", "-proc:none", "-implicit:none", "-sourcepath", "",
                        "-classpath", os.pathsep.join(str(game / lib) for lib in CLASSPATH),
                        "-d", classes, *sources], check=True)
        jar = archive({p.relative_to(classes).as_posix(): p.read_bytes() for p in classes.rglob("*.class")})
    files = {p.relative_to(MOD).as_posix(): p.read_bytes() for p in MOD.rglob("*") if p.is_file()}
    files[INFO["jars"][0]] = jar
    payload = archive({f"SharedWeaponLab/{name}": data for name, data in files.items()})
    DIST.mkdir(exist_ok=True)
    output = DIST / f"SharedWeaponLab-{INFO['version']}.zip"
    with tempfile.NamedTemporaryFile(dir=DIST, delete=False) as pending:
        pending.write(payload)
    try:
        check_package(pending.name)
        os.chmod(pending.name, 0o644)
        os.replace(pending.name, output)
    finally:
        Path(pending.name).unlink(missing_ok=True)
    print(f"{output}\nSHA-256 {hashlib.sha256(payload).hexdigest()}", flush=True)
    return output


def check_package(package, staged=False):
    """Keep local game libraries and disposable probes out of the release."""
    root = "SharedWeaponLab/"
    main = root + INFO["jars"][0]
    with ZipFile(package) as release:
        if release.testzip() or [f for f in release.namelist() if f.endswith(".jar")] != [main]:
            raise ValueError("Invalid archive or unexpected libraries")
        if len(set(release.namelist())) != len(release.namelist()):
            raise ValueError("Duplicate archive entry")
        metadata = json.loads(release.read(root + "mod_info.json"))
        if metadata["id"] != INFO["id"] or metadata["gameVersion"] != INFO["gameVersion"] or metadata["jars"] != INFO["jars"]:
            raise ValueError("Unexpected mod identity, game version or classpath")
        if staged:
            mods = PLAYTEST / "mods"
            extra = {p.relative_to(mods).as_posix() for p in (mods / root).rglob("*") if p.is_file()} - set(release.namelist())
            if extra:
                raise ValueError(f"Unexpected files in the staged editor folder: {sorted(extra)}")
        for name in release.namelist():
            if not name.startswith(root) or name.endswith(".class") or ".." in Path(name).parts:
                raise ValueError(f"Unexpected release entry {name}")
            if staged and release.read(name) != (PLAYTEST / "mods" / name).read_bytes():
                raise ValueError(f"Staged file differs from the release: {name}")
        with ZipFile(io.BytesIO(release.read(main))) as jar:
            required = [metadata["modPlugin"], *json.loads(release.read(root + "data/config/settings.json"))["plugins"].values()]
            if len(set(jar.namelist())) != len(jar.namelist()) or any(
                    cls.replace(".", "/") + ".class" not in jar.namelist() for cls in required):
                raise ValueError("Missing plugin entry point or duplicate class")
            for name in jar.namelist():
                source = name.split("$")[0].removesuffix(".class") + ".java"
                if not name.endswith(".class") or not any((base / source).is_file() for base in (ROOT / "src", MOD)):
                    raise ValueError(f"Unexpected class or dependency {name}")
                if jar.read(name)[:8] != bytes.fromhex("cafebabe0000003d"):
                    raise ValueError(f"Expected Java 17 class {name}")
            print(f"Checked {len(jar.namelist())} Java 17 release classes", flush=True)


def test(game, package):
    """Test the actual packaged editor without loading a campaign."""
    if package.read_bytes() != build(game).read_bytes():
        raise ValueError("Rebuilding produced different ZIP bytes")
    print("Repeat build is byte-identical", flush=True)
    with tempfile.TemporaryDirectory(dir=BUILD) as temp, ZipFile(package) as release:
        jar = release.extract("SharedWeaponLab/" + INFO["jars"][0], temp)
        classpath = os.pathsep.join([temp, jar, *(str(game / lib) for lib in CLASSPATH)])
        jdk = game / "jre_linux/bin"
        subprocess.run([jdk / "javac", "--release", "17", "-proc:none", "-classpath", classpath,
                        "-d", temp, ROOT / "verification/WeaponDraftTest.java"], check=True)
        subprocess.run([jdk / "java", "-Dlog4j.defaultInitOverride=true", "-classpath", classpath, "weaponlab.WeaponDraftTest"], check=True)


def add_baseline_fixture(game, export_fixture=False):
    """Make a data-only mod in the private test installation to exercise Reset."""
    identifier = "swl_test_baseline"
    folder = PLAYTEST / "mods" / identifier
    weapons = folder / "data/weapons"
    weapons.mkdir(parents=True, exist_ok=True)
    metadata = {"id": identifier, "name": "Shared Weapon Lab baseline fixture",
                "author": INFO["author"], "version": "1.0", "gameVersion": INFO["gameVersion"],
                "description": "Changes Light Autocannon stats and the Heavy Autocannon barrel mode for Reset tests."}
    (folder / "mod_info.json").write_text(json.dumps(metadata) + "\n")
    (weapons / "heavyac.wpn").write_text(json.dumps({"barrelMode": "ALTERNATING_BURST"}))
    with (game / "data/weapons/weapon_data.csv").open(newline="", encoding="utf-8-sig") as source:
        rows = csv.DictReader(source)
        row = next(row for row in rows if row["id"] == "lightac")
        row.update({"damage/shot": "65", "range": "810", "energy/shot": "58"})
        with (weapons / "weapon_data.csv").open("w", newline="", encoding="utf-8") as output:
            writer = csv.DictWriter(output, fieldnames=rows.fieldnames)
            writer.writeheader()
            writer.writerow(row)
            # Exercise both a replacement row and a mod-only ID without bundling game data.
            beam = weapons / "swltestbeam.wpn"
            if export_fixture:
                source.seek(0)
                laser = next(item for item in csv.DictReader(source) if item["id"] == "phasebeam")
                laser.update({"id": "swltestbeam", "name": "Lab Test Beam", "tech/manufacturer": "SWL Test"})
                writer.writerow(laser)
                template = (game / "data/weapons/phasebeam.wpn").read_text()
                beam.write_text(template.replace('"phasebeam"', '"swltestbeam"'))
            elif beam.is_file():
                beam.unlink()
    return identifier


def add_campaign_probe(game, cycle_probe, handling_probe, payload_probe, battle_probe):
    identifier = "swl_campaign_probe"
    folder = PLAYTEST / "mods" / identifier
    config = folder / "data/config"
    config.mkdir(parents=True, exist_ok=True)
    metadata = dict(INFO, id=identifier, name="Shared Weapon Lab simulator probe",
                    description="Private campaign rate audit and simulator measurements.",
                    modPlugin="weaponlab.BattleAudit" if battle_probe else "weaponlab.PayloadAudit" if payload_probe else "weaponlab.RateAudit", jars=["probe.jar"])
    (folder / "mod_info.json").write_text(json.dumps(metadata))
    if cycle_probe:
        plugins = {"swl_cycle_probe": "weaponlab.CycleProbe"}
        # RC9 merges .wpn arrays. Override the mode alone to keep exactly two offsets.
        linked = folder / "data/weapons/lightdualac.wpn"
        linked.parent.mkdir(parents=True, exist_ok=True)
        linked.write_text(json.dumps({"barrelMode": "LINKED"}))
    else:
        plugins = ({"swl_battle_probe": "weaponlab.BattleProbe", "swl_live_probe": "weaponlab.LiveProbe", "swl_auto_probe": "weaponlab.AutofireProbe",
                    "swl_barrel_probe": "weaponlab.BarrelProbe"} if battle_probe else
                   {"swl_payload_probe": "weaponlab.PayloadProbe"} if payload_probe else
                   {"swl_handling_probe": "weaponlab.HandlingProbe"} if handling_probe else
                   {"swl_probe": "swlprobe.CampaignProbe", "swl_ammo_probe": "swlprobe.AmmoProbe"})
        linked = folder / "data/weapons/lightdualac.wpn"
        if linked.exists():
            linked.unlink()
    (config / "settings.json").write_text(json.dumps({"plugins": plugins}))
    with tempfile.TemporaryDirectory(dir=BUILD) as temp:
        classes = Path(temp)
        classpath = [game / lib for lib in CLASSPATH] + [PLAYTEST / "mods/SharedWeaponLab" / INFO["jars"][0]]
        subprocess.run([game / "jre_linux/bin/javac", "--release", "17", "-proc:none",
                        "-classpath", os.pathsep.join(map(str, classpath)),
                        "-d", classes, *sorted((ROOT / "verification/probe").glob("*.java"))], check=True)
        (folder / "probe.jar").write_bytes(archive({p.relative_to(classes).as_posix(): p.read_bytes()
                                                  for p in classes.rglob("*.class")}))
    return identifier


def stage(game, package, alternate_baseline, campaign_probe, cycle_probe=False, handling_probe=False, payload_probe=False, export_fixture=False, battle_probe=False):
    # Copy on write when supported. The launcher can freely modify its private files.
    # The allowlist deliberately omits the user's mods, logs, saves and screenshots.
    PLAYTEST.mkdir(parents=True, exist_ok=True)
    resources = ["data", "graphics", "sounds", "native", "jre_linux", "compiler_directives.txt", "starsector.sh"]
    subprocess.run(["cp", "-R", "--remove-destination", "--reflink=auto", "--", *(game / x for x in resources),
                    *sorted(game.glob("*.jar")), PLAYTEST], check=True)
    for folder in ("mods", "saves", "screenshots"):
        (PLAYTEST / folder).mkdir(exist_ok=True)
    with ZipFile(package) as release:
        release.extractall(PLAYTEST / "mods")
    check_package(package, staged=True)
    mod_ids = [INFO["id"]]
    if alternate_baseline or export_fixture:
        mod_ids.append(add_baseline_fixture(game, export_fixture))
    if campaign_probe or cycle_probe or handling_probe or payload_probe or battle_probe:
        mod_ids.append(add_campaign_probe(game, cycle_probe, handling_probe, payload_probe, battle_probe))
    enabled = {"enabledMods": mod_ids}
    (PLAYTEST / "mods/enabled_mods.json").write_text(json.dumps(enabled) + "\n")
    print(f"Playtest log: {PLAYTEST / 'starsector.log'}", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("build", "test", "stage", "play"), nargs="?", default="build")
    parser.add_argument("--game", type=Path, default=os.environ.get("STARSECTOR_HOME", DEFAULT_GAME))
    parser.add_argument("--alternate-baseline", action="store_true",
                        help="also enable a private 65 damage / 810 range / 58 flux fixture for the Reset test")
    parser.add_argument("--export-fixture", action="store_true",
                        help="include the alternate Light Autocannon and a mod-only Lab Test Beam for export tests")
    probes = parser.add_mutually_exclusive_group()
    probes.add_argument("--battle-probe", action="store_true",
                        help="use a disposable campaign. Ctrl+Shift+J and K start and end the UI check. Never save the B or L injection tests")
    probes.add_argument("--payload-probe", action="store_true",
                        help="audit payload ownership and measure missiles and fitting in the private campaign")
    probes.add_argument("--handling-probe", action="store_true",
                        help="measure spread, aiming, travel and hit effects in the private refit simulator")
    probes.add_argument("--cycle-probe", action="store_true",
                        help="measure firing cycles and beam ramps with a private linked-barrel fixture")
    probes.add_argument("--campaign-probe", action="store_true",
                        help="audit the loaded weapon rates and measure shots in the private campaign refit simulator")
    args = parser.parse_args()
    if (args.alternate_baseline or args.export_fixture or args.campaign_probe or args.cycle_probe or args.handling_probe or args.payload_probe or args.battle_probe) and args.action in ("build", "test"):
        parser.error("test fixtures require stage or play")
    game = Path(args.game).expanduser().resolve()
    package = build(game)
    if args.action == "test":
        test(game, package)
    if args.action in ("stage", "play"):
        stage(game, package, args.alternate_baseline, args.campaign_probe, args.cycle_probe, args.handling_probe, args.payload_probe, args.export_fixture, args.battle_probe)
    if args.action == "play":
        os.chdir(PLAYTEST)
        os.execl("/bin/sh", "sh", "./starsector.sh")


if __name__ == "__main__":
    main()
