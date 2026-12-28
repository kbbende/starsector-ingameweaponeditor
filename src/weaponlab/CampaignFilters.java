package weaponlab;

import com.fs.starfarer.api.combat.WeaponAPI.AIHints;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.api.ui.*;
import com.fs.starfarer.api.util.Misc;
import java.util.*;
import java.util.function.Consumer;
import weaponlab.CampaignWeapons.Entry;

/** Match the Codex categories across the full campaign catalog, including hidden weapon IDs. */
final class CampaignFilters {
    static final int HEIGHT = 120;
    enum Group {
        DESIGN("All designs"), SIZE("All sizes"), TYPE("All types"), DAMAGE("All damage");
        final String caption;
        Group(String caption) { this.caption = caption; }
    }

    private final Map<Group, Set<String>> selected = new EnumMap<>(Group.class);
    private final Map<Group, Integer> pages = new EnumMap<>(Group.class);
    private final Map<Group, Map<String, Integer>> counts = new EnumMap<>(Group.class);
    private final Map<String, WeaponSearch> searches = new HashMap<>();
    private final Map<String, Map<Group, Set<String>>> tags = new HashMap<>();

    CampaignFilters() {
        for (Group group : Group.values()) {
            selected.put(group, new LinkedHashSet<>());
            counts.put(group, new TreeMap<>());
        }
    }

    static String title(String value) {
        if (value == null || value.isBlank()) return "Other";
        return value.charAt(0) + value.substring(1).toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    void index(List<Entry> catalog) {
        counts.values().forEach(Map::clear);
        tags.clear();
        searches.clear();
        for (Entry entry : catalog) {
            searches.put(entry.id(), WeaponSearch.index(entry));
            WeaponSpecAPI spec = entry.spec();
            Map<Group, Set<String>> row = new EnumMap<>(Group.class);
            if (spec == null) {
                for (Group group : Group.values()) row.put(group, Set.of("Missing"));
            } else {
                String design = spec.getManufacturer();
                row.put(Group.DESIGN, Set.of(design == null || design.isBlank() ? "Common" : design));
                boolean fighter = spec.getAIHints() != null && spec.getAIHints().contains(AIHints.SYSTEM) && spec.getPrimaryRoleStr() != null
                        && spec.getPrimaryRoleStr().endsWith("(Fighter)");
                row.put(Group.SIZE, Set.of(fighter ? "Fighter" : title(String.valueOf(spec.getSize()))));
                Set<String> types = new LinkedHashSet<>();
                types.add(title(String.valueOf(spec.getType())));
                if (spec.getMountType() != null) types.add(title(spec.getMountType().name()));
                if (entry.beam()) types.add("Beam");
                row.put(Group.TYPE, types);
                row.put(Group.DAMAGE, Set.of(spec.getDamageType() == null ? "Other" : title(spec.getDamageType().name())));
            }
            row.forEach((g, names) -> names.forEach(name -> counts.get(g).merge(name, 1, Integer::sum)));
            tags.put(entry.id(), row);
        }
        selected.forEach((g, names) -> names.retainAll(counts.get(g).keySet()));
    }

    void toggle(Group group, String name) {
        Set<String> choices = selected.get(group);
        if (name == null) choices.clear();
        else if (!choices.add(name)) choices.remove(name);
    }

    int count() { return selected.values().stream().mapToInt(Set::size).sum(); }
    void clear() { selected.values().forEach(Set::clear); pages.clear(); }
    boolean matches(Entry entry) { return matches(tags.get(entry.id())); }
    boolean matches(Entry entry, String[] terms) { return matches(entry) && searches.get(entry.id()).matches(terms); }
    boolean matches(Map<Group, Set<String>> row) {
        for (var group : selected.entrySet())
            if (!group.getValue().isEmpty() && Collections.disjoint(group.getValue(), row.get(group.getKey()))) return false;
        return true;
    }

    void draw(CustomPanelAPI panel, float width, Consumer<Runnable> queue) {

        for (Group group : Group.values()) {
            float y = group.ordinal() * 29;
            var options = new ArrayList<>(counts.get(group).entrySet());
            List<String> order = switch (group) {
                case SIZE -> List.of("Small", "Medium", "Large", "Fighter");
                case TYPE -> List.of("Ballistic", "Missile", "Energy", "Hybrid", "Beam");
                case DAMAGE -> List.of("High explosive", "Kinetic", "Fragmentation", "Energy");
                case DESIGN -> List.of("Common");
            };
            options.sort(Comparator.comparingInt(option -> {
                int i = order.indexOf(option.getKey());
                return i < 0 ? order.size() : i;
            }));
            Set<String> chosen = selected.get(group);
            float first = 138;
            chip(panel, 0, y, first, group.caption + " (" + tags.size() + ")", chosen.isEmpty(),
                    () -> queue.accept(() -> toggle(group, null)));
            int minWidth = group == Group.DESIGN ? 172 : group == Group.DAMAGE ? 147 : 122;
            int size = Math.max(1, (int) ((width - first) / minWidth));
            boolean more = options.size() > size;
            if (more) size = Math.max(1, (int) ((width - first - 74) / minWidth));
            int last = Math.max(0, (options.size() - 1) / size);
            int page = Math.min(last, pages.getOrDefault(group, 0));
            float step = Math.min(group == Group.DESIGN ? 210 : 156,
                    (width - first - (more ? 74 : 0)) / Math.max(1, Math.min(options.size(), size)));
            for (int i = 0; i < size && i + page * size < options.size(); i++) {
                var item = options.get(i + page * size);
                String name = item.getKey();
                String caption = name + " (" + item.getValue() + ")";
                chip(panel, first + i * step, y, step, caption, chosen.contains(name),
                        () -> queue.accept(() -> toggle(group, name)));
            }
            if (more) {
                EditorWidgets.button(panel, width - 74, y, 37, "<",
                        () -> queue.accept(() -> pages.put(group, page - 1))).setEnabled(page > 0);
                EditorWidgets.button(panel, width - 37, y, 37, ">",
                        () -> queue.accept(() -> pages.put(group, page + 1))).setEnabled(page < last);
            }
        }
    }

    private static void chip(CustomPanelAPI parent, float x, float y, float w, String caption,
                             boolean active, Runnable action) {
        TooltipMakerAPI t = parent.createUIElement(w, 27, false);
        parent.addUIElement(t).inTL(x, y);
        t.setActionListenerDelegate((data, source) -> action.run());
        t.setButtonFontDefault();
        String text = EditorWidgets.fit(caption, w - 18, t::computeStringWidth);
        t.addButton(text, caption, active ? java.awt.Color.WHITE : Misc.getBasePlayerColor(),
                active ? Misc.getDarkPlayerColor() : new java.awt.Color(9, 25, 32),
                Alignment.MID, CutStyle.NONE, w - 4, 25, 0);
    }
}
