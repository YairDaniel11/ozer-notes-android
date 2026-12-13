package il.ozerishi.notes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

/** גיבוי: כתיבה וקריאה חוזרת שומרות כל שדה; קובץ זר או פגום נדחה. */
public class BackupTest {

    @Test public void roundTrip() throws Exception {
        Folder f = new Folder();
        f.uid = "f1";
        f.name = "קניות \"בבית\"";
        f.created = 100;
        Note n = new Note();
        n.uid = "n1";
        n.folder = "f1";
        n.title = "רשימה";
        n.body = "[ ] חלב\n[x] לחם\\ \t סוף";
        n.created = 1000;
        n.updated = 2000;
        n.pinned = true;
        n.color = 3;
        n.remindAt = 3000;
        n.deletedAt = 0;
        n.source = "ozer";
        String js = Backup.toJson(Collections.singletonList(f), Arrays.asList(n), 5);
        Backup.Parsed p = Backup.parse(js);
        assertEquals(1, p.folders.size());
        assertEquals("קניות \"בבית\"", p.folders.get(0).name);
        Note r = p.notes.get(0);
        assertEquals("n1", r.uid);
        assertEquals("f1", r.folder);
        assertEquals(n.body, r.body);
        assertEquals(2000, r.updated);
        assertTrue(r.pinned);
        assertEquals(3, r.color);
        assertEquals(3000, r.remindAt);
        assertEquals("ozer", r.source);
    }

    @Test public void rejectsForeign() {
        for (String bad : new String[]{"{\"app\":\"other\",\"notes\":[]}", "{\"app\":\"il.ozerishi.notes\",\"format\":99}", "not json"}) {
            try {
                Backup.parse(bad);
                fail("התקבל: " + bad);
            } catch (Json.ParseException expected) {
            }
        }
    }

    @Test public void headerAndMessages() throws Exception {
        String js = Backup.toJson(Collections.<Folder>emptyList(), Collections.<Note>emptyList(), 5, "v2");
        java.util.Map<String, Object> root = Json.obj(Json.parse(js));
        assertEquals("il.ozerishi.notes", root.get("app"));
        assertEquals("v2", root.get("version"));
        assertEquals(5L, BackupFormat.time(root));
        String[][] cases = {{"{\"app\":\"il.ozerishi.luach\"}", "אפליקציה אחרת"},
                {"{\"app\":\"il.ozerishi.notes\",\"format\":99}", "גרסה חדשה"}, {"[]", "לא קובץ גיבוי"}};
        for (String[] c : cases) {
            try {
                Backup.parse(c[0]);
                fail("התקבל: " + c[0]);
            } catch (Json.ParseException e) {
                assertTrue(e.getMessage(), e.getMessage().contains(c[1]));
            }
        }
        // גיבוי ישן עם "exported" עדיין נקרא
        assertEquals(0, Backup.parse("{\"app\":\"il.ozerishi.notes\",\"format\":1,\"exported\":5}").notes.size());
    }
}
