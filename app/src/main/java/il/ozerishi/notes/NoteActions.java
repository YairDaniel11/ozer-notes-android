package il.ozerishi.notes;

import android.content.Intent;

import java.util.List;

/** פעולות על פתק שמשותפות לרשימה ולעורך: כותרת, הצמדה, תיקייה, שיתוף ומחיקה. */
final class NoteActions {
    private NoteActions() {}

    interface FolderChosen {
        void onFolder(String uid);
    }

    /** הפתק עם הגוף המלא (ברשימה הגוף מקוצר). */
    static Note full(BaseActivity a, Note n) {
        Note f = NoteStore.get(a).byUid(n.uid);
        return f != null ? f : n;
    }

    /** תפריט הפריט ברשימה. */
    static void forList(final MainActivity a, final Note n, Actions x) {
        final NoteStore store = NoteStore.get(a);
        // הסדר מהמשתמש: מחיקה, העברה לתיקייה, הצמדה, שינוי כותרת, תזכורת, שיתוף (כולל SMS), העתקה; צבע בסוף.
        // פתיחה - באישור על הפתק.
        x.add("מחיקה", new Runnable() { @Override public void run() { delete(a, n, null); } });
        x.add("העברה לתיקייה", new Runnable() {
            @Override public void run() {
                chooseFolder(a, new FolderChosen() {
                    @Override public void onFolder(String uid) {
                        store.move(n.uid, uid);
                        a.toast("הועבר");
                    }
                });
            }
        });
        x.add(n.pinned ? "ביטול הצמדה" : "הצמדה לראש הרשימה", new Runnable() {
            @Override public void run() {
                store.setPinned(n.uid, !n.pinned);
                a.toast(n.pinned ? "ההצמדה בוטלה" : "הוצמד");
            }
        });
        x.add("שינוי כותרת", new Runnable() { @Override public void run() { rename(a, n, null); } });
        x.add(n.remindAt > 0 ? "תזכורת (" + Dates.when(n.remindAt) + ")" : "תזכורת", new Runnable() {
            @Override public void run() { remind(a, n, null); }
        });
        x.add("שיתוף", new Runnable() { @Override public void run() { shareMenu(a, full(a, n)); } });
        x.add("העתקה", new Runnable() { @Override public void run() { copy(a, full(a, n)); } });
        x.add("צבע", new Runnable() { @Override public void run() { color(a, n, null); } });
    }

    /** שיתוף: שליחה ב-SMS, או שיתוף לאפליקציה אחרת. */
    static void shareMenu(final BaseActivity a, final Note n) {
        a.ui.choose("שיתוף", new String[]{"שליחה ב-SMS", "שיתוף לאפליקציה אחרת"}, -1, new Ui.OnChoose() {
            @Override public void onChoose(int i) {
                if (i == 0) sms(a, n);
                else share(a, n);
            }
        });
    }

    static void color(final BaseActivity a, final Note n, final Runnable after) {
        a.ui.choose("צבע לפתק", Colors.NAMES, n.color, new Ui.OnChoose() {
            @Override public void onChoose(int i) {
                NoteStore.get(a).setColor(n.uid, i);
                n.color = i;
                a.toast(i == 0 ? "הצבע הוסר" : "צבע: " + Colors.NAMES[i]);
                if (after != null) after.run();
            }
        });
    }

    static void remind(final BaseActivity a, final Note n, final Runnable after) {
        ReminderPicker.show(a, n.remindAt, new ReminderPicker.OnTime() {
            @Override public void onTime(long at) {
                Reminders.set(a, n.uid, at);
                n.remindAt = at;
                if (at > 0) {
                    a.askNotifications();
                    a.toast("תזכורת: " + Dates.full(at));
                } else {
                    a.toast("התזכורת בוטלה");
                }
                if (after != null) after.run();
            }
        });
    }

