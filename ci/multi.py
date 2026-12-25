"""לוח, מקליט ושעון: עדכון מלא מתוך האפליקציה (בנייה "ישנה" עם התיקון > הגרסה הציבורית), הבנייה החדשה מעל הציבורית, ומסנן רשת מדומה."""
from lib import *
import threading, ssl, http.server, json, hashlib
APP, PART = sys.argv[2], sys.argv[3]; APK = 'low'
P = 'il.ozerishi.' + APP; NEXT = None; PUB = {'luach': 'v1.7', 'recorder': 'v1.6', 'clock': 'v1.7', 'notes': 'v1.4'}[APP]; PREV = {'luach': 'v1.6', 'recorder': 'v1.5', 'clock': 'v1.6', 'notes': 'v1.3'}[APP]; KEY = 'autoUpdate' if APP == 'notes' else 'auto_update'
start(); sh('settings put global package_verifier_enable 0; settings put global verifier_verify_adb_installs 0')
if API < 26: sh('settings put global install_non_market_apps 1; settings put secure install_non_market_apps 1')
def allow():
    if API >= 26: sh('appops set %s REQUEST_INSTALL_PACKAGES allow' % P)
    # בלי הצעה אוטומטית שקופצת באמצע הבדיקה, וסימן שצריך לשרוד את העדכון
    launch(P); sh('am force-stop ' + P)
    f = '/data/data/%s/shared_prefs/%s.xml' % (P, APP); x = sh('cat ' + f); add = '<boolean name="%s" value="false" /><string name="ciProbe">שלום</string>' % KEY
    x = re.sub(r'</map>|<map\s*/>', lambda m: ('' if m.group(0) == '</map>' else '<map>') + add + '</map>', x[x.index('<?xml'):]) if '<?xml' in x else "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map>" + add + '</map>'
    open('p.xml', 'w').write(x); adb('push', 'p.xml', '/data/local/tmp/p.xml')
    own = re.search(r'u0_a\d+', sh('ls -l /data/data | grep "%s$"' % P)).group(0)
    sh('mkdir /data/data/%s/shared_prefs; cat /data/local/tmp/p.xml > %s; chown %s.%s /data/data/%s/shared_prefs %s; chmod 771 /data/data/%s/shared_prefs; chmod 660 %s; restorecon -R /data/data/%s/shared_prefs' % (P, f, own, own, P, f, P, f, P))
    if APP == 'clock': sh('am start -a android.intent.action.SET_ALARM -n %s/.ApiActivity --ei android.intent.extra.alarm.HOUR 7 --ei android.intent.extra.alarm.MINUTES 35 --ez android.intent.extra.alarm.SKIP_UI true' % P); time.sleep(3)
def state(n):
    """כל קובצי הנתונים של האפליקציה, בלי מטמון ויומן."""
    sh('am force-stop ' + P); import shutil; shutil.rmtree('st', True); os.makedirs('st'); r = {}
    for d in ('files', 'databases'):
        adb('pull', '/data/data/%s/%s' % (P, d), 'st/' + d)
    for b, _, fs in os.walk('st'):
        for f in fs:
            if not re.search('log|journal|-wal|-shm|profile', f): r[os.path.relpath(os.path.join(b, f), 'st')] = hashlib.md5(open(os.path.join(b, f), 'rb').read()).hexdigest()
    p = prefs(P, APP); say('  state', n, r, p); return r, p
def same(name, a, b):
    check(name + ': data files', {k: b[0].get(k) for k in a[0]}, a[0])
    check(name + ': settings', {k: (v, b[1].get(k)) for k, v in a[1].items() if b[1].get(k) != v and 'update' not in k.lower() and 'backup' not in k.lower() and 'last' not in k.lower()}, {})
    check(name + ': marker', b[1].get('ciProbe'), 'שלום')
def ask():
    sh('am force-stop ' + P); launch(P, '.SettingsActivity')
    for _ in range(4):
        tap('עדכון גרסה', scroll=True, w=3)
        if find('הגדרות', True) is None: break
        swipe()
    for _ in range(70):
        if not any('בודק אם יש' in x for x in texts()): break
        time.sleep(1)
    return ' | '.join(texts()[-8:])
def go_install(want):
    if API < 21 and PART == 'low': key(CENTER, w=2)
    else: tap('עדכן כעת', scroll=True)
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

