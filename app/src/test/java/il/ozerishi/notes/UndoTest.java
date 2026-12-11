package il.ozerishi.notes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

/** ביטול שינוי: רצפי הקלדה, וקובץ ההיסטוריה (תקף רק כשהפתק לא השתנה). */
public class UndoTest {

    @Test public void runs() {
        Undo u = new Undo();
        u.beforeChange("", "", 0, 10_000);   // רצף ראשון: נשמר המצב הריק
        u.beforeChange("", "א", 1, 10_500);  // אותו רצף
        u.beforeChange("", "אב", 2, 20_000); // רצף חדש
        assertEquals(2, u.steps.size());
        assertEquals("אב", u.pop().body);
        assertEquals("", u.pop().body);
        assertFalse(u.canUndo());
    }

    @Test public void persisted() {
        Undo u = new Undo();
        u.push(new Undo.Step("כ", "שורה \"1\"\nשורה 2", 3));
        String js = Undo.toJson(u.steps, "כ", "עכשיו");
        List<Undo.Step> back = Undo.fromJson(js, "כ", "עכשיו");
        assertEquals(1, back.size());
        assertEquals("שורה \"1\"\nשורה 2", back.get(0).body);
        assertEquals(3, back.get(0).cursor);
        assertTrue(Undo.fromJson(js, "כ", "השתנה בינתיים").isEmpty());
    }
}
