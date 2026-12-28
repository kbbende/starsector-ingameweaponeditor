package weaponlab;

import com.fs.starfarer.api.campaign.BaseCustomUIPanelPlugin;
import com.fs.starfarer.api.ui.*;
import com.fs.starfarer.api.loading.MissileSpecAPI;
import com.fs.starfarer.api.combat.DamageType;
import weaponlab.Handling.Flag;
import com.fs.starfarer.api.util.Misc;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import weaponlab.CampaignWeapons.Entry;
import weaponlab.CampaignWeapons.Settings;
import weaponlab.WeaponDraft.Field;
import static weaponlab.WeaponDraft.Field.*;
import static weaponlab.EditorWidgets.*;

/** Shared campaign and Codex editor. Only the stat groups scroll. */
final class WeaponForm extends BaseCustomUIPanelPlugin {
    private final CampaignWeapons weapons;
    private final Runnable changed;
    private final boolean allowBulkReset;
    private final EnumMap<Field, StatRow> rows = new EnumMap<>(Field.class);
    private final Map<String, Float> sections = new LinkedHashMap<>();
    private Entry selected;
    private WeaponDraft draft;
    private CustomPanelAPI panel, actions, body;
    private ScrollPanelAPI scroll;
    private LabelAPI status, fitting, summary;
    private float lastCost;
    private RateRow cycleTime, frequency, burstDamage, burstFlux, empRate, travel, recovery;
    private RateRow damageRate, fluxRate, efficiency, sustained, sustainedFlux;
    private float width, height, originalX, editedX, changeX, resetX, y;
    private float column, resetWidth;
    private boolean split, confirming;
    private Runnable pending;

    WeaponForm(CampaignWeapons weapons, Runnable changed, boolean allowBulkReset) {
        this.weapons = weapons;
        this.changed = changed;
        this.allowBulkReset = allowBulkReset;
    }

    void attach(CustomPanelAPI parent, float x, float y, float width, float height) {
        this.width = width;
        this.height = height;
        split = EditorLayout.columns(width) == 2;
        column = EditorLayout.columnWidth(width);
        originalX = Math.max(142, Math.round(column * .315f));
        editedX = originalX + Math.max(80, Math.round(column * .15f));
        changeX = editedX + Math.max(91, Math.round(column * .208f));
        resetWidth = column < 520 ? 52 : 68;
        resetX = column - resetWidth;
        panel = parent.createCustomPanel(width, height, this);
        parent.addComponent(panel).inTL(x, y);
    }

    void resize(float x, float y, float height) {
        this.height = height;
        panel.getPosition().setSize(width, height).inTL(x, y);
        draw(offset());
    }

    private float maxOffset;

    @Override public void processInput(java.util.List<com.fs.starfarer.api.input.InputEventAPI> events) {
        if (allowBulkReset || scroll == null || maxOffset <= 0) return;
        for (var event : events) {
            if (!event.isMouseScrollEvent() || !scroll.getPosition().containsEvent(event)) continue;
            // Codex may have consumed the wheel in the enclosing detail scroller.
            float delta = Math.signum(event.getEventValue()) * 81f;
            scroll.setYOffset(Math.max(0, Math.min(maxOffset, offset() - delta)));
            event.consume();
        }
    }

    void select(Entry e) {
        pending = null;
        selected = e;
        reload();
        draw(0);
    }

    private void reload() {
        draft = selected != null && selected.editable() && weapons.inactive(selected.id()) == null
                ? new WeaponDraft(selected.original(), weapons.values(selected))
                : null;
    }

    @Override public void advance(float amount) {
        boolean dirty = false;
        for (StatRow row : rows.values()) {
            String input = row.input.getText();
            if (input.equals(row.lastText)) continue;
            draft.edit(row.key, input);
            dirty = true;
        }
        if (dirty) {
            if (!confirming) status.setText("");
            refresh();
        }
        if (pending != null) {
            Runnable action = pending;
            pending = null;
            action.run();
        }
    }

    private float offset() { return scroll == null ? 0f : scroll.getYOffset(); }

