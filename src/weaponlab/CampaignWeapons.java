package weaponlab;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.GameState;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.CoreUITabId;
import com.fs.starfarer.api.combat.WeaponAPI.WeaponType;
import com.fs.starfarer.api.loading.BeamWeaponSpecAPI;
import com.fs.starfarer.api.loading.MissileSpecAPI;
import com.fs.starfarer.api.loading.ProjectileSpecAPI;
import com.fs.starfarer.api.loading.ProjectileWeaponSpecAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.log4j.Logger;
import weaponlab.WeaponEdit.Values;

/** Global weapon specs belong to the process. Only sparse numeric maps belong to the save. */
final class CampaignWeapons {
    static final Logger LOG = Global.getLogger(CampaignWeapons.class);
    static final String KEY = "shared_weapon_lab.overrides.v1";
    private static CampaignWeapons active;

    record Settings(Values base, Ammo ammo, FiringCycle cycle, Handling handling) {}

    record Entry(String id, String name, WeaponSpecAPI spec, Values baseline, Ammo originalAmmo,
                 WeaponRates originalRates, FiringCycle originalCycle, Handling originalHandling,
                 MissileSupport missile, String reason) {
        boolean direct() { return reason == null; }
        Handling liveHandling() {
            return Handling.read(spec, direct(), !originalHandling.flags().isEmpty(), missile,
                    originalHandling.pointDefense() != null);
        }
        boolean beam() { return spec instanceof BeamWeaponSpecAPI; }
        boolean editable() { return baseline != null || originalAmmo != null; }
        Settings original() { return new Settings(baseline, originalAmmo, originalCycle, originalHandling); }
        boolean ammoEditable() { return ammoEditable(originalCycle); }
        boolean ammoEditable(FiringCycle cycle) {
            return originalAmmo != null && (!(cycle instanceof FiringCycle.Beam b) || b.burst() || originalAmmo.limited());
        }

        static Values read(WeaponSpecAPI spec) {
            if (spec instanceof BeamWeaponSpecAPI beam) {
                return new Values(beam.getDamagePerSecond(), beam.getMaxRange(), beam.getMaxRange(),
                        beam.getEnergyPerSecond());
            }
            if (spec.getProjectileSpec() instanceof MissileSpecAPI m) {
                return new Values(m.getDamage() == null ? 0f : m.getDamage().getBaseDamage(), spec.getMaxRange(),
                        spec.getMaxRange(), ((ProjectileWeaponSpecAPI) spec).getEnergyPerShot());
            }
            return Values.read((ProjectileWeaponSpecAPI) spec);
        }

        WeaponRates preview(Settings settings) {
            Ammo ammo = settings.ammo();
            FiringCycle timing = settings.cycle();
            if (timing instanceof FiringCycle.Gun gun && gun.shots() == 0) return null;
            boolean sameCycle = originalCycle.equals(timing);
            if (!direct()) {
                if (originalRates == null) return null;
                ProjectileWeaponSpecAPI gun = (ProjectileWeaponSpecAPI) spec;
                float flux = baseline == null ? gun.getEnergyPerShot() : settings.base().flux();
                if (sameCycle && (baseline == null || flux == baseline.flux()))
                    return ammo.equals(originalAmmo) ? originalRates : originalRates.withAmmo(gun, ammo);
                return WeaponRates.projectileRates((FiringCycle.Gun) timing, originalRates.damagePerShot(),
                        originalRates.empPerShot(), flux, WeaponRates.barrels(gun), ammo);
            }
            Values v = settings.base();
            if (v.damage() == baseline.damage() && v.flux() == baseline.flux() && sameCycle
                    && settings.handling().barrelMode() == originalHandling.barrelMode()
                    && settings.handling().emp() == originalHandling.emp()
                    && ammo.equals(originalAmmo) && originalRates != null && originalRates.finite()) return originalRates;
            return WeaponRates.calculate(spec, v.damage(), v.flux(), ammo, timing, settings.handling().emp(),
                    settings.handling().barrelMode());
        }

        Settings effective(Map<String, Number> fields) {
            FiringCycle timing = originalCycle.withOverrides(fields);
            Ammo ammo = ammoEditable(timing) ? originalAmmo.withOverrides(fields) : originalAmmo;
            Handling handling = originalHandling.withOverrides(fields);
            if (baseline == null) return new Settings(null, ammo, timing, handling);
            return new Settings(new Values(direct() ? fields.getOrDefault("damage", baseline.damage()).floatValue()
                    : baseline.damage(),
                    fields.getOrDefault("range", baseline.range()).floatValue(),
                    fields.getOrDefault("range", baseline.projectileRange()).floatValue(),
                    fields.getOrDefault("flux", baseline.flux()).floatValue()), ammo, timing, handling);
        }

        void write(Settings before, Settings target) {
            target.ammo().write(spec, before.ammo());
            target.cycle().write(spec, before.cycle());
            target.handling().write(spec, before.handling());
            Values old = before.base(), next = target.base();
            if (baseline != null) writeBase(old, next);
            if (!before.cycle().equals(target.cycle()) || !before.ammo().equals(target.ammo())
                    || before.handling().barrelMode() != target.handling().barrelMode()
                    || before.handling().emp() != target.handling().emp()
                    || baseline != null && (old.damage() != next.damage() || old.flux() != next.flux())) {
                // Restore the exact loader snapshot, including undefined efficiency on zero-damage beams.
                boolean defaults = target.cycle().equals(originalCycle) && target.ammo().equals(originalAmmo)
                        && target.handling().barrelMode() == originalHandling.barrelMode()
                        && target.handling().emp() == originalHandling.emp()
                        && (baseline == null || next.damage() == baseline.damage() && next.flux() == baseline.flux());
                WeaponRates nextRates = defaults ? originalRates : preview(target);
                RateCache.update(spec, nextRates != null && nextRates.finite() ? nextRates : originalRates);
            }
        }

        // Keep separate weapon and projectile ranges when restoring a mod's defaults.
        private void writeBase(Values old, Values next) {
            if (old.range() != next.range()) spec.setMaxRange(next.range());
            if (spec instanceof BeamWeaponSpecAPI beam) {
                if (old.damage() != next.damage()) beam.setDamagePerSecond(next.damage());
                if (old.flux() != next.flux()) beam.setEnergyPerSecond(next.flux());
            } else if (spec.getProjectileSpec() instanceof MissileSpecAPI m) {
                if (direct() && old.damage() != next.damage()) {
                    m.getDamage().setDamage(next.damage());
                    if (m.getExplosionSpec() != null) m.getExplosionSpec().setMaxDamage(next.damage());
                }
                if (old.flux() != next.flux()) ((ProjectileWeaponSpecAPI) spec).setEnergyPerShot(next.flux());
            } else {
                ProjectileWeaponSpecAPI weapon = (ProjectileWeaponSpecAPI) spec;
                ProjectileSpecAPI shot = WeaponEdit.projectile(weapon);
                if (old.damage() != next.damage()) shot.getDamage().setDamage(next.damage());
                if (old.projectileRange() != next.projectileRange()) shot.setMaxRange(next.projectileRange());
                if (old.flux() != next.flux()) weapon.setEnergyPerShot(next.flux());
            }
        }
    }

