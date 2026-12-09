package il.ozerishi.notes;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * בסיס לכל המסכים: ערכת הנושא, פס כותרת, סרגל מקשים, ותרגום מקשים לפעולות במקום אחד:
 * תוכנה שמאלי / תפריט = אפשרויות; תוכנה ימני = הפעולה הימנית (חזרה/מחיקה); חזרה = onBackPressed.
 */
abstract class BaseActivity extends Activity implements Softkeys.OnKey {
    Ui ui;
    Softkeys softkeys;
    TextView titleView;
    LinearLayout screen;

    /** עולה בכל שינוי עיצוב בהגדרות; מסך שנבנה בגרסה קודמת נבנה מחדש כשהוא חוזר לקדמה. */
    static int styleVersion;
    private int myStyle;

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        super.onCreate(b);
        Files.initLog(this);
        myStyle = styleVersion;
        ui = new Ui(this);
        ui.styleWindow(this);
    }

    @Override protected void onResume() {
        super.onResume();
        if (myStyle != styleVersion) recreate();
    }

    /** בונה את המסך: כותרת (אם title לא null), תוכן שממלא את המקום, וסרגל המקשים. */
    void setScreen(String title, View content) {
        screen = ui.column();
        screen.setBackgroundColor(ui.surface);
        if (Build.VERSION.SDK_INT >= 35) screen.setFitsSystemWindows(true);
        if (title != null) {
            titleView = ui.text(title, 18, ui.onSurface, true);
            titleView.setSingleLine(true);
            titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            titleView.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(6));
            titleView.setBackgroundColor(ui.surfaceContainer);
            screen.addView(titleView, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        screen.addView(content, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        softkeys = new Softkeys(this, ui, this);
        screen.addView(softkeys, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(screen);
    }

    void setTitleText(String t) {
        if (titleView != null) titleView.setText(t);
    }

    /** מקש תוכנה שמאלי / תפריט. */
    abstract void onSoftLeft();

    /** אמצע: ברירת מחדל - כמו אישור על הפריט הממוקד. */
    void onSoftCenter() {
        View f = getCurrentFocus();
        if (f != null) f.performClick();
    }

    /** מקש תוכנה ימני. ברירת מחדל - חזרה. */
    void onSoftRight() {
        onBackPressed();
    }

    @Override public void onSoftkey(int which) {
        if (which == Softkeys.LEFT) onSoftLeft();
        else if (which == Softkeys.CENTER) onSoftCenter();
        else onSoftRight();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.KEYCODE_SOFT_LEFT || code == KeyEvent.KEYCODE_MENU) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) onSoftLeft();
            return true;
        }
        if (code == KeyEvent.KEYCODE_SOFT_RIGHT) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) onSoftRightKey(e.getRepeatCount());
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    /** מקש ימני פיזי (עם חזרות בהחזקה). ברירת מחדל - רק בלחיצה הראשונה. */
    void onSoftRightKey(int repeat) {
        if (repeat == 0) onSoftRight();
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