if PART in ('low', 'prev'):
    install('apks/%s.apk' % PART, P); allow(); check('starts from', version(P), 'v1.0' if PART == 'low' else PREV); a = state('a')
    if API < 21 and PART == 'prev': check('public file over previous version', install('apks/pub.apk', P))
    else:
        if API < 21:
            # כמו במכשיר מקשים: מגיעים לשורה בחצים ולוחצים אישור, בלי לגעת במסך
            launch(P, '.SettingsActivity'); key(DOWN); check('keys reach the row', keys_to('עדכון גרסה', n=60)); key(CENTER, w=4); r = ''
            for _ in range(40):
                r = ' | '.join(texts())
                if 'בודק אם יש' not in r: break
                time.sleep(1)
        else: r = ask()
        shot('check'); say('  check:', r)
        if API < 21:
            check('focus on update button', ftext(), 'עדכן כעת'); check('button on screen', find('עדכן כעת') is not None)
        if not check('update offered', PUB in r if API < 21 else 'יש גרסה חדשה' in r and PUB in r and 'מה תוקן' in r): finish(P)
        go_install(PUB)
    check('public version installed', version(P), PUB); launch(P); time.sleep(3); shot('main'); same('after update', a, state('b'))
    r = ask(); shot('latest'); say('  check:', r); check('check works', 'יש לך את הגרסה האחרונה' in r)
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
    APKB = open('apks/pub.apk', 'rb').read(); seen = []
    class H(http.server.BaseHTTPRequestHandler):
        def log_message(self, *a): pass
        def do_GET(self):
            h = self.headers.get('Host', ''); seen.append(h + self.path + ' ' + self.connection.cipher()[0])
            if h.startswith('api.'): code, body, loc = 200, json.dumps({'tag_name': PUB, 'body': 'filter', 'assets': [{'name': 'ozer.apk', 'size': len(APKB), 'browser_download_url': 'https://github.com/a/ozer-notes.apk'}]}).encode(), None
            elif h.startswith('github.com'): code, body, loc = 302, b'', 'https://release-assets.githubusercontent.com/b'
            else: code, body, loc = 200, APKB, None
            self.send_response(code); self.send_header('Content-Length', str(len(body)))
            if loc: self.send_header('Location', loc)
            self.end_headers(); self.wfile.write(body)
    class S(http.server.ThreadingHTTPServer):
        def handle_error(self, r, a): seen.append('handshake: ' + str(sys.exc_info()[1])[:120])
        def finish_request(self, r, a):
            r.settimeout(20); seen.append('connect'); s = self.ctx.wrap_socket(r, server_side=True); self.RequestHandlerClass(s, a, self); s.close()
    def serve(port, c, ciphers=None):
        x = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); x.load_cert_chain('ca/%s.pem' % c, 'ca/%s.key' % c)
        if ciphers: x.maximum_version = ssl.TLSVersion.TLSv1_2; x.set_ciphers(ciphers)
        s = S(('0.0.0.0', port), H); s.ctx = x; threading.Thread(target=s.serve_forever, daemon=True).start()
    serve(8441, 'good'); serve(8442, 'good', 'AES128-SHA:ECDHE-RSA-AES128-SHA'); serve(8443, 'wrong'); serve(8444, 'expired')
    def to(port):
        # התעבורה של האמולטור יוצאת מהמכונה המארחת בקבוצה emu, וכל פורט 443 שלה מופנה לשרת המדומה
        run('sudo iptables -t nat -F OUTPUT; sudo iptables -t nat -A OUTPUT -p tcp --dport 443 -m owner --gid-owner emu -j REDIRECT --to-port %d' % port)
        seen.clear()
    install('apks/%s.apk' % APK, P); allow()
    def attempt(name, port, ok):
        to(port); r = ask(); shot(name.replace(':', '')); say('  ', r[:400]); say('   server saw', seen[:4]); check(name, ('יש גרסה חדשה' in r and 'filter' in r) if ok else ('הבדיקה נכשלה' in r), True); check('  reached the filter', len(seen) > 0); check('  got a request only when trusted', any('/releases/' in x for x in seen), ok); return r
    attempt('filter certificate NOT installed: refused', 8441, False)
    h = run('openssl x509 -in ca/ca.pem -noout -subject_hash_old'); adb('push', 'ca/ca.pem', '/data/local/tmp/ca.pem')
    for d in ('/data/misc/keychain/cacerts-added', '/data/misc/user/0/cacerts-added'):
        sh('mkdir %s; cp /data/local/tmp/ca.pem %s/%s.0 || cat /data/local/tmp/ca.pem > %s/%s.0; chmod 755 %s; chmod 644 %s/%s.0; chown system.system %s %s/%s.0; restorecon -R %s' % (d, d, h, d, h, d, d, h, d, d, h, d)); say(sh('ls -l ' + d).strip())
    attempt('wrong host name: refused', 8443, False)
    attempt('expired: refused', 8444, False)
    attempt('installed, old ciphers only', 8442, True)
    attempt('installed', 8441, True)
    go_install(PUB); say('   server saw', seen); check('downloaded and installed through the filter', version(P), PUB); run('sudo iptables -t nat -F OUTPUT')
finish(P)
