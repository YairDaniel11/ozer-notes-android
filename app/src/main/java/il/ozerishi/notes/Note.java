package il.ozerishi.notes;

/** פתק אחד (שורה בטבלה notes). זמנים במילישניות; 0 = אין (תזכורת, מחיקה). */
final class Note {
    long id;
    String uid = "";
    /** uid של התיקייה; "" = בשורש. */
    String folder = "";
    String title = "";
    /** ברשימה: רק תחילת הגוף (PREVIEW תווים); בעורך ובגיבוי: הגוף המלא. */
    String body = "";
    long created, updated;
    boolean pinned;
    int color;
    long remindAt;
    long deletedAt;
    /** user / ozer (נוצר דרך העוזר) / import. */
    String source = "user";
    /** רשימת סימון: כמה מסומנים מתוך כמה (מחושב בשמירה). */
    int checkDone, checkTotal;

    static final int PREVIEW = 300;

    /** הכותרת להצגה: הכותרת, ואם אין - השורה הראשונה של הגוף. */
    String displayTitle() {
        return displayTitle(title, body);
    }

    static String displayTitle(String title, String body) {
        String t = title == null ? "" : title.trim();
        if (t.length() > 0) return t;
        String b = body == null ? "" : body.trim();
        int nl = b.indexOf('\n');
        if (nl >= 0) b = b.substring(0, nl).trim();
        b = Checklist.stripBox(b);
        if (b.length() > 60) b = b.substring(0, 60).trim() + "…";
        return b.length() > 0 ? b : "(פתק ריק)";
    }

    /** שורת תקציר: הגוף בשורה אחת, בלי השורה שכבר משמשת כותרת. */
    String snippet(int max) {
        String b = body == null ? "" : body.trim();
        if (title == null || title.trim().length() == 0) {
            int nl = b.indexOf('\n');
            b = nl >= 0 ? b.substring(nl + 1) : "";
        }
        b = b.replace('\n', ' ').replaceAll("\\s+", " ").trim();
        if (b.length() > max) b = b.substring(0, max).trim() + "…";
        return b;
    }

    boolean isEmpty() {
        return (title == null || title.trim().length() == 0) && (body == null || body.trim().length() == 0);
    }

    /** הטקסט המלא לשיתוף ולהקראה: כותרת ואחריה הגוף. */
    String fullText() {
        String t = title == null ? "" : title.trim();
        String b = body == null ? "" : body;
        return t.length() > 0 ? t + "\n" + b : b;
    }
}
