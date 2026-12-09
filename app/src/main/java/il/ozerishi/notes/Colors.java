package il.ozerishi.notes;

/** שמונה צבעי סימון לפתק (פס בצד הרשימה). 0 = בלי צבע. לא משנה את המיון. */
final class Colors {
    private Colors() {}

    static final int COUNT = 8;
    static final String[] NAMES = {"בלי צבע", "אדום", "כתום", "צהוב", "ירוק", "טורקיז", "כחול", "סגול"};
    private static final int[] LIGHT = {0, 0xFFD32F2F, 0xFFEF6C00, 0xFFF9A825, 0xFF388E3C, 0xFF00897B, 0xFF1E5BC6, 0xFF7B1FA2};
    private static final int[] DARK = {0, 0xFFFF8A80, 0xFFFFB74D, 0xFFFFE082, 0xFFA5D6A7, 0xFF80CBC4, 0xFF90CAF9, 0xFFCE93D8};

    static int of(int i, boolean dark) {
        if (i <= 0 || i >= COUNT) return 0;
        return dark ? DARK[i] : LIGHT[i];
    }
}
