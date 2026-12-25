package weaponlab;

import com.fs.starfarer.api.combat.CollisionClass;
import com.fs.starfarer.api.combat.DamageType;
import com.fs.starfarer.api.loading.BeamWeaponSpecAPI;
import com.fs.starfarer.api.loading.MissileSpecAPI;
import com.fs.starfarer.api.loading.ProjectileSpecAPI;
import com.fs.starfarer.api.loading.ProjectileSpawnType;
import com.fs.starfarer.api.loading.ProjectileWeaponSpecAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static com.fs.starfarer.api.combat.CollisionClass.*;
import static weaponlab.Handling.Stat.*;
import static weaponlab.Handling.Flag.*;

/** Only present attributes can be edited. The aiming and projectile defaults may differ in mods. */
record Handling(Map<Stat, Float> stats, Map<Flag, Boolean> flags, DamageType type,
                DamageType displayType, float aimSpeed) {
    enum Stat {
        MIN("minSpread"), MAX("maxSpread"), BUILD("spreadPerShot"), DECAY("spreadRecovery"),
        TURN("turnRate"), ACCURACY("autofireAccuracy"), ARC("extraArc"), PD_MODE("pointDefense"),
        BARREL_MODE("barrelMode"), EMP("emp"), IMPACT("impact"),
        SPEED("projectileSpeed"), BEAM_SPEED("beamSpeed"), HEALTH("projectileHp"), FADE("fadeSeconds"),
        OP("opCost"), LAUNCH("launchSpeed"), FLIGHT("flightSeconds"), ARM("armSeconds"),
        FLAMEOUT("flameoutSeconds"), TOP_SPEED("missileSpeed"), ACCEL("acceleration"), BRAKE("deceleration"),
        STEER("missileTurn"), TURN_ACCEL("turnAcceleration"), MISSILE_HP("missileHp"),
        RADIUS("blastRadius"), CORE("blastCore"), EDGE("blastEdge"), BLAST_TIME("blastSeconds");

        final String key;
        Stat(String key) { this.key = key; }

        boolean valid(float v) {
            if (!Float.isFinite(v)) return false;
            return switch (this) {
                case SPEED, BEAM_SPEED, HEALTH, FLIGHT, TOP_SPEED, MISSILE_HP, RADIUS, BLAST_TIME -> v > 0;
                case OP -> v >= 0 && v <= 9999 && v == (int) v;
                case MIN, MAX, ARC -> v >= 0 && v <= 360;
                case PD_MODE -> PointDefense.from(v) != null;
                case BARREL_MODE -> BarrelMode.from(v) != null;
                case ACCURACY -> true; // Signed additive AI adjustment.
                default -> v >= 0;
            };
        }
    }

    enum Flag {
        FIZZLE("fizzleAtRange", "Fizzle at range"),
        BONUS("speedBonuses", "Speed bonuses"),
        PASS_MISSILES("passMissiles", "Pass missiles"),
        PASS_FIGHTERS("passFighters", "Pass fighters"),
        KILLS_ONLY("fighterKillsOnly", "Only on fighter kill"),
        HIT_EFFECT("onPassEffect", "Effect on pass"),
        PIERCE_FIGHTERS("pierceFighters", "Pierce fighters", FIGHTER),
        PIERCE_MISSILES("pierceMissiles", "Pierce missiles", MISSILE_FF, MISSILE_NO_FF),
        PIERCE_SHOTS("pierceShots", "Pierce shots", PROJECTILE_FF, PROJECTILE_NO_FF, PROJECTILE_FIGHTER),
        PIERCE_ROCKS("pierceAsteroids", "Pierce asteroids", ASTEROID);

        final String key, label;
        final Set<CollisionClass> classes;
        Flag(String key, String label, CollisionClass... classes) {
            this.key = key;
            this.label = label;
            this.classes = Set.of(classes);
        }
    }

    // Save codes 1..4 are fixed independently of the game's enum order. OTHER is baseline-only.
    static final List<DamageType> TYPES = List.of(DamageType.KINETIC, DamageType.HIGH_EXPLOSIVE,
            DamageType.FRAGMENTATION, DamageType.ENERGY);

    Handling {
        stats = Map.copyOf(stats);
        flags = Map.copyOf(flags);
    }

    BarrelMode barrelMode() { return BarrelMode.from(stats.get(BARREL_MODE)); }
    PointDefense pointDefense() { return PointDefense.from(stats.get(PD_MODE)); }

    float emp() { return stats.getOrDefault(EMP, 0f); }

    float travelSeconds(float range) {
        float speed = stats.getOrDefault(SPEED, stats.getOrDefault(BEAM_SPEED, 0f));
        return speed > 0 ? range / speed : Float.NaN;
    }

    float recoverySeconds() {
        if (!stats.containsKey(MIN)) return Float.NaN;
        float delta = stats.get(MAX) - stats.get(MIN);
        if (delta == 0) return 0;
        return delta > 0 && stats.get(DECAY) > 0 ? delta / stats.get(DECAY) : Float.NaN;
    }

    static Handling read(WeaponSpecAPI spec, boolean direct, boolean privatePiercing) {
        return read(spec, direct, privatePiercing, null, false);
    }

    static Handling read(WeaponSpecAPI spec, boolean direct, boolean privatePiercing, MissileSupport missile, boolean privateHints) {
        EnumMap<Stat, Float> stats = new EnumMap<>(Stat.class);
        EnumMap<Flag, Boolean> flags = new EnumMap<>(Flag.class);
        if (spec instanceof com.fs.starfarer.loading.specs.BaseWeaponSpec)
            stats.put(OP, spec.getOrdnancePointCost(null));
        stats.put(TURN, spec.getTurnRate());
        stats.put(ACCURACY, spec.getAutofireAccBonus());
        stats.put(ARC, spec.getExtraArcForAI());
        if (spec instanceof ProjectileWeaponSpecAPI) {
            stats.put(MIN, spec.getMinSpread());
            stats.put(MAX, spec.getMaxSpread());
            stats.put(BUILD, spec.getSpreadBuildup());
            stats.put(DECAY, spec.getSpreadDecayRate());
        }
        if (privateHints) {
            var mode = PointDefense.read(spec.getAIHints());
            if (mode != null) stats.put(PD_MODE, (float) mode.code);
        }
        if (!direct) return new Handling(stats, flags, null, null, 0);
        DamageType display = spec.getDamageType();
        if (spec instanceof BeamWeaponSpecAPI beam) {
            stats.put(EMP, beam.getEMPPerSecond());
            stats.put(IMPACT, beam.getImpactMass());
            stats.put(BEAM_SPEED, beam.getBeamSpeed());
            if (privatePiercing) {
                Set<CollisionClass> pierced = beam.getPierceSet();
                for (Flag f : Flag.values()) {
                    if (f.classes.isEmpty()) continue;
                    // Don't collapse a mod's mixed collision classes into a single switch.
                    if (pierced.containsAll(f.classes)) flags.put(f, true);
                    else if (java.util.Collections.disjoint(pierced, f.classes)) flags.put(f, false);
                }
            }
            return new Handling(stats, flags, display, display, 0);
        }
        ProjectileWeaponSpecAPI gun = (ProjectileWeaponSpecAPI) spec;
        var pattern = BarrelMode.read(gun);
        if (pattern != null) stats.put(BARREL_MODE, (float) pattern.code);
        if (gun.getProjectileSpec() instanceof MissileSpecAPI m) {
            if (missile == null) throw new IllegalArgumentException("Missile ownership must be checked first.");
            missile.read(m, stats, flags);
            return new Handling(stats, flags, m.getDamage().getType(), display, gun.getProjectileSpeed(null, null));
        }
        ProjectileSpecAPI p = WeaponEdit.projectile(gun);
        stats.put(EMP, p.getDamage().getFluxComponent());
        stats.put(IMPACT, p.getImpactMass());
        stats.put(SPEED, p.getMoveSpeed(null, null));
        // RC9 moving rays have no damageable health pool despite their CSV column.
        if (p.getSpawnType() == ProjectileSpawnType.BALLISTIC || p.getSpawnType() == ProjectileSpawnType.PLASMA)
            stats.put(HEALTH, p.getMaxHealth());
        stats.put(FADE, p.getFadeTime());
        flags.put(BONUS, !gun.isUnaffectedByProjectileSpeedBonuses());
        flags.put(PASS_MISSILES, p.isPassThroughMissiles());
        flags.put(PASS_FIGHTERS, p.isPassThroughFighters());
        flags.put(KILLS_ONLY, p.isPassThroughFightersOnlyWhenDestroyed());
        if (p.getOnHitClassName() != null) flags.put(HIT_EFFECT, p.isApplyOnHitEffectWhenPassThrough());
        return new Handling(stats, flags, p.getDamage().getType(), display, gun.getProjectileSpeed(null, null));
    }

    static void readFields(Map<?, ?> data, Map<String, Number> fields) {
        for (Stat s : Stat.values()) {
            if (data.get(s.key) instanceof Number n && s.valid(n.floatValue())
                    && (s != PD_MODE || PointDefense.from(n) != null)
                    && (s != BARREL_MODE || BarrelMode.from(n) != null)
                    && (s != OP || n.doubleValue() == n.intValue())) fields.put(s.key, n.floatValue());
        }
        for (Flag f : Flag.values())
            if (data.get(f.key) instanceof Number n && (n.doubleValue() == 0 || n.doubleValue() == 1))
                fields.put(f.key, n.intValue());
        if (data.get("damageType") instanceof Number n && n.intValue() == n.doubleValue()
                && n.intValue() >= 1 && n.intValue() <= TYPES.size()) fields.put("damageType", n.intValue());
    }

    Handling withOverrides(Map<String, Number> fields) {
        if (fields.isEmpty()) return this;
        EnumMap<Stat, Float> edited = new EnumMap<>(Stat.class);
        stats.forEach((s, v) -> edited.put(s, fields.getOrDefault(s.key, v).floatValue()));
        EnumMap<Flag, Boolean> switches = new EnumMap<>(Flag.class);
        flags.forEach((f, v) -> switches.put(f, fields.getOrDefault(f.key, v ? 1 : 0).intValue() != 0));
        DamageType next = type != null && fields.containsKey("damageType")
                ? TYPES.get(fields.get("damageType").intValue() - 1) : type;
        float aim = edited.containsKey(SPEED) && !edited.get(SPEED).equals(stats.get(SPEED))
                ? edited.get(SPEED) : aimSpeed;
        if (edited.containsKey(TOP_SPEED) && aimSpeed == stats.get(TOP_SPEED)) aim = edited.get(TOP_SPEED);
        return new Handling(edited, switches, next, next == type ? displayType : next, aim);
    }

    void validate(Handling original) {
        for (var entry : stats.entrySet()) {
            Stat s = entry.getKey();
            if (!entry.getValue().equals(original.stats.get(s)) && !s.valid(entry.getValue()))
                throw new IllegalArgumentException("Invalid value for " + s.key + ".");
        }
        if (stats.containsKey(MIN) && stats.get(MIN) > stats.get(MAX)
                && (!stats.get(MIN).equals(original.stats.get(MIN)) || !stats.get(MAX).equals(original.stats.get(MAX))))
            throw new IllegalArgumentException("Minimum spread cannot exceed maximum spread.");
    }

    void validatePayload(Handling original, float damage, float originalDamage) {
        if (stats.containsKey(CORE) && stats.get(CORE) > stats.get(RADIUS)
                && (!stats.get(CORE).equals(original.stats.get(CORE)) || !stats.get(RADIUS).equals(original.stats.get(RADIUS))))
            throw new IllegalArgumentException("Blast core cannot exceed the blast radius.");
        if (stats.containsKey(EDGE) && stats.get(EDGE) > damage
                && (!stats.get(EDGE).equals(original.stats.get(EDGE)) || damage != originalDamage))
            throw new IllegalArgumentException("Blast edge damage cannot exceed peak damage.");
    }

    void saveDifferences(Handling original, Map<String, Number> fields) {
        stats.forEach((s, v) -> { if (original == null || !v.equals(original.stats.get(s))) fields.put(s.key, v); });
        flags.forEach((f, v) -> { if (original == null || !v.equals(original.flags.get(f))) fields.put(f.key, v ? 1 : 0); });
        if (original == null ? type != null : type != original.type) fields.put("damageType", TYPES.indexOf(type) + 1);
    }

    void write(WeaponSpecAPI spec, Handling previous) {
        if (equals(previous)) return;
        ProjectileSpecAPI p = stats.containsKey(SPEED) ? WeaponEdit.projectile((ProjectileWeaponSpecAPI) spec) : null;
        MissileSpecAPI m = spec.getProjectileSpec() instanceof MissileSpecAPI missile ? missile : null;
        if (type != previous.type && m != null) {
            m.getDamage().setType(type);
            if (m.getExplosionSpec() != null) m.getExplosionSpec().setDamageType(type);
        }
        if (type != previous.type && p != null) p.getDamage().setType(type);
        if (displayType != previous.displayType) spec.setDamageType(displayType);
        if (aimSpeed != previous.aimSpeed) spec.setProjectileSpeed(aimSpeed);
        for (var entry : stats.entrySet()) {
            Stat s = entry.getKey();
            if (entry.getValue().equals(previous.stats.get(s))) continue;
            float v = entry.getValue();
            switch (s) {
                case OP -> spec.setOrdnancePointCost(v);
                case MIN -> spec.setMinSpread(v);
                case MAX -> spec.setMaxSpread(v);
                case BUILD -> spec.setSpreadBuildup(v);
                case DECAY -> spec.setSpreadDecayRate(v);
                case TURN -> spec.setTurnRate(v);
                case ACCURACY -> spec.setAutofireAccBonus(v);
                case ARC -> spec.setExtraArcForAI(v);
                case EMP -> {
                    if (p != null) p.getDamage().setFluxComponent(v);
                    else if (m != null) MissileSupport.write(m, s, v);
                    else ((BeamWeaponSpecAPI) spec).setEMPPerSecond(v);
                }
                case IMPACT -> {
                    if (p != null) p.setImpactStrength(v);
                    else if (m != null) MissileSupport.write(m, s, v);
                    else ((BeamWeaponSpecAPI) spec).setImpactMass(v);
                }
                case BARREL_MODE -> BarrelMode.from(v).write(spec);
                case PD_MODE -> PointDefense.from(v).write(spec.getAIHints());
                case SPEED -> p.setMoveSpeed(v);
                case BEAM_SPEED -> ((BeamWeaponSpecAPI) spec).setBeamSpeed(v);
                case HEALTH -> p.setMaxHealth(v);
                case FADE -> {
                    if (p != null) p.setFadeTime(v);
                    else MissileSupport.write(m, s, v);
                }
                case LAUNCH, FLIGHT, ARM, FLAMEOUT, TOP_SPEED, ACCEL, BRAKE, STEER, TURN_ACCEL,
                     MISSILE_HP, RADIUS, CORE, EDGE, BLAST_TIME -> MissileSupport.write(m, s, v);
            }
        }
        for (var entry : flags.entrySet()) {
            Flag f = entry.getKey();
            if (entry.getValue().equals(previous.flags.get(f))) continue;
            boolean v = entry.getValue();
            switch (f) {
                case FIZZLE -> m.setFizzleOnReachingWeaponRange(v);
                case BONUS -> spec.setUnaffectedByProjectileSpeedBonuses(!v);
                case PASS_MISSILES -> p.setPassThroughMissiles(v);
                case PASS_FIGHTERS -> p.setPassThroughFighters(v);
                case KILLS_ONLY -> p.setPassThroughFightersOnlyWhenDestroyed(v);
                case HIT_EFFECT -> p.setApplyOnHitEffectWhenPassThrough(v);
                case PIERCE_FIGHTERS, PIERCE_MISSILES, PIERCE_SHOTS, PIERCE_ROCKS -> {
                    var set = ((BeamWeaponSpecAPI) spec).getPierceSet();
                    if (v) set.addAll(f.classes);
                    else set.removeAll(f.classes);
                }
            }
        }
    }
}
