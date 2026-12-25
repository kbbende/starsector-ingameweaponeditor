package weaponlab;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.ModSpecAPI;
import com.fs.starfarer.api.SettingsAPI;
import java.io.IOException;
import java.util.*;
import weaponlab.CampaignWeapons.Entry;
import weaponlab.CampaignWeapons.Settings;
import weaponlab.WeaponDraft.Field;

/** A user-requested snapshot of applied campaign settings. Never writes to a mod or to game data. */
final class EditReport {
    private static final String CSV = "data/weapons/weapon_data.csv";

    static String export(CampaignWeapons weapons, Map<String, Map<String, Number>> saved) {
        SettingsAPI api = Global.getSettings();
        try {
            StringBuilder text = new StringBuilder(weapons.temporary() ? "Shared Weapon Lab | Temporary combat edits\n" : "Shared Weapon Lab | Campaign edits\n")
                    .append("Weapon IDs: ").append(saved.size()).append("\n\n")
                    .append("Match the exact id in ").append(CSV).append(".\n")
                    .append("Values are absolute: enabled baseline -> applied value, before ship bonuses.\nInactive entries are stored only. Skip them when editing files.\n")
                    .append("CSV names in quotes are column headers. Preserve all unrelated cells and rows.\n")
                    .append("Check overlapping mod rows and scripts before editing. A spec and its CSV can have different sources.\n")
                    .append("For non-CSV changes, follow the weapon .wpn and its projectileSpecId to the .proj.\n")
                    .append("Unlimited ammo uses an empty ammo cell. Reload seconds = reload size / ammo per second.\n");
            Map<String, Set<String>> sources = csvSources(api, saved.keySet());
            for (String id : new TreeSet<>(saved.keySet())) {
                Entry e = weapons.entry(id);
                text.append("\n------------------------------------------------------------\n");
                text.append(e == null ? "Unavailable weapon" : clean(e.name())).append("  [id=").append(clean(id)).append("]\n");
                String active = e == null ? null : source(e.spec().getSourceMod());
                var rows = sources.getOrDefault(id, Set.of());
                String origin = rows.contains(source(null)) ? source(null)
                        : rows.size() == 1 ? rows.iterator().next()
                        : rows.size() > 1 ? "Multiple mods define this ID" : active == null ? "Unknown" : active;
                text.append("Origin: ").append(origin).append('\n');
                if (active != null && !active.equals(origin)) text.append("Active source: ").append(active).append('\n');
                for (String row : rows)
                    if (!row.equals(origin) && !row.equals(active)) text.append("Also in CSV: ").append(row).append('\n');
                if (weapons.inactive(id) != null) {
                    text.append("Inactive: ").append(weapons.inactive(id)).append("\nSaved fields: ").append(saved.get(id)).append('\n');
                } else {
                    text.append(diff(e.original(), weapons.values(e), e.beam(), e.missile() != null));
                }
            }
            int sequence = 1;
            String name;
            do name = "SharedWeaponLab-edits-" + sequence++ + ".txt";
            while (api.fileExistsInCommon(name));
            api.writeTextFileToCommon(name, text.toString());
            String message = "Exported " + saved.size() + " IDs to saves/common/" + name + ".data";
            CampaignWeapons.LOG.info("[SWL-CAM] " + message);
            return message;
        } catch (IOException | RuntimeException error) {
            CampaignWeapons.LOG.warn("[SWL-CAM] Export failed", error);
            throw new IllegalArgumentException("Export failed. Check starsector.log for details.");
        }
    }

