# ממשק החיבור (Link) של פנקס - api 1

החוזה בין פנקס (`il.ozerishi.notes`) לבין עוזר אישי, לפי פרק 2 ב-`docs/ecosystem.md` של העוזר.

## חיבור
- **Provider:** `content://il.ozerishi.notes.link`, ‏`exported="true"`.
- **הרשאה:** `il.ozerishi.permission.LINK`, ‏`protectionLevel="signature"`. מוצהרת בפנקס, ואמורה להיות מוצהרת גם בעוזר ובשאר האפליקציות הנלוות (באותו שם), עם `uses-permission`. כל האפליקציות חתומות באותו `debug.keystore`.
- **קריאה:** רק `ContentResolver.call(Uri.parse("content://il.ozerishi.notes.link"), method, arg, extras)`. המערכת לא אוכפת הרשאות על `call()`, ולכן הפנקס בודק `checkCallingOrSelfPermission` בכל קריאה. בלי ההרשאה: `SecurityException`. ‏`query`/`insert`/`update`/`delete` לא בשימוש (מחזירים null/0).
- **אנדרואיד 11 ומעלה:** בעוזר צריך `<queries><package android:name="il.ozerishi.notes"/></queries>`.
- הקריאות רצות ב-binder thread של הפנקס, וכל אחת מסתיימת מהר (SQLite מקומי). בעוזר - לקרוא מתהליכון הרקע ("brain").

## תשובה (Bundle)
| מפתח | סוג | תמיד | פירוש |
|---|---|---|---|
| `ok` | boolean | כן | הצליח או לא |
| `api` | int | כן | `1`. עולה רק כשמשהו נשבר |
| `error` | String | כש-`ok=false` | הודעה בעברית שאפשר להקריא כמו שהיא. מתודה לא מוכרת: `"unsupported"` |
| `json` | String | ברשימות | מערך JSON (או אובייקט, ב-`get`) |

## זיהוי פתק
בכל מתודה שפועלת על פתק אחד (`get`, `append`, `update`, `delete`, `restore`, `open`):
- `uid` (String, ב-extras) - מזהה יציב (גם בין גיבויים).
- או `index` (int, ב-extras): ‏1 = הפתק האחרון שנכתב או שונה (לפי `updated`, מכל התיקיות, בלי הסל), 2 = הקודם לו וכו'.
- או `arg` = uid (כשאין `uid` ואין `index` ב-extras).
- לא נמצא / בסל: `ok=false`, ‏`error="הפתק לא נמצא"`.

## מתודות
| מתודה | קלט (extras) | פלט (בנוסף ל-ok/api) |
|---|---|---|
| `info` | - | `version` (String, למשל "v1.3"), `count` (int, פתקים פעילים), `trash` (int, פריטים בסל), `folders` (int), `summary` (String, למשל "12 פתקים") |
| `count` | `folder`? (שם תיקייה; "" = ראשי) | `count`, `trash` |
| `list` | `folder`? (בלי המפתח = כל התיקיות; "" = ראשי), `q`? (חיפוש בכותרת ובתוכן), `limit`? (ברירת מחדל 20, עד 200) | `count`, `json` = מערך של **פתק-ברשימה**. בלי `q`: לפי `updated` יורד, כלומר הפריט הראשון הוא `index` 1 |
| `get` | uid / index | `uid`, `title` (הכותרת, יכולה להיות ריקה), `display` (הכותרת, או השורה הראשונה), `text` (הגוף המלא), `folder` (שם, "" = ראשי), `created`, `updated`, `remind_at` (long), `pinned` (boolean), `checked`, `items` (int, רשימת סימון), `json` = **פתק-מלא** |
| `add` | `text` (או `arg`), `title`?, `folder`? (שם; נוצרת אם אין) | `uid`, `title` (לתצוגה). המקור נשמר כ-`source="ozer"` |
| `append` | uid / index, `text` | מוסיף שורה חדשה בסוף הגוף. `uid`, `title`, `length` |
| `update` | uid / index, `text`, `title`? | מחליף את הגוף (והכותרת, אם נשלחה). `uid`, `title`, `length` |
| `delete` | uid / index | מעביר לסל המחזור (לא מחיקה סופית). `uid`, `title` - להודעה "הפתק X נמחק" |
| `restore` | uid | מחזיר מהסל. `uid`, `title`. לא בסל: `error="הפתק לא בסל המחזור"` |
| `folders` | - | `count`, `json` = מערך של `{uid, name, count}` |
| `open` | uid / index? (בלי - פתק חדש) | `package`, `activity` (`il.ozerishi.notes.OpenNote`), `uid`?, `opened` (boolean). עד אנדרואיד 9 הפנקס פותח בעצמו (`opened=true`); מאנדרואיד 10 (`opened=false`) העוזר פותח את ה-activity בעצמו, ראו למטה |

### JSON
**פתק-ברשימה:**
```json
{"uid":"…","title":"","display":"לקנות חלב","preview":"לקנות חלב\nולחם","folder":"","folder_uid":"",
 "created":1765290000000,"updated":1765290000000,"pinned":false,"color":0,"remind_at":0,
 "checked":0,"items":0,"source":"ozer"}
```
`preview` = עד 300 התווים הראשונים של הגוף. **פתק-מלא** (ב-`get`): אותם שדות, עם `text` (הגוף המלא) במקום `preview`. זמנים במילישניות; `remind_at = 0` = בלי תזכורת. `folder` = שם התיקייה ("" = ראשי).

## פתיחת מסך
Intent מפורש, מוגן באותה הרשאה:
```java
Intent i = new Intent().setClassName("il.ozerishi.notes", "il.ozerishi.notes.OpenNote")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
i.putExtra("uid", uid);        // פתיחת פתק קיים
// או: i.putExtra("text", "…"); // פתק חדש עם טקסט (נשמר כשיוצאים מהעורך)
context.startActivity(i);
```
לפתיחת הפנקס עצמו (הרשימה): `getLaunchIntentForPackage("il.ozerishi.notes")`.

## מגבלות
עד 10,000 תווים בפתק, 2,000 פתקים פעילים, 100 תיקיות. חריגה: `ok=false` עם הודעה בעברית (למשל "הפתק ארוך מדי: מותר עד 10000 תווים"), בלי קיצוץ שקט.

## דוגמה (צד העוזר)
```java
Bundle in = new Bundle();
in.putString("text", "לקנות חלב");
Bundle r = getContentResolver().call(Uri.parse("content://il.ozerishi.notes.link"), "add", null, in);
if (r != null && r.getBoolean("ok")) say("רשמתי");
else say(r == null ? "הפנקס לא עונה" : r.getString("error"));
```

## הכתבה (הכיוון ההפוך)
העורך של הפנקס מבקש `RecognizerIntent.ACTION_RECOGNIZE_SPEECH` (עם `EXTRA_LANGUAGE="he-IL"`) ומכניס את `EXTRA_RESULTS[0]` במקום הסמן. הכפתור מוצג רק כשמישהו עונה ל-Intent הזה (למשל `VoiceInputActivity` של העוזר).
