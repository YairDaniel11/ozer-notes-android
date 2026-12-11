package il.ozerishi.notes;

import java.util.Calendar;

/** הצגת תאריכים: לועזי קצר, ועברי (HebDate) לצידו. */
final class Dates {
    private Dates() {}

    private static final String[] DAYS = {"א'", "ב'", "ג'", "ד'", "ה'", "ו'", "שבת"};

    private static String two(int n) {
        return n < 10 ? "0" + n : String.valueOf(n);
    }

    static String time(Calendar c) {
        return two(c.get(Calendar.HOUR_OF_DAY)) + ":" + two(c.get(Calendar.MINUTE));
    }

    /** ברשימה: היום - שעה; אתמול; השנה - יום/חודש; אחרת - יום/חודש/שנה. */
    static String shortDate(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        Calendar now = Calendar.getInstance();
        if (sameDay(c, now)) return time(c);
        Calendar y = (Calendar) now.clone();
        y.add(Calendar.DAY_OF_MONTH, -1);
        if (sameDay(c, y)) return "אתמול";
        String d = c.get(Calendar.DAY_OF_MONTH) + "/" + (c.get(Calendar.MONTH) + 1);
        if (c.get(Calendar.YEAR) == now.get(Calendar.YEAR)) return d;
        return d + "/" + (c.get(Calendar.YEAR) % 100);
    }

    /** מועד קרוב עם שעה (לתזכורות): "היום 20:00", "מחר 08:00", "13/12 09:30". */
    static String when(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        Calendar now = Calendar.getInstance();
        if (sameDay(c, now)) return "היום " + time(c);
        Calendar t = (Calendar) now.clone();
        t.add(Calendar.DAY_OF_MONTH, 1);
        if (sameDay(c, t)) return "מחר " + time(c);
        String d = c.get(Calendar.DAY_OF_MONTH) + "/" + (c.get(Calendar.MONTH) + 1);
        if (c.get(Calendar.YEAR) != now.get(Calendar.YEAR)) d += "/" + (c.get(Calendar.YEAR) % 100);
        return d + " " + time(c);
    }

    /** יום/חודש/שנה ושעה, למשל "יום ד' 9/12/2026 14:30". */
    static String full(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        int dow = c.get(Calendar.DAY_OF_WEEK) - 1;
        return (dow == 6 ? "שבת" : "יום " + DAYS[dow]) + " " + c.get(Calendar.DAY_OF_MONTH) + "/" + (c.get(Calendar.MONTH) + 1)
                + "/" + c.get(Calendar.YEAR) + " " + time(c);
    }

    /** תאריך עברי בלי שנה, למשל ט' בכסלו. */
    static String hebShort(long ms) {
        HebDate h = heb(ms);
        return HebDate.gematria(h.day) + " ב" + h.monthName();
    }

    /** תאריך עברי מלא, למשל ט' בכסלו תשפ"ז. */
    static String hebFull(long ms) {
        return heb(ms).toString();
    }

    private static HebDate heb(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return HebDate.of(c);
    }

    static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }
}
