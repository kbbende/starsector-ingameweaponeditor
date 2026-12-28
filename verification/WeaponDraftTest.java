package weaponlab;

import com.fs.starfarer.api.combat.DamageType;
import com.fs.starfarer.api.combat.WeaponAPI.AIHints;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import static weaponlab.Handling.Flag.*;
import weaponlab.Handling.Stat;
import java.util.Map;
import java.util.Set;
import static weaponlab.CampaignFilters.Group.SIZE;
import static weaponlab.CampaignFilters.Group.TYPE;
import static weaponlab.CampaignFilters.Group.DESIGN;
import weaponlab.CampaignWeapons.Settings;
import weaponlab.WeaponEdit.Values;
import static weaponlab.WeaponDraft.Field.*;

/** Run with lab.py test. No campaign or graphics context is required. */
public final class WeaponDraftTest {
    private static int checks;

    public static void main(String[] args) {
        Ammo original = new Ammo(60, 5, 20);
        Values base = new Values(100f, 700f, 730f, 25f);
        FiringCycle.Gun gun = new FiringCycle.Gun(0, .55f, 20, .05f, 0, false, false);
        Handling projectile = new Handling(Map.ofEntries(
                Map.entry(Stat.MIN, 0f), Map.entry(Stat.MAX, 8f), Map.entry(Stat.BUILD, 2f), Map.entry(Stat.DECAY, 15f),
                Map.entry(Stat.TURN, 20f), Map.entry(Stat.ACCURACY, 0f), Map.entry(Stat.ARC, 0f),
                Map.entry(Stat.SPEED, 800f), Map.entry(Stat.HEALTH, 20f), Map.entry(Stat.FADE, .15f),
                Map.entry(Stat.EMP, 0f), Map.entry(Stat.IMPACT, 3f)),
                Map.of(BONUS, true, PASS_FIGHTERS, false, KILLS_ONLY, false, PASS_MISSILES, false),
                DamageType.KINETIC, DamageType.ENERGY, 850f);
        Handling beam = new Handling(Map.of(Stat.BEAM_SPEED, 2400f, Stat.EMP, 0f, Stat.IMPACT, 0f, Stat.TURN, 20f),
                Map.of(PIERCE_FIGHTERS, false, PIERCE_SHOTS, true, PIERCE_MISSILES, true, PIERCE_ROCKS, false),
                DamageType.ENERGY, DamageType.ENERGY, 0f);
        Settings stock = new Settings(base, original, gun, projectile);
        targeting(stock);
        barrels(stock);
        WeaponDraft draft = new WeaponDraft(stock, stock);
        equal(stock, draft.settings());
        equal("4", draft.text(TIME));
        draft.edit(TIME, "2");
        equal("10", draft.text(RATE));
        draft.edit(CAPACITY, "80");
        equal(new Ammo(80, 10, 20), draft.ammo());
        draft.edit(RANGE, "600");
        equal(600f, draft.settings().base().projectileRange());
        draft.reset(RANGE);
        equal(base, draft.settings().base());
        draft.reset(CAPACITY);
        equal(new Ammo(60, 10, 20), draft.ammo());
        draft.edit(BATCH, "10");
        equal("1", draft.text(TIME));
        draft.reset(TIME);
        equal("4", draft.text(TIME));
        equal("2.5", draft.text(RATE));
        draft.reset(BATCH);
        draft.reset(RATE);
        equal(stock, draft.settings());
        for (String invalid : new String[]{"", "1.5", "-1", "0", "NaN", "Infinity", "2147483647", "16777217"}) {
            reject(draft, CAPACITY, invalid);
            reject(draft, BATCH, invalid);
        }
        for (String invalid : new String[]{"0", "-1", "NaN", "Infinity", "0.00001", "oops"})
            reject(draft, TIME, invalid);
        for (String invalid : new String[]{"", "-1", "NaN", "Infinity", "1e25"}) reject(draft, RATE, invalid);
        draft.edit(RATE, "0");
        equal(true, draft.off());
        equal(new Ammo(60, 0, 20), draft.ammo());
        draft.edit(TIME, "4");
        equal(stock, draft.settings());
        draft.limited = false;
        equal(false, draft.ammo().limited());
        roundTrip(original, draft.ammo());
        roundTrip(original, new Ammo(80, 10, 20));
        roundTrip(original, new Ammo(60, 0, 1));
        Ammo unlimited = new Ammo(Ammo.UNLIMITED, 0, 1);
        roundTrip(unlimited, new Ammo(12, 0, 1));
        Settings noAmmo = new Settings(base, unlimited, gun, projectile);
        draft = new WeaponDraft(noAmmo, noAmmo);
        draft.limited = true;
        draft.edit(CAPACITY, "12");
        equal(new Ammo(12, 0, 1), draft.ammo());
        draft.reset(CAPACITY);
        equal(noAmmo, draft.settings());
        Settings missile = new Settings(null, new Ammo(3, 0, 1), gun,
                new Handling(Map.of(Stat.TURN, 25f), Map.of(), null, null, 0));
        draft = new WeaponDraft(missile, missile);
        draft.edit(BATCH, "2");
        draft.edit(TIME, "3");
        equal(new Ammo(3, 2f / 3, 2), draft.settings().ammo());
        draft.edit(TIME, "");
        equal(true, draft.off());
        draft = new WeaponDraft(stock, stock);
        for (String invalid : new String[]{"", "0", "1.5", "2.00000001", "-1", "NaN", "Infinity", "16777216"})
            reject(draft, SHOTS, invalid);
        for (WeaponDraft.Field key : new WeaponDraft.Field[]{UP, REFIRE, SPACING, CHARGE_FLUX})
            for (String invalid : new String[]{"", "-1", "Infinity", "NaN"}) reject(draft, key, invalid);
        reject(draft, SPACING, "0");
        draft.edit(SHOTS, "1");
        draft.edit(SPACING, "0");
        reject(draft, REFIRE, "0");
        draft.edit(UP, "0.4");
        draft.edit(REFIRE, "0");
        equal(.4f, draft.cycle().seconds());
        draft.edit(REFIRE, "0.6");
        draft.edit(CHARGE_FLUX, "30");
        draft.edit(SHOTS, "3");
        draft.edit(SPACING, "0.2");
        draft.autoCharge = true;
        draft.interruptible = true;
        draft.edit(DAMAGE, "110");
        draft.edit(FLUX, "90");
        draft.edit(TIME, "2");
        Settings changed = draft.settings();
        equal(new FiringCycle.Gun(.4f, .6f, 3, .2f, 30f, true, true), changed.cycle());
        equal(1.4f, changed.cycle().seconds());
        roundTrip(gun, changed.cycle());
        equal(changed, new WeaponDraft(stock, changed).settings());
        WeaponRates rates = WeaponRates.projectileRates((FiringCycle.Gun) changed.cycle(), 110, 30, 90, 1, changed.ammo());
        equal(330 / 1.4f, rates.dps());
        equal(282 / 1.4f, rates.fluxPerSecond());
        equal(3 / 1.4f, rates.rof());
        equal(.8f, rates.burstFireDuration());
        equal(330f, rates.burstDamage());
        equal(30 * rates.rof(), rates.empPerSecond());
        equal(1100f, rates.sustainedDps());
        rates = WeaponRates.projectileRates((FiringCycle.Gun) changed.cycle(), 220, 0, 90, 2, unlimited);
        equal(552 / 1.4f, rates.fluxPerSecond());
        equal(660 / 1.4f, rates.dps());
        rates = WeaponRates.projectileRates(new FiringCycle.Gun(0, 1, 1, 0, 0, false, false),
                300, 30, 80, 3, new Ammo(12, 0, 1));
        equal(1320f, rates.damageOver30Sec());
        equal(240f, rates.fluxPerSecond());
        draft.reset(UP);
        equal(0f, draft.cycle().up());
        equal(changed.ammo(), draft.ammo());
        equal(3, ((FiringCycle.Gun) draft.cycle()).shots());
        FiringCycle.Beam continuous = new FiringCycle.Beam(.1f, .1f, false, false, 0, 0);
        Settings zeroRange = new Settings(new Values(1, 0, 0, 0), unlimited, continuous, beam);
        equal(zeroRange, new WeaponDraft(zeroRange, zeroRange).settings());
        Settings laser = new Settings(base, unlimited, continuous, beam);
        reject(new WeaponDraft(laser, laser), RANGE, "0");
        draft = new WeaponDraft(laser, laser);
        equal(false, draft.ammoVisible());
        equal(laser, draft.settings());
        draft.burstBeam = true;
        equal(true, draft.ammoVisible());
        for (String invalid : new String[]{"", "-1", "NaN", "Infinity", "0"}) reject(draft, DURATION, invalid);
        draft.edit(DURATION, ".5");
        draft.edit(UP, ".3");
        draft.edit(DOWN, ".2");
        draft.edit(COOLDOWN, ".5");
        draft.fullPower = true;
        draft.limited = true;
        draft.edit(CAPACITY, "10");
        for (WeaponDraft.Field key : new WeaponDraft.Field[]{DOWN, COOLDOWN}) {
            reject(draft, key, "-1");
            draft.edit(key, key == DOWN ? ".2" : ".5");
        }
        FiringCycle.Beam burst = (FiringCycle.Beam) draft.cycle();
        equal(new FiringCycle.Beam(.3f, .2f, true, true, .5f, .5f), burst);
        roundTrip(continuous, burst);
        equal(1.5f, burst.seconds());
        rates = WeaponRates.beamRates(burst, 350, 200, 0, unlimited);
        equal(350 * (.5f + .333f * .2f), rates.burstDamage());
        equal(160f / 1.5f, rates.fluxPerSecond());
        equal(1f, rates.burstFireDuration());
        Settings burstStock = draft.settings();
        draft.burstBeam = false;
        equal(unlimited, draft.ammo());
        equal(false, draft.ammoVisible());
        draft.burstBeam = true;
        equal(burstStock, draft.settings());
        draft = new WeaponDraft(burstStock, burstStock);
        draft.burstBeam = false;
        equal(false, draft.ammo().limited());
        equal(0f, ((FiringCycle.Beam) draft.cycle()).duration());
        roundTrip(burst, draft.cycle());
        Map<String, Number> filtered = new LinkedHashMap<>();
        FiringCycle.readFields(Map.of("shots", 2.5, "burstBeam", 2, "duration", Float.NaN, "refire", -1,
                "chargeUp", .25, "autoCharge", 1, "unknown", 0), filtered);
        equal(Map.of("chargeUp", .25f, "autoCharge", 1), filtered);
        draft = new WeaponDraft(stock, stock);
        for (var key : new WeaponDraft.Field[]{MIN, MAX, BUILD, DECAY, TURN, ARC, SPEED, EMP, IMPACT, FADE, HEALTH}) {
            for (String invalid : new String[]{"", "-1", "Infinity", "NaN"}) reject(draft, key, invalid);
        }
        reject(draft, ACCURACY, "NaN");
        reject(draft, ARC, "361");
        reject(draft, MIN, "9");
        reject(draft, MAX, "361");
        reject(draft, HEALTH, "0");
        reject(draft, SPEED, "0");
        draft.edit(MIN, "5");
        reject(draft, MAX, "4");
        draft.edit(MAX, "5");
        draft.edit(ACCURACY, "-0.25");
        draft.edit(ARC, "360");
        draft.edit(BUILD, "3.5");
        draft.edit(DECAY, "7");
        draft.edit(FADE, "0");
        draft.edit(HEALTH, "90");
        draft.edit(EMP, "80");
        draft.edit(SPEED, "1200");
        draft.edit(TURN, "70");
        draft.edit(IMPACT, "75");
        draft.cycleDamageType();
        draft.flags.put(BONUS, false);
        draft.flags.put(PASS_FIGHTERS, true);
        draft.flags.put(KILLS_ONLY, true);
        draft.flags.put(PASS_MISSILES, true);
        var payload = draft.settings().handling();
        equal(DamageType.HIGH_EXPLOSIVE, payload.type());
        equal(payload.type(), payload.displayType());
        equal(1200f, payload.aimSpeed());
        equal(80f, payload.emp());
        equal(.75f, payload.travelSeconds(900));
        equal(0f, payload.recoverySeconds());
        equal(8 / 15f, projectile.recoverySeconds());
        equal(Float.NaN, projectile.withOverrides(Map.of("spreadRecovery", 0f)).recoverySeconds());
        equal(.5f, beam.travelSeconds(1200));
        equal(Float.NaN, beam.recoverySeconds());
        roundTrip(projectile, payload);
        equal(draft.settings(), new WeaponDraft(stock, draft.settings()).settings());
        draft.reset(SPEED);
        equal(850f, draft.settings().handling().aimSpeed());
        draft.damageType = projectile.type();
        equal(DamageType.ENERGY, draft.settings().handling().displayType());
        roundTrip(projectile, draft.settings().handling());
        draft = new WeaponDraft(laser, laser);
        reject(draft, BEAM_SPEED, "0");
        draft.edit(BEAM_SPEED, "1200");
        draft.edit(EMP, "50");
        draft.cycleDamageType();
        draft.flags.put(PIERCE_FIGHTERS, true);
        draft.flags.put(PIERCE_MISSILES, false);
        equal(DamageType.KINETIC, draft.settings().handling().type());
        roundTrip(beam, draft.settings().handling());
        equal(draft.settings(), new WeaponDraft(laser, draft.settings()).settings());
        equal(beam, beam.withOverrides(Map.of("minSpread", 5f, "projectileSpeed", 4f, "passMissiles", 1)));
        equal(missile.handling(), missile.handling().withOverrides(Map.of("damageType", 4, "emp", 1f, "impact", 1f)));
        equal(projectile, projectile.withOverrides(Map.of("range", 700, "refire", .8f)));
        filtered.clear();
        Handling.readFields(Map.of("damageType", 1.5, "speedBonuses", -1, "pierceMissiles", 1.2, "extraArc", 400,
                "projectileSpeed", 0, "projectileHp", -1, "turnRate", Float.NaN, "emp", 42, "passFighters", 1), filtered);
        equal(Map.of("emp", 42f, "passFighters", 1), filtered);
        rates = WeaponRates.projectileRates(gun, 200, 160, 25, 2, original);
        equal(160f, rates.empPerShot());
        equal(160f * rates.rof(), rates.empPerSecond());
        rates = WeaponRates.beamRates(continuous, 100, 60, 50, unlimited);
        equal(50f, rates.empPerSecond());
        equal(4500f, rates.damageOver30Sec());
        Handling guided = new Handling(Map.ofEntries(
                Map.entry(Stat.OP, 7f), Map.entry(Stat.LAUNCH, 200f), Map.entry(Stat.FLIGHT, 3f),
                Map.entry(Stat.ARM, .5f), Map.entry(Stat.FLAMEOUT, 1f), Map.entry(Stat.TOP_SPEED, 1000f),
                Map.entry(Stat.ACCEL, 2000f), Map.entry(Stat.BRAKE, 2000f), Map.entry(Stat.STEER, 500f),
                Map.entry(Stat.TURN_ACCEL, 2000f), Map.entry(Stat.MISSILE_HP, 250f), Map.entry(Stat.RADIUS, 175f),
                Map.entry(Stat.CORE, 75f), Map.entry(Stat.EDGE, 0f), Map.entry(Stat.BLAST_TIME, .1f)),
                Map.of(FIZZLE, true), DamageType.ENERGY, DamageType.ENERGY, Float.MAX_VALUE);
        Settings torpedo = new Settings(base, original, gun, guided);
        draft = new WeaponDraft(torpedo, torpedo);
        equal(torpedo, draft.settings());
        for (String invalid : new String[]{"-1", "3.5", "10000", "1.000000001", "NaN", "Infinity"})
            reject(draft, OP, invalid);
        for (var field : new WeaponDraft.Field[]{FLIGHT, TOP_SPEED, MISSILE_HP, RADIUS, BLAST_TIME})
            reject(draft, field, "0");
        for (var field : new WeaponDraft.Field[]{ARM, LAUNCH, FLAMEOUT, ACCEL, BRAKE, STEER, TURN_ACCEL, CORE, EDGE})
            reject(draft, field, "-1");
        reject(draft, CORE, "176");
        reject(draft, RADIUS, "74");
        reject(draft, EDGE, "101");
        draft.edit(EDGE, "80");
        reject(draft, DAMAGE, "79");
        draft.edit(OP, "0");
        draft.edit(LAUNCH, "100");
        draft.edit(FLIGHT, "4.5");
        draft.edit(TOP_SPEED, "750");
        draft.edit(ARM, ".2");
        draft.edit(MISSILE_HP, "350");
        draft.edit(RADIUS, "210");
        draft.edit(CORE, "130");
        draft.edit(BLAST_TIME, ".3");
        draft.flags.put(FIZZLE, false);
        var missileEdit = draft.settings();
        equal(Float.MAX_VALUE, missileEdit.handling().aimSpeed());
        equal(0f, missileEdit.handling().stats().get(Stat.OP));
        roundTrip(guided, missileEdit.handling());
        equal(missileEdit, new WeaponDraft(torpedo, missileEdit).settings());
        equal(guided, guided.withOverrides(Map.of("projectileSpeed", 1500f, "projectileHp", 200f)));
        equal(false, Fitting.unsafe(1, 0));
        equal(false, Fitting.unsafe(-2, -1));
        equal(false, Fitting.unsafe(-1, -1));
        equal(true, Fitting.unsafe(0, -1));
        equal(true, Fitting.unsafe(-1, -2));
        checkCompatibility(stock);
        var ammoBonus = new com.fs.starfarer.api.combat.StatBonus();
        equal(4, LiveMounts.capacity(4, ammoBonus));
        ammoBonus.modifyPercent("skill", 50);
        equal(9, LiveMounts.capacity(6, ammoBonus));
        equal(4, LiveMounts.capacity(3, ammoBonus));
        ammoBonus.modifyFlat("hullmod", 2);
        equal(6, LiveMounts.capacity(3, ammoBonus));
        equal(Ammo.UNLIMITED, LiveMounts.capacity(Ammo.UNLIMITED, ammoBonus));
        equal(19, LiveMounts.capacity(19, null));
        checkLayout();
        checkFilters();
        String report = EditReport.diff(stock, changed, false, false);
        equal(true, report.contains("CSV \"damage/shot\"  100 -> 110"));
        equal(true, report.contains("CSV \"energy/shot\"  25 -> 90"));
        equal(true, report.contains("CSV \"chargedown\"  0.55 -> 0.6"));
        equal(true, report.contains(".wpn autocharge  false -> true"));
        equal(false, report.contains("CSV \"range\""));
        equal(true, report.contains("Derived reload time  4 -> 2"));
        report = EditReport.diff(laser, burstStock, true, false);
        equal(true, report.contains("Continuous -> Burst"));
        equal(true, report.contains("Unlimited -> 10"));
        equal(true, report.contains(".wpn beamFireOnlyOnFullCharge  false -> true"));
        equal(true, report.contains("CSV \"burst size\"  0 -> 0.5"));
        equal("CSV \"damage/second\"", EditReport.location(DAMAGE, true));
        equal("CSV \"energy/second\"", EditReport.location(FLUX, true));
        report = EditReport.diff(torpedo, missileEdit, false, true);
        equal(true, report.contains(".proj explosionSpec.coreRadius  75 -> 130"));
        equal(true, report.contains(".proj fizzleOnReachingWeaponRange  true -> false"));
        equal(true, report.contains("CSV \"OPs\"  7 -> 0"));
        equal(true, report.contains("CSV \"proj hitpoints\"  250 -> 350"));
        equal(true, report.contains("CSV \"launch speed\"  200 -> 100"));
        equal("Vanilla (Starsector)", EditReport.source(null));
        System.out.println("Weapon draft checks passed: " + checks);
    }