    final List<Entry> catalog = new ArrayList<>();
    private final Map<String, Entry> byId = new LinkedHashMap<>();
    private final Map<String, Map<String, Number>> overrides = new LinkedHashMap<>();
    private final Map<String, String> inactive = new LinkedHashMap<>();
    private final SectorAPI sector;

    private final CombatEngineAPI mission;

    static CampaignWeapons temporary(CombatEngineAPI engine) {
        return new CampaignWeapons(null, engine);
    }

    private static void indexOwners(WeaponSpecAPI spec, Map<Object, String> owners) {
        if (spec.getAIHints() != null)
            owners.merge(spec.getAIHints(), spec.getWeaponId(), (a, b) -> a.equals(b) ? a : "");
        if (spec instanceof BeamWeaponSpecAPI beam && beam.getPierceSet() != null) {
            owners.merge(beam.getPierceSet(), spec.getWeaponId(), (a, b) -> a.equals(b) ? a : "");
        }
        if (spec.getProjectileSpec() instanceof MissileSpecAPI m) MissileSupport.index(owners, spec.getWeaponId(), m);
        if (spec.getProjectileSpec() instanceof ProjectileSpecAPI shot) {
            for (Object object : new Object[] {shot, shot.getDamage()}) {
                if (object != null) owners.merge(object, spec.getWeaponId(), (a, b) -> a.equals(b) ? a : "");
            }
        }
    }

