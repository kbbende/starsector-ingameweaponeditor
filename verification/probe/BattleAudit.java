package weaponlab;

import com.fs.starfarer.api.*;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.listeners.CampaignInputListener;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.fleet.*;
import com.fs.starfarer.api.impl.campaign.ids.Skills;
import com.fs.starfarer.api.input.InputEventAPI;
import java.util.*;
import org.lwjgl.input.Keyboard;
import static weaponlab.WeaponDraft.Field.*;

/** Disposable campaign only. Neither this plugin nor its controls ship with the editor. */
public final class BattleAudit extends BaseModPlugin implements CampaignInputListener {
    static final String[] IDS = {"lightac", "lightdualac", "taclaser", "pdburst", "lightmortar"};
    static final int[][] VALUES = {{137,1150,93},{95,960,65},{180,1250,95},{500,800,250}};
    static CampaignWeapons lab;
    static CampaignFleetAPI ally;
    static FleetMemberAPI allyMember;
    static boolean armed, lateApply, manual;

    static void log(String message) { Global.getLogger(BattleAudit.class).info("[SWL-90] " + message); }

    @Override public void onGameLoad(boolean fresh) {
        manual = armed = false;
        lab = CampaignWeapons.forSector(Global.getSector());
        var listeners = Global.getSector().getListenerManager();
        listeners.removeListenerOfClass(BattleAudit.class);
        listeners.addListener(this, true);
        log("LOAD new=" + fresh + " modified=" + lab.count() + " manageable="
                + lab.manageable().stream().filter(e -> lab.modified(e.id())).count()
                + " lightac=" + CampaignWeapons.Entry.read(lab.entry("lightac").spec()));
    }

    @Override public int getListenerInputPriority() { return 102; }
    @Override public void processCampaignInputPreFleetControl(List<InputEventAPI> events) {}
    @Override public void processCampaignInputPostCore(List<InputEventAPI> events) {}
    @Override public void processCampaignInputPreCore(List<InputEventAPI> events) {
        for (var event : events) {
            if (event.isConsumed() || !event.isKeyDownEvent() || !event.isCtrlDown() || !event.isShiftDown()) continue;
            var sector = Global.getSector();
            var ui = sector.getCampaignUI();
            if (ui.getCurrentCoreTab() != null || ui.isShowingDialog() || armed) return;
            if (event.getEventValue() == Keyboard.KEY_J) {
                event.consume();
                var player = sector.getPlayerFleet();
                if (player.getBattle() != null) return;
                var enemy = Global.getFactory().createEmptyFleet("pirates", "Editor test", true);
                enemy.getFleetData().addFleetMember("swl_range_ship").getRepairTracker().setCR(.7f);
                enemy.getCargo().addCrew(300);
                enemy.forceSync();
                lab = CampaignWeapons.forSector(sector);
                var context = new BattleCreationContext(player, FleetGoal.ATTACK, enemy, FleetGoal.ATTACK);
                ui.showInteractionDialog(new ManualEncounter(context), player);
                return;
            }
            if (event.getEventValue() != Keyboard.KEY_B && event.getEventValue() != Keyboard.KEY_L) continue;
            lateApply = event.getEventValue() == Keyboard.KEY_L;
            event.consume();
            var player = sector.getPlayerFleet();
            if (player.getBattle() != null) return;
            // The title combat guard can release the initial session during the loading transition.
            lab = CampaignWeapons.forSector(sector);
            for (String id : IDS) if (lab.modified(id)) {
                log("ABORT reset " + id + " before testing");
                return;
            }
            if (!lateApply) configure(true);
            var enemy = fleet("pirates", "Range opponent");
            ally = fleet("player", "Range escorts");
            allyMember = member("lightac", 1);
            ally.getFleetData().addFleetMember(allyMember);
            ally.getCargo().addCrew(300);
            ally.forceSync();
            var battle = Global.getFactory().createBattle(player, enemy);
            battle.join(ally, battle.getSideOne().contains(player) ? BattleAPI.BattleSide.ONE : BattleAPI.BattleSide.TWO);
            battle.genCombined();
            battle.takeSnapshots();
            log("JOIN separate=" + (ally != player) + " sameSide=" + battle.onSameSide(player, ally)
                    + " source=" + (battle.getSourceFleet(allyMember) == ally));
            var context = new BattleCreationContext(battle.getPlayerCombined(), FleetGoal.ATTACK,
                    battle.getNonPlayerCombined(), FleetGoal.ATTACK);
            context.aiRetreatAllowed = false;
            context.objectivesAllowed = false;
            context.fightToTheLast = true;
            armed = true;
            ui.startBattle(context);
        }
    }

