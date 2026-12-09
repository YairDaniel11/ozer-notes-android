package il.ozerishi.notes;

/** המגבלות במקום אחד. במקור: 1,000 תווים ו-1,000 פתקים; כאן מגבלות סבירות למכשיר של 512MB. */
final class Limits {
    private Limits() {}

    static final int MAX_CHARS = 10000;
    static final int MAX_TITLE = 200;
    static final int MAX_NOTES = 2000;
    static final int MAX_FOLDERS = 100;

    /** חריגה ממגבלה. ההודעה בעברית, וממשק החיבור מחזיר אותה לעוזר כמו שהיא. */
    static final class Exceeded extends Exception {
        Exceeded(String msg) {
            super(msg);
        }
    }

    static String tooLong() {
        return "הפתק ארוך מדי: מותר עד " + MAX_CHARS + " תווים";
    }

    static String tooMany() {
        return "יש כבר " + MAX_NOTES + " פתקים. כדאי למחוק פתקים ישנים או לרוקן את הסל";
    }

    static String tooManyFolders() {
        return "אפשר ליצור עד " + MAX_FOLDERS + " תיקיות";
    }
}
