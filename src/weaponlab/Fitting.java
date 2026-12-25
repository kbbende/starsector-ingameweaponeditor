package weaponlab;

import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.characters.MutableCharacterStatsAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.loading.specs.BaseWeaponSpec;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import weaponlab.CampaignWeapons.Entry;

/** Check the committed player fleet. Never refit a variant or change a live spec to preview a draft. */
final class Fitting {
    record Impact(int ships, int mounts, String ship, int before, int after, int blocked) {
        String description() {
            if (ships == 0) return "No paid mounts in the active fleet.";
            return mounts + " mounts on " + ships + " ships. " + ship + " spare OP " + before + " -> " + after
                    + (blocked == 0 ? "." : ". Blocked on " + blocked + ".");
        }
        void requireSafe() {
            if (blocked > 0) throw new IllegalArgumentException(ship + " needs " + -after
                    + " more OP. Free up points before changing the cost.");
        }
    }

    private record Cost(WeaponSpecAPI current, WeaponSpecAPI draft) {}
    private final Map<String, Cost> costs = new LinkedHashMap<>();
    private final MutableCharacterStatsAPI commander;
    private Impact result = new Impact(0, 0, "", 0, 0, 0);

    private Fitting(SectorAPI sector, Map<Entry, Float> changes) {
        var fleet = sector.getPlayerFleet();
        commander = fleet.getCommanderStats();
        changes.forEach((entry, cost) -> {
            BaseWeaponSpec current = (BaseWeaponSpec) entry.spec();
            if (current.getOrdnancePointCost(null) == cost) {
                costs.put(entry.id(), new Cost(current, current));
                return;
            }
            WeaponSpecAPI copy = (WeaponSpecAPI) current.clone();
            if (copy == null || copy == current) throw new IllegalArgumentException("Cannot preview this OP cost safely.");
            copy.setOrdnancePointCost(cost);
            costs.put(entry.id(), new Cost(current, copy));
        });
        for (var member : fleet.getFleetData().getMembersListCopy()) {
            if (member.isFighterWing()) continue;
            inspect(member.getVariant(), member.getShipName(), new IdentityHashMap<>());
        }
    }

    static Impact preview(SectorAPI sector, Map<Entry, Float> changes) {
        try {
            return new Fitting(sector, changes).result;
        } catch (RuntimeException error) {
            CampaignWeapons.LOG.warn("[SWL-CAM] OP preview unavailable", error);
            throw new IllegalArgumentException("Cannot check active fleet OP. Cost changes are locked.", error);
        }
    }

    static boolean unsafe(int before, int after) {
        return after < 0 && after < before;
    }

    private void inspect(ShipVariantAPI variant, String name, Map<ShipVariantAPI, Boolean> seen) {
        if (variant == null || seen.put(variant, true) != null) return;
        int mounts = 0, extra = 0;
        for (String slot : variant.getNonBuiltInWeaponSlots()) {
            Cost cost = costs.get(variant.getWeaponId(slot));
            if (cost == null) continue;
            var stats = variant.getStatsForOpCosts();
            extra += (int) cost.draft.getOrdnancePointCost(commander, stats)
                    - (int) cost.current.getOrdnancePointCost(commander, stats);
            mounts++;
        }
        if (mounts > 0) {
            int before = variant.getUnusedOP(commander), after = before - extra;
            boolean blocked = unsafe(before, after);
            boolean worst = result.ships == 0 || (blocked && result.blocked == 0)
                    || blocked == (result.blocked > 0) && after < result.after;
            if (name == null || name.isBlank()) name = variant.getHullSpec().getHullName();
            if (name.length() > 25) name = name.substring(0, 22) + "...";
            result = new Impact(result.ships + 1, result.mounts + mounts, worst ? name : result.ship,
                    worst ? before : result.before, worst ? after : result.after, result.blocked + (blocked ? 1 : 0));
        }
        for (String slot : variant.getModuleSlots()) inspect(variant.getModuleVariant(slot), name, seen);
    }
}
