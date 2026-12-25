package weaponlab;

import com.fs.starfarer.api.loading.WeaponSpecAPI;
import java.util.Map;

/** Base supply only. A mount's remaining rounds and reload progress belong to the game. */
record Ammo(int capacity, float perSecond, float batch) {
    static final int UNLIMITED = Integer.MAX_VALUE;

    static Ammo read(WeaponSpecAPI spec) {
        return new Ammo(spec.getMaxAmmo(), spec.getAmmoPerSecond(), spec.getReloadSize());
    }

    boolean limited() { return capacity != UNLIMITED; }
    boolean regenerates() { return limited() && perSecond > 0f; }
    float seconds() { return regenerates() ? batch / perSecond : Float.NaN; }

    // RC9 adds a floating-point batch to the integer ammo count and truncates it.
    // Require whole rounds within the range where a single round is representable.
    static boolean wholeRounds(double value) {
        return value >= 1 && value <= 16_777_215 && Math.rint(value) == value;
    }

    void validate() {
        if (!limited()) return;
        if (!wholeRounds(capacity)) throw new IllegalArgumentException("Enter a positive whole ammo capacity.");
        if (!wholeRounds(batch)) throw new IllegalArgumentException("Reload size must be a positive whole number.");
        if (!Float.isFinite(perSecond) || perSecond < 0f)
            throw new IllegalArgumentException("Ammo per second must be zero or more.");
        if (regenerates() && (!Float.isFinite(seconds()) || seconds() < .001f))
            throw new IllegalArgumentException("Reload time must be finite and at least 0.001 s.");
    }

    Ammo withOverrides(Map<String, Number> fields) {
        int max = fields.getOrDefault("capacity", capacity).intValue();
        if (max == UNLIMITED) return limited() ? new Ammo(UNLIMITED, 0, 1) : this;
        return new Ammo(max, fields.getOrDefault("ammoPerSecond", perSecond).floatValue(),
                fields.getOrDefault("reloadSize", batch).floatValue());
    }

    void saveDifferences(Ammo original, Map<String, Number> fields) {
        if (original == null || capacity != original.capacity) fields.put("capacity", capacity);
        if (!limited()) return;
        if (original == null || perSecond != original.perSecond) fields.put("ammoPerSecond", perSecond);
        if (original == null || batch != original.batch) fields.put("reloadSize", batch);
    }

    void write(WeaponSpecAPI spec, Ammo previous) {
        if (capacity != previous.capacity) spec.setMaxAmmo(capacity);
        if (batch != previous.batch) spec.setReloadSize(batch);
        if (perSecond != previous.perSecond) spec.setAmmoPerSecond(perSecond);
    }
}
