package rt;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;

/**
 * Mémoire simulée : DllStruct, pointeurs et DllCall.
 *
 * <p>Une adresse est un numéro de bloc (32 bits hauts) et un décalage (32 bits bas) : l'arithmétique
 * de pointeurs du jeu fonctionne sans jamais toucher la vraie mémoire.
 */
public final class Mem {
    private Mem() { }

    static class Block {
        final int id;
        final ByteBuffer b;
        /** Image dont ce bloc est la mémoire, sinon null (les octets sont alors dans l'image, pas ici). */
        Object owner;

        Block(int id, ByteBuffer b) {
            this.id = id;
            this.b = b;
        }
    }

    /** Premier numéro de bloc : une adresse ne ressemble ainsi jamais à un petit entier. */
    private static final int FIRST = 0x100;
    private static final HashMap<Integer, java.lang.ref.Reference<Block>> BLOCKS = new HashMap<>();
    /** Blocs gardés en vie explicitement (VirtualAlloc, images). */
    private static final HashMap<Integer, Block> KEPT = new HashMap<>();
    private static int next = FIRST;
    private static int sweep;

    static Block wrap(ByteBuffer b) {
        Block k = new Block(next++, b.order(ByteOrder.LITTLE_ENDIAN));
        BLOCKS.put(k.id, new java.lang.ref.WeakReference<>(k));
        if (++sweep >= 4096) {
            sweep = 0;
            BLOCKS.values().removeIf(r -> r.get() == null);
        }
        return k;
    }

    static Block alloc(int size) { return wrap(ByteBuffer.allocate(Math.max(1, size))); }

    static Block keep(Block k) {
        KEPT.put(k.id, k);
        return k;
    }

    static void free(long addr) {
        int id = (int) (addr >>> 32);
        KEPT.remove(id);
        BLOCKS.remove(id);
    }

    static Ptr ptr(Block k, int off) { return new Ptr(((long) k.id << 32) | (off & 0xFFFFFFFFL)); }

    static Block block(long addr) {
        java.lang.ref.Reference<Block> r = BLOCKS.get((int) (addr >>> 32));
        Block k = r == null ? null : r.get();
        if (k == null) throw new AuError(String.format("Adresse invalide : 0x%X", addr));
        return k;
    }

    static int off(long addr) { return (int) addr; }

    // --------------------------------------------------------------- structures

    private static final class Field {
        String name;
        char type;       // b octet, B char, H wchar, s short, w word, i int, u uint, l int64, p ptr, f float, d double
        int size;
        int count;
        int off;
    }

    private static final class Layout {
        final ArrayList<Field> fields = new ArrayList<>();
        final HashMap<String, Field> names = new HashMap<>();
        int size;
    }

    private static final HashMap<String, Layout> LAYOUTS = new HashMap<>();

    public static final class Struct {
        final Layout layout;
        final Block block;
        final int base;

        Struct(Layout layout, Block block, int base) {
            this.layout = layout;
            this.block = block;
            this.base = base;
        }

        @Override public String toString() { return ""; }
    }

    private static char type(String t) {
        switch (t) {
            case "byte": case "boolean": return 'b';
            case "char": return 'B';
            case "wchar": return 'H';
            case "short": return 's';
            case "ushort": case "word": return 'w';
            case "int": case "long": case "bool": return 'i';
            case "uint": case "ulong": case "dword": return 'u';
            case "int64": case "uint64": return 'l';
            case "ptr": case "hwnd": case "handle": return 'p';
            case "int_ptr": case "long_ptr": case "lresult": case "lparam":
            case "uint_ptr": case "ulong_ptr": case "dword_ptr": case "wparam": return 'l';
            case "float": return 'f';
            case "double": return 'd';
            default: throw new AuError("DllStruct : type inconnu " + t);
        }
    }

