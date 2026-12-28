package weaponlab;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.input.InputEventAPI;
import java.util.*;
import org.lwjgl.util.vector.Vector2f;
import static weaponlab.WeaponDraft.Field.*;

/** Test-only. Runs in the disposable range mission, never in campaign combat. */
public final class CompatibilityProbe extends BaseEveryFrameCombatPlugin {
    private static void log(String text) {
        Global.getLogger(CompatibilityProbe.class).info("[SWL-14] " + text);
    }

    private CampaignWeapons lab;
    private float elapsed;
    private boolean done;
    private final List<Lane> lanes = new ArrayList<>();

    private void audit() {
        var filters = new CampaignFilters();
        filters.index(lab.catalog);
        var counts = new TreeMap<String, int[]>();
        int failed = 0;
        for (var entry : lab.catalog) {
            var mod = entry.spec().getSourceMod();
            String source = mod == null ? "vanilla" : mod.getId();
            var n = counts.computeIfAbsent(source, k -> new int[7]);
            n[0]++;
            String query = switch (source) {
                case "istl_dassaultmikoyan" -> "dme";
                case "uaf" -> "uaf";
                default -> "vanilla";
            };
            if (filters.matches(entry, new String[]{query})) n[1]++;
            if (!entry.editable()) continue;
            n[2]++;
            if (entry.direct()) n[3]++;
            try {
                var original = entry.original();
                var draft = new WeaponDraft(original, original);
                if (!original.equals(draft.settings())) throw new IllegalStateException("draft changed baseline");
                if (entry.baseline() == null || mod == null) continue;
                float range = entry.baseline().range() + 11;
                draft.edit(RANGE, WeaponDraft.format(range));
                draft.edit(FLUX, WeaponDraft.format(entry.baseline().flux() + 7));
                if (entry.direct()) draft.edit(DAMAGE, WeaponDraft.format(entry.baseline().damage() + 11));
                var edited = draft.settings();
                var fields = CampaignWeapons.serialize(entry, edited, original);
                if (!entry.effective(fields).equals(edited) || CampaignWeapons.inactiveReason(entry, fields) != null)
                    throw new IllegalStateException("invalid override " + fields);
                lab.apply(entry, edited);
                if (!CampaignWeapons.Entry.read(entry.spec()).equals(edited.base()))
                    throw new IllegalStateException("base readback");
                lab.reset(entry);
                if (!CampaignWeapons.Entry.read(entry.spec()).equals(original.base())
                        || !Objects.equals(WeaponRates.snapshot(entry.spec()), entry.originalRates())
                        || !original.handling().equals(entry.liveHandling()))
                    throw new IllegalStateException("reset readback");
                if (!FiringCycle.read(entry.spec()).equals(original.cycle()) || !Ammo.read(entry.spec()).equals(original.ammo()))
                    throw new IllegalStateException("cycle or ammo changed");
                n[4]++;
                if (entry.beam()) n[5]++;
                if (original.cycle() instanceof FiringCycle.Gun g && g.shots() == 0) n[6]++;
            } catch (RuntimeException error) {
                failed++;
                log("REJECT id=" + entry.id() + " cause=" + error);
                if (lab.modified(entry.id())) lab.reset(entry);
            }
        }
        counts.forEach((s, n) -> log("CAT source=" + s + " total=" + n[0] + " search=" + n[1] +
                " editable=" + n[2] + " direct=" + n[3] + " roundtrips=" + n[4] + " beams=" + n[5] + " zero=" + n[6]));
        log("AUDIT failures=" + failed + " pending=" + lab.count());
    }

    private final class Lane {
        final CampaignWeapons.Entry entry;
        final ShipAPI ship;
        final WeaponAPI gun;
        final int y;
        final Set<DamagingProjectileAPI> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        float flux, damage;
        int phase = -1, rounds;

        Lane(CombatEngineAPI e, String id, int y) {
            this.y = y;
            entry = lab.entry(id);
            ship = e.getFleetManager(0).spawnFleetMember(BattleAudit.member(id, 0), new Vector2f(900, y), 0, 0);
            BattleProbe.prepare(ship);
            gun = ship.getAllWeapons().stream().filter(g -> id.equals(g.getId())).findFirst().orElseThrow();
        }

        void advance(CombatEngineAPI e, int step) {
            BattleProbe.pin(ship, 900, y, 0);
            for (var p : e.getProjectiles()) if (p.getWeapon() == gun && seen.add(p)) {
                rounds++;
                damage += p.getBaseDamageAmount();
            }
            if (step != phase) {
                if (phase >= 0) log("SHOT id=" + entry.id() + " phase=" + phase + " range=" + gun.getRange()
                        + " rounds=" + rounds + " damage=" + damage + " flux=" + (ship.getCurrFlux() - flux)
                        + " modified=" + lab.modified(entry.id()));
                phase = step;
                if (step == 3) return;
                e.setPaused(true);
                try {
                    if (step == 2) lab.reset(entry);
                    if (step == 1) {
                        var draft = new WeaponDraft(entry.original(), lab.values(entry));
                        draft.edit(DAMAGE, "109");
                        draft.edit(FLUX, "43");
                        draft.edit(RANGE, "999");
                        lab.apply(entry, draft.settings());
                    }
                } finally { e.setPaused(false); }
                rounds = 0;
                damage = 0;
                flux = ship.getCurrFlux();
            }
            if (rounds == 0) {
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
                audit();
                lanes.add(new Lane(e, "uaf_pd_reina_ii", 1000));
                lanes.add(new Lane(e, "istl_NTKcannon", 1500));
            }
            int step = (int) ((elapsed - .4f) / 1.8f);
            for (var lane : lanes) lane.advance(e, step);
            if (step == 1 && !e.getCustomData().containsKey("swl14report")) {
                log(lab.exportEdits());
                e.getCustomData().put("swl14report", true);
            }
            done = step == 3;
        } catch (RuntimeException error) {
            done = true;
            Global.getLogger(CompatibilityProbe.class).error("[SWL-14] FAILED", error);
        }
    }
}
