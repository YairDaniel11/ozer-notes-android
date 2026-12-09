package il.ozerishi.notes;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ממשק החיבור (Link) לעוזר אישי: content://il.ozerishi.notes.link, רק דרך ContentResolver.call.
 * מוגן בהרשאת signature בשם il.ozerishi.permission.LINK. המערכת לא אוכפת הרשאות על call(),
 * ולכן הבדיקה כאן, בכל קריאה. החוזה המלא: docs/link.md. api עולה רק כשמשהו נשבר.
 */
public final class LinkProvider extends ContentProvider {
    static final int API = 1;
    static final String PERMISSION = "il.ozerishi.permission.LINK";
    static final String OPEN_ACTIVITY = "il.ozerishi.notes.OpenNote";

    @Override public boolean onCreate() {
        return true;
    }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        Context c = getContext();
        if (c == null) return error("unavailable");
        if (c.checkCallingOrSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            throw new SecurityException("נדרשת ההרשאה " + PERMISSION);
        }
        Files.initLog(c);
        Bundle in = extras == null ? new Bundle() : extras;
        try {
            return handle(c, method == null ? "" : method, arg, in);
        } catch (Limits.Exceeded e) {
            return error(e.getMessage());
        } catch (Throwable t) {
            Files.log("Link " + method + ": " + t);
            return error("שגיאה בפנקס: " + t.getMessage());
        }
    }

    // ---------- תשובות ----------

    static Bundle ok() {
        Bundle b = new Bundle();
        b.putBoolean("ok", true);
        b.putInt("api", API);
        return b;
    }

    static Bundle error(String msg) {
        Bundle b = new Bundle();
        b.putBoolean("ok", false);
        b.putInt("api", API);
        b.putString("error", msg);
        return b;
    }

    // ---------- פעולות ----------

    private static String str(Bundle in, String k) {
        Object v = in.get(k);
        return v == null ? null : String.valueOf(v);
    }

    private static int num(Bundle in, String k, int def) {
        Object v = in.get(k);
        if (v instanceof Number) return ((Number) v).intValue();
        if (v instanceof String) {
            try {
                return Integer.parseInt(((String) v).trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return def;
    }

    /** הפתק לפי uid (ב-extras או ב-arg) או לפי index (1 = האחרון שנכתב או שונה). */
    private static Note target(NoteStore s, String arg, Bundle in) {
        String uid = str(in, "uid");
        if (uid == null && arg != null && arg.length() > 0 && !in.containsKey("index")) uid = arg;
        if (uid != null) return s.byUid(uid);
        int idx = num(in, "index", 0);
        return idx > 0 ? s.byIndex(idx) : null;
    }

    /** שם תיקייה -> uid ("" = ראשי). create = ליצור אם אין. null = לא נמצאה. */
    private static String folderUid(NoteStore s, String name, boolean create) throws Limits.Exceeded {
        if (name == null || name.trim().length() == 0) return "";
        Folder f = s.folderByName(name);
        if (f == null) f = s.folderByUid(name, false);
        if (f == null && create) f = s.createFolder(name);
        return f == null ? null : f.uid;
    }

    private static Bundle handle(Context c, String method, String arg, Bundle in) throws Limits.Exceeded {
        NoteStore s = NoteStore.get(c);
        switch (method) {
            case "info": {
                Bundle b = ok();
                int n = s.activeCount();
                b.putString("version", Updater.current(c));
                b.putInt("count", n);
                b.putInt("trash", s.trashCount());
                b.putInt("folders", s.folders().size());
                b.putString("summary", n == 0 ? "אין פתקים" : n == 1 ? "פתק אחד" : n + " פתקים");
                return b;
            }
            case "count": {
                Bundle b = ok();
                if (in.containsKey("folder")) {
                    String fu = folderUid(s, str(in, "folder"), false);
                    if (fu == null) return error("אין תיקייה בשם הזה");
                    b.putInt("count", s.list(fu, Prefs.SORT_UPDATED, 0).size());
                } else {
                    b.putInt("count", s.activeCount());
                }
                b.putInt("trash", s.trashCount());
                return b;
            }
            case "list": {
                int limit = Math.max(1, Math.min(200, num(in, "limit", 20)));
                String fu = null;
                if (in.containsKey("folder")) {
                    fu = folderUid(s, str(in, "folder"), false);
                    if (fu == null) return error("אין תיקייה בשם הזה");
                }
                String q = str(in, "q");
                List<Note> notes = q != null && q.trim().length() > 0
                        ? s.search(q, fu, limit)
                        : s.list(fu, Prefs.SORT_UPDATED, limit);
                if (q == null || q.trim().length() == 0) {
                    // לפי עדכון אחרון בלבד (בלי קדימות למוצמדים), כדי שיתאים ל-index של get
                    java.util.Collections.sort(notes, new java.util.Comparator<Note>() {
                        @Override public int compare(Note a, Note b) {
                            return a.updated == b.updated ? 0 : a.updated > b.updated ? -1 : 1;
                        }
                    });
                }
                Map<String, String> names = folderNames(s);
                List<String> items = new ArrayList<>();
                for (Note n : notes) items.add(noteJson(n, names, false));
                Bundle b = ok();
                b.putInt("count", notes.size());
                b.putString("json", Json.array(items));
                return b;
            }
            case "get": {
                Note n = target(s, arg, in);
                if (n == null || n.deletedAt > 0) return error("הפתק לא נמצא");
                return noteBundle(n, folderNames(s));
            }
            case "add": {
                String text = str(in, "text");
                if (text == null && arg != null) text = arg;
                String title = str(in, "title");
                if ((text == null || text.trim().length() == 0) && (title == null || title.trim().length() == 0)) {
                    return error("חסר טקסט לפתק");
                }
                String fu = folderUid(s, str(in, "folder"), true);
                Note n = s.add(title, text == null ? "" : text, fu, "ozer");
                Bundle b = ok();
                b.putString("uid", n.uid);
                b.putString("title", n.displayTitle());
                return b;
            }
            case "append":
            case "update": {
                Note n = target(s, arg, in);
                if (n == null || n.deletedAt > 0) return error("הפתק לא נמצא");
                String text = str(in, "text");
                if (text == null) return error("חסר טקסט");
                if (method.equals("append")) {
                    String body = n.body == null ? "" : n.body;
                    n.body = body.length() == 0 ? text : body + (body.endsWith("\n") ? "" : "\n") + text;
                } else {
                    n.body = text;
                    if (in.containsKey("title")) n.title = str(in, "title");
                }
                n = s.save(n);
                Bundle b = ok();
                b.putString("uid", n.uid);
                b.putString("title", n.displayTitle());
                b.putInt("length", n.body.length());
                return b;
            }
            case "delete": {
                Note n = target(s, arg, in);
                if (n == null || n.deletedAt > 0) return error("הפתק לא נמצא");
                s.trash(n.uid);
                Reminders.cancel(c, n.uid);
                Bundle b = ok();
                b.putString("uid", n.uid);
                b.putString("title", n.displayTitle());
                return b;
            }
            case "restore": {
                Note n = target(s, arg, in);
                if (n == null) return error("הפתק לא נמצא");
                if (n.deletedAt == 0) return error("הפתק לא בסל המחזור");
                s.restore(n.uid);
                Bundle b = ok();
                b.putString("uid", n.uid);
                b.putString("title", n.displayTitle());
                return b;
            }
            case "folders": {
                List<String> items = new ArrayList<>();
                for (Folder f : s.folders()) {
                    items.add(new Json.Obj().put("uid", f.uid).put("name", f.name).put("count", f.count).toString());
                }
                Bundle b = ok();
                b.putInt("count", items.size());
                b.putString("json", Json.array(items));
                return b;
            }
            case "open": {
                Note n = null;
                if (str(in, "uid") != null || in.containsKey("index") || (arg != null && arg.length() > 0)) {
                    n = target(s, arg, in);
                    if (n == null || n.deletedAt > 0) return error("הפתק לא נמצא");
                }
                Bundle b = ok();
                b.putString("package", c.getPackageName());
                b.putString("activity", OPEN_ACTIVITY);
                if (n != null) b.putString("uid", n.uid);
                boolean opened = false;
                // עד אנדרואיד 9 אפשר לפתוח מסך מהרקע; מאנדרואיד 10 - העוזר פותח בעצמו את activity עם uid
                if (Build.VERSION.SDK_INT < 29) {
                    try {
                        Intent i = new Intent().setClassName(c.getPackageName(), OPEN_ACTIVITY)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                        if (n != null) i.putExtra("uid", n.uid);
                        c.startActivity(i);
                        opened = true;
                    } catch (Throwable t) {
                        Files.log("Link open: " + t);
                    }
                }
                b.putBoolean("opened", opened);
                return b;
            }
            default:
                return error("unsupported");
        }
    }

    private static Map<String, String> folderNames(NoteStore s) {
        Map<String, String> m = new HashMap<>();
        for (Folder f : s.folders()) m.put(f.uid, f.name);
        return m;
    }

    /** פתק ב-JSON לרשימה: preview = עד 300 תווים ראשונים של הגוף. */
    static String noteJson(Note n, Map<String, String> folders, boolean full) {
        String body = n.body == null ? "" : n.body;
        Json.Obj o = new Json.Obj().put("uid", n.uid).put("title", n.title).put("display", n.displayTitle());
        if (full) o.put("text", body);
        else o.put("preview", body.length() > Note.PREVIEW ? body.substring(0, Note.PREVIEW) : body);
        String fname = folders.get(n.folder);
        return o.put("folder", fname == null ? "" : fname).put("folder_uid", fname == null ? "" : n.folder)
                .put("created", n.created).put("updated", n.updated).put("pinned", n.pinned).put("color", n.color)
                .put("remind_at", n.remindAt).put("checked", n.checkDone).put("items", n.checkTotal)
                .put("source", n.source).toString();
    }

    private static Bundle noteBundle(Note n, Map<String, String> folders) {
        Bundle b = ok();
        String fname = folders.get(n.folder);
        b.putString("uid", n.uid);
        b.putString("title", n.title);
        b.putString("display", n.displayTitle());
        b.putString("text", n.body);
        b.putString("folder", fname == null ? "" : fname);
        b.putLong("created", n.created);
        b.putLong("updated", n.updated);
        b.putBoolean("pinned", n.pinned);
        b.putLong("remind_at", n.remindAt);
        b.putInt("checked", n.checkDone);
        b.putInt("items", n.checkTotal);
        b.putString("json", noteJson(n, folders, true));
        return b;
    }

    // ---------- query/insert וכו': לא בשימוש (רק call) ----------

    @Override public Cursor query(Uri uri, String[] p, String sel, String[] args, String sort) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues v) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
