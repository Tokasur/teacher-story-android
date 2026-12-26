package rt;

/** Variable passée par référence (ByRef) : la même boîte sert à l'appelant et à l'appelé. */
public final class Ref {
    public Object v;

    public Ref() { v = ""; }

    public Ref(Object v) { this.v = v; }
}
