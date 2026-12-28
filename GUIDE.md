# Shared Weapon Lab guide and test results

Version **1.0.0** targets Starsector **0.98.5a-RC9**. See the [release checks](verification/RELEASE-1.0.md), [UAF and DME setup](verification/COMPATIBILITY-0.14.md), [field coverage](verification/COVERAGE-1.0.md) and [roadmap](ROADMAP.md).

## Campaign editor

Extract [SharedWeaponLab-1.0.0.zip](dist/SharedWeaponLab-1.0.0.zip) into the game's `mods` directory, enable **Shared Weapon Lab** in the launcher, and load a campaign. When upgrading, replace the previous SharedWeaponLab folder. The editor reads campaign overrides from earlier releases through 0.14.0.

In **Refit**, hover over a fitted weapon until its tooltip appears, press **F2**, then click **Edit weapon stats** under **Related entries**. This opens the editor for that exact weapon ID inside the Codex. Use the Codex back arrow to return to its weapon page, or close the Codex with the **×** to return to refit. Use the filters at the bottom to narrow the weapon list by design, size, type or damage. The original weapon page retains the game's description, primary data and other related entries.

On the **campaign map**, press **Ctrl+Shift+E**, or assign **Weapon Editor** to an ability-bar slot and activate it. Filter by **design, size, type and damage** alongside search and **Modified**. Selecting Small and Ballistic shows small ballistic weapons. Selecting Medium too includes both sizes. Beam and mount types can overlap. Counts cover the full campaign catalog, including entries the Codex hides. The list footer shows the filtered result count. Use the arrows within a filter row for more choices.

**Filters −** hides the four rows while keeping your choices and draft. **Filters +** brings them back. Click the first button in a row to clear that group, or **Clear** beside the weapon list page controls to clear all filters and search. Changing weapons discards unapplied edits.

In the Codex, roll the wheel over either stat column to scroll both together. Roll over the list to browse weapons independently. The headers, section shortcuts and action buttons stay in place.

The campaign dialog grows to 1740 × 1080 scaled UI units. The refit editor uses the full detail pane inside Starsector’s 1280 × 900 Codex limit. With at least 880 units of form width, the left column holds performance, timing, ammunition and fitting. The right holds aiming, payload and flight. Narrow forms stack the groups. When the rows exceed the available height, scroll or use the section shortcuts. Both columns move together, with headings and actions kept in view.

Compare **Original** with **Edited** and click **Apply** to commit. A changed row shows **Reset** to restore that field in the draft. Press **Apply** to keep it. Green and orange signed changes indicate buffs and nerfs relative to the enabled game and mods. Narrow cells omit the word when the number needs the space. Batch size has a neutral comparison because it also affects reload time. **Invalid** marks an entry that cannot be applied.

The read-only rows below the inputs preview **Average DPS**, **Average flux / s**, and **Flux / damage** as you type. They cover one complete firing cycle, including bursts and delays, before ship bonuses. Continuous beams already show the two rates in their editable fields. Lower flux per damage is better. A dash means the ratio is undefined or an input is incomplete. At zero damage the stock Codex shows 0.0 for the ratio, while the editor shows a dash.

In the map editor, search by display name, weapon ID, source mod name, source ID or initials. Terms can appear in any order. For example, `horn dme` finds the Horn Attack Gun in Dassault-Mikoyan Engineering. The label next to the weapon ID identifies the loaded spec. The exported report also checks the spreadsheets for overlapping rows. **Modified** lists the IDs changed in the current campaign. **Reset Weapon** restores the selected ID. **Reset All** asks for confirmation, then restores all IDs in this campaign. **Cancel** preserves your draft. **Done** returns to the map. Use the normal game save command to keep your changes on disk.

Projectile damage is per projectile, range is in game units (su), and firing flux is per projectile. Beam damage and flux are rates per active second. Ordinary projectiles, beams and supported missile payloads expose all three. Special launchers can have independent targeting range and shot flux while their payload stays locked. Decorative mounts are read-only. Standard continuous beams have no ammo controls.

Defaults come from the enabled game and mods. Only changed fields are stored in the campaign's persistent data. A range reset restores the original weapon and projectile ranges individually. The game applies ship modifiers when constructing mounts for combat. In refit, **reselect the ship** after a flux, barrel or timing edit to refresh the ship-wide **Weapon Flux / sec** total. The individual weapon tooltip updates when reopened.

## Barrel mode

Open **Firing cycle → Barrel mode** on a multi-barrel weapon such as the Heavy Autocannon. Click the edited value to cycle the options. Check **Preview** for the projected damage and flux per cycle, then press **Apply**. The campaign, refit Codex and paused combat forms use the same control.

| Choice | Weapon definition | What fires on each shot |
|---|---|---|
| Alternate | `ALTERNATING` | One barrel, advancing after each shot |
| By burst | `ALTERNATING_BURST` | One barrel for the entire burst |
| Pairs | `DUAL` | Two consecutive barrels |
| Linked | `LINKED` | All barrels together |

**Shots / burst** counts firing events. A three-shot burst with three linked barrels launches nine projectiles and uses nine rounds if ammo is limited. Damage, EMP and firing flux are per projectile. Charge-up flux is separate. The preview assumes enough ammo to complete the cycle. RC9 prepays uninterrupted bursts. Applying a change during one alters the next launch and leaves the current payment intact.

The control requires a supported direct payload and the same number of barrels on turret and hardpoint mounts, with at least two on each. It preserves geometry, weapon groups and other IDs. [**Export edits**](verification/barrel013-example.txt) records the exact `.wpn` setting. [Reproduce the check](verification/BARRELS-0.13.md) on either vanilla data or the alternate baseline.

## Point defense

Open **Aiming → Point defense** in the [campaign](verification/ui012-map.png), [refit Codex](verification/ui012-refit.png) or [paused battle](verification/ui012-paused.png). Click the edited value to cycle modes, then **Apply**. The row reset restores the original mode in the draft. Use **Apply** to commit that reset.

| Mode | Managed CSV hints | Intended role |
|---|---|---|
| Standard | None | Normal targeting for this weapon |
| PD | `PD` | Point defense, with ship targeting available |
| Dual | `PD, PD_ALSO` | Combined anti-ship and point-defense role |
| PD only | `PD_ONLY` | Skip ordinary ships. Other hints can still enable fighters. |

