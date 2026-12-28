package weaponlab;

import com.fs.starfarer.api.combat.DamageType;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import weaponlab.Handling.Stat;
import weaponlab.Handling.Flag;
import weaponlab.CampaignWeapons.Settings;
import weaponlab.WeaponEdit.Values;
import static weaponlab.WeaponDraft.Field.*;

/** Uncommitted text, including incomplete numbers, survives redraws and mode switches. */
final class WeaponDraft {
    enum Field {
        DAMAGE("Damage / projectile"), RANGE("Range (su)"), FLUX("Flux / shot"),
        UP("Charge-up (s)"), REFIRE("Refire delay (s)"), SHOTS("Shots / burst"),
        SPACING("Shot interval (s)"), CHARGE_FLUX("Charge flux / s"),
        DOWN("Charge-down (s)"), DURATION("Burst duration (s)"), COOLDOWN("Cooldown (s)"),
        CAPACITY("Max ammo"), BATCH("Rounds / reload"), RATE("Ammo / second"), TIME("Reload time (s)"),
        MIN("Min spread (deg)", Stat.MIN), MAX("Max spread (deg)", Stat.MAX),
        BUILD("Spread / shot (deg)", Stat.BUILD), DECAY("Recovery (deg/s)", Stat.DECAY),
        TURN("Turn rate (deg/s)", Stat.TURN), ACCURACY("Autofire bonus", Stat.ACCURACY),
        ARC("Extra AI arc (deg)", Stat.ARC), EMP("EMP / projectile", Stat.EMP),
        IMPACT("Impact strength", Stat.IMPACT), SPEED("Shot speed (su/s)", Stat.SPEED),
        BEAM_SPEED("Beam speed (su/s)", Stat.BEAM_SPEED), HEALTH("Projectile HP", Stat.HEALTH),
        FADE("Fade time (s)", Stat.FADE), OP("Fitting cost (OP)", Stat.OP),
        LAUNCH("Launch (su/s)", Stat.LAUNCH), FLIGHT("Powered flight (s)", Stat.FLIGHT),
        ARM("Arming time (s)", Stat.ARM), FLAMEOUT("Flameout (s)", Stat.FLAMEOUT),
        TOP_SPEED("Top speed (su/s)", Stat.TOP_SPEED), ACCEL("Accel. (su/s²)", Stat.ACCEL),
        BRAKE("Braking (su/s²)", Stat.BRAKE), STEER("Steering (deg/s)", Stat.STEER),
        TURN_ACCEL("Turn accel. (deg/s²)", Stat.TURN_ACCEL), MISSILE_HP("Missile HP", Stat.MISSILE_HP),
        RADIUS("Blast radius (su)", Stat.RADIUS), CORE("Blast core (su)", Stat.CORE),
        EDGE("Damage at edge", Stat.EDGE), BLAST_TIME("Blast duration (s)", Stat.BLAST_TIME);

        final String label;
        final Stat stat;
        Field(String label) { this(label, null); }
        Field(String label, Stat stat) { this.label = label; this.stat = stat; }

        String label(boolean beam) {
            if (beam && this == DAMAGE) return "Damage / second";
            if (beam && this == EMP) return "EMP / second";
            if (beam && this == FLUX) return "Flux / second";
            return label;
        }

        boolean valid(float value) {
            if (stat != null) return stat.valid(value);
            if (!Float.isFinite(value)) return false;
            return switch (this) {
                case CAPACITY, BATCH -> Ammo.wholeRounds(value);
                case SHOTS -> FiringCycle.wholeShots(value);
                case RANGE, DURATION -> value > 0;
                case TIME -> value >= .001f;
                default -> value >= 0;
            };
        }
    }

    private final Settings original;
    private final EnumMap<Field, String> text = new EnumMap<>(Field.class);
    final EnumMap<Flag, Boolean> flags = new EnumMap<>(Flag.class);
    DamageType damageType;
    BarrelMode barrelMode;
    PointDefense pointDefense;
    boolean limited, autoCharge, interruptible, fullPower, burstBeam;

