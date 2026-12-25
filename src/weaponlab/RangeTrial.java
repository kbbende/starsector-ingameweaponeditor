package weaponlab;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseCombatLayeredRenderingPlugin;
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatEntityAPI;
import com.fs.starfarer.api.combat.DamageAPI;
import com.fs.starfarer.api.combat.DamagingProjectileAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.WeaponAPI;
import com.fs.starfarer.api.combat.listeners.ApplyDamageResultAPI;
import com.fs.starfarer.api.combat.listeners.DamageListener;
import com.fs.starfarer.api.combat.listeners.DamageTakenModifier;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.loading.ProjectileWeaponSpecAPI;
import com.fs.starfarer.api.mission.FleetSide;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.lwjgl.util.vector.Vector2f;
import weaponlab.WeaponEdit.Values;

/** Runs only when the firing-range mission attaches it. No spawned or synthetic rounds. */
public final class RangeTrial extends BaseEveryFrameCombatPlugin implements DamageTakenModifier, DamageListener {
    private enum Phase { BEFORE, APPLIED, RESET }
    private enum Volley { IMPACT, CONTROL_FLIGHT, SELECTED_FLIGHT, CROSS_IMPACT, DRAIN }

    private record Impact(RangeShip shooter, Phase launched, DamagingProjectileAPI round,
                          float baseDamage, float expectedHull, float range) {}

    private CombatEngineAPI engine;
    private RangeShip[] ships;
    private final Map<String, Values> baseline = new HashMap<>();
    private final Set<DamagingProjectileAPI> seen = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Flight> flights = new ArrayList<>();
    private final Map<DamagingProjectileAPI, Impact> aimedShots = new IdentityHashMap<>();
    private final Map<CombatEntityAPI, Impact> pendingHits = new IdentityHashMap<>();
    private Phase phase = Phase.BEFORE;
    private Volley volley = Volley.IMPACT;
    private float elapsed, volleyTime, lastLaunch;
    private int failures, staleFlux, shots, impacts, ranges, crossings;
    private boolean done, snapshotted, changedThisVolley;
    private static final String MANUAL = "shared_weapon_lab.range.edited";
    private float practiceLeft;

    static void edited(CombatEngineAPI engine) {
        engine.getCustomData().put(MANUAL, true);
    }

    static void log(String format, Object... args) {
        Global.getLogger(RangeTrial.class).info("[SWL] " + String.format(Locale.ROOT, format, args));
    }

    @Override public void init(CombatEngineAPI engine) {
        this.engine = engine;
        WeaponEdit.resetOtherCombat(engine);
        engine.addLayeredRenderingPlugin(new BaseCombatLayeredRenderingPlugin() {
            @Override public void cleanup() { WeaponEdit.close(engine); }
        });
    }

    @Override public void advance(float amount, List<InputEventAPI> events) {
        if (done || engine == null || engine.isPaused()) return;
        try {
            if (ships == null && !deploy()) return;
            if (engine.getCustomData().remove(MANUAL) != null) {
                if (practiceLeft == 0) engine.getListenerManager().removeListener(this);
                practiceLeft = 10;
                volleyTime = 0;
                seen.addAll(engine.getProjectiles());
                for (RangeShip rig : ships) rig.startVolley();
                engine.getCombatUI().addMessage(0, "Manual range test. 10 seconds remaining. Pause to edit again.");
            }
            if (practiceLeft > 0) {
                practice(amount);
                return;
            }
            if (engine.isCombatOver()) {
                fail("combat ended before all measurements");
                finish();
                return;
            }
            elapsed += amount;
            volleyTime += amount;
            for (RangeShip rig : ships) rig.aim(isImpactVolley());
            if (!snapshotted && volleyTime >= 0.45f) {
                snapshot();
                snapshotted = true;
            }
            observeLaunches();
            for (int i = flights.size() - 1; i >= 0; i--) {
                if (flights.get(i).sample()) flights.remove(i);
            }
            if (volley == Volley.DRAIN) {
                if (flights.isEmpty()) finish();
            } else if (ships[0].fired && ships[1].fired && elapsed - lastLaunch >= 0.07f) {
                if (volley == Volley.CROSS_IMPACT && !changedThisVolley) {
                    changeWhilePaused();
                    changedThisVolley = true;
                }
                if (!isImpactVolley() || (ships[0].hit && ships[1].hit)) completeVolley();
            } else if (volleyTime > 0.5f) {
                for (RangeShip rig : ships) {
                    if (!rig.fired) rig.request(gun(rig));
                }
            }
            if (!done && volleyTime > 9f) {
                fail("timeout volley=" + volley + " playerFired=" + ships[0].fired + " npcFired=" + ships[1].fired);
                finish();
            }
        } catch (RuntimeException problem) {
            fail(problem.toString());
            Global.getLogger(RangeTrial.class).error("[SWL] Trial exception", problem);
            finish();
        }
    }

