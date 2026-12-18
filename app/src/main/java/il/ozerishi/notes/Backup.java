package il.ozerishi.notes;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * גיבוי JSON (Ozer/notes-backup.json, כל הפתקים והתיקיות כולל הסל, עם uid), שחזור במיזוג לפי uid
 * (הגרסה המעודכנת יותר נשמרת), וייצוא קריא לקובץ טקסט (Ozer/notes-export.txt).
 * הכותרת, הגיבוי הקודם (notes-backup.prev.json, לא נדרס בגיבוי עם פחות פתקים) ודחיית קובץ זר או גרסה חדשה -
 * לפי BackupFormat, כמו בשאר האפליקציות. באנדרואיד 10+ נשמר גם עותק ב-Documents/Ozer (SharedBackup).
 * גיבוי אוטומטי - פעם בשבוע בפתיחת האפליקציה.
 */
final class Backup {
    private Backup() {}

    static final String APP = "il.ozerishi.notes";
    static final int FORMAT = 1;
    private static final long WEEK = 7L * 24 * 3600 * 1000;

    static final String FILE = "notes-backup.json";

    static File file(Context c) {
        return new File(Files.dataDir(c), FILE);
    }

    static File prevFile(Context c) {
        return new File(Files.dataDir(c), BackupFormat.prevName(FILE));
    }

    static File exportFile(Context c) {
        return new File(Files.dataDir(c), "notes-export.txt");
    }

    // ---------- JSON ----------

    static String noteJson(Note n) {
        return new Json.Obj().put("uid", n.uid).put("folder", n.folder).put("title", n.title).put("body", n.body)
                .put("created", n.created).put("updated", n.updated).put("pinned", n.pinned).put("color", n.color)
                .put("remind_at", n.remindAt).put("deleted_at", n.deletedAt).put("source", n.source).toString();
    }

    static String folderJson(Folder f) {
        return new Json.Obj().put("uid", f.uid).put("name", f.name).put("created", f.created)
                .put("deleted_at", f.deletedAt).toString();
    }

    static String toJson(List<Folder> folders, List<Note> notes, long now) {
        return toJson(folders, notes, now, "");
    }

    static String toJson(List<Folder> folders, List<Note> notes, long now, String version) {
        List<String> fs = new ArrayList<>(), ns = new ArrayList<>();
        for (Folder f : folders) fs.add(folderJson(f));
        for (Note n : notes) ns.add(noteJson(n));
        return new Json.Obj().put("app", APP).put("format", FORMAT).put("version", version)
                .put("date", BackupFormat.dateText(now)).put("time", now)
                .raw("folders", Json.array(fs)).raw("notes", Json.array(ns)).toString();
    }

    static Note noteFrom(Map<String, Object> m) {
        Note n = new Note();
        n.uid = Json.str(m, "uid", "");
        n.folder = Json.str(m, "folder", "");
        n.title = Json.str(m, "title", "");
        n.body = Json.str(m, "body", "");
        n.created = Json.lng(m, "created", 0);
        n.updated = Json.lng(m, "updated", n.created);
        n.pinned = Json.bool(m, "pinned");
        n.color = (int) Json.lng(m, "color", 0);
        n.remindAt = Json.lng(m, "remind_at", 0);
        n.deletedAt = Json.lng(m, "deleted_at", 0);
        n.source = Json.str(m, "source", "import");
        return n;
    }

    static final class Parsed {
        final List<Folder> folders = new ArrayList<>();
        final List<Note> notes = new ArrayList<>();
    }

    /** קריאת קובץ גיבוי. קובץ פגום או של אפליקציה אחרת - חריגה עם הודעה בעברית, בלי לגעת בנתונים. */
    static Parsed parse(String json) throws Json.ParseException {
        Map<String, Object> root;
        try {
            root = Json.obj(Json.parse(json));
        } catch (Json.ParseException e) {
            throw new Json.ParseException("זה לא קובץ גיבוי של פנקס.");
        }
        if (root == null) throw new Json.ParseException("זה לא קובץ גיבוי של פנקס.");
        try {
            BackupFormat.check(root.get("app"), root.get("format"), APP, FORMAT, "פנקס", false);
        } catch (IllegalArgumentException e) {
            throw new Json.ParseException(e.getMessage());
        }
        Parsed p = new Parsed();
        for (Object o : Json.list(root.get("folders"))) {
            Map<String, Object> m = Json.obj(o);
            if (m == null) continue;
            Folder f = new Folder();
            f.uid = Json.str(m, "uid", "");
            f.name = Json.str(m, "name", "");
            f.created = Json.lng(m, "created", 0);
            f.deletedAt = Json.lng(m, "deleted_at", 0);
            if (f.uid.length() > 0) p.folders.add(f);
        }
        for (Object o : Json.list(root.get("notes"))) {
            Map<String, Object> m = Json.obj(o);
            if (m != null) p.notes.add(noteFrom(m));
        }
        return p;
    }

