package il.ozerishi.notes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** פונקציות טהורות: כותרת לתצוגה, טיוטה, בריחה ב-LIKE, קטע סביב התאמה. */
public class NotesPureTest {

    @Test public void displayTitle() {
        assertEquals("כותרת", Note.displayTitle(" כותרת ", "גוף"));
        assertEquals("שורה ראשונה", Note.displayTitle("", "שורה ראשונה\nשנייה"));
        assertEquals("חלב", Note.displayTitle("", "[ ] חלב\n[x] לחם"));
        assertEquals("(פתק ריק)", Note.displayTitle("", "  "));
    }

    @Test public void snippet() {
        Note n = new Note();
        n.title = "";
        n.body = "כותרת\nשורה  שנייה\nשלישית";
        assertEquals("שורה שנייה שלישית", n.snippet(100));
        n.title = "כ";
        assertEquals("כותרת שורה שנייה שלישית", n.snippet(100));
    }

    @Test public void draftRoundTrip() {
        Drafts.Draft d = new Drafts.Draft();
        d.uid = "abc";
        d.folder = "f1";
        d.title = "שורה\nעם ירידה";
        d.body = "גוף\nבכמה\nשורות\n";
        d.cursor = 7;
        Drafts.Draft p = Drafts.parse(Drafts.format(d));
        assertEquals("abc", p.uid);
        assertEquals("f1", p.folder);
        assertEquals("שורה עם ירידה", p.title);
        assertEquals("גוף\nבכמה\nשורות\n", p.body);
        assertEquals(7, p.cursor);
        assertNull(Drafts.parse("זבל"));
    }

    @Test public void likeEscape() {
        assertEquals("50\\% הנחה\\_\\\\", NoteStore.likeEscape("50% הנחה_\\"));
    }

    @Test public void around() {
        assertEquals("לקנות חלב מחר", SearchActivity.around("לקנות חלב מחר", "חלב"));
        String longBody = "0123456789012345678901234567890123456789 חלב";
        assertEquals("…" + longBody.substring(longBody.indexOf("חלב") - 30).trim(), SearchActivity.around(longBody, "חלב"));
    }
}
