package rt;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Mesures d'une police TrueType, lues comme GDI+ les lit (tables head, hhea, OS/2, name). */
final class Ttf {
    /** En fractions du corps. */
    double ascent;
    double descent;
    double line;
    String name = "";
    boolean bold;

    private Ttf() { }

    static Ttf read(File f) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(f.toPath()));
        Ttf t = new Ttf();
        int n = b.getShort(4), head = 0, hhea = 0, os2 = 0, name = 0;
        for (int i = 0; i < n; i++) {
            int o = 12 + 16 * i;
            switch (b.getInt(o)) {
                case 0x68656164: head = b.getInt(o + 8); break;
                case 0x68686561: hhea = b.getInt(o + 8); break;
                case 0x4F532F32: os2 = b.getInt(o + 8); break;
                case 0x6E616D65: name = b.getInt(o + 8); break;
                default:
            }
        }
        double em = b.getShort(head + 18) & 0xFFFF;
        t.bold = (b.getShort(head + 44) & 1) != 0;
        int ha = b.getShort(hhea + 4), hd = -b.getShort(hhea + 6), gap = b.getShort(hhea + 8);
        int wa = ha, wd = hd;
        if (os2 != 0) {
            wa = b.getShort(os2 + 74) & 0xFFFF;
            wd = b.getShort(os2 + 76) & 0xFFFF;
        }
        t.ascent = wa / em;
        t.descent = wd / em;
        t.line = (wa + wd + Math.max(0, gap - (wa + wd - ha - hd))) / em;
        if (name != 0) t.name = familyName(b, name);
        return t;
    }

    private static String familyName(ByteBuffer b, int name) {
        int count = b.getShort(name + 2), str = name + b.getShort(name + 4);
        String best = "";
        for (int i = 0; i < count; i++) {
            int r = name + 6 + 12 * i;
            if (b.getShort(r + 6) != 1) continue;
            byte[] x = new byte[b.getShort(r + 8)];
            for (int j = 0; j < x.length; j++) x[j] = b.get(str + b.getShort(r + 10) + j);
            boolean win = b.getShort(r) == 3;
            String s = new String(x, win ? StandardCharsets.UTF_16BE : StandardCharsets.ISO_8859_1);
            if (win) return s;
            best = s;
        }
        return best;
    }
}
