package il.ozerishi.notes;

import android.content.Context;
import android.os.Build;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/**
 * הקראה במנוע ההקראה של המערכת (בלי רשת ובלי הרשאות). הטקסט מחולק למשפטים קצרים, וכל מקש עוצר.
 */
final class Speaker {
    interface Listener {
        void onDone();
    }

    private TextToSpeech tts;
    private boolean ready;
    private volatile boolean speaking;
    private String pending;
    private Listener listener;
    private final Context app;

    Speaker(Context c) {
        app = c.getApplicationContext();
    }

    boolean speaking() {
        return speaking;
    }

    void speak(String text, Listener l) {
        listener = l;
        pending = text;
        speaking = true;
        if (tts == null) {
            tts = new TextToSpeech(app, new TextToSpeech.OnInitListener() {
                @Override public void onInit(int status) {
                    ready = status == TextToSpeech.SUCCESS;
                    if (!ready) {
                        speaking = false;
                        if (listener != null) listener.onDone();
                        return;
                    }
                    try {
                        int r = tts.setLanguage(new Locale("he", "IL"));
                        if (r < 0) tts.setLanguage(new Locale("iw", "IL"));
                    } catch (Throwable ignored) {
                    }
                    tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override public void onStart(String id) { }
                        @Override public void onDone(String id) {
                            if ("last".equals(id)) finished();
                        }
                        @Override public void onError(String id) {
                            finished();
                        }
                    });
                    if (pending != null) start(pending);
                }
            });
        } else if (ready) {
            start(text);
        }
    }

    private void finished() {
        speaking = false;
        Listener l = listener;
        if (l != null) l.onDone();
    }

    /** חלוקה למשפטים (עד 300 תווים לחלק), כדי שעצירה תהיה מיידית ושמנוע ישן לא ייחנק. */
    static List<String> chunks(String text) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            cur.append(ch);
            boolean end = ch == '.' || ch == '!' || ch == '?' || ch == '\n' || ch == ':' || ch == ';';
            if ((end && cur.length() > 20) || cur.length() >= 300) {
                String s = cur.toString().trim();
                if (s.length() > 0) out.add(s);
                cur.setLength(0);
            }
        }
        String s = cur.toString().trim();
        if (s.length() > 0) out.add(s);
        return out;
    }

    @SuppressWarnings("deprecation")
    private void start(String text) {
        pending = null;
        List<String> parts = chunks(text.replace("[ ]", "").replace("[x]", "סומן:"));
        if (parts.isEmpty()) {
            finished();
            return;
        }
        for (int i = 0; i < parts.size(); i++) {
            String id = i == parts.size() - 1 ? "last" : "p" + i;
            int mode = i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD;
            if (Build.VERSION.SDK_INT >= 21) {
                tts.speak(parts.get(i), mode, null, id);
            } else {
                HashMap<String, String> p = new HashMap<>();
                p.put(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, id);
                tts.speak(parts.get(i), mode, p);
            }
        }
    }

    void stop() {
        pending = null;
        if (tts != null && speaking) {
            try {
                tts.stop();
            } catch (Throwable ignored) {
            }
        }
        speaking = false;
    }

    void shutdown() {
        stop();
        if (tts != null) {
            try {
                tts.shutdown();
            } catch (Throwable ignored) {
            }
            tts = null;
            ready = false;
        }
    }
}
