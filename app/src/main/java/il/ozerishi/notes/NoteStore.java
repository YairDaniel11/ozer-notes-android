package il.ozerishi.notes;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * שכבת הגישה היחידה למסד הנתונים (notes.db): הממשק, ממשק החיבור (LinkProvider), הגיבוי והתזכורות
 * עוברים כולם דרכה. סינגלטון בתהליך אחד, ולכן כל הגישה מסונכרנת ואין צורך ב-WAL.
 * זמנים במילישניות; remind_at/deleted_at = 0 פירושו "אין".
 */
final class NoteStore {

    private static NoteStore instance;

    static synchronized NoteStore get(Context c) {
        if (instance == null) instance = new NoteStore(c.getApplicationContext());
        return instance;
    }

    private final Helper helper;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    private NoteStore(Context app) {
        helper = new Helper(app);
    }

    // ---------- סכמה ----------

    private static final class Helper extends SQLiteOpenHelper {
        Helper(Context c) {
            super(c, "notes.db", null, 1);
        }

        @Override public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE notes ("
                    + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "uid TEXT NOT NULL UNIQUE,"
                    + "folder TEXT NOT NULL DEFAULT '',"
                    + "title TEXT NOT NULL DEFAULT '',"
                    + "body TEXT NOT NULL DEFAULT '',"
                    + "created INTEGER NOT NULL,"
                    + "updated INTEGER NOT NULL,"
                    + "pinned INTEGER NOT NULL DEFAULT 0,"
                    + "color INTEGER NOT NULL DEFAULT 0,"
                    + "remind_at INTEGER NOT NULL DEFAULT 0,"
                    + "deleted_at INTEGER NOT NULL DEFAULT 0,"
                    + "source TEXT NOT NULL DEFAULT 'user',"
                    + "chk_done INTEGER NOT NULL DEFAULT 0,"
                    + "chk_total INTEGER NOT NULL DEFAULT 0)");
            db.execSQL("CREATE INDEX notes_folder ON notes(folder, deleted_at, updated)");
            db.execSQL("CREATE TABLE folders ("
                    + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "uid TEXT NOT NULL UNIQUE,"
                    + "name TEXT NOT NULL,"
                    + "created INTEGER NOT NULL,"
                    + "deleted_at INTEGER NOT NULL DEFAULT 0)");
        }

