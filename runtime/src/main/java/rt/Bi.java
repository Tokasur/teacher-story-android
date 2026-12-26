package rt;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fonctions intégrées d'AutoIt : nombres, textes, tableaux, dates.
 *
 * <p>Le traducteur lit les signatures de cette classe : le nom Java est celui d'AutoIt en
 * minuscules, chaque nombre d'arguments accepté a sa méthode, et un paramètre Ref est ByRef.
 */
public final class Bi {
    private Bi() { }

    private static void ok() {
        Rt.err = 0;
        Rt.ext = 0;
        Rt.own = false;
    }

    private static void fail(int code) {
        Rt.err = code;
        Rt.ext = 0;
    }

    // ----------------------------------------------------------- @error, types

    public static Object seterror(int e) { return seterror(e, 0); }

    public static Object seterror(int e, int x) {
        Rt.err = e;
        Rt.ext = x;
        Rt.own = true;
        return Rt.b(1);
    }

    public static Object seterror(int e, int x, Object ret) {
        Rt.err = e;
        Rt.ext = x;
        Rt.own = true;
        return ret;
    }

    public static Object setextended(int x) { return setextended(x, Rt.b(1)); }

    public static Object setextended(int x, Object ret) {
        Rt.err = 0;
        Rt.ext = x;
        Rt.own = true;
        return ret;
    }

    public static String vargettype(Object v) {
        ok();
        if (v instanceof Integer) return "Int32";
        if (v instanceof Long) return "Int64";
        if (v instanceof Double) return "Double";
        if (v instanceof String) return "String";
        if (v instanceof Boolean) return "Bool";
        if (v instanceof Kw) return "Keyword";
        if (v instanceof Arr) return "Array";
        if (v instanceof AMap) return "Map";
        if (v instanceof Bin) return "Binary";
        if (v instanceof Fn) return Rt.FUNCS.containsKey(((Fn) v).name.toLowerCase())
                && Rt.FUNCS.get(((Fn) v).name.toLowerCase()).disp != null ? "UserFunction" : "Function";
        if (v instanceof Ptr) return "Ptr";
        if (v instanceof Mem.Struct) return "DLLStruct";
        return "Object";
    }

    private static int is(boolean x) {
        ok();
        return x ? 1 : 0;
    }

    public static int isarray(Object v) { return is(v instanceof Arr); }

    public static int ismap(Object v) { return is(v instanceof AMap); }

    public static int isstring(Object v) { return is(v instanceof String); }

    public static int isnumber(Object v) { return is(v instanceof Number && !(v instanceof Ptr)); }

    public static int isbool(Object v) { return is(v instanceof Boolean); }

    public static int iskeyword(Object v) { return is(v instanceof Kw) * (v == Kw.NULL ? 2 : 1); }

    public static int isbinary(Object v) { return is(v instanceof Bin); }

    public static int isfunc(Object v) { return is(v instanceof Fn) * ("Function".equals(vargettype(v)) ? 2 : 1); }

    public static int isptr(Object v) { return is(v instanceof Ptr); }

    public static int isdllstruct(Object v) { return is(v instanceof Mem.Struct); }

    public static int isobj(Object v) { return is(v instanceof Mem.Com); }

    public static int isint(Object v) {
        return is(v instanceof Integer || v instanceof Long || (v instanceof Double && whole((Double) v)));
    }

    public static int isfloat(Object v) { return is(v instanceof Double && !whole((Double) v)); }

    private static boolean whole(double d) { return d == Math.rint(d) && Math.abs(d) < 9.2e18; }

    public static String funcname(Object f) {
        ok();
        return f instanceof Fn ? ((Fn) f).name : "";
    }

    // ----------------------------------------------------------------- nombres

    private static Object fromDouble(double d) {
        if (d != d) return Rt.b(0);
        return Rt.norm((long) d);
    }

    public static Object int_(Object v) {
        ok();
        if (v instanceof Integer || v instanceof Long) return v;
        if (v instanceof Double) return fromDouble((Double) v);
        if (v instanceof String) {
            String s = (String) v;
            int e = s.toLowerCase().indexOf('e');
            if (e >= 0 && !s.trim().toLowerCase().startsWith("0x")) s = s.substring(0, e);
            Number n = Rt.parse(s);
            return n instanceof Double ? fromDouble(n.doubleValue()) : n;
        }
        if (v == Kw.DEFAULT) return Rt.b(0);
        if (v instanceof Ptr) return ((Ptr) v).a;
        return Rt.num(v);
    }

