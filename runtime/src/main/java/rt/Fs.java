package rt;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.HashMap;

/** Fichiers, dossiers, .ini et variables d'environnement. */
public final class Fs {
    private Fs() { }

    private static void ok() {
        Rt.err = 0;
        Rt.ext = 0;
    }

    private static int bool(boolean b) {
        ok();
        return b ? 1 : 0;
    }

    // ----------------------------------------------------------------- chemins

    /** Fichier local vers chemin au format Windows, tel que le jeu les manipule. */
    public static String windows(File f) { return "C:" + f.getAbsolutePath().replace('/', '\\'); }

    /** Chemin Windows vers fichier local ; la casse est ignorée comme sous Windows. */
    static File file(String path) {
        String p = path.replace('\\', '/');
        if (p.length() > 1 && p.charAt(1) == ':') p = p.substring(2);
        File f = new File(p);
        if (f.exists() || p.isEmpty()) return f;
        File cur = p.startsWith("/") ? new File("/") : new File(".");
        for (String part : p.split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) {
                try {
                    cur = cur.getCanonicalFile().getParentFile();
                } catch (IOException e) {
                    return f;
                }
                if (cur == null) return f;
                continue;
            }
            File n = new File(cur, part);
            if (!n.exists()) {
                String[] names = cur.list();
                if (names != null) for (String s : names) if (s.equalsIgnoreCase(part)) n = new File(cur, s);
            }
            cur = n;
        }
        return cur;
    }

    public static int fileexists(String p) { return bool(!p.isEmpty() && file(p).exists()); }

    public static Object filegetsize(String p) {
        ok();
        File f = file(p);
        if (!f.isFile()) {
            Rt.err = 1;
            return Rt.b(0);
        }
        return Rt.norm(f.length());
    }

    private static boolean match(String pat, String name) {
        StringBuilder re = new StringBuilder();
        for (char c : pat.toCharArray()) re.append(c == '*' ? ".*" : c == '?' ? "." : java.util.regex.Pattern.quote("" + c));
        return name.toLowerCase().matches(pat.equals("*.*") ? ".*" : re.toString().toLowerCase().replace("\\q", "\\Q").replace("\\e", "\\E"));
    }

    private static File[] glob(String pattern) {
        String p = pattern.replace('\\', '/');
        int k = p.lastIndexOf('/');
        String mask = p.substring(k + 1);
        if (mask.indexOf('*') < 0 && mask.indexOf('?') < 0) {
            File f = file(p);
            return f.exists() ? new File[] {f} : new File[0];
        }
        File[] l = file(k < 0 ? "." : p.substring(0, k + 1)).listFiles((d, n) -> match(mask, n));
        if (l == null) return new File[0];
        Arrays.sort(l, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        return l;
    }

    public static int filedelete(String p) {
        boolean done = false;
        if (file(p).isDirectory()) p += "/*.*";
        for (File f : glob(p)) if (f.isFile()) done |= f.delete();
        return bool(done);
    }

    public static int filecopy(String a, String b) { return filecopy(a, b, 0); }

    public static int filecopy(String a, String b, int flag) { return transfer(a, b, flag, false); }

    public static int filemove(String a, String b) { return filemove(a, b, 0); }

    public static int filemove(String a, String b, int flag) { return transfer(a, b, flag, true); }

    private static int transfer(String a, String b, int flag, boolean move) {
        try {
            File[] src = glob(a);
            if (src.length == 0) return bool(false);
            for (File s : src) {
                File d = file(b);
                if (d.isDirectory()) d = new File(d, s.getName());
                if (d.exists() && (flag & 1) == 0) return bool(false);
                if ((flag & 8) != 0 && d.getParentFile() != null) d.getParentFile().mkdirs();
                if (move) Files.move(s.toPath(), d.toPath(), StandardCopyOption.REPLACE_EXISTING);
                else Files.copy(s.toPath(), d.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            return bool(true);
        } catch (IOException e) {
            return bool(false);
        }
    }

    public static int dircreate(String p) {
        File f = file(p);
        return bool(f.isDirectory() || f.mkdirs());
    }

    private static boolean wipe(File f) {
        File[] l = f.listFiles();
        if (l != null) for (File x : l) wipe(x);
        return f.delete();
    }

    public static int dirremove(String p) { return dirremove(p, 0); }

    public static int dirremove(String p, int recurse) {
        File f = file(p);
        if (!f.isDirectory()) return bool(false);
        return bool(recurse == 1 ? wipe(f) : f.delete());
    }

    public static int dirmove(String a, String b) { return dirmove(a, b, 0); }

    public static int dirmove(String a, String b, int flag) {
        File s = file(a), d = file(b);
        if (d.isDirectory()) d = new File(d, s.getName());
        if (!s.isDirectory() || d.exists()) return bool(false);
        return bool(s.renameTo(d));
    }

    // ---------------------------------------------------------- lecture, écriture

    private static final class Handle {
        File f;
        boolean write;
        boolean binary;
        Charset cs;
        byte[] data;
        String text;
        int pos;
        java.io.OutputStream out;
        File[] list;
    }

    private static final HashMap<Integer, Handle> OPEN = new HashMap<>();
    private static int next = 1;

    private static Object add(Handle h) {
        OPEN.put(next, h);
        return Rt.b(next++);
    }

    private static Charset detect(byte[] b, Charset wanted) {
        if (b.length >= 3 && b[0] == (byte) 0xEF && b[1] == (byte) 0xBB && b[2] == (byte) 0xBF) return StandardCharsets.UTF_8;
        if (b.length >= 2 && b[0] == (byte) 0xFF && b[1] == (byte) 0xFE) return StandardCharsets.UTF_16LE;
        if (b.length >= 2 && b[0] == (byte) 0xFE && b[1] == (byte) 0xFF) return StandardCharsets.UTF_16BE;
        if (wanted != null) return wanted;
        try {
            StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b));
            return StandardCharsets.UTF_8;
        } catch (CharacterCodingException e) {
            return Bi.CP1252;
        }
    }

    private static String decode(byte[] b, Charset wanted) {
        String s = new String(b, detect(b, wanted));
        return !s.isEmpty() && s.charAt(0) == '\uFEFF' ? s.substring(1) : s;
    }

    private static Charset charset(int mode) {
        return (mode & 384) != 0 ? StandardCharsets.UTF_8 : (mode & 32) != 0 ? StandardCharsets.UTF_16LE
                : (mode & 64) != 0 ? StandardCharsets.UTF_16BE : (mode & 512) != 0 ? Bi.CP1252 : null;
    }

    public static Object fileopen(String p) { return fileopen(p, 0); }

    public static Object fileopen(String p, int mode) {
        ok();
        Handle h = new Handle();
        h.f = file(p);
        h.binary = (mode & 16) != 0;
        h.cs = charset(mode);
        try {
            if ((mode & 3) == 0) {
                h.data = Files.readAllBytes(h.f.toPath());
                return add(h);
            }
            h.write = true;
            if ((mode & 8) != 0 && h.f.getParentFile() != null) h.f.getParentFile().mkdirs();
            boolean fresh = (mode & 2) != 0 || h.f.length() == 0;
            h.out = Files.newOutputStream(h.f.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                    (mode & 2) != 0 ? StandardOpenOption.TRUNCATE_EXISTING : StandardOpenOption.APPEND);
            if (fresh && (mode & 128) != 0) h.out.write(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
            if (fresh && (mode & 32) != 0 && !h.binary) h.out.write(new byte[] {(byte) 0xFF, (byte) 0xFE});
            return add(h);
        } catch (IOException e) {
            return Rt.b(-1);
        }
    }

    public static int fileclose(Object o) {
        Handle h = OPEN.remove(Rt.i(o));
        try {
            if (h != null && h.out != null) h.out.close();
        } catch (IOException e) {
            return bool(false);
        }
        return bool(h != null);
    }

    public static int fileflush(Object o) {
        Handle h = OPEN.get(Rt.i(o));
        try {
            if (h != null && h.out != null) h.out.flush();
        } catch (IOException e) {
            return bool(false);
        }
        return bool(h != null);
    }

    public static Object fileread(Object f) { return fileread(f, -1); }

    public static Object fileread(Object o, int count) {
        ok();
        Handle h;
        if (o instanceof String) {
            h = new Handle();
            try {
                h.data = Files.readAllBytes(file((String) o).toPath());
            } catch (IOException e) {
                Rt.err = 1;
                return "";
            }
        } else h = OPEN.get(Rt.i(o));
        if (h == null || h.data == null) {
            Rt.err = 1;
            return "";
        }
        int len;
        if (h.binary) len = h.data.length;
        else {
            if (h.text == null) h.text = decode(h.data, h.cs);
            len = h.text.length();
        }
        if (count < 0) {
            if (h.pos >= len && len > 0) Rt.err = -1;
            count = len - h.pos;
        } else if (h.pos >= len) Rt.err = -1;
        int a = h.pos, b = Math.min(len, a + count);
        h.pos = b;
        Rt.ext = b - a;
        return h.binary ? (Object) new Bin(Arrays.copyOfRange(h.data, a, b)) : h.text.substring(a, b);
    }

    public static int filewrite(Object o, Object v) {
        ok();
        try {
            if (o instanceof String) {
                File f = file((String) o);
                byte[] old = f.length() > 0 ? Arrays.copyOf(Files.readAllBytes(f.toPath()), 3) : new byte[0];
                byte[] b = v instanceof Bin ? ((Bin) v).b : Rt.s(v).getBytes(detect(old, StandardCharsets.UTF_8));
                Files.write(f.toPath(), b, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                return 1;
            }
            Handle h = OPEN.get(Rt.i(o));
            if (h == null || h.out == null) return 0;
            h.out.write(v instanceof Bin ? ((Bin) v).b : Rt.s(v).getBytes(h.cs == null ? StandardCharsets.UTF_8 : h.cs));
            return 1;
        } catch (IOException e) {
            return 0;
        }
    }

    public static int filewriteline(Object o, Object v) {
        String s = Rt.s(v);
        return filewrite(o, s.endsWith("\n") || s.endsWith("\r") ? s : s + "\r\n");
    }

    public static Object filefindfirstfile(String pattern) {
        ok();
        Handle h = new Handle();
        h.list = glob(pattern);
        if (h.list.length == 0) {
            Rt.err = file(pattern.replaceAll("[^\\\\/]*$", ".")).isDirectory() ? 1 : 0;
            return Rt.b(-1);
        }
        return add(h);
    }

    public static String filefindnextfile(Object o) {
        ok();
        Handle h = OPEN.get(Rt.i(o));
        if (h == null || h.list == null || h.pos >= h.list.length) {
            Rt.err = 1;
            return "";
        }
        File f = h.list[h.pos++];
        Rt.ext = f.isDirectory() ? 1 : 0;
        return f.getName();
    }

    // -------------------------------------------------------------------- .ini

    private static String[] lines(String p) {
        try {
            return decode(Files.readAllBytes(file(p).toPath()), null).split("\r\n|\n|\r", -1);
        } catch (IOException e) {
            return new String[0];
        }
    }

    public static String iniread(String p, String section, String key, String def) {
        ok();
        boolean in = false;
        for (String l : lines(p)) {
            String t = l.trim();
            if (t.startsWith("[")) in = t.equalsIgnoreCase("[" + section + "]");
            else if (in && t.indexOf('=') > 0 && t.substring(0, t.indexOf('=')).trim().equalsIgnoreCase(key)) {
                String v = t.substring(t.indexOf('=') + 1).trim();
                if (v.length() >= 2 && (v.charAt(0) == '"' || v.charAt(0) == '\'') && v.charAt(v.length() - 1) == v.charAt(0))
                    v = v.substring(1, v.length() - 1);
                return v;
            }
        }
        return def;
    }

    private static int edit(String p, String section, String key, String line) {
        java.util.ArrayList<String> o = new java.util.ArrayList<>(Arrays.asList(lines(p)));
        while (!o.isEmpty() && o.get(o.size() - 1).isEmpty()) o.remove(o.size() - 1);
        int at = -1;
        boolean in = false, done = false;
        for (int i = 0; i < o.size() && !done; i++) {
            String t = o.get(i).trim();
            if (t.startsWith("[")) in = t.equalsIgnoreCase("[" + section + "]");
            if (in) at = i;
            if (in && t.indexOf('=') > 0 && t.substring(0, t.indexOf('=')).trim().equalsIgnoreCase(key)) {
                if (line == null) o.remove(i);
                else o.set(i, line);
                done = true;
            }
        }
        if (!done && line == null) return bool(false);
        if (!done && at >= 0) o.add(at + 1, line);
        else if (!done) {
            o.add("[" + section + "]");
            o.add(line);
        }
        try {
            Files.write(file(p).toPath(), (String.join("\r\n", o) + "\r\n").getBytes(StandardCharsets.UTF_8));
            return bool(true);
        } catch (IOException e) {
            return bool(false);
        }
    }

    public static int iniwrite(String p, String section, String key, String v) { return edit(p, section, key, key + "=" + v); }

    public static int inidelete(String p, String section, String key) { return edit(p, section, key, null); }

    // ---------------------------------------------------------- environnement

    private static final HashMap<String, String> ENV = new HashMap<>();

    public static String envget(String n) {
        ok();
        String v = ENV.containsKey(n) ? ENV.get(n) : System.getenv(n);
        return v == null ? "" : v;
    }

    public static int envset(String n) { return envset(n, ""); }

    public static int envset(String n, String v) {
        ENV.put(n, v);
        return bool(true);
    }

    public static Object regread(String key, String value) {
        ok();
        Rt.err = 1;
        return "";
    }

    // ----------------------------------------------------------------- système

    private static final HashMap<String, Integer> MUTEX = new HashMap<>();

    /** Verrou d'instance unique, propre au processus. Rend 0 s'il est déjà pris. */
    public static Object _singleton(String name, int flag) {
        ok();
        if (MUTEX.containsKey(name)) {
            if (flag == 0) throw Rt.exit(-1);
            Rt.err = 183;
            return Rt.b(0);
        }
        MUTEX.put(name, next);
        return Rt.b(next++);
    }

    static {
        Mem.DLL.put("closehandle", a -> Rt.b(MUTEX.values().remove(Rt.i(a[0])) ? 1 : 0));
    }

    /** [état, écart en minutes, nom, date, écart d'hiver, nom, date, écart d'été] */
    public static Object _date_time_gettimezoneinformation() {
        ok();
        java.util.TimeZone z = java.util.TimeZone.getDefault();
        java.util.Date now = Bi.now().getTime();
        boolean dst = z.inDaylightTime(now);
        return new Arr(new Object[] {!z.useDaylightTime() ? 0 : dst ? 2 : 1, -z.getRawOffset() / 60000,
            z.getID(), "", 0, z.getID(), "", -z.getDSTSavings() / 60000});
    }

    // ------------------------------------------------------------------- _Crypt

    public static int _crypt_startup() { return bool(true); }

    /** Seul SHA-256 est employé par le jeu. */
    public static Object _crypt_hashdata(Object v, int alg) {
        ok();
        if (alg != 0x800C) throw new AuError("_Crypt_HashData : algorithme " + alg);
        try {
            return new Bin(java.security.MessageDigest.getInstance("SHA-256").digest(Bi.bytes(v)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new AuError(e.toString());
        }
    }
}
