package weaponlab;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.combat.WeaponAPI.AIHints;
import com.fs.starfarer.api.input.InputEventAPI;
import java.util.*;
import org.lwjgl.util.vector.Vector2f;

/** Isolated from the forced-fire lanes. The stock group decides whether and when to fire. */
public final class AutofireProbe extends BaseEveryFrameCombatPlugin {
    private static final String ID = "lightag";
    private CombatEngineAPI engine;
    private CampaignWeapons lab;
    private ShipAPI ship, target;
    private WeaponAPI gun;
    private WeaponGroupAPI group;
    private AutofireAIPlugin ai;
    private float elapsed;
    private int phase = -1, decisions, tracked, shots;
    private int missiles;
    private CombatEntityAPI incoming;
    private boolean done;
    private final Set<DamagingProjectileAPI> seen = Collections.newSetFromMap(new IdentityHashMap<>());

    private static void log(String s) {
        Global.getLogger(AutofireProbe.class).info("[SWL-AI] " + s);
    }

    private void start() {
        lab = WeaponEdit.session(engine);
        new PayloadAudit().inventory(lab);
        ship = engine.getFleetManager(0).spawnFleetMember(BattleAudit.member(ID, 0), new Vector2f(900, -2100), 0, 0);
        target = engine.getFleetManager(1).spawnShipOrWing("swl_range_ship", new Vector2f(1950, -2100), 180);
        BattleProbe.prepare(ship);
        BattleProbe.prepare(target);
        gun = ship.getAllWeapons().stream().filter(g -> ID.equals(g.getId())).findFirst().orElseThrow();
        group = ship.getWeaponGroupFor(gun);
        ai = group.getAutofirePlugin(gun);
        group.toggleOn();
        log("START id=" + ID + " distance=1050 stock=" + group.isUsingDefaultAI(gun) + " mode=" + lab.entry(ID).originalHandling().pointDefense());
    }

    private void change(int step) {
        if (phase >= 0) log("SAMPLE phase=" + phase + " range=" + gun.getRange() + " mode=" + PointDefense.read(gun.getSpec().getAIHints())
                + " only=" + gun.hasAIHint(AIHints.PD_ONLY) + " auto=" + group.isAutofiring() + " tracked=" + tracked
                + " missiles=" + missiles + " decisions=" + decisions + " shots=" + shots + " flux=" + ship.getCurrFlux());
        phase = step;
        shots = decisions = tracked = missiles = 0;
        if (step == 0) return;
        if (step == 8) { done = true; return; }
        if (step == 3) {
            incoming = engine.spawnProjectile(target, null, "reaper", new Vector2f(1660, -2100), 180, new Vector2f());
            return;
        }
        if (step == 4 && engine.isEntityInPlay(incoming)) engine.removeEntity(incoming);
        var entry = lab.entry(ID);
        engine.setPaused(true);
        try {
            if (step == 7) lab.reset(entry);
            else {
                var draft = new WeaponDraft(entry.original(), lab.values(entry));
                draft.edit(WeaponDraft.Field.RANGE, "1350");
                draft.pointDefense = switch (step) {
                    case 2 -> PointDefense.ONLY;
                    case 4 -> PointDefense.DEFENSE;
                    case 5 -> PointDefense.DUAL;
                    default -> PointDefense.STANDARD;
                };
                lab.apply(entry, draft.settings());
            }
        } finally { engine.setPaused(false); }
    }

    @Override public void advance(float amount, List<InputEventAPI> events) {
        engine = Global.getCombatEngine();
        if (done || engine == null || !"swl_firing_range".equals(engine.getMissionId()) || engine.isPaused()
                || engine.getPlayerShip() == null) return;
        try {
            elapsed += amount;
            if (elapsed < .35f) return;
            if (ship == null) start();
            BattleProbe.pin(target, 1950, -2100, 180);
            ship.getLocation().set(900, -2100);
            ship.getVelocity().set(0, 0);
            ship.setFacing(0);
            ship.setAngularVelocity(0);
            if (ai.getTargetShip() == target) tracked++;
            if (ai.getTargetMissile() != null && ai.getTargetMissile() == incoming) missiles++;
            if (ai.shouldFire()) decisions++;
            for (var p : engine.getProjectiles()) if (p.getWeapon() == gun && seen.add(p)) shots++;
            int step = (int) ((elapsed - .35f) / 1.02f);
            if (step != phase) change(step);
        } catch (RuntimeException error) {
            done = true;
            Global.getLogger(AutofireProbe.class).error("[SWL-AI] FAILED", error);
        }
    }
}
