from lib import *
P = 'il.ozerishi.notes'; PART = sys.argv[2]
start(); install(KIT); kit()
DB = '/data/data/%s/databases/notes.db' % P
def db(name):
    time.sleep(1); f = pull(DB, name)
    return rows(f, 'select uid,folder,title,body,created,updated,pinned,color,remind_at,deleted_at,chk_done,chk_total from notes order by _id'), rows(f, 'select uid,name,deleted_at from folders order by _id')
def new(title=None, body=None):
    launch(P); key(STAR, w=2)
    if body: write(body)
    if title: key(*([UP] * 6)); write(title)
def leave(): kit(False); key(BACK, w=2)
def menu(q): key(MENU, w=1.5); return pick(q)
def in_editor(): return any(q in texts() for q in ['אפשרויות']) and find('תווים') is not None
def edits(): return [n.get('text') for n in nodes() if (n.get('class') or '').endswith('EditText')]

if PART == 'update':
    say('== v1.2: data'); install(OLD, P); check('old version', version(P), 'v1.2')
    clock('2027-01-06 10:00:00')
    new('רשימת קניות', 'חלב|לחם|ביצים'); shot('1-old-editor'); leave()
    new(None, 'פתק בלי כותרת, עם 123 מספרים'); leave()
    new('פתק עם תזכורת', 'להתקשר'); menu('תזכורת'); shot('1-old-remind'); pick('מחר ב-08:00'); leave()
    new('מוצמד', 'גוף'); menu('הצמדה לראש'); leave()
    launch(P); key(MENU, w=1.5); pick('תיקייה חדשה'); write('עבודה'); key(DOWN); shot('1-old-folder')
    n = [x for x in nodes() if tx(x) in ('שמירה', 'אישור', 'יצירה', 'המשך')]
    if n: tapn(n[0])
    launch(P, '.SettingsActivity') if False else None
    launch(P); key(MENU, w=1.5); pick('הגדרות'); tap('ערכת צבע', scroll=True); o = [x for x in nodes() if tx(x).startswith('○')]
    if o: tapn(o[-1])
    tap('מקש חזרה בעורך', scroll=True); pick('לשאול'); time.sleep(1)
    launch(P); shot('2-old-list'); t0 = texts(); say('  list', t0)
    a = db('old.db'); pa = prefs(P, 'notes'); say('  prefs', pa); check('old has 4 notes, 1 folder', (len(a[0]), len(a[1])), (4, 1))
    say('== update'); check('install over', install(NEW, P)); check('new version', version(P), 'v1.3')
    al = sh('dumpsys alarm'); check('reminder alarm after update, app not opened', P in al)
    launch(P); shot('3-new-list'); check('same list on screen', texts(), t0)
    b = db('new.db'); check('all notes and folders identical', b, a)
    pb = prefs(P, 'notes'); ch = {k: (v, pb.get(k)) for k, v in pa.items() if pb.get(k) != v}; say('  changed prefs', ch); check('settings kept', [k for k in ch if k not in ('lastUpdateCheck', 'lastBackup')], [])
    clock('2027-01-07 07:59:40'); time.sleep(40); s = sh('dumpsys notification'); check('reminder fired', P in s and ('פתק עם תזכורת' in s or 'il.ozerishi.notes' in s))
    sh('cmd statusbar expand-notifications' if API >= 24 else 'service call statusbar 1'); time.sleep(2); shot('4-reminder'); check('reminder text', has('תזכורת: פתק עם תזכורת')); key(BACK)
else:
    if PART == 'old': install(OLD, P)
    else: install(NEW, P); check('version', version(P), 'v1.3')
    say('== delete the first character')
    new(None, None); shot('1-empty'); kit(True); write('אב'); check('typed', edits()[-1], 'אב'); shot('1-typed')
    key(BACK, w=1); check('first back deletes', edits()[-1:] , ['א'])
    key(BACK, w=1.5); shot('2-after-last-delete'); check('deleting the first char stays in the note', in_editor())
    if PART == 'old': finish(P)
    key(BACK, w=2); check('empty field: back leaves', in_editor(), False)
    say('== back at the start of text')
    new(None, 'שלום עולם'); kit(True); key(*([RIGHT] * 12), w=0.15); key(BACK, w=1); shot('3-start'); check('short back at start stays', (in_editor(), edits()[-1:]), (True, ['שלום עולם']))
    hold()
    held = not in_editor(); say('  held back left the note:', held); shot('3-held')
    check('holding back at the start leaves', held)
    if not held: leave()
    launch(P); check('note saved', has('שלום עולם'))
    say('== cursor side'); new(None, 'שורה|'); shot('4-newline'); write('abc|'); shot('4-latin'); leave()
    say('== copy and paste'); launch(P); tap('שלום עולם') if API >= 21 else None
    if API < 21: new(None, 'טקסט להעתקה')
    menu('העתקה'); leave(); new(None, None); menu('הדבקה'); time.sleep(1.5); shot('5-paste'); src = 'שלום עולם' if API >= 21 else 'טקסט להעתקה'
    check('pasted into body', edits()[-1:], [src]); key(*([UP] * 4)); menu('הדבקה'); time.sleep(1.5); check('pasted into title', edits(), [src, src]); kit(False); leave()
    say('== reminder: arrows to the buttons'); new('עם תזכורת', 'גוף'); menu('תזכורת'); pick('מועד אחר'); time.sleep(1); shot('6-picker')
    say('  focus', ftext()); keys_to('קביעה', LEFT, 6); check('left of the day: set', ftext(), 'קביעה'); key(UP)
    for _ in range(6):
        if ftext() == 'ביטול': break
        key(RIGHT)
    check('right end: cancel', ftext(), 'ביטול'); shot('6-cancel')
    for _ in range(8):
        if ftext() == 'קביעה': break
        key(LEFT)
    if ftext() != 'קביעה': key(UP); [key(LEFT) for _ in range(6)]
    check('back to set', ftext(), 'קביעה'); key(CENTER, w=1.5); check('reminder saved', has('תזכורת')); shot('6-saved'); leave()
    say('== main flows'); new('למחיקה', 'זמני'); leave(); launch(P); check('listed', has('למחיקה')); shot('7-list')
    if API >= 21: tap('למחיקה')
    else: key(8, w=1); key(CENTER, w=2)
    menu('מחיקה'); b = [n for n in nodes() if tx(n) == 'מחיקה']; tapn(b[-1]) if b else None; time.sleep(1)
    time.sleep(1); d = db('main.db'); check('one note in the trash', len([r for r in d[0] if r[9] > 0]), 1)
    launch(P); key(MENU, w=1.5); pick('סל המחזור'); shot('8-trash'); check('trash shows it', has('למחיקה'))
    launch(P); key(POUND, w=2); write('שלום'); time.sleep(2); shot('9-search'); check('search finds', has('שלום עולם'))
    launch(P); key(MENU, w=1.5); pick('הגדרות'); shot('10-settings'); tap('גיבוי עכשיו', scroll=True); time.sleep(1.5); shot('10-backup'); f = sh('ls -la /sdcard/Ozer /sdcard/Android/data/%s/files 2>&1' % P); say('  ', f.replace('\n', ' | ')[:400]); check('backup file', 'notes-backup.json' in f)
    key(BACK); tap('עדכון גרסה', scroll=True); time.sleep(6); shot('11-update'); say('  update check:', texts()[-6:])
    sh('am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:' + P); time.sleep(3); shot('12-icon')
finish(P)