    // A user edit takes over from the scripted test. Never overwrite it on the next volley.
    private void practice(float amount) {
        practiceLeft -= amount;
        if (practiceLeft <= 0 || engine.isCombatOver()) {
            done = true;
            engine.setDoNotEndCombat(false);
            engine.endCombat(1f, FleetSide.PLAYER);
            log("PRACTICE complete");
            return;
        }
        volleyTime += amount;
        for (RangeShip rig : ships) rig.aim(false);
        for (var round : engine.getProjectiles()) {
            if (!seen.add(round)) continue;
            for (RangeShip rig : ships) {
                if (round.getWeapon() != rig.selected || !rig.ordered || rig.fired) continue;
                rig.fired = true;
                float flux = rig.ship.getFluxTracker().getCurrFlux() - rig.fluxBefore;
                String result = String.format(Locale.ROOT, "%s   damage %.2f   range %.2f   flux %.2f",
                        rig.side, round.getBaseDamageAmount(), rig.selected.getRange(), flux);
                log("PRACTICE %s", result);
                engine.getCombatUI().addMessage(0, result);
            }
        }
        if (volleyTime > 1.5f && ships[0].fired && ships[1].fired) {
            for (RangeShip rig : ships) rig.startVolley();
            volleyTime = 0;
        }
        if (volleyTime > .25f) {
            for (RangeShip rig : ships) if (!rig.fired) rig.request(rig.selected);
        }
    }

    private boolean deploy() {
        ShipAPI player = engine.getPlayerShip(), enemy = null;
        if (player == null || !player.isAlive() || !"hammerhead".equals(player.getHullSpec().getHullId())) return false;
        for (ShipAPI candidate : engine.getShips()) {
            if (candidate.getOwner() == 1 && candidate.isAlive() && "hammerhead".equals(candidate.getHullSpec().getHullId())) {
                enemy = candidate;
                break;
            }
        }
        if (enemy == null) return false;
        log("START game=%s mission=%s player=%s npc=%s", Global.getSettings().getVersionString(),
                engine.getMissionId(), player.getName(), enemy.getName());
        ships = new RangeShip[] {new RangeShip(player, false), new RangeShip(enemy, true)};
        for (String id : List.of(WeaponEdit.SELECTED, WeaponEdit.CONTROL)) baseline.put(id, Values.read(WeaponEdit.spec(id)));
        engine.setDoNotEndCombat(true);
        engine.getListenerManager().addListener(this);
        for (RangeShip rig : ships) {
            if (rig.ship.getVariant().hasHullMod("targetingunit") != rig.npc) fail("unexpected hullmods on " + rig.side);
            rig.startVolley();
        }
        return true;
    }

    private WeaponAPI gun(RangeShip rig) {
        return volley == Volley.CONTROL_FLIGHT ? rig.control : rig.selected;
    }

    private boolean isImpactVolley() {
        return volley == Volley.IMPACT || volley == Volley.CROSS_IMPACT;
    }

    private Values expected(String id) {
        return phase == Phase.APPLIED && id.equals(WeaponEdit.SELECTED) ? WeaponEdit.EDIT : baseline.get(id);
    }