All 153 functional weapons in the vanilla catalog have this control. Only those three hints change. Shared hint sets and unusual combinations remain locked. The [export](verification/ai012-example.txt) tells you which tokens to replace. The editor keeps the group's autofire toggle and other hints intact. Hullmods and custom AI can change how a particular mount behaves. The [stock AI test](verification/AUTOFIRE-0.12.md) verified an actual switch from a ship to a missile on a Light Assault Gun.

## Paused combat

Return to flight view after deployment, pause with **Space**, then press **Ctrl+Shift+E**. The first opening selects a weapon on your ship when available. Search and filters also find weapons carried only by allies or enemies. Choose **Apply** to update every supported copy by ID. **Done**, **Esc** or the shortcut closes the panel and discards unapplied input. A focused text field can handle the first **Esc** itself. Combat stays paused until you resume.

Read the footer before applying changes.

* **Campaign edits** persist with your next campaign save. Reset Weapon and Reset All affect campaign overrides. OP changes, including resets that would change OP, require the campaign map.
* **Temporary edits** apply to a standalone mission or simulation. Original values reflect the setup at entry, including campaign changes in a refit simulation. Leaving restores that setup. Modified and Export edits cover only this fight.

A projectile already in flight keeps its launch values. A busy mount waits until idle for certain cycle changes. See the [RC9 test limits](verification/LIVE-0.10.md) for beams and scripted weapons.

To try this without a save, start **Missions → Shared Weapon Lab**, pause immediately after deployment and edit **Light Autocannon**. Applying or resetting switches the automatic trial to a 10-second manual drill. Both ships fire and report launch damage, mounted range and measured flux. Each edit restarts the timer. Leave the editor untouched to run the automatic test.

## Campaign tools

### Managing edits after changing mods

Open the map editor, click **Clear** and enable **Modified**. A [missing weapon](verification/ui90-missing.png) has a question mark icon. Selecting an [incompatible edit](verification/ui90-incompatible.png) shows the first unsupported field. Both show the saved ID and stored values. The whole ID stays inactive until its settings are compatible again. **Remove edit** forgets just that ID. **Reset All** includes inactive edits. To recover an edit, keep it, restore the weapon definition and reload the campaign.

### Export campaign edits

Click **Apply** for any pending changes, then **Export edits** in the editor. The status line names a new plain-text file under `saves/common/`, for example `SharedWeaponLab-edits-1.txt.data`. Starsector adds the final `.data` extension. Open it in a text editor or copy it to a file ending in `.txt` for upload. Each export uses the first free number. Files are shared across saves, with each snapshot limited to the currently loaded campaign. Exporting neither saves the campaign nor edits game files.

The [example report](verification/ui82-example.txt) lists weapon names and exact IDs, source mods and folders, the enabled baseline, and the applied values. It includes all current overrides even when only one weapon matches the search. Reset removes an override from subsequent reports. Drafts and earlier edits that were replaced are excluded. Unavailable saved IDs are listed separately with the saved fields.

The exporter checks the vanilla spreadsheet, enabled mod spreadsheets and the loaded spec. It lists overlapping sources when available. It cannot trace arbitrary changes made by scripts. If several mods supply the same new ID, check the active source and load order. For an AI-assisted spreadsheet edit, provide the relevant original CSV with the report. Ask for changes only to the quoted column names at the specified IDs. Review the separate weapon and projectile settings manually, especially for scripted or shared projectiles. Rates and other derived values are for reference.

### Campaign verification in 0.9

The [40-sample campaign battle](verification/battle90.log) checked fresh deployments after Apply and Reset for two guns, two beams and an unchanged Light Mortar. It included a separate allied fleet, a delayed reserve deployment, and skill and hullmod stacking. The [coverage table and steps](verification/CAMPAIGN-0.9.md) describe the test conditions, save transitions and scaled UI. Run `python3 verification/check_battle.py` to validate the recorded measurements.

The 0.9 late-Apply test identified stale firing costs. The [0.10 campaign retest](verification/battle010.log) verified the fix on both guns of an already-deployed allied ship.

### Reproduce the 0.8.2 checks

1. Run `python3 lab.py play --export-fixture` and load a test campaign. The fixture overrides Light Autocannon and adds a Lab Test Beam using the local Phase Lance as a template. It stays in the private playtest directory.
2. On the map, select [Small, Ballistic and Kinetic](verification/ui82-filters.png). Search for `lightac`. Type 123 damage, hide the filters and apply. Clear the filters, search for `swltestbeam`, set damage to 1250, flux to 700 and Pierce fighters to On. Apply. Enable **Modified**, change range to 875 without applying, then export.
3. Check that the [report](verification/ui82-example.txt) includes both IDs, identifies Light Autocannon as vanilla with a mod override, identifies the beam as mod-added and omits the pending range. The [recorded run](verification/ui82-edits.log) began with four other overrides. [One visible result](verification/ui82-export.png) yielded six exported IDs. Reset Weapon and export again. Only the beam should disappear.
4. In refit, open the editor for Harpoon MRM. Scroll down over the left column, then up over the right. Verify that the weapon list stays put until you scroll over the list itself. Export from refit. With the same applied edits, this report should match the last map export byte for byte.

### Reproduce the 0.8.1 UI check

1. At 1920 × 1280, open an unlocked fitted weapon from refit with **F2 → Edit weapon stats**. Select **Small** and **Ballistic**, then **Light Mortar**. On the vanilla baseline, 25 editable rows are fully visible before scrolling.
2. Change damage from 75 to 110, range from 700 to 800, flux from 50 to 65, and maximum spread from 15° to 12°. The live summary changes from 75 DPS, 50 flux/s and 0.67 flux/damage to 110, 65 and 0.59. Click **Apply**, jump to **Preview**, then **Reset Weapon** and **Base**. The baseline values should return. [Recorded edits](verification/ui81-edits.log) include the right-column spread change.
3. On the map, hide the filters and search for `amsrm`. At this resolution the Antimatter SRM Launcher shows 38 editable rows and the preview without scrolling. On a private test save with four modified IDs, **Modified** plus this search returned only that launcher. Changing damage from 700 to 875 raised the preview from 1400 to 1750 DPS. The row reset returned the draft to the enabled baseline of 1000. The test reapplied the previous campaign value of 700.

At [1280 × 800](verification/ui81-compact.png), the campaign list fits 15 weapons per page. Clicking **Flight** brings the flight and engine rows into view alongside ammo, fitting and the preview. Narrow cells show **Set** for a changed toggle.