    private void draw(float offset) {
        panel.clearChildren();
        scroll = null;
        rows.clear();
        sections.clear();
        fitting = null;
        lastCost = Float.NEGATIVE_INFINITY;
        cycleTime = frequency = burstDamage = burstFlux = empRate = travel = recovery = null;
        damageRate = fluxRate = efficiency = sustained = sustainedFlux = null;
        if (selected != null) {
            float titleWidth = split ? column : width;
            singleLine(label(panel, 0, 0, titleWidth, " ", true), selected.name(), titleWidth - 10);
            LabelAPI identifier = label(panel, 0, 22, titleWidth, "", false);
            String source = WeaponSearch.index(selected).source();
            singleLine(identifier, source.isBlank() ? selected.id() : selected.id() + "   /   " + source, titleWidth - 10);
            identifier.setColor(Misc.getGrayColor());
            summary = split ? label(panel, column + 16, 8, column, "", false) : null;
            if (summary != null) {
                summary.setAlignment(Alignment.RMID);
                summary.setColor(Misc.getBasePlayerColor());
            }
            if (weapons.inactive(selected.id()) != null) {
                TooltipMakerAPI info = panel.createUIElement(width - 12, height - 122, true);
                panel.addUIElement(info).inTL(0, 55);
                info.addSectionHeading("Inactive campaign edit", Alignment.MID, 0);
                info.addPara(weapons.inactive(selected.id()), Misc.getHighlightColor(), 12);
                info.addPara("Saved ID: " + selected.id(), 12);
                info.addPara("Stored fields: " + weapons.savedFields(selected.id()), 8);
                info.addPara("No stats were changed. Restore the original mod and reload this save to retry, or remove just this edit.", 12);
            } else if (draft != null) drawStats(offset);
            else label(panel, 0, 75, width - 8, selected.reason(), false);
        }
        actions = panel.createCustomPanel(width, 56, null);
        panel.addComponent(actions).inTL(0, height - 56);
        drawActions(false);
    }

    private void headings(float x, float top) {
        label(panel, x, top, originalX, "Base stat", false);
        label(panel, x + originalX, top, editedX - originalX, "Original", false);
        label(panel, x + editedX, top, changeX - editedX, "Edited", false);
        label(panel, x + changeX, top, column - changeX, "Change", false);
    }

    private void drawStats(float offset) {
        // Both columns belong to the same scroll surface so the headings and actions stay put.
        CustomPanelAPI sheet = panel.createCustomPanel(width - 18, 1, null);
        body = sheet.createCustomPanel(column, 1, null);
        y = 0;
        if (selected.baseline() != null) {
            section("Base", "Performance");
            if (selected.direct()) row(DAMAGE);
            else note(selected.reason());
            row(RANGE);
            row(FLUX);
            if (selected.missile() != null) {
                note("Flight time, speed and guidance determine actual reach.");
                if (selected.direct() && ((MissileSpecAPI) selected.spec().getProjectileSpec()).getOnHitClassName() != null)
                    note("Breach armor damage is scripted separately.");
            }
        } else {
            label(body, 0, y + 3, column - 6, selected.reason(), false);
            y += 38;
        }
        drawCycle();
        if (draft.ammoVisible()) drawAmmo();
        float leftHeight = 0;
        if (split) {
            drawFitting();
            if (selected.direct()) drawRates();
            leftHeight = y;
            body.getPosition().setSize(column, y);
            sheet.addComponent(body).inTL(0, 0);
            body = sheet.createCustomPanel(column, 1, null);
            y = 0;
        }
        drawHandling();
        if (!split) drawFitting();
        if (!split || !selected.direct()) drawRates();
        body.getPosition().setSize(column, y);
        sheet.addComponent(body).inTL(split ? column + 16 : 0, 0);
        float content = Math.max(y, leftHeight) + 2;
        sheet.getPosition().setHeight(content);
        float top = 43;
        boolean jumps = content > height - 126;
        float visible = height - (jumps ? 156 : 126);
        maxOffset = Math.max(0, content - visible);
        if (jumps) {
            float step = (width - 13) / sections.size();
            int i = 0;
            for (var entry : sections.entrySet()) {
                float target = Math.min(maxOffset, entry.getValue());
                button(panel, i++ * step, top, step, entry.getKey(), () -> pending = () -> {
                    if (scroll != null) {
                        scroll.setYOffset(target);
                        scroll.clampOffset();
                    }
                });
            }
            top += 30;
        }
        headings(0, top);
        if (split) headings(column + 16, top);
        top += 21;
        TooltipMakerAPI viewport = panel.createUIElement(width, visible, true);
        viewport.addCustom(sheet, 0);
        panel.addUIElement(viewport).inTL(0, top);
        scroll = viewport.getExternalScroller();
        if (scroll != null) {
            scroll.setMaxShadowHeight(5);
            if (!allowBulkReset) scroll.setUseMWheel(false);
            scroll.setYOffset(Math.min(offset, maxOffset));
            scroll.clampOffset();
        }
        refresh();
    }

