from lib import *
start(); sh('date'); say('install', adb('install', '-r', 'apks/probe.apk', t=300).strip()[-60:])
sh('logcat -c'); sh('am start -n il.ozerishi.probe/.Probe')
for _ in range(60):
    time.sleep(3); o = sh('logcat -d -s PROBE:I')
    if 'DONE' in o: break
for l in o.split('\n'): say(re.sub(r'^I/PROBE\s*\(\s*\d+\): |^.*? I PROBE\s*: ', '', l))
say('uname', sh('getprop ro.product.cpu.abi'))
# הגרסה הציבורית 1.3, בדיקת עדכון מההגדרות
P = 'il.ozerishi.notes'; install('apks/v13.apk', P); launch(P); key(MENU, w=1.5); pick('הגדרות'); tap('עדכון גרסה', scroll=True); time.sleep(8); shot('v13-update'); say('v1.3 update check:', texts()[-8:])
finish(P)
