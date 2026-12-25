package weaponlab;

import com.fs.starfarer.api.GameState;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.UIPanelAPI;
import com.fs.starfarer.api.campaign.BaseCustomUIPanelPlugin;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.combat.CombatState;
import java.util.List;
import org.lwjgl.input.Keyboard;
import static org.lwjgl.opengl.GL11.*;

/** Detached native UI. All input goes through the panel before the combat controls. */
public final class CombatEditor extends BaseEveryFrameCombatPlugin {
    private CombatEngineAPI engine;
    private CustomPanelAPI panel, overlay;
    private UIPanelAPI screen;
    private EditorDialog editor;
    private String selected;
    private boolean closing;
    private float openedAt;

    @Override public void init(CombatEngineAPI engine) {
        this.engine = engine;
        engine.addLayeredRenderingPlugin(new BaseCombatLayeredRenderingPlugin() {
            @Override public void cleanup() {
                if (panel != null) dismiss();
                WeaponEdit.close(engine);
            }
        });
    }

    private boolean available() {
        var ui = engine.getCombatUI();
        return Global.getCurrentState() == GameState.COMBAT && ui != null
                && !engine.isCombatOver() && !engine.isUIShowingDialog()
                && !ui.isShowingCommandUI() && !ui.isShowingDeploymentDialog() && !Global.getSettings().isShowingCodex();
    }

    private static boolean shortcut(InputEventAPI event) {
        return !event.isConsumed() && event.isKeyDownEvent() && !event.isRepeat()
                && event.getEventValue() == Keyboard.KEY_E && event.isCtrlDown()
                && event.isShiftDown() && !event.isAltDown();
    }

    @Override public void processInputPreCoreControls(float amount, List<InputEventAPI> events) {
        if (engine == null) return;
        boolean opening = panel == null;
        if (opening && (!engine.isPaused() || events.stream().noneMatch(CombatEditor::shortcut) || !available())) return;
        try {
            engine.setPaused(true);
            engine.getCombatUI().setDisablePlayerShipControlOneFrame(true);
            if (opening) open();
            else {
                for (InputEventAPI event : events) {
                    if (event.isConsumed()) continue;
                    if (shortcut(event) || event.isKeyDownEvent() && event.getEventValue() == Keyboard.KEY_ESCAPE)
                        closing = true;
                }
                if (!closing) panel.processInput(events.stream().filter(e -> !e.isConsumed()).toList());
            }
        } finally {
            for (InputEventAPI event : events) if (!event.isConsumed()) event.consume();
        }
    }

    @Override public void advance(float amount, List<InputEventAPI> events) {
        if (panel == null) return;
        engine.setPaused(true);
        engine.getCombatUI().setDisablePlayerShipControlOneFrame(true);
        if (closing) dismiss();
        else panel.advance(amount > 0 ? amount : 1f / 60f);
    }

    private void open() {
        boolean campaign = engine.isInCampaign() && !engine.isInCampaignSim() && !engine.isSimulation();
        CampaignWeapons weapons = campaign ? CampaignWeapons.forSector(Global.getSector()) : WeaponEdit.session(engine);
        var settings = Global.getSettings();
        float sw = settings.getScreenWidth(), sh = settings.getScreenHeight();
        var layout = EditorLayout.campaign(sw, sh);
        float w = layout.width(), h = layout.height();
        if (selected == null && engine.getPlayerShip() != null) {
            for (WeaponAPI gun : engine.getPlayerShip().getAllWeapons()) {
                if (!gun.isDecorative() && weapons.entry(gun.getId()) != null) {
                    selected = gun.getId();
                    break;
                }
            }
        }
        editor = EditorDialog.combat(weapons, layout, selected, () -> {
            log("EDIT campaign=" + campaign + " id=" + editor.selection() + " modified=" + weapons.count());
            if ("swl_firing_range".equals(engine.getMissionId())) RangeTrial.edited(engine);
        });
        CustomPanelAPI host = settings.createCustom(w, h + 40, editor.getCustomPanelPlugin());
        host.getPosition().setLocation(Math.round((sw - w) / 2), Math.round((sh - h - 40) / 2));
        editor.createCustomDialog(host, null);
        EditorWidgets.label(host, 8, h + 12, 86, "PAUSED", false).setColor(Misc.getHighlightColor());
        String scope = campaign ? "Campaign edits   /   Save your game to keep changes."
                : "Temporary edits   /   Restored when combat ends.";
        EditorWidgets.label(host, 96, h + 12, w - 260, scope, false).setColor(Misc.getBasePlayerColor());
        EditorWidgets.button(host, w - 155, h + 7, 150, "Done [Esc]", () -> closing = true);
        // Draw on the screen panel above the HUD. Only pre-core input drives the editor.
        screen = settings.getScreenPanel();
        overlay = settings.createCustom(sw, sh, new BaseCustomUIPanelPlugin() {
            @Override public void render(float alphaMult) { draw(); }
        });
        screen.addComponent(overlay).inMid();
        screen.bringComponentToTop(overlay);
        panel = host;
        // RC9 draws targeting readouts even above getScreenPanel(). Its modal flag
        // suppresses those, mouse panning and raw ship controls until dismissal.
        if (engine.getCombatUI() instanceof CombatState state) state.setShowingCodex(true);
        openedAt = engine.getTotalElapsedTime(false);
        log("OPEN campaign=" + campaign + " time=" + openedAt + " id=" + editor.selection());
    }

    private void dismiss() {
        if (engine.getCombatUI() instanceof CombatState state) state.setShowingCodex(false);
        selected = editor.selection();
        screen.removeComponent(overlay);
        overlay = null;
        screen = null;
        panel.focusLost();
        panel = null;
        editor = null;
        closing = false;
        log("CLOSE paused=" + engine.isPaused() + " elapsed=" + (engine.getTotalElapsedTime(false) - openedAt));
    }

    private static void log(String message) {
        Global.getLogger(CombatEditor.class).info("[SWL-UI] " + message);
    }

    private void draw() {
        if (panel == null) return;
        var pos = panel.getPosition();
        float x = pos.getX(), y = pos.getY(), w = pos.getWidth(), h = pos.getHeight();
        glPushAttrib(GL_ENABLE_BIT | GL_COLOR_BUFFER_BIT | GL_CURRENT_BIT);
        try {
            glDisable(GL_TEXTURE_2D);
            glEnable(GL_BLEND);
            glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
            glColor4f(0, 0, 0, .65f);
            glRectf(0, 0, Global.getSettings().getScreenWidth(), Global.getSettings().getScreenHeight());
            glColor4f(.25f, .52f, .6f, 1);
            glRectf(x - 9, y - 9, x + w + 9, y + h + 9);
            glColor4f(.007f, .024f, .034f, 1);
            glRectf(x - 8, y - 8, x + w + 8, y + h + 8);
            glColor4f(.08f, .24f, .29f, 1);
            glRectf(x + 8, y + 39, x + w - 8, y + 40);
        } finally { glPopAttrib(); }
        panel.render(1f);
    }
}