    public static Object int_(double d) {
        ok();
        int i = (int) d;
        return i != Integer.MAX_VALUE && i != Integer.MIN_VALUE ? Rt.b(i) : fromDouble(d);
    }

    /** flag 1 : Int32, 2 : Int64. */
    public static Object int_(Object v, int flag) {
        Object r = int_(v);
        return flag == 2 ? (Object) Rt.l(r) : flag == 1 ? Rt.b(Rt.i(r)) : r;
    }

    public static Object number(Object v) {
        ok();
        if (v == Kw.DEFAULT) return Rt.b(0);
        if (v instanceof Ptr) return ((Ptr) v).a;
        if (v instanceof Integer && (Integer) v == 0) return 0.0;
        return Rt.num(v);
    }

    public static Object number(Object v, int flag) {
        Object r = number(v);
        return flag == 3 ? (Object) Rt.d(r) : flag == 1 || flag == 2 ? int_(r, flag) : r;
    }

    public static String string(Object v) {
        ok();
        return Rt.s(v);
    }

    public static double abs(double v) {
        ok();
        return Math.abs(v);
    }

    public static Object floor(double v) {
        ok();
        return fromDouble(Math.floor(v));
    }

    public static Object ceiling(double v) {
        ok();
        return fromDouble(Math.ceil(v));
    }

    private static double half(double x) { return x < 0 ? Math.ceil(x - 0.5) : Math.floor(x + 0.5); }

    public static Object round(double v) {
        ok();
        return fromDouble(half(v));
    }

    public static double round(double v, int places) {
        ok();
        double p = Math.pow(10, Math.abs(places));
        return places >= 0 ? half(v * p) / p : half(v / p) * p;
    }

    public static double sqrt(double v) {
        ok();
        return v < 0 ? Rt.NAN_IND : Math.sqrt(v);
    }

    public static double sin(double v) {
        ok();
        return Math.sin(v);
    }

    public static double cos(double v) {
        ok();
        return Math.cos(v);
    }

    public static double tan(double v) {
        ok();
        return Math.tan(v);
    }

    public static double atan(double v) {
        ok();
        return Math.atan(v);
    }

    public static double asin(double v) {
        ok();
        return Math.asin(v);
    }

    public static double acos(double v) {
        ok();
        return Math.acos(v);
    }

    public static double exp(double v) {
        ok();
        return Math.exp(v);
    }

    public static double log(double v) {
        ok();
        return v < 0 ? Rt.NAN_IND : Math.log(v);
    }

    public static Object mod(Object a, Object b) {
        ok();
        if (a instanceof Integer && b instanceof Integer && (Integer) b != 0) return Rt.b((Integer) a % (Integer) b);
        boolean la = a instanceof Integer || a instanceof Long, lb = b instanceof Integer || b instanceof Long;
        if (la && lb && Rt.l(b) != 0) return (Object) (Rt.l(a) % Rt.l(b));
        double r = Rt.d(a) % Rt.d(b);
        return r != r ? Double.NaN : r;
    }

    public static int bitand(int a, int b) {
        ok();
        return a & b;
    }

    public static int bitand(int a, int b, int... c) {
        a &= bitand(a, b);
        for (int x : c) a &= x;
        return a;
    }

    public static int bitor(int a, int b) {
        ok();
        return a | b;
    }

    public static int bitor(int a, int b, int... c) {
        a |= bitor(a, b);
        for (int x : c) a |= x;
        return a;
    }

    public static int bitxor(int a, int b) {
        ok();
        return a ^ b;
    }

    public static int bitxor(int a, int b, int... c) {
        a ^= b;
        ok();
        for (int x : c) a ^= x;
        return a;
    }

    public static int bitnot(int a) {
        ok();
        return ~a;
    }

    /** n > 0 : vers la droite (avec signe), n < 0 : vers la gauche. */
    public static int bitshift(int a, int n) {
        ok();
        return n >= 0 ? a >> n : a << -n;
    }

    public static int bitrotate(int a) { return bitrotate(a, 1); }

    public static int bitrotate(int a, int n) {
        ok();
        int w = a & 0xFFFF;
        n &= 15;
        return ((w << n) | (w >> (16 - n))) & 0xFFFF;
    }

    public static String hex(Object v) {
        ok();
        if (v instanceof String) v = Rt.parse((String) v);
        if (v instanceof Bin) return v.toString().substring(2);
        if (v instanceof Double) return String.format("%016X", Double.doubleToRawLongBits((Double) v));
        if (v instanceof Long || v instanceof Ptr) return String.format("%016X", Rt.l(v));
        return v instanceof Kw ? "00000000" : String.format("%08X", Rt.i(v));
    }

