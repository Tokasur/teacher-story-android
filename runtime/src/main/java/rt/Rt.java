package rt;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.HashMap;

/**
 * Règles de base du langage AutoIt : types, conversions, opérateurs, tableaux, @error.
 *
 * <p>Vérifié contre le vrai AutoIt par semantics/ (voir README). Une valeur AutoIt est un Object :
 * Integer (Int32), Long (Int64), Double, String, Boolean, Kw, Bin, Arr, AMap, Fn.
 */
public final class Rt {
    private Rt() { }

    public static int err;
    public static int ext;
    /** @error vient d'un SetError de la fonction en cours : lui seul survit au Return. */
    public static boolean own;
    /** Jamais modifié ; non final pour que javac n'y voie pas une boucle sans fin. */
    public static boolean yes = true;

    // ---------------------------------------------------------------- valeurs

    private static final int BOX_MIN = -1024;
    private static final Integer[] BOX = new Integer[8192];

    static {
        for (int i = 0; i < BOX.length; i++) BOX[i] = i + BOX_MIN;
    }

    public static Object b(int i) {
        int k = i - BOX_MIN;
        return k >= 0 && k < BOX.length ? BOX[k] : (Object) Integer.valueOf(i);
    }

    public static Object b(double d) { return d; }

    public static Object b(boolean x) { return x ? Boolean.TRUE : Boolean.FALSE; }

    /** Entier, ramené à Int32 quand il y tient. */
    public static Object norm(long l) {
        return l == (int) l ? b((int) l) : (Object) Long.valueOf(l);
    }

    /** Copie d'une valeur lue dans une variable (les tableaux et les maps sont des valeurs). */
    public static Object cp(Object o) {
        if (o instanceof Arr) return ((Arr) o).copy();
        if (o instanceof AMap) return ((AMap) o).copy();
        return o;
    }

    // ------------------------------------------------------------ conversions

    /** Nombre au début d'un texte : Integer, Long ou Double. */
    static Number parse(String s) {
        int n = s.length(), p = 0;
        while (p < n && (s.charAt(p) <= ' ')) p++;
        int st = p;
        boolean neg = false;
        if (p < n && (s.charAt(p) == '-' || s.charAt(p) == '+')) neg = s.charAt(p++) == '-';
        if (p + 1 < n && s.charAt(p) == '0' && (s.charAt(p + 1) | 32) == 'x') {
            long v = 0;
            int digits = 0;
            for (p += 2; p < n; p++, digits++) {
                int c = Character.digit(s.charAt(p), 16);
                if (c < 0) break;
                v = (v << 4) | c;
            }
            if (digits <= 8) v = (int) v;
            return (Number) norm(neg ? -v : v);
        }
        int d0 = p;
        long v = 0;
        boolean big = false;
        while (p < n && s.charAt(p) >= '0' && s.charAt(p) <= '9') {
            if (v > (Long.MAX_VALUE - 9) / 10) big = true;
            v = v * 10 + (s.charAt(p++) - '0');
        }
        int intDigits = p - d0;
        boolean real = big;
        int end = p;
        if (p < n && s.charAt(p) == '.') {
            int q = p + 1;
            while (q < n && s.charAt(q) >= '0' && s.charAt(q) <= '9') q++;
            if (intDigits > 0 || q > p + 1) {
                real = true;
                end = q;
                p = q;
            }
        }
        if ((intDigits > 0 || real) && p < n && (s.charAt(p) | 32) == 'e') {
            int q = p + 1;
            if (q < n && (s.charAt(q) == '-' || s.charAt(q) == '+')) q++;
            int q0 = q;
            while (q < n && s.charAt(q) >= '0' && s.charAt(q) <= '9') q++;
            if (q > q0) {
                real = true;
                end = q;
            }
        }
        if (real) return Double.valueOf(s.substring(st, end));
        return (Number) norm(neg ? -v : v);
    }

    public static Number num(Object o) {
        if (o instanceof Number) return (Number) o;
        if (o instanceof String) return parse((String) o);
        if (o instanceof Boolean) return (Boolean) o ? 1 : 0;
        if (o == Kw.DEFAULT) return -1;
        if (o instanceof Bin) return (Number) norm(binToLong((Bin) o));
        if (o instanceof Ptr) return ((Ptr) o).a;
        return 0;
    }