    private void snapshot() {
        for (String id : List.of(WeaponEdit.SELECTED, WeaponEdit.CONTROL)) {
            ProjectileWeaponSpecAPI shared = WeaponEdit.spec(id);
            Values now = Values.read(shared), want = expected(id);
            var rates = shared.getDerivedStats();
            log("BASE phase=%s id=%s damage=%.2f range=%.2f projectileRange=%.2f flux=%.2f derivedDamage=%.2f dps=%.2f fluxPerSecond=%.2f fluxPerDamage=%.4f",
                    phase, id, now.damage(), now.range(), now.projectileRange(), now.flux(), rates.getDamagePerShot(),
                    rates.getDps(), rates.getFluxPerSecond(), rates.getFluxPerDam());
            if (!now.equals(want)) fail("base " + id + " expected=" + want + " actual=" + now);
            // Both test weapons are single-barrel, one shot per cycle, with no charge-up cost.
            check(id + "/derivedDamage", rates.getDamagePerShot(), want.damage(), 0.01f);
            check(id + "/dps", rates.getDps(), want.damage() * rates.getRoF(), 0.01f);
            check(id + "/fluxPerSecond", rates.getFluxPerSecond(), want.flux() * rates.getRoF(), 0.01f);
            if (want.damage() > 0f) check(id + "/fluxPerDamage", rates.getFluxPerDam(), want.flux() / want.damage(), 0.0001f);
            for (RangeShip rig : ships) {
                WeaponAPI gun = id.equals(WeaponEdit.SELECTED) ? rig.selected : rig.control;
                float damageMult = rig.ship.getMutableStats().getBallisticWeaponDamageMult().getModifiedValue();
                float nominal = gun.getDamage().getDamage() * damageMult;
                log("MOUNT phase=%s side=%s id=%s itu=%s sharedSpec=%s damage=%.2f damageMult=%.3f range=%.2f flux=%.2f",
                        phase, rig.side, id, rig.ship.getVariant().hasHullMod("targetingunit"), gun.getSpec() == shared,
                        nominal, damageMult, gun.getRange(), gun.getFluxCostToFire());
                check(rig.side + "/" + id + "/mountedDamage", nominal, want.damage() * damageMult, 0.05f);
                check(rig.side + "/" + id + "/mountedRange", gun.getRange(), want.range() * (rig.npc ? 1.2f : 1f), 0.1f);
                check(rig.side + "/" + id + "/mountedFlux", gun.getFluxCostToFire(),
                        rig.ship.getMutableStats().getBallisticWeaponFluxCostMod().computeEffective(want.flux()), 0.05f);
                if (phase == Phase.BEFORE && gun == rig.selected) rig.originalFluxCost = gun.getFluxCostToFire();
            }
        }
    }

    private void observeLaunches() {
        for (DamagingProjectileAPI round : engine.getProjectiles()) {
            if (!seen.add(round)) continue;
            for (RangeShip rig : ships) {
                WeaponAPI mount = round.getWeapon();
                if (mount == null || (mount != rig.selected && mount != rig.control)) continue;
                if (!rig.ordered || rig.fired || mount != gun(rig) || volley == Volley.DRAIN) {
                    fail("unexpected launch from " + rig.side + "/" + mount.getId());
                    continue;
                }
                rig.fired = true;
                lastLaunch = elapsed;
                shots++;
                float flux = rig.ship.getFluxTracker().getCurrFlux() - rig.fluxBefore;
                float expectedFlux = mount.getFluxCostToFire();
                log("SHOT phase=%s volley=%s side=%s id=%s baseDamage=%.2f damage=%.2f fluxBefore=%.2f fluxAfter=%.2f fluxDelta=%.2f getterFlux=%.2f",
                        phase, volley, rig.side, mount.getId(), round.getBaseDamageAmount(), round.getDamageAmount(),
                        rig.fluxBefore, rig.ship.getFluxTracker().getCurrFlux(), flux, expectedFlux);
                check(rig.side + "/" + mount.getId() + "/launchDamage", round.getBaseDamageAmount(), expected(mount.getId()).damage(), 0.05f);
                if (phase == Phase.APPLIED && mount == rig.selected && Math.abs(flux - expectedFlux) > 0.1f
                        && Math.abs(flux - rig.originalFluxCost) <= 0.1f) {
                    staleFlux++;
                    log("STALE field=chargedFlux phase=%s side=%s id=%s spec=%.2f getter=%.2f measured=%.2f preApply=%.2f",
                            phase, rig.side, mount.getId(), WeaponEdit.spec(mount.getId()).getEnergyPerShot(), expectedFlux, flux, rig.originalFluxCost);
                } else {
                    check(rig.side + "/" + mount.getId() + "/chargedFlux", flux, expectedFlux, 0.1f);
                }
                if (isImpactVolley()) {
                    float expectedHull = expected(mount.getId()).damage()
                            * rig.ship.getMutableStats().getBallisticWeaponDamageMult().getModifiedValue();
                    aimedShots.put(round, new Impact(rig, phase, round, round.getBaseDamageAmount(), expectedHull, mount.getRange()));
                } else {
                    flights.add(new Flight(round, rig));
                }
            }
        }
    }

