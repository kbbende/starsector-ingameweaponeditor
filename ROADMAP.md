# Shared Weapon Lab development roadmap

**[1.0.0 verification](verification/RELEASE-1.0.md)** covers the packaged editor with vanilla data, an alternate baseline, UAF and DME. The [coverage table](verification/COVERAGE-1.0.md) separates editable fields from measured combat behavior. Full coverage of every gameplay field remains open.

## What works today

| Area | Evidence through 1.0.0 | Remaining gap |
|---|---|---|
| Campaign and refit | Search, Modified, edits by ID, original values, units, colored differences, rate previews, Apply and both resets. The F2 Codex link opens the selected weapon. | The ship-wide flux total refreshes after reselecting the ship. |
| Stat coverage | Grouped, scrollable fields support damage, range, flux, ammo supply, capacity, batch size, rate, linked reload time, firing cycles, barrel modes, aiming, damage type, EMP, impact, travel and collision behavior. | Flight, engine, HP and blast controls depend on per-ID ownership. Fitting checks cover the active fleet. Scripted and shared payloads have limits. The ordinary projectile full-charge flag has no observed effect. |
| Campaign saves | [Save switches](verification/save90.log), new campaign, missing IDs, incompatible fields, restored mod-only ID, Reset to the enabled baseline. | Third-party scripts that rewrite the same specs still need integration tests. |
| Weapon coverage | The [inventory](verification/payload-coverage.csv) covers 163 IDs. There are 153 functional weapons, 108 with direct damage editing and 142 with ammo controls in their initial modes. | Ten decorative mounts are read-only. Special launchers retain independent settings. Only a subset has measured combat results. |
| Combat | [40 campaign samples](verification/battle90.log) across two waves, with a separate allied fleet, stacked skills and hullmods, reinforcements, and an unchanged control. | Stock autofire now has a [range and point-defense test](verification/AUTOFIRE-0.12.md). Other AI behavior remains open. |
| Mid-fight edits | [Both missions](verification/LIVE-0.10.md) passed with zero stale charges, including beam, ammo, charge, burst and near-limit tests. [Campaign retest](verification/battle010.log) verified the already-deployed ally. | Additional beam modes, scripted payloads and private cloned specs need further work. |

## What counts as a weapon stat

Use the installed RC9 weapon data, weapon definitions and payload specs as the inventory. For each weapon family, track every gameplay field as **editable and verified**, **pending**, **blocked with a reason**, **derived**, or **inapplicable**. Track coverage by field and by weapon ID. A weapon with three editable fields can still have ten missing controls.

| Group | Planned controls where applicable |
|---|---|
| Damage and flux | Damage per projectile or beam second, damage type, EMP per hit or second, impact strength, flux per shot, flux per active second and charge-up flux |
| Ammo and reload | Unlimited, finite or regenerating ammo, maximum capacity, ammo regenerated per second, rounds per reload and seconds per reload |
| Projectile firing cycle | Charge-up, full-charge requirement, automatic charging, refire delay, shots per burst, delay between shots and burst interruptibility |
| Beam firing cycle | Charge-up, charge-down, firing only at full charge, continuous or burst mode, burst duration and cooldown |
| Spread and aiming | Minimum and maximum spread, spread added per shot, recovery per second, turret turn rate, autofire accuracy bonus and extra AI targeting arc |
| Reach and travel | Base range, projectile and beam speed, projectile health, speed bonus eligibility, and applicable fade, pass-through and piercing behavior |
| Missiles and explosions | Launch speed, flight and arming times, acceleration, maneuverability, durability, range behavior, explosion radius, core radius, damage and falloff where the payload model supports them |
| Fitting and behavior | Ordnance point cost, applicable firing patterns, targeting hints and other gameplay flags. Audit mount restrictions, special launcher patterns and script-specific parameters for safe per-ID editing. |

These are the initial groups. Review additional gameplay fields discovered in modded specs against the same criteria. Cosmetic assets, sound, economy data and descriptive text are outside the proposed balance editor. Current ammo and cooldown progress belong to a particular mount. The shared editor changes the rules governing them.

### Rules for every new field

- Group related controls in the campaign and Codex forms. Show units, original and edited values, a signed change and individual field reset. Use a neutral comparison for tradeoffs such as a larger burst, a different damage type or wider spread.
- Store only changed base values per campaign. Preserve integers, decimals, switches and choices across save loads. Keep existing three-stat saves compatible. Validate the whole draft before writing and undo partial changes on failure.
- Preview the whole draft together. Recalculate firing cycle, shots per second, burst damage, average and sustained DPS, EMP, flux rates and efficiency as applicable. Refresh stock readouts on Apply and Reset. Calculated outputs should never conflict with a separately saved override.
- Prefer the installed public APIs. Check actual behavior after writing a value. A setter alone does not establish support. If a field affects another ID or a script ignores it, explain the limitation for that field and keep independent controls available.

