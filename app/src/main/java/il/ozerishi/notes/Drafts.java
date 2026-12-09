package il.ozerishi.notes;

import android.content.Context;

import java.io.File;

/**
 * טיוטה של העורך בקובץ נפרד (files/drafts/current.txt) ולא בטבלה, כדי שלא ייווצר פתק ריק.
 * נכתבת אחרי 5 שניות בלי הקלדה וביציאה מהמסך; נמחקת בשמירה. אם האפליקציה נסגרה באמצע - מוצע שחזור.
 * פורמט: "draft1", uid, תיקייה, מיקום הסמן, כותרת (כל אחד בשורה), ואחריהם הגוף.
 */
final class Drafts {
    private Drafts() {}

    static final class Draft {
        String uid = "", folder = "", title = "", body = "";
        int cursor;
    }

    private static File file(Context c) {
        File d = new File(c.getFilesDir(), "drafts");
        if (!d.isDirectory()) d.mkdirs();
        return new File(d, "current.txt");
    }

    static String format(Draft d) {
        return "draft1\n" + clean(d.uid) + "\n" + clean(d.folder) + "\n" + d.cursor + "\n" + clean(d.title) + "\n"
                + (d.body == null ? "" : d.body);
    }

    private static String clean(String s) {
        return s == null ? "" : s.replace('\n', ' ').replace('\r', ' ');
    }

    /** null אם הקובץ לא בפורמט. */
    static Draft parse(String s) {
        if (s == null || !s.startsWith("draft1\n")) return null;
        String[] p = s.split("\n", 6);
        if (p.length < 6) return null;
        Draft d = new Draft();
        d.uid = p[1];
        d.folder = p[2];
        try {
            d.cursor = Integer.parseInt(p[3].trim());
        } catch (NumberFormatException e) {
            d.cursor = 0;
        }
        d.title = p[4];
        d.body = p[5];
        return d;
    }

    static synchronized void save(Context c, Draft d) {
        try {
            Files.writeAtomic(file(c), format(d));
        } catch (Throwable t) {
            Files.log("שמירת טיוטה: " + t);
        }
    }

    static synchronized Draft load(Context c) {
        File f = file(c);
        if (!f.isFile()) return null;
        try {
            return parse(Files.readUtf8(f));
        } catch (Throwable t) {
            return null;
        }
    }

    static synchronized void clear(Context c) {
        file(c).delete();
    }
}
