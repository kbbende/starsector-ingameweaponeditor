package weaponlab;

import com.fs.starfarer.api.impl.campaign.abilities.BaseDurationAbility;
import com.fs.starfarer.api.ui.TooltipMakerAPI;

public final class EditorAbility extends BaseDurationAbility {
    static final String ID = "swl_weapon_editor";

    @Override protected void activateImpl() {
        if (entity.isPlayerFleet()) EditorDialog.open();
    }

    @Override public void createTooltip(TooltipMakerAPI tip, boolean expanded) {
        tip.addTitle("Weapon Editor");
        tip.addPara("Change shared weapon stats for this campaign. You can also press Ctrl+Shift+E on the campaign map.", 8f);
    }

    @Override protected void applyEffect(float amount, float level) {}
    @Override protected void deactivateImpl() {}
    @Override protected void cleanupImpl() {}
}
