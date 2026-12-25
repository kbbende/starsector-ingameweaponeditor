package weaponlab;

import com.fs.starfarer.api.BaseModPlugin;
import com.fs.starfarer.api.GameState;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.listeners.CampaignInputListener;
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.input.InputEventAPI;
import java.util.List;
import org.lwjgl.input.Keyboard;

public final class LabLifecycle extends BaseModPlugin {
    @Override public void onCodexDataGenerated() { WeaponCodex.linkEntries(); }

    @Override public void onGameLoad(boolean newGame) {
        WeaponEdit.resetOtherCombat(null);
        SectorAPI sector = Global.getSector();
        CampaignWeapons.forSector(sector);
        if (!sector.getCharacterData().getAbilities().contains(EditorAbility.ID)) {
            sector.getCharacterData().addAbility(EditorAbility.ID);
        }
        if (!sector.getPlayerFleet().hasAbility(EditorAbility.ID)) sector.getPlayerFleet().addAbility(EditorAbility.ID);
        if (!sector.hasTransientScript(CampaignFrame.class)) sector.addTransientScript(new CampaignFrame());
        sector.getListenerManager().removeListenerOfClass(Shortcut.class);
        sector.getListenerManager().addListener(new Shortcut(), true);
    }

    @Override public void onNewGame() {
        WeaponEdit.resetOtherCombat(null);
        CampaignWeapons.leave();
    }

    @Override public void onDevModeF8Reload() {
        onNewGame();
        if (Global.getCurrentState() == GameState.CAMPAIGN) onGameLoad(false);
    }

    public static final class Shortcut implements CampaignInputListener {
        @Override public int getListenerInputPriority() { return 100; }
        @Override public void processCampaignInputPreCore(List<InputEventAPI> events) {
            for (InputEventAPI event : events) {
                if (!event.isConsumed() && event.isKeyDownEvent() && event.getEventValue() == Keyboard.KEY_E
                        && event.isCtrlDown() && event.isShiftDown() && !event.isAltDown() && EditorDialog.open()) {
                    event.consume();
                }
            }
        }
        @Override public void processCampaignInputPreFleetControl(List<InputEventAPI> events) {}
        @Override public void processCampaignInputPostCore(List<InputEventAPI> events) {}
    }

    public static final class CampaignFrame implements com.fs.starfarer.api.EveryFrameScript {
        @Override public boolean isDone() { return false; }
        @Override public boolean runWhilePaused() { return true; }
        @Override public void advance(float amount) {
            if (Global.getCurrentState() == GameState.CAMPAIGN) {
                WeaponEdit.resetOtherCombat(null);
                CampaignWeapons.forSector(Global.getSector());
            }
        }
    }

    public static final class CombatGuard extends BaseEveryFrameCombatPlugin {
        @Override public void advance(float amount, List<InputEventAPI> events) {
            if (Global.getCurrentState() == GameState.TITLE) CampaignWeapons.leave();
            else LiveMounts.advance(Global.getCombatEngine());
        }

        @Override public void init(CombatEngineAPI engine) {
            WeaponEdit.resetOtherCombat(engine);
            if (Global.getCurrentState() == GameState.TITLE ||
                    (engine.isMission() && !engine.isInCampaign() && !engine.isInCampaignSim())) {
                CampaignWeapons.leave();
            }
        }
    }
}
