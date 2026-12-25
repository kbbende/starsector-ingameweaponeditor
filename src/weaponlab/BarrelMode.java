package weaponlab;

import com.fs.starfarer.api.loading.ProjectileWeaponSpecAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.loading.specs.N;

/** Stable save codes. RC9 exposes the pattern through the API and the setter on its concrete spec. */
enum BarrelMode {
    ALTERNATING(0, "Alternate"),
    ALTERNATING_BURST(1, "By burst"),
    DUAL(2, "Pairs"),
    LINKED(3, "Linked");

    final int code;
    final String label;

    BarrelMode(int code, String label) {
        this.code = code;
        this.label = label;
    }

    static BarrelMode from(Number value) {
        if (value != null) for (var mode : values()) if (mode.code == value.doubleValue()) return mode;
        return null;
    }

    static BarrelMode read(ProjectileWeaponSpecAPI gun) {
        // Only offer a single shared preview when both mount types fire the same number of rounds.
        if (!(gun instanceof N) || gun.getTurretFireOffsets() == null || gun.getHardpointFireOffsets() == null
                || gun.getTurretFireOffsets().size() < 2
                || gun.getTurretFireOffsets().size() != gun.getHardpointFireOffsets().size()) return null;
        for (var mode : values()) if (mode.name().equals(gun.getBarrelModeString())) return mode;
        return null;
    }

    BarrelMode next() {
        return values()[(ordinal() + 1) % values().length];
    }

    int rounds(int barrels) {
        return switch (this) {
            case LINKED -> barrels;
            case DUAL -> 2;
            default -> 1;
        };
    }

    void write(WeaponSpecAPI spec) {
        N gun = (N) spec;
        gun.setMode(Enum.valueOf(gun.getMode().getDeclaringClass(), name()));
    }
}