    WeaponDraft(Settings original, Settings current) {
        this.original = original;
        damageType = current.handling().type();
        barrelMode = current.handling().barrelMode();
        pointDefense = current.handling().pointDefense();
        flags.putAll(current.handling().flags());
        limited = current.ammo().limited();
        if (current.cycle() instanceof FiringCycle.Gun gun) {
            autoCharge = gun.autoCharge();
            interruptible = gun.interruptible();
        } else if (current.cycle() instanceof FiringCycle.Beam beam) {
            burstBeam = beam.burst();
            fullPower = beam.fullPower();
        }
        for (Field f : Field.values()) {
            boolean dormant = !limited && isAmmo(f) || !burstBeam && (f == DURATION || f == COOLDOWN);
            Settings source = dormant ? original : current;
            text.put(f, format(get(source, f)));
        }
    }

    private static boolean isAmmo(Field f) {
        return f == CAPACITY || f == BATCH || f == RATE || f == TIME;
    }

    static String format(float value) {
        if (!Float.isFinite(value)) return "";
        String s = Float.toString(value);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    static float get(Settings settings, Field field) {
        if (field.stat != null) return settings.handling().stats().getOrDefault(field.stat, Float.NaN);
        Values base = settings.base();
        Ammo ammo = settings.ammo();
        FiringCycle cycle = settings.cycle();
        FiringCycle.Gun gun = cycle instanceof FiringCycle.Gun g ? g : null;
        FiringCycle.Beam beam = cycle instanceof FiringCycle.Beam b ? b : null;
        return switch (field) {
            case DAMAGE -> base == null ? Float.NaN : base.damage();
            case RANGE -> base == null ? Float.NaN : base.range();
            case FLUX -> base == null ? Float.NaN : base.flux();
            case UP -> cycle.up();
            case REFIRE -> gun == null ? Float.NaN : gun.refire();
            case SHOTS -> gun == null ? Float.NaN : gun.shots();
            case SPACING -> gun == null ? Float.NaN : gun.spacing();
            case CHARGE_FLUX -> gun == null ? Float.NaN : gun.chargeFlux();
            case DOWN -> beam == null ? Float.NaN : beam.down();
            case DURATION -> beam == null ? Float.NaN : beam.duration();
            case COOLDOWN -> beam == null ? Float.NaN : beam.cooldown();
            case CAPACITY -> ammo.limited() ? ammo.capacity() : Float.NaN;
            case BATCH -> ammo.batch();
            case RATE -> ammo.perSecond();
            case TIME -> ammo.seconds();
            default -> throw new AssertionError(field);
        };
    }

    float baseline(Field f) { return get(original, f); }
    String text(Field f) { return text.get(f); }

    float value(Field f) {
        try {
            String s = text.get(f).strip();
            if (f == OP) {
                double n = Double.parseDouble(s);
                return n == (int) n ? (float) n : Float.NaN;
            }
            if (f == CAPACITY || f == BATCH || f == SHOTS) {
                double n = Double.parseDouble(s);
                if (f == SHOTS && n == 0 && baseline(f) == 0) return 0f;
                boolean valid = f == SHOTS ? FiringCycle.wholeShots(n) : Ammo.wholeRounds(n);
                return valid ? (float) n : Float.NaN;
            }
            return Float.parseFloat(s);
        } catch (NumberFormatException ignored) {
            return Float.NaN;
        }
    }

    boolean off() { return text(TIME).isBlank() && value(RATE) == 0; }

    void edit(Field f, String input) {
        text.put(f, input);
        float size = value(BATCH);
        if (f == TIME) {
            float seconds = value(TIME);
            float rate = input.isBlank() ? 0f : size / seconds;
            text.put(RATE, format(input.isBlank() || rate > 0 ? rate : Float.NaN));
        } else if (f == RATE || f == BATCH) {
            float rate = value(RATE);
            text.put(TIME, format(BATCH.valid(size) && rate > 0 ? size / rate : Float.NaN));
        }
    }

    void reset(Field f) {
        if (f == CAPACITY && !original.ammo().limited()) limited = false;
        // Avoid inverting a rounded interval when restoring the original rate.
        if (f == TIME && value(BATCH) == baseline(BATCH)) f = RATE;
        edit(f, format(baseline(f)));
    }

    boolean valid(Field field, float value) {
        // A few system-only targeting beams ship with a zero-range sentinel.
        return field.valid(value) || (field == SHOTS && value == 0 && baseline(field) == 0)
                || (field == RANGE || field.stat != null)
                && Float.isFinite(value) && value == baseline(field);
    }

    boolean invalidSpread() {
        return value(MIN) > value(MAX) && (value(MIN) != baseline(MIN) || value(MAX) != baseline(MAX));
    }

    boolean invalidCombination(Field f) {
        return switch (f) {
            case MIN, MAX -> invalidSpread();
            case CORE, RADIUS -> value(CORE) > value(RADIUS)
                    && (value(CORE) != baseline(CORE) || value(RADIUS) != baseline(RADIUS));
            case EDGE, DAMAGE -> value(EDGE) > value(DAMAGE)
                    && (value(EDGE) != baseline(EDGE) || value(DAMAGE) != baseline(DAMAGE));
            default -> false;
        };
    }

    private float number(Field f) {
        float n = value(f);
        if (!valid(f, n)) throw new IllegalArgumentException(switch (f) {
            case CAPACITY, BATCH, SHOTS -> f.label + " must be a positive whole number.";
            case RANGE -> "Enter a range greater than zero.";
            case DURATION -> "Burst duration must be greater than zero.";
            case MIN, MAX, ARC -> f.label + " must be between 0 and 360.";
            case OP -> "Enter a whole OP cost from 0 to 9999.";
            case SPEED, BEAM_SPEED, HEALTH, FLIGHT, TOP_SPEED, MISSILE_HP, RADIUS, BLAST_TIME -> f.label + " must be greater than zero.";
            case ACCURACY -> "Enter a finite autofire bonus.";
            case TIME -> "Enter at least 0.001 s or clear the time to disable reload.";
            default -> f.label + " must be finite and at least zero.";
        });
        return n;
    }

    boolean ammoVisible() {
        return !(original.cycle() instanceof FiringCycle.Beam b) || burstBeam || !b.burst() && original.ammo().limited();
    }

    Ammo ammo() {
        if (!limited || !ammoVisible()) return original.ammo().limited() ? new Ammo(Ammo.UNLIMITED, 0, 1) : original.ammo();
        int capacity = (int) number(CAPACITY);
        float size = number(BATCH);
        if (!off() && !text(TIME).isBlank()) number(TIME);
        Ammo ammo = new Ammo(capacity, number(RATE), size);
        if (!ammo.equals(original.ammo())) ammo.validate();
        return ammo;
    }

    FiringCycle cycle() {
        FiringCycle result;
        if (original.cycle() instanceof FiringCycle.Beam b) {
            float duration = burstBeam ? number(DURATION) : (b.burst() ? 0f : b.duration());
            float cooldown = burstBeam ? number(COOLDOWN) : (b.burst() ? 0f : b.cooldown());
            result = new FiringCycle.Beam(number(UP), number(DOWN), fullPower, burstBeam, duration, cooldown);
        } else {
            result = new FiringCycle.Gun(number(UP), number(REFIRE), (int) number(SHOTS), number(SPACING),
                    number(CHARGE_FLUX), autoCharge, interruptible);
        }
        result.validateChange(original.cycle());
        return result;
    }

    void cycleDamageType() {
        var types = Handling.TYPES;
        damageType = types.get((types.indexOf(damageType) + 1) % types.size());
    }

    private Handling handling() {
        Handling base = original.handling();
        Map<String, Number> fields = new LinkedHashMap<>();
        for (Field f : Field.values()) {
            if (f.stat == null || !base.stats().containsKey(f.stat)) continue;
            float v = number(f);
            if (v != baseline(f)) fields.put(f.stat.key, v);
        }
        flags.forEach((f, v) -> { if (!v.equals(base.flags().get(f))) fields.put(f.key, v ? 1 : 0); });
        if (barrelMode != null && barrelMode != base.barrelMode()) fields.put(Stat.BARREL_MODE.key, barrelMode.code);
        if (pointDefense != null && pointDefense != base.pointDefense()) fields.put(Stat.PD_MODE.key, pointDefense.code);
        if (damageType != base.type()) fields.put("damageType", Handling.TYPES.indexOf(damageType) + 1);
        Handling next = base.withOverrides(fields);
        next.validate(base);
        return next;
    }

    Settings settings() {
        Values base = null;
        if (original.base() != null) {
            float range = number(RANGE);
            float projectileRange = range == original.base().range() ? original.base().projectileRange() : range;
            base = new Values(number(DAMAGE), range, projectileRange, number(FLUX));
        }
        Handling h = handling();
        if (base != null) h.validatePayload(original.handling(), base.damage(), original.base().damage());
        return new Settings(base, ammo(), cycle(), h);
    }
}
