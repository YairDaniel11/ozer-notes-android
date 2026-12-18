package il.ozerishi.notes;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** הגדרות: שורות שעוברים ביניהן בחצים, ואישור משנה את הערך. */
public final class SettingsActivity extends BaseActivity {
    /** בחירת קובץ גיבוי בבוחר הקבצים של המערכת. */
    private static final int REQ_RESTORE_FILE = 10;
    private LinearLayout list;
    private int focusIndex;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // אחרי שינוי עיצוב המסך נבנה מחדש (recreate): המיקוד חוזר לאותה שורה ולא קופץ לראש
        if (b != null) focusIndex = b.getInt("focusIndex");
        ScrollView sv = new ScrollView(this);
        list = ui.column();
        list.setPadding(0, 0, 0, ui.dp(12));
        sv.addView(list);
        setScreen("הגדרות", sv);
        softkeys.set("", "שינוי", "חזרה");
        build();
    }

    @Override protected void onResume() {
        super.onResume();
        build();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("focusIndex", focusIndex);
    }

    @Override void onSoftLeft() {
    }

    interface Pick {
        void onPick(int i);
    }

    private TextView section(String s) {
        TextView t = ui.section(s);
        list.addView(t);
        return t;
    }

    /** שורה עם תווית וערך; לחיצה מפעילה את הפעולה. */
    private View row(String label, String value, final Runnable action) {
        final LinearLayout r = ui.column();
        r.setFocusable(true);
        r.setClickable(true);
        r.setBackgroundDrawable(ui.ghost(14));
        r.setPadding(ui.dp(18), ui.dp(10), ui.dp(18), ui.dp(10));
        r.setMinimumHeight(ui.dp(52));
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(ui.text(label, 16, ui.onSurface, false));
        if (value != null && value.length() > 0) r.addView(ui.text(value, 13, ui.primary, false));
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                focusIndex = list.indexOfChild(r);
                action.run();
            }
        });
        LinearLayout.LayoutParams p = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(ui.dp(6), 0, ui.dp(6), 0);
        list.addView(r, p);
        return r;
    }

    private void choice(final String label, final String[] names, final int current, final Pick pick) {
        row(label, names[Math.max(0, Math.min(names.length - 1, current))], new Runnable() {
            @Override public void run() {
                ui.choose(label, names, current, new Ui.OnChoose() {
                    @Override public void onChoose(int i) {
                        pick.onPick(i);
                        build();
                    }
                });
            }
        });
    }

    private void toggle(String label, boolean on, final Pick pick) {
        row(label, on ? "פועל" : "כבוי", new Runnable() {
            @Override public void run() {
                pick.onPick(0);
                build();
            }
        });
    }

    private void restyle() {
        BaseActivity.styleVersion++;
        recreate();
    }

    /** בונה את הרשימה מחדש (אחרי כל שינוי), ושומר על המיקוד באותה שורה. */
    void build() {
        list.removeAllViews();

        section("תצוגה");
        choice("גודל הטקסט בממשק", Prefs.SIZE_NAMES, Prefs.textSize(this), new Pick() {
            @Override public void onPick(int i) { Prefs.setTextSize(SettingsActivity.this, i); restyle(); }
        });
        choice("גודל הטקסט בעורך", Prefs.SIZE_NAMES, Prefs.editorSize(this), new Pick() {
            @Override public void onPick(int i) { Prefs.setEditorSize(SettingsActivity.this, i); }
        });
        choice("ערכת צבע", Ui.PALETTE_NAMES, Prefs.palette(this), new Pick() {
            @Override public void onPick(int i) { Prefs.setPalette(SettingsActivity.this, i); restyle(); }
        });
        choice("בהיר או כהה", Prefs.MODE_NAMES, Prefs.mode(this), new Pick() {
            @Override public void onPick(int i) { Prefs.setMode(SettingsActivity.this, i); restyle(); }
        });
        choice("מיון הפתקים", Prefs.SORT_NAMES, Prefs.sort(this), new Pick() {
            @Override public void onPick(int i) { Prefs.setSort(SettingsActivity.this, i); }
        });
        toggle("מספרים ליד הפריטים (קפיצה במקשי 1-9)", Prefs.numbers(this), new Pick() {
            @Override public void onPick(int i) { Prefs.setNumbers(SettingsActivity.this, !Prefs.numbers(SettingsActivity.this)); }
        });
        toggle("תאריך עברי", Prefs.hebDate(this), new Pick() {
            @Override public void onPick(int i) { Prefs.setHebDate(SettingsActivity.this, !Prefs.hebDate(SettingsActivity.this)); }
        });

        section("עריכה");
        choice("מקש חזרה בעורך", new String[]{"שמירה אוטומטית", "לשאול אם לשמור"}, Prefs.askOnExit(this) ? 1 : 0, new Pick() {
            @Override public void onPick(int i) { Prefs.setAskOnExit(SettingsActivity.this, i == 1); }
        });
        choice("פתקים בסל המחזור נמחקים אחרי", Prefs.TRASH_NAMES, Prefs.trashKeep(this), new Pick() {
            @Override public void onPick(int i) { Prefs.setTrashKeep(SettingsActivity.this, i); }
        });

        addMoreSections();

        section("כללי");
        row("עדכון גרסה", "הגרסה המותקנת: " + Updater.current(this), new Runnable() {
            @Override public void run() { Updater.manualCheck(SettingsActivity.this, ui); }
        });
        toggle("בדיקת עדכונים אוטומטית (כשיש רשת)", Prefs.autoUpdate(this), new Pick() {
            @Override public void onPick(int i) { Prefs.setAutoUpdate(SettingsActivity.this, !Prefs.autoUpdate(SettingsActivity.this)); }
        });
        row("אודות", null, new Runnable() {
            @Override public void run() { about(); }
        });

        View f = focusIndex > 0 && focusIndex < list.getChildCount() ? list.getChildAt(focusIndex) : null;
        if (f == null || !f.isFocusable()) {
            for (int i = 0; i < list.getChildCount(); i++) {
                if (list.getChildAt(i).isFocusable()) {
                    f = list.getChildAt(i);
                    break;
                }
            }
        }
        if (f != null) f.requestFocus();
    }

    /** מקטעים שנוספים בשלבים הבאים (גיבוי, ייבוא, האפליקציה המקורית). */
    private void addMoreSections() {
        section("גיבוי וייצוא");
        final java.io.File bf = Backup.file(this);
        long last = Prefs.lastBackup(this);
        row("גיבוי עכשיו", (last > 0 ? "אחרון: " + Dates.full(last) + "\n" : "") + bf.getAbsolutePath(), new Runnable() {
            @Override public void run() {
                withStorage(new Runnable() {
                    @Override public void run() {
                        try {
                            java.io.File f = Backup.write(SettingsActivity.this);
                            ui.message("גיבוי", "הגיבוי נשמר:\n" + f.getAbsolutePath());
                        } catch (Throwable t) {
                            ui.message("גיבוי", "הגיבוי נכשל: " + t.getMessage());
                        }
                        build();
                    }
                });
            }
        });
        row("שחזור מגיבוי", "מיזוג לפי פתק: הגרסה המעודכנת יותר נשמרת, ושום דבר לא נמחק", new Runnable() {
            @Override public void run() {
                withStorage(new Runnable() {
                    @Override public void run() { restore(); }
                });
            }
        });
        row("שחזור מקובץ אחר", "בחירת קובץ גיבוי, למשל מ-Documents/Ozer אחרי התקנה מחדש", new Runnable() {
            @Override public void run() {
                if (!SharedBackup.pick(SettingsActivity.this, REQ_RESTORE_FILE)) ui.message("שחזור", "אין במכשיר אפליקציה לבחירת קבצים.");
            }
        });
        row("ייצוא לקובץ טקסט", Backup.exportFile(this).getAbsolutePath(), new Runnable() {
            @Override public void run() {
                withStorage(new Runnable() {
                    @Override public void run() {
                        try {
                            java.io.File f = Backup.exportTxt(SettingsActivity.this);
                            ui.message("ייצוא", "הפתקים נשמרו בקובץ:\n" + f.getAbsolutePath());
                        } catch (Throwable t) {
                            ui.message("ייצוא", "הייצוא נכשל: " + t.getMessage());
                        }
                    }
                });
            }
        });
        toggle("גיבוי אוטומטי פעם בשבוע", Prefs.autoBackup(this), new Pick() {
            @Override public void onPick(int i) { Prefs.setAutoBackup(SettingsActivity.this, !Prefs.autoBackup(SettingsActivity.this)); }
        });
        moreSections();
    }

    /** מקטעים של השלבים הבאים (ייבוא, האפליקציה המקורית). */
    private void moreSections() {
        section("ייבוא");
        row("ייבוא הפתקים של עוזר אישי", "מהקובץ Ozer/notes.txt (בלי כפילויות; הקובץ לא משתנה)", new Runnable() {
            @Override public void run() {
                withStorage(new Runnable() {
                    @Override public void run() {
                        int[] r = OzerImport.run(SettingsActivity.this);
                        Prefs.setOzerImported(SettingsActivity.this, true);
                        if (r[0] < 0) ui.message("ייבוא מהעוזר", "לא נמצא הקובץ Ozer/notes.txt של עוזר אישי.");
                        else ui.message("ייבוא מהעוזר", "נוספו " + r[0] + " פתקים" + (r[1] > 0 ? " (" + r[1] + " כבר היו)" : "") + ".");
                    }
                });
            }
        });
        rootSections();
    }

    /** מקטע האפליקציה המקורית (root). */
    private void rootSections() {
        final boolean installed = StockImport.installed(this);
        final boolean su = StockImport.hasSu();
        section("האפליקציה המקורית");
        if (installed && su) {
            row("ייבוא הפתקים מהאפליקציה המקורית", "דורש root. בלי כפילויות; המקורית לא משתנה", new Runnable() {
                @Override public void run() { importStock(true); }
            });
        }
        row("ייבוא מקובץ Notes.db", "קובץ שהועבר לתיקייה Ozer (בלי root)", new Runnable() {
            @Override public void run() {
                withStorage(new Runnable() {
                    @Override public void run() { importStock(false); }
                });
            }
        });
        if (installed && su) {
            final boolean on = StockImport.enabled(this);
            row(on ? "השבתת האפליקציה המקורית" : "הפעלת האפליקציה המקורית",
                    on ? "מסתיר אותה מהמסך (אפשר להחזיר כאן); הפתקים שלה נשארים" : "כרגע מושבתת", new Runnable() {
                @Override public void run() {
                    if (on) {
                        ui.danger("השבתה", "להשבית את אפליקציית הפתקים המקורית? אפשר להפעיל אותה מחדש מכאן.", "השבתה", new Runnable() {
                            @Override public void run() { setStock(false); }
                        });
                    } else {
                        setStock(true);
                    }
                }
            });
        }
        if (!su) {
            row("בלי root: איך מעבירים", "הוראות למחשב (adb)", new Runnable() {
                @Override public void run() { ui.message("העברה בלי root", ADB_HELP); }
            });
        }
    }

    static final String ADB_HELP = "במחשב, עם כבל ו-adb (ניפוי באגים ב-USB מופעל):\n\n"
            + "1. גיבוי האפליקציה המקורית (מאשרים במכשיר, בלי סיסמה):\n"
            + "adb backup -noapk -f notes.ab com.sprd.note\n\n"
            + "2. פתיחת הגיבוי (במחשב עם Linux/Git Bash):\n"
            + "( printf \"\\x1f\\x8b\\x08\\x00\\x00\\x00\\x00\\x00\" ; tail -c +25 notes.ab ) | tar xzf -\n\n"
            + "3. העתקת הקובץ לטלפון:\n"
            + "adb push apps/com.sprd.note/db/Notes.db /sdcard/Ozer/Notes.db\n\n"
            + "4. כאן: \"ייבוא מקובץ Notes.db\".\n\n"
            + "השבתת המקורית בלי root:\n"
            + "adb shell pm disable-user --user 0 com.sprd.note\n"
            + "(והחזרה: adb shell pm enable com.sprd.note)";

    private void importStock(final boolean withRoot) {
        toast("מייבא...");
        new Thread(new Runnable() {
            @Override public void run() {
                String msg;
                try {
                    java.io.File db;
                    if (withRoot) {
                        db = StockImport.copyWithRoot(SettingsActivity.this);
                        if (db == null) throw new Exception("לא הצלחתי להעתיק את הפתקים (אין הרשאת root, או שלא נמצאו)");
                    } else {
                        java.io.File f = StockImport.findFile(SettingsActivity.this);
                        if (f == null) throw new Exception("לא נמצא הקובץ Notes.db בתיקייה Ozer");
                        db = StockImport.copyFile(SettingsActivity.this, f);
                        if (db == null) throw new Exception("לא הצלחתי להעתיק את Notes.db");
                    }
                    int[] r = StockImport.importDb(SettingsActivity.this, db);
                    msg = "נוספו " + r[1] + " פתקים" + (r[0] > 0 ? " ו-" + r[0] + " תיקיות" : "")
                            + (r[2] > 0 ? " (" + r[2] + " כבר היו)" : "") + ".";
                } catch (Throwable t) {
                    msg = "הייבוא נכשל: " + t.getMessage();
                }
                final String m = msg;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (!isFinishing()) ui.message("ייבוא מהאפליקציה המקורית", m);
                    }
                });
            }
        }).start();
    }

    private void setStock(final boolean enable) {
        new Thread(new Runnable() {
            @Override public void run() {
                final boolean ok = StockImport.setStockEnabled(enable);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (isFinishing()) return;
                        toast(ok ? (enable ? "האפליקציה המקורית הופעלה" : "האפליקציה המקורית הושבתה") : "הפעולה נכשלה (אין הרשאת root?)");
                        build();
                    }
                });
            }
        }).start();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_RESTORE_FILE || res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            final String text = SharedBackup.readPicked(this, data.getData());
            Backup.Parsed p = Backup.parse(text); // בדיקה לפני השאלה
            ui.confirm("שחזור מקובץ", "בקובץ " + p.notes.size() + " פתקים. השחזור ממזג לפי פתק: הגרסה המעודכנת יותר נשמרת, ושום דבר לא נמחק.",
                    "שחזור", "ביטול", new Runnable() {
                @Override public void run() {
                    try {
                        int[] r = Backup.restoreText(SettingsActivity.this, text);
                        ui.message("שחזור", "נוספו " + r[0] + " פתקים, עודכנו " + r[1] + ", ללא שינוי " + r[2] + ".");
                    } catch (Throwable t) {
                        ui.message("שחזור", "השחזור נכשל, ושום דבר לא השתנה: " + t.getMessage());
                    }
                }
            }, null);
        } catch (Throwable t) {
            ui.message("שחזור", "השחזור נכשל, ושום דבר לא השתנה: " + t.getMessage());
        }
    }

    private void restore() {
        final java.io.File f = Backup.file(this);
        final java.io.File prev = Backup.prevFile(this);
        if (!f.isFile() && !prev.isFile()) {
            ui.message("שחזור", "לא נמצא קובץ גיבוי ב:\n" + f.getAbsolutePath()
                    + "\n\nאפשר לבחור קובץ ב\"שחזור מקובץ אחר\".");
            return;
        }
        java.util.List<String> names = new java.util.ArrayList<>();
        final java.util.List<java.io.File> files = new java.util.ArrayList<>();
        if (f.isFile()) {
            names.add("הגיבוי האחרון (" + Dates.full(f.lastModified()) + ")");
            files.add(f);
        }
        if (prev.isFile()) {
            names.add("הגיבוי שלפניו (" + Dates.full(prev.lastModified()) + ")");
            files.add(prev);
        }
        ui.choose("שחזור מגיבוי", names.toArray(new String[0]), -1, new Ui.OnChoose() {
            @Override public void onChoose(int i) {
                try {
                    int[] r = Backup.restore(SettingsActivity.this, files.get(i));
                    ui.message("שחזור", "נוספו " + r[0] + " פתקים, עודכנו " + r[1] + ", ללא שינוי " + r[2] + ".");
                } catch (Throwable t) {
                    ui.message("שחזור", "השחזור נכשל, ושום דבר לא השתנה: " + t.getMessage());
                }
            }
        });
    }

    private void about() {
        ui.message("פנקס " + Updater.current(this),
                "פנקס נועדה לרשום מהר ולמצוא בקלות: רשימות, משימות ורעיונות, עם תזכורות, ובנוחות מלאה במקשים.\n\n"
                        + "אפליקציית פתקים בעברית למכשירי מקשים (Qin 1S+ ודומיו) ולאנדרואיד חדש, מהמשפחה של \"עוזר אישי\".\n\n"
                        + "מקשים ברשימה: ✱ פתק חדש, # חיפוש, 1-9 קפיצה לפריט, 0 האחרון, אישור ארוך - פעולות, מחיקה - לסל.\n"
                        + "בעורך: אישור - שמירה, חזרה - מחיקת תו, ובתחילת השורה - שמירה ויציאה.\n\n"
                        + "עובדת לבד, בלי רשת ובלי העוזר. כשהעוזר מותקן - אפשר לרשום, לקרוא ולמחוק פתקים בקול.");
    }
}
