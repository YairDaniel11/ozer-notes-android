package il.ozerishi.notes;

/** תיקייה (רמה אחת, כמו בפנקס המקורי). */
final class Folder {
    long id;
    String uid = "";
    String name = "";
    long created;
    long deletedAt;
    /** מספר הפתקים הפעילים בתיקייה (ברשימה). */
    int count;
}
