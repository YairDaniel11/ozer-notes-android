package il.ozerishi.notes;

import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Environment;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * האפליקציה המקורית של ה-Qin (com.sprd.note): ייבוא הפתקים שלה, והשבתה/הפעלה.
 * עם root - מעתיקים את מסד הנתונים שלה; בלי root - מקובץ Notes.db שהועבר ל-Ozer (הוראות בהגדרות).
 * כל הפעולות כאן איטיות (su) - להריץ מחוץ ל-main thread.
 */
final class StockImport {
    private StockImport() {}

    static final String PKG = "com.sprd.note";
    private static final String[] DB_NAMES = {"Notes.db", "notes.db", "note.db"};

    // ---------- root ----------

    /** יש su במכשיר? (בדיקת קבצים בלבד, בלי להפעיל su ובלי חלון הרשאה) */
    static boolean hasSu() {
        String[] dirs = {"/system/xbin/", "/system/bin/", "/sbin/", "/su/bin/", "/system/sbin/", "/vendor/bin/", "/data/local/xbin/", "/data/local/bin/", "/debug_ramdisk/"};
        for (String d : dirs) if (new File(d + "su").exists()) return true;
        return false;
    }

    static boolean installed(Context c) {
        try {
            c.getPackageManager().getPackageInfo(PKG, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    static boolean enabled(Context c) {
        try {
            return c.getPackageManager().getApplicationInfo(PKG, 0).enabled;
        } catch (Throwable t) {
            return false;
        }
    }

    /** הרצת פקודות ב-su. מחזיר את קוד היציאה, או -1 (אין su / נדחה / עבר זמן). */
    static int su(String script, long timeoutMs) {
        final Process p;
        try {
            p = Runtime.getRuntime().exec("su");
        } catch (Throwable t) {
            Files.log("su: " + t);
            return -1;
        }
        try {
            OutputStream out = p.getOutputStream();
            out.write((script + "\nexit\n").getBytes("UTF-8"));
            out.flush();
            out.close();
        } catch (Throwable t) {
            Files.log("su write: " + t);
        }
        final int[] code = {-1};
        Thread w = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    drain(p.getInputStream());
                    drain(p.getErrorStream());
                    code[0] = p.waitFor();
                } catch (Throwable ignored) {
                }
            }
        });
        w.start();
        try {
            w.join(timeoutMs);
        } catch (InterruptedException ignored) {
        }
        if (w.isAlive()) {
            p.destroy();
            return -1;
        }
        return code[0];
    }

    private static void drain(InputStream in) {
        try {
            byte[] b = new byte[4096];
            while (in.read(b) > 0) { }
        } catch (Throwable ignored) {
        }
    }

    /** השבתה (true) או הפעלה מחדש של האפליקציה המקורית, ב-root. */
    static boolean setStockEnabled(boolean enable) {
        String cmd = enable ? "pm enable " + PKG : "pm disable-user --user 0 " + PKG + " || pm disable " + PKG;
        return su(cmd, 20000) == 0;
    }

    /** העתקת מסד הנתונים של המקורית (ב-root) לתיקיית המטמון שלנו. null = נכשל. */
    static File copyWithRoot(Context c) {
        File dir = new File(c.getCacheDir(), "stock");
        dir.mkdirs();
        for (File f : files(dir)) f.delete();
        String dst = dir.getAbsolutePath();
        StringBuilder sh = new StringBuilder();
        sh.append("for d in /data/data/").append(PKG).append("/databases /data/user/0/").append(PKG).append("/databases; do\n");
        for (String n : DB_NAMES) {
            sh.append(" if [ -f $d/").append(n).append(" ]; then for x in '' -wal -shm -journal; do")
                    .append(" [ -f $d/").append(n).append("$x ] && cat $d/").append(n).append("$x > ").append(dst).append("/stock.db$x")
                    .append(" && chmod 666 ").append(dst).append("/stock.db$x; done; exit 0; fi\n");
        }
        sh.append("done\nexit 3");
        int r = su(sh.toString(), 30000);
        File db = new File(dir, "stock.db");
        if (r != 0 || !db.isFile() || db.length() == 0) {
            Files.log("העתקת מסד המקורית נכשלה: " + r);
            return null;
        }
        return db;
    }

    private static File[] files(File dir) {
        File[] l = dir.listFiles();
        return l == null ? new File[0] : l;
    }

    // ---------- בלי root: קובץ שהועבר ----------

    /** Notes.db בתיקייה Ozer (העתקה ידנית / adb). null = לא נמצא. */
    static File findFile(Context c) {
        File[] dirs = {new File(Environment.getExternalStorageDirectory(), "Ozer"), Files.dataDir(c)};
        for (File d : dirs) for (String n : DB_NAMES) {
            File f = new File(d, n);
            if (f.isFile() && f.canRead() && f.length() > 0) return f;
        }
        return null;
    }

    /** העתקת קובץ שהועבר למטמון (כדי לא לכתוב קבצי יומן ליד הקובץ של המשתמש). */
    static File copyFile(Context c, File from) {
        File dir = new File(c.getCacheDir(), "stock");
        dir.mkdirs();
        for (File f : files(dir)) f.delete();
        File to = new File(dir, "stock.db");
        try {
            Files.copy(from, to);
            return to;
        } catch (Throwable t) {
            Files.log("העתקת Notes.db: " + t);
            return null;
        }
    }

    // ---------- פענוח וייבוא ----------

    /** שורה מטבלת items של המקורית. */
    static final class Row {
        long id, parent, time;
        boolean folder;
        String title, content;
    }

    /** זמן מהמקורית: שניות או מילישניות; 0 = עכשיו. */
    static long millis(long t, long now) {
        if (t <= 0) return now;
        return t < 100000000000L ? t * 1000 : t;
    }

    /** uid יציב לשורה מהמקורית, כך שייבוא חוזר לא מכפיל. */
    static String uid(Row r) {
        return "sprd-" + r.id + "-" + Integer.toHexString((r.title + "\u0001" + r.content).hashCode());
    }

    /** המרת השורות לפתקים (פונקציה טהורה). folderUids: _id של תיקייה במקורית -> uid אצלנו. */
    static List<Note> toNotes(List<Row> rows, Map<Long, String> folderUids, long now) {
        List<Note> out = new ArrayList<>();
        for (Row r : rows) {
            if (r.folder) continue;
            String body = r.content == null ? "" : r.content;
            String title = r.title == null ? "" : r.title.trim();
            if (body.trim().length() == 0 && title.length() == 0) continue;
            // במקורית הכותרת היא לרוב השורה הראשונה של התוכן - אז לא מכפילים
            String first = body.trim();
            int nl = first.indexOf('\n');
            if (nl >= 0) first = first.substring(0, nl);
            if (title.equals(first.trim())) title = "";
            if (body.length() > Limits.MAX_CHARS) body = body.substring(0, Limits.MAX_CHARS);
            if (title.length() > Limits.MAX_TITLE) title = title.substring(0, Limits.MAX_TITLE);
            Note n = new Note();
            n.uid = uid(r);
            n.title = title;
            n.body = body;
            n.created = millis(r.time, now);
            n.updated = n.created;
            String f = folderUids.get(r.parent);
            n.folder = f == null ? "" : f;
            n.source = "sprd";
            out.add(n);
        }
        return out;
    }

    private static int col(Cursor c, String name) {
        return c.getColumnIndex(name);
    }

    private static List<Row> read(File db) {
        List<Row> rows = new ArrayList<>();
        SQLiteDatabase d = SQLiteDatabase.openDatabase(db.getAbsolutePath(), null, SQLiteDatabase.OPEN_READWRITE);
        try {
            Cursor c = d.rawQuery("SELECT * FROM items", null);
            try {
                int iId = col(c, "_id"), iContent = col(c, "content"), iFolder = col(c, "isfilefolder"),
                        iParent = col(c, "parentfile"), iTitle = col(c, "title"), iTime = col(c, "cdata_long");
                while (c.moveToNext()) {
                    Row r = new Row();
                    r.id = iId >= 0 ? c.getLong(iId) : rows.size() + 1;
                    r.content = iContent >= 0 ? c.getString(iContent) : "";
                    r.folder = iFolder >= 0 && c.getInt(iFolder) != 0;
                    r.parent = iParent >= 0 ? c.getLong(iParent) : -1;
                    r.title = iTitle >= 0 ? c.getString(iTitle) : "";
                    r.time = iTime >= 0 ? c.getLong(iTime) : 0;
                    rows.add(r);
                }
            } finally {
                c.close();
            }
        } finally {
            d.close();
        }
        return rows;
    }

    /** ייבוא ממסד נתונים שהועתק. {תיקיות חדשות, פתקים חדשים, כבר היו}. זורק עם הודעה בעברית. */
    static int[] importDb(Context c, File db) throws Exception {
        final List<Row> rows;
        try {
            rows = read(db);
        } catch (Throwable t) {
            throw new Exception("לא הצלחתי לקרוא את קובץ הפתקים של האפליקציה המקורית (" + t.getMessage() + ")");
        }
        final NoteStore s = NoteStore.get(c);
        final int[] res = new int[3];
        final Map<Long, String> folderUids = new HashMap<>();
        try {
            s.batch(new Runnable() {
            @Override public void run() {
                try {
                    for (Row r : rows) {
                        if (!r.folder) continue;
                        String name = r.title == null || r.title.trim().length() == 0 ? r.content : r.title;
                        name = name == null || name.trim().length() == 0 ? "תיקייה " + r.id : name.trim();
                        Folder f = s.folderByName(name);
                        if (f == null) {
                            f = s.createFolder(name);
                            res[0]++;
                        }
                        folderUids.put(r.id, f.uid);
                    }
                    for (Note n : toNotes(rows, folderUids, System.currentTimeMillis())) {
                        if (s.merge(n) == NoteStore.MERGE_ADDED) res[1]++;
                        else res[2]++;
                    }
                } catch (Exception e) {
                    // חריגה מבטלת את כל העסקה: או הכול או כלום
                    throw new RuntimeException(e.getMessage(), e);
                }
            }
            });
        } catch (RuntimeException e) {
            throw new Exception(e.getMessage() == null ? "הייבוא נכשל" : e.getMessage());
        }
        Files.log("ייבוא מהמקורית: תיקיות " + res[0] + ", פתקים " + res[1] + ", היו " + res[2]);
        return res;
    }
}
