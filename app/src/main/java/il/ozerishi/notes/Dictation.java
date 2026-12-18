package il.ozerishi.notes;

import java.util.regex.Pattern;

/** עיבוד טקסט שהגיע מהכתבה: המילים "שורה חדשה" הופכות לירידת שורה (עם הפיסוק והרווחים שסביבן). */
final class Dictation {
    private Dictation() {}

    private static final Pattern NEW_LINE = Pattern.compile("[ \\t]*[,.]?[ \\t]*שורה\\s+חדשה[ \\t]*[,.!?]?[ \\t]*");

    static String apply(String text) {
        if (text == null) return "";
        return NEW_LINE.matcher(text).replaceAll("\n");
    }
}
