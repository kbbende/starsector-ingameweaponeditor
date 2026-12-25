package weaponlab;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.input.InputEventAPI;
import java.util.*;
import org.lwjgl.util.vector.Vector2f;
import static weaponlab.BattleAudit.*;

/** Compare two deployment waves in an actual campaign battle. Forced fire isolates mount behavior from AI. */
public final class BattleProbe extends BaseEveryFrameCombatPlugin {
    private static final String[] ROLES = {"player", "ally", "enemy", "reinforcement"};
    private final List<Lane> lanes = new ArrayList<>();
    private final List<FleetMemberAPI> reserves = new ArrayList<>();
    private float elapsed;
    private int wave;
    private boolean late;

    @Override public void processInputPreCoreControls(float amount, List<InputEventAPI> events) {
        if (!manual) return;
        for (var event : events) {
            if (!event.isConsumed() && event.isKeyDownEvent() && event.isCtrlDown() && event.isShiftDown()
                    && event.getEventValue() == org.lwjgl.input.Keyboard.KEY_K) {
                manual = false;
                event.consume();
                var engine = Global.getCombatEngine();
                log("MANUAL exit campaign=" + engine.isInCampaign() + " sim=" + engine.isInCampaignSim()
                        + " modified=" + lab.count() + " lightac=" + WeaponEdit.Values.read(WeaponEdit.spec("lightac")));
                engine.setPaused(false);
                engine.endCombat(0, com.fs.starfarer.api.mission.FleetSide.PLAYER);
                return;
            }
        }
    }

    @Override public void advance(float amount, List<InputEventAPI> events) {
        if (!armed || wave >= 2) return;
        var engine = Global.getCombatEngine();
        if (engine == null || engine.isPaused() || !engine.isInCampaign() || engine.isInCampaignSim()
                || engine.getPlayerShip() == null) return;
        elapsed += amount;
        if (elapsed < .5f) return;
        if (lanes.isEmpty()) {
            log("BEGIN wave=" + wave + " campaign=" + engine.isInCampaign() + " sim=" + engine.isInCampaignSim());
            engine.setCombatNotOverForAtLeast(18);
            // Ctrl+Shift+L deliberately edits after the engine creates the allied mounts.
            if (wave == 1 || lateApply) configure(wave == 0);
            for (int i = 0; i < IDS.length; i++) {
                for (int role = 0; role < 3; role++) {
                    var m = wave == 0 && role == 1 && i == 0 ? allyMember : member(IDS[i], role);
                    lanes.add(new Lane(engine, m, role, i, elapsed));
                }
                var reserve = member(IDS[i], 3);
                reserves.add(reserve);
            }
        }
        if (!late && elapsed > 2.5f) {
            for (int i = 0; i < IDS.length; i++) {
                var reserve = reserves.get(i);
                engine.getFleetManager(0).addToReserves(reserve);
                log("LATE id=" + IDS[i] + " reserve=" + engine.getFleetManager(0).getReservesCopy().contains(reserve));
                lanes.add(new Lane(engine, reserve, 3, i, elapsed));
            }
            late = true;
        }
        // The campaign also deploys combatants outside the measured lanes.
        // Keep those guns silent so an unrelated hit cannot enter the hull deltas.
        for (var ship : engine.getShips())
            for (var gun : ship.getAllWeapons()) gun.setForceNoFireOneFrame(true);
        for (var lane : lanes) lane.advance(engine, elapsed);
        if (elapsed < 6.6f) return;
        for (var lane : lanes) {
            lane.report(wave);
            engine.removeEntity(lane.ship);
            engine.removeEntity(lane.target);
        }
        lanes.clear();
        reserves.clear();
        late = false;
        elapsed = 0;
        log("END wave=" + wave++);
        if (wave == 2) armed = false;
    }

    static void prepare(ShipAPI ship) {
        ship.setShipAI(null);
        ship.turnOffTravelDrive();
        ship.setDefenseDisabled(true);
        ship.setShipSystemDisabled(true);
        if (ship.getShield() != null) ship.getShield().toggleOff();
        ship.setCRAtDeployment(.7f);
        ship.setCurrentCR(.7f);
        for (var group : ship.getWeaponGroupsCopy()) group.toggleOff();
        var stats = ship.getMutableStats();
        stats.getFluxDissipation().modifyMult("swl90", 0);
        stats.getWeaponDamageTakenMult().modifyMult("swl90", 0);
        stats.getMinArmorFraction().modifyMult("swl90", 0);
        var armor = ship.getArmorGrid();
        for (int x = 0; x < armor.getGrid().length; x++)
            for (int y = 0; y < armor.getGrid()[x].length; y++) armor.setArmorValue(x, y, 0);
        ship.syncWithArmorGridState();
    }

