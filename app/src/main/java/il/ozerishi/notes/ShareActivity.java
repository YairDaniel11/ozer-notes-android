package il.ozerishi.notes;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** "שתף לפנקס": מעביר לעורך (שאינו מיוצא) רק את הטקסט והנושא, כפתק חדש. */
public final class ShareActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent in = getIntent();
        Intent out = new Intent(this, EditorActivity.class).setAction(Intent.ACTION_SEND);
        try {
            CharSequence text = in.getCharSequenceExtra(Intent.EXTRA_TEXT);
            String subject = in.getStringExtra(Intent.EXTRA_SUBJECT);
            if (text != null) out.putExtra(Intent.EXTRA_TEXT, text.toString());
            if (subject != null) out.putExtra(Intent.EXTRA_SUBJECT, subject);
            startActivity(out);
        } catch (Throwable t) {
            Files.log("שיתוף לפנקס: " + t);
        }
        finish();
    }
}