Icons come from the enabled weapon specs. The map list uses the corresponding launcher for a transparent DEM payload and a fallback icon for entries without usable art. No game sprites are bundled. These checks cover editing and preview behavior. The combat measurements below are from earlier milestones.

## Missiles and fitting in 0.8

On the map, use **Ctrl+Shift+E** and search for `reaper`. Select **Reaper-class Torpedo**, since the Cyclone and Typhoon are separate IDs. The same weapon form opens through F2 in refit.

- **Base** sets damage per missile, target range in game units (su) and flux per shot. Target range affects firing decisions. A missile can keep flying past that range, turn away, lose thrust or hit something sooner.
- **[Payload](verification/payload-blast.png)** controls damage type, EMP and impact. For a damaging explosion, the base damage also sets the peak. Damage stays at that value inside the core, then falls toward the edge value. Blast duration is in seconds. The editor leaves the separate visual flash alone. It [rejects](verification/payload-invalid.png) a core larger than the radius or edge damage greater than the peak.
- **[Flight](verification/payload-flight.png)** controls launch speed, powered flight, arming delay, time from flameout to removal, fade time and whether to fizzle at target range. The actual path depends on guidance, initial velocity and ship bonuses. [Engine and HP controls](verification/payload-engine.png) appear only where the relevant objects are private to the ID.
- **[Fitting](verification/payload-op.png)** shows the number of paid mounts, affected ships and spare OP on the tightest fit. Enter a whole cost from 0 to 9999 on the campaign map. The preview uses a cloned spec, commander bonuses and each variant's OP modifiers. Built-ins are free. Apply, Reset Weapon and Reset All reject changes that would create or worsen an OP deficit. Reset All checks the combined cost before writing anything. Free the required OP and retry if a discount has already been spent.
- **Refit** shows the [original and current costs](verification/payload-refit-guard.png). Finish refitting before changing or resetting OP. The editor cannot reliably inspect an uncommitted refit. The guard checks the current player fleet and its modules. It does not check storage, other fleets, future autofits or changes to skills and mods between loads. The shared cost still applies to the whole campaign. The editor never removes equipment to make a change fit.

### Coverage and limits

The [per-ID inventory](verification/payload-coverage.csv) records the 163 entries in the installed RC9 catalog, using the Light Autocannon fixture. The file lists available controls and the reason for each protected payload. Availability is determined again from the enabled specs when loading a campaign. Combat measurements cover the examples below.

| Group | Status in this catalog |
|---|---|
| 153 functional weapons | Target range, firing flux, cycle, aiming and OP available. Ammo depends on firing mode. The other 10 IDs are decorative. |
| 108 direct payloads | 57 ordinary projectile weapons, 26 beams and 25 missile launchers. All 153 drafts round-tripped. The 108 direct rate calculations matched RC9 where defined. |
| 25 direct missile launchers | Private missile and damage data, compatible rates, and a conventional rocket, missile or heatseeker model. [Breach](verification/payload-breach.png) retains its separate armor effect. |
| 10 editable explosions | Separate radius, core, edge damage and duration. Peak damage and type track the missile. Independent scripted blasts and separate explosion EMP falloff remain protected. |
| 4 independent drives and HP pools | `amsrm`, `locust`, `resonatormrm` and `terminator_missile`. Reaper, Typhoon and Cyclone all use the same hull and engine, so those fields stay locked for each. |
| 45 special or scripted launchers | Independent launcher settings remain available. Payload changes are locked for models such as [Sabot MIRVs](verification/payload-mirv.png), phase mines, bombs, flares, motes and scripted submunitions. The [Sabot preview](verification/payload-mirv-preview.png) kept the loader's 1,000 damage per salvo when firing flux changed. A script may supply its own targeting or firing rules. |
| Other targeting hints and mount restrictions | Read-only outside the point-defense choice. Barrel layout, submunition behavior, collision flags specific to missiles, guidance parameters and script constants still need separate tests. |

[MissileSupport](src/weaponlab/MissileSupport.java) checks object identity across weapon IDs, including hull, engine and armor data. Flight and damaging explosion edits use the installed public APIs. The HP setter follows RC9's spreadsheet loader because the API only exposes a getter. [Fitting](src/weaponlab/Fitting.java) uses RC9's public weapon clone method for the draft, then the documented OP getters for each paid mount. Recheck these two version-specific calls before targeting another release.

### Reproduce the 0.8 simulator check

1. Run `python3 lab.py play --alternate-baseline --payload-probe` and load a disposable campaign in the private copy. Begin with **Modified (0)**. For the fitting check, use a fleet with a fitted Harpoon MRM. The recorded fleet had seven on four ships.
2. Open refit, run the simulator, deploy one ship and return to flight. Let combat run for about 12 unpaused seconds. The fixture automatically fires seven test mounts. Wait for `[SWL-PAYLOAD] END` in `build/playtest/starsector.log`. End the simulation and close refit.
3. On the map press **Ctrl+Shift+P** once. This test-only shortcut requires an unmodified campaign. It applies the four changes below through the same draft and Apply code as the editor. Repeat the simulation.
4. Back on the map, open the editor and use **Reset All → Restore all**. Confirm [Modified (0)](verification/payload-reset.png). Run the simulator a third time. All three runs should be in one launch.
5. Run `python3 verification/check_payloads.py build/playtest/starsector.log`. With no argument the checker uses [the recorded log](verification/payload.log). To regenerate the inventory, run `python3 verification/payload_coverage.py build/playtest/starsector.log`. If results differ, send the three blocks from `[SWL-PAYLOAD] START` through `[SWL-PAYLOAD] END` with the preceding `[SWL-CAM]` lines.

| ID | Test settings |
|---|---|
| `reaper` | 1,300 kinetic damage, 50 EMP, 1,000 su target range, 85 flux, impact 90. Launch 200 su/s, powered flight 2.5 s, arm 0.2 s, flameout 1 s, fade 0.25 s. Blast radius 350 su, core 130 su, edge 150 damage, duration 0.3 s. |
| `amsrm` | 700 damage, 900 su target range, 560 flux. Launch 300 su/s, powered flight 2 s, arm 0.1 s, fizzle at range off. Top speed 800 su/s, acceleration 1,500 and braking 1,400 su/s², steering 350 deg/s, turn acceleration 1,100 deg/s², 375 HP. |
| `breach` | 240 damage and 45 flux per missile. Keep the three-shot burst. |
| `harpoon` | Reduce fitting cost from 4 to 2 OP. Leave `harpoonpod` unchanged. |

### What happened in RC9

