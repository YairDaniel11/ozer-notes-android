package il.ozerishi.notes;

/** משימות בפתיחת המסך הראשי: ניקוי הסל, הצעה לשחזר טיוטה, ובדיקת עדכון. */
final class Startup {
    private Startup() {}

    static void run(final MainActivity a) {
        try {
            NoteStore.get(a).purgeOld(Prefs.TRASH_DAYS[Math.max(0, Math.min(Prefs.TRASH_DAYS.length - 1, Prefs.trashKeep(a)))]);
        } catch (Throwable t) {
            Files.log("ניקוי הסל: " + t);
        }
        try {
            Reminders.rescheduleAll(a);
        } catch (Throwable t) {
            Files.log("תזמון תזכורות: " + t);
        }
        // פתיחה ראשונה: ייבוא הפתקים של העוזר (באנדרואיד 6-10 רק אם כבר יש הרשאת אחסון; אחרת - מההגדרות)
        if (!Prefs.ozerImported(a)) {
            boolean can = android.os.Build.VERSION.SDK_INT < 23 || android.os.Build.VERSION.SDK_INT > 29
                    || a.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED;
            if (can) {
                Prefs.setOzerImported(a, true);
                try {
                    int[] r = OzerImport.run(a);
                    if (r[0] > 0) a.toast("יובאו " + r[0] + " פתקים מעוזר אישי");
                } catch (Throwable t) {
                    Files.log("ייבוא ראשון מהעוזר: " + t);
                }
            }
        }
        Backup.auto(a);
        if (!offerDraft(a)) Updater.autoCheck(a, a.ui);
    }

    /** טיוטה שלא נשמרה (האפליקציה נסגרה באמצע עריכה): שחזור או מחיקה. */
    private static boolean offerDraft(final MainActivity a) {
        final Drafts.Draft d = Drafts.load(a);
        if (d == null) return false;
        String what = Note.displayTitle(d.title, d.body);
        a.ui.choose("טיוטה שלא נשמרה: " + what, new String[]{"שחזור הטיוטה", "מחיקת הטיוטה", "אחר כך"}, -1, new Ui.OnChoose() {
            @Override public void onChoose(int i) {
                if (i == 0) a.openDraft();
                else if (i == 1) Drafts.clear(a);
            }
        });
        return true;
    }
}
