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
 * תוכנה ימני / חזרה = מחיקת התו שלפני הסמן, ובתחילת השדה - יציאה (גם כשיש טקסט). ביטול שינוי - Undo. טיוטה נשמרת לבד (Drafts).
 */
public final class EditorActivity extends BaseActivity {
    static final String EXTRA_UID = "uid", EXTRA_FOLDER = "folder", EXTRA_DRAFT = "draft", EXTRA_CURSOR = "cursor", EXTRA_TEXT = "text";

    /** שדה טקסט שמודיע על תזוזת הסמן (כדי לעדכן את התווית של המקש הימני). */
    static final class Field extends EditText {
        Runnable onSelection;
        /** מקבל את לחיצת החזרה שהתחילה כשהסמן כבר היה בתחילת השדה (כל האירועים שלה, עד השחרור). */
        BackAtStart onBackAtStart;
        /** הלחיצה הנוכחית על חזרה התחילה כשהסמן בתחילת השדה. */
        private boolean downAtStart;

        /**
         * חזרה במקלדת המקשים = מחיקת התו שלפני הסמן (המקלדת מוחקת בלחיצה). רק לחיצה ש<b>התחילה</b> כשהסמן
         * כבר בתחילת השדה נתפסת כאן, לפני המקלדת, ועוברת לעורך (הסבר / יציאה בהחזקה). פעם הבדיקה הייתה
         * גם בשחרור, ולכן מחיקת התו הראשון יצאה מהפתק: הלחיצה מחקה אותו, והשחרור כבר מצא את הסמן בתחילה.
         */
        @Override public boolean onKeyPreIme(int code, KeyEvent e) {
            if (code == KeyEvent.KEYCODE_BACK && onBackAtStart != null) {
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                    downAtStart = getSelectionStart() <= 0 && getSelectionEnd() <= 0;
                }
                if (downAtStart) {
                    if (e.getAction() == KeyEvent.ACTION_UP) downAtStart = false;
                    onBackAtStart.onKey(this, e);
                    return true;
                }
            }
            return super.onKeyPreIme(code, e);
        }

        Field(Context c) {
            super(c);
        }

