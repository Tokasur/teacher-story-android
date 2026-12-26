package rt;

/** Valeur de type Binary. */
public final class Bin {
    public final byte[] b;

    public Bin(byte[] b) { this.b = b; }

    @Override public String toString() {
        if (b.length == 0) return "";
        StringBuilder s = new StringBuilder(2 + b.length * 2).append("0x");
        for (byte x : b) s.append(Character.toUpperCase(Character.forDigit((x >> 4) & 15, 16)))
                .append(Character.toUpperCase(Character.forDigit(x & 15, 16)));
        return s.toString();
    }
}
