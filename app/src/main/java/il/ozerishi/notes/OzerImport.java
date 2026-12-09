package il.ozerishi.notes;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * ייבוא הפתקים של עוזר אישי (Ozer/notes.txt, שורה לכל פתק: זמן במילישניות, TAB, טקסט).
 * ה-uid נגזר מהזמן ומהטקסט, ולכן ייבוא חוזר לא יוצר כפילויות. הקובץ של העוזר לא משתנה.
 */
final class OzerImport {
    private OzerImport() {}

    /** uid יציב לשורה מהעוזר. */
    static String uid(long time, String text) {
        return "ozer-" + time + "-" + Integer.toHexString(text.hashCode());
    }

    /** פענוח הקובץ (פונקציה טהורה). שורות פגומות מדולגות. */
    static List<Note> parse(String content) {
        List<Note> out = new ArrayList<>();
        for (String raw : content.split("\n")) {
            String line = raw.replace("\r", "");
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            long t;
            try {
                t = Long.parseLong(line.substring(0, tab).trim());
            } catch (NumberFormatException e) {
                continue;
            }
            String text = line.substring(tab + 1).trim();
            if (text.length() == 0) continue;
            Note n = new Note();
            n.uid = uid(t, text);
            n.body = text;
            n.created = t;
            n.updated = t;
            n.source = "ozer";
            out.add(n);
        }
        return out;
    }

    /** הקובץ של העוזר: בתיקייה המשותפת, או (אם אנחנו בתיקייה הפרטית) - שם. null אם לא נמצא. */
    static File find(Context c) {
        File shared = new File(new File(Environment.getExternalStorageDirectory(), "Ozer"), "notes.txt");
        if (shared.isFile() && shared.canRead()) return shared;
        File mine = new File(Files.dataDir(c), "notes.txt");
        return mine.isFile() && mine.canRead() ? mine : null;
    }

    /** {נוספו, כבר היו}. -1 בראשון - הקובץ לא נמצא. */
    static int[] run(Context c) {
        File f = find(c);
        if (f == null) return new int[]{-1, 0};
        final List<Note> notes;
        try {
            notes = parse(Files.readUtf8(f));
        } catch (Throwable t) {
            Files.log("ייבוא מהעוזר: " + t);
            return new int[]{-1, 0};
        }
        final NoteStore s = NoteStore.get(c);
        final int[] r = new int[2];
        s.batch(new Runnable() {
            @Override public void run() {
                for (Note n : notes) {
                    if (s.merge(n) == NoteStore.MERGE_ADDED) r[0]++;
                    else r[1]++;
                }
            }
        });
        Files.log("ייבוא מהעוזר: נוספו " + r[0] + ", היו " + r[1]);
        return r;
    }
}