    private static void checkCompatibility(Settings stock) {
        var gun = (FiringCycle.Gun) stock.cycle();
        var rates = WeaponRates.projectileRates(gun, 100, 0, 25, 1, stock.ammo());
        var entry = new CampaignWeapons.Entry("ac", "Autocannon", null, stock.base(), stock.ammo(),
                rates, gun, stock.handling(), null, null);
        equal(true, CampaignWeapons.inactiveReason(null, Map.of("damage", 120)).contains("missing"));
        equal(true, CampaignWeapons.inactiveReason(entry, Map.of("range", 810)) == null);
        equal(true, CampaignWeapons.inactiveReason(entry, Map.of("range", 810, "chargeDown", 1)).contains("chargeDown"));
        equal(true, CampaignWeapons.inactiveReason(entry, Map.of("missileSpeed", 900)).contains("missileSpeed"));
        equal(true, CampaignWeapons.inactiveReason(entry, Map.of("ammoPerSecond", 40000f)) != null);
        equal(true, CampaignWeapons.inactiveReason(entry, Map.of("unknown", 1, "range", 810)).contains("unknown"));
        equal(true, CampaignWeapons.inactiveReason(entry, Map.of("damageType", 55)).contains("damageType"));
        var all = CampaignWeapons.serialize(entry, stock, null);
        equal(true, all.size() > 20);
        equal(all, CampaignWeapons.readFields(all));
        equal(true, CampaignWeapons.inactiveReason(entry, all) == null);
        equal(Map.of(), CampaignWeapons.serialize(entry, stock, stock));
        equal(Map.of("range", 810f), CampaignWeapons.serialize(entry, entry.effective(Map.of("range", 810)), stock));

        var sentinel = new FiringCycle.Gun(0, .5f, 0, 0, 0, false, false);
        var mod = new CampaignWeapons.Entry("native_zero", "Mod cannon", null, stock.base(), stock.ammo(),
                rates, sentinel, stock.handling(), null, null);
        var nativeDraft = new WeaponDraft(mod.original(), mod.original());
        equal(mod.original(), nativeDraft.settings());
        nativeDraft.edit(RANGE, "999");
        equal(Map.of("range", 999f), CampaignWeapons.serialize(mod, nativeDraft.settings(), mod.original()));
        equal(true, CampaignWeapons.inactiveReason(mod, Map.of("range", 999f)) == null);
        equal(true, CampaignWeapons.inactiveReason(mod, Map.of("shots", 0)) != null);
        nativeDraft.edit(REFIRE, ".45");
        equal(0, ((FiringCycle.Gun) nativeDraft.settings().cycle()).shots());
        equal(true, mod.preview(nativeDraft.settings()) == null);
        nativeDraft.edit(SHOTS, "1");
        equal(1, ((FiringCycle.Gun) nativeDraft.settings().cycle()).shots());
        nativeDraft.reset(SHOTS);
        equal(0, ((FiringCycle.Gun) nativeDraft.settings().cycle()).shots());
        reject(nativeDraft, SHOTS, "0.00000000001");
        var filters = new CampaignFilters();
        var missing = java.util.stream.IntStream.range(0, 2000).mapToObj(i ->
                new CampaignWeapons.Entry("absent_" + i, "Missing", null, null, null, null, null, null, null, "Missing")).toList();
        filters.index(missing);
        filters.toggle(DESIGN, "Missing");
        equal(2000L, missing.stream().filter(filters::matches).count());
        filters.index(java.util.List.of());
        equal(0, filters.count());
    }

