package weaponlab;

/** Sizes are in scaled UI units. Leave room for the native window frame and navigation. */
record EditorLayout(float width, float height, float sidebar) {
    static EditorLayout campaign(float screenWidth, float screenHeight) {
        float width = Math.min(1740, screenWidth - 92);
        float height = Math.min(1080, screenHeight - 116);
        float sidebar = Math.min(350, Math.max(Math.min(266, width * .30f), width * .206f));
        return new EditorLayout(width, height, sidebar);
    }

    static float codexHeight(float screenHeight) {
        // RC9 caps the dialog at 900 and gives half the extra height to the tag area.
        float dialog = Math.min(900, screenHeight);
        float filters = 144 + (dialog > 786 ? (int) ((dialog - 768) / 2) : 0);
        return dialog - filters - 74;
    }

    float formWidth() { return width - sidebar - 32; }
    int pageSize() { return Math.max(2, (int) ((height - 143) / 35)); }

    static int columns(float available) { return available >= 880 ? 2 : 1; }
    static float columnWidth(float available) {
        return columns(available) == 2 ? (float) Math.floor((available - 34) / 2) : available - 18;
    }
}
