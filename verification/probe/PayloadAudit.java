package weaponlab;

import com.fs.starfarer.api.BaseModPlugin;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.listeners.CampaignInputListener;
import com.fs.starfarer.api.combat.DamageType;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.loading.MissileSpecAPI;
import com.fs.starfarer.api.loading.ProjectileWeaponSpecAPI;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.apache.log4j.Logger;
import org.lwjgl.input.Keyboard;
import weaponlab.CampaignWeapons.Entry;
import static weaponlab.WeaponDraft.Field.*;

/** Test-copy only. Log actual object ownership, stock loadouts and the field mask for every ID. */
public final class PayloadAudit extends BaseModPlugin {
    private static final Logger LOG = Global.getLogger(PayloadAudit.class);
    private final Map<Object, Integer> identities = new IdentityHashMap<>();
    private int ref(Object value) {
        return value == null ? 0 : identities.computeIfAbsent(value, ignored -> identities.size() + 1);
    }

    static void fleet() {
        var fleet = Global.getSector().getPlayerFleet();
        var stats = fleet.getCommanderStats();
        for (var member : fleet.getFleetData().getMembersListCopy()) {
            if (member.isFighterWing()) continue;
            var v = member.getVariant();
            var slots = new TreeSet<>(v.getFittedWeaponSlots());
            LOG.info("[SWL-OP] ship=" + v.getHullSpec().getHullId() + " free=" + v.getUnusedOP(stats) + " used="
                    + v.computeOPCost(stats) + " fitted=" + slots.stream().map(s -> s.replace(" ", "") + ":" + v.getWeaponId(s)).toList());
        }
    }

    @Override public void onGameLoad(boolean fresh) {
        new RateAudit().onGameLoad(fresh);
        var sector = Global.getSector();
        var weapons = CampaignWeapons.forSector(sector);
        sector.getListenerManager().removeListenerOfClass(Preset.class);
        sector.getListenerManager().addListener(new Preset(), true);
        fleet();
        inventory(weapons);
    }

    void inventory(CampaignWeapons weapons) {
        identities.clear();
        int direct = 0, launchers = 0, engine = 0, hp = 0, blasts = 0, fitting = 0;
        for (var e : weapons.catalog) {
            var w = e.spec();
            var m = w.getProjectileSpec() instanceof MissileSpecAPI shot ? shot : null;
            var h = e.originalHandling();
            String family = !e.editable() ? "decorative" : e.beam() ? "beam" : m == null ? "projectile" : m.getTypeString();
            String barrel = w instanceof ProjectileWeaponSpecAPI gun ? gun.getBarrelModeString() : "-";
            String fields = h == null ? "-" : new TreeSet<>(h.stats().keySet()) + " " + new TreeSet<>(h.flags().keySet());
            String access = e.direct() ? "direct" : e.reason();
            LOG.info("[SWL-FIELDS] " + e.id() + "|" + family + "|" + barrel + "|" + access + "|" + fields
                    + "|" + w.getAIHints() + "|" + w.isRestrictToSpecifiedMountType()
                    + "|" + (e.baseline() != null) + "|" + e.ammoEditable()
                    + "|" + (e.originalCycle() instanceof FiringCycle.Beam b ? b.burst() ? "burst" : "continuous"
                            : e.originalCycle() != null ? "projectile" : "-"));
            if (h != null && h.stats().containsKey(Handling.Stat.OP)) fitting++;
            if (m == null) continue;
            launchers++;
            if (e.direct()) direct++;
            if (e.missile().engine()) engine++;
            if (e.missile().armor()) hp++;
            if (h.stats().containsKey(Handling.Stat.RADIUS)) blasts++;
            var hull = m.getHullSpec();
            LOG.info("[SWL-INVENTORY] id=" + e.id() + " type=" + m.getTypeString() + " missile=" + ref(m)
                    + " damage=" + ref(m.getDamage()) + " blast=" + ref(m.getExplosionSpec()) + " hull=" + ref(hull)
                    + " engine=" + ref(hull.getEngineSpec()) + " script=" + m.getOnHitClassName() + "/" + m.getOnFireClassName()
                    + "/" + w.getEveryFrameClassName() + " base=" + m.getDamage().getBaseDamage()
                    + " speed=" + hull.getEngineSpec().getMaxSpeed() + " hp=" + hull.getHitpoints()
                    + " op=" + w.getOrdnancePointCost(null) + " range=" + w.getMaxRange()
                    + " launch=" + m.getLaunchSpeed() + " flight=" + m.getMaxFlightTime()
                    + " fizzle=" + m.isFizzleOnReachingWeaponRange());
        }
        LOG.info("[SWL-PAYLOAD] CATALOG total=" + weapons.catalog.size() + " launchers=" + launchers + " direct=" + direct
                + " engines=" + engine + " hp=" + hp + " blasts=" + blasts + " fitting=" + fitting);
    }

    /** Exercise the production draft, validation and Apply path from a disposable, unmodified campaign. */
    public static final class Preset implements CampaignInputListener {
        @Override public int getListenerInputPriority() { return 101; }
        @Override public void processCampaignInputPreCore(List<InputEventAPI> events) {
            for (var event : events) {
                if (event.isConsumed() || !event.isKeyDownEvent() || !event.isCtrlDown() || !event.isShiftDown()
                        || event.getEventValue() != Keyboard.KEY_P) continue;
                var sector = Global.getSector();
                if (sector.getCampaignUI().getCurrentCoreTab() != null || sector.getCampaignUI().isShowingDialog()) return;
                event.consume();
                var lab = CampaignWeapons.forSector(sector);
                if (lab.count() != 0) {
                    sector.getCampaignUI().addMessage("Payload test needs an unmodified campaign.");
                    return;
                }
                Entry r = lab.entry("reaper"), a = lab.entry("amsrm"), b = lab.entry("breach"), h = lab.entry("harpoon");
                var reaper = draft(r, DAMAGE, 1300, RANGE, 1000, FLUX, 85, EMP, 50, IMPACT, 90, LAUNCH, 200,
                        FLIGHT, 2.5, ARM, .2, FLAMEOUT, 1, FADE, .25, RADIUS, 350, CORE, 130, EDGE, 150, BLAST_TIME, .3);
                reaper.damageType = DamageType.KINETIC;
                var am = draft(a, DAMAGE, 700, RANGE, 900, FLUX, 560, LAUNCH, 300, FLIGHT, 2, ARM, .1,
                        TOP_SPEED, 800, ACCEL, 1500, BRAKE, 1400, STEER, 350, TURN_ACCEL, 1100, MISSILE_HP, 375);
                am.flags.put(Handling.Flag.FIZZLE, false);
                lab.apply(r, reaper.settings());
                lab.apply(a, am.settings());
                lab.apply(b, draft(b, DAMAGE, 240, FLUX, 45).settings());
                lab.apply(h, draft(h, OP, 2).settings());
                fleet();
                sector.getCampaignUI().addMessage("Payload test applied to four weapon IDs.");
            }
        }

        private static WeaponDraft draft(Entry e, Object... fields) {
            WeaponDraft d = new WeaponDraft(e.original(), e.original());
            for (int i = 0; i < fields.length; i += 2)
                d.edit((WeaponDraft.Field) fields[i], fields[i + 1].toString());
            return d;
        }

        @Override public void processCampaignInputPreFleetControl(List<InputEventAPI> events) {}
        @Override public void processCampaignInputPostCore(List<InputEventAPI> events) {}
    }
}