The [simulator](verification/probe/PayloadProbe.java) fires mounted weapons at unshielded, unarmored ships and down separate flight lanes. It measures flux with dissipation suppressed. Travel is displacement from the launch point to the first fizzle frame. Time and distance vary with frame timing and guidance.

| Measurement | Before | Edited | After Reset |
|---|---:|---:|---:|
| Reaper hull damage / EMP | 4,000 HE / 0 | 1,300 kinetic / 50 | 4,000 HE / 0 |
| Reaper flux | 0 | 85 | 0 |
| Reaper target range / powered travel (su) | 1,200 / 1,321 | 1,000 / 972 | 1,200 / 1,321 |
| Reaper splash on neighboring ship | 0 | 830 | 0 |
| Typhoon hull damage / splash | 4,000 / 0 | 4,000 / 0 | 4,000 / 0 |
| Antimatter SRM hull damage / flux | 1,000 / 1,000 | 700 / 560 | 1,000 / 1,000 |
| Antimatter SRM top speed (su/s) / HP | 1,000 / 250 | 800 / 375 | 1,000 / 250 |
| Breach burst hull damage / flux | 450 / 0 | 720 / 135 | 450 / 0 |
| Hammerhead spare OP with two Harpoons | 2 | 6 | 2 |

The [shortcut replay](verification/payload-replay.log) tracked the damaging explosion until removal. Its last observed age was 0.117 s, 0.300 s and 0.117 s for durations of 0.1 s, 0.3 s and 0.1 s. The control Typhoon kept its 500 HP, 400 su/s speed and original 175 su blast. In two [additional falloff runs](verification/payload-falloff.log), raising only Reaper edge damage to 1,300 or only its core radius to 300 su gave the neighboring ship the full 1,300 damage. With range fizzle off, the edited Antimatter SRM traveled about 1,080 su under power in 2.03 seconds despite its 900 su target range. Its live acceleration, braking and turn stats matched the draft. The scripted Breach test measures base hits against bare hull. Scripted armor removal and AI steering decisions were outside this test.

For the save check, the four edits were entered through the map UI and saved to a new slot. Switching to the 0.7 slot restored the old two overrides and original missile data. Loading the four-ID slot again restored the edits. All five ships kept their fitted weapon IDs in the same slots. The [stock Codex](verification/payload-codex.png) showed 2 OP and the [refit screen](verification/payload-refit.png) showed 89/95 OP on the Hammerhead. A [4 to 5 OP increase](verification/payload-op-blocked.png) was blocked on three ships. After spending some of the discount on capacitors, [both resets](verification/payload-reset-blocked.png) were blocked by a 3 OP deficit. Reloading the affordable fit allowed Reset Weapon on the Reaper followed by Reset All on the other three IDs.

## Spread, aiming and payload

Use the section buttons above the columns to jump between groups without discarding the draft. Sections depend on the weapon. Edits apply to the next deployment.

- **Aiming** controls minimum and maximum spread in degrees, spread added per shot, recovery in degrees/s, turret turn rate, the signed autofire accuracy adjustment and extra AI targeting arc. Extra arc affects target selection. Physical firing arcs still come from the ship. Spread is neutral in the comparison column because some weapons benefit from covering an area. Minimum spread must be at most the maximum. Beams skip the four spread inputs.
- **Payload** lets you cycle between Kinetic, HE, Frag and Energy. The game applies its shield, armor and hull multipliers. Set EMP per projectile or per active beam second separately from firing flux. Impact strength uses the game's impact mass value.
- **Travel** settings in Payload include speed in game units per second. Projectiles can also have fade time, HP, a switch for ship speed bonuses, and pass-through rules for missiles and fighters. Turn on **Pass fighters** to see **Only on fighter kill**. **Effect on pass** is available for projectiles with an on-hit effect. Beam piercing can be set independently for fighters, missiles, projectiles and asteroids.
- **Preview** combines the draft's EMP and firing cycle. **Time to range** divides base travel range by speed, excluding fade. **Spread recovery** estimates the time from maximum to minimum once the weapon begins recovering. Ship bonuses, time spent firing and custom scripts can change the observed timings.

[Aiming](verification/handling-aiming.png) · [Payload](verification/handling-payload.png) · [Beam](verification/handling-beam.png) · [Preview](verification/handling-preview.png) · [Refit editor](verification/handling-refit.png) · [Stock Codex](verification/handling-codex.png) · [Invalid spread](verification/handling-validation.png)

The [0.7 RC9 catalog audit](verification/handling.log) read all 153 non-decorative drafts, including 127 projectile weapons or launchers with spread and 26 beams. Of the 83 directly editable payloads, 57 were ordinary projectiles and 26 were beams. Only 26 projectile IDs used a damageable ballistic or plasma body. Moving rays have no HP field in the editor. Eleven projectiles supplied an on-hit class. Missile payload controls were added in 0.8. A beam with a shared piercing set or a mix of collision flags within a category keeps those affected controls locked.

[Handling](src/weaponlab/Handling.java) uses the installed spec APIs. Editing speed updates both the aiming calculation and the round's movement. Editing damage type updates both the weapon and the damage packet. Reset restores separately captured defaults even if a mod supplied different values. The save holds only changed numbers, including stable choice codes. The [first UI pass](verification/handling-ui.log) includes a single-row EMP reset in refit with the other edits intact. Switching from the two-ID 0.7 save to an [older four-ID timing save](verification/handling-older-save.png) and back restored each save's values. All three catalog checks found zero mismatches across 83 baseline rate calculations.

### Reproduce the 0.7 simulator check

1. Run `python3 lab.py play --alternate-baseline --handling-probe`. Load a disposable campaign in this private copy. Start from the enabled defaults. The alternate baseline changes only the Light Autocannon to 65 damage, 810 range and 58 flux.
2. Open **Ctrl+Shift+E** and apply the following settings. Leave unlisted fields unchanged. To test validation first, try minimum spread 21 with the original maximum 20 on the Heavy Mortar. Apply should reject that pair.
3. Save to a fresh slot. Start **Refit → Run simulation** and dismiss the opponent picker. Let at least 12 seconds of unpaused game time pass, then end the simulation. The [private probe](verification/probe/HandlingProbe.java) uses separate lanes for free flight, hits, a Broadsword, a stationary Reaper, active turret tracking and a bonus mount.
4. To check isolation, load another slot with different overrides in the same session, then return to the edited slot. For the **conditional** run, turn Heavy Mortar **Speed bonuses** and **Only on fighter kill** on. Turn Tactical Laser **Pierce missiles** off. Apply each weapon and run the simulation again.
5. Use **Reset Weapon** on the Heavy Mortar, then **Reset All → Restore all** for the Tactical Laser. Confirm [Modified (0)](verification/handling-reset.png) and repeat the simulation a third time.
6. Run `python3 verification/check_handling.py build/playtest/starsector.log`. Without a path it checks the [recorded runs](verification/handling.log). If a check fails, send the three most recent blocks from `[SWL-HANDLING] START` through `[SWL-HANDLING] END` and the preceding `[SWL-CAM]` lines.

