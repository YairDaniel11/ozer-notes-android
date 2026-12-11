package il.ozerishi.notes;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * ביטול שינוי אחרון בעורך. כל "רצף הקלדה" (שינויים בלי הפסקה של שנייה וחצי) הוא צעד אחד.
 * ההיסטוריה נשמרת לכל פתק בקובץ (files/undo/uid.json), כך שאפשר לבטל גם אחרי שמירה ויציאה.
 * הקובץ תקף רק אם הפתק לא השתנה מאז ממקום אחר (העוזר, שחזור גיבוי).
 */
final class Undo {
    static final int MAX = 25;
    static final long GAP_MS = 1500;

    static final class Step {
        String title, body;
        int cursor;

        Step(String t, String b, int c) {
            title = t == null ? "" : t;
            body = b == null ? "" : b;
            cursor = c;
        }
    }

    final List<Step> steps = new ArrayList<>();
    private long lastEdit;

    /** לפני שינוי: אם מתחיל רצף חדש - שומרים את המצב שלפניו. */
    void beforeChange(String title, String body, int cursor, long now) {
        if (now - lastEdit > GAP_MS) push(new Step(title, body, cursor));
        lastEdit = now;
    }

    /** שינוי שלא מהקלדה (רשימת סימון, הכתבה) - תמיד צעד נפרד. */
    void breakRun() {
        lastEdit = 0;
    }

    void push(Step s) {
        if (!steps.isEmpty()) {
            Step top = steps.get(steps.size() - 1);
            if (top.title.equals(s.title) && top.body.equals(s.body)) return;
        }
        steps.add(s);
        while (steps.size() > MAX) steps.remove(0);
    }

    boolean canUndo() {
        return !steps.isEmpty();
    }

    Step pop() {
        lastEdit = 0;
        return steps.isEmpty() ? null : steps.remove(steps.size() - 1);
    }

    // ---------- שמירה לקובץ ----------

    static String toJson(List<Step> steps, String title, String body) {
        List<String> items = new ArrayList<>();
        for (Step s : steps) items.add(new Json.Obj().put("t", s.title).put("b", s.body).put("c", s.cursor).toString());
        return new Json.Obj().put("title", title).put("body", body).raw("steps", Json.array(items)).toString();
    }

    /** קריאה: רק אם הפתק עדיין בדיוק כמו בזמן השמירה. */
    static List<Step> fromJson(String json, String title, String body) {
        List<Step> out = new ArrayList<>();
        try {
            Map<String, Object> m = Json.obj(Json.parse(json));
            if (!Json.str(m, "title", "").equals(title == null ? "" : title) || !Json.str(m, "body", "").equals(body == null ? "" : body)) return out;
            for (Object o : Json.list(m.get("steps"))) {
                Map<String, Object> s = Json.obj(o);
                out.add(new Step(Json.str(s, "t", ""), Json.str(s, "b", ""), (int) Json.lng(s, "c", 0)));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static File file(Context c, String uid) {
        return new File(new File(c.getFilesDir(), "undo"), uid.replaceAll("[^A-Za-z0-9_-]", "_") + ".json");
    }

    void save(Context c, String uid, String title, String body) {
        if (uid == null) return;
        File f = file(c, uid);
        try {
            if (steps.isEmpty()) {
                f.delete();
                return;
            }
            f.getParentFile().mkdirs();
            Files.writeAtomic(f, toJson(steps, title, body));
        } catch (Throwable t) {
            Files.log("undo save: " + t);
        }
    }

    void load(Context c, String uid, String title, String body) {
        steps.clear();
        if (uid == null) return;
        File f = file(c, uid);
        if (!f.isFile()) return;
        try {
            steps.addAll(fromJson(Files.readUtf8(f), title, body));
        } catch (Throwable ignored) {
        }
    }
}