    private static Entry inspect(WeaponSpecAPI spec, Map<Object, String> owners) {
        String id = spec.getWeaponId(), name = spec.getWeaponName();
        String reason = null;
        MissileSupport missile = null;
        if (spec.getType() == WeaponType.DECORATIVE) reason = "This is a decorative mount.";
        else if (spec instanceof ProjectileWeaponSpecAPI gun && spec.getProjectileSpec() instanceof MissileSpecAPI m) {
            missile = MissileSupport.inspect(gun, m, owners);
            reason = missile.reason();
        } else if (!(spec instanceof BeamWeaponSpecAPI)) {
            if (!(spec instanceof ProjectileWeaponSpecAPI) || !(spec.getProjectileSpec() instanceof ProjectileSpecAPI shot)) {
                reason = "Damage and range use a separate payload model.";
            } else if (shot.getDamage() == null) {
                reason = "This projectile has no editable base damage.";
            } else if (!id.equals(owners.get(shot)) || !id.equals(owners.get(shot.getDamage()))) {
                reason = "Another weapon ID shares this payload.";
            }
        }
        boolean hasSupply = spec.getType() != WeaponType.DECORATIVE
                && (spec instanceof ProjectileWeaponSpecAPI || spec instanceof BeamWeaponSpecAPI);
        return new Entry(id, name == null || name.isBlank() ? id : name, spec,
                reason == null || missile != null ? Entry.read(spec) : null, hasSupply ? Ammo.read(spec) : null,
                hasSupply ? WeaponRates.snapshot(spec) : null, hasSupply ? FiringCycle.read(spec) : null,
                hasSupply ? Handling.read(spec, reason == null, spec instanceof BeamWeaponSpecAPI beam
                        && id.equals(owners.get(beam.getPierceSet())), missile,
                        id.equals(owners.get(spec.getAIHints()))) : null, missile, reason);
    }

