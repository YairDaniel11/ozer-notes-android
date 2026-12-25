from lib import *
import threading, ssl, http.server, json
P = 'il.ozerishi.notes'; APK, PART = sys.argv[2], sys.argv[3]
start(); install(KIT); kit()
if API >= 26: pass
else: sh('settings put global install_non_market_apps 1; settings put secure install_non_market_apps 1')
sh('settings put global package_verifier_enable 0; settings put global verifier_verify_adb_installs 0')
def allow():
    if API >= 26: sh('appops set %s REQUEST_INSTALL_PACKAGES allow' % P)
def db(name):
    time.sleep(1); f = pull('/data/data/%s/databases/notes.db' % P, name)
    return rows(f, 'select uid,folder,title,body,created,updated,pinned,color,remind_at,deleted_at,chk_done,chk_total from notes order by _id'), rows(f, 'select uid,name,deleted_at from folders order by _id')
def new(title=None, body=None):
    launch(P); key(STAR, w=2)
    if body: write(body)
    if title: key(*([UP] * 6)); write(title)
def leave(): kit(False); key(BACK, w=2)
def menu(q): key(MENU, w=1.5); return pick(q)
def first():
    """פתיחה ראשונה: הבדיקה האוטומטית מציעה עדכון. סוגרים, כדי שלא יפריע להמשך (הבאה רק אחרי 12 שעות)."""
    launch(P); r = has('יש גרסה חדשה', t=25); shot('auto'); say('  offered on opening:', r)
    if r: tap('אחר כך')
    return r
def ask():
    """הגדרות > עדכון גרסה. מחזיר את הטקסטים על המסך אחרי התשובה."""
    sh('am force-stop ' + P); launch(P); key(MENU, w=1.5); pick('הגדרות')
    for _ in range(4):
        tap('עדכון גרסה', scroll=True, w=3)
        if find('הגדרות', True) is None: break
        swipe()
    for _ in range(70):
        t = texts()
        if not any('בודק אם יש' in x for x in t): break
        time.sleep(1)
    return ' | '.join(texts()[-8:])
def go_install(want):
    tap('עדכן כעת'); 
    for i in range(50):
        if version(P) == want: break
        ns = nodes(); n = None
        for q in ('Install', 'INSTALL', 'Update', 'UPDATE', 'Next', 'OK', 'Continue'):
            n = n if n is not None else find(q, True, ns)
        if n is not None: shot('installer%d' % i); say('  installer:', [tx(x) for x in ns if tx(x)][:9]); tapn(n)
        else:
            t = [tx(x) for x in ns if tx(x)]
            if any('נכשל' in x for x in t): say('  ', t); break
            time.sleep(1.5)
    time.sleep(3); shot('installed')
def same(name, a, b, pa, pb):
    check(name + ': notes and folders', b, a)
    ch = {k: (v, pb.get(k)) for k, v in pa.items() if pb.get(k) != v}; say('  changed prefs', ch)
    check(name + ': settings', [k for k in ch if k not in ('lastUpdateCheck', 'lastBackup')], [])

if PART == 'update':
    install('apks/%s.apk' % APK, P); allow(); check('starts from', version(P), 'v1.2')
    check('offered on opening', first())
    new('רשימת קניות', 'חלב|לחם|ביצים'); leave(); new('פתק עם תזכורת', 'להתקשר'); menu('תזכורת'); pick('מחר ב-08:00'); leave()
    new('מוצמד', 'גוף'); menu('הצמדה לראש'); leave()
    launch(P); key(MENU, w=1.5); pick('הגדרות'); tap('מקש חזרה בעורך', scroll=True); pick('לשאול'); time.sleep(1)
    r = ask(); shot('check'); say('  check:', r)
    if not check('update offered', 'יש גרסה חדשה' in r and 'v1.3' in r): finish(P)
    a, pa = db('a.db'), prefs(P, 'notes'); check('three notes', len(a[0]), 3)
    go_install('v1.3'); check('installed from inside the app', version(P), 'v1.3')
    launch(P); same('after in-app update', a, db('b.db'), pa, prefs(P, 'notes')); check('reminder set', P in sh('dumpsys alarm'))
    b, pb = db('b.db'), prefs(P, 'notes')
    check('new build over public v1.3', install('apks/high.apk', P)); check('version', version(P), 'v1.4')
    check('reminder set, app not opened', P in sh('dumpsys alarm'))
    launch(P); same('after new build', b, db('c.db'), pb, prefs(P, 'notes')); shot('list')
    r = ask(); shot('latest'); say('  check:', r); check('new build: check works', 'יש לך את הגרסה האחרונה' in r)
