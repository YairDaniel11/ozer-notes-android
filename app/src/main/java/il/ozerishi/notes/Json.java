package il.ozerishi.notes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JSON קטן משלנו: כתיבה (מחרוזת בבריחה) וקריאה לעץ של Map/List/String/Long/Double/Boolean/null.
 * org.json הוא סטאב בבדיקות היחידה, ולכן הגיבוי וממשק החיבור עוברים דרך כאן (נבדק ב-JsonTest).
 */
final class Json {
    private Json() {}

    /** מחרוזת JSON במירכאות, עם בריחה. */
    static String quote(String s) {
        if (s == null) return "null";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (ch < 0x20 || ch == ' ' || ch == ' ') {
                        sb.append(String.format(java.util.Locale.ROOT, "\\u%04x", (int) ch));
                    } else {
                        sb.append(ch);
                    }
            }
        }
        return sb.append('"').toString();
    }

    /** בונה אובייקט JSON בסדר ההוספה. */
    static final class Obj {
        private final StringBuilder sb = new StringBuilder("{");
        private boolean first = true;

        private Obj key(String k) {
            if (!first) sb.append(',');
            first = false;
            sb.append(quote(k)).append(':');
            return this;
        }

        Obj put(String k, String v) { key(k).sb.append(quote(v)); return this; }
        Obj put(String k, long v) { key(k).sb.append(v); return this; }
        Obj put(String k, boolean v) { key(k).sb.append(v); return this; }
        /** ערך שכבר בפורמט JSON (מערך או אובייקט). */
        Obj raw(String k, String json) { key(k).sb.append(json); return this; }

        @Override public String toString() {
            return sb.toString() + "}";
        }
    }

    static String array(List<String> jsonItems) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < jsonItems.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(jsonItems.get(i));
        }
        return sb.append(']').toString();
    }

    // ---------- קריאה ----------

    static final class ParseException extends Exception {
        ParseException(String m) {
            super(m);
        }
    }

    static Object parse(String s) throws ParseException {
        Parser p = new Parser(s);
        p.ws();
        Object v = p.value();
        p.ws();
        if (p.i != s.length()) throw new ParseException("תווים מיותרים במיקום " + p.i);
        return v;
    }

    private static final class Parser {
        final String s;
        int i;

        Parser(String s) {
            this.s = s;
        }

        void ws() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        char peek() throws ParseException {
            if (i >= s.length()) throw new ParseException("הקובץ נגמר באמצע");
            return s.charAt(i);
        }

        Object value() throws ParseException {
            char c = peek();
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == '"') return string();
            if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            return number();
        }

        Map<String, Object> object() throws ParseException {
            Map<String, Object> m = new LinkedHashMap<>();
            i++;
            ws();
            if (peek() == '}') { i++; return m; }
            while (true) {
                ws();
                if (peek() != '"') throw new ParseException("צפוי מפתח במיקום " + i);
                String k = string();
                ws();
                if (peek() != ':') throw new ParseException("צפוי ':' במיקום " + i);
                i++;
                ws();
                m.put(k, value());
                ws();
                char c = peek();
                i++;
                if (c == '}') return m;
                if (c != ',') throw new ParseException("צפוי ',' במיקום " + (i - 1));
            }
        }

        List<Object> array() throws ParseException {
            List<Object> l = new ArrayList<>();
            i++;
            ws();
            if (peek() == ']') { i++; return l; }
            while (true) {
                ws();
                l.add(value());
                ws();
                char c = peek();
                i++;
                if (c == ']') return l;
                if (c != ',') throw new ParseException("צפוי ',' במיקום " + (i - 1));
            }
        }

        String string() throws ParseException {
            i++; // "
            StringBuilder sb = new StringBuilder();
            while (true) {
                char c = peek();
                i++;
                if (c == '"') return sb.toString();
                if (c != '\\') {
                    sb.append(c);
                    continue;
                }
                char e = peek();
                i++;
                switch (e) {
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'u':
                        if (i + 4 > s.length()) throw new ParseException("בריחה חתוכה");
                        try {
                            sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                        } catch (NumberFormatException ex) {
                            throw new ParseException("בריחה לא תקינה במיקום " + i);
                        }
                        i += 4;
                        break;
                    default: sb.append(e);
                }
            }
        }

        Object number() throws ParseException {
            int st = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            String n = s.substring(st, i);
            if (n.length() == 0) throw new ParseException("ערך לא צפוי במיקום " + st);
            try {
                if (n.indexOf('.') < 0 && n.indexOf('e') < 0 && n.indexOf('E') < 0) return Long.parseLong(n);
                return Double.parseDouble(n);
            } catch (NumberFormatException e) {
                throw new ParseException("מספר לא תקין: " + n);
            }
        }
    }

    // ---------- גישה נוחה ----------

    static String str(Map<String, Object> m, String k, String def) {
        Object v = m.get(k);
        return v instanceof String ? (String) v : v == null ? def : String.valueOf(v);
    }

    static long lng(Map<String, Object> m, String k, long def) {
        Object v = m.get(k);
        if (v instanceof Number) return ((Number) v).longValue();
        if (v instanceof Boolean) return (Boolean) v ? 1 : 0;
        if (v instanceof String) {
            try {
                return Long.parseLong(((String) v).trim());
            } catch (NumberFormatException e) {
                return def;
            }
        }
        return def;
    }

    static boolean bool(Map<String, Object> m, String k) {
        Object v = m.get(k);
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof Number) return ((Number) v).longValue() != 0;
        return false;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> obj(Object v) {
        return v instanceof Map ? (Map<String, Object>) v : null;
    }

    @SuppressWarnings("unchecked")
    static List<Object> list(Object v) {
        return v instanceof List ? (List<Object>) v : new ArrayList<Object>();
    }
}
