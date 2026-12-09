package il.ozerishi.notes;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.Spanned;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * עורך פתק: כותרת, שורת פרטים וגוף. אישור = שמירה בלי יציאה; חזרה = שמירה ויציאה (או שאלה, לפי ההגדרה);
 * תוכנה ימני = מחיקת התו שלפני הסמן, ובתחילת הטקסט - יציאה. טיוטה נשמרת לבד (Drafts).
 */
public final class EditorActivity extends BaseActivity {
    static final String EXTRA_UID = "uid", EXTRA_FOLDER = "folder", EXTRA_DRAFT = "draft", EXTRA_CURSOR = "cursor";

    /** שדה טקסט שמודיע על תזוזת הסמן (כדי לעדכן את התווית של המקש הימני). */
    static final class Field extends EditText {
        Runnable onSelection;

        Field(Context c) {
            super(c);
        }

        @Override protected void onSelectionChanged(int s, int e) {
            super.onSelectionChanged(s, e);
            if (onSelection != null) onSelection.run();
        }
    }

    NoteStore store;
    Note note;
    private String folder = "";
    Field title, body;
    private TextView info;
    private String savedTitle = "", savedBody = "";
    private boolean fromShare, done;
    private final Handler handler = new Handler();
    private long lastLimitToast;

    private final Runnable draftSaver = new Runnable() {
        @Override public void run() {
            writeDraft();
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = NoteStore.get(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        LinearLayout col = ui.column();
        col.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(4));
        title = field(false);
        title.setId(0x0b0e0001);
        title.setHint("כותרת (לא חובה)");
        title.setFilters(new InputFilter[]{new InputFilter.LengthFilter(Limits.MAX_TITLE)});
        col.addView(title, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        info = ui.text("", 12, ui.onSurfaceVariant, false);
        info.setSingleLine(true);
        info.setPadding(ui.dp(6), ui.dp(2), ui.dp(6), ui.dp(4));
        col.addView(info);
        body = field(true);
        body.setId(0x0b0e0002);
        body.setHint("כתוב כאן...");
        body.setFilters(new InputFilter[]{new LimitFilter()});
        col.addView(body, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setScreen(null, col);
        applyEditorSize();

        load(b);

        TextWatcher w = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void afterTextChanged(Editable e) {
                handler.removeCallbacks(draftSaver);
                handler.postDelayed(draftSaver, 5000);
                updateInfo();
            }
        };
        title.addTextChangedListener(w);
        body.addTextChangedListener(w);
        Runnable sel = new Runnable() {
            @Override public void run() {
                updateSoftkeys();
            }
        };
        title.onSelection = sel;
        body.onSelection = sel;
        View.OnFocusChangeListener fl = new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                updateSoftkeys();
            }
        };
        title.setOnFocusChangeListener(fl);
        body.setOnFocusChangeListener(fl);
        updateInfo();
        updateSoftkeys();
    }

    private Field field(boolean multi) {
        Field f = new Field(this);
        f.setTextColor(ui.onSurface);
        f.setHintTextColor(ui.onSurfaceVariant);
        f.setBackgroundDrawable(ui.states(multi ? ui.surface : ui.surfaceContainer, ui.onSurface, 12));
        f.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        if (android.os.Build.VERSION.SDK_INT >= 17) f.setTextDirection(View.TEXT_DIRECTION_ANY_RTL);
        if (multi) {
            f.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            f.setSingleLine(false);
            f.setGravity(Gravity.TOP | Gravity.START);
            f.setHorizontallyScrolling(false);
            f.setLineSpacing(0, 1.15f);
        } else {
            f.setSingleLine(true);
            f.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        }
        return f;
    }

