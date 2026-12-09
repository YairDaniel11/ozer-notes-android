package il.ozerishi.notes;

import android.os.Bundle;
import android.view.KeyEvent;
import android.widget.ScrollView;
import android.widget.TextView;

/** בדיקת מקשים: מציג את הקוד והשם של כל מקש שנלחץ. חזרה פעמיים ברצף - יציאה. */
public final class KeyTestActivity extends BaseActivity {
    private TextView log;
    private ScrollView sv;
    private int backs;
    private final StringBuilder lines = new StringBuilder();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        sv = new ScrollView(this);
        log = ui.text("לחץ על מקש כלשהו.\nחזרה פעמיים ברצף - יציאה.\n", 16, ui.onSurface, false);
        log.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12));
        sv.addView(log);
        setScreen("בדיקת מקשים", sv);
        softkeys.set("", "", "");
    }

    @Override void onSoftLeft() {
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        int code = e.getKeyCode();
        if (code == KeyEvent.KEYCODE_BACK) {
            if (e.getRepeatCount() == 0 && ++backs >= 2) {
                finish();
                return true;
            }
        } else {
            backs = 0;
        }
        lines.insert(0, code + "  " + KeyEvent.keyCodeToString(code) + (e.getRepeatCount() > 0 ? "  (חזרה " + e.getRepeatCount() + ")" : "") + "\n");
        if (lines.length() > 4000) lines.setLength(4000);
        log.setText(lines.toString());
        sv.scrollTo(0, 0);
        return true;
    }
}
