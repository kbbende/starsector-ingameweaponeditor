package weaponlab;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.input.InputEventAPI;
import java.util.*;
import org.lwjgl.util.vector.Vector2f;
import static weaponlab.WeaponDraft.Field.*;
import static weaponlab.BattleProbe.*;

/** Additional isolated lanes in the debug mission only. Uses the real editor session. */
public final class LiveProbe extends BaseEveryFrameCombatPlugin {
    private final Set<DamagingProjectileAPI> seen = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<String,WeaponAPI> mounts = new LinkedHashMap<>();
    private final Map<String,Integer> shots = new HashMap<>();
    private CampaignWeapons lab;
    private ShipAPI target;
    private float elapsed, lastHP, sampleTime, sampleFlux;
    private int phase, burst, charge, limit, ammo, recovery;
    private boolean done;
    private WeaponAPI free;
    private BeamAPI ray;
    private float now;

    private void log(String s) { Global.getLogger(LiveProbe.class).info("[SWL-10] t=" + now + " " + s); }

    private WeaponAPI add(CombatEngineAPI e, String id, int lane) {
        var member = BattleAudit.member(id, 0);
        var ship = e.getFleetManager(0).spawnFleetMember(member, new Vector2f(-1900, lane * 430), 0, 0);
        prepare(ship);
        var gun = ship.getAllWeapons().stream().filter(g -> id.equals(g.getId())).findFirst().orElseThrow();
        mounts.put(id, gun);
        return gun;
    }

    private void edit(String id, Object... fields) {
        var entry = lab.entry(id);
        var draft = new WeaponDraft(entry.original(), lab.values(entry));
        for (int i = 0; i < fields.length; i += 2)
            draft.edit((WeaponDraft.Field) fields[i], fields[i + 1].toString());
        var engine = Global.getCombatEngine();
        engine.setPaused(true);
        try {
            if (fields.length == 0) lab.reset(entry);
            else lab.apply(entry, draft.settings());
        } finally { engine.setPaused(false); }
    }

    private static void fire(WeaponAPI gun) {
        gun.setForceNoFireOneFrame(false);
        gun.setForceFireOneFrame(true);
    }

    private int count(String id) { return shots.getOrDefault(id, 0); }

    @Override public void advance(float amount, List<InputEventAPI> events) {
        var e = Global.getCombatEngine();
        if (done || e == null || !"swl_firing_range".equals(e.getMissionId()) || e.isPaused()
                || e.getPlayerShip() == null) return;
        try {
            elapsed += amount;
            if (elapsed < .35f) return;
            now = elapsed - 1.15f;
            if (lab == null) {
                lab = WeaponEdit.session(e);
                free = add(e, "taclaser", -2);
                add(e, "taclaser", 1);
                add(e, "lightdualac", 2);
                add(e, "railgun", 3);
                add(e, "arbalest", 4).getShip().getMutableStats().getBallisticWeaponFluxCostMod().modifyMult("test", .8f);
                add(e, "pdburst", 5);
                target = e.getFleetManager(1).spawnShipOrWing("swl_range_ship", new Vector2f(-1550, 430), 180);
                prepare(target);
                lastHP = target.getHitpoints();
                log("START");
            }
            int lane = 0;
            for (var gun : mounts.values()) pin(gun.getShip(), -1900, ++lane * 430, 0);
            pin(target, -1550, 430, 180);
            pin(free.getShip(), -1900, -860, 0);
            if (now < 0) return;
            for (var p : e.getProjectiles()) {
                var g = p.getWeapon();
                if (g == null || mounts.get(g.getId()) != g || !seen.add(p)) continue;
                int n = shots.merge(g.getId(), 1, Integer::sum);
                log("SHOT id=" + g.getId() + " n=" + n + " damage=" + p.getBaseDamageAmount()
                        + " flux=" + g.getShip().getCurrFlux() + " spread=" + g.getCurrSpread());
            }
            beam(mounts.get("taclaser"));
            burst(mounts.get("lightdualac"));
            charge(mounts.get("railgun"));
            limit(mounts.get("arbalest"));
            ammo(mounts.get("pdburst"));
            if (now > 5.7f) {
                done = true;
                for (String id : mounts.keySet()) if (lab.modified(id)) edit(id);
                log("END counts=" + shots);
            }
        } catch (RuntimeException ex) {
            done = true;
            Global.getLogger(LiveProbe.class).error("[SWL-10] FAILED", ex);
        }
    }