| Weapon | Group | First run |
|---|---|---|
| Heavy Mortar, `heavymortar` | Base and Cycle | Range 900, refire delay 0.5 s |
| Heavy Mortar | Aiming | Minimum 2°, maximum 12°, 6° per shot, recovery 6°/s, turn 60°/s, autofire bonus 0.25, extra arc 15° |
| Heavy Mortar | Payload | Kinetic, 80 EMP, impact 90, speed 1000, HP 75, fade 0.5 s. Speed bonuses off, pass missiles and fighters on, fighter kill condition off |
| Tactical Laser, `taclaser` | Aiming and Payload | Turn 45°/s, Kinetic, 50 EMP/s, impact 25, speed 1200, pierce fighters on. Keep missile piercing on for this run |

### Observed in the RC9 simulator

The [checker](verification/check_handling.py) passed 36 samples over three runs. Values below come from the first and third runs. Timing, spread angles and individual beam ticks vary by frame.

| Measurement | Edited | After Reset |
|---|---|---|
| Heavy Mortar turret | 60°/s firing, 300°/s idle | 30°/s firing, 150°/s idle |
| Spread after first and second shots, cap, recovery | 8°, 12°, cap 12°, then 6°/s back to 2° | 5°, 9.92°, cap 20°, then 5°/s back to 0° |
| Launch and flight | 1000 su/s, full damage through 900 su, first fade at 0.917 s, gone at 1.400 s | 500 su/s, full damage through 700 su, first fade at 1.417 s, gone at 1.700 s |
| Two direct hits on an unshielded, unarmored target | Kinetic, 220 hull, 160 EMP, 180 firing flux | HE, 220 hull, 0 EMP, 180 firing flux |
| Firing under a 3.95 s trigger hold | 10 shells, 900 flux | 8 shells, 720 flux |
| A separate shell struck for 45 energy damage | 75 HP shell kept moving | 30 HP shell stopped |
| Tactical Laser turret and beam | 45°/s firing, 1200 su/s to 1000 su | 20°/s firing, 2400 su/s to 1000 su |
| Laser against the direct target, 2 s hold | Kinetic, 185.1 hull, 90 EMP, 120 flux | Energy, 199.7 hull, 0 EMP, 120 flux |
| Light Autocannon control | 800 su/s, 810 range, 8 shots, 464 flux | Unchanged |

The second Heavy Mortar mount had 25% bonuses to firing rate and projectile speed. Its burst interval fell from 0.8 s to about 0.65 s. With speed bonuses disabled, both mounts launched at 1000 su/s. Re-enabling them raised only the bonus mount to 1250 su/s. It still reached 900 su. Reset restored 625 su/s and 700 su on that mount.

Both edited weapons damaged the Broadsword and the ship behind it. The fighter survived, so enabling the kill condition stopped the shells at the fighter. With missile pass-through on, the mortar damaged both the Reaper and the ship behind it. Disabling [laser missile piercing](verification/handling-conditional.png) stopped the beam at the Reaper. Reset restored the original collision rules.

**Limits of these measurements.** The probe measured impact mass on live shells and rays, 90 and 25 edited versus 12 and 0 restored. It did not measure knockback. The beam mass read uses RC9's ray class only in the probe. Autofire accuracy and extra arc were checked by spec readback. AI hit rates, projectile and asteroid piercing by beams, custom on-hit scripts and plasma durability still need dedicated combat trials. Mid-fight editing remains a later milestone.

## Firing cycle

Scroll below **Performance** to edit the firing cycle. Times are in seconds. Use a row's **Reset** to change the draft, then **Apply**. **Reset Weapon** restores all fields immediately. Campaign edits affect the next deployment.

- **Projectiles and launchers** have charge-up, refire delay, shots per burst, shot interval and charge flux per second. Auto-charge finishes a tapped shot. An interruptible burst stops when you release the trigger. A three-shot burst has two intervals. Linked barrels fire together on each shot.
- **Beams** have charge-up, charge-down and a **Full power only** switch for the warm-up phase. Select **Burst** to enter full-power duration and cooldown. Switching a limited burst beam to **Continuous** uses unlimited ammo. Switching back before Apply preserves the draft. After Apply, **Reset Weapon** restores the original mode and supply.
- **Validation** requires a positive whole shot count, a positive interval for multiple shots and a positive full-power duration for burst beams. Other phases can be zero. A projectile's complete cycle must take longer than zero. A single shot can use a zero interval.
- **Preview** shows cycle time, shots or bursts per second, damage per cycle, average DPS, flux and applicable EMP rates. It uses RC9's estimate of ramp damage. Actual hull loss varies with beam travel, damage ticks and target modifiers. A continuous beam has no repeating cycle. Firing count and duration changes use neutral colors because they can change several costs at once.

[Projectile controls](verification/cycle-editor.png) · [Combined preview](verification/cycle-preview.png) · [Beam controls](verification/cycle-beam.png) · [Mode conversion](verification/cycle-mode.png) · [Refit editor](verification/cycle-refit.png) · [Invalid draft](verification/cycle-validation.png) · [Stock Codex](verification/cycle-codex.png) · [Reset](verification/cycle-reset.png)

### Reproduce the firing cycle check

