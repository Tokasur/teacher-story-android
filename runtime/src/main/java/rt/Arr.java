package rt;

import java.util.Arrays;

/**
 * Tableau AutoIt : 1 à 3 dimensions, copié par valeur.
 *
 * <p>Chaque variable a son propre en-tête Arr ; les données ne sont dupliquées qu'à la première
 * écriture après une copie.
 */
public final class Arr {
    Object[] d;
    int nd;
    int n0;
    int n1;
    int n2;
    private boolean shared;

    public Arr(int n0) { this(1, n0, 1, 1); }

    public Arr(int n0, int n1) { this(2, n0, n1, 1); }

    public Arr(int n0, int n1, int n2) { this(3, n0, n1, n2); }

    private Arr(int nd, int n0, int n1, int n2) {
        this.nd = nd;
        this.n0 = n0;
        this.n1 = n1;
        this.n2 = n2;
        d = new Object[n0 * n1 * n2];
        Arrays.fill(d, "");
    }

    /** Tableau à une dimension qui prend possession de {@code data}. */
    public Arr(Object[] data) {
        nd = 1;
        n0 = data.length;
        n1 = 1;
        n2 = 1;
        d = data;
    }

    private Arr(Arr o) {
        nd = o.nd;
        n0 = o.n0;
        n1 = o.n1;
        n2 = o.n2;
        d = o.d;
        shared = true;
    }

    public Arr copy() {
        shared = true;
        return new Arr(this);
    }

    private void own() {
        if (shared) {
            Object[] c = d.clone();
            for (int i = 0; i < c.length; i++) c[i] = Rt.cp(c[i]);
            d = c;
            shared = false;
        }
    }

    public int size(int dim) {
        return dim == 0 ? nd : dim == 1 ? n0 : dim == 2 && nd > 1 ? n1 : dim == 3 && nd > 2 ? n2 : 0;
    }

    public int length() { return n0; }

    private RuntimeException range(String idx) {
        return new AuError("Array variable has incorrect number of subscripts or subscript dimension range"
                + " exceeded: [" + idx + "] in " + nd + "D " + n0 + "x" + n1 + "x" + n2);
    }

    public Object get(int i) {
        if (nd != 1 || i < 0 || i >= n0) throw range("" + i);
        return d[i];
    }

    public Object get(int i, int j) {
        if (nd != 2 || i < 0 || i >= n0 || j < 0 || j >= n1) throw range(i + "][" + j);
        return d[i * n1 + j];
    }

    public Object get(int i, int j, int k) {
        if (nd != 3 || i < 0 || i >= n0 || j < 0 || j >= n1 || k < 0 || k >= n2) throw range(i + "][" + j + "][" + k);
        return d[(i * n1 + j) * n2 + k];
    }

    public void set(int i, Object v) {
        if (nd != 1 || i < 0 || i >= n0) throw range("" + i);
        if (shared) own();
        d[i] = v;
    }

    public void set(int i, int j, Object v) {
        if (nd != 2 || i < 0 || i >= n0 || j < 0 || j >= n1) throw range(i + "][" + j);
        if (shared) own();
        d[i * n1 + j] = v;
    }

    public void set(int i, int j, int k, Object v) {
        if (nd != 3 || i < 0 || i >= n0 || j < 0 || j >= n1 || k < 0 || k >= n2) throw range(i + "][" + j + "][" + k);
        if (shared) own();
        d[(i * n1 + j) * n2 + k] = v;
    }

    /** ReDim : garde les éléments communs si le nombre de dimensions ne change pas. */
    void redim(int nd, int a, int b, int c) {
        if (nd == this.nd && b == n1 && c == n2 && !shared) {
            int old = d.length;
            Object[] x = Arrays.copyOf(d, a * b * c);
            if (x.length > old) Arrays.fill(x, old, x.length, "");
            d = x;
            n0 = a;
            return;
        }
        Object[] x = new Object[a * b * c];
        Arrays.fill(x, "");
        if (nd == this.nd) {
            int ma = Math.min(a, n0), mb = Math.min(b, n1), mc = Math.min(c, n2);
            for (int i = 0; i < ma; i++)
                for (int j = 0; j < mb; j++)
                    for (int k = 0; k < mc; k++) x[(i * b + j) * c + k] = Rt.cp(d[(i * n1 + j) * n2 + k]);
        }
        d = x;
        shared = false;
        this.nd = nd;
        n0 = a;
        n1 = b;
        n2 = c;
    }
}
