package il.ozerishi.notes;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * רשימת הפתקים והתיקיות. אותו מסך משמש לשורש, לתיקייה (EXTRA_FOLDER) ולסל המחזור (EXTRA_TRASH).
 * מקשים: חצים (עם מעבר מהסוף להתחלה), אישור = פתיחה, אישור ארוך = פעולות על הפריט, 1-9 = קפיצה לפריט
 * (ארוך = פתיחה), 0 = האחרון, ✱ = פתק חדש, # = חיפוש, מחיקה = לסל (עם אישור).
 */
public final class MainActivity extends BaseActivity {
    static final String EXTRA_FOLDER = "folder", EXTRA_TRASH = "trash";
    private static final int REQ_EDIT = 1;
    private static final int SEL_NONE = 0, SEL_ON = 1;

    private static final int T_NEW = 0, T_FOLDER = 1, T_NOTE = 2;

    static final class Row {
        int type;
        Note note;
        Folder folder;

        String key() {
            return type == T_NOTE ? note.uid : type == T_FOLDER ? "f:" + folder.uid : "new";
        }
    }

    NoteStore store;
    private String folder = "";
    private boolean trash;
    private ListView list;
    private TextView empty;
    /** "פתק חדש" בשורת הכותרת, משמאל. הפוקוס עליו בכניסה. */
    private TextView newButton;
    private boolean firstFocus = true;
    private final List<Row> rows = new ArrayList<>();
    private RowAdapter adapter;
    private String focusKey;
    private int selecting = SEL_NONE;
    private final Set<String> marked = new HashSet<>();

