package rt;

/** Adresse dans la mémoire simulée (voir Mem) ou objet du système (voir Hnd). */
public class Ptr extends Number {
    public final long a;

    public Ptr(long a) { this.a = a; }

    @Override public int intValue() { return (int) a; }

    @Override public long longValue() { return a; }

    @Override public float floatValue() { return a; }

    @Override public double doubleValue() { return a; }

    @Override public String toString() { return String.format("0x%016X", a); }

    @Override public boolean equals(Object o) { return o instanceof Ptr && ((Ptr) o).a == a; }

    @Override public int hashCode() { return Long.hashCode(a); }
}
