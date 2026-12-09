package il.ozerishi.notes;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** רשימות סימון: ספירה, הפיכת סימון, הוספת פריט ומחיקת מסומנים. */
public class ChecklistTest {

    @Test public void counts() {
        String b = "קניות\n[ ] חלב\n[x] לחם\n[X] ביצים\n  [ ] גבינה\nסתם שורה\n☑ שמן\n☐ סוכר";
        assertArrayEquals(new int[]{3, 6}, Checklist.count(b));
        assertArrayEquals(new int[]{0, 0}, Checklist.count("בלי רשימה"));
        assertArrayEquals(new int[]{0, 0}, Checklist.count(""));
    }

    @Test public void state() {
        assertEquals(1, Checklist.state("[ ] חלב"));
        assertEquals(2, Checklist.state("[x] חלב"));
        assertEquals(0, Checklist.state("חלב [ ]"));
        assertEquals("חלב", Checklist.stripBox("[x] חלב"));
        assertEquals("חלב", Checklist.stripBox("☐ חלב"));
        assertEquals("חלב", Checklist.stripBox("חלב"));
    }

    @Test public void toggle() {
        String t = "א\n[ ] חלב\nב";
        String[] r = Checklist.toggle(t, 4); // באמצע השורה השנייה
        assertEquals("א\n[x] חלב\nב", r[0]);
        r = Checklist.toggle(r[0], 4);
        assertEquals(t, r[0]);
        r = Checklist.toggle("שורה", 0); // שורה רגילה הופכת לפריט פתוח
        assertEquals("[ ] שורה", r[0]);
        assertEquals("4", r[1]);
    }

    @Test public void addItem() {
        String[] r = Checklist.addItem("", 0);
        assertEquals("[ ] ", r[0]);
        assertEquals("4", r[1]);
        r = Checklist.addItem("[ ] חלב", 7);
        assertEquals("[ ] חלב\n[ ] ", r[0]);
        assertEquals(String.valueOf(r[0].length()), r[1]);
    }

    @Test public void removeDone() {
        assertEquals("קניות\n[ ] חלב", Checklist.removeDone("קניות\n[x] לחם\n[ ] חלב\n[x] ביצים"));
    }
}
