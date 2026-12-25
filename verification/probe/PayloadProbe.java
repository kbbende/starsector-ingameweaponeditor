package weaponlab;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.combat.listeners.ApplyDamageResultAPI;
import com.fs.starfarer.api.combat.listeners.DamageListener;
import com.fs.starfarer.api.combat.listeners.DamageTakenModifier;
import com.fs.starfarer.api.loading.ProjectileSpawnType;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.input.InputEventAPI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.apache.log4j.Logger;
import org.lwjgl.util.vector.Vector2f;

/** Private simulator fixture. Fire real mounts at stationary, unshielded targets and into empty lanes. */
public final class PayloadProbe extends BaseEveryFrameCombatPlugin implements DamageListener, DamageTakenModifier {
    private static final Logger LOG = Global.getLogger(PayloadProbe.class);
    private final List<Trial> trials = new ArrayList<>();
    private float elapsed;
    private boolean done;

    @Override public void advance(float amount, List<InputEventAPI> events) {
        CombatEngineAPI engine = Global.getCombatEngine();
        if (done || engine == null || !engine.isInCampaignSim() || engine.isPaused()
                || engine.getPlayerShip() == null) return;
        elapsed += amount;
        if (elapsed < .4f) return;
        if (trials.isEmpty()) {
            LOG.info("[SWL-PAYLOAD] START");
            PayloadAudit.fleet();
            for (CombatEntityAPI rock : new ArrayList<>(engine.getAsteroids()))
                if (rock.getLocation().x < 1000) engine.removeEntity(rock);
            engine.getListenerManager().addListener(this);
            for (String id : List.of("reaper", "typhoon", "amsrm", "breach")) {
                add(engine, id, true);
                if (!id.equals("breach")) add(engine, id, false);
            }
            elapsed = .4f;
        }
        float t = elapsed - 1.4f;
        for (Trial trial : trials) trial.advance(engine, t);
        if (t > 8f) {
            for (Trial trial : trials) trial.report();
            LOG.info("[SWL-PAYLOAD] END");
            done = true;
        }
    }

    @Override public String modifyDamageTaken(Object source, CombatEntityAPI target, DamageAPI damage,
                                               Vector2f point, boolean shieldHit) {
        if (source instanceof DamagingProjectileAPI p) {
            for (Trial trial : trials) if (trial.target == target || trial.neighbor == target) trial.observe(p);
        }
        return null;
    }

    @Override public void reportDamageApplied(Object source, CombatEntityAPI target, ApplyDamageResultAPI result) {
        for (Trial trial : trials) {
            if (trial.target == target) {
                trial.hull += result.getDamageToHull();
                trial.emp += result.getEmpDamage();
                if (result.getDamageToHull() > 0) trial.type = result.getType();
            }
            if (trial.neighbor == target) trial.splash += result.getDamageToHull();
        }
    }

    private static ShipAPI target(CombatEngineAPI engine, float x, float y) {
        ShipAPI target = engine.getFleetManager(1).spawnShipOrWing("swl_range_ship", new Vector2f(x, y), 180);
        prepare(target);
        target.getMutableStats().getMinArmorFraction().modifyMult("swl_payload", 0);
        ArmorGridAPI armor = target.getArmorGrid();
        for (int i = 0; i < armor.getGrid().length; i++)
            for (int k = 0; k < armor.getGrid()[i].length; k++) armor.setArmorValue(i, k, 0);
        target.syncWithArmorGridState();
        return target;
    }