else:
    # מסנן רשת מדומה: שרת מקומי עם תעודה של גוף פרטי, כמו נטפרי
    def run(c):
        r = subprocess.run(c, shell=True, capture_output=True, text=True)
        if r.returncode: say(c, r.stderr[-300:])
        return r.stdout.strip()
    os.makedirs('ca', exist_ok=True)
    run('openssl req -x509 -newkey rsa:2048 -nodes -keyout ca/ca.key -out ca/ca.pem -days 3000 -subj "/O=Test Filter/CN=Test Filter Root" -addext basicConstraints=critical,CA:TRUE -addext keyUsage=critical,keyCertSign')
    names = 'DNS:api.github.com,DNS:github.com,DNS:release-assets.githubusercontent.com'
    def cert(n, san, days):
        open('ca/%s.ext' % n, 'w').write('subjectAltName=%s\nextendedKeyUsage=serverAuth\nbasicConstraints=CA:FALSE\n' % san)
        run('openssl req -newkey rsa:2048 -nodes -keyout ca/%s.key -out ca/%s.csr -subj "/CN=%s"' % (n, n, san.split(',')[0][4:]))
        if days > 0: run('openssl x509 -req -in ca/%s.csr -CA ca/ca.pem -CAkey ca/ca.key -CAcreateserial -days %d -sha256 -extfile ca/%s.ext -out ca/%s.pem' % (n, days, n, n))
        else: run('faketime "2024-01-01" openssl x509 -req -in ca/%s.csr -CA ca/ca.pem -CAkey ca/ca.key -CAcreateserial -days 30 -sha256 -extfile ca/%s.ext -out ca/%s.pem' % (n, n, n))
        say('  cert', n, run('openssl x509 -in ca/%s.pem -noout -dates -ext subjectAltName' % n).replace('\n', ' '))
    cert('good', names, 90); cert('wrong', 'DNS:example.com', 90); cert('expired', names, 0)
    APKB = open('apks/v13.apk', 'rb').read(); seen = []
    class H(http.server.BaseHTTPRequestHandler):
        def log_message(self, *a): pass
        def do_GET(self):
            h = self.headers.get('Host', ''); seen.append(h + self.path + ' ' + self.connection.cipher()[0])
            if h.startswith('api.'): code, body, loc = 200, json.dumps({'tag_name': 'v1.3', 'body': 'filter', 'assets': [{'name': 'ozer-notes.apk', 'size': len(APKB), 'browser_download_url': 'https://github.com/a/ozer-notes.apk'}]}).encode(), None
            elif h.startswith('github.com'): code, body, loc = 302, b'', 'https://release-assets.githubusercontent.com/b'
            else: code, body, loc = 200, APKB, None
            self.send_response(code); self.send_header('Content-Length', str(len(body)))
            if loc: self.send_header('Location', loc)
            self.end_headers(); self.wfile.write(body)
    class S(http.server.ThreadingHTTPServer):
        def handle_error(self, r, a): seen.append('handshake: ' + str(sys.exc_info()[1])[:120])
        def finish_request(self, r, a):
            r.settimeout(20); s = self.ctx.wrap_socket(r, server_side=True); self.RequestHandlerClass(s, a, self); s.close()
    def serve(port, c, ciphers=None):
        x = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); x.load_cert_chain('ca/%s.pem' % c, 'ca/%s.key' % c)
        if ciphers: x.maximum_version = ssl.TLSVersion.TLSv1_2; x.set_ciphers(ciphers)
        s = S(('0.0.0.0', port), H); s.ctx = x; threading.Thread(target=s.serve_forever, daemon=True).start()
    serve(8441, 'good'); serve(8442, 'good', 'AES128-SHA:ECDHE-RSA-AES128-SHA'); serve(8443, 'wrong'); serve(8444, 'expired')
    def to(port):
        # התעבורה של האמולטור יוצאת מהמכונה המארחת, ומשם רק הכתובות של GitHub מופנות לשרת המדומה
        run('sudo iptables -t nat -F OUTPUT')
        ips = set(run("getent ahostsv4 api.github.com github.com release-assets.githubusercontent.com | awk '{print $1}'").split()) | {'140.82.112.0/20', '185.199.108.0/22'}
        for i in ips: run('sudo iptables -t nat -I OUTPUT -p tcp -d %s --dport 443 -j REDIRECT --to-port %d' % (i, port))
        seen.clear()
    install('apks/%s.apk' % APK, P); allow(); first()
    def attempt(name, port, ok):
        to(port); r = ask(); shot(name); say('  ', r[:400]); say('   server saw', seen[:4]); check(name, ('יש גרסה חדשה' in r and 'filter' in r) if ok else ('הבדיקה נכשלה' in r), True); check('  reached the filter', len(seen) > 0); return r
    attempt('filter certificate NOT installed: refused', 8441, False)
    h = run('openssl x509 -in ca/ca.pem -noout -subject_hash_old'); adb('push', 'ca/ca.pem', '/data/local/tmp/ca.pem')
    for d in ('/data/misc/keychain/cacerts-added', '/data/misc/user/0/cacerts-added'):
        sh('mkdir %s; cp /data/local/tmp/ca.pem %s/%s.0 || cat /data/local/tmp/ca.pem > %s/%s.0; chmod 755 %s; chmod 644 %s/%s.0; chown system.system %s %s/%s.0; restorecon -R %s' % (d, d, h, d, h, d, d, h, d, d, h, d)); say(sh('ls -l ' + d).strip())
    attempt('wrong host name: refused', 8443, False)
    attempt('expired: refused', 8444, False)
    attempt('installed, old ciphers only', 8442, True)
    attempt('installed', 8441, True)
    go_install('v1.3'); say('   server saw', seen); check('downloaded and installed through the filter', version(P), 'v1.3'); run('sudo iptables -t nat -F OUTPUT')
finish(P)
