package weaponlab;

import com.fs.starfarer.api.combat.ArmorGridAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.WeaponAPI;

/** Test fixture. Each volley comes from one mounted gun on each stationary ship. */
final class RangeShip {
    final ShipAPI ship;
    final String side;
    final boolean npc;
    final WeaponAPI selected;
    final WeaponAPI control;
    boolean ordered;
    boolean fired;
    boolean hit;
    float fluxBefore;
    float hullBefore;
    float expectedHullLoss;
    float originalFluxCost;

    RangeShip(ShipAPI ship, boolean npc) {
        this.ship = ship;
        this.npc = npc;
        side = npc ? "npc" : "player";
        selected = find(WeaponEdit.SELECTED);
        control = find(WeaponEdit.CONTROL);
        ship.turnOffTravelDrive();
        ship.setShipAI(null);
        ship.setShipSystemDisabled(true);
        ship.setDefenseDisabled(true);
        if (ship.getShield() != null) ship.getShield().toggleOff();
        ship.setCRAtDeployment(0.7f);
        ship.setCurrentCR(0.7f);
        // Isolate flux paid for firing from passive dissipation and incoming shield flux.
        ship.getMutableStats().getFluxDissipation().modifyMult("swl_fixture", 0f);
        ship.getMutableStats().getMinArmorFraction().modifyMult("swl_fixture", 0f);
        ship.getMutableStats().getWeaponDamageTakenMult().modifyMult("swl_fixture", 0f);
        ArmorGridAPI armor = ship.getArmorGrid();
        for (int x = 0; x < armor.getGrid().length; x++) {
            for (int y = 0; y < armor.getGrid()[x].length; y++) armor.setArmorValue(x, y, 0f);
        }
        ship.syncWithArmorGridState();
        ship.getFluxTracker().setHardFlux(0f);
        ship.getFluxTracker().setCurrFlux(0f);
    }

    private WeaponAPI find(String id) {
        for (WeaponAPI gun : ship.getAllWeapons()) if (id.equals(gun.getId())) return gun;
        throw new IllegalStateException(side + " is missing " + id);
    }

    void startVolley() {
        ordered = false;
        fired = false;
        hit = false;
        hullBefore = ship.getHitpoints();
    }

    void aim(boolean atOpponent) {
        float heading = atOpponent ? (npc ? 180f : 0f) : 90f;
        ship.getLocation().set(npc ? 300f : -300f, 0f);
        ship.getVelocity().set(0f, 0f);
        ship.setAngularVelocity(0f);
        ship.setFacing(heading);
        for (WeaponAPI gun : ship.getAllWeapons()) {
            gun.setCurrAngle(heading);
            gun.setForceFireOneFrame(false);
            gun.setForceNoFireOneFrame(true);
        }
    }

    void request(WeaponAPI gun) {
        if (!ordered) {
            fluxBefore = ship.getFluxTracker().getCurrFlux();
            ordered = true;
        }
        gun.setForceNoFireOneFrame(false);
        gun.setForceFireOneFrame(true);
    }
}
