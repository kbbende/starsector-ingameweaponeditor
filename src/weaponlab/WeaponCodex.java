package weaponlab;

import com.fs.starfarer.api.GameState;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.impl.codex.CodexDataV2;
import com.fs.starfarer.api.impl.codex.CodexDialogAPI;
import com.fs.starfarer.api.impl.codex.CodexEntryPlugin;
import com.fs.starfarer.api.impl.codex.CodexEntryV2;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.TagDisplayAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.ui.UIPanelAPI;
import com.fs.starfarer.api.util.Misc;
import java.util.Set;

final class WeaponCodex extends CodexEntryV2 {
    private static final String CATEGORY = "shared_weapon_lab_editor";
    private static final String ICON = "data/missions/swl_firing_range/icon.png";
    private final String weaponId;
    private final CodexEntryPlugin weaponPage;

    private WeaponCodex(WeaponSpecAPI spec, CodexEntryPlugin weaponPage) {
        super(CATEGORY + "_" + spec.getWeaponId(), weaponPage.getTitle(), null, spec);
        this.weaponId = spec.getWeaponId();
        this.weaponPage = weaponPage;
    }

    private static boolean inCampaign() {
        return Global.getCurrentState() == GameState.CAMPAIGN && Global.getSector() != null;
    }

    static void linkEntries() {
        if (CodexDataV2.getEntry(CATEGORY) != null) return;
        CodexEntryPlugin stock = CodexDataV2.getEntry(CodexDataV2.CAT_WEAPONS);
        CodexEntryV2 category = new CodexEntryV2(CATEGORY, "Weapon Editor", ICON) {
            @Override public boolean isVisible() { return inCampaign(); }
            @Override public boolean hasTagDisplay() { return stock != null && stock.hasTagDisplay(); }
            @Override public void configureTagDisplay(TagDisplayAPI tags) {
                if (stock != null) stock.configureTagDisplay(tags);
            }
        };
        category.setCategorySortTierForRelatedEntries(-20);
        for (WeaponSpecAPI spec : Global.getSettings().getActuallyAllWeaponSpecs()) {
            CodexEntryPlugin weapon = CodexDataV2.getEntry(CodexDataV2.getWeaponEntryId(spec.getWeaponId()));
            if (weapon == null) continue;
            WeaponCodex editor = new WeaponCodex(spec, weapon);
            category.addChild(editor);
            weapon.addRelatedEntry(editor);
        }
        CodexDataV2.ROOT.addChild(category);
        CodexDataV2.rebuildIdToEntryMap();
    }

    @Override public boolean isVisible() { return inCampaign() && weaponPage.isVisible(); }
    @Override public boolean isLocked() { return !inCampaign() || weaponPage.isLocked(); }
    @Override public boolean matchesTags(Set<String> tags) { return weaponPage.matchesTags(tags); }
    @Override public boolean skipForTags() { return weaponPage.skipForTags(); }
    @Override public boolean hasCustomDetailPanel() { return true; }

    @Override public void createTitleForList(TooltipMakerAPI info, float width, ListMode mode) {
        if (mode == ListMode.RELATED_ENTRIES) info.addPara("Edit weapon stats", Misc.getBasePlayerColor(), 0f);
        else super.createTitleForList(info, width, mode);
    }

    @Override public void createCustomDetail(CustomPanelAPI panel, UIPanelAPI relatedEntries, CodexDialogAPI codex) {
        float width = panel.getPosition().getWidth();
        if (!isVisible() || isLocked()) {
            EditorWidgets.label(panel, 8, 8, width - 16, "Open an unlocked weapon in a campaign to edit it.", false);
            panel.getPosition().setSize(width, 54);
            return;
        }
        CampaignWeapons weapons = CampaignWeapons.forSector(Global.getSector());
        CampaignWeapons.Entry entry = weapons.entry(weaponId);
        if (entry == null) return;
        float height = EditorLayout.codexHeight(Global.getSettings().getScreenHeight());
        panel.getPosition().setSize(width, height - 4);
        WeaponForm form = new WeaponForm(weapons, () -> {}, false);
        form.attach(panel, 6, 2, width - 12, height - 6);
        form.select(entry);
    }
}