    private void section(String key, String text) {
        sections.put(key, y);
        TooltipMakerAPI title = body.createUIElement(column - 4, 22, false);
        title.addSectionHeading(text, Alignment.MID, 0);
        body.addUIElement(title).inTL(0, y);
        y += 23;
    }

    private void toggle(String name, boolean original, boolean value, String on, String off, Consumer<Boolean> change) {
        choice(name, original ? on : off, value ? on : off, () -> change.accept(!value), () -> change.accept(original));
    }

    private void choice(String name, String original, String value, Runnable next, Runnable reset) {
        label(body, 0, y + 4, originalX, name, false);
        label(body, originalX, y + 4, editedX - originalX, original, false);
        button(body, editedX, y, changeX - editedX - 6, value, () -> pending = () -> {
            next.run();
            draw(offset());
        });
        boolean same = original.equals(value);
        if (!same) {
            float space = resetX - changeX;
            label(body, changeX, y + 4, space, space < 78 ? "Set" : "Changed", false)
                    .setColor(Misc.getHighlightColor());
            button(body, resetX, y, resetWidth, "Reset", () -> pending = () -> {
                reset.run();
                draw(offset());
            });
        }
        y += 27;
    }

    private void drawCycle() {
        section("Cycle", "Firing cycle");
        if (selected.originalCycle() instanceof FiringCycle.Gun gun) {
            if (draft.barrelMode != null) {
                BarrelMode original = selected.originalHandling().barrelMode();
                choice("Barrel mode", original.label, draft.barrelMode.label,
                        () -> draft.barrelMode = draft.barrelMode.next(), () -> draft.barrelMode = original);
                int barrels = selected.spec().getTurretFireOffsets().size();
                note(switch (draft.barrelMode) {
                    case ALTERNATING -> "Switch barrels after each shot.";
                    case ALTERNATING_BURST -> "Switch barrels after each burst.";
                    case DUAL -> "Fire two barrels per shot. Flux is per round.";
                    case LINKED -> "Fire all " + barrels + " barrels per shot. Flux is per round.";
                });
            }
            row(UP);
            row(REFIRE);
            row(SHOTS);
            row(SPACING);
            row(CHARGE_FLUX);
            toggle("Auto-charge", gun.autoCharge(), draft.autoCharge, "On", "Off", v -> draft.autoCharge = v);
            toggle("Interruptible burst", gun.interruptible(), draft.interruptible,
                    "On", "Off", v -> draft.interruptible = v);
            if (gun.shots() == 0)
                note("The mod defines zero shots. Leave 0 to preserve its firing pattern.");
            else note("Auto-charge completes a tapped shot.");
        } else if (selected.originalCycle() instanceof FiringCycle.Beam beam) {
            toggle("Beam mode", beam.burst(), draft.burstBeam, "Burst", column < 600 ? "Steady" : "Continuous", v -> draft.burstBeam = v);
            row(UP);
            row(DOWN);
            toggle("Full power only", beam.fullPower(), draft.fullPower, "On", "Off", v -> draft.fullPower = v);
            if (draft.burstBeam) {
                row(DURATION);
                row(COOLDOWN);
                note("Cooldown starts after charge-down.");
            } else if (beam.burst() && selected.originalAmmo().limited()) {
                note("Continuous mode uses unlimited ammo. Reset Weapon restores the original supply.");
            }
        }
    }

    private void drawAmmo() {
        section("Ammo", "Ammunition");
        toggle("Ammo supply", selected.originalAmmo().limited(), draft.limited,
                "Limited", "Unlimited", v -> draft.limited = v);
        if (draft.limited) {
            row(CAPACITY);
            row(BATCH);
            row(RATE);
            row(TIME);
            note("Rate and time are linked. Zero rate disables reloading.");
        } else {
            note("Select Limited to set capacity and reload rate.");
        }
    }

    private static String damageName(DamageType type) {
        return switch (type) {
            case KINETIC -> "Kinetic";
            case HIGH_EXPLOSIVE -> "HE";
            case FRAGMENTATION -> "Frag";
            case ENERGY -> "Energy";
            case OTHER -> "Other";
        };
    }

