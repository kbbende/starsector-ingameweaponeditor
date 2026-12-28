package weaponlab;

import com.fs.starfarer.api.combat.WeaponAPI.DerivedWeaponStatsAPI;
import com.fs.starfarer.api.loading.BeamWeaponSpecAPI;
import com.fs.starfarer.api.loading.ProjectileWeaponSpecAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;

/** Base rates before ship modifiers. Keep flux independent of DPS for zero-damage weapons. */
record WeaponRates(float dps, float sustainedDps, float fluxPerSecond, float sustainedFluxPerSecond, float fluxPerDamage,
                   float damagePerShot, float burstDamage, float damageOver30Sec,
                   float rof, float burstFireDuration, float empPerSecond, float empPerShot) {
    static WeaponRates snapshot(WeaponSpecAPI weapon) {
        DerivedWeaponStatsAPI stats = weapon.getDerivedStats();
        if (stats == null) return null;
        return new WeaponRates(stats.getDps(), stats.getSustainedDps(), stats.getFluxPerSecond(),
                stats.getSustainedFluxPerSecond(), stats.getFluxPerDam(),
                stats.getDamagePerShot(), stats.getBurstDamage(), stats.getDamageOver30Sec(),
                stats.getRoF(), stats.getBurstFireDuration(), stats.getEmpPerSecond(), stats.getEmpPerShot());
    }

    static WeaponRates calculate(WeaponSpecAPI spec, float damagePerUnit, float fluxPerUnit) {
        float emp = spec instanceof BeamWeaponSpecAPI beam ? beam.getEMPPerSecond()
                : WeaponEdit.projectile((ProjectileWeaponSpecAPI) spec).getDamage().getFluxComponent();
        return calculate(spec, damagePerUnit, fluxPerUnit, Ammo.read(spec), FiringCycle.read(spec), emp);
    }

    static WeaponRates calculate(WeaponSpecAPI spec, float damagePerUnit, float fluxPerUnit, Ammo ammo,
                                 FiringCycle timing, float emp) {
        return calculate(spec, damagePerUnit, fluxPerUnit, ammo, timing, emp, null);
    }

    static WeaponRates calculate(WeaponSpecAPI spec, float damagePerUnit, float fluxPerUnit, Ammo ammo,
                                 FiringCycle timing, float emp, BarrelMode mode) {
        if (spec instanceof BeamWeaponSpecAPI)
            return beamRates((FiringCycle.Beam) timing, damagePerUnit, fluxPerUnit, emp, ammo);
        ProjectileWeaponSpecAPI gun = (ProjectileWeaponSpecAPI) spec;
        int barrels = mode == null ? barrels(gun) : mode.rounds(gun.getTurretFireOffsets().size());
        return projectileRates((FiringCycle.Gun) timing, damagePerUnit * barrels,
                emp * barrels, fluxPerUnit, barrels, ammo);
    }

    static WeaponRates projectileRates(FiringCycle.Gun gun, float shotDamage, float shotEmp,
                                       float fluxPerUnit, int barrels, Ammo ammo) {
        int shots = gun.shots();
        float cycle = gun.seconds();
        if (shots <= 0 || cycle <= 0f) return null;
        float damage = shotDamage * shots;
        float flux = gun.up() * gun.chargeFlux() + fluxPerUnit * shots * barrels;
        float dps = damage / cycle;
        float sustained = ammo.regenerates() ? shotDamage / barrels * ammo.perSecond() : dps;
        float sustainedFlux = ammo.regenerates() ? flux / shots / barrels * ammo.perSecond() : flux / cycle;
        float burst = shots > 1 && shots <= 100 && gun.spacing() < gun.refire() ? damage : -1f;
        float rof = shots / cycle;
        // A linked volley consumes one round per firing barrel.
        float seconds = Math.min(30f, ammo.capacity() / (rof * barrels));
        float emp = shotEmp * rof;
        float firing = gun.up() + (shots <= 100 ? (shots - 1) * gun.spacing() : 0f);
        return new WeaponRates(dps, sustained, flux / cycle, sustainedFlux, ratio(flux, damage), shotDamage, burst,
                (dps + emp) * seconds, rof, firing, emp, shotEmp);
    }

    static int barrels(ProjectileWeaponSpecAPI gun) {
        String mode = gun.getBarrelModeString();
        if ("LINKED".equals(mode)) return Math.max(1, gun.getTurretFireOffsets().size());
        return "DUAL".equals(mode) ? 2 : 1;
    }

    /** Keep the loader's payload figures for missiles and shared projectiles. */
    WeaponRates withAmmo(ProjectileWeaponSpecAPI spec, Ammo ammo) {
        if (rof <= 0f || !finite()) return this;
        float sustained = ammo.regenerates() ? damagePerShot / barrels(spec) * ammo.perSecond() : dps;
        float seconds = Math.min(30f, ammo.capacity() / rof);
        return new WeaponRates(dps, sustained, fluxPerSecond, sustained * fluxPerDamage, fluxPerDamage,
                damagePerShot, burstDamage, (dps + empPerSecond) * seconds, rof, burstFireDuration, empPerSecond, empPerShot);
    }

    static WeaponRates beamRates(FiringCycle.Beam beam, float damage, float flux, float emp, Ammo ammo) {
        if (!beam.burst()) {
            return new WeaponRates(damage, damage, flux, flux, ratio(flux, damage), 0f, -1f, (damage + emp) * 30f,
                    0f, beam.down(), emp, 0f);
        }
        float duration = beam.duration(), up = beam.up(), down = beam.down(), cycle = beam.seconds();
        if (cycle <= 0f) return null;
        // RC9 counts one third of the beam ramps as damage, and charges flux through warm-up.
        float damageRamp = (beam.fullPower() ? 0f : up) + down;
        float burst = damage * (duration + .333f * damageRamp);
        float cost = flux * (up + duration);
        float dps = burst / cycle;
        float sustained = ammo.regenerates() ? burst * ammo.perSecond() : dps;
        float sustainedFlux = ammo.regenerates() ? cost * ammo.perSecond() : cost / cycle;
        float empRate = emp * (duration + .333f * (up + down)) / cycle;
        return new WeaponRates(dps, sustained, cost / cycle, sustainedFlux, ratio(cost, burst), 0f, burst,
                (dps + empRate) * 30f, 1f / cycle, up + down + duration, empRate, 0f);
    }

    private static float ratio(float flux, float damage) {
        return damage > 0f ? flux / damage : 0f;
    }

    float efficiency() {
        return dps > 0f ? fluxPerDamage : Float.NaN;
    }

    boolean finite() {
        return Float.isFinite(dps) && Float.isFinite(sustainedDps) && Float.isFinite(fluxPerSecond)
                && Float.isFinite(sustainedFluxPerSecond) && Float.isFinite(fluxPerDamage) && Float.isFinite(damagePerShot)
                && Float.isFinite(burstDamage) && Float.isFinite(damageOver30Sec) && Float.isFinite(rof)
                && Float.isFinite(burstFireDuration) && Float.isFinite(empPerSecond) && Float.isFinite(empPerShot);
    }
}
