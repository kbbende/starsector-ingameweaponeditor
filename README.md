# Shared Weapon Lab

An in-game weapon editor for **Starsector 0.98.5a-RC9**. Change a weapon's base stats once and every copy on player, allied and enemy ships uses the new values. The game still applies skills, hullmods and other ship bonuses.

**[Shared Weapon Lab 1.0.0 ZIP](dist/SharedWeaponLab-1.0.0.zip?raw=1)** · [User guide](GUIDE.md) · [Weapon coverage](verification/COVERAGE-1.0.md) · [Roadmap](ROADMAP.md)

![Campaign editor comparing original and edited Pulse Laser stats](verification/ui1-map.png)

## Install

1. Download the mod ZIP above. If upgrading, move the previous `SharedWeaponLab` folder out of `mods` first.
2. Extract the ZIP into Starsector's `mods` directory. Check that `mods/SharedWeaponLab/mod_info.json` exists.
3. Enable **Shared Weapon Lab** in the launcher and load a campaign.

The ZIP contains the compiled mod and its data. No additional mod dependencies are required. The editor uses version-specific engine fields, so use the exact game version listed above.

## Open the editor

| Where | How |
|---|---|
| Campaign map | Press **Ctrl+Shift+E** or assign **Weapon Editor** to an ability slot. |
| [Refit](verification/ui1-refit.png) | Hover over a fitted weapon, press **F2**, then choose **Related entries → Edit weapon stats**. |
| [Paused combat](verification/ui1-paused.png) | Pause with **Space** in flight view, then press **Ctrl+Shift+E**. |

Search by name, weapon ID or mod, or filter by design, size, type and damage. Compare **Original** and **Edited**, then choose **Apply**. The [performance preview](verification/ui013-preview.png) shows how the change affects DPS and flux. **Modified** lists changed weapons. **Reset Weapon** and **Reset All** restore the defaults from your enabled mods and game.

Save the campaign to keep your changes. Each save has its own overrides. Standalone mission and simulator edits last for that fight. **Export edits** writes a [plain-text report](verification/release1-edits.txt) with weapon IDs, sources and changed values under `saves/common/`. The mod leaves the original weapon files untouched.

## Using weapon packs

Enable your weapon packs and their usual dependencies. Shared Weapon Lab automatically reads the loaded weapons, including modded values for existing IDs. No compatibility patch or configuration file is needed. The source appears next to the weapon ID. Search by mod name, mod ID or initials, and combine terms such as `DME horn` or `UAF reina`.

[UAF and DME testing](verification/COMPATIBILITY-0.14.md) covered 343 editable weapons with both packs enabled. Decorative entries remain read-only. Special launchers can expose firing settings while protecting scripted damage. Changes a script makes after firing can affect the final result.

## What you can edit

- Damage, damage type, EMP, range, flux, ammo capacity and reload timing
- Charge-up, cooldown, burst size, barrel mode, spread, turn rate and point defense
- Projectile travel, beam behavior, supported missile flight and explosion settings
- Ordnance point costs on the campaign map

Available controls depend on the weapon. Some scripted payloads and shared missile components stay locked. In combat, existing projectiles keep their launch values. Some timing changes wait for the mount to become idle, and prepaid bursts keep their original flux payment. See [live editing limits](verification/LIVE-0.10.md) and [barrel tests](verification/BARRELS-0.13.md).

## Build and verify

The Linux build uses Python 3 and the Java 17 toolchain bundled with Starsector. Set the path to the directory containing `starfarer.api.jar` and `jre_linux/`.

```sh
export STARSECTOR_HOME="/path/to/starsector"
python3 lab.py test
```

This compiles against local game JARs, builds the ZIP twice, checks for byte-identical output and runs the editor tests. The resulting archive is in `dist/`. Game libraries and private probes stay out of the mod.

Run `python3 verification/check_release.py` to validate the 1.0 ZIP and replay the [recorded release checks](verification/RELEASE-1.0.md) without a game installation. To [run the firing range](GUIDE.md#run-the-fight) in a separate game copy, use `python3 lab.py play`.

## Report a problem

[Open an issue](https://github.com/kbbende/starsector-ingameweaponeditor/issues) with your game and mod versions, weapon ID, enabled mods and steps to reproduce. Include relevant `[SWL` log lines after removing private paths.