    public static String hex(Object v, int len) {
        String h = hex(v);
        if (h.length() >= len) return h.substring(h.length() - Math.max(0, len));
        StringBuilder s = new StringBuilder();
        while (s.length() < len - h.length()) s.append('0');
        return s + h;
    }

    public static Object dec(String s) {
        ok();
        long v = 0;
        if (s.isEmpty() || s.length() > 16) {
            fail(1);
            return Rt.b(0);
        }
        for (int i = 0; i < s.length(); i++) {
            int c = Character.digit(s.charAt(i), 16);
            if (c < 0) {
                fail(1);
                return Rt.b(0);
            }
            v = (v << 4) | c;
        }
        return s.length() <= 8 ? Rt.b((int) v) : Rt.norm(v);
    }

    // ---------------------------------------------------------------- hasard

    private static final int[] MT = new int[624];
    private static int mti = 625;

    private static void seed(int s) {
        MT[0] = s;
        for (int i = 1; i < 624; i++) MT[i] = 1812433253 * (MT[i - 1] ^ (MT[i - 1] >>> 30)) + i;
        mti = 624;
    }

    /** Mersenne Twister MT19937, comme AutoIt. */
    private static int mt() {
        if (mti > 624) seed((int) System.nanoTime());
        if (mti == 624) {
            for (int k = 0; k < 624; k++) {
                int y = (MT[k] & 0x80000000) | (MT[(k + 1) % 624] & 0x7FFFFFFF);
                MT[k] = MT[(k + 397) % 624] ^ (y >>> 1) ^ ((y & 1) != 0 ? 0x9908B0DF : 0);
            }
            mti = 0;
        }
        int y = MT[mti++];
        y ^= y >>> 11;
        y ^= (y << 7) & 0x9D2C5680;
        y ^= (y << 15) & 0xEFC60000;
        return y ^ (y >>> 18);
    }

    private static double unit() { return (mt() & 0xFFFFFFFFL) * (1.0 / 4294967296.0); }

    public static int srandom(double s) {
        ok();
        seed((int) (long) s);
        return 1;
    }

    public static double random() {
        ok();
        return unit();
    }

    public static Object random(double max) { return random(0, max, 0); }

    public static Object random(double min, double max) { return random(min, max, 0); }

    public static Object random(double min, double max, int flag) {
        ok();
        if (min > max) {
            fail(1);
            return Rt.b(0);
        }
        if (flag == 1) {
            long lo = (long) min, hi = (long) max;
            return Rt.norm(lo == hi ? lo : lo + (mt() >>> 1) % (hi - lo + 1));
        }
        if (min == max) return min;
        return unit() * (max - min) + min;
    }

    // ----------------------------------------------------------------- textes

    public static int stringlen(String s) {
        ok();
        return s.length();
    }

    public static String stringleft(String s, int n) {
        ok();
        return n <= 0 ? "" : n >= s.length() ? s : s.substring(0, n);
    }

    public static String stringright(String s, int n) {
        ok();
        return n <= 0 ? "" : n >= s.length() ? s : s.substring(s.length() - n);
    }

    public static String stringmid(String s, int start) { return stringmid(s, start, -1); }

    public static String stringmid(String s, int start, int n) {
        ok();
        if (start < 1 || start > s.length() || n == 0) return "";
        int a = start - 1;
        return n < 0 || n >= s.length() - a ? s.substring(a) : s.substring(a, a + n);
    }

    public static String stringtrimleft(String s, int n) {
        ok();
        return n <= 0 ? s : n >= s.length() ? "" : s.substring(n);
    }

    public static String stringtrimright(String s, int n) {
        ok();
        return n <= 0 ? s : n >= s.length() ? "" : s.substring(0, s.length() - n);
    }

    public static String stringlower(String s) {
        ok();
        return s.toLowerCase(java.util.Locale.ROOT);
    }

