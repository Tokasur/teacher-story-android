package rt;

/** Mots-clés Default et Null. */
public final class Kw {
    public static final Kw DEFAULT = new Kw("Default");
    public static final Kw NULL = new Kw("");
    final String text;

    private Kw(String text) { this.text = text; }

    @Override public String toString() { return text; }
}
