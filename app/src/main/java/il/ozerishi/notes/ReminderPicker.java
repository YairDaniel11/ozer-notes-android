package il.ozerishi.notes;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;

/**
 * בחירת מועד לתזכורת, מותאמת למקשים: קודם בחירות מהירות, ואז (אם רוצים) חמישה שדות - יום, חודש, שנה,
 * שעה, דקה. חץ למעלה/למטה משנה ערך, ספרות מקלידות, ימינה/שמאלה עוברים שדה, אישור קובע.
 */
final class ReminderPicker {
    private ReminderPicker() {}

    interface OnTime {
        /** at = 0 - ביטול התזכורת. */
        void onTime(long at);
    }

    static void show(final BaseActivity a, long current, final OnTime cb) {
        final Calendar now = Calendar.getInstance();
        final long[] times = new long[4];
        String[] labels;
        Calendar hour = (Calendar) now.clone();
        hour.add(Calendar.HOUR_OF_DAY, 1);
        times[0] = hour.getTimeInMillis();
        Calendar evening = at(now, 0, 20, 0);
        boolean hasEvening = evening.after(now);
        times[1] = evening.getTimeInMillis();
        times[2] = at(now, 1, 8, 0).getTimeInMillis();
        java.util.List<String> l = new java.util.ArrayList<>();
        final java.util.List<Long> vals = new java.util.ArrayList<>();
        l.add("בעוד שעה (" + Dates.time(hour) + ")");
        vals.add(times[0]);
        if (hasEvening) {
            l.add("הערב ב-20:00");
            vals.add(times[1]);
        }
        l.add("מחר ב-08:00");
        vals.add(times[2]);
        l.add("מועד אחר...");
        vals.add(-1L);
        if (current > 0) {
            l.add("ביטול התזכורת");
            vals.add(0L);
        }
        labels = l.toArray(new String[0]);
        final long base = current > System.currentTimeMillis() ? current : times[2];
        a.ui.choose(current > 0 ? "תזכורת: " + Dates.full(current) : "תזכורת לפתק", labels, -1, new Ui.OnChoose() {
            @Override public void onChoose(int i) {
                long v = vals.get(i);
                if (v == -1L) custom(a, base, cb);
                else cb.onTime(v);
            }
        });
    }