    private void drawHandling() {
        Handling original = selected.originalHandling();
        section("Aiming", selected.beam() ? "Aiming" : "Spread and aiming");
        if (!selected.beam()) {
            row(MIN);
            row(MAX);
            row(BUILD);
            row(DECAY);
        }
        row(TURN);
        row(ACCURACY);
        row(ARC);
        note("Idle turn rate can be higher. Extra arc affects AI only.");
        if (draft.pointDefense != null) {
            choice("Point defense", original.pointDefense().label, draft.pointDefense.label,
                    () -> draft.pointDefense = draft.pointDefense.next(),
                    () -> draft.pointDefense = original.pointDefense());
            note("Dual combines ship and PD roles. PD only skips ships.");
        } else {
            note("Shared or custom targeting hints. Point defense locked.");
        }
        if (!selected.direct()) return;
        section("Payload", selected.missile() == null ? "Damage and travel" : "Missile damage and impact");
        if (original.type() != null) {
            choice("Damage type", damageName(original.type()), damageName(draft.damageType),
                    draft::cycleDamageType, () -> draft.damageType = original.type());
        }
        row(EMP);
        row(IMPACT);
        if (selected.missile() != null) {
            drawMissile();
            return;
        }
        row(selected.beam() ? BEAM_SPEED : SPEED);
        if (!selected.beam()) {
            if (original.stats().containsKey(Handling.Stat.HEALTH)) row(HEALTH);
            row(FADE);
        }
        for (Flag flag : Flag.values()) {
            if (!draft.flags.containsKey(flag)) continue;
            if (flag == Flag.KILLS_ONLY && !draft.flags.get(Flag.PASS_FIGHTERS)) continue;
            toggle(flag.label, original.flags().get(flag), draft.flags.get(flag), "On", "Off", v -> draft.flags.put(flag, v));
        }
        note("Click damage type to cycle through the four types.");
    }

    private void drawMissile() {
        Handling original = selected.originalHandling();
        if (original.stats().containsKey(Handling.Stat.RADIUS)) {
            note("Base damage sets peak damage inside the core.");
            row(RADIUS);
            row(CORE);
            row(EDGE);
            row(BLAST_TIME);
        }
        section("Flight", "Launch and powered flight");
        row(LAUNCH);
        row(FLIGHT);
        row(ARM);
        row(FLAMEOUT);
        row(FADE);
        toggle(Flag.FIZZLE.label, original.flags().get(Flag.FIZZLE), draft.flags.get(Flag.FIZZLE),
                "On", "Off", v -> draft.flags.put(Flag.FIZZLE, v));
        var hull = ((MissileSpecAPI) selected.spec().getProjectileSpec()).getHullSpec();
        if (selected.missile().engine()) {
            row(TOP_SPEED);
            row(ACCEL);
            row(BRAKE);
            row(STEER);
            row(TURN_ACCEL);
        } else {
            if (hull != null && hull.getEngineSpec() != null)
                note("Shared engine locked. Top speed " + rounded(hull.getEngineSpec().getMaxSpeed()) + " su/s.");
        }
        if (selected.missile().armor()) row(MISSILE_HP);
        else {
            if (hull != null) note("Shared hull locked. Missile HP " + rounded(hull.getHitpoints()) + ".");
        }
    }

    private void drawFitting() {
        if (!selected.originalHandling().stats().containsKey(Handling.Stat.OP)) return;
        section("Fitting", "Ordnance points (fitting only)");
        if (weapons.inRefit() || weapons.inCombat()) {
            note("Original " + rounded(draft.baseline(OP)) + " OP. Current " + draft.text(OP)
                    + " OP. Edit cost on the map.");
            return;
        }
        row(OP);
        fitting = label(body, 0, y, column - 8, "", false);
        y += column < 580 ? 36 : 22;
        note("Checks the active fleet only.");
    }

    private void refreshFitting() {
        if (fitting == null || Float.compare(lastCost, draft.value(OP)) == 0) return;
        lastCost = draft.value(OP);
        if (!draft.valid(OP, lastCost)) {
            fitting.setText("Enter a whole OP cost from 0 to 9999.");
            fitting.setColor(Misc.getNegativeHighlightColor());
            return;
        }
        try {
            Fitting.Impact impact = weapons.previewCost(selected, lastCost);
            fitting.setText(impact.description());
            fitting.setColor(impact.blocked() == 0 ? Misc.getBasePlayerColor() : Misc.getNegativeHighlightColor());
        } catch (IllegalArgumentException error) {
            fitting.setText(error.getMessage());
            fitting.setColor(Misc.getNegativeHighlightColor());
        }
    }

