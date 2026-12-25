package weaponlab;

import com.fs.starfarer.api.ui.*;

final class EditorWidgets {
    private EditorWidgets() {}
    private static TooltipMakerAPI at(CustomPanelAPI parent, float x, float y, float w, float h) {
        TooltipMakerAPI element = parent.createUIElement(w, h, false);
        parent.addUIElement(element).inTL(x, y);
        return element;
    }

    static LabelAPI label(CustomPanelAPI parent, float x, float y, float w, String s, boolean title) {
        TooltipMakerAPI t = at(parent, x, y, w, title ? 30 : 26);
        if (title) t.setTitleFont(Fonts.ORBITRON_20AA);
        return title ? t.addTitle(s) : t.addPara(s, 0f);
    }

    static void singleLine(LabelAPI label, String text, float width) {
        label.setText(fit(text, width, label::computeTextWidth));
    }

    // Keep distinguishing suffixes on mod variants, manufacturer names and IDs.
    static String fit(String text, float width, java.util.function.ToDoubleFunction<String> measure) {
        if (measure.applyAsDouble(text) <= width) return text;
        int lo = 0, hi = text.codePointCount(0, text.length());
        while (lo + 1 < hi) {
            int mid = (lo + hi) / 2;
            if (measure.applyAsDouble(abbreviate(text, mid)) <= width) lo = mid;
            else hi = mid;
        }
        return abbreviate(text, lo);
    }

    private static String abbreviate(String text, int length) {
        int tail = length / 3;
        return text.substring(0, text.offsetByCodePoints(0, length - tail)).stripTrailing()
                + "..." + text.substring(text.offsetByCodePoints(text.length(), -tail)).stripLeading();
    }

    static TextFieldAPI field(CustomPanelAPI parent, float x, float y, float w, String value, int max) {
        TextFieldAPI f = at(parent, x, y, w, 28).addTextField(w - 4, 25f, Fonts.DEFAULT_SMALL, 0f);
        f.setMaxChars(max);
        f.setText(value);
        return f;
    }

    static ButtonAPI button(CustomPanelAPI parent, float x, float y, float w, String caption, Runnable action) {
        TooltipMakerAPI t = at(parent, x, y, w, 27);
        t.setActionListenerDelegate((data, source) -> action.run());
        t.setButtonFontDefault();
        return t.addButton(caption, caption, w - 4, 25f, 0f);
    }
}
