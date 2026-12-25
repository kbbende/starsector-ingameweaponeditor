package weaponlab;

import com.fs.starfarer.api.GameState;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.ui.*;
import static weaponlab.EditorWidgets.field;
import static weaponlab.EditorWidgets.label;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import weaponlab.CampaignWeapons.Entry;

/** One instance per open dialog. Draft text and selection never enter a save. */
final class EditorDialog extends BaseCustomDialogDelegate implements InteractionDialogPlugin {
    private final CampaignWeapons weapons;
    private InteractionDialogAPI interaction;
    private CustomPanelAPI root, list;
    private WeaponForm form;
    private TextFieldAPI search;
    private ButtonAPI filter, showFilters;
    private CustomPanelAPI filterBar;
    private final CampaignFilters filters = new CampaignFilters();
    private boolean expanded = true;
    private String query = "";
    private Entry selected;
    private int page, pageSize;
    private boolean modifiedOnly, close;
    private EditorLayout layout;
    private List<Entry> catalog;
    private final List<Entry> matches = new ArrayList<>();
    private Runnable pending;
    private Runnable onEdit;

    static boolean open() {
        if (Global.getCurrentState() != GameState.CAMPAIGN) return false;
        SectorAPI sector = Global.getSector();
        CampaignUIAPI ui = sector.getCampaignUI();
        if (ui.isShowingDialog() || ui.isShowingMenu() || ui.getCurrentCoreTab() != null) return false;
        return ui.showInteractionDialog(new EditorDialog(CampaignWeapons.forSector(sector)), sector.getPlayerFleet());
    }

    private EditorDialog(CampaignWeapons weapons) { this.weapons = weapons; }

    static EditorDialog combat(CampaignWeapons weapons, EditorLayout layout, String id, Runnable onEdit) {
        EditorDialog editor = new EditorDialog(weapons);
        editor.layout = layout;
        editor.selected = weapons.entry(id);
        editor.onEdit = onEdit;
        return editor;
    }

    String selection() { return selected == null ? null : selected.id(); }

    @Override public void init(InteractionDialogAPI interaction) {
        this.interaction = interaction;
        interaction.hideTextPanel();
        interaction.hideVisualPanel();
        interaction.setPromptText("");
        layout = EditorLayout.campaign(Global.getSettings().getScreenWidth(), Global.getSettings().getScreenHeight());
        interaction.showCustomDialog(layout.width(), layout.height(), this);
    }

    @Override public String getConfirmText() { return "Done"; }
    @Override public void customDialogConfirm() { close = true; }
    @Override public void customDialogCancel() { close = true; }
    @Override public void advance(float amount) { if (close) interaction.dismiss(); }
    @Override public void optionSelected(String label, Object id) {}
    @Override public void optionMousedOver(String label, Object id) {}
    @Override public void backFromEngagement(EngagementResultAPI result) {}
    @Override public Object getContext() { return null; }
    @Override public Map<String, MemoryAPI> getMemoryMap() { return null; }

    @Override public CustomUIPanelPlugin getCustomPanelPlugin() {
        return new BaseCustomUIPanelPlugin() {
            @Override public void advance(float amount) {
                if (search == null) return;
                if (pending != null) {
                    Runnable work = pending;
                    pending = null;
                    work.run();
                }
                String text = search.getText().strip().toLowerCase(Locale.ROOT);
                if (!text.equals(query)) {
                    query = text;
                    page = 0;
                    refresh();
                }
            }
        };
    }

