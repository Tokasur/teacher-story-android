package rt;

import java.util.LinkedHashMap;

/** Map AutoIt : clés texte (sensibles à la casse) ou entières, copiée par valeur. */
public final class AMap {
    LinkedHashMap<Object, Object> m = new LinkedHashMap<>();
    private boolean shared;

    public AMap() { }

    private AMap(AMap o) {
        m = o.m;
        shared = true;
    }

    public AMap copy() {
        shared = true;
        return new AMap(this);
    }

    static Object key(Object k) {
        if (k instanceof String || k instanceof Integer) return k;
        if (k instanceof Double || k instanceof Boolean || k instanceof Long) return Rt.i(k);
        return Rt.s(k);
    }

    public Object get(Object k) {
        Object v = m.get(key(k));
        return v == null ? Kw.NULL : v;
    }

    LinkedHashMap<Object, Object> own() {
        if (shared) {
            LinkedHashMap<Object, Object> c = new LinkedHashMap<>(m);
            for (java.util.Map.Entry<Object, Object> e : c.entrySet()) e.setValue(Rt.cp(e.getValue()));
            m = c;
            shared = false;
        }
        return m;
    }

    public void set(Object k, Object v) { own().put(key(k), v); }
}