    private static int size(char t) {
        switch (t) {
            case 'b': case 'B': return 1;
            case 'H': case 's': case 'w': return 2;
            case 'i': case 'u': case 'f': return 4;
            default: return 8;
        }
    }

    private static Layout layout(String def) {
        Layout l = LAYOUTS.get(def);
        if (l != null) return l;
        l = new Layout();
        int pack = 8, off = 0, maxAlign = 1;
        for (String part : def.split(";")) {
            part = part.trim();
            if (part.isEmpty()) continue;
            String[] w = part.split("\\s+", 2);
            String t = w[0].toLowerCase();
            if (t.equals("align")) {
                pack = Integer.parseInt(w[1].trim());
                continue;
            }
            if (t.equals("struct") || t.equals("endstruct")) continue;
            Field f = new Field();
            String rest = w.length > 1 ? w[1].trim() : "";
            int k = t.indexOf('[');
            if (k >= 0) {
                rest = t.substring(k);
                t = t.substring(0, k);
            }
            f.count = 1;
            k = rest.indexOf('[');
            boolean array = k >= 0;
            if (array) {
                f.count = Integer.parseInt(rest.substring(k + 1, rest.indexOf(']')).trim());
                rest = rest.substring(0, k).trim();
            }
            f.name = rest.toLowerCase();
            f.type = type(t);
            f.size = size(f.type);
            int al = Math.min(pack, f.size);
            maxAlign = Math.max(maxAlign, al);
            off = (off + al - 1) / al * al;
            f.off = off;
            off += f.size * f.count;
            l.fields.add(f);
            if (!f.name.isEmpty()) l.names.put(f.name, f);
        }
        l.size = (off + maxAlign - 1) / maxAlign * maxAlign;
        LAYOUTS.put(def, l);
        return l;
    }

    public static Object dllstructcreate(String def) {
        Rt.err = 0;
        Layout l = layout(def);
        return new Struct(l, alloc(l.size), 0);
    }

    public static Object dllstructcreate(String def, Object p) {
        Rt.err = 0;
        long a = Rt.l(p);
        if (a == 0) {
            Rt.err = 1;
            return Rt.b(0);
        }
        return new Struct(layout(def), block(a), off(a));
    }

    private static Field field(Struct s, Object key) {
        Field f = null;
        if (key instanceof String) f = s.layout.names.get(((String) key).toLowerCase());
        else {
            int i = Rt.i(key);
            if (i >= 1 && i <= s.layout.fields.size()) f = s.layout.fields.get(i - 1);
        }
        return f;
    }

    private static Object read(Struct s, Field f, int i) {
        ByteBuffer b = s.block.b;
        int o = s.base + f.off + i * f.size;
        switch (f.type) {
            case 'b': return Rt.b(b.get(o) & 255);
            case 'B': return Bi.chr(b.get(o));
            case 'H': return String.valueOf(b.getChar(o));
            case 's': return Rt.b(b.getShort(o));
            case 'w': return Rt.b(b.getShort(o) & 0xFFFF);
            case 'i': return Rt.b(b.getInt(o));
            case 'u': return b.getInt(o) & 0xFFFFFFFFL;
            case 'l': return b.getLong(o);
            case 'p': return new Ptr(b.getLong(o));
            case 'f': return (double) b.getFloat(o);
            default: return b.getDouble(o);
        }
    }

    public static Object dllstructgetdata(Object so, Object key) {
        Rt.err = 0;
        Struct s = (Struct) so;
        Field f = field(s, key);
        if (f == null) {
            Rt.err = 2;
            return Rt.b(0);
        }
        int o = s.base + f.off;
        if (f.type == 'H' || f.type == 'B') {
            StringBuilder t = new StringBuilder();
            for (int i = 0; i < f.count; i++) {
                char c = f.type == 'H' ? s.block.b.getChar(o + 2 * i) : (char) (s.block.b.get(o + i) & 255);
                if (c == 0) break;
                t.append(c);
            }
            return f.type == 'H' ? t.toString() : new String(t.toString().getBytes(java.nio.charset.StandardCharsets.ISO_8859_1), Bi.CP1252);
        }
        if (f.type == 'b' && f.count > 1) {
            byte[] x = new byte[f.count];
            for (int i = 0; i < x.length; i++) x[i] = s.block.b.get(o + i);
            return new Bin(x);
        }
        return read(s, f, 0);
    }

