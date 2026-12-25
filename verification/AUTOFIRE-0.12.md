# Stock autofire in 0.12.0

Tested with the Linux Starsector 0.98.5a-RC9 installation and its bundled Java 17 runtime. The [private probe](probe/AutofireProbe.java) adds a stationary Hammerhead with a Light Assault Gun and a target ship 1,050 units away in the range mission. Only this lane uses the native weapon group's autofire. Ship AI, movement and flux dissipation are disabled. The gun receives no force-fire commands. The probe counts real projectiles, frames tracking each target, AI firing decisions and measured ship flux.

## Measured effects

Each phase lasts about 1.02 combat seconds. [Vanilla](ai012-vanilla.log) and [fixture](ai012-modded.log) change the Light Autocannon baseline in the other lane from 50 / 700 / 40 to 65 / 810 / 58. The Light Assault Gun starts at 700 range in both runs.

| Phase | Setting and target | Vanilla shots | Fixture shots |
|---|---|---:|---:|
| 0 | Standard, 700 range, distant ship | 0 | 0 |
| 1 | Standard, 1,350 range, ship | 4 | 4 |
| 2 | PD only, same range, ship alone | 0 | 0 |
| 3 | PD only, ship plus incoming Reaper | 4 at missile | 4 at missile |
| 4 | PD, ship alone | 4 | 4 |
| 5 | Dual, ship alone | 5 | 4 |
| 6 | Standard, ship alone | 4 | 4 |
| 7 | Reset to 700 range, distant ship | 0 | 0 |

All shots cost 30 flux. The group stayed enabled. Several frames of timing variation can change the number of shots. The checker verifies actual targets, firing, measured flux and the absence of shots where the gun should hold fire. This test establishes stock Light Assault Gun behavior. It does not measure the relative priority of competing targets for Dual versus PD, strategic ship AI, nor modded AI plugins.

## Two stale-target cases

RC9's `getAIHints()` exposes the live set. Switching an already firing gun to `PD_ONLY` updated `WeaponAPI.hasAIHint`, but [the first test](ai012-before.log) still tracked the ship for 87 frames and fired six rounds. After fixing that transition, [shortening range](ai012-range-before.log) left the distant target selected for another 15 frames and allowed one shot past the restored range.

To reproduce the original behavior in a private test build, omit the `ai::forceOff` action in [LiveMounts](../src/weaponlab/LiveMounts.java) and run the test below. Observe phases 2 and 7. Exact timings vary. The fix calls the API's `AutofireAIPlugin.forceOff()` once per affected stock weapon when targeting mode changes or range shrinks. It keeps the group enabled, preserves custom plugins and leaves shots already launched alone. Previously queued bursts can finish according to their firing cycle.

## Reproduce

1. Run `python3 lab.py play --battle-probe` and choose **Missions → Shared Weapon Lab → Play Mission**. Let the automatic test finish without manual edits.
2. Run `python3 verification/check_autofire.py build/playtest/starsector.log`. Repeat with `--alternate-baseline` added to the play command.
3. For the archived results, run `python3 verification/check_autofire.py` without arguments. The script also checks the [0.10](LIVE-0.10.md) firing-cost, beam, ammo and timing regressions.

## Campaign and refit

In the disposable Wolf campaign, I searched for `pulselaser`, cycled Standard → PD → Dual → PD only, applied, exported and saved to an empty slot. The [map](ui012-map.png) and [refit Codex](ui012-refit.png) agreed. The [export](ai012-example.txt) identifies the vanilla CSV hints to replace. The save contained a single numeric field, `pointDefense=3`. I reset only this row in refit and applied, then switched between the older campaign and this saved slot.

[Paused campaign](ui012-paused.png) showed the saved PD only setting on the deployed Wolf. Reset Weapon restored Standard. The [fixture log](ai012-ui.log) includes the return from battle with zero overrides. With [only the release mod enabled](ai012-release.log), I loaded the saved mode again, checked the refit link and temporarily changed the Pulse Laser to Standard in the simulator. Returning to the [map](ui012-return.png) restored PD only. Loading the older slot restored Standard and its Light Autocannon edit. Loading the new slot again restored PD only. These checks used private saves and left the installed game untouched.

To repeat this sequence, start with a disposable campaign and a fitted Pulse Laser. Use the map shortcut **Ctrl+Shift+E**, search for `pulselaser`, apply PD only and save to a new slot. In refit, hover the gun, press **F2** and open **Edit weapon stats**. Check the row and its reset. Switch saves and return. For the private campaign encounter use the [0.11 instructions](PAUSED-0.11.md) and substitute the Pulse Laser for the Light Autocannon. The simulator check also works without the test mod.
