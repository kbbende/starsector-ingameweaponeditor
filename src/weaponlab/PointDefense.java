package weaponlab;

import com.fs.starfarer.api.combat.WeaponAPI.AIHints;
import java.util.EnumSet;
import java.util.Set;
import static com.fs.starfarer.api.combat.WeaponAPI.AIHints.*;

/** Stable save codes. Only replace these three hints, leaving mod-specific behavior intact. */
enum PointDefense {
    STANDARD(0, "Standard"),
    DEFENSE(1, "PD", PD),
    DUAL(2, "Dual", PD, PD_ALSO),
    ONLY(3, "PD only", PD_ONLY);

    private static final Set<AIHints> MANAGED = EnumSet.of(PD, PD_ALSO, PD_ONLY);
    final int code;
    final String label;
    final Set<AIHints> hints;

    PointDefense(int code, String label, AIHints... hints) {
        this.code = code;
        this.label = label;
        this.hints = Set.of(hints);
    }

    static PointDefense read(Set<AIHints> hints) {
        if (hints == null) return null;
        var active = EnumSet.copyOf(MANAGED);
        active.retainAll(hints);
        for (var mode : values()) if (active.equals(mode.hints)) return mode;
        return null; // Preserve unusual combinations exactly.
    }

    static PointDefense from(Number value) {
        if (value != null) for (var mode : values()) if (mode.code == value.doubleValue()) return mode;
        return null;
    }

    PointDefense next() { return values()[(ordinal() + 1) % values().length]; }

    void write(Set<AIHints> target) {
        target.removeAll(MANAGED);
        target.addAll(hints);
    }

    String forReport() {
        return hints.isEmpty() ? "none" : String.join(", ", hints.stream().map(Enum::name).sorted().toList());
    }
}