    private void add(CombatEngineAPI engine, String id, boolean hit) {
        float x = -3200, y = (trials.size() - 3) * 880;
        FleetMemberAPI member = Global.getFactory().createFleetMember(FleetMemberType.SHIP,
                id.equals("typhoon") ? "gemini_Standard" : "swl_range_ship");
        ShipVariantAPI variant = member.getVariant().clone();
        variant.clearWeapons();
        variant.clearWings();
        variant.addWeapon("WS 003", id);
        variant.autoGenerateWeaponGroups();
        member.setVariant(variant, false, false);
        member.getRepairTracker().setCR(.7f);
        member.getCrewComposition().setCrew(member.getNeededCrew());
        ShipAPI ship = engine.getFleetManager(0).spawnFleetMember(member, new Vector2f(x, y), 0, 0);
        prepare(ship);
        ShipAPI target = hit ? target(engine, x + 650, y) : null;
        ShipAPI neighbor = hit && (id.equals("reaper") || id.equals("typhoon"))
                ? target(engine, x + 600, y + 280) : null;
        for (WeaponAPI gun : ship.getAllWeapons()) if (id.equals(gun.getId())) {
            trials.add(new Trial(ship, target, neighbor, gun, x, y));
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
        ship.getMutableStats().getFluxDissipation().modifyMult("swl_payload", 0);
        ship.getMutableStats().getWeaponDamageTakenMult().modifyMult("swl_payload", 0);
        ship.getMutableStats().getWeaponMalfunctionChance().modifyMult("swl_payload", 0);
        ship.getMutableStats().getCriticalMalfunctionChance().modifyMult("swl_payload", 0);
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
        final ShipAPI ship, target, neighbor;
        final WeaponAPI gun;
        final float x, y;
        float startFlux, flux, hull, emp, splash, launched, speed, top, arm = -1, fizzle = -1, fade = -1;
        float end = -1, distance, powered, hp, damage, shotEmp, mass;
        Vector2f origin;
        DamageType type;
        MissileAPI missile;
        DamagingProjectileAPI blast;

        private void observe(DamagingProjectileAPI p) {
            if (!(p instanceof MissileAPI) && p.getSource() == ship && p.getSpawnType() == ProjectileSpawnType.OTHER)
                blast = p;
        }

        Trial(ShipAPI ship, ShipAPI target, ShipAPI neighbor, WeaponAPI gun, float x, float y) {
            this.ship = ship;
            this.target = target;
            this.neighbor = neighbor;
            this.gun = gun;
            this.x = x;
            this.y = y;
        }

        void advance(CombatEngineAPI engine, float t) {
            hold(ship, x, y, 0);
            if (target != null) hold(target, x + 650, y, 180);
            if (neighbor != null) hold(neighbor, x + 600, y + 280, 180);
            gun.setCurrAngle(0);
            if (t < 0) {
                startFlux = ship.getFluxTracker().getCurrFlux();
                return;
            }
            if (target != null) ship.setShipTarget(target);
            gun.setForceNoFireOneFrame(false);
            gun.setForceFireOneFrame(missile == null && t < .45f);
            flux = Math.max(flux, ship.getFluxTracker().getCurrFlux() - startFlux);
            if (missile == null) {
                for (MissileAPI m : engine.getMissiles()) if (m.getWeapon() == gun) {
                    missile = m;
                    origin = new Vector2f(m.getLocation());
                    launched = t;
                    speed = m.getVelocity().length();
                    hp = m.getHitpoints();
                    damage = m.getDamageAmount();
                    shotEmp = m.getEmpAmount();
                    mass = m.getMass();
                    break;
                }
            }
            if (neighbor != null && blast == null && missile != null) {
                for (DamagingProjectileAPI p : engine.getProjectiles()) observe(p);
                var nearby = engine.getAllObjectGrid().getCheckIterator(target.getLocation(), 400, 400);
                while (nearby.hasNext()) if (nearby.next() instanceof DamagingProjectileAPI p) observe(p);
            }
            if (missile == null || end >= 0) return;
            float age = t - launched;
            if (!engine.isEntityInPlay(missile)) {
                end = age;
                return;
            }
            top = Math.max(top, missile.getVelocity().length());
            distance = Vector2f.sub(missile.getLocation(), origin, null).length();
            if (missile.isArmed() && arm < 0) arm = age;
            if (missile.isFizzling() && fizzle < 0) {
                fizzle = age;
                powered = distance;
            }
            if (missile.isFading() && fade < 0) fade = age;
        }

        void report() {
            String tag = "[SWL-PAYLOAD] SHOT id=" + gun.getId() + " lane=" + (target == null ? "flight" : "hit");
            if (missile == null) { LOG.warn(tag + " missing"); return; }
            var b = missile.getSpec().getExplosionSpec();
            LOG.info(tag + " targetRange=" + fmt(gun.getRange()) + " flux=" + fmt(flux)
                    + " damage=" + fmt(damage) + " emp=" + fmt(shotEmp) + " mass=" + fmt(mass)
                    + " launch=" + fmt(speed) + " peak=" + fmt(top) + " max=" + fmt(missile.getMaxSpeed())
                    + " brake=" + fmt(missile.getEngineStats().getDeceleration().getModifiedValue())
                    + " accel=" + fmt(missile.getAcceleration()) + " turn=" + fmt(missile.getMaxTurnRate())
                    + " turnAccel=" + fmt(missile.getTurnAcceleration()) + " hp=" + fmt(hp)
                    + " flight=" + fmt(missile.getMaxFlightTime()) + " armed=" + fmt(arm)
                    + " fizzle=" + fmt(fizzle) + " poweredDistance=" + fmt(powered) + " fade=" + fmt(fade)
                    + " gone=" + fmt(end) + " distance=" + fmt(distance)
                    + " hull=" + fmt(hull) + " appliedEmp=" + fmt(emp) + " type=" + type + " splash=" + fmt(splash)
                    + (b == null ? "" : " radius=" + b.getRadius() + " core=" + b.getCoreRadius()
                    + " edge=" + b.getMinDamage() + " duration=" + b.getDuration()
                    + " blastAge=" + fmt(blast == null ? -1 : blast.getElapsed())));
        }
    }
}