    static void copy(BaseActivity a, Note n) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        cm.setPrimaryClip(android.content.ClipData.newPlainText(n.displayTitle(), n.fullText()));
        a.toast("הועתק");
    }

    /** הטקסט שבלוח, או null אם אין (כמו ב-PasteEditText של שליחה קלה; ClipboardManager קיים מ-API 11). */
    static CharSequence clipText(android.content.Context c) {
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) c.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            if (cm == null) return null;
            android.content.ClipData cd = cm.getPrimaryClip();
            if (cd == null) return null;
            for (int i = 0; i < cd.getItemCount(); i++) {
                android.content.ClipData.Item it = cd.getItemAt(i);
                if (it.getText() != null) return it.getText();
                if (it.getUri() == null) {
                    CharSequence s = it.coerceToText(c);
                    if (s != null && s.length() > 0) return s;
                }
            }
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    /** שליחה ב-SMS: אפליקציית ההודעות נפתחת עם הטקסט, ובוחרים בה את הנמען (בלי הרשאת SMS). */
    static void sms(BaseActivity a, Note n) {
        Intent i = new Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:"));
        i.putExtra("sms_body", n.fullText());
        try {
            a.startActivity(i);
        } catch (Throwable t) {
            a.toast("אין אפליקציית הודעות");
        }
    }

    static void rename(final BaseActivity a, final Note n, final Runnable after) {
        a.ui.input("כותרת הפתק", n.title, new Ui.OnText() {
            @Override public void onText(String t) {
                Note f = full(a, n);
                f.title = t;
                try {
                    NoteStore.get(a).save(f);
                    n.title = t;
                    if (after != null) after.run();
                } catch (Limits.Exceeded e) {
                    a.ui.message("שינוי כותרת", e.getMessage());
                }
            }
        });
    }

    static void share(BaseActivity a, Note n) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, n.fullText());
        if (n.title != null && n.title.trim().length() > 0) i.putExtra(Intent.EXTRA_SUBJECT, n.title.trim());
        try {
            a.startActivity(Intent.createChooser(i, "שיתוף הפתק"));
        } catch (Throwable t) {
            a.toast("אין אפליקציה לשיתוף");
        }
    }

    static void delete(final BaseActivity a, final Note n, final Runnable after) {
        a.ui.danger("מחיקת פתק", "\"" + n.displayTitle() + "\" יועבר לסל המחזור. אפשר לשחזר משם.", "מחיקה", new Runnable() {
            @Override public void run() {
                NoteStore.get(a).trash(n.uid);
                Reminders.cancel(a, n.uid);
                a.toast("הועבר לסל");
                if (after != null) after.run();
            }
        });
    }

    /** בחירת תיקייה (או השורש, או תיקייה חדשה). */
    static void chooseFolder(final BaseActivity a, final FolderChosen cb) {
        final List<Folder> fs = NoteStore.get(a).folders();
        String[] items = new String[fs.size() + 2];
        items[0] = "בלי תיקייה (ראשי)";
        for (int i = 0; i < fs.size(); i++) items[i + 1] = fs.get(i).name;
        items[items.length - 1] = "+ תיקייה חדשה";
        a.ui.choose("העברה לתיקייה", items, -1, new Ui.OnChoose() {
            @Override public void onChoose(int i) {
                if (i == 0) cb.onFolder("");
                else if (i <= fs.size()) cb.onFolder(fs.get(i - 1).uid);
                else newFolder(a, cb);
            }
        });
    }

    static void newFolder(final BaseActivity a, final FolderChosen then) {
        a.ui.input("שם התיקייה", "", new Ui.OnText() {
            @Override public void onText(String name) {
                if (name.length() == 0) {
                    a.toast("לא הוקלד שם. התיקייה לא נוצרה");
                    return;
                }
                try {
                    Folder f = NoteStore.get(a).createFolder(name);
                    if (then != null) then.onFolder(f.uid);
                } catch (Limits.Exceeded e) {
                    a.ui.message("תיקייה חדשה", e.getMessage());
                }
            }
        });
    }
}
