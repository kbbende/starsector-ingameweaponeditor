# Campaign verification on Starsector 0.98.5a-RC9

## What the battle measured

[Recorded run](battle90.log) · [Probe](probe/BattleProbe.java) · [Independent checks](check_battle.py) · [Full vanilla inventory](payload-coverage.csv)

The probe starts a real campaign battle and checks the campaign and simulator flags. These are controlled firing lanes. The probe disables AI, movement, shields, armor and dissipation, holds CR at 70%, and forces fire at a target 350 su away. Range is the effective mounted range returned by the game. This test does not measure AI engagement distances. Damage is measured from projectile or beam data **and** target hull loss. Flux comes from the firing ship's flux tracker.

| Weapon ID | Applied damage / range / flux | Reset damage / range / flux | Fire sample |
|---|---|---|---|
| lightac | 137 / 1150 / 93 | 65 / 810 / 58 | Two mounts per ship, one round each |
| lightdualac | 95 / 960 / 65 | 50 / 600 / 40 | Two alternating rounds per burst |
| taclaser | 180 / 1250 / 95 | 100 / 1000 / 60 | One second of continuous fire |
| pdburst | 500 / 800 / 250 | 350 / 550 / 200 | One burst including charge and fade |
| lightmortar | 75 / 700 / 50 | 75 / 700 / 50 | Untouched control |

Damage and flux are per projectile and shot respectively, or per active second on beams. The Light Autocannon baseline comes from the enabled fixture. The other four use vanilla data.

Each row ran on four ships in each of two waves. The probe creates player-side test ships alongside the player's flagship. It joins a separate friendly fleet to the battle, checks the source fleet and uses its Light Autocannon ship in the first wave. Other ally samples use ally-flagged combat members. The opposing team has officers with Ballistic Mastery or elite Energy Weapon Mastery. Reinforcements enter via the player reserve API two seconds later, with both the skill and Integrated Targeting Unit. The probe removes the measured ships, resets the IDs and tests fresh ships in the same encounter.

| Light Autocannon role | Applied hull / range / flux, each mount | Reset hull / range / flux, each mount |
|---|---|---|
| Player side | 137 / 1150 / 93 | 65 / 810 / 58 |
| Ally with ITU | 137 / 1380 / 93 | 65 / 972 / 58 |
| Enemy with skill | 150.7 / 1265 / 93 | 71.5 / 891 / 58 |
| Reinforcement with both | 150.7 / 1495 / 93 | 71.5 / 1053 / 58 |

The edited dual gun spent 130 flux and dealt 190 hull damage, or 209 with the skill. The frigate's ITU added 10% beam range. The destroyer's ITU added 20% ballistic range. The elite energy skill reduced the tactical laser's one-second cost from 95 to 85.5 on the enemy. Beam ticks vary with frame alignment. The checker allows one 60 Hz frame of flux and checks full-power damage, peak tick and integrated hull damage separately.

## Repeat the battle

1. Run `python3 lab.py play --battle-probe --alternate-baseline`. Use a disposable campaign in this isolated installation. Leave the five listed IDs unedited. Other IDs can have overrides.
2. On the campaign map press **Ctrl+Shift+B**. Deploy the flagship, leave the command screen with **Tab** and unpause if needed. Let about 15 seconds of combat run. Stop after `[SWL-90] END wave=1`. Quit without saving. The probe creates fleets and changes the test campaign.
3. Run `python3 verification/check_battle.py build/playtest/starsector.log` before another launch. With no argument it checks the archived run. The checker reads the most recent probe campaign load because the game appends runs to the log.
4. For the [late Apply reproduction](battle90-late-apply.log), start a fresh test with **Ctrl+Shift+L** instead. This deliberately waits until combat has begun. In the first run the already-created allied guns hit for 137 each at a mounted range of 1380 but charged **58** each. The new player-side mounts charged **93**. The stale value is the mounted firing cost for an existing projectile weapon after changing its spec's energy per shot. The campaign build has no paused-combat editor. That 0.9 run failed the fresh-mount expectation. The [0.10 retest](LIVE-0.10.md) uses the same shortcut and verifies both mounts at 93 with `--late`.

The earlier [firing range](modded-baseline.log) separately records in-flight rounds. Scripted payloads, AI targeting, physical knockback, special collision and piercing effects and the behavior of active beams across a live change are outside this matrix.

## Saves and the editor

Run `python3 verification/check_saves.py` to validate the archived transitions.

[Save transitions](save90.log) · [Reload and Reset](save90-return.log) · [Export](ui90-example.txt)

A disposable copy of a 0.8 test save contained five numeric override maps. The compatibility fixture assigned missile-only fields to Light Mortar, added a long absent ID, set Light Autocannon damage to 129 and assigned damage 240 and flux 45 to a mod-only beam. Reaper retained a previously saved edit. No player saves were used.

* With the alternate baseline and no beam, the map editor showed [five manageable entries](ui90-missing.png), including the missing beam, long ID and [incompatible mortar](ui90-incompatible.png). The mortar stayed at baseline. Removing the long ID and mortar individually left three entries in memory. The test exited without saving.
* Through the title screen in the same process, the unmodified older test slot loaded its four overrides and Light Autocannon returned to 65. A newly generated campaign showed zero overrides with the same baseline.
* A relaunch with the beam restored [replayed its saved values](ui90-restored.png). The long ID and incompatible mortar remained inactive. Reset All cleared all five and returned Light Autocannon to 65/810/58 and the beam to 1000/800/900.
* The compact test used 1280×800 at 100%. The [catalog test](ui90-catalog.png) used 1920×1280 at 125%, 1,164 loaded IDs and one missing ID. A search for `swlstress` matched 1,000 Phase Lance variants. The second page started at `swlstress0021`. This is a generated workload. Third-party scripts and arbitrary mod interactions remain untested.

To reproduce the missing-ID transition without modifying save files, run `python3 lab.py play --export-fixture`, apply 240 damage and 45 flux to `swltestbeam` and 129 damage to `lightac`. Save a private campaign and quit. Relaunch with `python3 lab.py play --alternate-baseline`. Select **Modified** and inspect the missing beam. Test **Remove edit** and quit without saving. Relaunch with `--export-fixture`, reload that slot, verify the beam and reset all edits. To include the large catalog, run `python3 lab.py stage --export-fixture`, then `python3 verification/catalog_fixture.py` and launch `starsector.sh` inside `build/playtest` on a display supporting 1920×1280. A normal stage restores the stock settings and disables the fixture.

RC9's CampaignUIAPI and CoreUIAPI provide no dedicated refit totals refresh. The editor keeps the active loadout open and repeats the instruction to reselect the ship after Apply or Reset. See the [earlier refit check](refit-editor.log) and [loadout checks](payload.log). The 0.9 battle probe does not test the refit screen.