    private void note(String text) {
        LabelAPI note = label(body, 0, y, column - 8, text, false);
        note.setColor(Misc.getBasePlayerColor());
        y += Math.max(21, note.getPosition().getHeight() + 6);
    }

    private void drawRates() {
        WeaponRates original = selected.preview(selected.original());
        if (original == null) return;
        section("Preview", "Base performance preview");
        if (!selected.beam() || draft.burstBeam || ((FiringCycle.Beam) selected.originalCycle()).burst()) {
            cycleTime = rateRow("Cycle time (s)", selected.originalCycle().seconds(), true);
            frequency = rateRow(selected.beam() ? "Bursts / second" : "Shots / second",
                    original.rof() > 0f ? original.rof() : Float.NaN, false);
            burstDamage = rateRow("Damage / cycle", damagePerCycle(original, selected.originalCycle()), false);
            if (draft.barrelMode != null)
                burstFlux = rateRow("Flux / cycle", original.fluxPerSecond() * selected.originalCycle().seconds(), true);
            damageRate = rateRow("Average DPS", original.dps(), false);
            fluxRate = rateRow("Average flux / s", original.fluxPerSecond(), true);
        }
        if (selected.baseline() != null || original.empPerSecond() > 0) empRate = rateRow("Average EMP / s", original.empPerSecond(), false);
        efficiency = rateRow("Flux / damage", original.efficiency(), true);
        if (selected.baseline() != null && selected.missile() == null)
            travel = rateRow("Time to range (s)", selected.originalHandling().travelSeconds(selected.baseline().projectileRange()), true);
        if (!selected.beam())
            recovery = rateRow("Spread recovery (s)", selected.originalHandling().recoverySeconds(), true);
        if (draft.limited || selected.originalAmmo().limited()) {
            sustained = rateRow("Sustained DPS", sustained(original, selected.originalAmmo(), false), false);
            sustainedFlux = rateRow("Sustained flux / s", sustained(original, selected.originalAmmo(), true), true);
        }
    }

    private static float damagePerCycle(WeaponRates rates, FiringCycle cycle) {
        if (cycle instanceof FiringCycle.Gun gun) return rates.damagePerShot() * gun.shots();
        return rates.burstDamage() >= 0 ? rates.burstDamage() : Float.NaN;
    }

    private static float sustained(WeaponRates rates, Ammo ammo, boolean flux) {
        if (rates == null) return Float.NaN;
        if (ammo.limited() && !ammo.regenerates()) return 0f;
        return flux ? Math.min(rates.fluxPerSecond(), rates.sustainedFluxPerSecond())
                    : Math.min(rates.dps(), rates.sustainedDps());
    }

    private void row(Field key) {
        String caption = key.label(selected.beam());
        if (draft.barrelMode != null && key == FLUX) caption = "Flux / round";
        if (selected.missile() != null && key == RANGE) caption = "Target range (su)";
        if (selected.missile() != null && key == EMP) caption = "EMP / missile";
        if (selected.missile() != null && key == DAMAGE) caption = "Damage / missile";
        label(body, 0, y + 4, originalX, caption, false);
        float baseline = draft.baseline(key);
        String original = !Float.isFinite(baseline) ? "-" : WeaponDraft.format(baseline);
        if (original.length() > 8) original = rounded(baseline);
        label(body, originalX, y + 4, editedX - originalX, original, false);
        TextFieldAPI input = field(body, editedX, y, changeX - editedX - 6, draft.text(key), 24);
        LabelAPI change = label(body, changeX, y + 4, resetX - changeX, "", false);
        ButtonAPI reset = button(body, resetX, y, resetWidth, "Reset", () -> pending = () -> {
            boolean limited = draft.limited;
            draft.reset(key);
            if (limited != draft.limited) draw(offset());
            else refresh();
            status.setText("Draft updated. Apply to save changes.");
            status.setColor(Misc.getHighlightColor());
        });
        rows.put(key, new StatRow(key, input, change, reset));
        y += 27;
    }