    // RC9 returns the result to the encounter dialog. A bare startBattle call from
    // the map leaves a pending result that breaks the next simulation in this session.
    private static final class ManualEncounter implements InteractionDialogPlugin {
        private final BattleCreationContext context;
        private InteractionDialogAPI dialog;
        private boolean started, finished;

        ManualEncounter(BattleCreationContext context) { this.context = context; }
        @Override public void init(InteractionDialogAPI dialog) { this.dialog = dialog; }
        @Override public void advance(float amount) {
            if (finished) dialog.dismiss();
            else if (!started) {
                started = manual = true;
                Global.getSector().getCampaignUI().startBattle(context);
            }
        }
        @Override public void backFromEngagement(EngagementResultAPI result) {
            manual = false;
            finished = true;
            log("RETURN modified=" + lab.count());
        }
        @Override public void optionSelected(String label, Object id) {}
        @Override public void optionMousedOver(String label, Object id) {}
        @Override public Object getContext() { return null; }
        @Override public Map<String, com.fs.starfarer.api.campaign.rules.MemoryAPI> getMemoryMap() { return null; }
    }

    private static CampaignFleetAPI fleet(String faction, String name) {
        var f = Global.getFactory().createEmptyFleet(faction, name, true);
        f.setAI(null);
        f.getFleetData().addFleetMember("swl_range_ship").getRepairTracker().setCR(.7f);
        f.getCargo().addCrew(300);
        f.forceSync();
        var player = Global.getSector().getPlayerFleet();
        player.getContainingLocation().addEntity(f);
        f.setLocation(player.getLocation().x + 20, player.getLocation().y);
        return f;
    }

    static void configure(boolean edit) {
        for (int i = 0; i < VALUES.length; i++) {
            var e = lab.entry(IDS[i]);
            if (edit) {
                var d = new WeaponDraft(e.original(), e.original());
                d.edit(DAMAGE, "" + VALUES[i][0]);
                d.edit(RANGE, "" + VALUES[i][1]);
                d.edit(FLUX, "" + VALUES[i][2]);
                lab.apply(e, d.settings());
            } else lab.reset(e);
        }
    }

    static FleetMemberAPI member(String id, int role) {
        boolean beam = Global.getSettings().getWeaponSpec(id).isBeam();
        var m = Global.getFactory().createFleetMember(FleetMemberType.SHIP, beam ? "wolf_CS" : "swl_range_ship");
        var v = m.getVariant().clone();
        v.clearWeapons();
        for (String mod : new ArrayList<>(v.getNonBuiltInHullmods())) v.removeMod(mod);
        v.addWeapon("WS 001", id);
        if (id.equals("lightac")) v.addWeapon("WS 002", id);
        v.autoGenerateWeaponGroups();
        if (role == 1 || role == 3) v.addMod("targetingunit");
        m.setVariant(v, false, false);
        if (role >= 2) {
            var officer = Global.getFactory().createPerson();
            officer.setFaction(role == 2 ? "pirates" : "player");
            officer.getStats().setSkillLevel(beam ? Skills.ENERGY_WEAPON_MASTERY : Skills.BALLISTIC_MASTERY, beam ? 2 : 1);
            m.setCaptain(officer);
        }
        m.setAlly(role == 1);
        m.setOwner(role == 2 ? 1 : 0);
        m.getRepairTracker().setCR(.7f);
        m.getCrewComposition().setCrew(m.getNeededCrew());
        m.updateStats();
        return m;
    }
}
