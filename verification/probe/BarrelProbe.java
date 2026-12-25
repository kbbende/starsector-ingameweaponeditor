package weaponlab;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.input.InputEventAPI;
import java.util.*;
import org.lwjgl.util.vector.Vector2f;
import static weaponlab.WeaponDraft.Field.*;

/** Exercise the production draft and live update with an existing mount in each lane. */
public final class BarrelProbe extends BaseEveryFrameCombatPlugin {
    private final List<Lane> lanes = new ArrayList<>();
    private CampaignWeapons lab;
    private float elapsed;
    private boolean done;

    private static void log(String s) {
        Global.getLogger(BarrelProbe.class).info("[SWL-13] " + s);
    }

    private final class Lane {
        final CampaignWeapons.Entry entry;
        final ShipAPI ship;
        final WeaponAPI gun;
        final int y;
        final Set<DamagingProjectileAPI> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        final List<Integer> positions = new ArrayList<>();
        int phase = -1, ammo;
        float flux, damage, preview;

        Lane(CombatEngineAPI e, String id, String slot, int y) {
            entry = lab.entry(id);
            this.y = y;
            var member = BattleAudit.member(id, 0);
            var variant = member.getVariant().clone();
            variant.clearWeapons();
            variant.addWeapon(slot, id);
            variant.autoGenerateWeaponGroups();
            member.setVariant(variant, false, false);
            ship = e.getFleetManager(0).spawnFleetMember(member, new Vector2f(1100, y), 0, 0);
            BattleProbe.prepare(ship);
            if ("heavymg".equals(id)) ship.getMutableStats().getBallisticWeaponFluxCostMod().modifyMult("swl13", .8f);
            gun = ship.getAllWeapons().stream().filter(g -> id.equals(g.getId())).findFirst().orElseThrow();
        }

        void observe(DamagingProjectileAPI p) {
            if (p.getWeapon() != gun || !seen.add(p)) return;
            positions.add(Math.round(p.getSpawnLocation().y - gun.getLocation().y));
            damage += p.getBaseDamageAmount();
        }

        // Change just the pattern after round one, then reset after the third round.
        void midBurst(CombatEngineAPI e) {
            if (phase == 2) return;
            if (positions.isEmpty()) {
                gun.setForceNoFireOneFrame(false);
                gun.setForceFireOneFrame(true);
                return;
            }
            if (positions.size() != new int[]{1, 3, 5}[phase + 1]) return;
            phase++;
            log("mid=" + phase + " mode=" + entry.liveHandling().barrelMode() + " active=" + gun.isInBurst()
                    + " rounds=" + positions.size() + " flux=" + ship.getCurrFlux() + " damage=" + damage);
            if (phase == 2) return;
            e.setPaused(true);
            try {
                if (phase == 1) lab.reset(entry);
                else {
                    var draft = new WeaponDraft(entry.original(), lab.values(entry));
                    draft.barrelMode = BarrelMode.LINKED;
                    lab.apply(entry, draft.settings());
                }
            } finally { e.setPaused(false); }
        }

        void advance(CombatEngineAPI e, int step) {
            BattleProbe.pin(ship, 1100, y, 0);
            for (var p : e.getProjectiles()) observe(p);
            for (var p : new ArrayList<>(e.getMissiles())) if (p.getWeapon() == gun) {
                observe(p);
                e.removeEntity(p);
            }
            if ("heavymg".equals(entry.id())) {
                midBurst(e);
                return;
            }
            if (step != phase) {
                if (phase >= 0) log("id=" + entry.id() + " phase=" + phase + " mode=" + entry.liveHandling().barrelMode()
                        + " rounds=" + positions.size() + " damage=" + damage + " flux=" + (ship.getCurrFlux() - flux)
                        + " ammo=" + (ammo - gun.getAmmo()) + " preview=" + preview
                        + " dps=" + gun.getSpec().getDerivedStats().getDps() + " apiCost=" + gun.getFluxCostToFire()
                        + " modified=" + lab.modified(entry.id()) + " muzzles=" + positions.toString().replace(" ", ""));
                phase = step;
                if (step == 5) return;
                positions.clear();
                damage = 0;
                e.setPaused(true);
                try {
                    if (step == 4) lab.reset(entry);
                    else if (step > 0) {
                        var draft = new WeaponDraft(entry.original(), lab.values(entry));
                        draft.barrelMode = switch (step) {
                            case 1 -> BarrelMode.LINKED;
                            case 2 -> BarrelMode.DUAL;
                            default -> entry.originalHandling().barrelMode() == BarrelMode.ALTERNATING
                                    ? BarrelMode.ALTERNATING_BURST : BarrelMode.ALTERNATING;
                        };
                        if (!entry.originalAmmo().limited()) {
                            draft.limited = true;
                            draft.edit(CAPACITY, "90");
                            draft.edit(BATCH, "1");
                            draft.edit(RATE, "0");
                        }
                        preview = entry.preview(draft.settings()).dps();
                        lab.apply(entry, draft.settings());
                    }
                    if (step == 0 || step == 4) preview = entry.preview(entry.original()).dps();
                } finally { e.setPaused(false); }
                flux = ship.getCurrFlux();
                ammo = gun.getAmmo();
            }
            // The Swarmer has a five-second refire delay. Exercise one full linked burst.
            if (positions.isEmpty() && (entry.missile() == null || phase == 1)) {
                gun.setForceNoFireOneFrame(false);
                gun.setForceFireOneFrame(true);
            }
        }
    }

    @Override public void advance(float amount, List<InputEventAPI> events) {
        var e = Global.getCombatEngine();
        if (done || e == null || !"swl_firing_range".equals(e.getMissionId()) || e.isPaused()
                || e.getPlayerShip() == null) return;
        try {
            elapsed += amount;
            if (elapsed < .4f) return;
            if (lab == null) {
                lab = WeaponEdit.session(e);
                lanes.add(new Lane(e, "heavymg", "WS 002", 500));
                lanes.add(new Lane(e, "heavyac", "WS 001", 950));
                lanes.add(new Lane(e, "lightdualmg", "WS 005", 1450));
                lanes.add(new Lane(e, "swarmer", "WS 003", 1950));
            }
            int step = (int) ((elapsed - .4f) / 1.6f);
            for (var lane : lanes) lane.advance(e, step);
            done = step == 5;
        } catch (RuntimeException error) {
            done = true;
            Global.getLogger(BarrelProbe.class).error("[SWL-13] FAILED", error);
        }
    }
}