    static long binToLong(Bin x) {
        long v = 0;
        int n = Math.min(8, x.b.length);
        for (int i = n - 1; i >= 0; i--) v = (v << 8) | (x.b[i] & 255);
        return n <= 4 ? (int) v : v;
    }

    public static double d(Object o) {
        if (o instanceof Integer) return (Integer) o;
        if (o instanceof Double) return (Double) o;
        return num(o).doubleValue();
    }

    public static double d(int i) { return i; }

    public static double d(double x) { return x; }

    /** Entier 32 bits (indices, opérations de bits, paramètres entiers). */
    public static int i(Object o) {
        if (o instanceof Integer) return (Integer) o;
        if (o instanceof Double) return i((double) (Double) o);
        if (o instanceof String) o = Bi.int_(o);
        return (int) num(o).longValue();
    }

    public static int i(int i) { return i; }

    /** Hors des 32 bits, le processeur rend -2147483648. */
    public static int i(double x) {
        int r = (int) x;
        return r != Integer.MAX_VALUE && x == x ? r : x >= 0 && x < 2147483648.0 ? r : Integer.MIN_VALUE;
    }

    public static long l(Object o) { return num(o).longValue(); }

    public static String s(Object o) {
        if (o instanceof String) return (String) o;
        if (o instanceof Integer) return Integer.toString((Integer) o);
        if (o instanceof Double) return s((double) (Double) o);
        if (o instanceof Boolean) return (Boolean) o ? "True" : "False";
        if (o instanceof Arr || o instanceof AMap || o instanceof Fn) return "";
        return String.valueOf(o);
    }

    public static String s(int i) { return Integer.toString(i); }

    public static String s(boolean x) { return x ? "True" : "False"; }

    /** Équivalent du %.15g de C. */
    public static String s(double x) {
        if (x == Math.rint(x) && Math.abs(x) < 1e15) {
            if (x == 0 && 1 / x < 0) return "-0";
            return Long.toString((long) x);
        }
        if (Double.isNaN(x)) return Double.doubleToRawLongBits(x) < 0 ? "-nan(ind)" : "nan";
        if (Double.isInfinite(x)) return x > 0 ? "inf" : "-inf";
        double a = Math.abs(x);
        if (a >= 1e-3 && a < 1e7) {
            String t = Double.toString(x);
            if (t.length() <= 15) return t;
        }
        return fmtG(x, 15);
    }

    /** Équivalent du %.17g de C : valeur exacte, pour les comparaisons. */
    public static String g17(double x) {
        return Double.isNaN(x) || Double.isInfinite(x) ? s(x) : fmtG(x, 17);
    }

    static String fmtG(double x, int prec) {
        if (x == 0) return 1 / x < 0 ? "-0" : "0";
        BigDecimal v = new BigDecimal(x).round(new MathContext(prec, RoundingMode.HALF_EVEN));
        int e = v.precision() - v.scale() - 1;
        String digits = v.unscaledValue().abs().toString();
        int z = digits.length();
        while (z > 1 && digits.charAt(z - 1) == '0') z--;
        digits = digits.substring(0, z);
        StringBuilder o = new StringBuilder();
        if (x < 0) o.append('-');
        if (e < -4 || e >= prec) {
            o.append(digits.charAt(0));
            if (z > 1) o.append('.').append(digits, 1, z);
            o.append('e').append(e < 0 ? '-' : '+');
            int ae = Math.abs(e);
            if (ae < 10) o.append('0');
            o.append(ae);
        } else if (e < 0) {
            o.append("0.");
            for (int k = -1; k > e; k--) o.append('0');
            o.append(digits);
        } else {
            for (int k = 0; k <= e; k++) o.append(k < z ? digits.charAt(k) : '0');
            if (z > e + 1) o.append('.').append(digits, e + 1, z);
        }
        return o.toString();
    }

    public static boolean t(Object o) {
        if (o instanceof Boolean) return (Boolean) o;
        if (o instanceof Integer) return (Integer) o != 0;
        if (o instanceof String) return !((String) o).isEmpty();
        if (o instanceof Double) return (Double) o != 0;
        if (o instanceof Long) return (Long) o != 0;
        if (o instanceof Bin) return ((Bin) o).b.length > 0;
        if (o instanceof Ptr) return ((Ptr) o).a != 0;
        return false;
    }

