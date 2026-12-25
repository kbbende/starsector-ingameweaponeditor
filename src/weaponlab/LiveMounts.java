package weaponlab;

import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.loading.ProjectileWeaponSpecAPI;
import java.util.*;
import weaponlab.CampaignWeapons.Entry;
import weaponlab.CampaignWeapons.Settings;
import static weaponlab.Handling.Stat.*;

/** Refresh only on explicit edits. Any pending phase changes die with this engine. */
final class LiveMounts {
    private static final String KEY = "shared_weapon_lab.mounts";
    private final Map<WeaponAPI, MountCache> pending = new IdentityHashMap<>();
    private final Map<WeaponAPI, Integer> held = new IdentityHashMap<>();

    static void advance(CombatEngineAPI engine) {
        if (engine == null || engine.isPaused() || !(engine.getCustomData().get(KEY) instanceof LiveMounts state)) return;
        state.pending.entrySet().removeIf(item -> {
            WeaponAPI gun = item.getKey();
            if (!engine.isEntityInPlay(gun.getShip())) return true;
            if (busy(gun)) return false;
            item.getValue().commit();
            return true;
        });
    }

    private static boolean busy(WeaponAPI gun) {
        return gun.isFiring() || gun.isInBurst() || gun.getChargeLevel() > 0 || gun.getCooldownRemaining() > 0;
    }

    static void change(CombatEngineAPI engine, Entry entry, Settings before, Settings next) {
        if (engine == null || before.equals(next)) return;
        var state = (LiveMounts) engine.getCustomData().computeIfAbsent(KEY, k -> new LiveMounts());
        List<Runnable> changes = new ArrayList<>();
        for (ShipAPI ship : engine.getShips()) {
            for (WeaponAPI gun : ship.getAllWeapons()) {
                if (!entry.id().equals(gun.getId())) continue;
                if (gun.getSpec() != entry.spec())
                    throw new IllegalArgumentException("This mount has a custom spec. Edit it outside combat.");
                try {
                    state.plan(gun, before, next, changes);
                } catch (IllegalStateException unsupported) {
                    CampaignWeapons.LOG.warn("[SWL-UI] Unsupported mount " + gun.getId(), unsupported);
                    throw new IllegalArgumentException("Unsupported live mount. Edit it outside combat.", unsupported);
                }
            }
        }
        changes.forEach(Runnable::run);
    }

    private void plan(WeaponAPI gun, Settings before, Settings next, List<Runnable> changes) {
        MountCache immediate = new MountCache();
        // RC9 can keep an acquired ship after PD_ONLY or a range reduction.
        // Forget that target without toggling the group or touching custom AI.
        boolean shorter = before.base() != null && next.base().range() < before.base().range();
        if (shorter || before.handling().pointDefense() != next.handling().pointDefense()) {
            var group = gun.getShip().getWeaponGroupFor(gun);
            if (group != null && group.isUsingDefaultAI(gun)) {
                var ai = group.getAutofirePlugin(gun);
                if (ai != null) changes.add(ai::forceOff);
            }
        }
        if (before.base() != null && (before.base().flux() != next.base().flux()
                || before.handling().barrelMode() != next.handling().barrelMode())) {
            int barrels = 1;
            if (gun.getSpec() instanceof ProjectileWeaponSpecAPI p) {
                barrels = WeaponRates.barrels(p);
                if ("LINKED".equals(p.getBarrelModeString()) && gun.getSlot().isHardpoint())
                    barrels = Math.max(1, p.getHardpointFireOffsets().size());
            }
            immediate.cost(gun, next.base().flux() * barrels);
        }
        if (gun.isBeam() && before.base() != null) {
            boolean damage = before.base().damage() != next.base().damage();
            boolean type = before.handling().type() != next.handling().type();
            boolean emp = before.handling().emp() != next.handling().emp();
            if (damage || type || emp) changes.add(() -> {
                List<BeamAPI> beams = gun.getBeams();
                updateDamage(gun.getDamage(), next, 1, damage, type, emp);
                for (BeamAPI beam : beams)
                    updateDamage(beam.getDamage(), next, beams.size(), damage, type, emp);
            });
        }
        if (before.cycle() instanceof FiringCycle.Gun old && next.cycle() instanceof FiringCycle.Gun g
                && old.chargeFlux() != g.chargeFlux()) immediate.chargeCost(gun, g.chargeFlux());
        if (!before.cycle().equals(next.cycle())) {
            MountCache timing = new MountCache();
            timing.cycle(gun, next.cycle());
            changes.add(() -> {
                pending.remove(gun);
                if (busy(gun)) pending.put(gun, timing);
                else timing.commit();
            });
        }
        if (!gun.isBeam() && next.handling().stats().containsKey(MIN)) {
            for (var stat : List.of(MIN, MAX, BUILD, DECAY)) {
                if (Objects.equals(before.handling().stats().get(stat), next.handling().stats().get(stat))) continue;
                immediate.spread(gun, next.handling());
                break;
            }
        }
        changes.add(immediate::commit);
        if (!before.ammo().equals(next.ammo())) changes.add(() -> ammo(gun, next.ammo()));
    }

    private static void updateDamage(DamageAPI packet, Settings next, int count,
                                     boolean damage, boolean type, boolean emp) {
        if (packet == null) return;
        if (damage) packet.setDamage(next.base().damage() / count);
        if (type) packet.setType(next.handling().type());
        if (emp) packet.setFluxComponent(next.handling().emp());
    }

    static int capacity(int base, StatBonus bonus) {
        if (base == Ammo.UNLIMITED || bonus == null) return base;
        return Math.max(0, (int) ((int) (base * bonus.getBonusMult()) + bonus.getFlatBonus()));
    }

    private void ammo(WeaponAPI gun, Ammo next) {
        AmmoTrackerAPI tracker = gun.getAmmoTracker();
        var stats = gun.getShip().getMutableStats();
        StatBonus bonus = switch (gun.getType()) {
            case BALLISTIC -> stats.getBallisticAmmoBonus();
            case ENERGY -> stats.getEnergyAmmoBonus();
            case MISSILE -> stats.getMissileAmmoBonus();
            default -> null;
        };
        int max = capacity(next.capacity(), bonus);
        int rounds = tracker.getAmmo();
        float fraction = tracker.getReloadProgress();
        if (!next.limited() && tracker.usesAmmo()) held.put(gun, rounds);
        if (next.limited() && held.containsKey(gun)) rounds = held.remove(gun);
        tracker.setMaxAmmo(max);
        tracker.setAmmo(next.limited() ? Math.min(rounds, max) : Ammo.UNLIMITED);
        // RC9 recomputes seconds per batch only on the rate setter.
        tracker.setReloadSize(next.batch());
        tracker.setAmmoPerSecond(next.perSecond());
        tracker.setReloadProgress(next.regenerates() && tracker.getAmmo() < max ? fraction : 0f);
    }
}