    private static void checkFilters() {
        var dme = WeaponSearch.of("Horn Attack Gun", "istl_NTKcannon",
                "Dassault-Mikoyan Engineering", "istl_dassaultmikoyan");
        equal(true, dme.matches(new String[]{"dme", "horn"}));
        equal(true, dme.matches(new String[]{"mikoyan", "ntkcannon"}));
        equal(true, dme.matches(new String[]{"istl_dassaultmikoyan"}));
        equal(false, dme.matches(new String[]{"uaf", "horn"}));
        equal(true, WeaponSearch.of("Other", "test", "United Aurora Federation", "source")
                .matches(new String[]{"uaf"}));
        equal(true, WeaponSearch.of("Other", "test", "Vanilla", "starsector").matches(new String[]{"vanilla"}));
        var filters = new CampaignFilters();
        var row = Map.of(DESIGN, Set.of("Common"), SIZE, Set.of("Small"),
                TYPE, Set.of("Energy", "Beam"), CampaignFilters.Group.DAMAGE, Set.of("Kinetic"));
        equal(true, filters.matches(row));
        filters.toggle(TYPE, "Ballistic");
        equal(false, filters.matches(row));
        filters.toggle(TYPE, "Beam");
        filters.toggle(SIZE, "Small");
        equal(true, filters.matches(row));
        filters.toggle(DESIGN, "Other");
        equal(false, filters.matches(row));
        filters.toggle(DESIGN, null);
        equal(true, filters.matches(row));
        filters.toggle(TYPE, "Beam");
        equal(false, filters.matches(row));
        filters.clear();
        equal(true, filters.matches(row));
        equal(0, filters.count());
    }