    // ------------------------------------------------------------- opérateurs

    /** Opérateur & : du texte, sauf entre deux Binary. */
    public static Object cat(Object a, Object b) {
        if (a instanceof Bin && b instanceof Bin) {
            byte[] x = ((Bin) a).b, y = ((Bin) b).b, r = java.util.Arrays.copyOf(x, x.length + y.length);
            System.arraycopy(y, 0, r, x.length, y.length);
            return new Bin(r);
        }
        return s(a).concat(s(b));
    }

    private static boolean isInt(Object o) { return o instanceof Integer || o instanceof Long || o instanceof Ptr; }

    /** Opérande gauche : un texte y prend le type du nombre qu'il contient. */
    private static Object left(Object a) { return a instanceof String ? parse((String) a) : a; }

    public static Object add(Object a, Object b) {
        if (a instanceof Integer && b instanceof Integer) return add((int) (Integer) a, (int) (Integer) b);
        if (a instanceof Double && b instanceof Double) return (Double) a + (Double) b;
        if (a == Kw.DEFAULT && isInt(b)) return d(a) + d(b);
        if (isInt(b) && isInt(a = left(a))) {
            long r = l(a) + l(b);
            return a instanceof Long || b instanceof Long ? (Object) Long.valueOf(r) : norm(r);
        }
        return d(a) + d(b);
    }

    public static Object add(int a, int b) {
        int r = a + b;
        return ((a ^ r) & (b ^ r)) < 0 ? (Object) Long.valueOf((long) a + b) : b(r);
    }

    public static Object add(Object a, int b) {
        if (a instanceof Integer) return add((int) (Integer) a, b);
        if (a instanceof Double) return (Double) a + b;
        return add(a, b(b));
    }

    public static Object add(int a, Object b) {
        if (b instanceof Integer) return add(a, (int) (Integer) b);
        if (b instanceof Double) return a + (Double) b;
        return add(b(a), b);
    }

    public static Object sub(Object a, Object b) {
        if (a instanceof Integer && b instanceof Integer) return sub((int) (Integer) a, (int) (Integer) b);
        if (a instanceof Double && b instanceof Double) return (Double) a - (Double) b;
        if (isInt(b) && isInt(a = left(a))) {
            long r = l(a) - l(b);
            return a instanceof Long ? (Object) Long.valueOf(r) : norm(r);
        }
        return d(a) - d(b);
    }

    public static Object sub(int a, int b) {
        int r = a - b;
        return ((a ^ b) & (a ^ r)) < 0 ? (Object) Long.valueOf((long) a - b) : b(r);
    }

    public static Object sub(Object a, int b) {
        if (a instanceof Integer) return sub((int) (Integer) a, b);
        if (a instanceof Double) return (Double) a - b;
        return sub(a, b(b));
    }

    public static Object sub(int a, Object b) {
        if (b instanceof Integer) return sub(a, (int) (Integer) b);
        if (b instanceof Double) return a - (Double) b;
        return sub(b(a), b);
    }

    public static Object mul(Object a, Object b) {
        if (a instanceof Integer && b instanceof Integer) return norm((long) (Integer) a * (Integer) b);
        if (a instanceof Double && b instanceof Double) return (Double) a * (Double) b;
        if (a == Kw.DEFAULT || a == Kw.NULL) return a;
        if (isInt(b) && isInt(a = left(a))) {
            long r = l(a) * l(b);
            return a instanceof Long || b instanceof Long ? (Object) Long.valueOf(r) : norm(r);
        }
        return d(a) * d(b);
    }

    public static Object mul(int a, int b) { return norm((long) a * b); }

    public static Object mul(Object a, int b) {
        if (a instanceof Integer) return norm((long) (Integer) a * b);
        if (a instanceof Double) return (Double) a * b;
        return mul(a, b(b));
    }

    public static Object mul(int a, Object b) {
        if (b instanceof Integer) return norm((long) a * (Integer) b);
        if (b instanceof Double) return a * (Double) b;
        return mul(b(a), b);
    }

