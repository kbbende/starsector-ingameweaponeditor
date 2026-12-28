package weaponlab;

import com.fs.starfarer.api.loading.BeamWeaponSpecAPI;
import com.fs.starfarer.api.loading.ProjectileWeaponSpecAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import java.util.List;
import java.util.Map;

/** Immutable snapshots. Burst size means shots on projectiles and seconds on beams. */
sealed interface FiringCycle {
    float up();
    float seconds();
    void validate();

    default void validateChange(FiringCycle original) {
        if (equals(original)) return;
        // Some mods author zero-shot weapons. A timing edit may preserve that
        // sentinel. Never save a zero as a new burst size on a different gun.
        if (this instanceof Gun gun && gun.shots == 0 && original instanceof Gun old && old.shots == 0) {
            nonNegative(gun.up, gun.refire, gun.spacing, gun.chargeFlux, gun.seconds());
            if (gun.seconds() == 0 && old.seconds() > 0)
                throw new IllegalArgumentException("The whole firing cycle must take longer than zero.");
            return;
        }
        validate();
    }
    FiringCycle withOverrides(Map<String, Number> fields);
    void saveDifferences(FiringCycle original, Map<String, Number> fields);
    void write(WeaponSpecAPI spec, FiringCycle previous);

    static FiringCycle read(WeaponSpecAPI spec) {
        if (spec instanceof BeamWeaponSpecAPI b) {
            return new Beam(b.getChargeupTime(), b.getChargedownTime(), b.isBeamFireOnlyOnFullCharge(),
                    b.isBurstBeam(), b.getBurstDuration(), b.getBurstCooldown());
        }
        ProjectileWeaponSpecAPI g = (ProjectileWeaponSpecAPI) spec;
        return new Gun(g.getChargeTime(), g.getRefireDelay(), g.getBurstSize(), g.getBurstDelay(),
                g.getEnergyPerSecond(), g.isAutoCharge(), g.isInterruptibleBurst());
    }

    static boolean wholeShots(double count) {
        return count >= 1 && count <= 16_777_215 && Math.rint(count) == count;
    }

    static void readFields(Map<?, ?> data, Map<String, Number> fields) {
        for (String key : List.of("chargeUp", "refire", "spacing", "chargeFlux", "chargeDown", "duration", "cooldown")) {
            if (data.get(key) instanceof Number n && n.floatValue() >= 0 && Float.isFinite(n.floatValue()))
                fields.put(key, n.floatValue());
        }
        if (data.get("shots") instanceof Number n && wholeShots(n.doubleValue())) fields.put("shots", n.intValue());
        for (String key : List.of("autoCharge", "interruptible", "fullPower", "burstBeam")) {
            if (data.get(key) instanceof Number n && (n.doubleValue() == 0 || n.doubleValue() == 1))
                fields.put(key, n.intValue());
        }
    }

    private static boolean flag(Map<String, Number> fields, String key, boolean fallback) {
        return fields.getOrDefault(key, fallback ? 1 : 0).intValue() != 0;
    }

    private static void nonNegative(float... values) {
        for (float value : values) if (value < 0 || !Float.isFinite(value))
            throw new IllegalArgumentException("Enter finite, non-negative firing values.");
    }