    private void beam(WeaponAPI gun) {
        if (now < 3.8f) { fire(gun); fire(free); }
        if (gun.getBeams().isEmpty()) return;
        BeamAPI current = gun.getBeams().get(0);
        float hp = target.getHitpoints();
        if (hp < lastHP) log("TICK phase=" + phase + " damage=" + current.getDamage().getBaseDamage()
                + " hull=" + (lastHP - hp) + " same=" + (ray == null || current == ray));
        lastHP = hp;
        if (phase > 3 || now < .55f + phase) return;
        float flux = gun.getShip().getCurrFlux();
        if (phase > 0) log("BEAM phase=" + phase + " rate=" + ((flux - sampleFlux) / (now - sampleTime))
                + " range=" + gun.getRange() + " length=" + free.getBeams().get(0).getLength() + " same=" + (ray == current));
        ray = current;
        sampleTime = now;
        sampleFlux = flux;
        if (phase == 1) edit("taclaser", DAMAGE, 180, RANGE, 1250, FLUX, 95);
        if (phase == 2) edit("taclaser");
        phase++;
    }

    private void burst(WeaponAPI gun) {
        int n = count("lightdualac");
        if (n == 0 || now >= 1.3f && now < 2 && n == 2 || now >= 3.2f && now < 4 && n == 5) fire(gun);
        if (burst == 0 && n == 1) {
            log("BURST active=" + gun.isInBurst());
            edit("lightdualac", DAMAGE, 95, FLUX, 65, SHOTS, 3, SPACING, .20f, BUILD, 6, DECAY, 4);
            burst++;
        }
        if (burst == 1 && now > .85f + recovery * .3f) {
            log("RECOVERY spread=" + gun.getCurrSpread());
            if (++recovery == 2) burst++;
        }
        if (burst == 2 && n == 5) { edit("lightdualac"); burst++; }
    }

    private void charge(WeaponAPI gun) {
        int n = count("railgun");
        if (n == 0 || now > 1.2f && n == 1 || now > 2.8f && n == 2) fire(gun);
        if (charge == 0 && gun.getChargeLevel() > .35f) {
            log("CHARGE level=" + gun.getChargeLevel());
            edit("railgun", UP, .30f, DAMAGE, 113, FLUX, 107);
            charge++;
        }
        if (charge == 1 && n == 2) { edit("railgun"); charge++; }
    }

    private void limit(WeaponAPI gun) {
        var ship = gun.getShip();
        if (limit == 0) {
            edit("arbalest", FLUX, 230);
            ship.getFluxTracker().setCurrFlux(ship.getMaxFlux() - 160);
            limit++;
        }
        if (limit == 1 && now > .5f) {
            log("LIMIT shots=" + count("arbalest") + " room=" + (ship.getMaxFlux() - ship.getCurrFlux())
                    + " cost=" + gun.getFluxCostToFire());
            ship.getFluxTracker().setCurrFlux(ship.getMaxFlux() - 220);
            limit++;
        }
        if (count("arbalest") == 0 && now < 1.5f) fire(gun);
        if (limit == 2 && count("arbalest") > 0) {
            log("PAID cost=" + (ship.getCurrFlux() - (ship.getMaxFlux() - 220)) + " overload=" + ship.getFluxTracker().isOverloaded());
            edit("arbalest");
            limit++;
        }
    }

    private void ammo(WeaponAPI gun) {
        var tracker = gun.getAmmoTracker();
        if (ammo == 0) {
            tracker.setAmmo(2);
            tracker.setReloadProgress(.4f);
            edit("pdburst", CAPACITY, 8, BATCH, 2, RATE, 2);
        } else if (ammo == 1 && tracker.getAmmo() > 2) {
            edit("pdburst", CAPACITY, 3);
        } else if (ammo == 2) {
            edit("pdburst");
        } else if (ammo == 3) {
            gun.getShip().getMutableStats().getEnergyAmmoBonus().modifyPercent("test", 50);
            edit("pdburst", CAPACITY, 6);
        } else if (ammo == 4) {
            gun.getShip().getMutableStats().getEnergyAmmoBonus().unmodify("test");
            edit("pdburst");
        } else return;
        log("AMMO stage=" + ++ammo + " held=" + tracker.getAmmo() + " cap=" + tracker.getMaxAmmo()
                + " batch=" + tracker.getReloadSize() + " rate=" + tracker.getAmmoPerSecond()
                + " progress=" + tracker.getReloadProgress());
    }
}