    private static void checkLayout() {
        equal("Short", EditorWidgets.fit("Short", 5, String::length));
        String design = EditorWidgets.fit("Experimental technology group 19 (50)", 26, String::length);
        equal(true, design.endsWith("19 (50)") && design.length() <= 26);
        equal("abcd...yz", EditorWidgets.fit("abcdefghijklmnopqrstuvwxyz", 9, String::length));
        equal(566f, EditorLayout.codexHeight(800));
        equal(616f, EditorLayout.codexHeight(1280));
        equal(1, EditorLayout.columns(879));
        equal(2, EditorLayout.columns(880));
        equal(15, EditorLayout.campaign(1280, 800).pageSize());
        equal(26, EditorLayout.campaign(1920, 1280).pageSize());
        equal(EditorLayout.campaign(1920, 1280), EditorLayout.campaign(3840, 2160));
        for (int[] screen : new int[][]{{1024, 768}, {1280, 800}, {1366, 768}, {1600, 900},
                {1920, 1080}, {1920, 1280}, {2560, 1440}}) {
            EditorLayout layout = EditorLayout.campaign(screen[0], screen[1]);
            equal(true, layout.width() <= screen[0] - 92 && layout.height() <= screen[1] - 116);
            equal(true, layout.pageSize() * 35 + 143 <= layout.height());
            float form = layout.formWidth();
            int columns = EditorLayout.columns(form);
            equal(screen[0] >= 1280 ? 2 : 1, columns);
            float column = EditorLayout.columnWidth(form);
            equal(true, column >= 423);
            equal(true, columns * column + (columns - 1) * 16 + 18 <= form);
        }
    }