    void applyEditorSize() {
        float s = Prefs.SIZES[Math.max(0, Math.min(Prefs.SIZES.length - 1, Prefs.editorSize(this)))];
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17 * s);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17 * s);
    }

    /** חריגה ממגבלת האורך: חותכים ומודיעים (לא יותר מפעם בשתי שניות). */
    private final class LimitFilter extends InputFilter.LengthFilter {
        LimitFilter() {
            super(Limits.MAX_CHARS);
        }

        @Override public CharSequence filter(CharSequence src, int start, int end, Spanned dest, int dstart, int dend) {
            CharSequence r = super.filter(src, start, end, dest, dstart, dend);
            if (r != null && System.currentTimeMillis() - lastLimitToast > 2000) {
                lastLimitToast = System.currentTimeMillis();
                toast("הגעת למגבלה: " + Limits.MAX_CHARS + " תווים");
            }
            return r;
        }
    }

    // ---------- טעינה ----------

    private void load(Bundle b) {
        Intent i = getIntent();
        int cursor = -1;
        if (b != null) {
            // אחרי סיבוב מסך או כשהמערכת סגרה את האפליקציה: הטקסט חוזר לבד לשדות (לפי ה-id)
            String uid = b.getString("uid");
            note = uid == null ? null : store.byUid(uid);
            folder = nz(b.getString("folder"));
            fromShare = b.getBoolean("fromShare");
            savedTitle = nz(b.getString("savedTitle"));
            savedBody = nz(b.getString("savedBody"));
            return;
        }
        if (i.getBooleanExtra(EXTRA_DRAFT, false)) {
            Drafts.Draft d = Drafts.load(this);
            if (d != null) {
                note = d.uid.length() > 0 ? store.byUid(d.uid) : null;
                if (note != null) {
                    savedTitle = note.title;
                    savedBody = note.body;
                }
                folder = d.folder;
                title.setText(d.title);
                body.setText(d.body);
                cursor = d.cursor;
            }
        } else if (Intent.ACTION_SEND.equals(i.getAction())) {
            fromShare = true;
            CharSequence text = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
            String subject = i.getStringExtra(Intent.EXTRA_SUBJECT);
            if (subject != null) title.setText(subject.trim());
            if (text != null) body.setText(text.length() > Limits.MAX_CHARS ? text.subSequence(0, Limits.MAX_CHARS) : text);
        } else if (i.getStringExtra(EXTRA_UID) != null) {
            note = store.byUid(i.getStringExtra(EXTRA_UID));
            if (note == null || note.deletedAt > 0) {
                toast(note == null ? "הפתק לא נמצא" : "הפתק בסל המחזור");
                done = true;
                finish();
                return;
            }
            savedTitle = note.title;
            savedBody = note.body;
            title.setText(note.title);
            body.setText(note.body);
            cursor = i.getIntExtra(EXTRA_CURSOR, -1);
        } else {
            folder = nz(i.getStringExtra(EXTRA_FOLDER));
        }
        if (note != null) folder = note.folder;
        int len = body.length();
        body.requestFocus();
        body.setSelection(cursor < 0 || cursor > len ? len : cursor);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("uid", note == null ? null : note.uid);
        out.putString("folder", folder);
        out.putBoolean("fromShare", fromShare);
        out.putString("savedTitle", savedTitle);
        out.putString("savedBody", savedBody);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    // ---------- מצב ----------

    String titleText() {
        return title.getText().toString().trim();
    }

    String bodyText() {
        return body.getText().toString();
    }

    boolean dirty() {
        return !titleText().equals(savedTitle.trim()) || !bodyText().equals(savedBody);
    }

    void updateInfo() {
        StringBuilder sb = new StringBuilder();
        if (note == null) sb.append("פתק חדש");
        else {
            sb.append(Dates.full(note.updated));
            if (Prefs.hebDate(this)) sb.append(" · ").append(Dates.hebFull(note.updated));
            if (note.pinned) sb.append(" · ★");
            if (note.remindAt > 0) sb.append(" · תזכורת ").append(Dates.shortDate(note.remindAt));
        }
        int[] ck = Checklist.count(bodyText());
        if (ck[1] > 0) sb.append(" · ✓ ").append(ck[0]).append("/").append(ck[1]);
        sb.append(" · ").append(body.length()).append(" תווים");
        info.setText(sb.toString());
    }

    private boolean canDeleteChar() {
        View f = getCurrentFocus();
        if (!(f instanceof EditText)) return false;
        EditText e = (EditText) f;
        return e.getSelectionStart() > 0 || e.getSelectionEnd() > e.getSelectionStart();
    }

    void updateSoftkeys() {
        if (softkeys != null) softkeys.set("אפשרויות", "שמירה", canDeleteChar() ? "מחיקה" : "חזרה");
    }

    // ---------- שמירה ----------

    /** שומר. quiet = בלי הודעת "נשמר". מחזיר false אם השמירה נכשלה (חריגה ממגבלה). */
    boolean save(boolean quiet) {
        String t = titleText(), bd = bodyText();
        if (note == null) {
            if (t.length() == 0 && bd.trim().length() == 0) {
                Drafts.clear(this);
                return true;
            }
            Note n = new Note();
            n.title = t;
            n.body = bd;
            n.folder = folder;
            try {
                note = store.save(n);
            } catch (Limits.Exceeded e) {
                ui.message("הפתק לא נשמר", e.getMessage());
                return false;
            }
        } else if (dirty()) {
            Note f = store.byUid(note.uid);
            if (f == null) f = note;
            f.title = t;
            f.body = bd;
            if (f.deletedAt > 0) f.deletedAt = 0; // נמחק בינתיים (למשל מהעוזר) - שמירה מחזירה אותו
            try {
                note = store.save(f);
            } catch (Limits.Exceeded e) {
                ui.message("הפתק לא נשמר", e.getMessage());
                return false;
            }
            if (t.length() == 0 && bd.trim().length() == 0) {
                store.trash(note.uid);
                toast("הפתק ריק והועבר לסל");
                quiet = true;
            }
        } else {
            Drafts.clear(this);
            return true;
        }
        savedTitle = t;
        savedBody = bd;
        Drafts.clear(this);
        updateInfo();
        if (!quiet) toast("נשמר");
        return true;
    }

    /** הפתק שמור במסד (שומר קודם אם צריך). null - ריק או שהשמירה נכשלה. */
    Note saved() {
        if (!save(true)) return null;
        if (note == null) {
            toast("הפתק ריק");
            return null;
        }
        return note;
    }

    private void writeDraft() {
        if (done) return;
        if (!dirty()) {
            Drafts.clear(this);
            return;
        }
        Drafts.Draft d = new Drafts.Draft();
        d.uid = note == null ? "" : note.uid;
        d.folder = folder;
        d.title = titleText();
        d.body = bodyText();
        d.cursor = body.getSelectionStart();
        Drafts.save(this, d);
    }

    @Override protected void onPause() {
        handler.removeCallbacks(draftSaver);
        if (!isFinishing()) writeDraft();
        super.onPause();
    }

    void finishEditing() {
        done = true;
        handler.removeCallbacks(draftSaver);
        Intent r = new Intent();
        if (note != null) r.putExtra(EXTRA_UID, note.uid);
        setResult(RESULT_OK, r);
        finish();
    }

    /** יציאה: שמירה אוטומטית, או שאלה (לפי ההגדרה, ותמיד בפתק ששותף מאפליקציה אחרת). */
    void exit() {
        if (dirty() && (Prefs.askOnExit(this) || (fromShare && note == null))) {
            ui.choose("לשמור את הפתק?", new String[]{"שמירה ויציאה", "יציאה בלי שמירה", "המשך עריכה"}, -1, new Ui.OnChoose() {
                @Override public void onChoose(int i) {
                    if (i == 0) {
                        if (save(true)) finishEditing();
                    } else if (i == 1) {
                        Drafts.clear(EditorActivity.this);
                        finishEditing();
                    }
                }
            });
            return;
        }
        if (save(true)) finishEditing();
    }

    @Override public void onBackPressed() {
        exit();
    }

    @Override void onSoftRight() {
        if (canDeleteChar()) deleteChar();
        else exit();
    }

    @Override void onSoftRightKey(int repeat) {
        if (canDeleteChar()) deleteChar();
        else if (repeat == 0) exit();
    }

    private void deleteChar() {
        View f = getCurrentFocus();
        if (!(f instanceof EditText)) return;
        EditText e = (EditText) f;
        int s = e.getSelectionStart(), en = e.getSelectionEnd();
        if (s < 0) return;
        Editable ed = e.getText();
        if (en > s) ed.delete(s, en);
        else if (s > 0) {
            int from = s - 1;
            // לא לחצות זוג surrogate (אמוג'י)
            if (from > 0 && Character.isLowSurrogate(ed.charAt(from)) && Character.isHighSurrogate(ed.charAt(from - 1))) from--;
            ed.delete(from, s);
        }
    }

    @Override void onSoftCenter() {
        save(false);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) save(false);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    // ---------- תפריט ----------

    @Override void onSoftLeft() {
        Actions a = new Actions();
        a.add("שמירה", new Runnable() { @Override public void run() { save(false); } });
        a.add("שמירה ויציאה", new Runnable() { @Override public void run() { if (save(true)) finishEditing(); } });
        if (note != null || !titleText().isEmpty() || bodyText().trim().length() > 0) {
            final boolean pinned = note != null && note.pinned;
            a.add(pinned ? "ביטול הצמדה" : "הצמדה לראש הרשימה", new Runnable() {
                @Override public void run() {
                    Note n = saved();
                    if (n == null) return;
                    store.setPinned(n.uid, !pinned);
                    n.pinned = !pinned;
                    updateInfo();
                    toast(pinned ? "ההצמדה בוטלה" : "הוצמד");
                }
            });
            a.add("העברה לתיקייה", new Runnable() {
                @Override public void run() {
                    final Note n = saved();
                    if (n == null) return;
                    NoteActions.chooseFolder(EditorActivity.this, new NoteActions.FolderChosen() {
                        @Override public void onFolder(String uid) {
                            store.move(n.uid, uid);
                            n.folder = uid;
                            folder = uid;
                            toast("הועבר");
                        }
                    });
                }
            });
            a.add("שיתוף", new Runnable() {
                @Override public void run() {
                    Note n = current();
                    NoteActions.share(EditorActivity.this, n);
                }
            });
        }
        if (dirty() && note != null) {
            a.add("ביטול השינויים", new Runnable() {
                @Override public void run() {
                    ui.danger("ביטול השינויים", "לחזור לנוסח השמור של הפתק?", "ביטול השינויים", new Runnable() {
                        @Override public void run() {
                            title.setText(savedTitle);
                            body.setText(savedBody);
                            body.setSelection(body.length());
                            Drafts.clear(EditorActivity.this);
                        }
                    });
                }
            });
        }
        a.add("מחיקה", new Runnable() {
            @Override public void run() {
                if (note == null) {
                    ui.danger("מחיקה", "לוותר על הפתק החדש?", "מחיקה", new Runnable() {
                        @Override public void run() {
                            Drafts.clear(EditorActivity.this);
                            finishEditing();
                        }
                    });
                } else {
                    NoteActions.delete(EditorActivity.this, note, new Runnable() {
                        @Override public void run() {
                            Drafts.clear(EditorActivity.this);
                            note = null;
                            finishEditing();
                        }
                    });
                }
            }
        });
        a.show(ui, "אפשרויות");
    }

    /** הפתק כפי שהוא בעורך עכשיו (גם לפני שמירה) - לשיתוף ולהקראה. */
    Note current() {
        Note n = new Note();
        if (note != null) n.uid = note.uid;
        n.title = titleText();
        n.body = bodyText();
        return n;
    }
}
