package weaponlab;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.combat.listeners.ApplyDamageResultAPI;
import com.fs.starfarer.api.combat.listeners.DamageListener;
import com.fs.starfarer.api.combat.listeners.DamageTakenModifier;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.input.InputEventAPI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.apache.log4j.Logger;
import org.lwjgl.util.vector.Vector2f;

/** Refit simulator only. Every measured projectile and ray comes from an actual mounted weapon. */
public final class HandlingProbe extends BaseEveryFrameCombatPlugin implements DamageListener, DamageTakenModifier {
    private static final Logger LOG = Global.getLogger(HandlingProbe.class);
    private final List<Trial> trials = new ArrayList<>();
    private float elapsed, start;
    private boolean done;

    @Override public void advance(float amount, List<InputEventAPI> events) {
        CombatEngineAPI engine = Global.getCombatEngine();
        if (done || engine == null || !engine.isInCampaignSim() || engine.isPaused()
                || engine.getPlayerShip() == null) return;
        elapsed += amount;
        if (elapsed < .4f) return;
        if (trials.isEmpty()) {
            LOG.info("[SWL-HANDLING] START");
            // Clear the private test lanes so a random rock cannot intercept the first shot.
            for (CombatEntityAPI rock : new ArrayList<>(engine.getAsteroids()))
                if (Math.abs(rock.getLocation().x + 2700) < 1500) engine.removeEntity(rock);
            engine.getListenerManager().addListener(this);
            for (String id : List.of("heavymortar", "taclaser", "lightac")) {
                var spec = Global.getSettings().getWeaponSpec(id);
                LOG.info("[SWL-HANDLING] BASE id=" + id + " " + CampaignWeapons.Entry.read(spec)
                        + " " + Handling.read(spec, true, true) + " " + WeaponRates.snapshot(spec));
                add(engine, id, "flight");
                if (!id.equals("lightac")) {
                    add(engine, id, "hit");
                    add(engine, id, "fighter");
                    add(engine, id, "missile");
                    add(engine, id, "track");
                }
            }
            add(engine, "heavymortar", "bonus");
            start = elapsed + 1.1f;
        }
        float t = elapsed - start;
        for (Trial trial : trials) trial.advance(engine, t);
        if (t >= 9f) {
            for (Trial trial : trials) trial.report();
            LOG.info("[SWL-HANDLING] END");
            done = true;
        }
    }

    @Override public String modifyDamageTaken(Object param, CombatEntityAPI target, DamageAPI damage,
                                               Vector2f point, boolean shieldHit) {
        WeaponAPI weapon = param instanceof DamagingProjectileAPI p ? p.getWeapon()
                : param instanceof BeamAPI beam ? beam.getWeapon() : null;
        for (Trial trial : trials) if (trial.target == target)
            trial.pendingHit = trial.gun == weapon && elapsed >= start;
        return null;
    }

    @Override public void reportDamageApplied(Object source, CombatEntityAPI target, ApplyDamageResultAPI result) {
        for (Trial trial : trials) {
            if (target == trial.blocker) trial.blocked += result.getDamageToHull() + result.getTotalDamageToArmor();
            if (target != trial.target || !trial.pendingHit) continue;
            trial.pendingHit = false;
            if (result.getDamageToHull() == 0 && result.getEmpDamage() == 0) continue;
            trial.hits++;
            trial.hull += result.getDamageToHull();
            trial.emp += result.getEmpDamage();
            if (result.getDamageToHull() > 0) trial.type = result.getType();
            if (trial.hits == 1) trial.firstHit = elapsed - start;
        }
    }

    private void add(CombatEngineAPI engine, String id, String test) {
        float x = -3200, y = (trials.size() - 5.5f) * 505;
        boolean beam = id.equals("taclaser");
        FleetMemberAPI member = Global.getFactory().createFleetMember(FleetMemberType.SHIP,
                beam ? "wolf_CS" : "enforcer_CS");
        ShipVariantAPI variant = member.getVariant().clone();
        variant.clearWeapons();
        variant.removeMod("advancedoptics");
        variant.addWeapon(beam ? "WS 001" : "WS 003", id);
        variant.autoGenerateWeaponGroups();
        member.setVariant(variant, false, false);
        member.getRepairTracker().setCR(.7f);
        member.getCrewComposition().setCrew(member.getNeededCrew());
        ShipAPI ship = engine.getFleetManager(0).spawnFleetMember(member, new Vector2f(x, y), 0, 0);
        prepare(ship);
        if (test.equals("bonus")) {
            ship.getMutableStats().getBallisticRoFMult().modifyMult("swl_handling", 1.25f);
            ship.getMutableStats().getProjectileSpeedMult().modifyMult("swl_handling", 1.25f);
        }
        ShipAPI target = null, blocker = null;
        if (test.equals("hit") || test.equals("fighter") || test.equals("missile")) {
            target = engine.getFleetManager(1).spawnShipOrWing("swl_range_ship", new Vector2f(x + 420, y), 180);
            prepare(target);
            target.getMutableStats().getMinArmorFraction().modifyMult("swl_handling", 0);
            ArmorGridAPI armor = target.getArmorGrid();
            for (int i = 0; i < armor.getGrid().length; i++)
                for (int k = 0; k < armor.getGrid()[i].length; k++) armor.setArmorValue(i, k, 0);
            target.syncWithArmorGridState();
            if (test.equals("fighter")) {
                blocker = engine.getFleetManager(1).spawnShipOrWing("broadsword_wing", new Vector2f(x + 190, y), 180);
                for (ShipAPI fighter : new ArrayList<>(blocker.getWing().getWingMembers())) {
                    if (fighter != blocker) engine.removeEntity(fighter);
                }
                prepare(blocker);
            }
        }
        for (WeaponAPI gun : ship.getAllWeapons()) if (id.equals(gun.getId())) {
            trials.add(new Trial(ship, target, blocker, gun, x, y, test));
            return;
        }
        throw new IllegalStateException("Missing simulator mount " + id);
    }

