package il.ozerishi.notes;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class DictationTest {
    @Test public void newLineWords() {
        assertEquals("מים\nאה, נעליים\nמגפיים\n",
                Dictation.apply("מים. שורה חדשה, אה, נעליים, שורה חדשה, מגפיים, שורה חדשה."));
    }

    @Test public void plainTextUnchanged() {
        assertEquals("לקנות לחם, חלב", Dictation.apply("לקנות לחם, חלב"));
        assertEquals("", Dictation.apply(null));
    }

    @Test public void startsWithNewLine() {
        assertEquals("\nביצים", Dictation.apply("שורה חדשה ביצים"));
    }
}
