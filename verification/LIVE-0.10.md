# Live weapon changes in 0.10.0

Tested with the unmodified Starsector 0.98.5a-RC9 engine and its Java 17 runtime in a separate playtest directory. The regular editor still opens on the map or from refit. This milestone exercises the combat code through the automatic firing range and test-only controls. It adds no player-facing combat shortcut.

## Reproduce the measurements

1. Run `python3 lab.py play --battle-probe` and select **Play Starsector → Missions → Shared Weapon Lab → Play Mission**. Let the test fly both ships until the result appears. Quit, then run `python3 verification/check_live.py build/playtest/starsector.log`.
2. Run `python3 lab.py play --battle-probe --alternate-baseline`. Repeat the mission and checker. The enabled data fixture changes Light Autocannon to 65 damage, 810 range and 58 flux.
3. For the campaign test, use that second configuration and a disposable campaign with the [five test IDs](CAMPAIGN-0.9.md) unedited. On the map press **Ctrl+Shift+L**, deploy the flagship, press **Tab** to close the command view, and let 15 seconds of combat pass. Exit without saving. Run `python3 verification/check_battle.py --late build/playtest/starsector.log`. The probe creates fleets, overrides weapons and directs the ships.
4. To check the archived runs without launching the game, run `python3 verification/check_live.py` and `python3 verification/check_battle.py --late`.

The release ZIP contains the original automatic mission. Its summary is tagged `[SWL] END`. The extra lanes tagged `[SWL-10]` and the campaign controls tagged `[SWL-90]` are only installed in the private copy by the probe option.

## Results and timing

[Vanilla run](live010-vanilla.log) · [Modded baseline](live010-modded.log) · [Campaign run](battle010.log) · [Live probe](probe/LiveProbe.java)

| Test | Observation |
|---|---|
| Light Autocannon | Both already-deployed mounts paid 40 → 93 → 40 or 58 → 93 → 58. Each run checked 22 shots, 10 impacts, 12 ranges and 8 airborne rounds. The NPC's ITU increased 1,150 range to 1,380. Light Mortar stayed at 75 damage and 50 flux. |
| Separate allied fleet | The probe confirmed that the same allied fleet member had deployed before the late change. Its two mounts each dealt 137 and spent 93. The old [0.9 reproduction](battle90-late-apply.log) charged 58. Fresh reinforcements, skill bonuses and the second wave after Reset are checked separately. |
| Tactical Laser | One uninterrupted ray changed from 100 to 180 and back to 100 base DPS. The first subsequent full-strength hull ticks were about 10.3, 18.54 and 10.3. Flux per second measured 60 → 95 → 60. A second beam fired into empty space and reached 1,000 → 1,250 → 1,000 su. |
| Light Dual Autocannon | Apply after round one left the first burst at two shots. The second projectile dealt 95 base damage. That burst had already paid 80 flux. The next burst fired three rounds at 0.2 s spacing and cost 195. Reset restored two rounds at 0.1 s spacing for 80. The edited recovery slope measured 4°/s. |
| Railgun | Apply partway through the 0.6 s charge preserved the release time. Its projectile used 113 damage and 107 flux. The next charge took 0.3 s and the reset charge took 0.6 s. Exactly three projectiles launched. |
| Arbalest | A 230-flux edit with a 0.8 cost modifier blocked fire with 160 capacity free. With 220 free the shot spent 184 without overloading. No post-shot flux correction was used. |
| Burst PD Laser | With two rounds and 40% reload progress the capacity rose from 4 to 8. The new two-round batch arrived about 0.6 s later. Lowering capacity to 3 clamped the four rounds to 3. Reset to capacity 4 retained 3. A 50% bonus made a base capacity of 6 hold up to 9. |

## Boundaries

* Apply and Reset write the ID's spec and the mounted caches. RC9 charges a non-interruptible burst up front. Projectile damage changes on the next launch. Flux changes on the next native charge. An existing payment is left intact. Projectiles already launched keep their launch damage and range in the tested cases.
* The [RC9 adapter](../src/weaponlab/MountCache.java) uses Java 17 field handles for the private tracker inputs that lack API setters. It resolves the fields before committing changes. The engine still applies bonuses and decides whether firing is affordable. A mount using a separate cloned spec rejects the live change. Edit it outside combat. Recheck the adapter for other engine versions.
* Timing changes wait until the current charge, burst and cooldown end and the mount becomes idle. A held beam or continuously firing weapon may require trigger release. A newer timing edit replaces a queued one. Spread inputs change without clearing accumulated recoil. An ammo edit retains the held rounds up to capacity and preserves fractional progress while reloading. The game clears progress when full or regeneration is disabled.
* OP affects fitting only. Edit costs on the campaign map. The forced-fire tests do not establish AI targeting behavior, changes to in-flight missiles, every beam-mode transition, special scripted effects or compatibility with third-party firing logic.
* During an initial campaign run an enemy target lost an extra 65 hull. The retest suppressed fire from ships outside the measured lanes and passed all 40 checks. The extra hit's source was not identified.