    private static String clean(String s) { return s.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').strip(); }

    static String source(ModSpecAPI mod) {
        return mod == null ? "Vanilla (Starsector)" : clean(mod.getName()) + " [" + clean(mod.getId()) + "]"
                + "  mods/" + clean(mod.getDirName()) + "/";
    }

    private static Map<String, Set<String>> csvSources(SettingsAPI api, Set<String> ids) {
        Map<String, Set<String>> result = new HashMap<>();
        if (ids.isEmpty()) return result;
        // RC9's false overload excludes mod search paths, even when a mod replaces a vanilla row.
        try {
            index(result, ids, api.loadCSV(CSV, false), source(null));
        } catch (IOException | org.json.JSONException | RuntimeException error) {
            CampaignWeapons.LOG.warn("[SWL-CAM] Could not inspect base weapon CSV", error);
        }
        for (ModSpecAPI mod : api.getModManager().getEnabledModsCopy()) {
            try {
                index(result, ids, api.loadCSV(CSV, mod.getId()), source(mod));
            } catch (IOException absent) {
                // Most enabled mods have no weapon spreadsheet.
            } catch (org.json.JSONException | RuntimeException ex) {
                if (!String.valueOf(ex.getMessage()).contains("resource, not found"))
                    CampaignWeapons.LOG.warn("[SWL-CAM] Could not inspect weapon CSV for " + mod.getId(), ex);
            }
        }
        return result;
    }

    private static void index(Map<String, Set<String>> result, Set<String> ids, org.json.JSONArray rows,
                              String source) throws org.json.JSONException {
        for (int i = 0; i < rows.length(); i++) {
            String id = rows.getJSONObject(i).optString("id").strip();
            if (ids.contains(id)) result.computeIfAbsent(id, k -> new LinkedHashSet<>()).add(source);
        }
    }

    private static String csv(String header) { return "CSV \"" + header + "\""; }

    static String location(Field f, boolean beam) {
        return switch (f) {
            case DAMAGE -> csv(beam ? "damage/second" : "damage/shot");
            case RANGE -> csv("range");
            case FLUX -> csv(beam ? "energy/second" : "energy/shot");
            case CHARGE_FLUX -> csv("energy/second");
            case UP -> csv("chargeup");
            case REFIRE, DOWN -> csv("chargedown");
            case SHOTS, DURATION -> csv("burst size");
            case SPACING, COOLDOWN -> csv("burst delay");
            case CAPACITY -> csv("ammo");
            case RATE -> csv("ammo/sec");
            case BATCH -> csv("reload size");
            case TIME -> "Derived reload time";
            case MIN -> csv("min spread");
            case MAX -> csv("max spread");
            case BUILD -> csv("spread/shot");
            case DECAY -> csv("spread decay/sec");
            case TURN -> csv("turn rate");
            case ACCURACY -> csv("autofireAccBonus");
            case ARC -> csv("extraArcForAI");
            case EMP -> csv("emp");
            case IMPACT -> csv("impact");
            case SPEED, TOP_SPEED -> csv("proj speed");
            case BEAM_SPEED -> csv("beam speed");
            case HEALTH, MISSILE_HP -> csv("proj hitpoints");
            case OP -> csv("OPs");
            case LAUNCH -> csv("launch speed");
            case FLIGHT -> csv("flight time");
            case ARM -> ".proj armingTime";
            case FLAMEOUT -> ".proj flameoutTime";
            case FADE -> ".proj fadeTime";
            case ACCEL -> ".proj engineSpec.acc";
            case BRAKE -> ".proj engineSpec.dec";
            case STEER -> ".proj engineSpec.turnRate";
            case TURN_ACCEL -> ".proj engineSpec.turnAcc";
            case RADIUS -> ".proj explosionSpec.radius";
            case CORE -> ".proj explosionSpec.coreRadius";
            case EDGE -> ".proj explosionSpec (check damage falloff)";
            case BLAST_TIME -> ".proj explosionSpec.duration";
        };
    }

    private static void line(StringBuilder out, String key, Object old, Object value, String label) {
        if (Objects.equals(old, value)) return;
        out.append("  ").append(key).append("  ").append(old).append(" -> ").append(value)
                .append("   (").append(label).append(")\n");
    }

    private static String number(Field f, float value) {
        if (Float.isFinite(value)) return WeaponDraft.format(value);
        return f == Field.CAPACITY ? "Unlimited" : "Off";
    }

    static String diff(Settings before, Settings after, boolean beam, boolean missile) {
        StringBuilder out = new StringBuilder();
        for (Field f : Field.values()) {
            if ((f == Field.RATE || f == Field.BATCH) && !after.ammo().limited()) continue;
            float a = WeaponDraft.get(before, f), b = WeaponDraft.get(after, f);
            if (Float.compare(a, b) == 0) continue;
            String label = missile && f == Field.DAMAGE ? "Damage / missile"
                    : missile && f == Field.EMP ? "EMP / missile" : f.label(beam);
            line(out, location(f, beam), number(f, a), number(f, b), label);
        }
        if (before.cycle() instanceof FiringCycle.Gun a && after.cycle() instanceof FiringCycle.Gun b) {
            line(out, ".wpn barrelMode", before.handling().barrelMode(), after.handling().barrelMode(), "Barrel mode");
            line(out, ".wpn autocharge", a.autoCharge(), b.autoCharge(), "Auto-charge");
            line(out, ".wpn interruptibleBurst", a.interruptible(), b.interruptible(), "Interruptible burst");
        } else if (before.cycle() instanceof FiringCycle.Beam a && after.cycle() instanceof FiringCycle.Beam b) {
            line(out, "Beam mode", a.burst() ? "Burst" : "Continuous", b.burst() ? "Burst" : "Continuous",
                    "check burst size and burst delay together");
            line(out, ".wpn beamFireOnlyOnFullCharge", a.fullPower(), b.fullPower(), "Full power only");
        }
        line(out, csv("type"), before.handling().type(), after.handling().type(), "Damage type");
        if (before.handling().pointDefense() != after.handling().pointDefense()) {
            line(out, csv("hints"), before.handling().pointDefense().forReport(),
                    after.handling().pointDefense().forReport(),
                    "Point defense. Replace only PD, PD_ALSO and PD_ONLY. Preserve all other hints.");
        }
        for (Handling.Flag flag : Handling.Flag.values()) {
            String where = switch (flag) {
                case FIZZLE -> ".proj fizzleOnReachingWeaponRange";
                case BONUS -> ".wpn speed bonuses (inverse of unaffectedByProjectileSpeedBonuses)";
                case PASS_MISSILES -> ".proj passThroughMissiles";
                case PASS_FIGHTERS -> ".proj passThroughFighters";
                case KILLS_ONLY -> ".proj passThroughFightersOnlyWhenDestroyed";
                case HIT_EFFECT -> ".proj applyOnHitEffectWhenPassThrough";
                default -> ".wpn pierceSet " + new TreeSet<>(flag.classes);
            };
            line(out, where, before.handling().flags().get(flag), after.handling().flags().get(flag), flag.label);
        }
        return out.length() == 0 ? "  No effective difference from the current baseline.\n" : out.toString();
    }
}
