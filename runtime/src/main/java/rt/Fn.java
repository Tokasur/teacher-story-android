package rt;

/** Référence à une fonction. */
public final class Fn {
    final String name;

    Fn(String name) { this.name = name; }

    @Override public String toString() { return name; }
}
