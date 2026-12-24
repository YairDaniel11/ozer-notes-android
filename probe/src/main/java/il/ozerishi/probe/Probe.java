package il.ozerishi.probe;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import java.lang.reflect.Field;
import java.net.Socket;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.*;
import javax.net.ssl.*;

/** בדיקה בלבד: מה כל שרת של GitHub מקבל מאנדרואיד ישן, ואיזו תעודה חסרה. לא חלק מהאפליקציה. */
public class Probe extends Activity {
    static void say(String s) { Log.i("PROBE", s); }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        new Thread(new Runnable() { @Override public void run() { try { go(); } catch (Throwable t) { say("ERR " + Log.getStackTraceString(t)); } say("DONE"); } }).start();
    }
    static final String[] HOSTS = {"api.github.com", "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com"};

    static X509TrustManager system() throws Exception {
        TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        f.init((KeyStore) null);
        for (TrustManager t : f.getTrustManagers()) if (t instanceof X509TrustManager) return (X509TrustManager) t;
        throw new Exception("no tm");
    }

    /** רושם מה אמר האימות של המערכת, וממשיך כדי לראות גם את השלב הבא. לבדיקה בלבד, לא נשלח שום מידע. */
    static class Watch implements X509TrustManager {
        final X509TrustManager t; String verdict = "not asked";
        Watch(X509TrustManager t) { this.t = t; }
        public void checkClientTrusted(X509Certificate[] c, String a) { }
        public void checkServerTrusted(X509Certificate[] c, String a) {
            StringBuilder s = new StringBuilder(a);
            for (X509Certificate x : c) s.append(" | ").append(x.getSubjectX500Principal()).append(" <- ").append(x.getIssuerX500Principal()).append(" ").append(x.getSigAlgName());
            try { t.checkServerTrusted(c, a); verdict = "TRUSTED " + s; } catch (Throwable e) { verdict = "NOT TRUSTED " + e + " " + s; }
        }
        public X509Certificate[] getAcceptedIssuers() { return t.getAcceptedIssuers(); }
    }

    static void hosts(String mode, SSLContext base, Watch w, boolean gcm) {
        for (String h : HOSTS) {
            w.verdict = "not asked";
            String r;
            try {
                SSLSocket s = (SSLSocket) base.getSocketFactory().createSocket(new Socket(h, 443), h, 443, true);
                try { s.getClass().getMethod("setHostname", String.class).invoke(s, h); } catch (Throwable t) { r = "no sni"; }
                List<String> p = new ArrayList<>();
                for (String x : s.getSupportedProtocols()) if (x.startsWith("TLS")) p.add(x);
                s.setEnabledProtocols(p.toArray(new String[0]));
                if (gcm) {
                    List<String> l = new ArrayList<>(GCM.keySet());
                    l.addAll(Arrays.asList(s.getEnabledCipherSuites()));
                    s.setEnabledCipherSuites(l.toArray(new String[0]));
                }
                s.startHandshake();
                r = "OK " + s.getSession().getProtocol() + " " + s.getSession().getCipherSuite() + " hostname=" + HttpsURLConnection.getDefaultHostnameVerifier().verify(h, s.getSession());
                s.close();
            } catch (Throwable t) { r = "FAIL " + t; }
            say(mode + " " + h + ": " + r); say("    " + w.verdict);
        }
    }

    static final Map<String, String> GCM = new LinkedHashMap<>();
    static {
        GCM.put("TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256", "ECDHE-ECDSA-AES128-GCM-SHA256");
        GCM.put("TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256", "ECDHE-RSA-AES128-GCM-SHA256");
        GCM.put("TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384", "ECDHE-ECDSA-AES256-GCM-SHA384");
        GCM.put("TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384", "ECDHE-RSA-AES256-GCM-SHA384");
    }

    @SuppressWarnings("unchecked")
    static void go() throws Exception {
        X509TrustManager sys = system();
        SSLContext d = SSLContext.getInstance("TLSv1.2"); Watch w = new Watch(sys); d.init(null, new TrustManager[]{w}, null);
        SSLSocket s = (SSLSocket) d.getSocketFactory().createSocket();
        say("sdk " + android.os.Build.VERSION.SDK_INT + " " + android.os.Build.VERSION.RELEASE + " socket " + s.getClass() + " provider " + d.getProvider());
        say("suites " + Arrays.toString(s.getSupportedCipherSuites())); say("enabled " + Arrays.toString(s.getEnabledCipherSuites()));
        for (X509Certificate c : sys.getAcceptedIssuers()) say("ROOT " + c.getSubjectX500Principal());
        hosts("1-system", d, w, false);
        try {
            Class<?> n = Class.forName(s.getClass().getPackage().getName() + ".NativeCrypto");
            for (String[] fs : new String[][]{{"STANDARD_TO_OPENSSL_CIPHER_SUITES", "s"}, {"OPENSSL_TO_STANDARD_CIPHER_SUITES", "o"}}) {
                Field f = n.getDeclaredField(fs[0]); f.setAccessible(true); Map<String, String> m = (Map<String, String>) f.get(null);
                say(fs[0] + " " + m.getClass() + " " + m.size());
                for (Map.Entry<String, String> e : GCM.entrySet()) if (fs[1].equals("s")) m.put(e.getKey(), e.getValue()); else m.put(e.getValue(), e.getKey());
            }
            hosts("2-system+gcm", d, w, true);
        } catch (Throwable t) { say("2 reflect failed " + t); }
        try {
            SSLContext c = SSLContext.getInstance("TLS", org.conscrypt.Conscrypt.newProvider()); Watch w2 = new Watch(sys); c.init(null, new TrustManager[]{w2}, null);
            hosts("3-conscrypt", c, w2, false);
        } catch (Throwable t) { say("3 conscrypt failed " + t); }
    }
}
