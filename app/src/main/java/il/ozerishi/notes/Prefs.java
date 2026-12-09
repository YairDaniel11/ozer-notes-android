package il.ozerishi.notes;

import android.content.Context;
import android.content.SharedPreferences;

/** העדפות המשתמש (בדפוס של Prefs בעוזר אישי). */
final class Prefs {
    private Prefs() {}

    static final int MODE_SYSTEM = 0, MODE_LIGHT = 1, MODE_DARK = 2;
    static final String[] MODE_NAMES = {"לפי המערכת", "בהיר", "כהה"};
    static final String[] SIZE_NAMES = {"רגיל", "גדול", "גדול מאוד"};
    static final float[] SIZES = {1.0f, 1.18f, 1.36f};

    static final int SORT_UPDATED = 0, SORT_CREATED = 1, SORT_TITLE = 2;
    static final String[] SORT_NAMES = {"עדכון אחרון", "תאריך יצירה", "א-ב לפי כותרת"};

    static final String[] TRASH_NAMES = {"7 ימים", "30 יום", "לעולם לא"};
    static final int[] TRASH_DAYS = {7, 30, 0};

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("notes", Context.MODE_PRIVATE);
    }

    static int palette(Context c) { return sp(c).getInt("palette", 1); }
    static void setPalette(Context c, int v) { sp(c).edit().putInt("palette", v).apply(); }

    static int mode(Context c) { return sp(c).getInt("mode", MODE_SYSTEM); }
    static void setMode(Context c, int v) { sp(c).edit().putInt("mode", v).apply(); }

    static int textSize(Context c) { return sp(c).getInt("size", 0); }
    static void setTextSize(Context c, int v) { sp(c).edit().putInt("size", v).apply(); }

    /** גודל הטקסט בעורך ובמצב קריאה (נפרד מגודל הממשק). */
    static int editorSize(Context c) { return sp(c).getInt("editorSize", 1); }
    static void setEditorSize(Context c, int v) { sp(c).edit().putInt("editorSize", v).apply(); }

    static int sort(Context c) { return sp(c).getInt("sort", SORT_UPDATED); }
    static void setSort(Context c, int v) { sp(c).edit().putInt("sort", v).apply(); }

    /** מספרים 1-9 ליד הפריטים ברשימה (קפיצה במקש ספרה). */
    static boolean numbers(Context c) { return sp(c).getBoolean("numbers", true); }
    static void setNumbers(Context c, boolean v) { sp(c).edit().putBoolean("numbers", v).apply(); }

    /** תאריך עברי ברשימה ובעורך. */
    static boolean hebDate(Context c) { return sp(c).getBoolean("hebDate", true); }
    static void setHebDate(Context c, boolean v) { sp(c).edit().putBoolean("hebDate", v).apply(); }

    /** יציאה מהעורך בחזרה: false = שמירה אוטומטית (ברירת מחדל), true = שאלה. */
    static boolean askOnExit(Context c) { return sp(c).getBoolean("askOnExit", false); }
    static void setAskOnExit(Context c, boolean v) { sp(c).edit().putBoolean("askOnExit", v).apply(); }

    /** אינדקס ב-TRASH_DAYS: כמה זמן נשמרים פתקים בסל. */
    static int trashKeep(Context c) { return sp(c).getInt("trashKeep", 1); }
    static void setTrashKeep(Context c, int v) { sp(c).edit().putInt("trashKeep", v).apply(); }

    static boolean autoBackup(Context c) { return sp(c).getBoolean("autoBackup", true); }
    static void setAutoBackup(Context c, boolean v) { sp(c).edit().putBoolean("autoBackup", v).apply(); }

    static long lastBackup(Context c) { return sp(c).getLong("lastBackup", 0); }
    static void setLastBackup(Context c, long v) { sp(c).edit().putLong("lastBackup", v).apply(); }

    /** ייבוא Ozer/notes.txt של העוזר: נעשה פעם אחת, בפתיחה הראשונה. */
    static boolean ozerImported(Context c) { return sp(c).getBoolean("ozerImported", false); }
    static void setOzerImported(Context c, boolean v) { sp(c).edit().putBoolean("ozerImported", v).apply(); }

    // ---------- עדכון גרסה (Updater) ----------

    static boolean autoUpdate(Context c) { return sp(c).getBoolean("autoUpdate", true); }
    static void setAutoUpdate(Context c, boolean v) { sp(c).edit().putBoolean("autoUpdate", v).apply(); }

    static long lastUpdateCheck(Context c) { return sp(c).getLong("lastUpdateCheck", 0); }
    static void setLastUpdateCheck(Context c, long v) { sp(c).edit().putLong("lastUpdateCheck", v).apply(); }

    static String postponedTag(Context c) { return sp(c).getString("postponedTag", ""); }
    static long postponedAt(Context c) { return sp(c).getLong("postponedAt", 0); }
    static void setPostponed(Context c, String tag, long at) {
        sp(c).edit().putString("postponedTag", tag).putLong("postponedAt", at).apply();
    }
}
