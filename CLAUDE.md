# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

# פנקס

אפליקציית פתקים בעברית, אופליין, מאנדרואיד 4.4 עד 16 (Java, minSdk 19, compileSdk/targetSdk 36, בלי AndroidX, ממשק נבנה בקוד, RTL). מכשיר יעד: Xiaomi/Duoqin Qin 1S+ (מקשים, 2 ליבות, 512MB RAM). מחליפה את NoteBook המקורי (`com.sprd.note`) ושייכת למשפחת "עוזר אישי" (`YairDaniel11/ozer-ishi-android`). מסמך-האם של המשפחה: `docs/ecosystem.md` במאגר העוזר (פרקים 0-2 ו-4). כל התקשורת עם המשתמש - בעברית בלבד; הערות בקוד בעברית.

## עקרונות
- עובדת לגמרי לבד: בלי העוזר, בלי רשת (רק עדכון גרסה) ובלי root. שום כפתור לא תלוי בעוזר: הכתבה מופיעה רק כשמישהו עונה ל-`RECOGNIZE_SPEECH`.
- NoteBook המקורי קנייני (SPRD): כותבים מאפס. הקוד המפוענח משמש רק להבנת התנהגות ונתונים, ולא נכנס למאגר.
- קוד משותף מועתק ולא ספרייה: `Ui`, `Files`, `Updater`, `HebDate` (+`HebDateTest`) - מ-ozer-ishi-android, commit 9f4977b (הערה בראש כל קובץ). תיקון באחד - לבדוק בעוזר ובשאר האפליקציות הנלוות. שינויים מקומיים: `Ui.danger` (מיקוד על "ביטול"), `Ui.pair/trio/single` (כללי הכפתורים), `Ui.choose` עם selected < 0 = תפריט בלי עיגולים; `Files` מקוצר; `Updater` מול המאגר הזה ו-authority `il.ozerishi.notes.apk`.

## בנייה
- רק ב-GitHub Actions (`.github/workflows/build.yml`). לא לבנות מקומית ולא להוריד SDK/JDK/Gradle. job `test` (`gradle testDebugUnitTest`, JUnit 4 ב-`app/src/test`) ואחריו `app` (`gradle assembleDebug`).
- **אסור לפרסם Release בלי אישור מפורש של המשתמש.** push ל-main = בנייה ובדיקות בלבד, וה-APK נשמר כ-artifact (`ozer-notes`). Release נוצר רק בהפעלה ידנית (`workflow_dispatch`), ולא מפעילים אותה בלי אישור. ה-Release יהיה `v1.N` (N = מספר תגיות `v1.*` קיימות; v1.0 הראשונה). `versionName` זהה, `versionCode` = מספר הריצה. ה-APK נקרא תמיד `ozer-notes.apk` (= `rootProject.name`) - העדכון מתוך האפליקציה מחפש קובץ `.apk` ב-Release האחרון.
- AGP 8.9.1, Gradle 8.11.1 (בלי wrapper). חתימה תמיד ב-`app/debug.keystore` של העוזר (משותף לכל המשפחה: עדכון מעל גרסה קודמת והרשאת ה-signature של ממשק החיבור).
- לעקוב: `gh run list -L 1`, `gh run view <id> --log-failed`. NetFree מנתק לפעמים - לנסות שוב.
- `unitTests.returnDefaultValues = true`: מחלקות אנדרואיד (כולל org.json) הן סטאבים - לבדוק רק פונקציות טהורות. JSON נכתב ונקרא במחלקה `Json` שלנו.
- `Tls` (עדכון גרסה, רק מתחת לאנדרואיד 8): GitHub מקבל רק צפני GCM, וב-4.4 המערכת יודעת אותם אבל לא מכירה את שמותיהם - מוסיפים אותם ב-reflection. בנוסף חסרות תעודות השורש של GitHub (גם באנדרואיד 5-7) - הן ב-`app/src/main/resources/il/ozerishi/notes/roots.pem`. האימות תמיד קודם מול המערכת (כולל תעודת משתמש, נטפרי), ורק אם היא דוחה - מול roots.pem. אסור להחליש אימות. אם העדכון נכשל שוב במכשירים ישנים - לבדוק מי חותם ל-`api.github.com`, `github.com` ו-`release-assets.githubusercontent.com` (מ-Actions, לא מרשת מסוננת) ולעדכן את roots.pem ואת `TlsTest`.
- כל API חדש מ-19 - לבדוק ולשמור ב-`Build.VERSION.SDK_INT`. SQLite ב-4.4 הוא 3.7.11: אין `instr()`, אין `WITHOUT ROWID`, אין CTE רקורסיבי.

