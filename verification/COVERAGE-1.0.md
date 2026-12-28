# Weapon fields in 1.0.0

The [release checks](RELEASE-1.0.md) identify the tests repeated on this ZIP. Older logs document earlier measurements of individual fields.

The [installed catalog](payload-coverage.csv) lists every weapon ID. The [source log](catalog1.log) records the RC9 spec classes and field masks in a vanilla game. The table counts **editable IDs** in each family. A dash means the field does not apply. Blocked means the editor deliberately withholds a field. Counts describe the form. The last column describes the narrower set of in-game measurements.

| Field | Projectile (57) | Beam (26) | Direct missile (25) | Special launcher (45) | Evidence and limits |
|---|---:|---:|---:|---:|---|
| Targeting range, firing flux | 57 | 26 | 25 | 45 | [Autofire and beam](release1-vanilla.log), [missile shots](payload.log). Missile range and powered travel differ. |
| Damage, type, EMP, impact | 57 | 26 | 25 | Blocked | [Hit samples](handling.log), [warheads](payload.log). Impact mass was read back. Knockback, some EMP effects and scripted damage remain open. |
| Ammo supply, capacity, batch, rate, reload time | 57 | 15 | 25 | 45 | [Ammo and bonuses](ammo.log). The other 11 beams need burst mode. Reload time and rate are linked. |
| Charge-up | 57 | 26 | 25 | 45 | [Cycle samples](cycle.log), [live charging](release1-modded.log). |
| Refire, burst size and spacing, charge flux, auto-charge, interruptibility | 57 | — | 25 | 45 | [Bursts and taps](cycle.log). Projectile full-charge flag has no demonstrated effect and stays hidden. |
| Barrel mode | 14 | — | 15 | Blocked | [Live launches](BARRELS-0.13.md) on two- and three-barrel guns plus a four-tube launcher. Single barrels and unequal mount counts have no control. |
| Beam mode, charge-down, full-power gate, burst duration, cooldown | — | 26 | — | — | [Beam modes](cycle.log). Duration and cooldown require burst mode. Active conversions need more tests. |
| Minimum and maximum spread, per-shot buildup, recovery | 57 | — | 25 | 45 | [Spread recovery](handling.log). Special launcher behavior varies. |
| Turn rate, accuracy bonus, extra AI arc | 57 | 26 | 25 | 45 | [Turn speed](handling.log). Accuracy and extra arc need separate target comparisons. |
| Point defense | 57 | 26 | 25 | 45 | [Stock autofire](AUTOFIRE-0.12.md) measured on Light Assault Gun. Other AI implementations and threat prioritization remain open. |
| Projectile or beam speed | 57 | 26 | — | — | [Projectile and beam travel](handling.log). |
| Projectile HP, speed bonus eligibility | 26 HP, 57 bonus | — | — | — | [Durability](handling.log). Moving rays lack damageable HP. Plasma needs more tests. |
| Fade time | 57 | — | 25 | Blocked | [Flight samples](handling.log). |
| Pass missiles and fighters, kill condition, on-hit effect | 57 pass, 11 effects | — | — | — | [Collision samples](handling.log). Script effects need separate tests. |
| Pierce missiles, fighters, shots and asteroids | — | 26 | — | — | [Beam collisions](handling.log). Shots and asteroids still need testing. |
| Launch, flight, arming, flameout, fizzle | — | — | 25 | Blocked | [Missile timing](payload.log). |
| Top speed, acceleration, braking, turn rate and acceleration, missile HP | — | — | 4 | Blocked | [Engine and HP](payload.log). Shared components stay protected. Turning under guidance and braking remain open. |
| Blast radius, core, edge damage, duration | — | — | 10 | Blocked | [Falloff](payload-falloff.log) and [lifetime](payload-replay.log). Peak follows damage. Independent blast EMP remains blocked. |
| OP cost | 57 | 26 | 25 | 45 | [Active fleet guard](payload-op-blocked.png). Map only. Stored and modular ships and NPC autofit need more tests. |

Ten decorative entries are read-only. Special launchers include 20 scripted and 25 other special payloads. The editor keeps their independent launcher controls. Barrel geometry, other special launcher patterns, mount restrictions, other AI hints, script parameters, shared missile engines and submunition definitions remain outside the editable set. Rates, efficiency and preview timing are derived. See the [roadmap](../ROADMAP.md) for the release criterion.

Regenerate the CSV with `python3 verification/payload_coverage.py verification/catalog1.log`. To rescan installed definitions, use the [autofire test](AUTOFIRE-0.12.md) and substitute its new log path.
