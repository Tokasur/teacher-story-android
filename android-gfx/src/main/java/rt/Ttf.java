package rt;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Police TrueType lue comme GDI+ la lit : mesures (tables head, hhea, OS/2, name) et, pour les polices sans
 * instructions de calage (celles du jeu), contours des lettres (cmap, loca, glyf, hmtx).
 */
final class Ttf {
    /** En fractions du corps. */
    double ascent;
    double descent;
    double line;
    String name = "";
    boolean bold;
    /** La police contient un programme de calage : son dessin exact dépend du moteur de police. */
    boolean hinted;

    private ByteBuffer b;
    /** Unités de dessin par corps. */
    int em;
    private int cmap;
    private int loca;
    private int glyf;
    private int hmtx;
    private int kern;
    private int metrics;
    private int glyphs;
    private boolean longLoca;

    private Ttf() { }

    static Ttf read(File f) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(f.toPath()));
        Ttf t = new Ttf();
        t.b = b;
        int n = b.getShort(4), head = 0, maxp = 0, hhea = 0, os2 = 0, name = 0;
        for (int i = 0; i < n; i++) {
            int o = 12 + 16 * i;
            switch (b.getInt(o)) {
                case 0x68656164: head = b.getInt(o + 8); break;
                case 0x68686561: hhea = b.getInt(o + 8); break;
                case 0x4F532F32: os2 = b.getInt(o + 8); break;
                case 0x6E616D65: name = b.getInt(o + 8); break;
                case 0x6D617870: maxp = b.getInt(o + 8); break;
                case 0x636D6170: t.cmap = b.getInt(o + 8); break;
                case 0x6C6F6361: t.loca = b.getInt(o + 8); break;
                case 0x676C7966: t.glyf = b.getInt(o + 8); break;
                case 0x686D7478: t.hmtx = b.getInt(o + 8); break;
                case 0x6B65726E: t.kern = b.getInt(o + 8); break;
                case 0x6670676D: t.hinted = true; break;
                default:
            }
        }
        double em = b.getShort(head + 18) & 0xFFFF;
        t.em = (int) em;
        t.longLoca = b.getShort(head + 50) != 0;
        t.metrics = b.getShort(hhea + 34) & 0xFFFF;
        t.glyphs = b.getShort(maxp + 4) & 0xFFFF;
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

    private int u16(int o) { return b.getShort(o) & 0xFFFF; }

    /** Numéro du dessin d'un caractère, 0 s'il manque dans la police (table cmap Windows, format 4). */
    int glyph(char c) {
        for (int i = 0, n = u16(cmap + 2); i < n; i++) {
            int r = cmap + 4 + 8 * i, t = cmap + b.getInt(r + 4);
            if (u16(r) != 3 || u16(r + 2) != 1 || u16(t) != 4) continue;
            int x2 = u16(t + 6);
            for (int j = 0; j < x2; j += 2) {
                if (c > u16(t + 14 + j)) continue;
                int start = u16(t + 16 + x2 + j), delta = u16(t + 16 + 2 * x2 + j), at = t + 16 + 3 * x2 + j;
                if (c < start) return 0;
                if (u16(at) == 0) return c + delta & 0xFFFF;
                int g = u16(at + u16(at) + 2 * (c - start));
                return g == 0 ? 0 : g + delta & 0xFFFF;
            }
            return 0;
        }
        return 0;
    }

    /** Rapprochement (négatif) de deux lettres qui se suivent, en fraction du corps. */
    double kern(int left, int right) {
        if (kern == 0 || u16(kern) != 0 || u16(kern + 2) == 0 || u16(kern + 8) >> 8 != 0) return 0;
        int lo = 0, hi = u16(kern + 10) - 1;
        long want = (long) left << 16 | right;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1, o = kern + 18 + 6 * mid;
            long pair = b.getInt(o) & 0xFFFFFFFFL;
            if (pair == want) return b.getShort(o + 4) / (double) em;
            if (pair < want) lo = mid + 1;
            else hi = mid - 1;
        }
        return 0;
    }

    /** Chasse en fraction du corps. */
    double advance(int glyph) { return u16(hmtx + 4 * Math.min(glyph, metrics - 1)) / (double) em; }

    /** Contours d'une lettre : suites {x0, y0, x1, y1, …} fermées, en fractions du corps, y vers le haut. */
    java.util.ArrayList<double[]> outline(int glyph) {
        java.util.ArrayList<double[]> out = new java.util.ArrayList<>();
        outline(glyph, 1, 0, 0, 1, 0, 0, out, 0);
        return out;
    }

    private void outline(int glyph, double a, double bb, double c, double d, double e, double f, java.util.ArrayList<double[]> out,
            int depth) {
        if (glyph >= glyphs || depth > 5) return;
        int from = longLoca ? b.getInt(loca + 4 * glyph) : 2 * u16(loca + 2 * glyph);
        int to = longLoca ? b.getInt(loca + 4 * glyph + 4) : 2 * u16(loca + 2 * glyph + 2);
        if (to <= from) return;
        int o = glyf + from, n = b.getShort(o);
        o += 10;
        if (n < 0) {
            int flags;
            do {
                flags = u16(o);
                int g = u16(o + 2);
                o += 4;
                double dx, dy, xx = 1, xy = 0, yx = 0, yy = 1;
                if ((flags & 1) != 0) {
                    dx = b.getShort(o);
                    dy = b.getShort(o + 2);
                    o += 4;
                } else {
                    dx = b.get(o);
                    dy = b.get(o + 1);
                    o += 2;
                }
                if ((flags & 8) != 0) {
                    xx = yy = b.getShort(o) / 16384.0;
                    o += 2;
                } else if ((flags & 0x40) != 0) {
                    xx = b.getShort(o) / 16384.0;
                    yy = b.getShort(o + 2) / 16384.0;
                    o += 4;
                } else if ((flags & 0x80) != 0) {
                    xx = b.getShort(o) / 16384.0;
                    xy = b.getShort(o + 2) / 16384.0;
                    yx = b.getShort(o + 4) / 16384.0;
                    yy = b.getShort(o + 6) / 16384.0;
                    o += 8;
                }
                outline(g, a * xx + c * xy, bb * xx + d * xy, a * yx + c * yy, bb * yx + d * yy, a * dx + c * dy + e, bb * dx + d * dy + f,
                        out, depth + 1);
            } while ((flags & 0x20) != 0);
            return;
        }
        int[] end = new int[n];
        for (int i = 0; i < n; i++, o += 2) end[i] = u16(o);
        int count = n == 0 ? 0 : end[n - 1] + 1;
        o += 2 + u16(o);
        byte[] flag = new byte[count];
        for (int i = 0; i < count; i++) {
            flag[i] = b.get(o++);
            if ((flag[i] & 8) != 0) {
                for (int k = b.get(o++) & 255; k > 0; k--, i++) flag[i + 1] = flag[i];
            }
        }
        double[] x = new double[count], y = new double[count];
        for (int i = 0, v = 0; i < count; i++) {
            if ((flag[i] & 2) != 0) v += (flag[i] & 16) != 0 ? b.get(o++) & 255 : -(b.get(o++) & 255);
            else if ((flag[i] & 16) == 0) {
                v += b.getShort(o);
                o += 2;
            }
            x[i] = v;
        }
        for (int i = 0, v = 0; i < count; i++) {
            if ((flag[i] & 4) != 0) v += (flag[i] & 32) != 0 ? b.get(o++) & 255 : -(b.get(o++) & 255);
            else if ((flag[i] & 32) == 0) {
                v += b.getShort(o);
                o += 2;
            }
            y[i] = v;
        }
        for (int i = 0; i < count; i++) {
            double u = x[i], v = y[i];
            x[i] = (a * u + c * v + e) / em;
            y[i] = (bb * u + d * v + f) / em;
        }
        for (int k = 0, first = 0; k < n; first = end[k++] + 1) contour(x, y, flag, first, end[k] - first + 1, out);
    }

    /** Un contour TrueType : courbes du second degré découpées en segments. */
    private static void contour(double[] x, double[] y, byte[] flag, int first, int n, java.util.ArrayList<double[]> out) {
        if (n < 2) return;
        int s = 0;
        while (s < n && (flag[first + s] & 1) == 0) s++;
        double px, py;
        if (s == n) {
            px = (x[first] + x[first + n - 1]) / 2;
            py = (y[first] + y[first + n - 1]) / 2;
            s = -1;
        } else {
            px = x[first + s];
            py = y[first + s];
        }
        double[] r = new double[2 * (n * CURVE + n + 2)];
        int m = 0;
        r[m++] = px;
        r[m++] = py;
        double sx = px, sy = py;
        for (int i = 1; i <= n; i++) {
            int j = first + (s + i) % n;
            if ((flag[j] & 1) != 0) {
                r[m++] = px = x[j];
                r[m++] = py = y[j];
                continue;
            }
            int q = first + (s + i + 1) % n;
            boolean last = i == n;
            double ex = last ? sx : (flag[q] & 1) != 0 ? x[q] : (x[j] + x[q]) / 2;
            double ey = last ? sy : (flag[q] & 1) != 0 ? y[q] : (y[j] + y[q]) / 2;
            for (int k = 1; k <= CURVE; k++) {
                double t = k / (double) CURVE, u = 1 - t;
                r[m++] = u * u * px + 2 * u * t * x[j] + t * t * ex;
                r[m++] = u * u * py + 2 * u * t * y[j] + t * t * ey;
            }
            px = ex;
            py = ey;
        }
        out.add(java.util.Arrays.copyOf(r, m));
    }

    private static final int CURVE = 8;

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