    public static Object pow(Object a, Object b) {
        Object x = left(a);
        if (x instanceof Boolean) x = b(i(x));
        Object y = left(b);
        if (y instanceof Boolean) y = b(i(y));
        double r = Math.pow(d(x), d(y));
        if (Double.isNaN(r) && !Double.isNaN(d(x))) return NAN_IND;
        if (isInt(b) && (d(b) == 0 || (isInt(a) && d(a) == 0))) return r;
        if (isInt(x) && isInt(y) && r == Math.rint(r) && Math.abs(r) < 4.6e18) return (long) r;
        return r;
    }

    public static Object neg(Object a) {
        if (a instanceof Integer) return norm(-(long) (Integer) a);
        if (a instanceof Double) return -(Double) a;
        if (a instanceof Long) return -(Long) a;
        if (a instanceof Kw) return a;
        if (a instanceof Boolean) return -d(a);
        return neg(num(a));
    }

    static final double NAN_IND = Double.longBitsToDouble(0xFFF8000000000000L);

    public static double div(double a, double b) {
        double r = a / b;
        return r != r && a == a && b == b ? NAN_IND : r;
    }

    public static boolean eq(Object a, Object b) {
        if (a instanceof Integer && b instanceof Integer) return ((Integer) a).intValue() == (Integer) b;
        if (a instanceof String && b instanceof String) return ((String) a).equalsIgnoreCase((String) b);
        if (a instanceof Kw || b instanceof Kw) return a == b;
        if (a instanceof Boolean || b instanceof Boolean) return t(a) == t(b);
        if (a instanceof Arr || b instanceof Arr || a instanceof AMap || b instanceof AMap) return false;
        if (a instanceof Fn || b instanceof Fn) return a == b;
        if (a instanceof Bin || b instanceof Bin) return java.util.Arrays.equals(Bi.bytes(a), Bi.bytes(b));
        Number x = num(a), y = num(b);
        if (x instanceof Double || y instanceof Double) return x.doubleValue() == y.doubleValue();
        return x.longValue() == y.longValue();
    }

    public static boolean eq(Object a, int b) {
        if (a instanceof Integer) return (Integer) a == b;
        if (a instanceof Double) return (Double) a == b;
        return eq(a, b(b));
    }

    public static boolean eq(int a, Object b) { return eq(b, a); }

    /** Opérateur == : comparaison sensible à la casse. */
    public static boolean seq(Object a, Object b) {
        if (a instanceof String || b instanceof String || a instanceof Boolean || b instanceof Boolean) return s(a).equals(s(b));
        return eq(a, b);
    }

    /**
     * Ordre des textes d'AutoIt : celui de Windows (CompareString), sans tenir compte de la casse.
     * Les signes passent avant les chiffres, puis les lettres ; les accents ne départagent que des
     * mots égaux ; le trait d'union et l'apostrophe sont ignorés, sauf à égalité.
     */
    static int cmpi(String a, String b) {
        if (a.equalsIgnoreCase(b)) return 0;
        String x = plain(a), y = plain(b);
        int n = Math.min(x.length(), y.length());
        for (int k = 0; k < n; k++) {
            int c = weight(x.charAt(k)) - weight(y.charAt(k));
            if (c != 0) return c < 0 ? -1 : 1;
        }
        if (x.length() != y.length()) return x.length() < y.length() ? -1 : 1;
        int c = a.compareToIgnoreCase(b);
        return Integer.signum(c);
    }

    private static int weight(char c) {
        return Character.isLetter(c) ? 0x20000 + c : Character.isDigit(c) ? 0x10000 + c : c;
    }