1. Run `python3 lab.py play --cycle-probe --alternate-baseline`. Use a disposable campaign in this isolated copy. The private fixture links the two Light Dual Autocannon barrels and sets the Light Autocannon control to 65 damage, 810 range and 58 flux. The release excludes these fixtures.
2. On the campaign map use **Ctrl+Shift+E**. Apply the following settings and leave the other fields at their original values. To check just one gun, use the Heavy Mortar row.
3. Save to a fresh slot, reload and check **Modified**. In refit, hover over a Heavy Mortar, press **F2** and open **Edit weapon stats**. Entering 2.5 shots must be rejected. Reset just that row and Apply. Check that the charge stays at 0.4 seconds, then reapply 3 shots.
4. Choose **Refit → Run simulation**. Close the opponent selection and let the simulation run unpaused for eight seconds. Extra ships are the test mounts and beam targets. End the simulation. Use **Reset Weapon** on the Heavy Mortar and confirm **Reset All** on the test campaign. Repeat the simulation.
5. Reload the save with the four timing edits. Switch to an older save with different settings, verify its own overrides, then return to the timing save. Change the Burst PD Laser to [Continuous](verification/cycle-continuous.png), Apply and repeat the simulation. The other three edits should still be active. Reset Weapon restores the four-charge supply.
6. Run `python3 verification/check_cycles.py build/playtest/starsector.log` to validate the last three complete runs with these settings. Without a path it checks the included evidence. The checker allows for frame timing and a one-frame difference in flux. Check `rg '\[SWL-CYCLE\]|\[SWL-CAM\]|\[RATES\]' build/playtest/starsector.log` against the [recorded log](verification/cycle.log).

| Weapon ID | Applied settings |
|---|---|
| Heavy Mortar, `heavymortar` | 0.4 charge-up, 0.6 refire, 3 shots, 0.2 interval, 30 charge flux/s, auto-charge and interruptible burst on |
| Light Dual Autocannon, `lightdualac` | 0.7 refire, 3 shots, 0.15 interval |
| Burst PD Laser, `pdburst` | 0.3 charge-up, 0.2 charge-down, full power only on, 0.5 duration, 0.5 cooldown |
| Tactical Laser, `taclaser` | Switch to Burst, 0.4 charge-up, 0.3 charge-down, 0.6 duration, 0.7 cooldown |

The [simulator probe](verification/probe/CycleProbe.java) measures projectiles at launch and beam damage at a target 350 units away. It records game time, cumulative flux with dissipation disabled, beam charge, the instant the ray goes dark and hull damage. Each held-trigger test has a normal mount and a mount with a 25% rate-of-fire bonus. Separate tap and release tests use normal speed. The fixture supplies crew and 70% combat readiness before deployment and suppresses incidental weapon damage and malfunctions.

### Measured in the RC9 simulator

| Mount | Edited observations | After Reset |
|---|---|---|
| Heavy Mortar | Three 110-damage projectiles at 0.413, 0.630 and 0.830 s. The next burst started at 1.813 s. The cumulative cost reached 102, 192 and 282 flux. | Two 110-damage projectiles 0.300 s apart. The game prepaid 180 flux. The cycle lasted 1.000 s. |
| Linked Light Dual Autocannon | Three volleys of two 50-damage rounds, 0.150 s apart. One cycle took 1.000 s and consumed 240 flux. | Two volleys 0.100 s apart, 0.700 s per cycle and 160 flux. |
| Burst PD Laser | Full power at 0.313 s, ramp-down at 0.830 s, dark at 1.013 s, cooldown complete at 1.513 s. Peak 350 DPS, 160 flux per burst, 588.7 hull damage over three bursts. | Full at 0.107 s, ramp-down at 0.407 s, dark at 0.491 s. The first burst used 76.7 flux against a nominal 80. |
| Tactical Laser | Burst mode reached full power at 0.413 s, began ramp-down at 1.030 s and went dark at 1.313 s. The next full-power phase began at 2.413 s. Peak 100 DPS, 60 flux per burst. | Continuous beam, 120 flux over two seconds of trigger time and 196.2 hull damage including the ramps. |
| Light Autocannon control | 65 damage, 58 flux, 0.500 s between single shots. | Unchanged. |

For the Heavy Mortar, the 25% bonus shortened the interval between burst starts from 1.400 to about 1.12 s. Both a 0.1 s tap and releasing after the first shot fired one round for 102 flux with the edited flags. The default uninterruptible burst completed both shots. On burst beams the bonus shortened cooldown while the charge and active phases kept their lengths. The Burst PD Laser cycled in 1.4 s with the bonus and 1.5 s without. Timing and continuous costs are quantized by game frames.

In the third simulation, switching the Burst PD Laser to continuous mode produced one sustained beam at 350 peak DPS. It used 400 flux over a two-second trigger hold on both mounts. The normal target lost 615.3 hull points. Reset restored the original burst settings and four-charge supply.

The full-catalog check loaded 127 projectile or launcher drafts and 26 beam drafts. Ten decorative entries were excluded. All 83 weapons with direct damage editing matched the loaded rates where defined. Five special payloads lacked finite native rate data, so their baseline performance estimates remain unverified. Timing changes on scripted weapons may be overridden by their scripts. The [catalog audit](verification/probe/RateAudit.java) checks data and readbacks. The simulator tests cover the named weapons only.

**RC9 limitation.** Ordinary projectile mounts ignore the spec's full-charge switch. The probe sets `ProjectileWeaponSpecAPI.setRequiresFullCharge(false)` and then `true` before spawning separate Railguns, reads each flag back and restores the original. Both mounted `requiresFullCharge()` calls returned false. Both 0.1 s taps fired a 100-damage round at 0.613 s for 90 flux. Look for `test=tap-false` and `test=tap-true` in the log. The editor offers **Auto-charge** for projectiles and restricts **Full power only** to beams.

## Ammo and reload

Click **Ammo supply**'s **Unlimited** or **Limited** button to switch modes. For limited ammo, enter the maximum capacity and rounds per reload as positive whole numbers. Set **Ammo / second** to zero for a finite supply with no regeneration. To restore regeneration, enter either a positive rate or a **Reload time (s)**. Clear the time to turn it off.

Reload time is the time to replenish one batch. At 20 rounds per reload, entering 2 seconds sets the rate to 10 rounds/s. Changing the batch size keeps the rate and recalculates the interval. Resetting the time restores the original interval for the current batch size. The save stores the rate and batch size. Firing cooldown is independent.

The editor accepts up to 16,777,215 whole rounds for capacity or batch size and a minimum interval of 0.001 s. These bounds protect the game's float-based ammo tracker. The sustained preview estimates performance after the starting supply is spent and caps it at the weapon's normal firing rate. Scripted effects may use their own rules.

In the tested 163-ID catalog, 142 IDs offered ammo controls in their original modes. Of those, 70 used separate or shared payloads. The refit simulator measured four representative IDs. Scripted weapons may handle ammo independently.

[Campaign editor](verification/ammo-editor.png) · [Scrolled preview](verification/ammo-preview.png) · [Launcher example](verification/ammo-launcher.png) · [Refit editor](verification/ammo-refit.png) · [Stock Codex showing the edited limit](verification/ammo-codex.png)