    public static Object dllstructgetdata(Object so, Object key, Object index) {
        if (index instanceof Kw) return dllstructgetdata(so, key);
        Rt.err = 0;
        Struct s = (Struct) so;
        Field f = field(s, key);
        int i = Rt.i(index);
        if (f == null || i < 1 || i > f.count) {
            Rt.err = f == null ? 2 : 3;
            return Rt.b(0);
        }
        return read(s, f, i - 1);
    }

    private static void write(Struct s, Field f, int i, Object v) {
        ByteBuffer b = s.block.b;
        int o = s.base + f.off + i * f.size;
        switch (f.type) {
            case 'b': case 'B': b.put(o, (byte) (v instanceof String && f.type == 'B' ? Bi.asc((String) v) : Rt.l(v))); break;
            case 'H': b.putChar(o, v instanceof String ? (((String) v).isEmpty() ? 0 : ((String) v).charAt(0)) : (char) Rt.i(v)); break;
            case 's': case 'w': b.putShort(o, (short) Rt.l(v)); break;
            case 'i': case 'u': b.putInt(o, (int) Rt.l(v)); break;
            case 'l': case 'p': b.putLong(o, Rt.l(v)); break;
            case 'f': b.putFloat(o, (float) Rt.d(v)); break;
            default: b.putDouble(o, Rt.d(v));
        }
    }

    public static Object dllstructsetdata(Object so, Object key, Object v) {
        Rt.err = 0;
        Struct s = (Struct) so;
        Field f = field(s, key);
        if (f == null) {
            Rt.err = 2;
            return Rt.b(0);
        }
        if (f.type == 'H' || f.type == 'B') {
            byte[] raw = f.type == 'B' ? Rt.s(v).getBytes(Bi.CP1252) : null;
            String t = Rt.s(v);
            int n = raw != null ? raw.length : t.length();
            for (int i = 0; i < f.count; i++) {
                int o = s.base + f.off + i * f.size;
                if (raw != null) s.block.b.put(o, i < n ? raw[i] : 0);
                else s.block.b.putChar(o, i < n ? t.charAt(i) : 0);
            }
        } else if (f.type == 'b' && (v instanceof Bin || v instanceof String)) {
            byte[] x = Bi.bytes(v);
            for (int i = 0; i < Math.min(x.length, f.count); i++) s.block.b.put(s.base + f.off + i, x[i]);
        } else write(s, f, 0, v);
        return dllstructgetdata(so, key);
    }

    public static Object dllstructsetdata(Object so, Object key, Object v, Object index) {
        if (index instanceof Kw) return dllstructsetdata(so, key, v);
        Rt.err = 0;
        Struct s = (Struct) so;
        Field f = field(s, key);
        int i = Rt.i(index);
        if (f == null || i < 1 || i > f.count) {
            Rt.err = f == null ? 2 : 3;
            return Rt.b(0);
        }
        write(s, f, i - 1, v);
        return Rt.b(1);
    }

    public static int dllstructgetsize(Object so) {
        Rt.err = 0;
        return ((Struct) so).layout.size;
    }

    public static Object dllstructgetptr(Object so) {
        Rt.err = 0;
        return ptr(((Struct) so).block, ((Struct) so).base);
    }

    public static Object dllstructgetptr(Object so, Object key) {
        Rt.err = 0;
        Struct s = (Struct) so;
        return ptr(s.block, s.base + field(s, key).off);
    }