    private static Calendar at(Calendar from, int addDays, int h, int m) {
        Calendar c = (Calendar) from.clone();
        c.add(Calendar.DAY_OF_MONTH, addDays);
        c.set(Calendar.HOUR_OF_DAY, h);
        c.set(Calendar.MINUTE, m);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    /** שדה אחד: ערך, טווח, ומאגר ספרות שהוקלדו. */
    private static final class Spin {
        int value, min, max, width;
        TextView view;
        String typed = "";

        void show() {
            String s = String.valueOf(value);
            while (s.length() < width) s = "0" + s;
            view.setText(s);
        }
    }

    private static void custom(final BaseActivity a, long start, final OnTime cb) {
        final Ui ui = a.ui;
        final Calendar c = Calendar.getInstance();
        c.setTimeInMillis(start);
        final Spin[] f = new Spin[5];
        int[][] spec = {
                {c.get(Calendar.DAY_OF_MONTH), 1, 31, 2},
                {c.get(Calendar.MONTH) + 1, 1, 12, 2},
                {c.get(Calendar.YEAR), c.get(Calendar.YEAR) - 1, c.get(Calendar.YEAR) + 10, 4},
                {c.get(Calendar.HOUR_OF_DAY), 0, 23, 2},
                {c.get(Calendar.MINUTE), 0, 59, 2}};

        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = ui.column();
        box.setBackgroundDrawable(ui.shape(ui.surfaceHigh, 28));
        box.setPadding(ui.dp(12), ui.dp(16), ui.dp(12), ui.dp(12));
        if (Build.VERSION.SDK_INT >= 17) box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        TextView title = ui.text("מועד התזכורת", 20, ui.onSurface, true);
        title.setPadding(ui.dp(8), 0, ui.dp(8), ui.dp(4));
        box.addView(title);
        final TextView preview = ui.text("", 14, ui.primary, false);
        preview.setPadding(ui.dp(8), 0, ui.dp(8), ui.dp(8));
        box.addView(preview);

        // השדות בסדר הקריאה של תאריך ושעה: יום/חודש/שנה  שעה:דקה (שורה LTR - חץ ימינה = השדה הבא)
        LinearLayout row = ui.row();
        if (Build.VERSION.SDK_INT >= 17) row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setGravity(Gravity.CENTER);
        String[] seps = {"/", "/", "  ", ":", ""};
        final String[] names = {"יום", "חודש", "שנה", "שעה", "דקה"};

        final Runnable refresh = new Runnable() {
            @Override public void run() {
                int max = daysIn(f[2].value, f[1].value);
                if (f[0].value > max) f[0].value = max;
                f[0].max = max;
                for (Spin s : f) s.show();
                Calendar t = build(f);
                preview.setText(Dates.full(t.getTimeInMillis()) + " · " + Dates.hebFull(t.getTimeInMillis())
                        + (t.getTimeInMillis() <= System.currentTimeMillis() ? "  (עבר)" : ""));
            }
        };

        final Runnable commit = new Runnable() {
            @Override public void run() {
                long t = build(f).getTimeInMillis();
                if (t <= System.currentTimeMillis()) {
                    a.toast("המועד כבר עבר");
                    return;
                }
                d.dismiss();
                cb.onTime(t);
            }
        };

        // בקצוות השורה: שמאלה מהיום - "קביעה", ימינה מהדקה - "ביטול" (למטה בשדה משנה את הערך)
        final View[] edge = new View[2];
        for (int i = 0; i < 5; i++) {
            final Spin s = new Spin();
            s.value = spec[i][0];
            s.min = spec[i][1];
            s.max = spec[i][2];
            s.width = spec[i][3];
            s.view = ui.text("", 22, ui.onSurface, true);
            s.view.setGravity(Gravity.CENTER);
            s.view.setFocusable(true);
            s.view.setFocusableInTouchMode(true);
            s.view.setBackgroundDrawable(ui.states(ui.surfaceContainer, ui.onSurface, 10));
            s.view.setPadding(ui.dp(6), ui.dp(8), ui.dp(6), ui.dp(8));
            s.view.setMinWidth(ui.dp(s.width == 4 ? 64 : 42));
            s.view.setContentDescription(names[i]);
            final int idx = i;
            s.view.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean has) {
                    s.typed = "";
                }
            });
            s.view.setOnKeyListener(new View.OnKeyListener() {
                @Override public boolean onKey(View v, int code, KeyEvent e) {
                    if (e.getAction() != KeyEvent.ACTION_DOWN) {
                        return code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
                                || (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9)
                                || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_LEFT && idx == 0 && edge[0] != null) {
                        edge[0].requestFocus();
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_RIGHT && idx == 4 && edge[1] != null) {
                        edge[1].requestFocus();
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) {
                        int dlt = code == KeyEvent.KEYCODE_DPAD_UP ? 1 : -1;
                        s.value += dlt;
                        if (s.value > s.max) s.value = s.min;
                        if (s.value < s.min) s.value = s.max;
                        s.typed = "";
                        refresh.run();
                        return true;
                    }
                    if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) {
                        s.typed += (char) ('0' + code - KeyEvent.KEYCODE_0);
                        int v2 = Integer.parseInt(s.typed);
                        if (s.typed.length() >= s.width) {
                            s.value = Math.max(s.min, Math.min(s.max, v2));
                            s.typed = "";
                            if (idx < 4) f[idx + 1].view.requestFocus();
                        } else if (v2 <= s.max) {
                            s.value = Math.max(s.min, v2);
                        }
                        refresh.run();
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                        commit.run();
                        return true;
                    }
                    return false;
                }
            });
            f[i] = s;
            row.addView(s.view, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (seps[i].length() > 0) row.addView(ui.text(seps[i], 20, ui.onSurfaceVariant, true));
        }
        // במסך צר (240 פיקסלים, או טקסט גדול) חמשת השדות לא נכנסים: גלילה אופקית, שעוקבת אחרי השדה הממוקד
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(a);
        if (Build.VERSION.SDK_INT >= 17) hs.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        hs.setFillViewport(true);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(row, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(hs, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView help = ui.text("חצים למעלה/למטה - שינוי, ספרות - הקלדה, ימינה/שמאלה - מעבר (ובקצה - לכפתורים), אישור - קביעה", 12, ui.onSurfaceVariant, false);
        help.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(4));
        box.addView(help);

        // כפתורים למגע: + / - לשדה הממוקד; מתחת - קביעה (משמאל) וביטול (מימין), חצי-חצי
        LinearLayout steps = ui.row();
        steps.setGravity(Gravity.CENTER);
        TextView plus = ui.tonal("+"), minus = ui.tonal("−"), ok = ui.filled("קביעה"), cancel = ui.tonal("ביטול");
        plus.setFocusable(false);
        minus.setFocusable(false);
        View.OnClickListener step = new View.OnClickListener() {
            @Override public void onClick(View v) {
                View cur = d.getCurrentFocus();
                for (Spin s : f) {
                    if (s.view == cur) {
                        s.view.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, v.getTag() == null ? KeyEvent.KEYCODE_DPAD_UP : KeyEvent.KEYCODE_DPAD_DOWN));
                    }
                }
            }
        };
        minus.setTag("minus");
        plus.setContentDescription("הגדלת השדה");
        minus.setContentDescription("הקטנת השדה");
        plus.setOnClickListener(step);
        minus.setOnClickListener(step);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                commit.run();
            }
        });
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        LinearLayout.LayoutParams gap = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gap.setMargins(ui.dp(4), 0, ui.dp(4), 0);
        steps.addView(plus, gap);
        steps.addView(minus, gap);
        box.addView(steps);
        edge[0] = ok;
        edge[1] = cancel;
        LinearLayout bar = ui.pair(ok, cancel);
        bar.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), 0);
        box.addView(bar);

        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (a.getResources().getDisplayMetrics().widthPixels * 0.94f), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        refresh.run();
        d.show();
        f[3].view.requestFocus();
    }

    private static int daysIn(int year, int month) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month - 1, 1);
        return c.getActualMaximum(Calendar.DAY_OF_MONTH);
    }

    private static Calendar build(Spin[] f) {
        Calendar t = Calendar.getInstance();
        t.clear();
        t.set(f[2].value, f[1].value - 1, Math.min(f[0].value, daysIn(f[2].value, f[1].value)), f[3].value, f[4].value, 0);
        return t;
    }
}
