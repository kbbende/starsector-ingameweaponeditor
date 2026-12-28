# Shared Weapon Lab 1.0.0 verification

Tested on Linux in a private copy of **Starsector 0.98.5a-RC9** with the game's bundled Java 17 and a 1280 × 800 display. The [installable ZIP](../dist/SharedWeaponLab-1.0.0.zip) contains the editor and its firing-range mission. The measurement plugins live in a separate test mod. Both campaign UI tests use the release without those plugins.

## Quick check

1. Enable the editor and select **Missions → Shared Weapon Lab → Play Mission**. Leave the controls alone until the result appears. Expect `[SWL] END result=PASS shots=22 impacts=10 ranges=12 crossings=8 staleFlux=0 failures=0` in `starsector.log`.
2. In a campaign with a fitted Pulse Laser, hover the mount in refit and press **F2 → Edit weapon stats**. Set damage, range and flux to **137 / 1150 / 93** and apply. Close refit. Press **Ctrl+Shift+E**, search for `pulselaser` and check those three edited values. Use **Export edits** to see the absolute values and source.
3. Save to a fresh slot. Load the old slot and then the new one without restarting. In the new slot, start a refit simulation, cancel the opponent picker, return to flight and pause. Press **Ctrl+Shift+E** and search for the same ID. Apply **179** damage. Close the panel, end the simulation and confirm. The campaign should still show **137**. Try the reset controls in a disposable save.

## Firing range

The [standalone ZIP](release1-standalone.log), [vanilla run with measurement plugins](release1-vanilla.log) and [alternate baseline run](release1-modded.log) all passed the quick check. Each cell below gives damage per projectile, range in su and weapon flux per shot. The NPC had Integrated Targeting Unit. The control was the Light Mortar.

| Weapon and phase | Shared base and player mount | NPC mount |
|---|---|---|
| Vanilla before and after Reset | 50 / 700 / 40 | 50 / 840 / 40 |
| Alternate before and after Reset | 65 / 810 / 58 | 65 / 972 / 58 |
| Applied in either run | 137 / 1150 / 93 | 137 / 1380 / 93 |
| Light Mortar throughout | 75 / 700 / 50 | 75 / 840 / 50 |

All three runs measured actual flux, travel and impacts. All eight rounds per run observed through an edit kept their launch damage. In both instrumented runs, the same active beam changed from 100 to 180 and back to 100 damage per second. Its length changed from 1000 to 1250 and back, and measured flux per second went from 60 to 95 and back. The stock AI, barrel, ammo, spread, charge, burst and near-flux-limit checks passed on both baselines.

## Campaign and simulation

The [vanilla campaign log](release1-campaign.log) starts with two overrides from a 0.13 save. The [refit Codex](ui1-refit.png) and [map editor](ui1-map.png) agreed. The [export](release1-edits.txt) preserved the Pulse Laser's PD-only setting and Heavy Autocannon's linked barrels. Loading the two saves in turn produced **100 / 700 / 80** then **137 / 1150 / 93** for the Pulse Laser. The **Modified** count stayed at two in both, so the checker compares actual fields by ID.

The [paused simulator](ui1-paused.png) used the second save's values as its original. The combat clock advanced zero seconds with the editor open. Ending the simulation restored 137 damage after a temporary edit to 179. Reset Weapon restored the Pulse Laser to 100 damage, then Reset All cleared the Heavy Autocannon override.

## Weapon packs

The [combined mission](release1-packs.log) used UAF 0.8.4c1 and DME 1.9gHijacked with their [normal dependencies](COMPATIBILITY-0.14.md). The editor indexed 676 total IDs. All 176 editable UAF and 167 editable DME weapons passed a spec edit, readback and reset, including eight zero-shot defaults. No overrides remained. The [export](compat014-example.txt) matched the previous test byte for byte.

| Gun | Rounds per volley | Before and after Reset | Applied |
|---|---:|---|---|
| UAF Reina II/PD 30 HMG | 2 | 40 / 450 / 13 | 218 / 999 / 86 |
| DME Horn Attack Gun | 1 | 75 / 700 / 90 | 109 / 999 / 43 |

These numbers give total launched damage, mounted range and measured ship flux per **volley**. The editor used 109 damage and 43 flux per round. Only these two modded guns were fired by the probe.

The [campaign UI run](release1-packs-ui.log) used an existing 0.14 save. The [four imported edits](ui1-packs.png) produced a byte-identical [campaign report](compat014-campaign.txt). A refit edit to 142 Pulse Laser damage carried into the simulator. The [Horn's campaign range](ui1-packs-sim.png) was 973. Simulation-only edits to 179 damage and 1123 range reverted to 142 and 973 on exit. Loading the two-override save and returning to the four-override save restored the Horn's 973 and the UAF 155mm CN Class III's 927 range with its native zero-shot setting intact. Reset All restored 700 and 750 respectively.

To repeat, use the [pack staging helper](stage_compat.py) without the probe for campaign testing. Prepare a save with the [four listed changes](compat014-campaign.txt) and a second with the [two vanilla changes](release1-edits.txt). Follow the quick check using the values above. In the simulator, search for `ntkcannon` to change the Horn's range. End the simulation before switching saves.

## Reproduce the measurements

Run these commands from the repository root. Set `STARSECTOR_HOME` to the Linux game directory for builds and new measurements. The [replay](check_release.py) reads the archived logs, regenerates the weapon inventory in a temporary directory, checks it against the published CSV and checks the ZIP digest. It works without Starsector installed.

```sh
python3 verification/check_release.py
python3 lab.py test
```

For fresh measurements each play command launches a private game copy. Run the mission once and quit before the corresponding check. The checker reads the latest mission in the log. The combined run requires the [listed pack versions and dependencies](COMPATIBILITY-0.14.md).

```sh
python3 lab.py play --battle-probe
python3 verification/check_barrels.py build/playtest/starsector.log

python3 lab.py play --battle-probe --alternate-baseline
python3 verification/check_barrels.py build/playtest/starsector.log

python3 verification/stage_compat.py --probe --play
python3 verification/check_compat.py build/playtest/starsector.log
```

The two builds compared byte for byte and all 437 draft checks passed. The archive is 171,256 bytes with 64 Java 17 classes. SHA-256 is `2ccb3eff8c93bba52b558a0cc68be35ea8303c918f83b1cc044aadd9b9802a30`.

## Limits

The [field table](COVERAGE-1.0.md) covers 153 functional vanilla IDs and ten decorative entries. Direct damage editing is available on 108 IDs. The other 45 use special payloads. Some shared components and script-owned behavior remain protected. The table links earlier measurements for features outside the 1.0 runs, including the [separate allied fleet](battle010.log). Additional packs, custom firing scripts, active beam mode conversions and some physical effects still need individual tests. See [live timing](LIVE-0.10.md) for prepaid bursts and changes that wait for an idle mount. Reselect the ship in refit after flux changes to update the ship-wide total.