    private static void prepare(ShipAPI ship) {
        ship.setShipAI(null);
        for (WeaponGroupAPI group : ship.getWeaponGroupsCopy()) group.toggleOff();
        ship.setShipSystemDisabled(true);
        ship.setDefenseDisabled(true);
        ship.turnOffTravelDrive();
        if (ship.getShield() != null) ship.getShield().toggleOff();
        ship.setCRAtDeployment(.7f);
        ship.setCurrentCR(.7f);
        ship.getMutableStats().getFluxDissipation().modifyMult("swl_handling", 0);
        ship.getMutableStats().getWeaponDamageTakenMult().modifyMult("swl_handling", 0);
        ship.getMutableStats().getWeaponMalfunctionChance().modifyMult("swl_handling", 0);
        ship.getMutableStats().getCriticalMalfunctionChance().modifyMult("swl_handling", 0);
    }

    private static void hold(ShipAPI ship, float x, float y, float angle) {
        ship.getLocation().set(x, y);
        ship.getVelocity().set(0, 0);
        ship.setFacing(angle);
        ship.setAngularVelocity(0);
        for (WeaponAPI gun : ship.getAllWeapons()) gun.setForceNoFireOneFrame(true);
    }

    private static String fmt(float n) { return String.format(Locale.ROOT, "%.3f", n); }

    private static final class Trial {
        final ShipAPI ship, target, blocker;
        final WeaponAPI gun;
        final float x, y;
        final String tag;
        final boolean track, missileTest;
        MissileAPI missile;
        float startMissileHp, missileLoss;
        boolean pendingHit;
        final Set<DamagingProjectileAPI> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        final StringBuilder trace = new StringBuilder();
        float startFlux, flux, turn, turnStart, turnTime, endAngle, min, peak, recovered, decay, releaseTime, releaseSpread;
        float speed, firstTime, lastBright, fade, fadeTime, gone, mass, launchEmp, maxLength, lastTime, lastLength;
        float activeTime, activeAngle, activeRate, interceptAt;
        DamagingProjectileAPI intercepted;
        String survived = "na";
        float hull, emp, blocked, firstHit;
        int hits;
        boolean turning;
        DamageType type, launchType;
        DamagingProjectileAPI round;
        Vector2f origin;

        Trial(ShipAPI ship, ShipAPI target, ShipAPI blocker, WeaponAPI gun, float x, float y, String test) {
            this.ship = ship;
            this.target = target;
            this.blocker = blocker;
            this.gun = gun;
            this.x = x;
            this.y = y;
            track = test.equals("track");
            missileTest = test.equals("missile");
            tag = "[SWL-HANDLING] id=" + gun.getId() + " test=" + test;
        }

