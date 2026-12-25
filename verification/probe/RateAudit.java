package weaponlab;

import com.fs.starfarer.api.BaseModPlugin;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.loading.ProjectileWeaponSpecAPI;
import org.apache.log4j.Logger;

/** Private fixture. Compare calculations with the loader's baseline, including on an edited save. */
public final class RateAudit extends BaseModPlugin {
    private static final Logger LOG = Global.getLogger(RateAudit.class);

    @Override public void onGameLoad(boolean fresh) {
        CampaignWeapons weapons = CampaignWeapons.forSector(Global.getSector());
        int checked = 0, skipped = 0, undefined = 0, mismatches = 0;
        int ammo = 0, lockedPayload = 0, guns = 0, beams = 0, drafts = 0;
        int spread = 0, speed = 0, hp = 0, piercing = 0, effect = 0;
        for (CampaignWeapons.Entry e : weapons.catalog) {
            if (e.ammoEditable()) {
                ammo++;
                if (!e.direct()) lockedPayload++;
            }
            if (!e.editable()) continue;
            Handling handling = e.originalHandling();
            if (handling.stats().containsKey(Handling.Stat.MIN)) spread++;
            if (handling.stats().containsKey(Handling.Stat.SPEED)) speed++;
            if (handling.stats().containsKey(Handling.Stat.HEALTH)) hp++;
            if (handling.flags().containsKey(Handling.Flag.PIERCE_FIGHTERS)) piercing++;
            if (handling.flags().containsKey(Handling.Flag.HIT_EFFECT)) effect++;
            if (e.beam()) beams++;
            else guns++;
            try {
                var current = weapons.values(e);
                var draft = new WeaponDraft(e.original(), current);
                if (!draft.settings().equals(current) || !current.cycle().equals(FiringCycle.read(e.spec()))
                        || !current.handling().equals(e.liveHandling()))
                    throw new IllegalStateException("Mismatch " + current + " vs " + draft.settings());
                drafts++;
            } catch (RuntimeException error) {
                LOG.warn("[SWL-CYCLE] Draft failed id=" + e.id() + " error=" + error);
            }
            if (!e.direct()) {
                ProjectileWeaponSpecAPI gun = (ProjectileWeaponSpecAPI) e.spec();
                WeaponRates loaded = e.originalRates();
                if (loaded == null || !loaded.finite()) {
                    LOG.info("[SWL-CYCLE] Undefined payload rates id=" + e.id());
                    continue;
                }
                WeaponRates calc = WeaponRates.projectileRates((FiringCycle.Gun) e.originalCycle(),
                        loaded.damagePerShot(), loaded.empPerShot(), e.baseline() == null ? gun.getEnergyPerShot() : e.baseline().flux(),
                        WeaponRates.barrels(gun), e.originalAmmo());
                if (calc == null || !same(loaded.dps(), calc.dps()) || !same(loaded.rof(), calc.rof())
                        || !same(loaded.empPerSecond(), calc.empPerSecond()) || !same(loaded.fluxPerSecond(), calc.fluxPerSecond()))
                    LOG.warn("[SWL-CYCLE] Check payload id=" + e.id() + " loaded=" + loaded + " calculated=" + calc);
                continue;
            }
            WeaponRates loaded = e.originalRates();
            WeaponRates calc = WeaponRates.calculate(e.spec(), e.baseline().damage(), e.baseline().flux(), e.originalAmmo(), e.originalCycle(), e.originalHandling().emp());
            if (loaded == null || calc == null) {
                skipped++;
                LOG.info("[RATES] No rates for " + e.id());
                continue;
            }
            checked++;
            boolean noDamage = loaded.dps() == 0f && !Float.isFinite(loaded.fluxPerDamage())
                    && !Float.isFinite(loaded.fluxPerSecond());
            if (noDamage) {
                undefined++;
                LOG.info("[RATES] Undefined native efficiency for " + e.id() + " loaded=" + loaded
                        + " previewFluxPerSecond=" + calc.fluxPerSecond());
            }
            boolean fluxMatches = noDamage
                    ? Float.isNaN(calc.efficiency()) && e.beam() && !((FiringCycle.Beam) e.originalCycle()).burst()
                            && same(e.baseline().flux(), calc.fluxPerSecond())
                    : same(loaded.fluxPerSecond(), calc.fluxPerSecond())
                            && same(loaded.sustainedFluxPerSecond(), calc.sustainedFluxPerSecond())
                            && same(loaded.fluxPerDamage(), calc.fluxPerDamage());
            if (!fluxMatches || !calc.finite() || !same(loaded.dps(), calc.dps())
                    || !same(loaded.sustainedDps(), calc.sustainedDps())
                    || !same(loaded.burstDamage(), calc.burstDamage())
                    || !same(loaded.rof(), calc.rof())
                    || !same(loaded.burstFireDuration(), calc.burstFireDuration())
                    || !same(loaded.empPerSecond(), calc.empPerSecond())
                    || !same(loaded.empPerShot(), calc.empPerShot())
                    || !same(loaded.damagePerShot(), calc.damagePerShot())
                    || !same(loaded.damageOver30Sec(), calc.damageOver30Sec())) {
                mismatches++;
                LOG.warn("[RATES] Mismatch " + e.id() + " loaded=" + loaded + " calculated=" + calc);
            }
        }
        LOG.info("[RATES] checked=" + checked + " skipped=" + skipped
                + " undefinedEfficiency=" + undefined + " mismatches=" + mismatches);
        LOG.info("[SWL-AMMO] editable=" + ammo + " lockedPayload=" + lockedPayload);
        LOG.info("[SWL-HANDLING] CATALOG spread=" + spread + " projectiles=" + speed + " hp=" + hp
                + " piercing=" + piercing + " effects=" + effect);
        LOG.info("[SWL-CYCLE] guns=" + guns + " beams=" + beams + " drafts=" + drafts);
    }

    private static boolean same(float a, float b) {
        return a == b || Math.abs(a - b) <= 0.00001f * Math.max(1f, Math.abs(a));
    }
}
