package il.ozerishi.notes;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * תזכורת לפתק: AlarmManager (מדויק ככל שהגרסה מרשה) והתראה שפותחת את הפתק.
 * המועד נשמר ב-remind_at; אחרי שהתזכורת הוצגה הוא מתאפס. תזמון מחדש אחרי הפעלה, שינוי שעה ועדכון.
 */
final class Reminders {
    private Reminders() {}

    static final String ACTION_FIRE = "il.ozerishi.notes.REMIND";
    private static final String CHANNEL = "reminders";

    private static int code(String uid) {
        return uid.hashCode() & 0x7FFFFFFF;
    }

    private static PendingIntent pending(Context c, String uid, boolean create) {
        Intent i = new Intent(c, Receiver.class).setAction(ACTION_FIRE).putExtra("uid", uid);
        int flags = create ? PendingIntent.FLAG_UPDATE_CURRENT : PendingIntent.FLAG_NO_CREATE;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, code(uid), i, flags);
    }

    /** קביעה (at > 0) או ביטול (at = 0) של התזכורת לפתק. */
    static void set(Context c, String uid, long at) {
        NoteStore.get(c).setRemind(uid, at);
        if (at > 0) schedule(c, uid, at);
        else cancel(c, uid);
    }

    static void schedule(Context c, String uid, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = pending(c, uid, true);
        long when = Math.max(at, System.currentTimeMillis() + 1000);
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            } else if (Build.VERSION.SDK_INT >= 23) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, when, pi);
            }
        } catch (SecurityException e) {
            am.set(AlarmManager.RTC_WAKEUP, when, pi);
        }
    }

    static void cancel(Context c, String uid) {
        PendingIntent pi = pending(c, uid, false);
        if (pi == null) return;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(pi);
        pi.cancel();
    }

    /** תזמון מחדש של כל התזכורות מהמסד (תזכורת שהוחמצה - מוצגת מיד). */
    static void rescheduleAll(Context c) {
        for (Note n : NoteStore.get(c).withReminders()) schedule(c, n.uid, n.remindAt);
    }

    public static final class Receiver extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent intent) {
            String a = intent.getAction();
            Files.initLog(c);
            if (!ACTION_FIRE.equals(a)) {
                // אתחול, שינוי שעה/אזור זמן, עדכון האפליקציה
                rescheduleAll(c);
                return;
            }
            String uid = intent.getStringExtra("uid");
            if (uid == null) return;
            NoteStore s = NoteStore.get(c);
            Note n = s.byUid(uid);
            if (n == null || n.deletedAt > 0 || n.remindAt == 0) return;
            s.setRemind(uid, 0);
            post(c, n);
        }
    }

    @SuppressWarnings("deprecation")
    static void post(Context c, Note n) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "תזכורות לפתקים", NotificationManager.IMPORTANCE_HIGH));
            b = new Notification.Builder(c, CHANNEL);
        } else {
            b = new Notification.Builder(c);
            b.setDefaults(Notification.DEFAULT_ALL);
            b.setPriority(Notification.PRIORITY_HIGH);
        }
        Intent main = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        Intent edit = new Intent(c, EditorActivity.class).putExtra(EditorActivity.EXTRA_UID, n.uid);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        String text = n.snippet(200);
        b.setSmallIcon(R.drawable.ic_notify)
                .setContentTitle("תזכורת: " + n.displayTitle())
                .setContentText(text.length() > 0 ? text : "פתק בפנקס")
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivities(c, code(n.uid), new Intent[]{main, edit}, flags));
        android.graphics.Bitmap big = appIcon(c);
        if (big != null) b.setLargeIcon(big);
        if (Build.VERSION.SDK_INT >= 16) b.setStyle(new Notification.BigTextStyle().bigText(text));
        nm.notify(code(n.uid), b.build());
    }

    /** אייקון האפליקציה בצבע, כדי שההתראה תיראה כמו הפנקס ולא רק כסמל לבן קטן. */
    private static android.graphics.Bitmap appIcon(Context c) {
        try {
            android.graphics.drawable.Drawable d = c.getPackageManager().getApplicationIcon(c.getPackageName());
            int size = Math.round(48 * c.getResources().getDisplayMetrics().density);
            android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(bm);
            d.setBounds(0, 0, size, size);
            d.draw(cv);
            return bm;
        } catch (Throwable t) {
            return null;
        }
    }
}
