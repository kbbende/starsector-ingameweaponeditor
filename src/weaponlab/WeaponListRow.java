package weaponlab;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.loading.ProjectileWeaponSpecAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.api.ui.*;
import com.fs.starfarer.api.util.Misc;
import java.awt.Color;

/** Campaign picker. Draw the installed weapon art, including separate barrels, on the row. */
final class WeaponListRow {
    private WeaponListRow() {}

    static void add(CustomPanelAPI list, float y, float width, CampaignWeapons.Entry entry,
                    WeaponSpecAPI art, boolean selected, boolean modified, Runnable select) {
        TooltipMakerAPI row = list.createUIElement(width, 34, false);
        list.addUIElement(row).inTL(0, y);
        row.setActionListenerDelegate((data, source) -> select.run());
        Color text = selected ? Color.WHITE : Misc.getBasePlayerColor();
        Color fill = selected ? Misc.getDarkPlayerColor() : new Color(9, 25, 32);
        row.addButton("", entry.id(), text, fill, Alignment.LMID, CutStyle.NONE, width - 4, 33, 0);
        if (art != null) icon(list, 1, y, art);
        else EditorWidgets.label(list, 10, y + 8, 24, "?", false).setColor(Misc.getHighlightColor());
        float space = width - 57;
        LabelAPI name = EditorWidgets.label(list, 37, y + 8, space + 6, "", false);
        EditorWidgets.singleLine(name, entry.name(), space - 8);
        name.setColor(text);
        if (modified) EditorWidgets.label(list, width - 20, y + 8, 18, "*", false).setColor(Misc.getHighlightColor());
    }

    private static boolean visible(String path) {
        return path != null && !path.isBlank() && !"graphics/fx/empty.png".equals(path);
    }

    static WeaponSpecAPI art(CampaignWeapons weapons, CampaignWeapons.Entry entry) {
        if (entry.spec() == null) return null;
        // The vanilla DEM payloads have transparent beams. Use their launcher art.
        if (entry.id().endsWith("_payload") && !visible(entry.spec().getTurretSpriteName())
                && !visible(entry.spec().getHardpointSpriteName())) {
            var launcher = weapons.entry(entry.id().substring(0, entry.id().length() - "_payload".length()));
            if (launcher != null) return launcher.spec();
        }
        return entry.spec();
    }

    private static void icon(CustomPanelAPI list, float x, float y, WeaponSpecAPI spec) {
        boolean turret = visible(spec.getTurretSpriteName());
        String base = turret ? spec.getTurretSpriteName() : spec.getHardpointSpriteName();
        String under = turret ? spec.getTurretUnderSpriteName() : spec.getHardpointUnderSpriteName();
        String gun = spec instanceof ProjectileWeaponSpecAPI p
                ? (turret ? p.getTurretGunSpriteName() : p.getHardpointGunSpriteName()) : null;
        if (!visible(base) && !visible(gun) && !visible(under)) base = "data/missions/swl_firing_range/icon.png";
        for (String layer : new String[]{under, base, gun}) {
            if (!visible(layer)) continue;
            var sprite = Global.getSettings().getSprite(layer);
            if (sprite == null || sprite.getWidth() <= 0 || sprite.getHeight() <= 0) continue;
            float scale = 30f / Math.max(sprite.getWidth(), sprite.getHeight());
            float w = Math.round(sprite.getWidth() * scale), h = Math.round(sprite.getHeight() * scale);
            TooltipMakerAPI image = list.createUIElement(w, h, false);
            list.addUIElement(image).inTL(x + (32 - w) / 2, y + (32 - h) / 2);
            image.addImage(layer, w, h, 0);
        }
    }
}
