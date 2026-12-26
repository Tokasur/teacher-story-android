package rt;

import java.util.ArrayList;
import java.util.HashMap;

/** Fonctions _SQLite_* d'AutoIt, au-dessus de l'implémentation de SQLite de la plateforme. */
public final class Sql {
    private Sql() { }

    /** SQLite fourni par la plateforme. Les méthodes lèvent une exception en cas d'erreur SQL. */
    public interface Engine {
        Db open(String path) throws Exception;
    }

    public interface Db {
        /** Exécute une ou plusieurs instructions. */
        void exec(String sql) throws Exception;

        Cursor query(String sql) throws Exception;

        void close() throws Exception;
    }

    public interface Cursor {
        String[] names() throws Exception;

        /** Ligne suivante en texte (null pour NULL), ou null à la fin. */
        String[] next() throws Exception;

        void close() throws Exception;
    }

    public static Engine engine;

    private static final int OK = 0;
    private static final int ERROR = 1;
    private static final int MISUSE = 21;
    private static final int DONE = 101;

    private static final HashMap<Integer, Db> DBS = new HashMap<>();
    private static final HashMap<Integer, Cursor> CURSORS = new HashMap<>();
    private static int next = 1;
    private static int last;

    /** Dernier message d'erreur, pour le diagnostic. */
    public static String message = "";

    private static int fail(Exception e, int err) {
        message = String.valueOf(e.getMessage());
        Rt.err = err;
        Rt.ext = 0;
        return ERROR;
    }

    private static void ok() {
        Rt.err = 0;
        Rt.ext = 0;
    }

    private static Db db(Object h) { return DBS.get(h == Kw.DEFAULT || Rt.i(h) == -1 ? last : Rt.i(h)); }

    public static String _sqlite_startup(Object... a) {
        ok();
        return "sqlite3";
    }

    public static void _sqlite_shutdown() { ok(); }

    public static Object _sqlite_open(Object path) {
        ok();
        try {
            String p = Rt.s(path);
            DBS.put(next, engine.open(p.isEmpty() || p.equals(":memory:") ? ":memory:" : Fs.file(p).getPath()));
            last = next;
            return Rt.b(next++);
        } catch (Exception e) {
            fail(e, -1);
            return Rt.b(0);
        }
    }

    public static int _sqlite_close(Object h) {
        ok();
        Db d = db(h);
        if (d == null) return MISUSE;
        try {
            d.close();
            DBS.values().remove(d);
            return OK;
        } catch (Exception e) {
            return fail(e, 1);
        }
    }

    public static int _sqlite_exec(Object h, String sql) {
        ok();
        Db d = db(h);
        if (d == null) {
            Rt.err = 1;
            return MISUSE;
        }
        try {
            d.exec(paths(sql));
            return OK;
        } catch (Exception e) {
            return fail(e, -1);
        }
    }

    /** Les chemins Windows d'ATTACH et de VACUUM INTO deviennent des chemins locaux. */
    private static String paths(String sql) {
        if (!sql.startsWith("ATTACH DATABASE '") && !sql.startsWith("VACUUM save INTO '")) return sql;
        int a = sql.indexOf('\'') + 1, b = sql.lastIndexOf('\'');
        String p = Fs.file(sql.substring(a, b).replace("''", "'")).getPath();
        return sql.substring(0, a) + p.replace("'", "''") + sql.substring(b);
    }

    public static int _sqlite_query(Object h, String sql, Ref q) {
        ok();
        Db d = db(h);
        if (d == null) {
            Rt.err = 1;
            return MISUSE;
        }
        try {
            CURSORS.put(next, d.query(sql));
            q.v = Rt.b(next++);
            return OK;
        } catch (Exception e) {
            q.v = Rt.b(0);
            return fail(e, -1);
        }
    }

    public static int _sqlite_fetchdata(Object q, Ref row) {
        ok();
        row.v = new Arr(1);
        Cursor c = CURSORS.get(Rt.i(q));
        if (c == null) {
            Rt.err = 7;
            return MISUSE;
        }
        try {
            String[] r = c.next();
            if (r == null) {
                _sqlite_queryfinalize(q);
                Rt.err = -1;
                return DONE;
            }
            Object[] o = new Object[r.length];
            for (int i = 0; i < o.length; i++) o[i] = r[i] == null ? "" : r[i];
            row.v = new Arr(o);
            return OK;
        } catch (Exception e) {
            return fail(e, -1);
        }
    }

    public static int _sqlite_queryfinalize(Object q) {
        ok();
        Cursor c = CURSORS.remove(Rt.i(q));
        if (c == null) {
            Rt.err = 2;
            return MISUSE;
        }
        try {
            c.close();
            return OK;
        } catch (Exception e) {
            return fail(e, 1);
        }
    }

    public static int _sqlite_querysinglerow(Object h, String sql, Ref row) {
        row.v = "";
        Ref q = new Ref();
        int r = _sqlite_query(h, sql, q);
        if (r != OK) {
            Rt.err = 1;
            return r;
        }
        r = _sqlite_fetchdata(q.v, row);
        if (r != OK) {
            CURSORS.remove(Rt.i(q.v));
            Rt.err = 3;
            return r;
        }
        return _sqlite_queryfinalize(q.v);
    }

    public static int _sqlite_gettable2d(Object h, String sql, Ref result, Ref rows, Ref cols) {
        result.v = "";
        rows.v = Rt.b(0);
        cols.v = Rt.b(0);
        Ref q = new Ref();
        int r = _sqlite_query(h, sql, q);
        if (r != OK) {
            Rt.err = 1;
            return r;
        }
        Cursor c = CURSORS.remove(Rt.i(q.v));
        try {
            String[] names = c.names();
            ArrayList<String[]> all = new ArrayList<>();
            for (String[] x = c.next(); x != null; x = c.next()) all.add(x);
            c.close();
            Arr a = new Arr(all.size() + 1, names.length);
            for (int j = 0; j < names.length; j++) a.set(0, j, names[j]);
            for (int i = 0; i < all.size(); i++)
                for (int j = 0; j < names.length; j++) a.set(i + 1, j, all.get(i)[j] == null ? "" : all.get(i)[j]);
            result.v = a;
            rows.v = Rt.b(all.size());
            cols.v = Rt.b(names.length);
            return OK;
        } catch (Exception e) {
            return fail(e, 2);
        }
    }
}