    public static String stringupper(String s) {
        ok();
        StringBuilder b = null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i), u = Character.toUpperCase(c);
            if (u != c) {
                if (b == null) b = new StringBuilder(s);
                b.setCharAt(i, u);
            }
        }
        return b == null ? s : b.toString();
    }

    private static boolean ws(char c) { return c == ' ' || (c >= 9 && c <= 13) || c == 0; }

    public static String stringstripws(String s, int f) {
        ok();
        int a = 0, b = s.length();
        if ((f & 8) != 0) {
            StringBuilder o = new StringBuilder();
            for (int i = 0; i < b; i++) if (!ws(s.charAt(i))) o.append(s.charAt(i));
            return o.toString();
        }
        if ((f & 1) != 0) while (a < b && ws(s.charAt(a))) a++;
        if ((f & 2) != 0) while (b > a && ws(s.charAt(b - 1))) b--;
        if ((f & 4) == 0) return s.substring(a, b);
        StringBuilder o = new StringBuilder();
        for (int i = a; i < b; i++) if (i == a || !ws(s.charAt(i)) || !ws(s.charAt(i - 1))) o.append(s.charAt(i));
        return o.toString();
    }

    public static String stringstripcr(String s) {
        ok();
        return s.replace("\r", "");
    }

    public static int stringcompare(String a, String b) { return stringcompare(a, b, 0); }

    public static int stringcompare(String a, String b, int cs) {
        ok();
        return cs == 1 ? Integer.signum(a.compareTo(b)) : Integer.signum(a.compareToIgnoreCase(b));
    }

    public static int stringinstr(String s, String f) { return stringinstr(s, f, 0, 1, 1, Integer.MAX_VALUE); }

    public static int stringinstr(String s, String f, int cs) { return stringinstr(s, f, cs, 1, 1, Integer.MAX_VALUE); }

    public static int stringinstr(String s, String f, int cs, int occ) {
        return stringinstr(s, f, cs, occ, occ < 0 ? s.length() : 1, Integer.MAX_VALUE);
    }

    public static int stringinstr(String s, String f, int cs, int occ, int start) {
        return stringinstr(s, f, cs, occ, start, Integer.MAX_VALUE);
    }

    public static int stringinstr(String s, String f, int cs, int occ, int start, int count) {
        ok();
        if (f.isEmpty() || occ == 0 || start < 1 || start > Math.max(1, s.length())) {
            if (!f.isEmpty()) fail(1);
            return 0;
        }
        boolean ci = cs != 1;
        int fl = f.length();
        long end = count == Integer.MAX_VALUE ? s.length() : Math.min(s.length(), (long) start - 1 + count);
        if (occ > 0) {
            for (int i = start - 1; i + fl <= end; i++) {
                i = find(s, f, i, ci);
                if (i < 0 || i + fl > end) return 0;
                if (--occ == 0) return i + 1;
            }
        } else {
            for (int i = Math.min(start - 1, s.length() - fl); i >= 0; i--) {
                if (s.regionMatches(ci, i, f, 0, fl) && ++occ == 0) return i + 1;
            }
        }
        return 0;
    }

    private static int find(String s, String f, int from, boolean ci) {
        if (!ci) return s.indexOf(f, from);
        char l = Character.toLowerCase(f.charAt(0)), u = Character.toUpperCase(f.charAt(0));
        for (int i = from, n = s.length() - f.length(); i <= n; i++) {
            char c = s.charAt(i);
            if ((c == l || c == u) && s.regionMatches(true, i, f, 0, f.length())) return i;
        }
        return -1;
    }

    public static String stringreplace(String s, Object f, String r) { return stringreplace(s, f, r, 0, 0); }

    public static String stringreplace(String s, Object f, String r, int occ) { return stringreplace(s, f, r, occ, 0); }

    public static String stringreplace(String s, Object fo, String r, int occ, int cs) {
        ok();
        if (fo instanceof Integer) {
            int p = (Integer) fo;
            if (p < 1 || p + r.length() - 1 > s.length()) {
                fail(1);
                return s;
            }
            Rt.ext = 1;
            return s.substring(0, p - 1) + r + s.substring(p - 1 + r.length());
        }
        String f = Rt.s(fo);
        if (f.isEmpty() || s.isEmpty()) {
            fail(1);
            return s.isEmpty() ? s : "";
        }
        boolean ci = cs != 1;
        int n = 0, fl = f.length();
        if (occ < 0) {
            StringBuilder o = new StringBuilder(s);
            for (int i = s.length() - fl; i >= 0 && n < -occ; i--) {
                if (s.regionMatches(ci, i, f, 0, fl)) {
                    o.replace(i, i + fl, r);
                    n++;
                    i -= fl - 1;
                }
            }
            Rt.ext = n;
            return o.toString();
        }
        StringBuilder o = null;
        int last = 0;
        for (int i = find(s, f, 0, ci); i >= 0; i = find(s, f, last, ci)) {
            if (o == null) o = new StringBuilder(s.length() + 16);
            o.append(s, last, i).append(r);
            last = i + fl;
            if (++n == occ) break;
        }
        Rt.ext = n;
        return o == null ? s : o.append(s, last, s.length()).toString();
    }

    public static Object stringsplit(String s, String delims) { return stringsplit(s, delims, 0); }

    public static Object stringsplit(String s, String d, int f) {
        ok();
        ArrayList<Object> o = new ArrayList<>();
        if ((f & 2) == 0) o.add("");
        if (d.isEmpty()) {
            for (int i = 0; i < s.length(); i++) o.add(s.substring(i, i + 1));
        } else {
            int last = 0, dl = (f & 1) != 0 ? d.length() : 1;
            for (int i = 0; i + dl <= s.length(); i++) {
                if (dl > 1 ? s.startsWith(d, i) : d.indexOf(s.charAt(i)) >= 0) {
                    o.add(s.substring(last, i));
                    last = i + dl;
                    i = last - 1;
                }
            }
            if (last == 0) Rt.err = 1;
            o.add(s.substring(last));
        }
        if ((f & 2) == 0) o.set(0, Rt.b(o.size() - 1));
        return new Arr(o.toArray());
    }

    public static String chr(int c) {
        ok();
        return new String(new byte[] {(byte) c}, CP1252);
    }

    public static String chrw(int c) {
        ok();
        return String.valueOf((char) c);
    }

    public static int asc(String s) {
        ok();
        return s.isEmpty() ? 0 : s.getBytes(CP1252)[0] & 255;
    }

    public static int ascw(String s) {
        ok();
        return s.isEmpty() ? 0 : s.charAt(0);
    }

    private static int all(String s, String re) { return is(s.matches(re)); }

    public static int stringisdigit(Object v) { return all(Rt.s(v), "[0-9]+"); }

    public static int stringisint(Object v) { return all(Rt.s(v), "[-+]?[0-9]+"); }

    public static int stringisfloat(Object v) { return all(Rt.s(v), "[-+]?([0-9]+\\.[0-9]*|\\.[0-9]+)"); }

    public static int stringisalpha(Object v) { return all(Rt.s(v), "\\p{L}+"); }

    public static int stringisalnum(Object v) { return all(Rt.s(v), "[\\p{L}0-9]+"); }

    public static int stringisspace(Object v) { return all(Rt.s(v), "[ \\t-\\r\\x00]+"); }

    public static String stringformat(String f, Object... a) {
        ok();
        StringBuilder o = new StringBuilder();
        int k = 0;
        Matcher m = FORMAT.matcher(f);
        int last = 0;
        while (m.find()) {
            o.append(f, last, m.start());
            last = m.end();
            char c = m.group(4) == null ? 0 : m.group(4).charAt(0);
            if (c == '%') o.append('%');
            else if (c == 0) o.append(esc(m.group().charAt(1)));
            else o.append(one(m.group(1), m.group(2), m.group(3), c, k < a.length ? a[k++] : ""));
        }
        return o.append(f.substring(last)).toString();
    }

    private static final Pattern FORMAT =
            Pattern.compile("%([-+ 0#]*)(\\d*)(?:\\.(\\d*))?([diouxXeEfgGs%])|\\\\[ntr\\\\]");

    private static String esc(char c) { return c == 'n' ? "\n" : c == 't' ? "\t" : c == 'r' ? "\r" : "\\"; }

    private static String one(String flags, String width, String prec, char c, Object v) {
        int p = prec == null ? -1 : prec.isEmpty() ? 0 : Integer.parseInt(prec);
        String body, sign = "";
        boolean number = c != 's';
        if (c == 's') {
            body = Rt.s(v);
            if (p >= 0 && p < body.length()) body = body.substring(0, p);
        } else if ("diouxX".indexOf(c) >= 0) {
            Number n = (Number) number(v);
            long l = n instanceof Double ? (long) (double) n : n.longValue();
            if (c == 'd' || c == 'i') {
                sign = l < 0 ? "-" : flags.contains("+") ? "+" : flags.contains(" ") ? " " : "";
                body = Long.toString(Math.abs(l));
            } else {
                if (!(n instanceof Long)) l &= 0xFFFFFFFFL;
                body = c == 'u' ? Long.toString(l) : c == 'o' ? Long.toOctalString(l) : Long.toHexString(l);
                if (c == 'X') body = body.toUpperCase();
            }
            while (body.length() < p) body = "0" + body;
        } else {
            double d = Rt.d(number(v));
            sign = d < 0 || (d == 0 && 1 / d < 0) ? "-" : flags.contains("+") ? "+" : flags.contains(" ") ? " " : "";
            d = Math.abs(d);
            if (p < 0) p = 6;
            if (Double.isNaN(d) || Double.isInfinite(d)) body = Rt.s(d);
            else if (c == 'f') body = new BigDecimal(d).setScale(p, RoundingMode.HALF_EVEN).toPlainString();
            else if (c == 'e' || c == 'E') {
                body = String.format(java.util.Locale.ROOT, "%." + p + "e", new BigDecimal(d));
            } else body = Rt.fmtG(d, Math.max(1, p));
            if (c == 'E' || c == 'G') body = body.toUpperCase();
        }
        int w = width.isEmpty() ? 0 : Integer.parseInt(width);
        StringBuilder o = new StringBuilder();
        int pad = w - body.length() - sign.length();
        if (flags.contains("-")) {
            o.append(sign).append(body);
            while (pad-- > 0) o.append(' ');
        } else if (flags.contains("0") && number) {
            o.append(sign);
            while (pad-- > 0) o.append('0');
            o.append(body);
        } else {
            while (pad-- > 0) o.append(' ');
            o.append(sign).append(body);
        }
        return o.toString();
    }

    // ---------------------------------------------------- expressions régulières

    private static final Map<String, Pattern> REGEX = new ConcurrentHashMap<>();

    /** PCRE vers java.util.regex : seul le crochet non protégé dans une classe diffère. */
    static Pattern regex(String re) {
        Pattern p = REGEX.get(re);
        if (p != null) return p;
        StringBuilder o = new StringBuilder();
        boolean in = false;
        for (int i = 0; i < re.length(); i++) {
            char c = re.charAt(i);
            if (c == '\\' && i + 1 < re.length()) {
                if (!in && re.charAt(i + 1) == 'Q') {
                    int e = re.indexOf("\\E", i);
                    if (e < 0) e = re.length();
                    o.append(Pattern.quote(re.substring(i + 2, e)));
                    i = Math.min(e + 1, re.length());
                    continue;
                }
                o.append(c).append(re.charAt(++i));
                continue;
            }
            if (in) {
                if (c == ']') in = false;
                else if (c == '[' && i + 1 < re.length() && re.charAt(i + 1) == ':') {
                    int e = re.indexOf(":]", i);
                    String name = re.substring(i + 2, e);
                    o.append("\\p{").append(Character.toUpperCase(name.charAt(0))).append(name.substring(1)).append('}');
                    i = e + 1;
                    continue;
                } else if (c == '[' || (c == '&' && i + 1 < re.length() && re.charAt(i + 1) == '&')) o.append('\\');
                o.append(c);
                continue;
            }
            o.append(c);
            if (c == '[') {
                in = true;
                if (i + 1 < re.length() && re.charAt(i + 1) == '^') o.append(re.charAt(++i));
                if (i + 1 < re.length() && re.charAt(i + 1) == ']') {
                    o.append("\\]");
                    i++;
                }
            }
        }
        p = Pattern.compile(o.toString());
        REGEX.put(re, p);
        return p;
    }

    public static Object stringregexp(String s, String re) { return stringregexp(s, re, 0, 1); }

    public static Object stringregexp(String s, String re, int f) { return stringregexp(s, re, f, 1); }

    public static Object stringregexp(String s, String re, int f, int offset) {
        ok();
        Matcher m = regex(re).matcher(s);
        boolean found = offset <= s.length() + 1 && m.find(offset - 1);
        if (f == 0) return Rt.b(found ? 1 : 0);
        if (!found) {
            fail(1);
            return Rt.b(1);
        }
        ArrayList<Object> o = new ArrayList<>();
        do {
            if (f == 4) {
                ArrayList<Object> one = new ArrayList<>();
                one.add(m.group());
                groups(m, one);
                o.add(new Arr(one.toArray()));
            } else {
                if (f == 2 || m.groupCount() == 0) o.add(m.group());
                groups(m, o);
            }
            Rt.ext = m.end() + 1;
        } while (f >= 3 && m.find());
        return new Arr(o.toArray());
    }

    /** Groupes capturés, sans les derniers s'ils n'ont pas participé. */
    private static void groups(Matcher m, ArrayList<Object> o) {
        int n = m.groupCount();
        while (n > 0 && m.group(n) == null) n--;
        for (int g = 1; g <= n; g++) o.add(m.group(g) == null ? "" : m.group(g));
    }

    public static String stringregexpreplace(String s, String re, String r) { return stringregexpreplace(s, re, r, 0); }

    public static String stringregexpreplace(String s, String re, String r, int count) {
        ok();
        Matcher m = regex(re).matcher(s);
        StringBuilder o = new StringBuilder();
        int last = 0, n = 0;
        while (m.find()) {
            o.append(s, last, m.start());
            last = m.end();
            for (int i = 0; i < r.length(); i++) {
                char c = r.charAt(i);
                if ((c == '$' || c == '\\') && i + 1 < r.length()) {
                    boolean brace = c == '$' && r.charAt(i + 1) == '{';
                    int j = brace ? i + 2 : i + 1, g = 0, st = j;
                    while (j < r.length() && Character.isDigit(r.charAt(j)) && j - st < 2) g = g * 10 + r.charAt(j++) - '0';
                    if (j > st && (!brace || (j < r.length() && r.charAt(j) == '}'))) {
                        if (g <= m.groupCount() && m.group(g) != null) o.append(m.group(g));
                        i = brace ? j : j - 1;
                        continue;
                    }
                    if (c == '\\' && r.charAt(i + 1) == '\\') i++;
                }
                o.append(c);
            }
            if (++n == count) break;
        }
        Rt.ext = n;
        return o.append(s, last, s.length()).toString();
    }

    // ---------------------------------------------------------------- binaires

    static final Charset CP1252 = Charset.forName("windows-1252");

    private static Charset cs(int f) {
        return f == 2 ? StandardCharsets.UTF_16LE : f == 3 ? StandardCharsets.UTF_16BE
                : f == 4 ? StandardCharsets.UTF_8 : CP1252;
    }

    static byte[] bytes(Object v) {
        if (v instanceof Bin) return ((Bin) v).b;
        if (v instanceof String) {
            String s = (String) v;
            if (s.length() > 2 && s.length() % 2 == 0 && s.startsWith("0x") && s.substring(2).matches("[0-9A-Fa-f]+")) {
                byte[] b = new byte[s.length() / 2 - 1];
                for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(i * 2 + 2, i * 2 + 4), 16);
                return b;
            }
            return s.getBytes(CP1252);
        }
        if (v instanceof Boolean) return new byte[] {(byte) ((Boolean) v ? 1 : 0)};
        if (v instanceof Kw || v instanceof Arr || v instanceof AMap) return new byte[0];
        long l = v instanceof Double ? Double.doubleToRawLongBits((Double) v) : Rt.l(v);
        byte[] b = new byte[v instanceof Integer ? 4 : 8];
        for (int i = 0; i < b.length; i++) b[i] = (byte) (l >> (8 * i));
        return b;
    }

    public static Object binary(Object v) {
        ok();
        return new Bin(bytes(v));
    }

    public static int binarylen(Object v) {
        ok();
        return bytes(v).length;
    }

    public static Object binarymid(Object v, int start) { return binarymid(v, start, Integer.MAX_VALUE); }

    public static Object binarymid(Object v, int start, int n) {
        ok();
        byte[] b = bytes(v);
        if (start < 1 || start > b.length || n <= 0) return new Bin(new byte[0]);
        return new Bin(java.util.Arrays.copyOfRange(b, start - 1, (int) Math.min(b.length, (long) start - 1 + n)));
    }

    public static String binarytostring(Object v) { return binarytostring(v, 1); }

    public static String binarytostring(Object v, int f) {
        ok();
        return new String(bytes(v), cs(f));
    }

    public static Object stringtobinary(String s) { return stringtobinary(s, 1); }

    public static Object stringtobinary(String s, int f) {
        ok();
        return new Bin(s.getBytes(cs(f)));
    }

    // --------------------------------------------------------- tableaux et maps

    public static int ubound(Object a) { return ubound(a, 1); }

    public static int ubound(Object a, int dim) {
        ok();
        if (a instanceof Arr) {
            if (dim > ((Arr) a).nd || dim < 0) fail(2);
            return ((Arr) a).size(dim);
        }
        if (a instanceof AMap && dim <= 1) return ((AMap) a).m.size();
        fail(1);
        return 0;
    }

    public static int mapexists(Object m, Object k) { return is(m instanceof AMap && ((AMap) m).m.containsKey(AMap.key(k))); }

    public static Object mapkeys(Object m) {
        ok();
        if (!(m instanceof AMap)) {
            fail(1);
            return Rt.b(0);
        }
        return new Arr(((AMap) m).m.keySet().toArray());
    }

    public static int mapremove(Ref m, Object k) {
        ok();
        return m.v instanceof AMap && ((AMap) m.v).own().remove(AMap.key(k)) != null ? 1 : 0;
    }

    public static Object mapappend(Ref m, Object v) {
        ok();
        int k = 0;
        for (Object o : ((AMap) m.v).m.keySet()) if (o instanceof Integer && (Integer) o >= k) k = (Integer) o + 1;
        ((AMap) m.v).own().put(k, v);
        return (long) k;
    }

    // ------------------------------------------------------------------- temps

    /** Horloge des minuteries ; remplaçable pour rejouer une partie à l'identique. */
    public interface Clock {
        double ms();
    }

    public static Clock clock = () -> System.nanoTime() / 1e6;

    public static double timerinit() {
        ok();
        return clock.ms();
    }

    public static double timerdiff(double t) {
        ok();
        return clock.ms() - t;
    }

    public static int sleep(int ms) {
        ok();
        try {
            Thread.sleep(Math.max(0, ms));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return 1;
    }

    /** Décalage de la date, en jours : un essai peut jouer à un autre moment de l'année. */
    public static int dayShift;

    static Calendar now() {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, dayShift);
        return c;
    }

    private static String fmt(Calendar c) {
        return String.format("%04d/%02d/%02d %02d:%02d:%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1,
                c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), c.get(Calendar.SECOND));
    }

    public static String _nowcalc() {
        ok();
        return fmt(now());
    }

    private static Calendar date(String s) {
        Matcher m = Pattern.compile("(\\d{4})[/\\-.](\\d\\d?)[/\\-.](\\d\\d?)(?:[ T](\\d\\d?):(\\d\\d?)(?::(\\d\\d?))?)?").matcher(s);
        if (!m.lookingAt()) return null;
        int[] v = new int[6];
        for (int i = 0; i < 6; i++) v[i] = m.group(i + 1) == null ? 0 : Integer.parseInt(m.group(i + 1));
        GregorianCalendar c = new GregorianCalendar(java.util.TimeZone.getTimeZone("UTC"));
        c.clear();
        c.set(v[0], v[1] - 1, v[2], v[3], v[4], v[5]);
        return c;
    }

    public static Object _dateadd(String type, int n, String from) {
        ok();
        Calendar c = date(from);
        if (c == null) {
            fail(3);
            return Rt.b(0);
        }
        int f;
        switch (type.toLowerCase()) {
            case "d": f = Calendar.DAY_OF_MONTH; break;
            case "m": f = Calendar.MONTH; break;
            case "y": f = Calendar.YEAR; break;
            case "w": f = Calendar.WEEK_OF_YEAR; break;
            case "h": f = Calendar.HOUR_OF_DAY; break;
            case "n": f = Calendar.MINUTE; break;
            case "s": f = Calendar.SECOND; break;
            default:
                fail(1);
                return Rt.b(0);
        }
        c.add(f, n);
        String r = fmt(c);
        return from.length() <= 10 ? r.substring(0, 10) : r;
    }

    public static Object _datediff(String type, String a, String b) {
        ok();
        Calendar x = date(a), y = date(b);
        if (x == null || y == null) {
            fail(x == null ? 2 : 3);
            return Rt.b(0);
        }
        long s = (y.getTimeInMillis() - x.getTimeInMillis()) / 1000;
        switch (type.toLowerCase()) {
            case "s": return Rt.norm(s);
            case "n": return Rt.norm(s / 60);
            case "h": return Rt.norm(s / 3600);
            case "d": return Rt.norm(s / 86400);
            case "w": return Rt.norm(s / 604800);
            default: throw new AuError("_DateDiff(" + type + ")");
        }
    }

    // ------------------------------------------------------------------ divers

    public static Object call(Object f, Object... a) { return Rt.call(f, a); }

    public static int consolewrite(String s) {
        ok();
        System.out.print(s);
        return s.length();
    }

    public static int consolewriteerror(String s) {
        ok();
        System.err.print(s);
        return s.length();
    }

    private static final HashMap<String, Object> OPTS = new HashMap<>();

    public static Object opt(String name, Object v) {
        ok();
        Object old = OPTS.put(name.toLowerCase(), v);
        return old == null ? Rt.b(0) : old;
    }
}
