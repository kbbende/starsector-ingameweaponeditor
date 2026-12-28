package weaponlab;

import com.fs.starfarer.api.ModSpecAPI;
import java.util.Locale;
import weaponlab.CampaignWeapons.Entry;

/** Index the source of the loaded spec. CSV contributors are listed separately in the export. */
record WeaponSearch(String source, String keywords) {
    static WeaponSearch index(Entry entry) {
        if (entry.spec() == null) return of(entry.name(), entry.id(), "", "");
        ModSpecAPI mod;
        try {
            mod = entry.spec().getSourceMod();
        } catch (RuntimeException unsupported) {
            return of(entry.name(), entry.id(), "", "");
        }
        if (mod == null) return of(entry.name(), entry.id(), "Vanilla", "starsector");
        String name = mod.getName();
        return of(entry.name(), entry.id(), name == null || name.isBlank() ? mod.getId() : name.strip(), mod.getId());
    }

    static WeaponSearch of(String name, String id, String source, String modId) {
        StringBuilder initials = new StringBuilder();
        for (String part : source.split("[^\\p{L}\\p{N}]+")) {
            if (!part.isEmpty()) initials.appendCodePoint(part.codePointAt(0));
        }
        String text = name + " " + id + " " + source + " " + modId;
        if (initials.length() >= 2) text += " " + initials;
        return new WeaponSearch(source, text.toLowerCase(Locale.ROOT));
    }

    boolean matches(String[] terms) {
        for (String term : terms) if (!keywords.contains(term)) return false;
        return true;
    }
}
