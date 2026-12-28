# UAF and DME compatibility in 0.14.0

Tested together in an isolated Linux copy of Starsector 0.98.5a-RC9 with Java 17. The installed copies of United Aurora Federation 0.8.4c1 and Dassault-Mikoyan Engineering 1.9gHijacked loaded with LazyLib 3.0.0, MagicLib 1.6.3, Ashlib 2.2.3 and GraphicsLib 1.12.4. No pack-specific patches, spreadsheet edits or extra player configuration were needed. The test tools and third-party mods are excluded from the release.

## What changed

- [Searching for DME in 0.13](ui014-before.png) returned no results because the weapon IDs use other prefixes. The [new search](ui014-dme-list.png) matches 177 DME entries. It uses the loaded spec's source name, ID and initials, together with the weapon name and ID. Search terms can be combined in any order.
- [Eight UAF weapons](compat014-before.log) used zero as their original burst size. The old validation prevented unrelated edits. The editor preserves the native zero, accepts a positive replacement and restores zero on Reset. Fresh zero-shot overrides on other weapons remain invalid. Derived rates are omitted while this firing pattern is undefined.
- A failure reading a custom weapon is logged by ID. An unsupported saved edit remains inactive. The editor can continue applying other IDs after a rejected write has been rolled back.

## Catalog checks

The [test plugin](probe/CompatibilityProbe.java) created a draft for every editable ID and compared it with the original. It increased range by 11 and firing flux by 7 on the editable weapons in both packs. For direct payloads it also increased damage by 11. It checked the saved field representation, applied the values, read the spec back, reset and compared the base values, handling, derived rates, ammo and timing with their original snapshots.

| Loaded source | Catalog IDs | Editable | Direct damage | Protected payload | Read-only |
|---|---:|---:|---:|---:|---:|
| UAF | 336 | 176 | 115 | 61 | 160 |
| DME | 177 | 167 | 107 | 60 | 10 |
| Vanilla | 163 | 153 | 108 | 45 | 10 |

All 343 modded edit/reset checks passed with zero pending overrides, including the eight native zeros and 22 beams. The table counts loaded IDs, including decorative entries. Scripted and special payloads retain independent launcher controls where safe. The table describes spec access. Only the two modded guns below were fired in this test.

## Live shots

The [1.0 repeat of this mission](release1-packs.log) records the same deployed mounts before Apply, after Apply and after Reset. The probe paused to change both weapon IDs to 109 damage per projectile, 999 range and 43 flux per projectile. Flux came from the ships with dissipation disabled. Damage is the summed base damage of launched projectiles. Range is the mounted range getter.

| Weapon | Rounds per volley | Damage | Range (su) | Flux |
|---|---:|---:|---:|---:|
| UAF Reina II/PD 30 HMG | 2 | 40 → 218 → 40 | 450 → 999 → 450 | 13 → 86 → 13 |
| DME Horn Attack Gun | 1 | 75 → 109 → 75 | 700 → 999 → 700 | 90 → 43 → 90 |

The [temporary export](compat014-example.txt) identified both source mods and the individual CSV changes. The vanilla control mission passed with 22 shots, ten impacts, 12 range checks, eight in-flight checks and no stale flux charges. This does not establish impact behavior for every projectile, scripted effects, or interactions with other mods that rewrite stats later.

A [separate vanilla run](compat014-vanilla.log) with both packs and all four libraries disabled also passed the live fire, stock autofire and barrel regression checks. Replay it with `python3 verification/check_barrels.py verification/compat014-vanilla.log`.

## Campaign and save switching

With the probe disabled, the [DME query](ui014-horn.png) found the Horn Attack Gun. I changed its range from 700 to 973. The [UAF query](ui014-uaf.png) found the 155mm CN Class III. Its range changed from 750 to 927 and **Shots / burst** stayed at zero. The [campaign export](compat014-campaign.txt) records only the two range changes for these IDs, alongside two existing vanilla edits.

In the same game session I loaded the [previous save](ui014-previous.png) and then the [new save](ui014-reloaded.png). The Modified count went from four to two and back to four. The [campaign log](compat014-ui.log) confirms the changes, the zero burst count after reload and restoration of all four baselines after Reset All.

## Reproduction

For normal play, enable the editor alongside your weapon mods. Open **Ctrl+Shift+E** and search for `DME horn` or `UAF 155mm iii`. Change the range, apply, export and reset. Use a separate save slot to keep your original campaign untouched. The editor leaves mod files intact.

For the automated mission with the local sample versions, use the commands below from the workspace. The [staging helper](stage_compat.py) lists the exact sample directory names and accepts `--game`. The two packs and their libraries must be present in that installation. Select **Missions → Shared Weapon Lab → Play Mission**, leave the controls alone through the result, then quit before running the checker.

```sh
python3 verification/stage_compat.py --probe --play
python3 verification/check_compat.py build/playtest/starsector.log
```

Omit `--probe` for the campaign UI check. Run `python3 verification/check_compat.py` without arguments to replay the archived results without installing the packs.
