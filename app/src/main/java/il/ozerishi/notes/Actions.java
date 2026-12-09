package il.ozerishi.notes;

import java.util.ArrayList;
import java.util.List;

/** תפריט פעולות קצר: תוויות ופעולות, מוצג ב-Ui.choose (בלי עיגולי בחירה). */
final class Actions {
    private final List<String> labels = new ArrayList<>();
    private final List<Runnable> runs = new ArrayList<>();

    Actions add(String label, Runnable r) {
        labels.add(label);
        runs.add(r);
        return this;
    }

    boolean isEmpty() {
        return labels.isEmpty();
    }

    void show(Ui ui, String title) {
        ui.choose(title, labels.toArray(new String[0]), -1, new Ui.OnChoose() {
            @Override public void onChoose(int i) {
                runs.get(i).run();
            }
        });
    }
}