    private RateRow rateRow(String name, float original, boolean lowerIsBetter) {
        label(body, 0, y, originalX, name, false);
        label(body, originalX, y, editedX - originalX, rounded(original), false);
        RateRow row = new RateRow(original, lowerIsBetter,
                label(body, editedX + 5, y, changeX - editedX - 5, "", false),
                label(body, changeX, y, column - changeX - 4, "", false));
        y += 20;
        return row;
    }

    private void refresh() {
        for (StatRow row : rows.values()) row.update(draft);
        refreshFitting();
        if (efficiency == null && summary == null) return;
        Ammo ammo = null;
        WeaponRates rates = null;
        FiringCycle timing = null;
        Settings settings = null;
        try {
            settings = draft.settings();
            ammo = settings.ammo();
            timing = settings.cycle();
            rates = selected.preview(settings);
        } catch (IllegalArgumentException incomplete) {
            // Keep the draft editable and suppress invalid projections.
        }
        if (summary != null) {
            boolean zero = timing instanceof FiringCycle.Gun gun && gun.shots() == 0;
            summary.setText(zero ? "Mod-defined burst" : rates == null ? "Check draft values" : "DPS  " + rounded(rates.dps())
                    + "      Flux / s  " + rounded(rates.fluxPerSecond())
                    + "      Flux / damage  " + rounded(rates.efficiency()));
        }
        if (efficiency == null) return;
        if (damageRate != null) {
            cycleTime.update(timing == null ? Float.NaN : timing.seconds());
            frequency.update(rates == null || rates.rof() <= 0 ? Float.NaN : rates.rof());
            burstDamage.update(rates == null ? Float.NaN : damagePerCycle(rates, timing));
            if (burstFlux != null) burstFlux.update(rates == null ? Float.NaN : rates.fluxPerSecond() * timing.seconds());
            damageRate.update(rates == null ? Float.NaN : rates.dps());
            fluxRate.update(rates == null ? Float.NaN : rates.fluxPerSecond());
        }
        if (empRate != null) empRate.update(rates == null ? Float.NaN : rates.empPerSecond());
        efficiency.update(rates == null ? Float.NaN : rates.efficiency());
        if (travel != null) travel.update(settings == null ? Float.NaN
                : settings.handling().travelSeconds(settings.base().projectileRange()));
        if (recovery != null) recovery.update(settings == null ? Float.NaN : settings.handling().recoverySeconds());
        if (sustained != null) {
            sustained.update(sustained(rates, ammo, false));
            sustainedFlux.update(sustained(rates, ammo, true));
        }
    }

    private void drawActions(boolean confirm) {
        confirming = confirm;
        actions.clearChildren();
        float w = Math.min(215, (width - 24) / (allowBulkReset ? 4 : 3));
        status = label(actions, 0, 30, width - 8, "", false);
        if (weapons.inRefit()) {
            status.setText("Reselect the ship in refit after flux changes to update its total.");
            status.setColor(Misc.getBasePlayerColor());
        }
        if (confirm) {
            status.setText("Restore all " + weapons.count() + " modified weapon IDs in this " + (weapons.temporary() ? "fight?" : "campaign?"));
            status.setColor(Misc.getHighlightColor());
            action(0, w, "Restore all", () -> {
                weapons.resetAll();
                afterEdit(weapons.temporary() ? "Restored all starting values." : "Restored all campaign defaults.");
            });
            action(w + 6, w, "Cancel", () -> drawActions(false));
            return;
        }
        if (selected != null && weapons.inactive(selected.id()) != null) {
            action(0, w, "Remove edit", () -> {
                weapons.reset(selected);
                afterEdit("Removed the inactive campaign edit.");
            });
        }
        if (draft != null) {
            action(0, w, "Apply", this::apply);
            action(w + 6, w, "Reset Weapon", () -> {
                weapons.reset(selected);
                afterEdit(weapons.inRefit() ? "Restored. Reselect the ship to refresh its flux total." : "Restored this weapon to its original stats.");
            }).setEnabled(weapons.modified(selected.id()));
        }
        action(2 * (w + 6), w, "Export edits", () -> {
            status.setText(weapons.exportEdits());
            status.setColor(Misc.getHighlightColor());
        });
        if (allowBulkReset) {
            action(width - w - 4, w, "Reset All", () -> drawActions(true)).setEnabled(weapons.count() > 0);
        }
    }

    private ButtonAPI action(float x, float w, String caption, Runnable work) {
        return button(actions, x, 0, w, caption, () -> pending = () -> {
            try {
                work.run();
            } catch (IllegalArgumentException ex) {
                if (confirming) drawActions(false);
                status.setText(ex.getMessage());
                status.setColor(Misc.getNegativeHighlightColor());
            }
        });
    }