    // ---------- קבצים ----------

    /** כמה פתקים בקובץ, או -1 אם אין/לא קריא. */
    static int count(File f) {
        try {
            return f.isFile() ? parse(Files.readUtf8(f)).notes.size() : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    static synchronized File write(Context c) throws IOException {
        NoteStore s = NoteStore.get(c);
        String json = toJson(s.allFolders(), s.all(true), System.currentTimeMillis(), Updater.current(c));
        File f = file(c);
        File prev = prevFile(c);
        if (BackupFormat.rotate(count(f), count(prev))) {
            prev.delete();
            f.renameTo(prev);
        }
        Files.writeAtomic(f, json);
        SharedBackup.saveCopy(c, FILE, json);
        Prefs.setLastBackup(c, System.currentTimeMillis());
        return f;
    }

    /** {נוספו, עודכנו, דולגו}. */
    static int[] restore(Context c, File f) throws IOException, Json.ParseException {
        return restoreText(c, Files.readUtf8(f));
    }

    /** שחזור מטקסט של קובץ גיבוי (למשל קובץ שנבחר בבוחר הקבצים). */
    static int[] restoreText(Context c, String text) throws Json.ParseException {
        final Parsed p = parse(text);
        final NoteStore s = NoteStore.get(c);
        final int[] r = new int[3];
        s.batch(new Runnable() {
            @Override public void run() {
                for (Folder fo : p.folders) s.mergeFolder(fo);
                for (Note n : p.notes) {
                    int k = s.merge(n);
                    r[k == NoteStore.MERGE_ADDED ? 0 : k == NoteStore.MERGE_UPDATED ? 1 : 2]++;
                }
            }
        });
        Reminders.rescheduleAll(c);
        return r;
    }

    /** ייצוא קריא: לפי תיקיות, כל פתק עם כותרת, תאריך וגוף. */
    static File exportTxt(Context c) throws IOException {
        NoteStore s = NoteStore.get(c);
        Map<String, String> names = new HashMap<>();
        for (Folder f : s.folders()) names.put(f.uid, f.name);
        StringBuilder sb = new StringBuilder();
        sb.append("פנקס - ייצוא ").append(Dates.full(System.currentTimeMillis())).append("\n\n");
        List<String> order = new ArrayList<>();
        order.add("");
        for (Folder f : s.folders()) order.add(f.uid);
        List<Note> all = s.all(false);
        for (String fu : order) {
            boolean header = false;
            for (Note n : all) {
                String nf = names.containsKey(n.folder) ? n.folder : "";
                if (!nf.equals(fu)) continue;
                if (!header) {
                    sb.append("======== ").append(fu.length() == 0 ? "ראשי" : names.get(fu)).append(" ========\n\n");
                    header = true;
                }
                sb.append(n.displayTitle()).append('\n');
                sb.append(Dates.full(n.updated)).append(" · ").append(Dates.hebFull(n.updated)).append('\n');
                if (n.title != null && n.title.trim().length() > 0) sb.append(n.body).append('\n');
                else {
                    int nl = n.body.indexOf('\n');
                    if (nl >= 0) sb.append(n.body.substring(nl + 1)).append('\n');
                }
                sb.append("----------\n\n");
            }
        }
        File f = exportFile(c);
        Files.writeAtomic(f, sb.toString());
        return f;
    }

    /** גיבוי אוטומטי פעם בשבוע (ברקע). */
    static void auto(final Context c) {
        if (!Prefs.autoBackup(c)) return;
        if (System.currentTimeMillis() - Prefs.lastBackup(c) < WEEK) return;
        final Context app = c.getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    if (NoteStore.get(app).all(true).isEmpty()) return;
                    write(app);
                    Files.log("גיבוי אוטומטי נשמר");
                } catch (Throwable t) {
                    Files.log("גיבוי אוטומטי: " + t);
                }
            }
        }, "backup").start();
    }
}