## Campaign milestones

### 0.5 — Ammo and reload, delivered

The [editor](verification/ammo-editor.png) supports unlimited, finite and regenerating ammo. Reload time and regeneration rate are linked. The save stores the rate and batch size separately from capacity. Old damage, range and flux overrides remain valid.

**Verified** in the [private simulator](verification/ammo.log) with Thumper, Heavy Mortar, Harpoon MRM and Burst PD Laser. The Thumper regenerated 20 rounds in 2 seconds after editing and 4 seconds after Reset. Expanded Magazines increased edited capacity from 80 to 120. Tests covered empty and nearly full magazines, a non-regenerating supply and switching saves. The [reproduction guide](GUIDE.md) lists exact inputs.

### 0.6 — Charge, cooldown and burst controls, delivered with one engine limitation

[Projectile controls](verification/cycle-editor.png) cover charge-up, refire delay, charge flux, burst size, shot interval, auto-charge and interruptibility. [Beam controls](verification/cycle-beam.png) cover charge-up, charge-down, firing only at full power, mode, burst duration and cooldown. Preview and stock statistics update together.

The [simulator log](verification/cycle.log) contains 42 samples across edited, reset and continuous-mode deployments. Tests covered a single shot, linked barrels, interrupted bursts, charge flux, beam ramps, both mode conversions and 25% rate-of-fire bonuses. The [reproduction guide](GUIDE.md) includes settings and a [log checker](verification/check_cycles.py). Reloading and switching saves restored the timing edits and older ammo overrides independently.

**Open limitation.** On RC9, `setRequiresFullCharge` changes the projectile spec but ordinary Railgun mounts report false with either value. Both taps produced an identical shot. Keep that setting out of the editor until a weapon family demonstrates a working implementation. The separate beam control is available.

### 0.7 — Spread, handling, damage and travel, delivered with verification gaps

Both editors have jump buttons for [Aiming](verification/handling-aiming.png), [Payload](verification/handling-payload.png) and [Preview](verification/handling-preview.png). Controls cover all four projectile spread values, turn rate, AI accuracy and arc, damage type, EMP, impact, travel speed, speed bonuses, applicable HP and fade, pass-through and [beam piercing](verification/handling-beam.png). The editor rejects minimum spread above maximum. The catalog exposed 57 direct projectile payloads, 26 beams and 26 damageable projectile bodies.

The [36 simulator samples](verification/handling.log) covered spread buildup and recovery, active and idle turn rates, bonus mounts, reach, speed, fade, hull and EMP damage, flux, projectile durability and fighter and missile collisions. The Light Autocannon control stayed unchanged. Switching between 0.7 and 0.6 saves restored the correct overrides. The [guide](GUIDE.md) lists the settings and [log checker](verification/check_handling.py).

**Remaining simulation checks** include accuracy and extra-arc target selection, knockback, beam piercing through shots and asteroids, plasma durability and scripted on-hit effects. RC9 moving rays have no damageable HP pool. Shared or mixed piercing flags stay protected.

### 0.8 — Missiles, special payloads and fitting, delivered with limits