    record Gun(float up, float refire, int shots, float spacing, float chargeFlux,
               boolean autoCharge, boolean interruptible) implements FiringCycle {
        public float seconds() { return up + refire + Math.max(0, shots - 1) * spacing; }

        public void validate() {
            nonNegative(up, refire, spacing, chargeFlux, seconds());
            if (!wholeShots(shots)) throw new IllegalArgumentException("Shots per burst must be a positive whole number.");
            if (shots > 1 && spacing == 0) throw new IllegalArgumentException("Set a shot interval above zero for a burst.");
            if (seconds() <= 0) throw new IllegalArgumentException("The whole firing cycle must take longer than zero.");
        }

        public Gun withOverrides(Map<String, Number> fields) {
            return new Gun(fields.getOrDefault("chargeUp", up).floatValue(),
                    fields.getOrDefault("refire", refire).floatValue(), fields.getOrDefault("shots", shots).intValue(),
                    fields.getOrDefault("spacing", spacing).floatValue(), fields.getOrDefault("chargeFlux", chargeFlux).floatValue(),
                    flag(fields, "autoCharge", autoCharge), flag(fields, "interruptible", interruptible));
        }

        public void saveDifferences(FiringCycle original, Map<String, Number> fields) {
            Gun g = (Gun) original;
            if (g == null || up != g.up) fields.put("chargeUp", up);
            if (g == null || refire != g.refire) fields.put("refire", refire);
            if (g == null || shots != g.shots) fields.put("shots", shots);
            if (g == null || spacing != g.spacing) fields.put("spacing", spacing);
            if (g == null || chargeFlux != g.chargeFlux) fields.put("chargeFlux", chargeFlux);
            if (g == null || autoCharge != g.autoCharge) fields.put("autoCharge", autoCharge ? 1 : 0);
            if (g == null || interruptible != g.interruptible) fields.put("interruptible", interruptible ? 1 : 0);
        }

        public void write(WeaponSpecAPI spec, FiringCycle previous) {
            Gun old = (Gun) previous;
            ProjectileWeaponSpecAPI g = (ProjectileWeaponSpecAPI) spec;
            if (up != old.up) g.setChargeTime(up);
            if (refire != old.refire) g.setRefireDelay(refire);
            if (shots != old.shots) g.setBurstSize(shots);
            if (spacing != old.spacing) g.setBurstDelay(spacing);
            if (chargeFlux != old.chargeFlux) g.setEnergyPerSecond(chargeFlux);
            if (autoCharge != old.autoCharge) g.setAutoCharge(autoCharge);
            if (interruptible != old.interruptible) g.setInterruptibleBurst(interruptible);
        }
    }

    record Beam(float up, float down, boolean fullPower, boolean burst, float duration,
                float cooldown) implements FiringCycle {
        public float seconds() { return burst ? up + duration + down + cooldown : Float.NaN; }

        public void validate() {
            nonNegative(up, down);
            if (!burst) return;
            nonNegative(duration, cooldown, seconds());
            if (duration <= 0) throw new IllegalArgumentException("Set a positive duration for a burst beam.");
        }

        public Beam withOverrides(Map<String, Number> fields) {
            boolean mode = flag(fields, "burstBeam", burst);
            return new Beam(fields.getOrDefault("chargeUp", up).floatValue(),
                    fields.getOrDefault("chargeDown", down).floatValue(), flag(fields, "fullPower", fullPower), mode,
                    mode ? fields.getOrDefault("duration", duration).floatValue() : (burst ? 0 : duration),
                    mode ? fields.getOrDefault("cooldown", cooldown).floatValue() : (burst ? 0 : cooldown));
        }

        public void saveDifferences(FiringCycle original, Map<String, Number> fields) {
            Beam b = (Beam) original;
            if (b == null || up != b.up) fields.put("chargeUp", up);
            if (b == null || down != b.down) fields.put("chargeDown", down);
            if (b == null || fullPower != b.fullPower) fields.put("fullPower", fullPower ? 1 : 0);
            if (b == null || burst != b.burst) fields.put("burstBeam", burst ? 1 : 0);
            if (burst && (b == null || duration != b.duration)) fields.put("duration", duration);
            if (burst && (b == null || cooldown != b.cooldown)) fields.put("cooldown", cooldown);
        }

        public void write(WeaponSpecAPI spec, FiringCycle previous) {
            Beam old = (Beam) previous;
            BeamWeaponSpecAPI b = (BeamWeaponSpecAPI) spec;
            if (up != old.up) b.setChargeupTime(up);
            if (down != old.down) b.setChargedownTime(down);
            if (fullPower != old.fullPower) b.setBeamFireOnlyOnFullCharge(fullPower);
            if (duration != old.duration) b.setBurstDuration(duration);
            if (cooldown != old.cooldown) b.setBurstCooldown(cooldown);
            if (burst != old.burst) b.setBurstBeam(burst);
        }
    }
}