    /** Minuscules sans accents, trait d'union ni apostrophe. */
    private static String plain(String s) {
        boolean ascii = true;
        for (int i = 0; i < s.length() && ascii; i++) ascii = s.charAt(i) < 128;
        if (!ascii) s = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD);
        StringBuilder o = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '-' && c != '\'' && (c < 0x300 || c > 0x36F)) o.append(Character.toLowerCase(c));
        }
        return o.toString();
    }

    public static boolean lt(Object a, Object b) {
        if (a instanceof Integer && b instanceof Integer) return (Integer) a < (Integer) b;
        if (a instanceof String && b instanceof String) return cmpi((String) a, (String) b) < 0;
        if (a instanceof Kw || b instanceof Kw || a instanceof Arr || b instanceof Arr) return false;
        if (a instanceof Boolean || b instanceof Boolean) {
            a = b(i(Bi.int_(a)));
            b = b(i(Bi.int_(b)));
        }
        Number x = num(a), y = num(b);
        if (x instanceof Double || y instanceof Double) return x.doubleValue() < y.doubleValue();
        return x.longValue() < y.longValue();
    }

    public static boolean lt(Object a, int b) {
        if (a instanceof Integer) return (Integer) a < b;
        if (a instanceof Double) return (Double) a < b;
        return lt(a, b(b));
    }

    public static boolean lt(int a, Object b) {
        if (b instanceof Integer) return a < (Integer) b;
        if (b instanceof Double) return a < (Double) b;
        return lt(b(a), b);
    }

    // ---------------------------------------------------------------- tableaux

    private static AuError notArray(Object a) {
        return new AuError("Subscript used on non-accessible variable (" + Bi.vargettype(a) + ")");
    }

    public static Object get(Object a, int i) {
        if (a instanceof Arr) return ((Arr) a).get(i);
        if (a instanceof AMap) return ((AMap) a).get(b(i));
        throw notArray(a);
    }

    public static Object get(Object a, Object i) {
        if (a instanceof Arr) return ((Arr) a).get(i(i));
        if (a instanceof AMap) return ((AMap) a).get(i);
        throw notArray(a);
    }

    public static Object get(Object a, int i, int j) {
        if (a instanceof Arr) return ((Arr) a).get(i, j);
        if (a instanceof AMap) return get(((AMap) a).get(b(i)), j);
        throw notArray(a);
    }

    /** m["cle"][i] : une map puis le tableau (ou la map) qu'elle contient. */
    public static Object get(Object a, Object i, Object j) {
        if (a instanceof AMap) return get(((AMap) a).get(i), j);
        return get(a, i(i), i(j));
    }

    public static Object get(Object a, int i, int j, int k) {
        if (a instanceof Arr) return ((Arr) a).get(i, j, k);
        throw notArray(a);
    }

    public static void set(Object a, int i, Object v) {
        if (a instanceof Arr) ((Arr) a).set(i, v);
        else if (a instanceof AMap) ((AMap) a).set(b(i), v);
        else throw notArray(a);
    }

    public static void set(Object a, Object i, Object v) {
        if (a instanceof Arr) ((Arr) a).set(i(i), v);
        else if (a instanceof AMap) ((AMap) a).set(i, v);
        else throw notArray(a);
    }

    public static void set(Object a, int i, int j, Object v) {
        if (a instanceof Arr) ((Arr) a).set(i, j, v);
        else throw notArray(a);
    }

    public static void set(Object a, int i, int j, int k, Object v) {
        if (a instanceof Arr) ((Arr) a).set(i, j, k, v);
        else throw notArray(a);
    }

    /** ReDim : renvoie la valeur à remettre dans la variable. */
    public static Object redim(Object a, int... n) {
        int n1 = n.length > 1 ? n[1] : 1, n2 = n.length > 2 ? n[2] : 1;
        if (!(a instanceof Arr)) {
            if (a instanceof AMap) throw notArray(a);
            return n.length == 1 ? new Arr(n[0]) : n.length == 2 ? new Arr(n[0], n1) : new Arr(n[0], n1, n2);
        }
        ((Arr) a).redim(n.length, n[0], n1, n2);
        return a;
    }

    /** Tableau rempli depuis une liste, éventuellement imbriquée ; taille -1 : déduite de la liste. */
    public static Arr init(Object[] v, int... n) {
        int depth = 1;
        for (Object o : v) if (o instanceof Object[]) depth = 2;
        if (n.length == 0) n = depth == 2 ? new int[] {-1, -1} : new int[] {-1};
        if (n[0] < 0) n[0] = v.length;
        if (n.length > 1 && n[1] < 0) {
            n[1] = 0;
            for (Object o : v) if (o instanceof Object[]) n[1] = Math.max(n[1], ((Object[]) o).length);
        }
        if (n.length == 1) {
            Arr a = new Arr(n[0]);
            for (int i = 0; i < v.length; i++) a.set(i, v[i]);
            return a;
        }
        if (n.length == 2) {
            Arr a = new Arr(n[0], n[1]);
            for (int i = 0; i < v.length; i++) {
                if (!(v[i] instanceof Object[])) throw new AuError("Array initializer: row expected");
                Object[] r = (Object[]) v[i];
                for (int j = 0; j < r.length; j++) a.set(i, j, r[j]);
            }
            return a;
        }
        Arr a = new Arr(n[0], n[1], n[2]);
        for (int i = 0; i < v.length; i++) {
            Object[] r = (Object[]) v[i];
            for (int j = 0; j < r.length; j++) {
                Object[] q = (Object[]) r[j];
                for (int k = 0; k < q.length; k++) a.set(i, j, k, q[k]);
            }
        }
        return a;
    }

    /** Éléments parcourus par For...In. */
    public static Object[] each(Object a) {
        if (a instanceof Arr) return ((Arr) a).copy().d;
        if (a instanceof AMap) return ((AMap) a).m.values().toArray();
        return new Object[0];
    }

    // --------------------------------------------------------------- fonctions

    /** Entrée dans une fonction. */
    public static void enter() {
        err = 0;
        ext = 0;
        own = false;
    }

    /** Sortie d'une fonction qui emploie SetError. */
    public static Object ret(Object v) {
        if (!own) {
            err = 0;
            ext = 0;
        }
        own = false;
        return v;
    }

    /** Sortie d'une fonction sans SetError. */
    public static Object ret0(Object v) {
        err = 0;
        ext = 0;
        return v;
    }

    /** Aiguillage d'un fichier traduit : appelle sa fonction numéro id. */
    public interface Disp {
        Object call(int id, Object[] a);
    }

    static final class Entry {
        final Disp disp;
        final int id;
        final int min;
        final int max;
        final Fn fn;

        Entry(Disp disp, int id, int min, int max, Fn fn) {
            this.disp = disp;
            this.id = id;
            this.min = min;
            this.max = max;
            this.fn = fn;
        }
    }

    static final HashMap<String, Entry> FUNCS = new HashMap<>();

    /** spec : "nom,min,max;nom,min,max;..." dans l'ordre des numéros. */
    public static void reg(Disp disp, String spec) {
        int id = 0;
        for (String f : spec.split(";")) {
            String[] p = f.split(",");
            FUNCS.put(p[0], new Entry(disp, id++, Integer.parseInt(p[1]), Integer.parseInt(p[2]), new Fn(p[0].toUpperCase())));
        }
    }

    public static Object fn(String name) {
        Entry e = FUNCS.get(name);
        if (e == null) {
            FUNCS.put(name, e = new Entry(null, 0, 0, 0, new Fn(name.toUpperCase())));
        }
        return e.fn;
    }

    /** Call("nom", ...) et variables de fonction. */
    public static Object call(Object f, Object... a) {
        Entry e = FUNCS.get((f instanceof Fn ? ((Fn) f).name : s(f)).toLowerCase());
        if (e == null || e.disp == null || a.length < e.min || a.length > e.max) {
            err = 0xDEAD;
            ext = 0xBEEF;
            return b(0);
        }
        return e.disp.call(e.id, a);
    }

    /** Vrai si le programme traduit contient cette fonction. */
    public static boolean has(String name) {
        Entry e = FUNCS.get(name.toLowerCase());
        return e != null && e.disp != null;
    }

    public static Object missing(String name, Object... a) {
        throw new UnsupportedOperationException("Fonction AutoIt pas encore fournie : " + name);
    }

    /** Lance une suite de tests ; une erreur est signalée sans arrêter les suivantes. */
    public static void guard(String name, Runnable r) {
        try {
            r.run();
        } catch (AuError.Exit e) {
            throw e;
        } catch (RuntimeException e) {
            guarded++;
            StackTraceElement at = e.getStackTrace()[0];
            for (StackTraceElement x : e.getStackTrace()) {
                if (x.getClassName().startsWith("gen.")) {
                    at = x;
                    break;
                }
            }
            System.out.println("ARRET " + name + " : " + e + " @ " + at);
        }
    }

    public static int guarded;

    public static void nop(Object... o) { }

    public static boolean isArr(Object o) { return o instanceof Arr; }

    public static RuntimeException exit(int code) { throw new AuError.Exit(code); }
}
