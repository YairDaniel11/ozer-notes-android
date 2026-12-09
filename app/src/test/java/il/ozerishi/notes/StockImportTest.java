package il.ozerishi.notes;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/** המרת השורות של האפליקציה המקורית לפתקים. */
public class StockImportTest {

    private static StockImport.Row row(long id, boolean folder, long parent, String title, String content, long time) {
        StockImport.Row r = new StockImport.Row();
        r.id = id;
        r.folder = folder;
        r.parent = parent;
        r.title = title;
        r.content = content;
        r.time = time;
        return r;
    }

    @Test public void convert() {
        List<StockImport.Row> rows = new ArrayList<>();
        rows.add(row(1, true, -1, "עבודה", null, 0));
        rows.add(row(2, false, 1, "פגישה", "פגישה\nביום שני", 1700000000L));
        rows.add(row(3, false, -1, "כותרת אחרת", "תוכן", 1700000000123L));
        rows.add(row(4, false, -1, "", "   ", 0));
        Map<Long, String> f = new HashMap<>();
        f.put(1L, "F1");
        List<Note> l = StockImport.toNotes(rows, f, 5);
        assertEquals(2, l.size());
        assertEquals("F1", l.get(0).folder);
        assertEquals("", l.get(0).title); // כותרת = השורה הראשונה - לא מכפילים
        assertEquals(1700000000000L, l.get(0).created); // שניות -> מילישניות
        assertEquals("", l.get(1).folder);
        assertEquals("כותרת אחרת", l.get(1).title);
        assertEquals(1700000000123L, l.get(1).created);
        assertEquals(StockImport.uid(rows.get(2)), l.get(1).uid);
        assertEquals(5, StockImport.millis(0, 5));
    }
}
