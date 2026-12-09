package il.ozerishi.notes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

/** ייבוא Ozer/notes.txt וחלוקת טקסט להקראה. */
public class ImportTest {

    @Test public void ozerNotes() {
        String file = "1700000000000\tלקנות חלב\r\nשורה פגומה\nabc\tלא מספר\n1700000001000\t  \n1700000002000\tלהתקשר לחשמלאי\n";
        List<Note> l = OzerImport.parse(file);
        assertEquals(2, l.size());
        assertEquals("לקנות חלב", l.get(0).body);
        assertEquals(1700000000000L, l.get(0).created);
        assertEquals("ozer", l.get(0).source);
        // uid יציב: ייבוא חוזר מזהה את אותו פתק
        assertEquals(l.get(1).uid, OzerImport.parse(file).get(1).uid);
        assertTrue(l.get(0).uid.startsWith("ozer-1700000000000-"));
    }

    @Test public void chunks() {
        List<String> c = Speaker.chunks("משפט ראשון שהוא די ארוך. משפט שני שגם הוא ארוך!\nשורה");
        assertEquals(3, c.size());
        assertEquals("משפט ראשון שהוא די ארוך.", c.get(0));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 700; i++) sb.append('א');
        for (String s : Speaker.chunks(sb.toString())) assertTrue(s.length() <= 300);
    }
}