### Reproduce the ammo check

1. Run `python3 lab.py play --campaign-probe` and load a campaign in the private copy. Open **Ctrl+Shift+E**, search `shredder` (Thumper), enter **80** max ammo and **2** seconds per reload, and click **Apply**. The batch stays at 20 and the rate changes from 5 to 10. Reset the capacity row and Apply to verify the rate remains 10. Restore capacity to 80 and Apply.
2. To reproduce all four rows below, also apply the listed settings for `heavymortar`, `harpoon` and `pdburst`. Save to a fresh slot, reload it and check **Modified**.
3. Open **Refit → Run simulation**, close the opponent picker and let the simulation run unpaused for at least 11 seconds. The private probe adds two Hammerheads, one with Expanded Magazines. It empties the test mounts, times the next reload, then measures a top-up from one round below capacity. Non-regenerating mounts are checked after five seconds.
4. End the simulation. Use **Reset Weapon** on the Thumper and **Reset All** on the disposable test campaign, then repeat the simulation. Compare `rg '\[SWL-AMMO\]|\[SWL-CAM\]' build/playtest/starsector.log` with the [recorded results](verification/ammo.log).

| Test mount | Applied settings | Mounted capacity, standard / Expanded Magazines | After Reset |
|---|---|---|---|
| Thumper | 80 max, 20 every 2 s | 80 / 120 | 60 / 90, 20 every 4 s |
| Heavy Mortar | 12 max, no reload | 12 / 18 | Unlimited |
| Harpoon MRM | 6 max, 2 every 3 s | 6 / 6 | 3 / 3, no reload |
| Burst PD Laser | 6 max, 2 every 2 s | 6 / 9 | 4 / 6, 1 every 2 s |

These are measurements of newly deployed ammo trackers in the refit simulator. The test changes the current count to isolate the timer. The [0.10 live mission](verification/LIVE-0.10.md) also checks partially reloaded weapons during combat.

## Reproduce the refit check

In the private copy, open Refit on a ship with a Heavy Mortar. Hover its mount, press **F2**, and select **Edit weapon stats**. With the vanilla Heavy Mortar, enter **135 damage / 600 su / 65 flux**. The original values stay **110 / 700 / 90**. Before Apply and after Apply the comparisons read **Buff +25 / Nerf -100 / Buff -25**. Close the Codex to resume refitting. Reopen either editor and click **Reset Weapon** to restore the three original values. [Codex link in refit](verification/refit-codex-link.png) · [Weapon editor after Apply](verification/refit-editor.png)

Use the back arrow to check the stock Codex page, then close it and hover the same mount again. Both showed 135×2 damage, 600 range and 65 flux per shot. The Hammerhead's total for two Heavy Mortars and its other mounts changed from 740 to 640 flux/s after selecting another ship and switching back. In a separate check, entering zero damage with the original firing cost gave 0 DPS and 180 flux/s. [Refit tooltip](verification/refit-rates.png) · [Recorded Apply and Reset](verification/refit-editor.log)

| Heavy Mortar readout | Original | Edited | After Reset |
|---|---:|---:|---:|
| Average DPS | 220 | 270 | 220 |
| Average flux/s | 180 | 130 | 180 |
| Flux per damage | 0.82 | 0.48 | 0.82 |

## Reproduce the campaign check

1. Run `python3 lab.py play --campaign-probe` in this workspace. The runner stages a separate game copy. The optional probes check the catalog on campaign load and sample combat in the refit simulator. The release ZIP excludes all probes.
2. Load or start a campaign, close any starting dialog, and use **Esc → Save As** to make a second slot. In one slot open **Ctrl+Shift+E**, search `lightac`, enter **137 / 1150 / 93**, click **Apply**, then **Done** and **F5**.
3. Open **Refit → Run simulation** on any ship. Close the opponent picker and let the simulation run for at least eight seconds unpaused. The probe adds two Hammerheads and measures each first shot. It also measures a Tactical Laser against an unshielded, unarmored target from one impact to another.
4. Load the other slot in the same game session. Search `lightac` and check its defaults. Edit `taclaser` to **211 / 1200 / 87** and save. Load the first slot again. The **Modified** filter should show only its autocannon. To repeat with a modded baseline, add `--alternate-baseline` to the launch command. In that run **Reset Weapon** or a confirmed **Reset All** restores **65 / 810 / 58** on the autocannon.

The lines to compare are available with

```sh
rg '\[SWL-(CAM|PROBE)\]|\[RATES\]' build/playtest/starsector.log
```

In the installed-baseline simulator the newly deployed mounts launched **137-damage projectiles** and each actually consumed **93 flux**. The player-side ship had **1150** range and the enemy ship with Integrated Targeting Unit had **1380**. In the alternate-baseline run, the Tactical Laser save produced autocannon shots of **65 damage / 58 flux** on both sides, with **810 / 972** mounted range. The modified Tactical Laser on the Advanced Optics Wolf had **1400** mounted range and consumed **87.0 flux/s**. The target lost **434.66 hull over 2.00 s**, or **217.33 hull/s**. The identical ship and target with the default 100-DPS Tactical Laser measured **103.00 hull/s**, **60.0 flux/s**, and **1200** mounted range. The observed hull-loss ratio was **2.11×**, matching the change from 100 to 211 base DPS. [Campaign log](verification/campaign.log) · [Editor screenshot with modded defaults](verification/campaign-editor.png)

The 0.4.0 test loaded the autocannon save, switched to the Tactical Laser save, used Reset All, then loaded the autocannon save again. The rate audit checked **83 editable IDs** on each load. All 82 weapons with defined rates matched the game's loaded data. For the zero-damage Interdictor Beam the game returns undefined efficiency and flux/s, so the audit checks the preview against the beam's own 100 flux/s. There were no skipped IDs or unexplained differences. These are checks of base rates. The simulator measured actual shots and beam ticks separately. [Rate checks and simulator log](verification/rates.log) · [Audit source](verification/probe/RateAudit.java)

Both campaign entry points, name/ID search, the Modified filter, invalid-range rejection, individual reset, bulk reset, save reload, and save switching were exercised on the installed game engine. See the live mission measurements below for the same edits on deployed mounts.

## Run the fight

From this workspace on Linux, run

```sh
python3 lab.py play
```

Click **Play Starsector → Missions → Shared Weapon Lab → Play Mission**. The mission is at the bottom of the list. Both ships deploy automatically with their default loadouts. Leave the controls alone until the results screen appears, about ten seconds after deployment.

