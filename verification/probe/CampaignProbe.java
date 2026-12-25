package swlprobe;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.input.InputEventAPI;
import java.util.List;
import org.lwjgl.util.vector.Vector2f;

/** Test-only. Sample the first real shot on two freshly constructed campaign simulator mounts. */
public class CampaignProbe extends BaseEveryFrameCombatPlugin {
    private CombatEngineAPI engine;
    private final ShipAPI[] ships = new ShipAPI[2];
    private final WeaponAPI[] guns = new WeaponAPI[2];
    private final float[] before = new float[2];
    private final boolean[] done = new boolean[2];
    private float elapsed;
    private ShipAPI laserShip, target;
    private WeaponAPI laser;
    private float sampleStart, startFlux, startHull, lastHull;
    private boolean beamDone;

    @Override public void init(CombatEngineAPI engine) { this.engine = engine; }

    @Override public void advance(float amount, List<InputEventAPI> events) {
        if (engine == null) engine = Global.getCombatEngine();
        if (engine == null || done[0] && done[1] && beamDone || engine.isPaused() || !engine.isInCampaignSim() || engine.getPlayerShip() == null) return;
        elapsed += amount;
        if (elapsed < 0.3f) return;
        measureLaser();
        for (int i = 0; i < 2; i++) {
            if (done[i]) continue;
            if (ships[i] == null) {
                FleetMemberAPI member = Global.getFactory().createFleetMember(FleetMemberType.SHIP, "swl_range_ship");
                if (i == 1) {
                    ShipVariantAPI variant = member.getVariant().clone();
                    variant.addMod("targetingunit");
                    member.setVariant(variant, false, false);
                }
                ShipAPI ship = engine.getFleetManager(i).spawnFleetMember(member, new Vector2f(i == 0 ? -1800 : 1800, 0), 90, 0);
                ships[i] = ship;
                ship.setShipAI(null);
                ship.setShipSystemDisabled(true);
                ship.setDefenseDisabled(true);
                ship.turnOffTravelDrive();
                ship.setCurrentCR(0.7f);
                ship.getMutableStats().getFluxDissipation().modifyMult("swl_probe", 0);
                for (WeaponAPI gun : ship.getAllWeapons()) if ("lightac".equals(gun.getId())) guns[i] = gun;
            }
            ShipAPI ship = ships[i];
            WeaponAPI gun = guns[i];
            for (DamagingProjectileAPI shot : engine.getProjectiles()) {
                if (shot.getWeapon() != gun) continue;
                Global.getLogger(CampaignProbe.class).info("[SWL-PROBE] owner=" + i + " itu=" + ship.getVariant().hasHullMod("targetingunit")
                        + " id=" + gun.getId() + " projectileDamage=" + shot.getBaseDamageAmount() + " range=" + gun.getRange()
                        + " getterFlux=" + gun.getFluxCostToFire() + " actualFlux=" + (ship.getFluxTracker().getCurrFlux() - before[i]));
                done[i] = true;
                break;
            }
            for (WeaponAPI other : ship.getAllWeapons()) other.setForceNoFireOneFrame(true);
            if (!done[i] && elapsed > 1f) {
                before[i] = ship.getFluxTracker().getCurrFlux();
                gun.setForceNoFireOneFrame(false);
                gun.setForceFireOneFrame(true);
            }
        }
    }

    private void measureLaser() {
        if (beamDone) return;
        if (laserShip == null) {
            laserShip = engine.getFleetManager(0).spawnShipOrWing("wolf_CS", new Vector2f(-300, 2400), 0);
            target = engine.getFleetManager(1).spawnShipOrWing("swl_range_ship", new Vector2f(300, 2400), 180);
            for (ShipAPI ship : new ShipAPI[]{laserShip, target}) {
                ship.setShipAI(null);
                ship.turnOffTravelDrive();
                ship.setShipSystemDisabled(true);
                ship.setDefenseDisabled(true);
                if (ship.getShield() != null) ship.getShield().toggleOff();
                ship.setCRAtDeployment(.7f);
                ship.setCurrentCR(.7f);
                ship.getMutableStats().getFluxDissipation().modifyMult("swl_probe", 0);
            }
            target.getMutableStats().getMinArmorFraction().modifyMult("swl_probe", 0);
            ArmorGridAPI armor = target.getArmorGrid();
            for (int x = 0; x < armor.getGrid().length; x++) {
                for (int y = 0; y < armor.getGrid()[x].length; y++) armor.setArmorValue(x, y, 0);
            }
            target.syncWithArmorGridState();
            for (WeaponAPI gun : laserShip.getAllWeapons()) if ("WS 001".equals(gun.getSlot().getId())) laser = gun;
        }
        laserShip.getLocation().set(-300, 2400);
        target.getLocation().set(300, 2400);
        laserShip.setFacing(0);
        laserShip.setAngularVelocity(0);
        for (WeaponAPI gun : target.getAllWeapons()) gun.setForceNoFireOneFrame(true);
        for (WeaponAPI gun : laserShip.getAllWeapons()) {
            gun.setForceNoFireOneFrame(gun != laser);
            if (gun == laser) {
                gun.setCurrAngle(0);
                gun.setForceFireOneFrame(true);
            }
        }
        float hull = target.getHitpoints(), flux = laserShip.getFluxTracker().getCurrFlux();
        // Sample from impact to impact after warm-up so partial beam ticks cancel.
        if (elapsed > 3 && hull < lastHull) {
            if (sampleStart == 0) {
                sampleStart = elapsed;
                startHull = hull;
                startFlux = flux;
            } else if (elapsed - sampleStart >= 2) {
                float duration = elapsed - sampleStart;
                Global.getLogger(CampaignProbe.class).info("[SWL-PROBE] id=taclaser range=" + laser.getRange()
                        + " seconds=" + duration + " hullLoss=" + (startHull - hull) + " actualDps=" + (startHull - hull) / duration
                        + " actualFluxPerSecond=" + (flux - startFlux) / duration);
                beamDone = true;
            }
        }
        lastHull = hull;
    }
}
