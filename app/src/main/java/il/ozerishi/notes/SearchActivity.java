package il.ozerishi.notes;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * חיפוש בכותרת ובתוכן. התוצאות מתעדכנות תוך כדי הקלדה (השהיה של 300ms). כל תוצאה מציגה את התיקייה
 * וקטע סביב ההתאמה; אישור פותח את הפתק עם הסמן במקום ההתאמה.
 */
public final class SearchActivity extends BaseActivity {
    private NoteStore store;
    private EditText query;
    private ListView list;
    private TextView status;
    private String folder = "";
    private boolean onlyFolder;
    private final List<Note> results = new ArrayList<>();
    private final Handler handler = new Handler();
    private final Adapter adapter = new Adapter();
    private String lastQ = "";

    private final Runnable run = new Runnable() {
        @Override public void run() {
            search();
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = NoteStore.get(this);
        String f = getIntent().getStringExtra(MainActivity.EXTRA_FOLDER);
        folder = f == null ? "" : f;

        LinearLayout col = ui.column();
        col.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), 0);
        query = new EditText(this);
        query.setSingleLine(true);
        query.setHint("מה לחפש?");
        query.setTextColor(ui.onSurface);
        query.setHintTextColor(ui.onSurfaceVariant);
        query.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17 * ui.scale);
        query.setBackgroundDrawable(ui.states(ui.surfaceContainer, ui.onSurface, 12));
        query.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        col.addView(query, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        status = ui.text("", 13, ui.onSurfaceVariant, false);
        status.setPadding(ui.dp(6), ui.dp(4), ui.dp(6), ui.dp(4));
        col.addView(status);
        list = new ListView(this);
        list.setItemsCanFocus(false);
        list.setSelector(ui.ghost(14));
        list.setDrawSelectorOnTop(true);
        list.setDivider(new android.graphics.drawable.ColorDrawable(Ui.alpha(ui.outline, 0.35f)));
        list.setDividerHeight(1);
        list.setCacheColorHint(0);
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                open(pos);
            }
        });
        col.addView(list, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setScreen("חיפוש", col);
        query.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void afterTextChanged(Editable e) {
                handler.removeCallbacks(run);
                handler.postDelayed(run, 300);
                updateSoftkeys();
            }
        });
        query.requestFocus();
        updateStatus();
        updateSoftkeys();
    }

    @Override protected void onResume() {
        super.onResume();
        if (lastQ.length() > 0) search();
    }

    private void search() {
        String q = query.getText().toString().trim();
        lastQ = q;
        results.clear();
        if (q.length() > 0) results.addAll(store.search(q, onlyFolder ? folder : null, 200));
        adapter.notifyDataSetChanged();
        updateStatus();
    }

    private void updateStatus() {
        String scope = onlyFolder ? "בתיקייה הנוכחית" : "בכל התיקיות";
        if (lastQ.length() == 0) status.setText("חיפוש בכותרת ובתוכן, " + scope + ". חץ למטה - לתוצאות.");
        else status.setText(results.isEmpty() ? "לא נמצא (" + scope + ")" : (results.size() == 1 ? "תוצאה אחת" : results.size() + (results.size() >= 200 ? "+" : "") + " תוצאות") + ", " + scope);
    }

    private void updateSoftkeys() {
        boolean inField = query.hasFocus();
        softkeys.set("אפשרויות", inField ? "" : "פתיחה",
                inField && query.getSelectionStart() > 0 ? "מחיקה" : "חזרה");
    }

    private void open(int pos) {
        if (pos < 0 || pos >= results.size()) return;
        Note n = results.get(pos);
        int at = n.body.toLowerCase(Locale.ROOT).indexOf(lastQ.toLowerCase(Locale.ROOT));
        Intent i = new Intent(this, EditorActivity.class).putExtra(EditorActivity.EXTRA_UID, n.uid);
        if (at >= 0) i.putExtra(EditorActivity.EXTRA_CURSOR, at);
        startActivity(i);
    }

    @Override void onSoftLeft() {
        Actions a = new Actions();
        if (folder.length() > 0) {
            a.add(onlyFolder ? "חיפוש בכל התיקיות" : "חיפוש רק בתיקייה הנוכחית", new Runnable() {
                @Override public void run() {
                    onlyFolder = !onlyFolder;
                    search();
                }
            });
        }
        a.add("ניקוי החיפוש", new Runnable() {
            @Override public void run() {
                query.setText("");
                query.requestFocus();
            }
        });
        a.show(ui, "חיפוש");
    }

    @Override void onSoftCenter() {
        if (list.hasFocus()) open(list.getSelectedItemPosition());
    }

    @Override void onSoftRightKey(int repeat) {
        if (query.hasFocus() && query.getSelectionStart() > 0) {
            int s = query.getSelectionStart(), e = query.getSelectionEnd();
            query.getText().delete(e > s ? s : s - 1, Math.max(s, e));
        } else if (repeat == 0) {
            finish();
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_UP) updateSoftkeys();
        return super.dispatchKeyEvent(e);
    }

    /** קטע סביב ההתאמה, בשורה אחת. */
    static String around(String body, String q) {
        String b = body == null ? "" : body;
        int at = b.toLowerCase(Locale.ROOT).indexOf(q.toLowerCase(Locale.ROOT));
        if (at < 0) at = 0;
        int from = Math.max(0, at - 30), to = Math.min(b.length(), at + q.length() + 70);
        String s = b.substring(from, to).replace('\n', ' ').replaceAll("\\s+", " ").trim();
        return (from > 0 ? "…" : "") + s + (to < b.length() ? "…" : "");
    }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return results.size(); }
        @Override public Object getItem(int i) { return results.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int pos, View convert, ViewGroup parent) {
            LinearLayout v;
            TextView t, s;
            if (convert instanceof LinearLayout) {
                v = (LinearLayout) convert;
                t = (TextView) v.getChildAt(0);
                s = (TextView) v.getChildAt(1);
            } else {
                v = ui.column();
                v.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
                t = ui.text("", 16, ui.onSurface, true);
                t.setSingleLine(true);
                t.setEllipsize(TextUtils.TruncateAt.END);
                s = ui.text("", 14, ui.onSurfaceVariant, false);
                s.setMaxLines(2);
                s.setEllipsize(TextUtils.TruncateAt.END);
                v.addView(t);
                v.addView(s);
            }
            Note n = results.get(pos);
            String where = "";
            if (n.folder.length() > 0) {
                Folder f = store.folderByUid(n.folder, true);
                if (f != null) where = " · " + f.name;
            }
            t.setText((n.pinned ? "★ " : "") + n.displayTitle() + where);
            s.setText(around(n.body, lastQ));
            return v;
        }
    }
}
