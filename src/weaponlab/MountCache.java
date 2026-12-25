package weaponlab;

import com.fs.starfarer.api.combat.WeaponAPI;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.ArrayList;
import java.util.List;
import static weaponlab.Handling.Stat.*;

/** RC9 constructor copies with no API setters. Resolve every handle before changing any mounts.
 * Never replace the tracker or write its current phase, progress, recoil or remaining shots. */
final class MountCache {
    private static final String TRACKERS = "com.fs.starfarer.combat.entities.ship.trackers.";
    private final List<Runnable> writes = new ArrayList<>();

    private static VarHandle field(Object owner, String name, Class<?> type) {
        if (owner == null) throw new IllegalStateException("Missing RC9 weapon tracker for " + name);
        try {
            Class<?> cls = owner.getClass();
            return MethodHandles.privateLookupIn(cls, MethodHandles.lookup()).findVarHandle(cls, name, type);
        } catch (ReflectiveOperationException | LinkageError | SecurityException ex) {
            throw new IllegalStateException("Unsupported RC9 weapon tracker field " + name, ex);
        }
    }

    private static Object child(Object owner, String name, String tracker) {
        try {
            return field(owner, name, Class.forName(TRACKERS + tracker)).get(owner);
        } catch (ClassNotFoundException ex) {
            throw new IllegalStateException("Missing RC9 weapon tracker " + tracker, ex);
        }
    }

    private void number(Object owner, String name, float value) {
        VarHandle handle = field(owner, name, float.class);
        writes.add(() -> handle.set(owner, value));
    }

    private void flag(Object owner, String name, boolean value) {
        VarHandle handle = field(owner, name, boolean.class);
        writes.add(() -> handle.set(owner, value));
    }

    private static Object firing(WeaponAPI gun) {
        return gun.isBeam() ? child(gun, "interface.if$interface", "O0OO") : child(gun, "õöôo00", "B");
    }

    void cost(WeaponAPI gun, float flux) {
        number(firing(gun), gun.isBeam() ? "Õ00000" : "øÒ0000", flux);
    }

    void chargeCost(WeaponAPI gun, float flux) {
        number(firing(gun), "oÒ0000", flux);
    }

    void spread(WeaponAPI gun, Handling h) {
        Object spread = child(gun, "while.Object$interface", "J");
        float scale = gun.getSlot().isTurret() ? 1f : .5f;
        number(spread, "õ00000", h.stats().get(MIN) * scale);
        number(spread, "Ø00000", h.stats().get(MAX) * scale);
        number(spread, "o00000", h.stats().get(BUILD));
        number(spread, "Ö00000", h.stats().get(DECAY));
    }

    void cycle(WeaponAPI gun, FiringCycle cycle) {
        Object tracker = firing(gun);
        Object phase = child(tracker, gun.isBeam() ? "ø00000" : "int.new", "class");
        number(phase, "Ò00000", cycle.up());
        if (cycle instanceof FiringCycle.Gun g) {
            number(tracker, "Object.new", g.up());
            number(tracker, "ôo0000", g.refire());
            number(tracker, "ØÒ0000", g.spacing());
            flag(tracker, "return.new", g.interruptible());
            flag(tracker, "ÕÒ0000", g.autoCharge());
            VarHandle shots = field(tracker, "öÒ0000", int.class);
            writes.add(() -> shots.set(tracker, g.shots()));
            writes.add(() -> gun.setRefireDelay(g.refire()));
        } else if (cycle instanceof FiringCycle.Beam b) {
            number(phase, "Ö00000", b.down());
            number(tracker, "Ø00000", b.down());
            flag(tracker, "return", b.burst());
            number(tracker, "ô00000", b.burst() ? b.up() + b.duration() : 0f);
            number(tracker, "o00000", b.burst() ? b.cooldown() : 0f);
        }
    }

    void commit() { writes.forEach(Runnable::run); }
}