        void advance(CombatEngineAPI engine, float t) {
            hold(ship, x, y, 0);
            if (target != null) {
                hold(target, x + 420, y, 180);
            }
            if (blocker != null) hold(blocker, x + 190, y, 180);
            if (missileTest && t >= -.25f && t < 2.7f) {
                if (missile == null) {
                    missile = (MissileAPI) engine.spawnProjectile(target, null, "reaper",
                            new Vector2f(x + 190, y), 90, new Vector2f());
                    startMissileHp = missile.getHitpoints();
                }
                missile.getLocation().set(x + 190, y);
                missile.getVelocity().set(0, 0);
                missile.setFlightTime(0);
                missileLoss = startMissileHp - missile.getHitpoints();
            } else if (missile != null && engine.isEntityInPlay(missile)) engine.removeEntity(missile);
            float current = ship.getFluxTracker().getCurrFlux();
            if (t < 0) {
                // Step the aim point once, then measure rotation without forcing the barrel's angle.
                ship.getMouseTarget().set(x + 500, y + 500);
                if (t < -.8f) gun.setCurrAngle(315);
                else if (t < -.59f) {
                    if (!turning) {
                        turning = true;
                        turnTime = t;
                        turnStart = gun.getCurrAngle();
                    }
                    endAngle = gun.getCurrAngle();
                    if (t > turnTime) turn = ((endAngle - turnStart + 540) % 360 - 180) / (t - turnTime);
                } else gun.setCurrAngle(0);
                startFlux = current;
                min = gun.getCurrSpread();
                return;
            }
            flux = current - startFlux;
            if (track) {
                ship.getMouseTarget().set(x + 500, y + 230);
                if (t > .075f && t < .26f) {
                    if (activeTime == 0) {
                        activeTime = t;
                        activeAngle = gun.getCurrAngle();
                    } else activeRate = ((gun.getCurrAngle() - activeAngle + 540) % 360 - 180) / (t - activeTime);
                }
            }
            float spread = gun.getCurrSpread();
            peak = Math.max(peak, spread);
            if (t >= 4.8f && releaseTime == 0) {
                releaseTime = t;
                releaseSpread = spread;
            }
            if (t >= 5.3f && decay == 0) decay = (releaseSpread - spread) / (t - releaseTime);
            recovered = spread;
            if (gun.isBeam()) {
                for (BeamAPI beam : engine.getBeams()) if (beam.getWeapon() == gun) {
                    float length = beam.getLength();
                    if (lastLength > 0 && length > lastLength && length < gun.getRange() * .8f)
                        speed = Math.max(speed, (length - lastLength) / (t - lastTime));
                    maxLength = Math.max(length, maxLength);
                    lastLength = length;
                    lastTime = t;
                    // BeamAPI has no impact getter. Inspect the RC9 ray only inside this private probe.
                    if (beam instanceof com.fs.starfarer.combat.entities.BeamWeaponRay ray) mass = ray.getImpactMass();
                    launchEmp = Math.max(launchEmp, beam.getDamage().getFluxComponent());
                    launchType = beam.getDamage().getType();
                }
            } else {
                for (DamagingProjectileAPI p : engine.getProjectiles()) if (p.getWeapon() == gun && seen.add(p)) {
                    if (round == null) {
                        round = p;
                        origin = new Vector2f(p.getSpawnLocation());
                        firstTime = t;
                        mass = p.getMass();
                        launchEmp = p.getEmpAmount();
                        launchType = p.getDamageType();
                        speed = p.getVelocity().length();
                    }
                    if (target == null && !track && seen.size() == 2 && gun.getId().equals("heavymortar")) {
                        // BallisticProjectile's generic entity HP getter returns zero. Test its real pool.
                        intercepted = p;
                        interceptAt = t;
                        engine.applyDamage(p, new Vector2f(p.getLocation()), 45f, DamageType.ENERGY, 0, true, false, ship);
                    }
                    trace.append(" ").append(fmt(t)).append("/").append(fmt(spread)).append("/")
                            .append(fmt(p.getFacing())).append("/").append(fmt(flux));
                }
                if (intercepted != null && t - interceptAt > .12f) {
                    survived = Boolean.toString(engine.isEntityInPlay(intercepted) && intercepted.getVelocity().length() > 0);
                    intercepted = null;
                }
                if (round != null && target == null && gone == 0) {
                    if (!engine.isEntityInPlay(round)) gone = t - firstTime;
                    else {
                        float distance = Vector2f.sub(round.getLocation(), origin, null).length();
                        if (!round.isFading()) lastBright = distance;
                        else if (fade == 0) {
                            fade = distance;
                            fadeTime = t - firstTime;
                        }
                    }
                }
            }
            if (!track) gun.setCurrAngle(0);
            gun.setForceNoFireOneFrame(false);
            gun.setForceFireOneFrame(t < (track ? .4f : gun.isBeam() ? 2 : target == null ? 3.95f : .12f));
        }

        void report() {
            LOG.info(tag + " range=" + fmt(gun.getRange()) + " turnStat=" + fmt(gun.getTurnRate())
                    + " rotation=" + fmt(turn) + " start=" + fmt(turnStart) + " end=" + fmt(endAngle)
                    + " min=" + fmt(min) + " max=" + fmt(peak) + " decay=" + fmt(decay) + " final=" + fmt(recovered)
                    + " speed=" + fmt(speed) + " mass=" + fmt(mass)
                    + " survived45=" + survived + " activeRotation=" + fmt(activeRate) + " launchType=" + launchType + " launchEmp=" + fmt(launchEmp)
                    + " lastBright=" + fmt(lastBright) + " firstFade=" + fmt(fade) + " fadeAt=" + fmt(fadeTime)
                    + " goneAt=" + fmt(gone) + " beamReach=" + fmt(maxLength) + " firstHit=" + fmt(firstHit)
                    + " hits=" + hits + " type=" + type + " hull=" + fmt(hull) + " emp=" + fmt(emp)
                    + " missileDamage=" + fmt(missileLoss) + " fighterDamage=" + fmt(blocked) + " flux=" + fmt(flux)
                    + " shots=" + seen.size() + " time/spread/angle/flux=" + trace);
        }
    }
}