    private void completeVolley() {
        switch (volley) {
            case IMPACT, CROSS_IMPACT -> {
                for (RangeShip rig : ships) {
                    float hpLost = rig.hullBefore - rig.ship.getHitpoints();
                    log("HULL phase=%s target=%s hpLost=%.2f", phase, rig.side, hpLost);
                    check(rig.side + "/hullHpLost", hpLost, rig.expectedHullLoss, 0.15f);
                }
                volley = volley == Volley.CROSS_IMPACT ? Volley.IMPACT : Volley.CONTROL_FLIGHT;
            }
            case CONTROL_FLIGHT -> volley = Volley.SELECTED_FLIGHT;
            case SELECTED_FLIGHT -> volley = phase == Phase.RESET ? Volley.DRAIN : Volley.CROSS_IMPACT;
            default -> throw new IllegalStateException("Unexpected volley " + volley);
        }
        volleyTime = 0f;
        changedThisVolley = false;
        for (RangeShip rig : ships) rig.startVolley();
    }

    private void changeWhilePaused() {
        Phase old = phase;
        engine.setPaused(true);
        try {
            log("CHANGE from=%s action=%s paused=%s deployed=%s", old, old == Phase.BEFORE ? "Apply" : "Reset",
                    engine.isPaused(), engine.isEntityInPlay(ships[0].ship) && engine.isEntityInPlay(ships[1].ship));
            if (old == Phase.BEFORE) {
                WeaponEdit.apply(engine, WeaponEdit.SELECTED, WeaponEdit.EDIT);
                phase = Phase.APPLIED;
            } else {
                WeaponEdit.reset(engine);
                phase = Phase.RESET;
            }
            snapshot();
            for (Flight f : flights) {
                if (f.phaseAtLaunch != old || f.round.getWeapon() != f.rig.selected) continue;
                checkAirborne("range", old, f.rig, f.round, f.damage, f.range);
            }
            for (Impact hit : aimedShots.values()) {
                checkAirborne("impact", old, hit.shooter, hit.round, hit.baseDamage, hit.range);
            }
        } finally {
            engine.setPaused(false);
        }
    }

    private void checkAirborne(String purpose, Phase old, RangeShip rig, DamagingProjectileAPI round, float damage, float range) {
        crossings++;
        log("AIRBORNE from=%s to=%s side=%s test=%s active=%s launch=%.2f now=%.2f launchRange=%.2f",
                old, phase, rig.side, purpose, engine.isEntityInPlay(round), damage, round.getBaseDamageAmount(), range);
        if (!engine.isEntityInPlay(round) || round.isFading()) fail("round missing at edit");
        check(rig.side + "/airborneDamage", round.getBaseDamageAmount(), damage, 0.05f);
    }

    private final class Flight {
        final DamagingProjectileAPI round;
        final RangeShip rig;
        final Phase phaseAtLaunch = phase;
        final float damage, range;
        final Vector2f origin;
        float lastBright;

