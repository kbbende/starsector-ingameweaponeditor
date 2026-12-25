package weaponlab;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.loading.ProjectileWeaponSpecAPI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.apache.log4j.Logger;
import org.lwjgl.util.vector.Vector2f;

/** Installed only by --cycle-probe. Uses actual game time, projectiles, flux and beam hits. */
public final class CycleProbe extends BaseEveryFrameCombatPlugin {
    private static final Logger LOG = Global.getLogger(CycleProbe.class);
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
            LOG.info("[SWL-CYCLE] START");
            for (String id : List.of("heavymortar", "pdburst", "taclaser", "lightdualac", "lightac")) {
                add(engine, id, 1f, "hold");
                add(engine, id, 1.25f, "hold");
            }
            add(engine, "heavymortar", 1f, "release");
            add(engine, "heavymortar", 1f, "tap");
            // Compare the installed API's namesake flags on two freshly constructed mounts.
            ProjectileWeaponSpecAPI rail = WeaponEdit.spec("railgun");
            boolean previous = rail.isRequiresFullCharge();
            try {
                for (boolean flag : new boolean[]{false, true}) {
                    rail.setRequiresFullCharge(flag);
                    add(engine, "railgun", 1f, "tap-" + rail.isRequiresFullCharge());
                }
            } finally {
                rail.setRequiresFullCharge(previous);
            }
            start = elapsed + .55f;
        }
        float t = elapsed - start;
        for (Trial trial : trials) trial.advance(engine, t);
        if (t >= 5.5f) {
            for (Trial trial : trials) trial.report(t);
            LOG.info("[SWL-CYCLE] END");
            done = true;
        }
    }

    private void add(CombatEngineAPI engine, String id, float bonus, String test) {
        boolean beam = Global.getSettings().getWeaponSpec(id).isBeam();
        FleetMemberAPI member = Global.getFactory().createFleetMember(FleetMemberType.SHIP, beam ? "wolf_CS" : "swl_range_ship");
        ShipVariantAPI variant = member.getVariant().clone();
        variant.clearWeapons();
        variant.addWeapon("WS 001", id);
        variant.autoGenerateWeaponGroups();
        member.setVariant(variant, false, false);
        // Initial readiness and crew are consulted when the engine constructs the mount.
        member.getRepairTracker().setCR(.7f);
        member.getCrewComposition().setCrew(member.getNeededCrew());
        float x = -3000f, y = (trials.size() - 6) * 395f;
        ShipAPI ship = engine.getFleetManager(0).spawnFleetMember(member, new Vector2f(x, y), 0, 0);
        prepare(ship);
        ship.getMutableStats().getBallisticRoFMult().modifyMult("swl_cycle", bonus);
        ship.getMutableStats().getEnergyRoFMult().modifyMult("swl_cycle", bonus);
        ShipAPI target = null;
        if (beam) {
            target = engine.getFleetManager(1).spawnShipOrWing("swl_range_ship", new Vector2f(x + 350, y), 180);
            prepare(target);
            target.getMutableStats().getMinArmorFraction().modifyMult("swl_cycle", 0);
            ArmorGridAPI armor = target.getArmorGrid();
            for (int i = 0; i < armor.getGrid().length; i++)
                for (int k = 0; k < armor.getGrid()[i].length; k++) armor.setArmorValue(i, k, 0);
            target.syncWithArmorGridState();
        }
        for (WeaponAPI gun : ship.getAllWeapons()) if (id.equals(gun.getId())) {
            trials.add(new Trial(ship, target, gun, x, y, test, bonus));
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
        ship.getMutableStats().getFluxDissipation().modifyMult("swl_cycle", 0);
        // Keep incidental damage or a random malfunction from ending a timing sample.
        ship.getMutableStats().getWeaponDamageTakenMult().modifyMult("swl_cycle", 0);
        ship.getMutableStats().getWeaponMalfunctionChance().modifyMult("swl_cycle", 0);
        ship.getMutableStats().getCriticalMalfunctionChance().modifyMult("swl_cycle", 0);
    }

    private static String fmt(float n) { return String.format(Locale.ROOT, "%.3f", n); }

    private static final class Trial {
        final ShipAPI ship, target;
        final WeaponAPI gun;
        final float x, y;
        final String test, tag;
        final Set<DamagingProjectileAPI> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        final StringBuilder trace = new StringBuilder();
        float lastCharge, startFlux, lastFlux, lastHull, hull, firstHit = -1;
        int volleys;
        float peakDps, peakHullTick, brightness;
        boolean interrupted;

        Trial(ShipAPI ship, ShipAPI target, WeaponAPI gun, float x, float y, String test, float bonus) {
            this.ship = ship;
            this.target = target;
            this.gun = gun;
            this.x = x;
            this.y = y;
            this.test = test;
            tag = "[SWL-CYCLE] id=" + gun.getId() + " test=" + test + " speed=" + bonus;
            LOG.info(tag + " spec=" + FiringCycle.read(gun.getSpec()) + " fullRequired=" + gun.requiresFullCharge()
                    + " mountedBurstBeam=" + gun.isBurstBeam() + " rates=" + WeaponRates.snapshot(gun.getSpec()));
        }

        void advance(CombatEngineAPI engine, float t) {
            ship.getLocation().set(x, y);
            ship.setFacing(0);
            ship.setAngularVelocity(0);
            ship.getVelocity().set(0, 0);
            if (target != null) {
                target.getLocation().set(x + 350, y);
                for (WeaponAPI other : target.getAllWeapons()) other.setForceNoFireOneFrame(true);
            }
            for (WeaponAPI other : ship.getAllWeapons()) if (other != gun) other.setForceNoFireOneFrame(true);
            float flux = ship.getFluxTracker().getCurrFlux();
            if (t < 0) {
                gun.setForceNoFireOneFrame(true);
                startFlux = flux;
                if (target != null) hull = lastHull = target.getHitpoints();
                return;
            }
            flux -= startFlux;
            if (gun.isDisabled() || ship.isHoldFire() || !engine.isEntityInPlay(ship)
                    || ship.getFluxTracker().isOverloadedOrVenting()) interrupted = true;
            if (target == null) {
                int count = 0;
                float damage = 0;
                for (DamagingProjectileAPI p : engine.getProjectiles()) if (p.getWeapon() == gun && seen.add(p)) {
                    count++;
                    damage += p.getBaseDamageAmount();
                }
                if (count > 0) {
                    volleys++;
                    trace.append(" ").append(fmt(t)).append("/").append(count).append("/")
                            .append(fmt(damage)).append("/").append(fmt(flux));
                }
            } else {
                float charge = gun.getChargeLevel();
                boolean full = charge >= .999f;
                String phase = null;
                if (charge > 0 && lastCharge <= 0) phase = "up";
                if (full && lastCharge < .999f) phase = "full";
                if (!full && lastCharge >= .999f) phase = "down";
                if (charge <= 0 && lastCharge > 0) phase = "off";
                if (phase != null) trace.append(" ").append(phase).append("@").append(fmt(t)).append("/")
                        .append(fmt(flux)).append("/").append(fmt(hull - target.getHitpoints()));
                // On RC9 charge level includes cooldown. The ray actually goes dark earlier.
                float light = 0;
                for (BeamAPI beam : engine.getBeams()) if (beam.getWeapon() == gun) {
                    light = Math.max(light, beam.getBrightness());
                    if (beam.didDamageThisFrame() && beam.getDamageTarget() == target)
                        peakDps = Math.max(peakDps, beam.getDamage().getBaseDamage());
                }
                if (brightness > 0 && light == 0) trace.append(" dark@").append(fmt(t));
                brightness = light;
                if (target.getHitpoints() < lastHull && firstHit < 0) firstHit = t;
                peakHullTick = Math.max(peakHullTick, lastHull - target.getHitpoints());
                lastHull = target.getHitpoints();
                lastCharge = charge;
            }
            lastFlux = flux;
            boolean held = test.startsWith("tap") ? t < .1f : test.equals("release") ? volleys == 0
                    : target != null && !gun.isBurstBeam() ? t < 2f : t < 4.0f;
            gun.setCurrAngle(0);
            gun.setForceNoFireOneFrame(false);
            gun.setForceFireOneFrame(held);
        }

        void report(float t) {
            String result = target == null ? " volleys=" + volleys + " time/count/damage/flux="
                    : " peakBeamDps=" + fmt(peakDps) + " peakHullTick=" + fmt(peakHullTick)
                            + " firstHit=" + fmt(firstHit) + " hullLoss=" + fmt(hull - lastHull) + " phase@time/flux/hullLoss=";
            LOG.info(tag + " elapsed=" + fmt(t) + " flux=" + fmt(lastFlux)
                    + " interrupted=" + interrupted + result + trace);
        }
    }
}
