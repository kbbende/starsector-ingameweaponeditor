package weaponlab;

import com.fs.starfarer.api.combat.WeaponAPI.DerivedWeaponStatsAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.loading.WeaponSpreadsheetLoader;
import com.fs.starfarer.loading.specs.BaseWeaponSpec;

/** RC9 exposes these counters as public fields. The API only supplies getters. */
final class RateCache {
    private RateCache() {}

    static void update(WeaponSpecAPI weapon, WeaponRates rates) {
        if (rates == null) return;
        DerivedWeaponStatsAPI stats = weapon.getDerivedStats();
        if (!(stats instanceof WeaponSpreadsheetLoader.o cache)) return;
        if (weapon instanceof BaseWeaponSpec base) {
            if (cache instanceof ZeroDamage zero) cache = zero.original;
            if (rates.dps() == 0f && rates.fluxPerSecond() > 0f) cache = new ZeroDamage(cache, rates);
            if (cache != stats) base.setDerivedStats(cache);
        }
        cache.rof = rates.rof();
        cache.burstFireDuration = rates.burstFireDuration();
        cache.emp = rates.empPerSecond();
        cache.empPerShot = rates.empPerShot();
        cache.dps = rates.dps();
        cache.sustainedDps = rates.sustainedDps();
        cache.fluxPerDam = rates.fluxPerDamage();
        cache.damagePerShot = rates.damagePerShot();
        cache.burstDamage = rates.burstDamage();
        cache.damageOver30Sec = rates.damageOver30Sec();
    }

    // The native getters multiply DPS by flux/damage. No finite ratio can represent
    // a positive cost at zero DPS. Restore the original object as soon as possible.
    private static final class ZeroDamage extends WeaponSpreadsheetLoader.o {
        private final WeaponSpreadsheetLoader.o original;
        private final WeaponRates rates;

        ZeroDamage(WeaponSpreadsheetLoader.o original, WeaponRates rates) {
            this.original = original;
            this.rates = rates;
            spec = original.spec;
            emp = original.emp;
            empPerShot = original.empPerShot;
            rof = original.rof;
            baseValue = original.baseValue;
            burstFireDuration = original.burstFireDuration;
        }

        @Override public float getFluxPerSecond() { return rates.fluxPerSecond(); }
        @Override public float getSustainedFluxPerSecond() { return rates.sustainedFluxPerSecond(); }
    }
}