The runner builds the mod and launches a private game copy under `build/playtest`. It reads the installed game assets and uses separate mod, save, screenshot, and log directories. To use a different installation, pass `--game "/path/to/starsector"` or set `STARSECTOR_HOME`.

To see or send the measurements, take the most recent block from `[SWL] START` through `[SWL] END` in the output of

```sh
rg -F '[SWL]' build/playtest/starsector.log
```

To repeat the Reset check with an enabled mod changing the starting stats, run `python3 lab.py play --alternate-baseline` and select the same mission. This adds a data-only fixture to the private game copy.

To include active beams, a charging Railgun, a burst in progress, ammo, spread recovery and near-limit flux, add `--battle-probe` to either play command. See the [test conditions, timing rules and campaign steps](verification/LIVE-0.10.md). For the archived results run

```sh
python3 verification/check_autofire.py
python3 verification/check_live.py
python3 verification/check_paused.py
python3 verification/check_battle.py --late
```

## Build

```sh
python3 lab.py build
python3 lab.py test
```

The current archive is [SharedWeaponLab-1.0.0.zip](dist/SharedWeaponLab-1.0.0.zip). The test command rebuilds the release and runs [draft, persistence and layout checks](verification/WeaponDraftTest.java) against its JAR without opening the game.

The default Linux game path is `$HOME/Applications/Games/Starsector/starsector game`. Set `STARSECTOR_HOME` to change it. The tested installation's `com.fs.starfarer.Version.versionOnly` is **0.98.5a-RC9**. The Linux launcher uses **Azul Zulu 17.0.10+7-LTS**, and the installed API has class-file major **61**. The build checks the game version and derives the compiler release from the API class header.

The bundled `javac --release 17` compiles the campaign editor, save lifecycle, mission entry point, and combat instrumentation against the local API, engine, fs.common, LWJGL, JSON, Log4j, and XStream JARs. The release JAR contains only this mod's classes. The Python standard-library packager fixes entry order, timestamps, and permissions for repeatable builds.

The API supplies getters for the derived statistics. [WeaponRates](src/weaponlab/WeaponRates.java) uses the spec APIs for cycle timing and costs. [RateCache](src/weaponlab/RateCache.java) isolates the RC9-specific update to the engine's public statistics fields. For positive flux at zero damage, it supplies the two flux rates directly because multiplying zero DPS by a ratio cannot recover the firing cost. Reset restores the loaded values. Recheck this adapter before targeting another game version.

Repeated builds of 1.0.0 produced the same 171,256-byte archive, SHA-256 `2ccb3eff8c93bba52b558a0cc68be35ea8303c918f83b1cc044aadd9b9802a30`. All 64 packaged classes target Java 17. The test command now rebuilds twice and checks the archive for unexpected dependencies. Staging compares the extracted files with the ZIP.

## Installed-baseline measurements

Each triplet below gives **damage per shot / range in game units / flux per shot**. The mount columns use the game's getters. The final two columns come from target hull damage and the firing ship's flux tracker.

| Phase | Shared autocannon | Player mount | NPC mount with ITU | Hull damage per hit | Flux actually charged per shot |
|---|---|---|---|---:|---:|
| Before Apply | 50 / 700 / 40 | 50 / 700 / 40 | 50 / 840 / 40 | 50 | 40 |
| After Apply | 137 / 1150 / 93 | 137 / 1150 / 93 | 137 / 1380 / 93 | 137 | 93 |
| After Reset | 50 / 700 / 40 | 50 / 700 / 40 | 50 / 840 / 40 | 50 | 40 |

The edited player rounds first faded at **1160** units and the enemy rounds at **1386.67**. On the preceding frame they were still bright at **1146.67** and **1373.33**. Both pairs bracket the mounted ranges, including the enemy's 20% bonus. The Light Mortar kept its installed values of 75 damage and 50 flux, with 700 range on the player and 840 on the NPC. [Recorded combat log](verification/live010-vanilla.log)

In the second fight, the enabled data mod supplied **65 damage / 810 range / 58 flux**. Reset restored all three, and the NPC's mounted range returned to **972**. Both ships charged 93 after Apply and 58 after Reset. Each fight recorded 22 shots, 10 impacts, 12 free-flight range measurements and eight rounds observed across a change. Both ended with `result=PASS`, `staleFlux=0` and `failures=0`. [Modded-baseline combat log](verification/live010-modded.log)

## How the fight measures the edit

The controller holds the ships stationary and requests one mounted shot at a time through `WeaponAPI.setForceFireOneFrame`. For flux measurements it disables shields, passive dissipation, and ship systems. For impacts it removes armor and its minimum floor, records the engine's damage receipt, and checks the target's HP loss. Separate shots fly into open space so the plugin can record the last bright and first fading positions.

At each change, each ship has a round heading for a target and another flying down a clear lane. The controller pauses combat, applies or resets the shared specs, records both mounts, then resumes. The pre-Apply rounds still dealt 50 hull damage after Apply. The pre-Reset rounds still dealt 137 after Reset. The free-flight rounds retained their respective launch ranges.

## RC9 firing cost fix

The [earlier vanilla run](verification/installed-baseline.log) showed `getterFlux=93.00` and `fluxDelta=40.00`. The [earlier modded run](verification/modded-baseline.log) charged 58. In both 0.10 runs the first shot after Apply shows 93 for both fields.

The controller changes the spec through the installed API. RC9 copies the per-shot energy into the mounted firing tracker's private float `com.fs.starfarer.combat.entities.ship.trackers.B.øÒ0000`. The firing path passes it to `deductEnergy(float)`. The public `WeaponAPI.getFluxCostToFire()` reads the edited spec but omits the multiplier for simultaneous barrels. [MountCache](src/weaponlab/MountCache.java) updates the native inputs, leaving cost modifiers, affordability checks and flux deduction to the game. It uses version-specific Java field handles. Verify these against any new RC before upgrading.

To inspect the firing tracker's read and write sites on the tested installation, run

```sh
game="$HOME/Applications/Games/Starsector/starsector game"
"$game/jre_linux/bin/javap" -classpath "$game/starfarer_obf.jar" -c -private \
  com.fs.starfarer.combat.entities.ship.trackers.B | rg -C 2 'Field øÒ0000:F'
```

The mission scopes its edits to the selected ID, snapshots the live weapon and projectile ranges separately, and restores them on Reset or cleanup. It exercises mid-fight changes independently of a campaign.
