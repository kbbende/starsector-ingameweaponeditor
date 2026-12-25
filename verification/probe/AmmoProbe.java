package swlprobe;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.input.InputEventAPI;
import java.util.ArrayList;
import java.util.List;
import org.apache.log4j.Logger;
import org.lwjgl.util.vector.Vector2f;

/** Private simulator fixture. Empty a fresh magazine and time the engine's next two reloads. */
public final class AmmoProbe extends BaseEveryFrameCombatPlugin {
    private static final Logger LOG = Global.getLogger(AmmoProbe.class);
    private final List<Sample> samples = new ArrayList<>();
    private final List<ShipAPI> ships = new ArrayList<>();
    private float elapsed;
    private boolean finished;

    @Override public void advance(float amount, List<InputEventAPI> events) {
        CombatEngineAPI engine = Global.getCombatEngine();
        if (finished || engine == null || !engine.isInCampaignSim() || engine.isPaused()
                || engine.getPlayerShip() == null) return;
        elapsed += amount;
        if (elapsed < .5f) return;
        if (ships.isEmpty()) {
            for (int i = 0; i < 2; i++) {
                FleetMemberAPI member = Global.getFactory().createFleetMember(FleetMemberType.SHIP, "swl_range_ship");
                ShipVariantAPI variant = member.getVariant().clone();
                variant.clearWeapons();
                variant.addWeapon("WS 001", "shredder");
                variant.addWeapon("WS 002", "heavymortar");
                variant.addWeapon("WS 003", "harpoon");
                variant.addWeapon("WS 005", "pdburst");
                variant.autoGenerateWeaponGroups();
                if (i == 1) variant.addMod("magazines");
                member.setVariant(variant, false, false);
                ShipAPI ship = engine.getFleetManager(i).spawnFleetMember(member,
                        new Vector2f(i == 0 ? -3000 : 3000, -1800), 90, 0);
                ship.setShipAI(null);
                ship.turnOffTravelDrive();
                ship.setShipSystemDisabled(true);
                ships.add(ship);
            }
        }
        for (ShipAPI ship : ships) for (WeaponAPI gun : ship.getAllWeapons()) gun.setForceNoFireOneFrame(true);
        if (elapsed < 1f) return;
        if (samples.isEmpty()) {
            for (ShipAPI ship : ships) for (WeaponAPI gun : ship.getAllWeapons()) {
                if (!gun.getSlot().isBuiltIn() && gun.getAmmoTracker() != null)
                    samples.add(new Sample(gun, ship.getVariant().hasHullMod("magazines"), elapsed));
            }
        }
        samples.removeIf(s -> s.observe(elapsed));
        if (samples.isEmpty()) finished = true;
    }

    private static final class Sample {
        final AmmoTrackerAPI tracker;
        final String tag;
        final float seconds;
        int start, expected;
        float since;
        boolean partial;

        Sample(WeaponAPI gun, boolean bonus, float now) {
            tracker = gun.getAmmoTracker();
            tag = "[SWL-AMMO] id=" + gun.getId() + " magazines=" + bonus;
            seconds = tracker.getAmmoPerSecond() > 0 ? tracker.getReloadSize() / tracker.getAmmoPerSecond() : 0;
            LOG.info(tag + " baseCap=" + gun.getSpec().getMaxAmmo() + " mountedCap=" + tracker.getMaxAmmo()
                    + " start=" + tracker.getAmmo() + " rate=" + tracker.getAmmoPerSecond()
                    + " batch=" + tracker.getReloadSize() + " expectedSeconds=" + seconds);
            if (tracker.usesAmmo()) start(0, now);
        }

        private void start(int rounds, float now) {
            start = rounds;
            expected = Math.min(tracker.getMaxAmmo(), rounds + (int) tracker.getReloadSize());
            tracker.setAmmo(rounds);
            tracker.setReloadProgress(0);
            since = now;
        }

        boolean observe(float now) {
            if (!tracker.usesAmmo()) return true;
            float duration = now - since;
            int current = tracker.getAmmo();
            if (seconds == 0) {
                if (current == start && duration < 5f) return false;
                LOG.info(tag + " nonRegenerating=" + (current == start) + " after=" + duration + " rounds=" + current);
                return true;
            }
            if (current == start && duration < seconds + .25f) return false;
            boolean ok = current == expected && Math.abs(duration - seconds) <= .08f;
            LOG.info(tag + " partial=" + partial + " before=" + start + " after=" + current
                    + " seconds=" + duration + " result=" + (ok ? "PASS" : "FAIL"));
            if (partial || !ok) return true;
            partial = true;
            start(tracker.getMaxAmmo() - 1, now);
            return false;
        }
    }
}