        Flight(DamagingProjectileAPI round, RangeShip rig) {
            this.round = round;
            this.rig = rig;
            origin = new Vector2f(round.getSpawnLocation());
            damage = round.getBaseDamageAmount();
            range = round.getWeapon().getRange();
        }

        boolean sample() {
            String id = round.getWeapon().getId();
            if (!engine.isEntityInPlay(round) || round.didDamage()) {
                fail("flight lost before fade: " + phaseAtLaunch + "/" + rig.side + "/" + id + " lastBright=" + lastBright);
                return true;
            }
            float distance = Vector2f.sub(round.getLocation(), origin, null).length();
            if (!round.isFading()) {
                lastBright = distance;
                return false;
            }
            ranges++;
            log("FLIGHT launchPhase=%s now=%s side=%s id=%s lastBright=%.2f firstFade=%.2f launchRange=%.2f launchDamage=%.2f",
                    phaseAtLaunch, phase, rig.side, id, lastBright, distance, range, damage);
            check(rig.side + "/" + id + "/flightDamageAtFade", round.getBaseDamageAmount(), damage, 0.05f);
            // Flight cutoff is sampled once per frame. Allow one projectile length at either edge.
            if (range < lastBright - 25f || range > distance + 25f) fail("physicalRange " + phaseAtLaunch + "/" + rig.side + "/" + id
                    + " expected=" + range + " lastBright=" + lastBright + " firstFade=" + distance);
            return true;
        }
    }

    @Override public String modifyDamageTaken(Object param, CombatEntityAPI target, DamageAPI damage,
                                               Vector2f point, boolean shieldHit) {
        Impact hit = aimedShots.get(param);
        if (hit != null && target == ships[hit.shooter.npc ? 0 : 1].ship) {
            pendingHits.put(target, hit);
            log("PACKET launchPhase=%s now=%s side=%s id=%s damage=%.2f shield=%s", hit.launched, phase,
                    hit.shooter.side, hit.shooter.selected.getId(), damage.getDamage(), shieldHit);
        }
        return null;
    }

    @Override public void reportDamageApplied(Object source, CombatEntityAPI target, ApplyDamageResultAPI result) {
        Impact hit = pendingHits.remove(target);
        if (hit == null) return;
        RangeShip shooter = hit.shooter;
        aimedShots.remove(hit.round);
        ships[shooter.npc ? 0 : 1].expectedHullLoss = hit.expectedHull;
        impacts++;
        shooter.hit = true;
        log("HIT launchPhase=%s now=%s side=%s id=%s armor=%.2f hull=%.2f shield=%.2f",
                hit.launched, phase, shooter.side, shooter.selected.getId(), result.getTotalDamageToArmor(),
                result.getDamageToHull(), result.getDamageToShields());
        check(shooter.side + "/impactHullDamage", result.getDamageToHull(), hit.expectedHull, 0.1f);
    }

    private void check(String field, float actual, float want, float tolerance) {
        if (!(Math.abs(actual - want) <= tolerance)) fail(field + " expected=" + want + " actual=" + actual);
    }

    private void fail(String message) {
        failures++;
        log("FAIL phase=%s %s", phase, message);
    }

    private void finish() {
        if (done) return;
        done = true;
        WeaponEdit.reset(engine);
        engine.getListenerManager().removeListener(this);
        if (shots != 22 || ranges != 12 || impacts != 10 || crossings != 8) {
            fail("incomplete observations (expected shots=22 ranges=12 impacts=10 crossings=8)");
        }
        String result = failures > 0 ? "FAIL" : staleFlux > 0 ? "STALE_FLUX" : "PASS";
        log("END result=%s shots=%d impacts=%d ranges=%d crossings=%d staleFlux=%d failures=%d",
                result, shots, impacts, ranges, crossings, staleFlux, failures);
        engine.getCombatUI().addMessage(0, "Shared Weapon Lab: " + result + ". Measurements in starsector.log [SWL].");
        engine.setDoNotEndCombat(false);
        engine.endCombat(1f, FleetSide.PLAYER);
    }
}