    @Override public void createCustomDialog(CustomPanelAPI panel, CustomDialogCallback callback) {
        root = panel;
        float left = layout.sidebar(), height = layout.height();
        pageSize = layout.pageSize();
        label(root, 8, 2, left, "Weapon Editor", true);
        label(root, 8, 31, left, "Search by name or weapon ID", false);
        search = field(root, 8, 51, left, "", 100);
        filter = button(root, 8, 81, left * .56f, "", () -> {
            modifiedOnly = !modifiedOnly;
            page = 0;
            refresh();
        });
        showFilters = button(root, 8 + left * .56f, 81, left * .44f, "", () -> {
            expanded = !expanded;
            form.resize(left + 22, expanded ? CampaignFilters.HEIGHT + 2 : 2,
                    height - 4 - (expanded ? CampaignFilters.HEIGHT : 0));
            refresh();
        });
        catalog = weapons.manageable();
        if (selected != null) page = Math.max(0, catalog.indexOf(selected)) / pageSize;
        filters.index(catalog);
        filterBar = root.createCustomPanel(layout.formWidth(), CampaignFilters.HEIGHT, null);
        root.addComponent(filterBar).inTL(left + 22, 2);
        list = root.createCustomPanel(left, height - 110, null);
        form = new WeaponForm(weapons, () -> {
            if (onEdit != null) onEdit.run();
            catalog = weapons.manageable();
            filters.index(catalog);
            refresh();
        }, true);
        root.addComponent(list).inTL(8, 112);
        form.attach(root, left + 22, CampaignFilters.HEIGHT + 2, layout.formWidth(), height - 4 - CampaignFilters.HEIGHT);
        Entry initial = selected;
        refresh();
        if (initial != null && initial == selected) form.select(initial);
    }

    private void refresh() {
        float left = layout.sidebar();
        filterBar.clearChildren();
        showFilters.setText((expanded ? "Filters -" : "Filters +") + (filters.count() == 0 ? "" : " (" + filters.count() + ")"));
        if (expanded) filters.draw(filterBar, layout.formWidth(), action -> pending = () -> {
            action.run();
            page = 0;
            refresh();
        });
        matches.clear();
        for (Entry e : catalog) {
            if (!filters.matches(e) || modifiedOnly && !weapons.modified(e.id())) continue;
            if (e.name().toLowerCase(Locale.ROOT).contains(query) || e.id().toLowerCase(Locale.ROOT).contains(query)) matches.add(e);
        }
        page = Math.min(page, Math.max(0, matches.size() - 1) / pageSize);
        int start = page * pageSize, end = Math.min(start + pageSize, matches.size());
        Entry old = selected;
        if (!matches.subList(start, end).contains(selected)) selected = start < end ? matches.get(start) : null;
        list.clearChildren();
        filter.setText((modifiedOnly ? "[x] " : "[ ] ") + "Modified (" + weapons.count() + ")");
        for (int i = start; i < end; i++) {
            Entry e = matches.get(i);
            WeaponListRow.add(list, (i - start) * 35, left, e, WeaponListRow.art(weapons, e),
                    e == selected, weapons.modified(e.id()),
                    () -> pending = () -> {
                        if (selected == e) return;
                        selected = e;
                        refresh();
                        form.select(selected);
                    });
        }
        if (start == end) label(list, 0, 0, left - 8, "No matching weapons", false);
        float y = pageSize * 35 + 1;
        button(list, 0, y, 36, "<", () -> { page--; refresh(); }).setEnabled(page > 0);
        String position = end == 0 ? "0 weapons" : (start + 1) + " - " + end + " of " + matches.size();
        if (matches.size() >= 1000)
            position = "Page " + (page + 1) + "/" + ((matches.size() + pageSize - 1) / pageSize);
        label(list, 39, y + 5, left - 147, position, false);
        button(list, left - 112, y, 36, ">", () -> { page++; refresh(); }).setEnabled(end < matches.size());
        button(list, left - 76, y, 76, "Clear", () -> {
            filters.clear();
            modifiedOnly = false;
            query = "";
            search.setText("");
            page = 0;
            refresh();
        }).setEnabled(modifiedOnly || filters.count() > 0 || !query.isEmpty());
        if (old != selected) form.select(selected);
    }

    private ButtonAPI button(CustomPanelAPI parent, float x, float y, float w, String caption, Runnable action) {
        return EditorWidgets.button(parent, x, y, w, caption, () -> pending = action);
    }
}