    private static String rounded(float value) {
        if (!Float.isFinite(value)) return "-";
        BigDecimal decimal = new BigDecimal(Float.toString(value)).setScale(2, RoundingMode.HALF_UP);
        String text = decimal.stripTrailingZeros().toPlainString();
        if (text.length() > 8 || value != 0 && decimal.signum() == 0) return String.format(Locale.ROOT, "%.3g", value);
        return text;
    }

    private static void compare(LabelAPI label, float original, float value, boolean lowerIsBetter, boolean neutral) {
        if (!Float.isFinite(original) || !Float.isFinite(value)) {
            label.setText(Float.isFinite(value) ? "Set" : "-");
            label.setColor(Misc.getGrayColor());
        } else if (value == original) {
            label.setText("");
            label.setColor(Misc.getGrayColor());
        } else {
            boolean buff = lowerIsBetter ? value < original : value > original;
            BigDecimal diff = new BigDecimal(Float.toString(value)).subtract(new BigDecimal(Float.toString(original)));
            String signed = (diff.signum() > 0 ? "+" : "") + diff.stripTrailingZeros().toPlainString();
            if (signed.length() > 9) signed = String.format(Locale.ROOT, "%+.3g", diff);
            String change = (neutral ? "" : buff ? "Buff " : "Nerf ") + signed;
            float space = label.getPosition().getWidth() - 10;
            if (label.computeTextWidth(change) > space) change = signed;
            if (label.computeTextWidth(change) > space) change = String.format(Locale.ROOT, "%+.2g", diff);
            label.setText(change);
            label.setColor(neutral ? Misc.getHighlightColor() :
                    buff ? Misc.getPositiveHighlightColor() : Misc.getNegativeHighlightColor());
        }
    }

    private record RateRow(float original, boolean lowerIsBetter, LabelAPI edited, LabelAPI change) {
        void update(float value) {
            edited.setText(rounded(value));
            compare(change, displayed(original), displayed(value), lowerIsBetter, false);
        }

        private static float displayed(float n) {
            return Float.isFinite(n) ? Float.parseFloat(rounded(n)) : Float.NaN;
        }
    }

    private static final class StatRow {
        final Field key;
        final TextFieldAPI input;
        final LabelAPI change;
        final ButtonAPI reset;
        String lastText;

        StatRow(Field key, TextFieldAPI input, LabelAPI change, ButtonAPI reset) {
            this.key = key;
            this.input = input;
            this.change = change;
            this.reset = reset;
        }

        void update(WeaponDraft draft) {
            lastText = draft.text(key);
            if (!input.getText().equals(lastText)) input.setText(lastText);
            float value = draft.value(key), baseline = draft.baseline(key);
            boolean off = key == TIME && draft.off();
            boolean changed = Float.compare(value, baseline) != 0 || !off && !draft.valid(key, value);
            reset.setEnabled(changed);
            reset.setOpacity(changed ? 1f : 0f);
            if (off) {
                change.setText("Off");
                change.setColor(Misc.getGrayColor());
            } else if (!draft.valid(key, value) || draft.invalidCombination(key)) {
                change.setText("Invalid");
                change.setColor(Misc.getNegativeHighlightColor());
            } else {
                boolean lower = switch (key) {
                    case FLUX, TIME, UP, REFIRE, SPACING, CHARGE_FLUX, COOLDOWN, OP, ARM -> true;
                    default -> false;
                };
                boolean neutral = switch (key) {
                    case BATCH, SHOTS, DOWN, DURATION, MIN, MAX, BUILD, DECAY, ARC, IMPACT, FADE,
                         FLAMEOUT, BLAST_TIME, BRAKE -> true;
                    default -> false;
                };
                compare(change, baseline, value, lower, neutral);
            }
        }
    }

    private void apply() {
        weapons.apply(selected, draft.settings());
        afterEdit(weapons.inRefit() ? "Applied. Reselect the ship to refresh its flux total." : "Applied to " + selected.name() + (weapons.temporary() ? " for this fight." : " in this campaign."));
    }

    private void afterEdit(String message) {
        Entry previous = selected;
        changed.run();
        if (selected == previous) {
            reload();
            draw(offset());
        }
        singleLine(status, message, width - 18);
        status.setColor(Misc.getHighlightColor());
    }
}