    static void pin(ShipAPI ship, float x, float y, float angle) {
        ship.getLocation().set(x, y);
        ship.getVelocity().set(0, 0);
        ship.setFacing(angle);
        ship.setAngularVelocity(0);
        for (var gun : ship.getAllWeapons()) {
            gun.setForceNoFireOneFrame(true);
            gun.setForceFireOneFrame(false);
            gun.setCurrAngle(angle);
        }
    }

    static final class Lane {
        final ShipAPI ship, target;
        final List<WeaponAPI> guns;
        final String id;
        final int role;
        final float x, y, start;
        final Set<DamagingProjectileAPI> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        float initial, hull, flux, loss, damage, tick, lastHull, secondFlux, secondLoss;
        int shots, secondShots;

        Lane(CombatEngineAPI engine, FleetMemberAPI m, int role, int i, float t) {
            this.role = role;
            id = IDS[i];
            x = -2900 + role * 1600;
            y = 1250 + i * 480;
            start = t + .8f;
            int side = role == 2 ? 1 : 0;
            var manager = engine.getFleetManager(side);
            ShipAPI deployed = manager.getShipFor(m);
            if (m == allyMember) log("ALLY deployedBeforeLane=" + (deployed != null)
                    + " lateApply=" + lateApply + " sameMember=" + (deployed != null && deployed.getFleetMember() == m));
            ship = deployed != null ? deployed : manager.spawnFleetMember(m, new Vector2f(x, y), 0, 0);
            target = engine.getFleetManager(1 - side).spawnShipOrWing("swl_range_ship", new Vector2f(x + 350, y), 180);
            prepare(ship);
            prepare(target);
            guns = ship.getAllWeapons().stream().filter(g -> id.equals(g.getId())).toList();
            if (guns.isEmpty()) throw new IllegalStateException("Missing " + id);
        }

        void advance(CombatEngineAPI engine, float time) {
            pin(ship, x, y, 0);
            pin(target, x + 350, y, 180);
            float t = time - start;
            var gun = guns.get(0);
            float current = ship.getFluxTracker().getCurrFlux();
            if (t < 0) {
                initial = current;
                hull = lastHull = target.getHitpoints();
                return;
            }
            for (var p : engine.getProjectiles()) {
                if (p.getSource() != ship || !seen.add(p)) continue;
                if (p.getWeapon() == gun) {
                    shots++;
                    damage += p.getBaseDamageAmount();
                } else secondShots++;
            }
            for (var beam : engine.getBeams()) if (beam.getWeapon() == gun && beam.didDamageThisFrame()
                    && beam.getDamageTarget() == target) damage = Math.max(damage, beam.getDamage().getBaseDamage());
            tick = Math.max(tick, lastHull - target.getHitpoints());
            lastHull = target.getHitpoints();
            if (t < 1.6f) {
                flux = current - initial;
                loss = hull - lastHull;
            } else {
                secondFlux = current - initial - flux;
                secondLoss = hull - lastHull - loss;
            }
            if (gun.isBeam() ? t < (gun.isBurstBeam() ? .20f : 1f) : shots == 0) fire(gun);
            if (guns.size() > 1 && t > 1.7f && secondShots == 0) fire(guns.get(1));
        }

        private void fire(WeaponAPI gun) {
            gun.setForceNoFireOneFrame(false);
            gun.setForceFireOneFrame(true);
        }

        void report(int wave) {
            var gun = guns.get(0);
            var base = CampaignWeapons.Entry.read(gun.getSpec());
            var stats = ship.getMutableStats();
            log("SAMPLE wave=" + wave + " role=" + ROLES[role] + " id=" + id + " owner=" + ship.getOwner()
                    + " ally=" + ship.isAlly() + " itu=" + ship.getVariant().hasHullMod("targetingunit")
                    + " mounts=" + guns.size() + " base=" + base.damage() + "/" + base.range() + "/" + base.flux()
                    + " range=" + gun.getRange() + " shots=" + shots + " damage=" + damage
                    + " hull=" + loss + " tick=" + tick + " flux=" + flux + " secondShots=" + secondShots
                    + " secondFlux=" + secondFlux + " secondHull=" + secondLoss
                    + " ballistic=" + stats.getBallisticWeaponDamageMult().getModifiedValue()
                    + " energyFlux=" + stats.getEnergyWeaponFluxCostMod().computeEffective(1));
        }
    }
}