    private static void roundTrip(Handling original, Handling edited) {
        Map<String, Number> saved = new LinkedHashMap<>(), fields = new LinkedHashMap<>();
        edited.saveDifferences(original, saved);
        Handling.readFields(saved, fields);
        equal(saved, fields);
        equal(edited, original.withOverrides(fields));
        equal(original, original.withOverrides(Map.of()));
        fields.clear();
        original.saveDifferences(original, fields);
        equal(Map.of(), fields);
    }

    private static void roundTrip(FiringCycle original, FiringCycle edited) {
        Map<String, Number> saved = new LinkedHashMap<>(), fields = new LinkedHashMap<>();
        edited.saveDifferences(original, saved);
        FiringCycle.readFields(saved, fields);
        equal(saved, fields);
        equal(edited, original.withOverrides(fields));
        equal(original, original.withOverrides(Map.of()));
        fields.clear();
        original.saveDifferences(original, fields);
        equal(Map.of(), fields);
    }

    private static void barrels(Settings stock) {
        var stats = new java.util.EnumMap<>(stock.handling().stats());
        stats.put(Stat.BARREL_MODE, 0f);
        var h = new Handling(stats, stock.handling().flags(), DamageType.KINETIC, DamageType.KINETIC, 850f);
        var original = new Settings(stock.base(), stock.ammo(), stock.cycle(), h);
        var draft = new WeaponDraft(original, original);
        equal(BarrelMode.ALTERNATING, draft.barrelMode);
        for (int count : new int[]{1, 2, 3, 1}) {
            draft.barrelMode = draft.barrelMode.next();
            var mode = draft.barrelMode;
            equal(count, mode.rounds(3));
            var settings = draft.settings();
            equal(mode, settings.handling().barrelMode());
            equal(mode, new WeaponDraft(original, settings).barrelMode);
            var saved = new LinkedHashMap<String, Number>();
            settings.handling().saveDifferences(h, saved);
            equal(mode == BarrelMode.ALTERNATING ? Map.of() : Map.of("barrelMode", (float) mode.code), saved);
            equal(settings.handling(), h.withOverrides(CampaignWeapons.readFields(saved)));
            String report = EditReport.diff(original, settings, false, false);
            equal(mode != BarrelMode.ALTERNATING, report.contains(".wpn barrelMode  ALTERNATING -> " + mode));
        }
        equal(original, draft.settings());
        equal(stock.handling(), stock.handling().withOverrides(Map.of("barrelMode", 3)));
        for (Number bad : new Number[]{-1, 4, .5, 1.00000001, Float.NaN, Double.POSITIVE_INFINITY})
            equal(Map.of(), CampaignWeapons.readFields(Map.of("barrelMode", bad)));
    }

