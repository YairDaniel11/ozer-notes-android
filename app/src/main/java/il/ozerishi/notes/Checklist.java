package il.ozerishi.notes;

/**
 * רשימות סימון בטקסט רגיל: שורה שמתחילה ב-"[ ] " (לא מסומן) או "[x] " (מסומן).
 * הפורמט טקסטואלי כדי שיישאר קריא בייצוא, בשיתוף וב-SMS. בקריאה מתקבלים גם ☐/☑/☒ (למשל מהעוזר).
 * פונקציות טהורות - נבדקות ב-ChecklistTest.
 */
final class Checklist {
    private Checklist() {}

    static final String OPEN = "[ ] ", DONE = "[x] ";

    /** 0 = לא פריט, 1 = פריט פתוח, 2 = פריט מסומן. */
    static int state(String line) {
        String s = ltrim(line);
        if (s.startsWith("[ ]") || s.startsWith("[]") || s.startsWith("☐")) return 1;
        if (s.startsWith("[x]") || s.startsWith("[X]") || s.startsWith("☑") || s.startsWith("☒")) return 2;
        return 0;
    }

    /** {מסומנים, סה"כ}. */
    static int[] count(String body) {
        int done = 0, total = 0;
        if (body == null) return new int[]{0, 0};
        for (String line : body.split("\n", -1)) {
            int st = state(line);
            if (st == 0) continue;
            total++;
            if (st == 2) done++;
        }
        return new int[]{done, total};
    }

    /** השורה בלי תיבת הסימון. */
    static String stripBox(String line) {
        if (state(line) == 0) return line;
        String s = ltrim(line);
        int i = s.startsWith("[]") ? 2 : s.startsWith("[") ? 3 : 1;
        return s.substring(Math.min(i, s.length())).trim();
    }

    /** תחילת השורה שבה נמצא הסמן. */
    static int lineStart(String text, int cursor) {
        cursor = Math.max(0, Math.min(cursor, text.length()));
        int i = text.lastIndexOf('\n', cursor - 1);
        return i + 1;
    }

    static int lineEnd(String text, int cursor) {
        int i = text.indexOf('\n', Math.max(0, Math.min(cursor, text.length())));
        return i < 0 ? text.length() : i;
    }

    /**
     * הפיכת הסימון בשורה של הסמן. שורה רגילה הופכת לפריט פתוח.
     * מחזיר {טקסט חדש, מיקום סמן חדש} (המיקום כמחרוזת).
     */
    static String[] toggle(String text, int cursor) {
        int a = lineStart(text, cursor), b = lineEnd(text, cursor);
        String line = text.substring(a, b);
        String repl;
        int st = state(line);
        if (st == 0) repl = OPEN + line;
        else repl = (st == 1 ? DONE : OPEN) + stripBox(line);
        String out = text.substring(0, a) + repl + text.substring(b);
        int nc = Math.max(a, Math.min(cursor + (repl.length() - line.length()), a + repl.length()));
        return new String[]{out, String.valueOf(nc)};
    }

    /** פריט חדש: בשורה ריקה - תיבה בה; אחרת שורה חדשה אחרי השורה הנוכחית. {טקסט, סמן}. */
    static String[] addItem(String text, int cursor) {
        int a = lineStart(text, cursor), b = lineEnd(text, cursor);
        String line = text.substring(a, b);
        if (line.trim().length() == 0) {
            String out = text.substring(0, a) + OPEN + text.substring(b);
            return new String[]{out, String.valueOf(a + OPEN.length())};
        }
        String out = text.substring(0, b) + "\n" + OPEN + text.substring(b);
        return new String[]{out, String.valueOf(b + 1 + OPEN.length())};
    }

    /** מחיקת כל הפריטים המסומנים (למשל אחרי קניות). */
    static String removeDone(String text) {
        StringBuilder sb = new StringBuilder();
        String[] lines = text.split("\n", -1);
        boolean first = true;
        for (String l : lines) {
            if (state(l) == 2) continue;
            if (!first) sb.append('\n');
            sb.append(l);
            first = false;
        }
        return sb.toString();
    }

    private static String ltrim(String s) {
        int i = 0;
        while (i < s.length() && (s.charAt(i) == ' ' || s.charAt(i) == '\t' || s.charAt(i) == '‏' || s.charAt(i) == '‎')) i++;
        return s.substring(i);
    }
}
