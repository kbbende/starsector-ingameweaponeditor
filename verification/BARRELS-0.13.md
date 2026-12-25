# Barrel modes in 0.13.0

Tested with the packaged release on Starsector 0.98.5a-RC9 for Linux, Java 17. The installed files stayed read-only. The [vanilla run](barrel013-vanilla.log) and [fixture run](barrel013-modded.log) use the [mission probe](probe/BarrelProbe.java) in a private copy. The fixture changes the Heavy Autocannon to `ALTERNATING_BURST` and the Light Autocannon to 65 damage, 810 range and 58 flux.

## Shots on existing mounts

The probe pauses the game to apply changes through the editor's draft and session. Each lane holds one Hammerhead stationary with dissipation disabled. Each number below comes from a complete burst with enough ammunition. The probe counts unique projectiles, records their transverse launch offsets and sums their base damage at launch. It measures the ship's flux and remaining rounds separately. Damage here excludes armor, shield and hit effects.

| Heavy Autocannon, vanilla | Rounds fired | Base damage | Flux paid | DPS in preview | Muzzle offsets in launch order |
|---|---:|---:|---:|---:|---|
| Original | 3 | 300 | 240 | 214.29 | −5, 0, 5 |
| Linked | 9 | 900 | 720 | 642.86 | −5, 0, 5 repeated three times |
| Pairs | 6 | 600 | 480 | 428.57 | −5, 0, 5 repeated twice |
| By burst | 3 | 300 | 240 | 214.29 | −5, −5, −5 |
| Reset | 3 | 300 | 240 | 214.29 | 0, 5, −5 |

The modded gun used a single muzzle throughout the first burst and again after Reset. The two guns with unlimited ammo received a 90-round magazine during the three edited phases. Linked and Pairs spent exactly one round per projectile. The Light Dual Machine Gun turret fired five rounds from one side at 15 flux, ten at 30 with both barrels, then five alternating at 15. Reset restored the original one-side burst. A four-tube Swarmer launched 16 missiles at zero flux in a linked burst and consumed 16 ammo. The probe removed the missiles after counting them. This lane tested launch behavior only.

During a Heavy Machine Gun burst, the probe switched to Linked after the first shot and reset after the second firing event. The four events fired 1 + 2 + 1 + 1 rounds for 200 total base damage. RC9 had already paid 48 flux at the first event, including a 0.8 ballistic cost modifier on the 60-flux burst. That payment stayed intact. Previews and mounted derived DPS agreed across all 15 samples in both runs.

## RC9 cost discrepancy

The public `ProjectileWeaponSpecAPI.getBarrelModeString()` reads the pattern. RC9 provides its setter on the concrete weapon spec, `com.fs.starfarer.loading.specs.N.setMode`. [BarrelMode](../src/weaponlab/BarrelMode.java) handles that version-specific call. [LiveMounts](../src/weaponlab/LiveMounts.java) refreshes the firing tracker's cached cost `B.øÒ0000` even if the per-round flux field is unchanged. The engine retains control over payment and bonuses.

To reproduce the separate getter discrepancy, compare `apiCost` with `flux` in the Heavy Autocannon samples. `WeaponAPI.getFluxCostToFire()` gives 240 for all five phases. Its RC9 calculation includes burst size and charge but omits the simultaneous barrel multiplier. The ship paid 720 for Linked and 480 for Pairs. The editor uses the full burst for **Flux / cycle**. Third-party code using only that getter may underestimate the payment.

## Campaign and export

With only Shared Weapon Lab enabled, I loaded a staged campaign with an older Pulse Laser point-defense edit. I selected `heavyac`, changed **Alternate** to **Linked**, clicked **Apply**, then used **Export edits**. The [campaign view](ui013-map.png) and [preview](ui013-preview.png) show the same results as the mission. The [report](barrel013-example.txt) retains the Pulse Laser's CSV edit and records the Heavy Autocannon's `.wpn` setting and origin.

I used Save As in a new slot, loaded the [previous save](ui013-prior.png) and then [reloaded the edited save](ui013-reload.png) without restarting. The [campaign log](barrel013-ui.log) shows burst damage switching from 900 to 300 and back to 900. Clicking **Reset** on the barrel row and **Apply** restored 300 while the Pulse Laser stayed modified. The new control uses the shared form. This run exercised the campaign UI and the combat session directly. The refit and paused UI checks for the previous release remain separate.

## Repeat the combat checks

1. Run `python3 lab.py play --battle-probe` in the workspace.
2. Select **Play Starsector → Missions → Shared Weapon Lab → Play Mission**. Leave the controls alone until the range results appear, then quit.
3. Run `python3 verification/check_barrels.py build/playtest/starsector.log`. Repeat steps 1–3 with `--alternate-baseline` added to the play command.
4. To check the archived samples without opening the game, run `python3 verification/check_barrels.py`. This also checks the previous live editing, hullmod, ID isolation and stock autofire tests. Both range trials passed with 22 shots, ten impacts, eight in-flight checks and zero stale flux charges.

The [catalog](payload-coverage.csv) records eligible IDs. The 29 available weapons have direct payloads and matching turret and hardpoint barrel counts. The tests sample four weapons. They do not measure partial volleys at the end of a magazine, AI affordability decisions, custom scripts or asymmetric barrel layouts.
