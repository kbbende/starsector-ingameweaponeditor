package weaponlab;

import com.fs.starfarer.api.loading.MissileSpecAPI;
import com.fs.starfarer.api.loading.ProjectileWeaponSpecAPI;
import com.fs.starfarer.loading.specs.privatesuper;
import java.util.Map;
import java.util.Set;
import static weaponlab.Handling.Stat.*;
import static weaponlab.Handling.Flag.*;

/** The RC9 loader clones a missile for each launcher, but may reuse its hull and engine. */
record MissileSupport(String reason, boolean engine, boolean armor) {
    private static final String BREACH = "com.fs.starfarer.api.impl.combat.BreachOnHitEffect";
    private static final Set<String> SIMPLE = Set.of("MISSILE", "ROCKET", "HEATSEEKER");

    static void index(Map<Object, String> owners, String id, MissileSpecAPI m) {
        var hull = m.getHullSpec();
        for (Object part : new Object[] {m, m.getDamage(), m.getExplosionSpec(), hull,
                hull == null ? null : hull.getEngineSpec(),
                hull instanceof privatesuper h ? h.getArmorSpec() : null}) {
            if (part != null) owners.merge(part, id, (a, b) -> a.equals(b) ? a : "");
        }
    }

    private static MissileSupport locked(String reason) {
        return new MissileSupport(reason, false, false);
    }

    static MissileSupport inspect(ProjectileWeaponSpecAPI w, MissileSpecAPI m, Map<Object, String> owners) {
        String id = w.getWeaponId();
        var blast = m.getExplosionSpec();
        var damage = m.getDamage();
        var hull = m.getHullSpec();
        if (!id.equals(owners.get(m)) || !id.equals(owners.get(damage))
                || blast != null && !id.equals(owners.get(blast)))
            return locked("Shared missile data. Only launcher settings are editable.");
        if (m.getOnFireClassName() != null || m.getOnHitClassName() != null && !BREACH.equals(m.getOnHitClassName())
                || w.getEveryFrameClassName() != null || blast != null && blast.getEffect() != null)
            return locked("Scripted payload. Only launcher settings are editable.");
        if (m.getTypeString() == null || !SIMPLE.contains(m.getTypeString()))
            return locked("Special payload (" + m.getTypeString() + "). Only launcher settings are editable.");
        var derived = w.getDerivedStats();
        int barrels = WeaponRates.barrels(w);
        if (derived == null || derived.getDamagePerShot() != damage.getBaseDamage() * barrels
                || derived.getEmpPerShot() != damage.getFluxComponent() * barrels
                || damage.getBaseDamage() == 0 && damage.getFluxComponent() == 0
                || blast != null && (blast.getMaxDamage() != damage.getBaseDamage()
                || blast.getDamageType() != damage.getType()))
            return locked("Custom damage model. Only launcher settings are editable.");
        boolean ownHull = id.equals(owners.get(hull));
        return new MissileSupport(null, ownHull && id.equals(owners.get(hull.getEngineSpec())),
                ownHull && hull instanceof privatesuper h && id.equals(owners.get(h.getArmorSpec())));
    }

    void read(MissileSpecAPI m, Map<Handling.Stat, Float> stats, Map<Handling.Flag, Boolean> flags) {
        stats.put(EMP, m.getDamage().getFluxComponent());
        stats.put(IMPACT, m.getImpactStrength());
        stats.put(LAUNCH, m.getLaunchSpeed());
        stats.put(FLIGHT, m.getMaxFlightTime());
        stats.put(ARM, m.getArmingTime());
        stats.put(FLAMEOUT, m.getFlameoutTime());
        stats.put(FADE, m.getFadeTime());
        flags.put(FIZZLE, m.isFizzleOnReachingWeaponRange());
        if (engine) {
            var drive = m.getHullSpec().getEngineSpec();
            stats.put(TOP_SPEED, drive.getMaxSpeed());
            stats.put(ACCEL, drive.getAcceleration());
            stats.put(BRAKE, drive.getDeceleration());
            stats.put(STEER, drive.getMaxTurnRate());
            stats.put(TURN_ACCEL, drive.getTurnAcceleration());
        }
        if (armor) stats.put(MISSILE_HP, m.getHullSpec().getHitpoints());
        var blast = m.getExplosionSpec();
        if (blast != null) {
            stats.put(RADIUS, blast.getRadius());
            stats.put(CORE, blast.getCoreRadius());
            stats.put(EDGE, blast.getMinDamage());
            stats.put(BLAST_TIME, blast.getDuration());
        }
    }

    static void write(MissileSpecAPI m, Handling.Stat field, float value) {
        switch (field) {
            case EMP -> m.getDamage().setFluxComponent(value);
            case IMPACT -> m.setImpactStrength(value);
            case LAUNCH -> m.setLaunchSpeed(value);
            case FLIGHT -> m.setMaxFlightTime(value);
            case ARM -> m.setArmingTime(value);
            case FLAMEOUT -> m.setFlameoutTime(value);
            case FADE -> m.setFadeTime(value);
            case TOP_SPEED -> m.getHullSpec().getEngineSpec().setMaxSpeed(value);
            case ACCEL -> m.getHullSpec().getEngineSpec().setAcceleration(value);
            case BRAKE -> m.getHullSpec().getEngineSpec().setDeceleration(value);
            case STEER -> m.getHullSpec().getEngineSpec().setMaxTurnRate(value);
            case TURN_ACCEL -> m.getHullSpec().getEngineSpec().setTurnAcceleration(value);
            // ShipHullSpecAPI exposes only getHitpoints(). This is RC9's "proj hitpoints" loader write.
            case MISSILE_HP -> ((privatesuper) m.getHullSpec()).getArmorSpec().o00000(value);
            case RADIUS -> m.getExplosionSpec().setRadius(value);
            case CORE -> m.getExplosionSpec().setCoreRadius(value);
            case EDGE -> m.getExplosionSpec().setMinDamage(value);
            case BLAST_TIME -> m.getExplosionSpec().setDuration(value);
            default -> throw new IllegalArgumentException("Invalid missile field " + field);
        }
    }
}