## ארכיטקטורה
- `NoteStore` - שכבת הגישה היחידה ל-`notes.db` (סינגלטון, מתודות `synchronized`, בלי WAL - כל הגישה בתהליך אחד). טבלאות `notes` (`_id, uid, folder, title, body, created, updated, pinned, color, remind_at, deleted_at, source, chk_done, chk_total`) ו-`folders` (`_id, uid, name, created, deleted_at`). `folder` = uid של התיקייה, "" = שורש. זמנים במילישניות; `remind_at`/`deleted_at` = 0 פירושו "אין". `updated` משתנה רק כשהכותרת או הגוף משתנים. שינוי סכמה - שלב נוסף ב-`onUpgrade`, לעולם לא מחיקה. מאזינים (`addListener`) מקבלים הודעה ב-main thread אחרי כל כתיבה (גם מממשק החיבור).
- סל מחזור: `deleted_at`. מחיקת תיקייה מסמנת אותה ואת פתקיה באותו זמן; שחזור התיקייה מחזיר רק את מה שנמחק איתה. פתק ששוחזר לתיקייה שבסל מחזיר את התיקייה (ריקה). ניקוי אוטומטי בפתיחה (`Startup`, לפי `Prefs.trashKeep`).
- מגבלות ב-`Limits` (10,000 תווים, 2,000 פתקים פעילים, 100 תיקיות); חריגה = `Limits.Exceeded` עם הודעה בעברית.
- רשימות סימון (`Checklist`): שורה שמתחילה ב-`[ ] ` / `[x] ` (בקריאה גם ☐/☑/☒). הספירה נשמרת ב-`chk_done/chk_total` בכל שמירה.
- מסכים: `BaseActivity` (ערכת נושא, כותרת, `Softkeys`, ותרגום מקשים במקום אחד: SOFT_LEFT/MENU = `onSoftLeft`, SOFT_RIGHT = `onSoftRightKey`, אמצע = `onSoftCenter`); `MainActivity` (שורש / תיקייה `EXTRA_FOLDER` / סל `EXTRA_TRASH`, ListView עם selector של `Ui.ghost`, בחירה מרובה); `EditorActivity` (לא מיוצא); `SearchActivity`; `SettingsActivity`; `ShareActivity` (מיוצא, מעביר רק טקסט לעורך).
- מפת מקשים ברשימה: חצים עם מעבר מקצה לקצה, אישור = פתיחה, אישור ארוך = תפריט פריט, 1-9 = קפיצה (ארוך = פתיחה), 0 = אחרון, ✱ = פתק חדש (בבחירה: סימון הכול), # = חיפוש, מחיקה = לסל באישור. בעורך: אישור = שמירה, חזרה = שמירה ויציאה (`Prefs.askOnExit` = שאלה), ימני = מחיקת תו; בתחילת שדה שיש בו טקסט לחיצה קצרה לא יוצאת (רק הסבר), יציאה בהחזקה שהתחילה שם - גם במקש חזרה. במקש חזרה (שהמקלדת הופכת למחיקה) נבדק רק מקום הסמן **בלחיצה** (`Field.onKeyPreIme`, `downAtStart`) - לא בשחרור, אחרת מחיקת התו הראשון מוציאה מהפתק. שדות הכתיבה: `TEXT_DIRECTION_FIRST_STRONG_RTL` (23+) / `RTL`, כדי שהסמן בשורה ריקה יהיה מימין. הכתבה: "שורה חדשה" = ירידת שורה (`Dictation`).
- טיוטה (`Drafts`): `files/drafts/current.txt`, אחרי 5 שניות בלי הקלדה וב-`onPause`; נמחקת בשמירה; בפתיחה הבאה מוצע שחזור. הטקסט בשדות חוזר גם אחרי סגירה על ידי המערכת (id קבוע לשדות).
- `BaseActivity.styleVersion` - שינוי עיצוב בהגדרות בונה מחדש כל מסך כשהוא חוזר לקדמה.
- ממשק החיבור: `LinkProvider` (`il.ozerishi.notes.link`, רק `call`, בודק `il.ozerishi.permission.LINK` בכל קריאה כי המערכת לא אוכפת על call) ו-`OpenNote` (activity-alias לעורך, מוגן באותה הרשאה; extra `uid` או `text`). החוזה ב-`docs/link.md` - שינוי שובר = `API` עולה ועדכון המסמך והעוזר.
- תזכורות: `Reminders` (AlarmManager; `Receiver` מתזמן מחדש אחרי אתחול/שינוי שעה/עדכון, ובפתיחה) ו-`ReminderPicker` (בחירות מהירות + שדות למקשים). גיבוי: `Backup` (JSON דרך `Json`, מיזוג לפי uid - המעודכן מנצח, אף פעם לא מוחק; כותרת, `notes-backup.prev.json` ודחיית קובץ זר/גרסה חדשה - `BackupFormat`, משותף לכל האפליקציות; עותק ב-Documents/Ozer באנדרואיד 10+ ושחזור מקובץ בבוחר הקבצים - `SharedBackup`). הקראה: `Speaker` (TTS של המערכת, כל מקש עוצר). הכתבה: `RECOGNIZE_SPEECH` רק אם יש מי שעונה.
- ייבוא: `OzerImport` (`Ozer/notes.txt`, פעם אחת בפתיחה הראשונה; uid `ozer-<ms>-<hash>`), `StockImport` (המקורית `com.sprd.note`: טבלת `items`; ב-root מעתיקים את המסד למטמון, בלי root - `Ozer/Notes.db`; uid `sprd-<id>-<hash>`; הכול בעסקה אחת).