    private final Runnable onChange = new Runnable() {
        @Override public void run() {
            reload();
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = NoteStore.get(this);
        trash = getIntent().getBooleanExtra(EXTRA_TRASH, false);
        String f = getIntent().getStringExtra(EXTRA_FOLDER);
        folder = trash || f == null ? "" : f;

        LinearLayout content = ui.column();
        list = new ListView(this);
        list.setItemsCanFocus(false);
        list.setSelector(ui.ghost(14));
        list.setDrawSelectorOnTop(true);
        list.setDivider(new android.graphics.drawable.ColorDrawable(Ui.alpha(ui.outline, 0.35f)));
        list.setDividerHeight(1);
        list.setCacheColorHint(0);
        list.setPadding(ui.dp(4), ui.dp(2), ui.dp(4), ui.dp(2));
        list.setClipToPadding(false);
        adapter = new RowAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                open(pos);
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                itemMenu(pos);
                return true;
            }
        });
        // הודעת "ריק" מעל הרשימה (ולא בתחתית המסך, ליד סרגל המקשים)
        empty = ui.text("", trash ? 22 : 15, ui.onSurfaceVariant, false);
        empty.setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(12));
        empty.setVisibility(View.GONE);
        if (trash) {
            // סל ריק: כיתוב גדול, ממורכז, בחלק העליון של המסך
            empty.setGravity(android.view.Gravity.CENTER);
            empty.setPadding(ui.dp(18), ui.dp(40), ui.dp(18), ui.dp(12));
        }
        content.addView(empty);
        content.addView(list, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setScreen("פנקס", content);
        if (!trash) {
            newButton = ui.filled("+ פתק חדש");
            newButton.setFocusable(true);
            newButton.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { newNote(); }
            });
            newButton.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean has) { updateSoftkeys(); }
            });
            addTitleButton(newButton);
        }
        list.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) { updateSoftkeys(); }
        });

        if (b == null && !trash && folder.length() == 0) Startup.run(this);
    }

    @Override protected void onResume() {
        super.onResume();
        store.addListener(onChange);
        reload();
        if (firstFocus && newButton != null && newButton.getVisibility() == View.VISIBLE) newButton.requestFocus();
        else if (rows.isEmpty() && newButton != null && newButton.getVisibility() == View.VISIBLE) newButton.requestFocus();
        else list.requestFocus();
        firstFocus = false;
    }

    private boolean onNewButton() {
        return newButton != null && newButton.hasFocus();
    }

    @Override protected void onPause() {
        store.removeListener(onChange);
        super.onPause();
    }

    // ---------- טעינה ----------

    void reload() {
        String keep = focusKey;
        int oldPos = list.getSelectedItemPosition();
        if (keep == null && oldPos >= 0 && oldPos < rows.size()) keep = rows.get(oldPos).key();
        focusKey = null;

        rows.clear();
        if (trash) {
            for (Folder f : store.trashFolders()) rows.add(folderRow(f));
            for (Note n : store.trashNotes()) rows.add(noteRow(n));
        } else {
            if (folder.length() > 0 && store.folderByUid(folder, false) == null) {
                finish(); // התיקייה נמחקה
                return;
            }
            if (selecting == SEL_NONE && folder.length() == 0) for (Folder f : store.folders()) rows.add(folderRow(f));
            for (Note n : store.list(folder, Prefs.sort(this), 0)) rows.add(noteRow(n));
        }
        adapter.notifyDataSetChanged();

        int pos = -1;
        if (keep != null) {
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).key().equals(keep)) {
                    pos = i;
                    break;
                }
            }
        }
        if (pos < 0) pos = Math.max(0, Math.min(oldPos, rows.size() - 1));
        if (rows.size() > 0) list.setSelection(pos);

        empty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        if (trash) empty.setText("הסל ריק");
        else if (selecting != SEL_NONE) empty.setText("אין פתקים לסימון");
        else if (folder.length() > 0) empty.setText("התיקייה ריקה. ✱ - פתק חדש בתיקייה.");
        else empty.setText("אין עדיין פתקים. ✱ - פתק חדש, או אישור על \"+ פתק חדש\" למעלה.");
        if (newButton != null) {
            newButton.setVisibility(selecting == SEL_NONE ? View.VISIBLE : View.GONE);
            if (rows.isEmpty() && selecting == SEL_NONE && list.hasFocus()) newButton.requestFocus();
        }
        updateTitle();
        updateSoftkeys();
    }

    private Row folderRow(Folder f) {
        Row r = new Row();
        r.type = T_FOLDER;
        r.folder = f;
        return r;
    }

    private Row noteRow(Note n) {
        Row r = new Row();
        r.type = T_NOTE;
        r.note = n;
        return r;
    }

    private String folderName() {
        Folder f = store.folderByUid(folder, true);
        return f == null ? "" : f.name;
    }

    private void updateTitle() {
        int notes = 0;
        for (Row r : rows) if (r.type == T_NOTE) notes++;
        String t;
        if (trash) t = "סל המחזור";
        else if (selecting != SEL_NONE) t = "נבחרו: " + marked.size();
        else if (folder.length() > 0) t = folderName() + " (" + notes + ")";
        else t = "פנקס" + (notes > 0 ? " (" + notes + ")" : "");
        setTitleText(t);
    }

    private void updateSoftkeys() {
        if (softkeys == null) return;
        if (selecting != SEL_NONE) softkeys.set("פעולות", "סימון", "ביטול");
        else if (onNewButton()) softkeys.set("אפשרויות", "חדש", folder.length() > 0 ? "חזרה" : "יציאה");
        else if (trash) softkeys.set("אפשרויות", rows.isEmpty() ? "" : "פעולות", "חזרה");
        else softkeys.set("אפשרויות", "פתיחה", folder.length() > 0 ? "חזרה" : "יציאה");
    }

    private Row selectedRow() {
        int p = list.getSelectedItemPosition();
        return p >= 0 && p < rows.size() ? rows.get(p) : null;
    }

    // ---------- פעולות ----------

    private void open(int pos) {
        if (pos < 0 || pos >= rows.size()) return;
        Row r = rows.get(pos);
        list.setSelection(pos);
        if (trash) {
            trashMenu(r);
            return;
        }
        if (selecting != SEL_NONE) {
            if (r.type == T_NOTE) {
                if (!marked.remove(r.note.uid)) marked.add(r.note.uid);
                adapter.notifyDataSetChanged();
                updateTitle();
            }
            return;
        }
        if (r.type == T_NEW) newNote();
        else if (r.type == T_FOLDER) openFolder(r.folder.uid);
        else openNote(r.note.uid, -1);
    }

    void openFolder(String uid) {
        startActivity(new Intent(this, MainActivity.class).putExtra(EXTRA_FOLDER, uid));
    }

    void openNote(String uid, int cursor) {
        focusKey = uid;
        Intent i = new Intent(this, EditorActivity.class).putExtra(EditorActivity.EXTRA_UID, uid);
        if (cursor >= 0) i.putExtra(EditorActivity.EXTRA_CURSOR, cursor);
        startActivityForResult(i, REQ_EDIT);
    }

    void newNote() {
        startActivityForResult(new Intent(this, EditorActivity.class).putExtra(EditorActivity.EXTRA_FOLDER, folder), REQ_EDIT);
    }

    void openDraft() {
        startActivityForResult(new Intent(this, EditorActivity.class).putExtra(EditorActivity.EXTRA_DRAFT, true), REQ_EDIT);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_EDIT && data != null && data.getStringExtra(EditorActivity.EXTRA_UID) != null) {
            focusKey = data.getStringExtra(EditorActivity.EXTRA_UID);
        }
    }

    /** תפריט פעולות על פריט (אישור ארוך, או "פעולות על הפריט" בתפריט). */
    private void itemMenu(int pos) {
        if (pos < 0 || pos >= rows.size()) return;
        list.setSelection(pos);
        final Row r = rows.get(pos);
        if (trash) {
            trashMenu(r);
            return;
        }
        if (selecting != SEL_NONE) return;
        Actions a = new Actions();
        if (r.type == T_FOLDER) {
            a.add("פתיחה", new Runnable() { @Override public void run() { openFolder(r.folder.uid); } });
            a.add("שינוי שם", new Runnable() { @Override public void run() { renameFolder(r.folder); } });
            a.add("מחיקת התיקייה", new Runnable() { @Override public void run() { deleteFolder(r.folder); } });
            a.show(ui, r.folder.name);
        } else if (r.type == T_NOTE) {
            NoteActions.forList(this, r.note, a);
            a.show(ui, r.note.displayTitle());
        } else {
            newNote();
        }
    }

    private void trashMenu(final Row r) {
        Actions a = new Actions();
        if (r.type == T_FOLDER) {
            a.add("שחזור התיקייה (" + r.folder.count + " פתקים)", new Runnable() {
                @Override public void run() {
                    store.restoreFolder(r.folder.uid);
                    toast("התיקייה שוחזרה");
                }
            });
            a.add("מחיקה לצמיתות", new Runnable() {
                @Override public void run() {
                    ui.danger("מחיקה לצמיתות", "התיקייה \"" + r.folder.name + "\" והפתקים שנמחקו איתה יימחקו לתמיד.", "מחיקה", new Runnable() {
                        @Override public void run() { store.purgeFolder(r.folder.uid); }
                    });
                }
            });
            a.show(ui, r.folder.name);
        } else if (r.type == T_NOTE) {
            a.add("שחזור", new Runnable() {
                @Override public void run() {
                    store.restore(r.note.uid);
                    toast("הפתק שוחזר");
                }
            });
            a.add("מחיקה לצמיתות", new Runnable() {
                @Override public void run() {
                    ui.danger("מחיקה לצמיתות", "\"" + r.note.displayTitle() + "\" יימחק לתמיד.", "מחיקה", new Runnable() {
                        @Override public void run() { store.purge(r.note.uid); }
                    });
                }
            });
            a.show(ui, r.note.displayTitle());
        }
    }

    @Override void onSoftLeft() {
        if (selecting != SEL_NONE) {
            runSelection();
            return;
        }
        Actions a = new Actions();
        if (trash) {
            final Row r = selectedRow();
            if (r != null) a.add("פעולות על הפריט", new Runnable() { @Override public void run() { trashMenu(r); } });
            if (!rows.isEmpty()) a.add("ריקון הסל", new Runnable() {
                @Override public void run() {
                    ui.danger("ריקון הסל", "כל מה שבסל (" + rows.size() + " פריטים) יימחק לתמיד.", "ריקון", new Runnable() {
                        @Override public void run() { store.emptyTrash(); }
                    });
                }
            });
            a.add("הגדרות", new Runnable() { @Override public void run() { openSettings(); } });
            a.show(ui, "סל המחזור");
            return;
        }
        final Row r = selectedRow();
        if (r != null && r.type != T_NEW && !onNewButton()) {
            final int pos = list.getSelectedItemPosition();
            a.add("פעולות על הפריט", new Runnable() { @Override public void run() { itemMenu(pos); } });
        }
        if (folder.length() == 0) {
            a.add("תיקייה חדשה", new Runnable() { @Override public void run() { newFolder(null); } });
        } else {
            final Folder f = store.folderByUid(folder, false);
            if (f != null) {
                a.add("שינוי שם התיקייה", new Runnable() { @Override public void run() { renameFolder(f); } });
                a.add("מחיקת התיקייה", new Runnable() { @Override public void run() { deleteFolder(f); } });
            }
        }
        a.add("חיפוש  #", new Runnable() { @Override public void run() { search(); } });
        a.add("מיון: " + Prefs.SORT_NAMES[Math.max(0, Math.min(2, Prefs.sort(this)))], new Runnable() {
            @Override public void run() {
                ui.choose("מיון הפתקים", Prefs.SORT_NAMES, Prefs.sort(MainActivity.this), new Ui.OnChoose() {
                    @Override public void onChoose(int i) {
                        Prefs.setSort(MainActivity.this, i);
                        reload();
                    }
                });
            }
        });
        if (hasNotes()) {
            a.add("בחירת כמה פתקים (מחיקה / העברה)", new Runnable() { @Override public void run() { startSelection(); } });
        }
        int inTrash = store.trashCount();
        a.add("סל המחזור" + (inTrash > 0 ? " (" + inTrash + ")" : ""), new Runnable() {
            @Override public void run() { startActivity(new Intent(MainActivity.this, MainActivity.class).putExtra(EXTRA_TRASH, true)); }
        });
        a.add("הגדרות", new Runnable() { @Override public void run() { openSettings(); } });
        a.show(ui, folder.length() > 0 ? folderName() : "פנקס");
    }

    private boolean hasNotes() {
        for (Row r : rows) if (r.type == T_NOTE) return true;
        return false;
    }

    private void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    @Override void onSoftCenter() {
        if (onNewButton()) {
            newNote();
            return;
        }
        int p = list.getSelectedItemPosition();
        if (p >= 0) open(p);
    }

    @Override public void onBackPressed() {
        if (selecting != SEL_NONE) {
            endSelection();
            return;
        }
        super.onBackPressed();
    }

    // ---------- בחירה מרובה ----------

    private void startSelection() {
        selecting = SEL_ON;
        marked.clear();
        Row r = selectedRow();
        if (r != null && r.type == T_NOTE) focusKey = r.note.uid;
        reload();
        list.requestFocus();
        toast("אישור מסמן, ✱ מסמן הכול, מקש שמאלי - מחיקה או העברה");
    }

    private void endSelection() {
        selecting = SEL_NONE;
        marked.clear();
        reload();
    }

    private void toggleAll() {
        boolean all = true;
        for (Row r : rows) if (r.type == T_NOTE && !marked.contains(r.note.uid)) all = false;
        marked.clear();
        if (!all) for (Row r : rows) if (r.type == T_NOTE) marked.add(r.note.uid);
        adapter.notifyDataSetChanged();
        updateTitle();
    }

    private void runSelection() {
        if (marked.isEmpty()) {
            toast("לא סומנו פתקים");
            return;
        }
        final List<String> uids = new ArrayList<>(marked);
        Actions a = new Actions();
        a.add("מחיקה", new Runnable() {
            @Override public void run() {
                ui.danger("מחיקה", uids.size() + " פתקים יועברו לסל המחזור.", "מחיקה", new Runnable() {
                    @Override public void run() {
                        store.trashMany(uids);
                        for (String u : uids) Reminders.cancel(MainActivity.this, u);
                        endSelection();
                        toast("הועברו לסל");
                    }
                });
            }
        });
        a.add("העברה לתיקייה", new Runnable() {
            @Override public void run() {
                NoteActions.chooseFolder(MainActivity.this, new NoteActions.FolderChosen() {
                    @Override public void onFolder(String uid) {
                        store.moveMany(uids, uid);
                        endSelection();
                        toast("הועברו");
                    }
                });
            }
        });
        a.show(ui, "נבחרו " + uids.size() + " פתקים");
    }

    // ---------- תיקיות ----------

    void newFolder(final NoteActions.FolderChosen then) {
        NoteActions.newFolder(this, new NoteActions.FolderChosen() {
            @Override public void onFolder(String uid) {
                focusKey = "f:" + uid;
                if (then != null) then.onFolder(uid);
            }
        });
    }

    private void renameFolder(final Folder f) {
        ui.input("שם חדש לתיקייה", f.name, new Ui.OnText() {
            @Override public void onText(String name) {
                if (name.length() == 0) {
                    toast("לא הוקלד שם. השם לא השתנה");
                    return;
                }
                try {
                    store.renameFolder(f.uid, name);
                } catch (Limits.Exceeded e) {
                    ui.message("שינוי שם", e.getMessage());
                }
            }
        });
    }

    private void deleteFolder(final Folder f) {
        int n = 0;
        for (Folder x : store.folders()) if (x.uid.equals(f.uid)) n = x.count;
        ui.danger("מחיקת תיקייה", "התיקייה \"" + f.name + "\"" + (n > 0 ? " ו-" + n + " הפתקים שבה" : "")
                + (n > 0 ? " יועברו" : " תועבר") + " לסל המחזור. אפשר לשחזר משם.", "מחיקה", new Runnable() {
            @Override public void run() {
                store.trashFolder(f.uid);
                toast("הועבר לסל");
            }
        });
    }

    // ---------- מקשים ----------

    private int numberedIndex(int pos) {
        int k = 0;
        for (int i = 0; i <= pos && i < rows.size(); i++) if (rows.get(i).type != T_NEW) k++;
        return rows.get(pos).type == T_NEW ? 0 : k;
    }

    private int positionOfNumber(int n) {
        int k = 0;
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).type == T_NEW) continue;
            if (++k == n) return i;
        }
        return -1;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        // מעבר מהסוף להתחלה ולהפך (לא יוצאים מהרשימה)
        boolean btn = newButton != null && newButton.getVisibility() == View.VISIBLE;
        if (e.getAction() == KeyEvent.ACTION_DOWN && onNewButton()
                && (code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_DPAD_UP)) {
            if (e.getRepeatCount() == 0 && !rows.isEmpty()) {
                list.requestFocus();
                list.setSelection(code == KeyEvent.KEYCODE_DPAD_DOWN ? 0 : rows.size() - 1);
            }
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0 && list.hasFocus() && !rows.isEmpty()) {
            int p = list.getSelectedItemPosition();
            if (code == KeyEvent.KEYCODE_DPAD_DOWN && p == rows.size() - 1) {
                if (btn) newButton.requestFocus();
                else list.setSelection(0);
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_UP && p == 0) {
                if (btn) newButton.requestFocus();
                else list.setSelection(rows.size() - 1);
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) {
            if (e.getRepeatCount() == 0) {
                int n = code - KeyEvent.KEYCODE_0;
                int pos = n == 0 ? rows.size() - 1 : positionOfNumber(n);
                if (pos >= 0) {
                    list.requestFocus();
                    list.setSelection(pos);
                }
                e.startTracking();
            }
            return true;
        }
        switch (code) {
            case KeyEvent.KEYCODE_STAR:
                if (selecting != SEL_NONE) toggleAll();
                else if (!trash) newNote();
                return true;
            case KeyEvent.KEYCODE_POUND:
            case KeyEvent.KEYCODE_SEARCH:
                if (selecting == SEL_NONE) search();
                return true;
            case KeyEvent.KEYCODE_DEL:
            case KeyEvent.KEYCODE_CLEAR:
                deleteSelected();
                return true;
        }
        return super.onKeyDown(code, e);
    }

    @Override public boolean onKeyLongPress(int code, KeyEvent e) {
        if (code >= KeyEvent.KEYCODE_1 && code <= KeyEvent.KEYCODE_9 || code == KeyEvent.KEYCODE_0) {
            onSoftCenter();
            return true;
        }
        return super.onKeyLongPress(code, e);
    }

    void search() {
        startActivity(new Intent(this, SearchActivity.class).putExtra(EXTRA_FOLDER, folder));
    }

    private void deleteSelected() {
        final Row r = selectedRow();
        // המיקוד על "פתק חדש": אין פריט מסומן לעין, ולא מוחקים את מה שנבחר ברשימה ברקע
        if (r == null || selecting != SEL_NONE || onNewButton()) return;
        if (trash) {
            trashMenu(r);
        } else if (r.type == T_FOLDER) {
            deleteFolder(r.folder);
        } else if (r.type == T_NOTE) {
            NoteActions.delete(this, r.note, null);
        }
    }

    // ---------- שורות ----------

    private final class RowAdapter extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int i) { return rows.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int pos, View convert, ViewGroup parent) {
            RowView v = convert instanceof RowView ? (RowView) convert : new RowView();
            v.bind(rows.get(pos), pos);
            return v;
        }
    }

    /** שורה: פס צבע, מספר, כותרת, תקציר ושורת פרטים. */
    private final class RowView extends LinearLayout {
        final View strip;
        final TextView number, title, snippet, meta;

        RowView() {
            super(MainActivity.this);
            setOrientation(HORIZONTAL);
            setPadding(ui.dp(6), ui.dp(8), ui.dp(10), ui.dp(8));
            strip = new View(getContext());
            addView(strip, new LayoutParams(ui.dp(5), LayoutParams.MATCH_PARENT));
            number = ui.text("", 15, ui.onSurfaceVariant, true);
            number.setMinWidth(ui.dp(26));
            number.setGravity(android.view.Gravity.CENTER);
            addView(number, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
            LinearLayout col = ui.column();
            title = ui.text("", 17, ui.onSurface, true);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            snippet = ui.text("", 14, ui.onSurfaceVariant, false);
            snippet.setMaxLines(2);
            snippet.setEllipsize(TextUtils.TruncateAt.END);
            meta = ui.text("", 12, ui.onSurfaceVariant, false);
            meta.setSingleLine(true);
            meta.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(title);
            col.addView(snippet);
            col.addView(meta);
            addView(col, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        }

        void bind(Row r, int pos) {
            int n = numberedIndex(pos);
            boolean showNum = Prefs.numbers(MainActivity.this) && n >= 1 && n <= 9 && !trash;
            number.setText(showNum ? String.valueOf(n) : "");
            strip.setBackgroundColor(0);
            snippet.setVisibility(GONE);
            meta.setVisibility(VISIBLE);
            if (r.type == T_NEW) {
                title.setText("+ פתק חדש");
                title.setTextColor(ui.primary);
                meta.setText(folder.length() > 0 ? "בתיקייה הזו  (✱)" : "(✱)   חיפוש: #");
            } else if (r.type == T_FOLDER) {
                title.setText("▸ " + r.folder.name);
                title.setTextColor(ui.onSurface);
                meta.setText(trash ? "תיקייה, נמחקה " + Dates.shortDate(r.folder.deletedAt) + " · " + r.folder.count + " פתקים"
                        : "תיקייה · " + r.folder.count + " פתקים");
            } else {
                Note note = r.note;
                String prefix = "";
                if (selecting != SEL_NONE) prefix = marked.contains(note.uid) ? "[x] " : "[ ] ";
                title.setText(prefix + (note.pinned ? "★ " : "") + note.displayTitle());
                title.setTextColor(ui.onSurface);
                String sn = note.snippet(120);
                if (sn.length() > 0) {
                    snippet.setText(sn);
                    snippet.setVisibility(VISIBLE);
                }
                meta.setText(meta(note));
                if (note.color > 0 && note.color < Colors.COUNT) strip.setBackgroundColor(Colors.of(note.color, ui.dark));
            }
        }
    }

    private String meta(Note n) {
        StringBuilder sb = new StringBuilder();
        long t = trash ? n.deletedAt : (Prefs.sort(this) == Prefs.SORT_CREATED ? n.created : n.updated);
        if (trash) sb.append("נמחק ");
        sb.append(Dates.shortDate(t));
        if (Prefs.hebDate(this)) sb.append(" · ").append(Dates.hebShort(t));
        if (n.checkTotal > 0) sb.append(" · ✓ ").append(n.checkDone).append("/").append(n.checkTotal);
        if (n.remindAt > 0) sb.append(" · תזכורת ").append(Dates.when(n.remindAt));
        if (trash && n.folder.length() > 0) {
            Folder f = store.folderByUid(n.folder, true);
            if (f != null) sb.append(" · מ").append(f.name);
        }
        return sb.toString();
    }
}