    private CampaignWeapons(SectorAPI sector, CombatEngineAPI mission) {
        this.mission = mission;
        this.sector = sector;
        List<WeaponSpecAPI> specs = Global.getSettings().getActuallyAllWeaponSpecs();
        Map<Object, String> owners = new IdentityHashMap<>();
        Map<String, WeaponSpecAPI> weapons = new LinkedHashMap<>();
        for (WeaponSpecAPI spec : specs) {
            if (spec == null) continue;
            String id = spec.getWeaponId();
            if (id == null || id.isBlank()) continue;
            try {
                indexOwners(spec, owners);
                weapons.putIfAbsent(id, spec);
            } catch (RuntimeException error) {
                LOG.warn("[SWL-CAM] Could not index weapon " + id, error);
            }
        }
        weapons.forEach((id, spec) -> {
            try {
                Entry entry = inspect(spec, owners);
                catalog.add(entry);
                byId.put(id, entry);
            } catch (RuntimeException error) {
                // A custom spec must not prevent opening a campaign. Keep saved fields inactive.
                LOG.warn("[SWL-CAM] Unsupported weapon " + id, error);
            }
        });
        catalog.sort(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Entry::id));
        if (sector != null && sector.getPersistentData().get(KEY) instanceof Map<?, ?> saved) {
            for (var row : saved.entrySet()) {
                if (!(row.getKey() instanceof String id) || !(row.getValue() instanceof Map<?, ?> data)) continue;
                Map<String, Number> fields = new LinkedHashMap<>();
                data.forEach((key, value) -> {
                    if (key instanceof String field && value instanceof Number number) fields.put(field, number);
                });
                if (fields.isEmpty()) continue;
                overrides.put(id, fields);
                Entry entry = byId.get(id);
                String reason = inactiveReason(entry, fields);
                if (reason != null) {
                    inactive.put(id, reason);
                    LOG.warn("[SWL-CAM] INACTIVE id=" + id + " reason=" + reason);
                }
            }
        }
    }

    static CampaignWeapons forSector(SectorAPI sector) {
        if (active == null || active.sector != sector) {
            leave();
            CampaignWeapons incoming = new CampaignWeapons(sector, null);
            active = incoming;
            try {
                incoming.overrides.forEach(incoming::loadOverride);
            } catch (RuntimeException error) {
                leave();
                throw error;
            }
            LOG.info("[SWL-CAM] READY overrides=" + incoming.count() + " weapons=" + incoming.catalog.size());
        }
        return active;
    }

    private void loadOverride(String id, Map<String, Number> fields) {
        if (inactive.containsKey(id)) return;
        try {
            change(byId.get(id), Map.of(), fields, "LOAD");
        } catch (IllegalArgumentException error) {
            // change() rolled this ID back. Keep the saved fields for a compatible mod version.
            inactive.put(id, "The loaded weapon rejected this edit. See starsector.log.");
            LOG.warn("[SWL-CAM] INACTIVE id=" + id + " reason=load failed", error);
        }
    }

    static void leave() {
        if (active == null) return;
        active.restoreSpecs();
        active = null;
    }

    // Teardown restores shared specs only. The old engine and its mounts are going away.
    void restoreSpecs() {
        for (String id : overrides.keySet()) {
            if (!inactive.containsKey(id)) change(byId.get(id), overrides.get(id), Map.of(), "LEAVE");
        }
    }

    // A changed mod can make a previously valid group unsafe. Keep it intact for a future load.
    static String inactiveReason(Entry entry, Map<String, Number> fields) {
        if (entry == null) return "This weapon ID is missing from the enabled game and mods.";
        if (!entry.editable()) return entry.reason();
        var parsed = readFields(fields);
        for (String key : fields.keySet()) if (!parsed.containsKey(key))
            return "This saved setting is invalid or unknown to this editor: " + key + ".";
        try {
            Settings target = entry.effective(fields);
            validate(entry, target);
            // Serialize the entire target, including values equal to the new baseline.
            // A field silently ignored by withOverrides must not produce a partial edit.
            var supported = serialize(entry, target, null);
            for (var field : fields.entrySet()) {
                Number actual = supported.get(field.getKey());
                if (actual == null || actual.floatValue() != field.getValue().floatValue())
                    return "The current weapon no longer supports this saved setting: " + field.getKey() + ".";
            }
            return null;
        } catch (IllegalArgumentException ex) {
            return ex.getMessage() == null ? "Invalid saved values." : ex.getMessage();
        } catch (RuntimeException ex) {
            LOG.warn("[SWL-CAM] Cannot validate " + entry.id(), ex);
            return "This mod's weapon data cannot use the saved edit.";
        }
    }

    static Map<String, Number> readFields(Map<?, ?> data) {
        Map<String, Number> fields = new LinkedHashMap<>();
        for (String key : List.of("damage", "range", "flux", "ammoPerSecond")) {
            if (data.get(key) instanceof Number n && Float.isFinite(n.floatValue())
                    && ("range".equals(key) ? n.floatValue() > 0 : n.floatValue() >= 0)) {
                fields.put(key, n.floatValue());
            }
        }
        if (data.get("capacity") instanceof Number n &&
                (n.doubleValue() == Ammo.UNLIMITED || Ammo.wholeRounds(n.doubleValue()))) fields.put("capacity", n.intValue());
        if (data.get("reloadSize") instanceof Number n && Ammo.wholeRounds(n.doubleValue())) fields.put("reloadSize", n.floatValue());
        FiringCycle.readFields(data, fields);
        Handling.readFields(data, fields);
        return fields;
    }

    List<Entry> manageable() {
        List<Entry> entries = new ArrayList<>(catalog);
        for (String id : inactive.keySet()) if (!byId.containsKey(id))
            entries.add(new Entry(id, "Missing - " + id, null, null, null, null, null, null, null, inactive.get(id)));
        return entries;
    }

    String inactive(String id) { return inactive.get(id); }
    String savedFields(String id) { return overrides.getOrDefault(id, Map.of()).toString(); }

    Entry entry(String id) { return byId.get(id); }
    int count() { return overrides.size(); }
    String exportEdits() { return EditReport.export(this, overrides); }
    boolean modified(String id) { return overrides.containsKey(id); }
    Settings values(Entry e) { return inactive.containsKey(e.id()) ? e.original() : e.effective(overrides.getOrDefault(e.id(), Map.of())); }

    private void change(Entry e, Map<String, Number> previous, Map<String, Number> next, String action) {
        Settings before = e.effective(previous), target = e.effective(next);
        try {
            e.write(before, target);
            if (Global.getCurrentState() == GameState.COMBAT && !action.equals("LOAD") && !action.equals("LEAVE")) {
                var engine = Global.getCombatEngine();
                if (engine != null && (mission == engine || (sector != null && engine.isInCampaign())))
                    LiveMounts.change(engine, e, before, target);
            }
        } catch (RuntimeException error) {
            try {
                e.write(target, before);
            } catch (RuntimeException rollback) {
                error.addSuppressed(rollback);
                throw new IllegalStateException("Could not restore " + e.id(), error);
            }
            if (error instanceof IllegalArgumentException invalid) throw invalid;
            LOG.warn("[SWL-CAM] Rejected edit for " + e.id(), error);
            throw new IllegalArgumentException("The weapon rejected this edit. See starsector.log.", error);
        }
        try {
            LOG.info("[SWL-CAM] " + action + " id=" + e.id() + " base=" + e.baseline()
                    + " live=" + (e.baseline() == null ? null : Entry.read(e.spec()))
                    + " ammo=" + Ammo.read(e.spec()) + " cycle=" + FiringCycle.read(e.spec())
                    + " handling=" + e.liveHandling()
                    + " rates=" + WeaponRates.snapshot(e.spec()));
        } catch (RuntimeException error) {
            LOG.warn("[SWL-CAM] Unable to log mounted stats for " + e.id(), error);
        }
    }

    private static void validate(Entry e, Settings settings) {
        Ammo ammo = settings.ammo();
        if (!ammo.equals(e.originalAmmo())) ammo.validate();
        settings.cycle().validateChange(e.originalCycle());
        settings.handling().validate(e.originalHandling());
        Values base = settings.base();
        if (base == null) {
            WeaponRates rates = e.preview(settings);
            if (rates != null && rates != e.originalRates() && !rates.finite())
                throw new IllegalArgumentException("The resulting rates are too large.");
            return;
        }
        settings.handling().validatePayload(e.originalHandling(), base.damage(), e.baseline().damage());
        if (!e.direct() && base.damage() != e.baseline().damage()) throw new IllegalArgumentException(e.reason());
        if (!Float.isFinite(base.range()) || base.range() <= 0f && base.range() != e.baseline().range())
            throw new IllegalArgumentException("Enter a positive range.");
        if (!Float.isFinite(base.damage()) || base.damage() < 0f || !Float.isFinite(base.flux()) || base.flux() < 0f)
            throw new IllegalArgumentException("Enter a finite damage and flux cost of zero or more.");
        WeaponRates projected = e.preview(settings);
        if (projected != null && projected != e.originalRates() && !projected.finite()) throw new IllegalArgumentException("The resulting rates are too large.");
    }

    boolean temporary() { return mission != null; }

    boolean inCombat() {
        return mission != null || Global.getCurrentState() == GameState.COMBAT;
    }

    boolean inRefit() {
        return sector != null && sector.getCampaignUI() != null && sector.getCampaignUI().getCurrentCoreTab() == CoreUITabId.REFIT;
    }

    Fitting.Impact previewCost(Entry e, float cost) {
        return Fitting.preview(sector, Map.of(e, cost));
    }

    private void checkCosts(Map<Entry, Float> changes) {
        if (changes.isEmpty()) return;
        if (inCombat())
            throw new IllegalArgumentException("Fitting only. Change or reset OP on the campaign map.");
        if (inRefit()) throw new IllegalArgumentException("Close refit and change or reset OP from the campaign map.");
        Fitting.Impact impact = Fitting.preview(sector, changes);
        LOG.info("[SWL-CAM] OP check " + impact);
        impact.requireSafe();
    }

    private void collectCost(Map<Entry, Float> changes, Entry entry, Handling target) {
        Float next = target.stats().get(Handling.Stat.OP);
        if (next != null && !next.equals(values(entry).handling().stats().get(Handling.Stat.OP)))
            changes.put(entry, next);
    }

    void apply(Entry e, Settings settings) {
        if (!e.editable()) throw new IllegalArgumentException(e.reason());
        if (inactive.containsKey(e.id())) throw new IllegalArgumentException("Remove the inactive edit first.");
        validate(e, settings);
        Map<Entry, Float> costs = new LinkedHashMap<>();
        collectCost(costs, e, settings.handling());
        checkCosts(costs);
        replace(e, serialize(e, settings, e.original()), "APPLY");
        persist();
    }

    // A null comparison includes every supported field, otherwise save only differences.
    static Map<String, Number> serialize(Entry e, Settings settings, Settings comparison) {
        Map<String, Number> fields = new LinkedHashMap<>();
        Values b = comparison == null ? null : comparison.base();
        Values v = settings.base();
        if (v != null) {
            if (e.direct() && (b == null || v.damage() != b.damage())) fields.put("damage", v.damage());
            if (b == null || v.range() != b.range()) fields.put("range", v.range());
            if (b == null || v.flux() != b.flux()) fields.put("flux", v.flux());
        }
        if (e.ammoEditable(settings.cycle()))
            settings.ammo().saveDifferences(comparison == null ? null : comparison.ammo(), fields);
        settings.cycle().saveDifferences(comparison == null ? null : comparison.cycle(), fields);
        settings.handling().saveDifferences(comparison == null ? null : comparison.handling(), fields);
        return fields;
    }

    private void replace(Entry e, Map<String, Number> fields, String action) {
        change(e, overrides.getOrDefault(e.id(), Map.of()), fields, action);
        if (fields.isEmpty()) overrides.remove(e.id());
        else overrides.put(e.id(), fields);
    }

    void reset(Entry e) {
        if (inactive.remove(e.id()) != null) {
            overrides.remove(e.id());
            persist();
            LOG.info("[SWL-CAM] REMOVE_INACTIVE id=" + e.id());
            return;
        }
        Map<Entry, Float> costs = new LinkedHashMap<>();
        collectCost(costs, e, e.originalHandling());
        checkCosts(costs);
        replace(e, Map.of(), "RESET");
        persist();
    }

    void resetAll() {
        Map<Entry, Float> costs = new LinkedHashMap<>();
        for (String id : overrides.keySet()) {
            Entry e = byId.get(id);
            if (!inactive.containsKey(id)) collectCost(costs, e, e.originalHandling());
        }
        checkCosts(costs);
        Map<String, Map<String, Number>> previous = new LinkedHashMap<>(overrides);
        try {
            for (String id : previous.keySet()) {
                Entry e = byId.get(id);
                if (!inactive.containsKey(id)) replace(e, Map.of(), "RESET_ALL");
            }
        } catch (RuntimeException error) {
            for (var row : previous.entrySet()) {
                if (modified(row.getKey())) continue;
                Entry e = byId.get(row.getKey());
                if (e != null && e.editable()) replace(e, row.getValue(), "ROLLBACK");
                else overrides.put(row.getKey(), row.getValue());
            }
            throw error;
        }
        overrides.keySet().removeAll(inactive.keySet());
        inactive.clear();
        persist();
    }

    private void persist() {
        if (sector == null) return;
        if (overrides.isEmpty()) sector.getPersistentData().remove(KEY);
        else sector.getPersistentData().put(KEY, new LinkedHashMap<>(overrides));
    }
}