        @Override protected void onSelectionChanged(int s, int e) {
            super.onSelectionChanged(s, e);
            if (onSelection != null) onSelection.run();
        }
    }

    interface BackAtStart {
        void onKey(EditText field, KeyEvent e);
    }

    NoteStore store;
    Note note;
    private String folder = "";
    Field title, body;
    private TextView info;
    private String savedTitle = "", savedBody = "";
    private boolean fromShare, done;
    private final Handler handler = new Handler();
    final Undo undo = new Undo();
    private boolean applyingUndo;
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
        // במסך צר שורת הפרטים (תאריך, תזכורת, ספירה) לא נכנסת בשורה אחת: עד שתי שורות, ואז "…"
        info.setMaxLines(2);
        info.setEllipsize(android.text.TextUtils.TruncateAt.END);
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

        if (note != null) undo.load(this, note.uid, savedTitle.trim(), savedBody);
        TextWatcher w = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) {
                if (!applyingUndo) undo.beforeChange(titleText(), bodyText(), body.getSelectionStart(), System.currentTimeMillis());
            }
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
        // חזרה שהתחילה בתחילת השדה: בשדה ריק - יציאה (אין מה למחוק); כשיש טקסט - לחיצה קצרה רק מסבירה,
        // ויציאה בהחזקה (כמו המקש הימני)
        BackAtStart back = new BackAtStart() {
            @Override public void onKey(EditText field, KeyEvent e) {
                if (reading) {
                    if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) setReading(false);
                    return;
                }
                boolean hasText = field.length() > 0;
                if (e.getAction() == KeyEvent.ACTION_DOWN) {
                    if (!hasText) return;
                    if (e.getRepeatCount() == 0) holdFromStart = true;
                    startKey(e.getRepeatCount());
                } else if (e.getAction() == KeyEvent.ACTION_UP) {
                    boolean held = holdFromStart;
                    holdFromStart = false;
                    if (!hasText && !held && !e.isCanceled()) onBackPressed();
                }
            }
        };
        title.onBackAtStart = back;
        body.onBackAtStart = back;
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
        // הסמן והטקסט צמודים לימין גם בשדה ריק ובשורה חדשה: כל שורה לפי האות הראשונה בה, ושורה בלי אותיות - מימין.
        // (ANY_RTL הקודם החזיר שמאל לשדה ריק ולשורה ריקה, והסמן קפץ לשמאל עד שנכתבה אות עברית.)
        if (android.os.Build.VERSION.SDK_INT >= 23) f.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_RTL);
        else if (android.os.Build.VERSION.SDK_INT >= 17) f.setTextDirection(View.TEXT_DIRECTION_RTL);
        else f.setGravity(Gravity.RIGHT | (multi ? Gravity.TOP : Gravity.CENTER_VERTICAL));
        if (multi) {
            f.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            f.setSingleLine(false);
            if (android.os.Build.VERSION.SDK_INT >= 17) f.setGravity(Gravity.TOP | Gravity.START);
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
        if (readText != null) readText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21 * s);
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
            // פתק חדש עם טקסט (מהעוזר, דרך OpenNote)
            String text = i.getStringExtra(EXTRA_TEXT);
            if (text != null) body.setText(text.length() > Limits.MAX_CHARS ? text.substring(0, Limits.MAX_CHARS) : text);
        }
        if (note != null) folder = note.folder;
        int len = body.length();
        body.requestFocus();
        body.setSelection(cursor < 0 || cursor > len ? len : cursor);
    }

    @Override protected void onRestoreInstanceState(Bundle b) {
        applyingUndo = true; // הטקסט שחוזר לשדות אינו "שינוי"
        try {
            super.onRestoreInstanceState(b);
        } finally {
            applyingUndo = false;
        }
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
            if (note.remindAt > 0) sb.append(" · תזכורת ").append(Dates.when(note.remindAt));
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
        if (reading) return;
        if (softkeys != null) softkeys.set("אפשרויות", "שמירה", canDeleteChar() || atStartOfText() ? "מחיקה" : "חזרה");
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
        if (!isFinishing()) {
            writeDraft();
            saveUndo();
        }
        super.onPause();
    }

    private void saveUndo() {
        if (note != null) undo.save(this, note.uid, savedTitle.trim(), savedBody);
    }

    /** ביטול השינוי האחרון (גם כזה שנשמר לפני יציאה). */
    void undoLast() {
        Undo.Step s = undo.pop();
        if (s == null) {
            toast("אין שינוי לבטל");
            return;
        }
        if (reading) setReading(false);
        applyingUndo = true;
        try {
            title.setText(s.title);
            body.setText(s.body);
        } finally {
            applyingUndo = false;
        }
        body.requestFocus();
        body.setSelection(Math.max(0, Math.min(body.length(), s.cursor)));
        toast("השינוי בוטל");
    }

    void finishEditing() {
        saveUndo();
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
        if (reading) setReading(false);
        else exit();
    }

    @Override void onSoftRight() {
        if (reading) setReading(false);
        else if (canDeleteChar()) deleteChar();
        else if (atStartOfText()) toast(HOLD_TO_EXIT);
        else exit();
    }

    @Override void onSoftRightKey(int repeat) {
        if (reading) {
            if (repeat == 0) setReading(false);
            return;
        }
        if (repeat == 0) holdFromStart = atStartOfText();
        if (canDeleteChar()) deleteChar();
        else if (atStartOfText()) startKey(repeat);
        else if (repeat == 0) exit();
    }

    /**
     * מחיקה שהגיעה לתחילת הטקסט לא יוצאת מהפתק: לחיצה קצרה רק מסבירה, ויציאה רק בהחזקה
     * שהתחילה כשהסמן כבר היה בתחילה (כך שהחזקה למחיקת מילים לא מוציאה בטעות).
     */
    private static final String HOLD_TO_EXIT = "תחילת הטקסט. ליציאה - להחזיק את המקש";
    private static final int HOLD_REPEATS = 10;
    private boolean holdFromStart;

    /** הסמן בתחילת שדה שיש בו טקסט (אין מה למחוק). */
    private boolean atStartOfText() {
        View f = getCurrentFocus();
        if (!(f instanceof EditText)) return false;
        EditText e = (EditText) f;
        return e.length() > 0 && e.getSelectionStart() <= 0 && e.getSelectionEnd() <= 0;
    }

    private void startKey(int repeat) {
        if (repeat == 0) toast(HOLD_TO_EXIT);
        else if (holdFromStart && repeat == HOLD_REPEATS) exit();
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
        if (reading) setReading(false);
        else save(false);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        // כל מקש עוצר הקראה
        if (speaker != null && speaker.speaking()) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                speaker.stop();
                screenMayDim();
                toast("ההקראה נעצרה");
            }
            return true;
        }
        // חזרה שמקלדת המכשיר לא צרכה למחיקה (הסמן בתחילת הטקסט): לא לצאת בלחיצה קצרה
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK && !reading) {
            if (e.getAction() == KeyEvent.ACTION_UP) {
                boolean was = holdFromStart;
                holdFromStart = false;
                if (was || atStartOfText()) return true;
            } else if (e.getAction() == KeyEvent.ACTION_DOWN && atStartOfText()) {
                if (e.getRepeatCount() == 0) holdFromStart = true;
                startKey(e.getRepeatCount());
                return true;
            }
        }
        if (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) onSoftCenter();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    // ---------- תפריט ----------

    @Override void onSoftLeft() {
        Actions a = new Actions();
        if (reading) {
            a.add("חזרה לעריכה", new Runnable() { @Override public void run() { setReading(false); } });
            a.add("הקראת הפתק", new Runnable() { @Override public void run() { readAloud(); } });
            addTextSize(a);
            a.show(ui, "מצב קריאה");
            return;
        }
        final boolean hasNote = note != null || !titleText().isEmpty() || bodyText().trim().length() > 0;
        // הסדר מהמשתמש: שמירה ויציאה, יציאה בלי שמירה, מחיקה, הכתבה, הקראה, תזכורת, צבע, ביטול שינוי,
        // העתקה, הדבקה, שיתוף (כולל SMS), הצמדה, העברה לתיקייה, ורשימת סימון. גודל הטקסט - בהגדרות.
        a.add("שמירה ויציאה", new Runnable() { @Override public void run() { if (save(true)) finishEditing(); } });
        a.add("יציאה בלי שמירה", new Runnable() {
            @Override public void run() {
                if (!dirty()) {
                    Drafts.clear(EditorActivity.this);
                    finishEditing();
                    return;
                }
                ui.danger("יציאה בלי שמירה", "השינויים שלא נשמרו יימחקו.", "יציאה", new Runnable() {
                    @Override public void run() {
                        applyingUndo = true;
                        title.setText(savedTitle);
                        body.setText(savedBody);
                        applyingUndo = false;
                        Drafts.clear(EditorActivity.this);
                        finishEditing();
                    }
                });
            }
        });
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
        if (canDictate()) a.add("הכתבה", new Runnable() { @Override public void run() { dictate(); } });
        a.add("הקראת הפתק", new Runnable() { @Override public void run() { readAloud(); } });
        if (hasNote) {
            a.add(note != null && note.remindAt > 0 ? "תזכורת (" + Dates.when(note.remindAt) + ")" : "תזכורת", new Runnable() {
                @Override public void run() {
                    Note n = saved();
                    if (n != null) NoteActions.remind(EditorActivity.this, n, new Runnable() {
                        @Override public void run() { updateInfo(); }
                    });
                }
            });
            a.add("צבע", new Runnable() {
                @Override public void run() {
                    Note n = saved();
                    if (n != null) NoteActions.color(EditorActivity.this, n, null);
                }
            });
        }
        if (undo.canUndo()) a.add("ביטול שינוי אחרון", new Runnable() { @Override public void run() { undoLast(); } });
        if (hasNote) {
            a.add("העתקה", new Runnable() {
                @Override public void run() { NoteActions.copy(EditorActivity.this, current()); }
            });
        }
        final EditText pasteTo = getCurrentFocus() == title ? title : body;
        a.add("הדבקה", new Runnable() {
            @Override public void run() { pasteFromClipboard(pasteTo, 0); }
        });
        if (hasNote) {
            a.add("שיתוף", new Runnable() {
                @Override public void run() { NoteActions.shareMenu(EditorActivity.this, current()); }
            });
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
        }
        a.add("רשימת סימון: פריט חדש", new Runnable() {
            @Override public void run() { applyChecklist(Checklist.addItem(bodyText(), body.getSelectionStart())); }
        });
        if (Checklist.count(bodyText())[1] > 0) {
            a.add("סימון / ביטול סימון בשורה", new Runnable() {
                @Override public void run() { applyChecklist(Checklist.toggle(bodyText(), body.getSelectionStart())); }
            });
            if (Checklist.count(bodyText())[0] > 0) a.add("מחיקת הפריטים המסומנים", new Runnable() {
                @Override public void run() {
                    String t = Checklist.removeDone(bodyText());
                    applyChecklist(new String[]{t, String.valueOf(Math.min(body.getSelectionStart(), t.length()))});
                }
            });
        }
        a.show(ui, "אפשרויות");
    }

    private void addTextSize(Actions a) {
        a.add("גודל הטקסט: " + Prefs.SIZE_NAMES[Math.max(0, Math.min(2, Prefs.editorSize(this)))], new Runnable() {
            @Override public void run() {
                ui.choose("גודל הטקסט", Prefs.SIZE_NAMES, Prefs.editorSize(EditorActivity.this), new Ui.OnChoose() {
                    @Override public void onChoose(int i) {
                        Prefs.setEditorSize(EditorActivity.this, i);
                        applyEditorSize();
                    }
                });
            }
        });
    }

    private void applyChecklist(String[] r) {
        undo.breakRun();
        body.setText(r[0]);
        int c = Math.max(0, Math.min(r[0].length(), Integer.parseInt(r[1])));
        body.requestFocus();
        body.setSelection(c);
    }

    // ---------- מצב קריאה: טקסט גדול לקריאה בלבד, חצים גוללים ----------

    boolean reading;
    private android.widget.ScrollView readScroll;
    private TextView readText;

    void setReading(boolean on) {
        if (on && readScroll == null) {
            readScroll = new android.widget.ScrollView(this);
            readScroll.setFocusable(true);
            readScroll.setBackgroundDrawable(ui.states(ui.surface, ui.onSurface, 12));
            readText = ui.text("", 20, ui.onSurface, false);
            readText.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(16));
            readText.setLineSpacing(0, 1.3f);
            readScroll.addView(readText);
            ((ViewGroup) body.getParent()).addView(readScroll, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        }
        reading = on;
        title.setVisibility(on ? View.GONE : View.VISIBLE);
        body.setVisibility(on ? View.GONE : View.VISIBLE);
        if (readScroll != null) readScroll.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on) {
            applyEditorSize();
            String t = titleText();
            readText.setText(t.length() > 0 ? t + "\n\n" + bodyText() : bodyText());
            readScroll.scrollTo(0, 0);
            readScroll.requestFocus();
            softkeys.set("אפשרויות", "עריכה", "חזרה");
        } else {
            body.requestFocus();
            updateSoftkeys();
        }
    }

    // ---------- הכתבה והקראה ----------

    private static final int REQ_DICTATE = 11;
    private Speaker speaker;

    /** יש במכשיר מי שעונה להכתבה (למשל עוזר אישי)? בלי - הפעולה לא מוצגת. */
    boolean canDictate() {
        try {
            return !getPackageManager().queryIntentActivities(
                    new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0).isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    void dictate() {
        Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "he-IL");
        i.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "הכתבה לפתק");
        i.putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        try {
            startActivityForResult(i, REQ_DICTATE);
        } catch (Throwable t) {
            toast("ההכתבה לא זמינה");
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_DICTATE || res != RESULT_OK || data == null) return;
        java.util.ArrayList<String> r = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
        if (r == null || r.isEmpty() || r.get(0) == null || r.get(0).trim().length() == 0) return;
        String t = Dictation.apply(r.get(0).trim());
        if (t.trim().length() == 0 && t.indexOf('\n') < 0) return;
        insertAtCursor(t);
    }

    /**
     * הדבקה מהלוח במקום הסמן (כמו בשליחה קלה): באנדרואיד 10+ הלוח נקרא רק כשהחלון בפוקוס, ומיד אחרי סגירת
     * התפריט הפוקוס עוד לא חזר - לכן ממתינים רגע ומנסים שוב לפני שמודיעים שאין מה להדביק. עובד גם ב-4.4.
     */
    void pasteFromClipboard(final EditText target, final int attempt) {
        CharSequence t = NoteActions.clipText(this);
        if (t == null || t.length() == 0) {
            if (attempt < 2) {
                handler.postDelayed(new Runnable() {
                    @Override public void run() { if (!done) pasteFromClipboard(target, attempt + 1); }
                }, 250);
                return;
            }
            toast("אין טקסט בלוח");
            return;
        }
        String text = t.toString();
        if (target == title) text = text.replace('\n', ' ');
        Editable ed = target.getText();
        int s = Math.max(0, Math.min(target.getSelectionStart(), target.getSelectionEnd()));
        int en = Math.max(s, Math.max(target.getSelectionStart(), target.getSelectionEnd()));
        if (target == body && ed.length() - (en - s) + text.length() > Limits.MAX_CHARS) {
            toast("הגעת למגבלה: " + Limits.MAX_CHARS + " תווים");
            return;
        }
        undo.breakRun();
        ed.replace(s, en, text);
        target.requestFocus();
        target.setSelection(Math.min(target.length(), s + text.length()));
        toast("הודבק");
    }

    /** הוספת טקסט במקום הסמן בגוף, עם רווח אם צריך. */
    void insertAtCursor(String text) {
        if (reading) setReading(false);
        Editable ed = body.getText();
        int s = Math.max(0, body.getSelectionStart()), en = Math.max(s, body.getSelectionEnd());
        String before = s > 0 ? String.valueOf(ed.charAt(s - 1)) : "";
        boolean space = before.length() > 0 && !before.equals(" ") && !before.equals("\n") && !text.startsWith("\n");
        String ins = (space ? " " : "") + text;
        if (ed.length() - (en - s) + ins.length() > Limits.MAX_CHARS) {
            toast("הגעת למגבלה: " + Limits.MAX_CHARS + " תווים");
            return;
        }
        undo.breakRun();
        ed.replace(s, en, ins);
        body.requestFocus();
        body.setSelection(Math.min(body.length(), s + ins.length()));
    }

    void readAloud() {
        String t = titleText();
        String text = t.length() > 0 ? t + ".\n" + bodyText() : bodyText();
        if (text.trim().length() == 0) {
            toast("הפתק ריק");
            return;
        }
        if (speaker == null) speaker = new Speaker(this);
        toast("מקריא. כל מקש עוצר");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        speaker.speak(text, new Speaker.Listener() {
            @Override public void onDone() {
                runOnUiThread(new Runnable() {
                    @Override public void run() { screenMayDim(); }
                });
            }
        });
    }

    private void screenMayDim() {
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override protected void onStop() {
        if (speaker != null) speaker.stop();
        screenMayDim();
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (speaker != null) speaker.shutdown();
        super.onDestroy();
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
