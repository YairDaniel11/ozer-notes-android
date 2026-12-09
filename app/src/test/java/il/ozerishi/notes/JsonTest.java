package il.ozerishi.notes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/** JSON שלנו: כתיבה, קריאה, בריחות וקלט פגום. */
public class JsonTest {

    @Test public void roundTrip() throws Exception {
        String body = "שורה \"ציטוט\"\nשנייה\t\\ סוף";
        String js = new Json.Obj().put("a", body).put("n", 1234567890123L).put("b", true)
                .raw("l", Json.array(Arrays.asList("1", Json.quote("x"), "null"))).toString();
        Map<String, Object> m = Json.obj(Json.parse(js));
        assertEquals(body, Json.str(m, "a", null));
        assertEquals(1234567890123L, Json.lng(m, "n", 0));
        assertTrue(Json.bool(m, "b"));
        List<Object> l = Json.list(m.get("l"));
        assertEquals(3, l.size());
        assertEquals(1L, l.get(0));
        assertEquals("x", l.get(1));
        assertNull(l.get(2));
    }

    @Test public void escapes() throws Exception {
        assertEquals("\"a\\u0001b\"", Json.quote("a\u0001b"));
        assertEquals("אב", Json.parse("\"\\u05d0\\u05d1\"").toString().replace("א", "א"));
        Map<String, Object> m = Json.obj(Json.parse(" { \"x\" : [ ] , \"y\" : { } , \"z\" : -2.5 } "));
        assertEquals(0, Json.list(m.get("x")).size());
        assertEquals(-2.5, (Double) m.get("z"), 0.0001);
        assertEquals(7, Json.lng(m, "missing", 7));
    }

    @Test public void broken() {
        for (String bad : new String[]{"{", "{\"a\":}", "[1,2", "\"abc", "{\"a\":1}x", ""}) {
            try {
                Json.parse(bad);
                fail("לא זוהה כפגום: " + bad);
            } catch (Json.ParseException expected) {
            }
        }
    }
}