    private static void targeting(Settings stock) {
        var stats = new java.util.EnumMap<>(stock.handling().stats());
        stats.put(Stat.PD_MODE, 1f);
        var h = new Handling(stats, stock.handling().flags(), DamageType.KINETIC, DamageType.KINETIC, 850f);
        var original = new Settings(stock.base(), stock.ammo(), stock.cycle(), h);
        var hints = EnumSet.of(AIHints.PD, AIHints.ANTI_FTR, AIHints.STRIKE);
        var draft = new WeaponDraft(original, original);
        equal(PointDefense.DEFENSE, draft.pointDefense);
        for (int i = 0; i < 4; i++) {
            draft.pointDefense = draft.pointDefense.next();
            var mode = draft.pointDefense;
            mode.write(hints);
            equal(mode, PointDefense.read(hints));
            equal(true, hints.containsAll(Set.of(AIHints.ANTI_FTR, AIHints.STRIKE)));
            var settings = draft.settings();
            equal(mode, settings.handling().pointDefense());
            equal(mode, new WeaponDraft(original, settings).pointDefense);
            var saved = new LinkedHashMap<String, Number>();
            settings.handling().saveDifferences(h, saved);
            equal(mode == PointDefense.DEFENSE ? Map.of() : Map.of("pointDefense", (float) mode.code), saved);
            equal(settings.handling(), h.withOverrides(CampaignWeapons.readFields(saved)));
            String report = EditReport.diff(original, settings, false, false);
            equal(mode != PointDefense.DEFENSE, report.contains("PD -> " + mode.forReport()));
        }
        equal(EnumSet.of(AIHints.PD, AIHints.ANTI_FTR, AIHints.STRIKE), hints);
        equal(original, draft.settings());
        equal(true, PointDefense.read(Set.of(AIHints.PD_ALSO)) == null);
        equal(true, PointDefense.read(Set.of(AIHints.PD_ONLY, AIHints.PD)) == null);
        equal(stock.handling(), stock.handling().withOverrides(Map.of("pointDefense", 3)));
        for (Number bad : new Number[]{-1, 4, 1.1, 1.00000001, Float.NaN, Double.POSITIVE_INFINITY})
            equal(Map.of(), CampaignWeapons.readFields(Map.of("pointDefense", bad)));
    }

    private static void roundTrip(Ammo original, Ammo edited) {
        Map<String, Number> fields = new LinkedHashMap<>();
        edited.saveDifferences(original, fields);
        equal(edited, original.withOverrides(fields));
        equal(original, original.withOverrides(Map.of()));
    }

    private static void reject(WeaponDraft draft, WeaponDraft.Field field, String input) {
        draft.edit(field, input);
        try {
            draft.settings();
            throw new AssertionError("Accepted " + field + "=" + input);
        } catch (IllegalArgumentException expected) {
            checks++;
        }
        draft.reset(field);
    }

    private static void equal(Object expected, Object actual) {
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
        checks++;
    }
}