    // -------------------------------------------------------------- opérateur .

    public static Object dot(Object o, String name) {
        if (o instanceof AMap) return ((AMap) o).get(name);
        if (o instanceof Struct) return dllstructgetdata(o, name);
        throw new AuError("Objet COM absent : ." + name);
    }

    public static void dotset(Object o, String name, Object v) {
        if (o instanceof AMap) ((AMap) o).set(name, v);
        else if (o instanceof Struct) dllstructsetdata(o, name, v);
        else throw new AuError("Objet COM absent : ." + name);
    }

    public static Object dotcall(Object o, String name, Object... a) {
        Rt.err = 0;
        if (o instanceof Com) return ((Com) o).call(name.toLowerCase(), a);
        throw new AuError("Objet COM absent : ." + name + "()");
    }

    /** Objet COM refait en Java ; les paramètres de sortie arrivent dans des Ref. */
    interface Com {
        Object call(String method, Object[] a);
    }

    // ----------------------------------------------------------------- DllCall

    /** Fonction Windows remplacée : reçoit les valeurs des paramètres, rend le résultat. */
    public interface Native {
        Object call(Object[] a);
    }

    static final HashMap<String, Native> DLL = new HashMap<>();
    /** Routines en code machine du jeu, reconnues à leurs octets. */
    static final HashMap<String, Native> CODE = new HashMap<>();

    static {
        DLL.put("virtualalloc", a -> ptr(keep(alloc((int) Rt.l(a[1]))), 0));
        DLL.put("virtualfree", a -> {
            free(Rt.l(a[0]));
            return Rt.b(1);
        });
        DLL.put("rtlmovememory", a -> {
            move(address(a[0]), address(a[1]), (int) Rt.l(a[2]));
            return Rt.b(0);
        });
    }

    /** Adresse d'un argument « ptr » ou « struct* ». */
    static long address(Object o) { return Rt.l(o instanceof Struct ? dllstructgetptr(o) : o); }

    static void move(long dst, long src, int n) {
        byte[] t = new byte[n];
        ByteBuffer s = block(src).b.duplicate(), d = block(dst).b.duplicate();
        s.position(off(src));
        s.get(t);
        d.position(off(dst));
        d.put(t);
    }

    public static Object dllopen(String name) {
        Rt.err = 0;
        return Rt.b(1);
    }

    public static int dllclose(Object h) {
        Rt.err = 0;
        return 1;
    }

    private static Object invoke(Native f, Object[] p) {
        Object[] a = new Object[p.length / 2], r = new Object[p.length / 2 + 1];
        for (int i = 0; i < a.length; i++) a[i] = p[2 * i + 1];
        Rt.err = 0;
        r[0] = f.call(a);
        // Paramètres de sortie (« ptr* », « handle* ») : la fonction les a écrits dans a.
        for (int i = 0; i < a.length; i++) r[i + 1] = a[i];
        return new Arr(r);
    }

    public static Object dllcall(Object dll, String ret, String name, Object... p) {
        Native f = DLL.get(name.toLowerCase());
        if (f == null) throw new UnsupportedOperationException("DllCall pas encore fourni : " + name);
        return invoke(f, p);
    }

    public static Object dllcalladdress(String ret, Object addr, Object... p) {
        Native f = CODE.get(signature(Rt.l(addr)));
        if (f == null) throw new UnsupportedOperationException("Code machine inconnu : " + signature(Rt.l(addr)));
        return invoke(f, p);
    }

    /** Empreinte du bloc de code. */
    private static String signature(long addr) {
        ByteBuffer b = block(addr).b;
        long h = 1469598103934665603L;
        int n = b.capacity();
        while (n > 0 && b.get(n - 1) == 0) n--;
        for (int i = 0; i < n; i++) h = (h ^ (b.get(i) & 255)) * 1099511628211L;
        return String.format("%d:%016x", n, h);
    }
}