The [per-ID inventory](verification/payload-coverage.csv) separates 10 decorative entries, 83 ordinary projectile or beam weapons and 70 missile-based launchers. All 70 launchers have targeting range and firing flux. Of those, 25 expose direct missile damage and flight settings, 10 expose a damaging explosion, and 4 have individually owned engines and HP. The [guide](GUIDE.md#missiles-and-fitting-in-08) covers every control and the protection rules.

[Simulator measurements](verification/payload.log) covered Reaper, Typhoon, Antimatter SRM and scripted Breach SRM. Typhoon retained its stock damage, behavior and blast despite sharing Reaper's hull. The [additional falloff runs](verification/payload-falloff.log) varied edge damage and core radius separately. The [replay](verification/payload-replay.log) measured the damaging explosion's lifetime. Save switching restored each slot's settings. [Fitting checks](verification/payload-op-blocked.png) preserved all five ships' slot contents and blocked both resets when the restored cost would exceed available OP.

**Remaining coverage** includes submunition and other special damage models, the Breach armor script, independent blast EMP, missile collision and guidance rules, other AI hints, firing patterns and mount restrictions. Shared hull and engine data stay protected. Check stored ships, NPC autofit, modular hulls and refits with OP modifiers before expanding the active-fleet check. The current controls report the actual mounted acceleration and turn stats in the test log. Further tests should measure braking and turning under guidance, then repeat against modded payloads.

### 0.8.1 — Campaign and refit layout, delivered

The [map editor](verification/ui81-campaign.png) scales with the display, with a paged icon list and a live summary above the stat columns. The [refit editor](verification/ui81-refit.png) uses the full Codex detail width and the stock weapon filters. Narrow forms stack the sections. Both views keep actions visible when scrolling. The [in-game check](GUIDE.md#reproduce-the-081-ui-check) covered selection, edits in both columns, preview, Apply and Reset.

### 0.8.2 — Filtering, scrolling and text reports, delivered

[Campaign filters](verification/ui82-filters.png) support multiple choices and combine with search and Modified. The [Codex stat area](verification/ui82-wheel.png) takes wheel input independently of the list. Both editors export the current campaign’s applied overrides. The [sample](verification/ui82-example.txt) includes vanilla rows, a replaced vanilla row and a mod-only beam. See the [test steps](GUIDE.md#reproduce-the-082-checks).

### 0.9 — Campaign verification and save compatibility, delivered with limits

The [coverage table and reproduction guide](verification/CAMPAIGN-0.9.md) document what was measured. Two waves in a campaign battle compared Light Autocannon, Light Dual Autocannon, Tactical Laser, Burst PD Laser and an unchanged Light Mortar. The [checker](verification/check_battle.py) verifies individual mounts, hull loss, beam ticks, actual flux and mounted range. The [late Apply run](verification/battle90-late-apply.log) reproduced stale flux on a pre-existing ally.

[Inactive overrides](verification/ui90-missing.png) remain visible, exportable and individually removable. [Restoring a weapon definition](verification/ui90-restored.png) reactivated its saved fields. The [large catalog](verification/ui90-catalog.png) exercised 1,164 IDs, long names and 125% scaling. The editor keeps the refit loadout intact and repeats the reselect instruction because the installed API has no dedicated totals refresh.

This battle uses forced fire. See 0.12 for a separate stock autofire test.

## Live combat milestones

### 0.10 — Live Apply and Reset, delivered with limits

The [vanilla mission](verification/live010-vanilla.log) charged 40 → 93 → 40 and the [modded mission](verification/live010-modded.log) charged 58 → 93 → 58. Each returned PASS, zero stale charges and zero failures. The same code handled a late Apply on a deployed campaign ally, new reinforcements, and Reset. The [live report](verification/LIVE-0.10.md) lists the observed timing and outstanding cases.

The [RC9 adapter](src/weaponlab/MountCache.java) updates cached inputs without replacing the tracker. Native payments, ship bonuses and flux limits still apply. Cycle timing waits for an idle mount. The form labels OP as fitting only. Edits to privately cloned mounts are refused in combat. Active beam-mode conversions and mod-specific behavior still require verification.

### 0.11 — Paused-combat editor, delivered

**Space → Ctrl+Shift+E** opens the same form in flight view. A footer distinguishes campaign changes from temporary edits in missions and simulations. Closing leaves the game paused. OP edits still require the campaign map.

The [paused-combat report](verification/PAUSED-0.11.md) covers draft cancellation, repeated opening, live Apply and both resets, mission cleanup, save switching and refit simulation cleanup. The firing range now switches to a manual drill when the player commits an edit.

### 0.12 — Point defense and stock autofire, delivered

All 153 functional vanilla IDs expose Standard, PD, Dual and PD only. The [new test](verification/AUTOFIRE-0.12.md) reproduced stale target retention and checked the fix through stock AI decisions, actual shots and measured flux. Campaign, refit and paused combat read the same saved mode. The [coverage table](verification/COVERAGE-0.12.md) separates available controls from measured behavior.

### 0.13 — Barrel modes, delivered

Four patterns are available on 14 projectile weapons and 15 direct missile launchers. [Both mission runs](verification/BARRELS-0.13.md) checked individual muzzle positions, round counts, ammunition, flux, mid-burst changes and Reset. The form shows flux for a full cycle because the RC9 cost getter omits simultaneous barrels. Special launchers and weapons with unequal mount counts still need separate testing.

### 0.14 — Mod compatibility, delivered for the two sample packs

The editor indexes loaded weapon specs and source mods without a per-pack patch. The [compatibility test](verification/COMPATIBILITY-0.14.md) checked 343 editable weapons across UAF and DME. It found and reproduced eight zero-shot defaults and verified the fix. Live fire covered one gun from each pack. Custom scripts, changes to shared specs after load and additional packs remain open.

### 1.0 — Packaged release and verification

The [release report](verification/RELEASE-1.0.md) covers campaign, refit, save switching and paused simulation on Starsector 0.98.5a-RC9 and Java 17. The range passed on both baselines. All 343 editable IDs in UAF and DME passed the edit and reset check. The ZIP is reproducible and contains no game libraries or test probes.

### Remaining work toward complete field coverage

Track the [field-by-family table](verification/COVERAGE-1.0.md) and its combat evidence. All relevant gameplay stats must be editable and verified wherever applicable before claiming feature completeness. A documented blocker remains a gap. Campaign, refit and paused combat must agree on each ID's base values, preserve normal bonuses and save isolation, and honor the documented timing of each change.
