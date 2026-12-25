package weaponlab;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.loading.ProjectileSpecAPI;
import com.fs.starfarer.api.loading.ProjectileWeaponSpecAPI;

/** A reversible edit of ordinary ballistic projectile specs, on the combat thread. */
final class WeaponEdit {
    static final String SELECTED = "lightac";
    static final String CONTROL = "lightmortar";
    static final Values EDIT = new Values(137f, 1150f, 1150f, 93f);

    record Values(float damage, float range, float projectileRange, float flux) {
        static Values read(ProjectileWeaponSpecAPI spec) {
            ProjectileSpecAPI shot = projectile(spec);
            return new Values(shot.getDamage().getBaseDamage(), spec.getMaxRange(),
                    shot.getMaxRange(), spec.getEnergyPerShot());
        }
    }

    static ProjectileWeaponSpecAPI spec(String id) {
        return (ProjectileWeaponSpecAPI) Global.getSettings().getWeaponSpec(id);
    }

    static ProjectileSpecAPI projectile(ProjectileWeaponSpecAPI weapon) {
        if (weapon.getProjectileSpec() instanceof ProjectileSpecAPI shot) return shot;
        throw new IllegalStateException(weapon.getWeaponId() + " requires an ordinary projectile");
    }

    private static CombatEngineAPI owner;
    private static CampaignWeapons temporary;

    static CampaignWeapons session(CombatEngineAPI engine) {
        resetOtherCombat(engine);
        if (temporary == null) {
            temporary = CampaignWeapons.temporary(engine);
            owner = engine;
        }
        return temporary;
    }

    static void apply(CombatEngineAPI engine, String id, Values values) {
        CampaignWeapons lab = session(engine);
        var entry = lab.entry(id);
        var old = lab.values(entry);
        lab.apply(entry, new CampaignWeapons.Settings(values, old.ammo(), old.cycle(), old.handling()));
    }

    static void reset(CombatEngineAPI engine) {
        if (temporary != null && owner == engine && temporary.modified(SELECTED))
            temporary.reset(temporary.entry(SELECTED));
    }

    static void resetOtherCombat(CombatEngineAPI engine) {
        if (temporary != null && owner != engine) close(owner);
    }

    static void close(CombatEngineAPI engine) {
        if (temporary == null || owner != engine) return;
        temporary.restoreSpecs();
        temporary = null;
        owner = null;
    }
}