## כללי ממשק (קבועים, מהמשתמש)
- **אישור/המשך/שמירה/קביעה - תמיד בצד שמאל. ביטול/חזרה - תמיד בצד ימין.**
- **בכל דיאלוג ומסך עם שורת כפתורים הכפתורים מתחלקים שווה בשווה על כל רוחב החלון** - גם כפתור יחיד (סגירה/ביטול/חזרה) נמתח על כל הרוחב.
- הכול דרך `Ui`: `pair(ok, cancel)` (חצי-חצי), `trio(ok, middle, cancel)` (שליש-שליש, הפעולה הנוספת באמצע), `single(b)`. השורה LTR בכוונה והכפתורים נוספים משמאל לימין, כך שהסדר נכון גם מתחת ל-API 17 (שונה מהלוח, ששם השורה RTL). אסור לבנות שורת כפתורים ידנית.

## מלכודות
- `nextFocusLeft/Right` פיזיים ולא מתהפכים ב-RTL. סרגל המקשים LTR בכוונה (מקש שמאלי = תווית שמאלית).
- `setBackgroundDrawable` מאפס padding - להגדיר אחרי.
- `Ui.confirm` מפעיל את onNo גם בביטול (חזרה) - לפעולה הרסנית להשתמש ב-`Ui.danger` או ב-`choose`.
- קבצים שלא נכנסים למאגר: `.claude/`.

- קוד משותף (תאריך עברי, זמני היום, חגים, גיבוי, PrivateCopy): מקור האמת הוא המאגר ozer-common. לא לשנות עותק כאן לבד: לתקן שם ולהריץ `java tools/DriftCheck.java <ozer-common> <המאגר הזה> --sync`. ה-CI בודק שאין סטייה.
