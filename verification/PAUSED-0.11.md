# Paused combat in 0.11.0

Tested on the Linux Starsector 0.98.5a-RC9 installation with its Java 17 runtime, in an isolated 1280 × 800 display. The staged game used disposable saves. The release includes the range mission. Only the private test mod provides the campaign encounter shortcuts.

## Two-ship check

1. Start **Missions → Shared Weapon Lab**. After deployment, pause with **Space**, then press **Ctrl+Shift+E** in flight view.
2. Search for `lightac`. If the automatic demonstration already edited the gun, click **Reset Weapon**. Set damage to **137**, range to **1150**, flux to **93** and click **Apply**.
3. Choose **Done**. Press **Space** and watch the combat messages. Pause again within ten seconds, reopen and click **Reset Weapon** or **Reset All → Restore all**. Resume.
4. Apply another change and let the mission end. Click **Continue**. Check the last `[SWL-CAM] LEAVE` line in `starsector.log`.

The [range log](paused011-range.log) shows five openings with zero combat seconds elapsed inside the panel. I cancelled the bulk confirmation, reset one weapon, discarded an uncommitted draft, searched, typed all three values, applied, reopened and confirmed a bulk reset. The last change, 188 damage, was left applied at exit. Cleanup restored 50. [View the editor](ui011-range.png).

| Light Autocannon | Launch damage | Player range | NPC range | Flux paid per ship |
|---|---:|---:|---:|---:|
| Original | 50 | 700 | 840 | 40 |
| Apply | 137 | 1,150 | 1,380 | 93 |
| Reset | 50 | 700 | 840 | 40 |

The manual drill reads projectile base damage at launch, the actual mount's range and ship flux delta with dissipation disabled. The NPC has Integrated Targeting Unit. Results above cover ordinary single-shot settings. Burst and charge payments can span multiple frames. Leave the editor closed during the automatic test to measure projectile travel, hull damage, the unchanged Light Mortar and rounds spanning an edit.

The [automatic run with only the packaged mod](paused011-release.log) passed with 22 shots, 10 impacts, 12 range measurements and eight rounds observed across changes. There were zero stale flux charges and zero failures. The manual range screenshots and log came from the development build before the final unsupported-tracker guard. The campaign, save, simulation and automatic results use the packaged build.

## Save and simulation check

The [campaign screenshot](ui011-campaign.png) and [campaign log](paused011-campaign.log) use a fixture that changes the Light Autocannon to 65 damage, 810 range and 58 flux. The [simulation log](paused011-sim.log) follows the edited save.

1. Stage with `python3 lab.py stage --battle-probe --alternate-baseline`. Launch only the staged game with a disposable test campaign, with no existing edits to this gun. Use **Ctrl+Shift+J** on the map for the private encounter. Deploy, press **Tab** to return to flight, then **Space** to pause. The deployment pause prompt can linger briefly while combat is advancing.
2. Open **Ctrl+Shift+E**, search for `lightac`, apply 137 / 1150 / 93. Try **Tab**, **U**, **2** and **Space**. The panel should stay open, with no command screen or unpause. Click **Done** and reopen. Type 111 damage without applying. Click **Done** and end the test battle with **Ctrl+Shift+K**. The probe should report 137 and one modified ID.
3. **Save As** to an empty slot. Load the original slot, then the new one in the same process. Look for `[SWL-90] LOAD` with zero overrides and 65 damage, followed by one override and 137 damage.
4. Open **Refit → Run simulation**. Cancel the opponent picker, return to flight and pause. Open the editor again. Original damage should be 137. Apply 179, click Done, then use **Esc → End Simulation**. Check for `[SWL-CAM] LEAVE` restoring 137, 1150 and 93.

The private encounter uses a temporary opponent, and the game sends the battle result to a test interaction dialog. During development, starting a battle directly from the map without the dialog left a pending result that caused RC9 to fail on exit from the next simulation. The harness now receives the result before returning to the map. The release contains neither the harness nor its battle shortcuts.

## Implementation and limits

[CombatEditor](../src/weaponlab/CombatEditor.java) uses the combat plugin's pre-control input hook, a native custom panel and the screen panel. RC9 draws targeting readouts above the screen panel. Its engine-specific `CombatState.setShowingCodex` flag suppresses those readouts and raw ship controls until dismissal. Recheck that call and the [mount adapter](../src/weaponlab/MountCache.java) when changing game versions.

The HUD, deployment and refit checks used the installed Linux build and normal key bindings. No exhaustive conflict test with other combat UI plugins was performed. OP changes remain map-only. Timing changes on a busy weapon can wait until idle. See the [live measurements](LIVE-0.10.md) for stat-specific limits.

Run `python3 verification/check_paused.py` to validate the recorded log excerpts. Run `python3 lab.py test` to rebuild and execute the Java checks.