        @Override public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
            // כל שינוי סכמה עתידי - שלב נוסף כאן (if (oldV < 2) {...}), אף פעם לא מחיקה ובנייה מחדש
        }
    }

    private SQLiteDatabase db() {
        return helper.getWritableDatabase();
    }

    // ---------- האזנה לשינויים (רענון הרשימה כשהעוזר כותב דרך ממשק החיבור) ----------

    void addListener(Runnable r) {
        listeners.add(r);
    }

    void removeListener(Runnable r) {
        listeners.remove(r);
    }

    private void changed() {
        main.post(new Runnable() {
            @Override public void run() {
                for (Runnable r : listeners) r.run();
            }
        });
    }

    static String newUid() {
        return UUID.randomUUID().toString();
    }

    // ---------- קריאה ----------

    private static final String COLS = "_id,uid,folder,title,body,created,updated,pinned,color,remind_at,deleted_at,source,chk_done,chk_total";
    private static final String LIST_COLS = "_id,uid,folder,title,substr(body,1," + Note.PREVIEW + ") AS body,created,updated,pinned,color,remind_at,deleted_at,source,chk_done,chk_total";

    private static Note read(Cursor c) {
        Note n = new Note();
        n.id = c.getLong(0);
        n.uid = c.getString(1);
        n.folder = c.getString(2);
        n.title = c.getString(3);
        n.body = c.getString(4);
        n.created = c.getLong(5);
        n.updated = c.getLong(6);
        n.pinned = c.getInt(7) != 0;
        n.color = c.getInt(8);
        n.remindAt = c.getLong(9);
        n.deletedAt = c.getLong(10);
        n.source = c.getString(11);
        n.checkDone = c.getInt(12);
        n.checkTotal = c.getInt(13);
        return n;
    }

    private List<Note> notes(String sql, String[] args) {
        List<Note> out = new ArrayList<>();
        Cursor c = db().rawQuery(sql, args);
        try {
            while (c.moveToNext()) out.add(read(c));
        } finally {
            c.close();
        }
        return out;
    }

    private static String order(int sort) {
        switch (sort) {
            case Prefs.SORT_CREATED: return "pinned DESC, created DESC";
            case Prefs.SORT_TITLE: return "pinned DESC, (CASE WHEN title <> '' THEN title ELSE ltrim(body) END) COLLATE LOCALIZED ASC";
            default: return "pinned DESC, updated DESC";
        }
    }

    /**
     * פתקים פעילים לרשימה (הגוף מקוצר ל-PREVIEW תווים). folder = null - מכל התיקיות; "" - השורש.
     * מוצמדים קודם, ואחר כך לפי המיון. limit <= 0 - בלי הגבלה.
     */
    synchronized List<Note> list(String folder, int sort, int limit) {
        String where = folder == null ? "deleted_at = 0" : "deleted_at = 0 AND folder = ?";
        String[] args = folder == null ? null : new String[]{folder};
        return notes("SELECT " + LIST_COLS + " FROM notes WHERE " + where + " ORDER BY " + order(sort)
                + (limit > 0 ? " LIMIT " + limit : ""), args);
    }

    /** בורח מתווים מיוחדים של LIKE (% _ \). */
    static String likeEscape(String q) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < q.length(); i++) {
            char ch = q.charAt(i);
            if (ch == '%' || ch == '_' || ch == '\\') sb.append('\\');
            sb.append(ch);
        }
        return sb.toString();
    }

    /** חיפוש בכותרת ובתוכן (גוף מלא, כדי להציג קטע סביב ההתאמה). folder = null - בכל התיקיות. */
    synchronized List<Note> search(String q, String folder, int limit) {
        String like = "%" + likeEscape(q.trim()) + "%";
        String where = "deleted_at = 0 AND (title LIKE ? ESCAPE '\\' OR body LIKE ? ESCAPE '\\')";
        String[] args;
        if (folder != null) {
            where += " AND folder = ?";
            args = new String[]{like, like, folder};
        } else {
            args = new String[]{like, like};
        }
        return notes("SELECT " + COLS + " FROM notes WHERE " + where + " ORDER BY " + order(Prefs.SORT_UPDATED)
                + (limit > 0 ? " LIMIT " + limit : ""), args);
    }

    synchronized Note get(long id) {
        List<Note> l = notes("SELECT " + COLS + " FROM notes WHERE _id = ?", new String[]{String.valueOf(id)});
        return l.isEmpty() ? null : l.get(0);
    }

    synchronized Note byUid(String uid) {
        if (uid == null || uid.length() == 0) return null;
        List<Note> l = notes("SELECT " + COLS + " FROM notes WHERE uid = ?", new String[]{uid});
        return l.isEmpty() ? null : l.get(0);
    }

    /** הפתק ה-n (מ-1) לפי עדכון אחרון, מכל התיקיות: 1 = האחרון שנכתב או שונה. */
    synchronized Note byIndex(int n) {
        if (n < 1) return null;
        List<Note> l = notes("SELECT " + COLS + " FROM notes WHERE deleted_at = 0 ORDER BY updated DESC LIMIT 1 OFFSET " + (n - 1), null);
        return l.isEmpty() ? null : l.get(0);
    }

    private int count(String sql, String[] args) {
        Cursor c = db().rawQuery(sql, args);
        try {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } finally {
            c.close();
        }
    }

    synchronized int activeCount() {
        return count("SELECT count(*) FROM notes WHERE deleted_at = 0", null);
    }

    synchronized int trashCount() {
        return count("SELECT count(*) FROM notes WHERE deleted_at > 0", null)
                + count("SELECT count(*) FROM folders WHERE deleted_at > 0", null);
    }

    /** כל הפתקים עם גוף מלא (לגיבוי). */
    synchronized List<Note> all(boolean withTrash) {
        return notes("SELECT " + COLS + " FROM notes" + (withTrash ? "" : " WHERE deleted_at = 0") + " ORDER BY created", null);
    }

    /** פתקים עם תזכורת עתידית או שעוד לא הוצגה (לתזמון מחדש). */
    synchronized List<Note> withReminders() {
        return notes("SELECT " + LIST_COLS + " FROM notes WHERE remind_at > 0 AND deleted_at = 0", null);
    }

    // ---------- כתיבה ----------

    private static ContentValues values(Note n) {
        ContentValues v = new ContentValues();
        v.put("uid", n.uid);
        v.put("folder", n.folder == null ? "" : n.folder);
        v.put("title", n.title == null ? "" : n.title);
        v.put("body", n.body == null ? "" : n.body);
        v.put("created", n.created);
        v.put("updated", n.updated);
        v.put("pinned", n.pinned ? 1 : 0);
        v.put("color", n.color);
        v.put("remind_at", n.remindAt);
        v.put("deleted_at", n.deletedAt);
        v.put("source", n.source == null ? "user" : n.source);
        int[] ck = Checklist.count(n.body);
        v.put("chk_done", ck[0]);
        v.put("chk_total", ck[1]);
        return v;
    }

    private static void check(Note n) throws Limits.Exceeded {
        if (n.body != null && n.body.length() > Limits.MAX_CHARS) throw new Limits.Exceeded(Limits.tooLong());
        if (n.title != null && n.title.length() > Limits.MAX_TITLE) n.title = n.title.substring(0, Limits.MAX_TITLE);
    }

    /**
     * שמירת פתק מלא (מהעורך או מהחיבור). פתק חדש (id = 0 ו-uid לא קיים) נוצר; קיים מתעדכן.
     * זמן העדכון משתנה רק אם הכותרת או הגוף השתנו (הצמדה והעברה לא משנות אותו).
     */
    synchronized Note save(Note n) throws Limits.Exceeded {
        check(n);
        long now = System.currentTimeMillis();
        Note old = n.id > 0 ? get(n.id) : byUid(n.uid);
        if (old == null) {
            if (activeCount() >= Limits.MAX_NOTES) throw new Limits.Exceeded(Limits.tooMany());
            if (n.uid == null || n.uid.length() == 0) n.uid = newUid();
            if (n.created == 0) n.created = now;
            if (n.updated == 0) n.updated = n.created;
            n.id = db().insertOrThrow("notes", null, values(n));
        } else {
            n.id = old.id;
            n.uid = old.uid;
            boolean changedText = !eq(old.title, n.title) || !eq(old.body, n.body);
            n.updated = changedText ? now : old.updated;
            if (n.created == 0) n.created = old.created;
            db().update("notes", values(n), "_id = ?", new String[]{String.valueOf(old.id)});
        }
        int[] ck = Checklist.count(n.body);
        n.checkDone = ck[0];
        n.checkTotal = ck[1];
        changed();
        return n;
    }

    private static boolean eq(String a, String b) {
        return (a == null ? "" : a).equals(b == null ? "" : b);
    }

    /** פתק חדש מטקסט (מהעוזר, משיתוף או מייבוא). */
    synchronized Note add(String title, String body, String folder, String source) throws Limits.Exceeded {
        Note n = new Note();
        n.title = title == null ? "" : title.trim();
        n.body = body == null ? "" : body;
        n.folder = folder == null ? "" : folder;
        n.source = source;
        return save(n);
    }

    private int set(String uid, ContentValues v) {
        int k = db().update("notes", v, "uid = ?", new String[]{uid});
        if (k > 0) changed();
        return k;
    }

    synchronized boolean setPinned(String uid, boolean pinned) {
        ContentValues v = new ContentValues();
        v.put("pinned", pinned ? 1 : 0);
        return set(uid, v) > 0;
    }

    synchronized boolean setColor(String uid, int color) {
        ContentValues v = new ContentValues();
        v.put("color", color);
        return set(uid, v) > 0;
    }

    synchronized boolean setRemind(String uid, long at) {
        ContentValues v = new ContentValues();
        v.put("remind_at", at);
        return set(uid, v) > 0;
    }

    synchronized boolean move(String uid, String folder) {
        ContentValues v = new ContentValues();
        v.put("folder", folder == null ? "" : folder);
        return set(uid, v) > 0;
    }

    /** העברת כמה פתקים בעסקה אחת. */
    synchronized void moveMany(List<String> uids, String folder) {
        SQLiteDatabase d = db();
        d.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("folder", folder == null ? "" : folder);
            for (String u : uids) d.update("notes", v, "uid = ?", new String[]{u});
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        changed();
    }

    // ---------- סל מחזור ----------

    synchronized boolean trash(String uid) {
        ContentValues v = new ContentValues();
        v.put("deleted_at", System.currentTimeMillis());
        return db().update("notes", v, "uid = ? AND deleted_at = 0", new String[]{uid}) > 0 && notifyTrue();
    }

    synchronized void trashMany(List<String> uids) {
        SQLiteDatabase d = db();
        d.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("deleted_at", System.currentTimeMillis());
            for (String u : uids) d.update("notes", v, "uid = ? AND deleted_at = 0", new String[]{u});
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        changed();
    }

    private boolean notifyTrue() {
        changed();
        return true;
    }

    /** שחזור פתק מהסל. אם התיקייה שלו בסל - היא חוזרת (בלי שאר הפתקים שבה); אם נמחקה - הפתק עובר לשורש. */
    synchronized boolean restore(String uid) {
        Note n = byUid(uid);
        if (n == null || n.deletedAt == 0) return false;
        SQLiteDatabase d = db();
        d.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("deleted_at", 0);
            if (n.folder.length() > 0) {
                Folder f = folderByUid(n.folder, true);
                if (f == null) v.put("folder", "");
                else if (f.deletedAt > 0) {
                    ContentValues fv = new ContentValues();
                    fv.put("deleted_at", 0);
                    d.update("folders", fv, "uid = ?", new String[]{f.uid});
                }
            }
            d.update("notes", v, "uid = ?", new String[]{uid});
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        changed();
        return true;
    }

    /** מחיקה לצמיתות - רק מהסל. */
    synchronized boolean purge(String uid) {
        boolean ok = db().delete("notes", "uid = ? AND deleted_at > 0", new String[]{uid}) > 0;
        if (ok) changed();
        return ok;
    }

    /** תוכן הסל: תיקיות שנמחקו, ופתקים שנמחקו לבד (לא יחד עם התיקייה שלהם). החדש קודם. */
    synchronized List<Note> trashNotes() {
        return notes("SELECT " + LIST_COLS + " FROM notes n WHERE deleted_at > 0 AND NOT EXISTS "
                + "(SELECT 1 FROM folders f WHERE f.uid = n.folder AND f.deleted_at > 0 AND f.deleted_at = n.deleted_at) "
                + "ORDER BY deleted_at DESC", null);
    }

    synchronized List<Folder> trashFolders() {
        return folders("SELECT _id,uid,name,created,deleted_at,(SELECT count(*) FROM notes n WHERE n.folder = f.uid AND n.deleted_at = f.deleted_at) "
                + "FROM folders f WHERE deleted_at > 0 ORDER BY deleted_at DESC", null);
    }

    synchronized void emptyTrash() {
        SQLiteDatabase d = db();
        d.beginTransaction();
        try {
            d.delete("notes", "deleted_at > 0", null);
            d.delete("folders", "deleted_at > 0", null);
            d.execSQL("UPDATE notes SET folder = '' WHERE folder <> '' AND folder NOT IN (SELECT uid FROM folders)");
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        changed();
    }

    /** ניקוי אוטומטי של הסל: מה שנמחק לפני יותר מ-days ימים. days <= 0 - לא מנקים. */
    synchronized int purgeOld(int days) {
        if (days <= 0) return 0;
        String before = String.valueOf(System.currentTimeMillis() - days * 24L * 3600 * 1000);
        SQLiteDatabase d = db();
        int k;
        d.beginTransaction();
        try {
            k = d.delete("notes", "deleted_at > 0 AND deleted_at < ?", new String[]{before});
            k += d.delete("folders", "deleted_at > 0 AND deleted_at < ?", new String[]{before});
            d.execSQL("UPDATE notes SET folder = '' WHERE folder <> '' AND folder NOT IN (SELECT uid FROM folders)");
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        if (k > 0) changed();
        return k;
    }

    // ---------- תיקיות ----------

    private List<Folder> folders(String sql, String[] args) {
        List<Folder> out = new ArrayList<>();
        Cursor c = db().rawQuery(sql, args);
        try {
            while (c.moveToNext()) {
                Folder f = new Folder();
                f.id = c.getLong(0);
                f.uid = c.getString(1);
                f.name = c.getString(2);
                f.created = c.getLong(3);
                f.deletedAt = c.getLong(4);
                f.count = c.getInt(5);
                out.add(f);
            }
        } finally {
            c.close();
        }
        return out;
    }

    /** התיקיות הפעילות, לפי א-ב, עם מספר הפתקים בכל אחת. */
    synchronized List<Folder> folders() {
        return folders("SELECT _id,uid,name,created,deleted_at,(SELECT count(*) FROM notes n WHERE n.folder = f.uid AND n.deleted_at = 0) "
                + "FROM folders f WHERE deleted_at = 0 ORDER BY name COLLATE LOCALIZED", null);
    }

    synchronized List<Folder> allFolders() {
        return folders("SELECT _id,uid,name,created,deleted_at,0 FROM folders ORDER BY created", null);
    }

    synchronized Folder folderByUid(String uid, boolean withTrash) {
        if (uid == null || uid.length() == 0) return null;
        List<Folder> l = folders("SELECT _id,uid,name,created,deleted_at,0 FROM folders WHERE uid = ?"
                + (withTrash ? "" : " AND deleted_at = 0"), new String[]{uid});
        return l.isEmpty() ? null : l.get(0);
    }

    /** תיקייה פעילה לפי שם (בלי תלות ברווחים בקצוות). */
    synchronized Folder folderByName(String name) {
        if (name == null) return null;
        String n = name.trim();
        for (Folder f : folders()) if (f.name.trim().equals(n)) return f;
        return null;
    }

    synchronized Folder createFolder(String name) throws Limits.Exceeded {
        String n = name == null ? "" : name.trim();
        if (n.length() == 0) throw new Limits.Exceeded("שם התיקייה ריק");
        if (folderByName(n) != null) throw new Limits.Exceeded("כבר יש תיקייה בשם הזה");
        if (count("SELECT count(*) FROM folders WHERE deleted_at = 0", null) >= Limits.MAX_FOLDERS) {
            throw new Limits.Exceeded(Limits.tooManyFolders());
        }
        Folder f = new Folder();
        f.uid = newUid();
        f.name = n;
        f.created = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put("uid", f.uid);
        v.put("name", f.name);
        v.put("created", f.created);
        f.id = db().insertOrThrow("folders", null, v);
        changed();
        return f;
    }

    synchronized void renameFolder(String uid, String name) throws Limits.Exceeded {
        String n = name == null ? "" : name.trim();
        if (n.length() == 0) throw new Limits.Exceeded("שם התיקייה ריק");
        Folder other = folderByName(n);
        if (other != null && !other.uid.equals(uid)) throw new Limits.Exceeded("כבר יש תיקייה בשם הזה");
        ContentValues v = new ContentValues();
        v.put("name", n);
        db().update("folders", v, "uid = ?", new String[]{uid});
        changed();
    }

    /** תיקייה לסל, יחד עם כל הפתקים שבה (אותו זמן מחיקה - כך שהשחזור מחזיר את כולם יחד). */
    synchronized void trashFolder(String uid) {
        String t = String.valueOf(System.currentTimeMillis());
        SQLiteDatabase d = db();
        d.beginTransaction();
        try {
            d.execSQL("UPDATE folders SET deleted_at = ? WHERE uid = ? AND deleted_at = 0", new Object[]{t, uid});
            d.execSQL("UPDATE notes SET deleted_at = ? WHERE folder = ? AND deleted_at = 0", new Object[]{t, uid});
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        changed();
    }

    synchronized void restoreFolder(String uid) {
        Folder f = folderByUid(uid, true);
        if (f == null || f.deletedAt == 0) return;
        SQLiteDatabase d = db();
        d.beginTransaction();
        try {
            d.execSQL("UPDATE notes SET deleted_at = 0 WHERE folder = ? AND deleted_at = ?", new Object[]{uid, String.valueOf(f.deletedAt)});
            d.execSQL("UPDATE folders SET deleted_at = 0 WHERE uid = ?", new Object[]{uid});
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        changed();
    }

    /** מחיקת תיקייה מהסל לצמיתות, עם הפתקים שנמחקו יחד איתה. פתקים אחרים שהפנו אליה עוברים לשורש. */
    synchronized void purgeFolder(String uid) {
        Folder f = folderByUid(uid, true);
        if (f == null || f.deletedAt == 0) return;
        SQLiteDatabase d = db();
        d.beginTransaction();
        try {
            d.delete("notes", "folder = ? AND deleted_at = ?", new String[]{uid, String.valueOf(f.deletedAt)});
            d.delete("folders", "uid = ?", new String[]{uid});
            d.execSQL("UPDATE notes SET folder = '' WHERE folder = ?", new Object[]{uid});
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        changed();
    }

    // ---------- מיזוג (שחזור גיבוי וייבוא) ----------

    static final int MERGE_SKIPPED = 0, MERGE_ADDED = 1, MERGE_UPDATED = 2;

    /** מיזוג לפי uid: פתק חדש נוסף; קיים מתעדכן רק אם הנכנס חדש יותר. */
    synchronized int merge(Note n) {
        if (n.uid == null || n.uid.length() == 0) n.uid = newUid();
        if (n.body != null && n.body.length() > Limits.MAX_CHARS) n.body = n.body.substring(0, Limits.MAX_CHARS);
        if (n.title != null && n.title.length() > Limits.MAX_TITLE) n.title = n.title.substring(0, Limits.MAX_TITLE);
        if (n.created == 0) n.created = System.currentTimeMillis();
        if (n.updated == 0) n.updated = n.created;
        Note old = byUid(n.uid);
        if (old == null) {
            if (n.deletedAt == 0 && activeCount() >= Limits.MAX_NOTES) return MERGE_SKIPPED;
            n.id = db().insertOrThrow("notes", null, values(n));
            return MERGE_ADDED;
        }
        if (n.updated <= old.updated) return MERGE_SKIPPED;
        db().update("notes", values(n), "_id = ?", new String[]{String.valueOf(old.id)});
        return MERGE_UPDATED;
    }

    synchronized void mergeFolder(Folder f) {
        if (f.uid == null || f.uid.length() == 0) return;
        if (folderByUid(f.uid, true) != null) return;
        ContentValues v = new ContentValues();
        v.put("uid", f.uid);
        v.put("name", f.name == null || f.name.trim().length() == 0 ? "תיקייה" : f.name.trim());
        v.put("created", f.created == 0 ? System.currentTimeMillis() : f.created);
        v.put("deleted_at", f.deletedAt);
        db().insertOrThrow("folders", null, v);
    }

    /** סדרת פעולות בעסקה אחת (ייבוא גדול), עם הודעת שינוי אחת בסוף. */
    void batch(Runnable r) {
        synchronized (this) {
            SQLiteDatabase d = db();
            d.beginTransaction();
            try {
                r.run();
                d.setTransactionSuccessful();
            } finally {
                d.endTransaction();
            }
        }
        changed();
    }
}
