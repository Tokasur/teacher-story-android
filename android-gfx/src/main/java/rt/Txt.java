package rt;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;

/** Texte de GDI+ : familles, polices, formats, mise en lignes, mesure et tracé. */
public final class Txt {
    private Txt() { }

    static final class Family extends Hnd {
        Typeface face;
        Typeface boldFace;
        Ttf m;
        Ttf boldM;
    }

    static final class Collection extends Hnd {
        final ArrayList<Family> list = new ArrayList<>();
    }

    static final class Font extends Hnd {
        Typeface face;
        Ttf m;
        /** Corps en pixels. */
        float px;
        boolean fakeBold;
        boolean fakeItalic;
    }

    static final class Format extends Hnd {
        /** 0 début, 1 centre, 2 fin. */
        int align;
        int lineAlign;
        int flags;
        /** Format « typographique » : ni marges ni espacement supplémentaire. */
        boolean typo;
    }

    /** Fichiers remplaçant Arial (même chasse) : Liberation Sans, licence libre OFL. */
    public static File arial;
    public static File arialBold;

    private static Family arialFamily;

    private static Family arialFamily() {
        if (arialFamily == null) arialFamily = load(arial, arialBold);
        return arialFamily;
    }

    private static void ok() {
        Rt.err = 0;
        Rt.ext = 0;
    }

    private static Object fail(int e) {
        Rt.err = e;
        return Rt.b(0);
    }

    private static Family load(File f, File bold) {
        try {
            Family r = new Family();
            r.m = Ttf.read(f);
            r.face = Typeface.createFromFile(f);
            if (bold != null) {
                r.boldM = Ttf.read(bold);
                r.boldFace = Typeface.createFromFile(bold);
            }
            return r;
        } catch (IOException e) {
            return null;
        }
    }

    public static Object _gdiplus_fontfamilycreate(String name) {
        ok();
        if (!name.equalsIgnoreCase("Arial") && !name.equalsIgnoreCase("Tahoma")) return fail(14);
        return arialFamily() == null ? fail(14) : arialFamily;
    }

    public static Object _gdiplus_fontfamilydispose(Object f) {
        ok();
        return Rt.b(true);
    }

    public static Object _gdiplus_fontprivatecreatecollection() {
        ok();
        return new Collection();
    }

    public static Object _gdiplus_fontprivateaddfont(Object c, String path) {
        ok();
        File f = Fs.file(path);
        Family x = f.isFile() ? load(f, null) : null;
        if (x == null) {
            Rt.err = 10;
            return Rt.b(false);
        }
        ((Collection) c).list.add(x);
        return Rt.b(true);
    }

    public static Object _gdiplus_fontprivatecollectiondispose(Object c) {
        ok();
        return Rt.b(true);
    }

    public static Object _gdiplus_fontfamilycreatefromcollection(String name, Object c) {
        ok();
        for (Family f : ((Collection) c).list) if (f.m.name.equalsIgnoreCase(name)) return f;
        return fail(14);
    }

    public static String _winapi_getfontresourceinfo(String path, Object force, Object flag) {
        ok();
        try {
            return Ttf.read(Fs.file(path)).name;
        } catch (IOException e) {
            Rt.err = 1;
            return "";
        }
    }

    public static Object _gdiplus_fontcreate(Object fam, Object size, Object style) { return _gdiplus_fontcreate(fam, size, style, 3); }

    public static Object _gdiplus_fontcreate(Object fam, Object size, Object style, Object unit) {
        ok();
        if (!(fam instanceof Family)) return fail(2);
        Family f = (Family) fam;
        Font r = new Font();
        int s = Rt.i(style);
        boolean bold = (s & 1) != 0;
        r.face = bold && f.boldFace != null ? f.boldFace : f.face;
        r.m = bold && f.boldFace != null ? f.boldM : f.m;
        r.fakeBold = bold && f.boldFace == null;
        r.fakeItalic = (s & 2) != 0;
        r.px = (float) (Rt.d(size) * (Rt.i(unit) == 3 ? 96.0 / 72 : 1));
        return r;
    }

    public static Object _gdiplus_fontdispose(Object f) {
        ok();
        return Rt.b(true);
    }

    public static Object _gdiplus_stringformatcreate() { return _gdiplus_stringformatcreate(0); }

    public static Object _gdiplus_stringformatcreate(Object flags) {
        ok();
        Format f = new Format();
        f.flags = Rt.i(flags);
        return f;
    }

    public static Object _gdiplus_stringformatdispose(Object f) {
        ok();
        return Rt.b(true);
    }

    public static Object _gdiplus_stringformatsetalign(Object f, Object a) {
        ok();
        ((Format) f).align = Rt.i(a);
        return Rt.b(true);
    }

    public static Object _gdiplus_stringformatsetlinealign(Object f, Object a) {
        ok();
        ((Format) f).lineAlign = Rt.i(a);
        return Rt.b(true);
    }

    static void install() {
        Mem.DLL.put("gdipstringformatgetgenerictypographic", a -> {
            Format f = new Format();
            f.typo = true;
            f.flags = NOFITBLACKBOX | LINELIMIT | NOCLIP;
            a[0] = f;
            return Rt.b(0);
        });
        Mem.DLL.put("gdipclonestringformat", a -> {
            Format s = (Format) a[0], f = new Format();
            f.align = s.align;
            f.lineAlign = s.lineAlign;
            f.flags = s.flags;
            f.typo = s.typo;
            a[1] = f;
            return Rt.b(0);
        });
        Mem.DLL.put("gdipsetstringformatflags", a -> {
            ((Format) a[0]).flags = Rt.i(a[1]);
            return Rt.b(0);
        });
    }

    private static final int NOFITBLACKBOX = 4;
    private static final int MEASURETRAILING = 0x800;
    private static final int NOWRAP = 0x1000;
    private static final int LINELIMIT = 0x2000;
    private static final int NOCLIP = 0x4000;

    // --------------------------------------------------------------- mise en page

    public static Object _gdiplus_rectfcreate(Object x, Object y, Object w, Object h) {
        Object t = Mem.dllstructcreate("struct;float X;float Y;float Width;float Height;endstruct");
        Mem.dllstructsetdata(t, 1, x);
        Mem.dllstructsetdata(t, 2, y);
        Mem.dllstructsetdata(t, 3, w);
        Mem.dllstructsetdata(t, 4, h);
        ok();
        return t;
    }

    private static final Paint P = new Paint();

    /** Règle le pinceau de texte ; hint : TextRenderingHint de GDI+. */
    private static Paint paint(Font f, int hint) {
        P.setTypeface(f.face);
        P.setFakeBoldText(f.fakeBold);
        P.setTextSkewX(f.fakeItalic ? -0.25f : 0);
        P.setAntiAlias(hint > 2 || hint == 0);
        boolean fit = hint == 1 || hint == 3 || hint == 0;
        P.setTextSize(fit ? Math.round(f.px) : f.px);
        P.setHinting(fit ? Paint.HINTING_ON : Paint.HINTING_OFF);
        P.setSubpixelText(!fit);
        P.setLinearText(false);
        return P;
    }

    private static final class Line {
        String s;
        float w;
    }

    private static final class Layout {
        final ArrayList<Line> lines = new ArrayList<>();
        float width;
        float lineH;
        int chars;
    }

    private static final Paint M = new Paint();

    /** Chasse cumulée telle que dessinée dans la police (GDI+ mesure sans ajuster à la grille), espacement compris. */
    private static float width(Font f, Format k, String s) {
        if (s.isEmpty()) return 0;
        design(f);
        return M.measureText(s) / BIG * f.px * (k.typo ? 1 : TRACKING);
    }

    private static final float TRACKING = 1.03f;
    private static final float BIG = 2048;

    private static void design(Font f) {
        M.setTypeface(f.face);
        M.setTextSize(BIG);
        M.setFakeBoldText(f.fakeBold);
        M.setHinting(Paint.HINTING_OFF);
        M.setSubpixelText(true);
        M.setLinearText(true);
        M.setFontFeatureSettings("'kern' 0, 'liga' 0");
    }

    /** Mesures entières d'Arial relevées sur Windows, par graisse et taille : hauteur, puis chasse des caractères 32 à 255. */
    private static int[][] arialCells;

    /** Ligne du tableau pour cette police, ou null (autre police, taille non relevée). */
    private static int[] arialCells(Font f) {
        if (arialFamily == null || f.m != arialFamily.m && f.m != arialFamily.boldM) return null;
        if (arialCells == null) {
            arialCells = new int[2 * ARIAL_SIZES][];
            try (java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(Txt.class.getResourceAsStream("/rt/arial.txt"), "US-ASCII"))) {
                for (String l; (l = r.readLine()) != null; ) {
                    String[] v = l.split(" ");
                    int[] a = new int[v.length - 2];
                    for (int i = 0; i < a.length; i++) a[i] = Integer.parseInt(v[i + 2]);
                    arialCells[Integer.parseInt(v[0]) * ARIAL_SIZES + Integer.parseInt(v[1])] = a;
                }
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        int ppem = Math.round(f.px);
        return ppem >= ARIAL_SIZES ? null : arialCells[(f.m == arialFamily.m ? 0 : ARIAL_SIZES) + ppem];
    }

    private static final int ARIAL_SIZES = 49;

    /** Hauteur, en pixels entiers, du haut de la ligne à la ligne de base quand GDI+ cale le texte sur la grille. */
    private static int ascent(Font f) {
        int[] a = arialCells(f);
        return a != null ? a[0] : (int) Math.round(f.m.ascent * f.px);
    }

    private static Line line(Font f, Format k, String s) {
        Line l = new Line();
        l.s = s;
        l.w = width(f, k, s);
        return l;
    }

    /** Lettre dessinée d'avance pour une police sans calage : pixels dont le centre est dans le contour. */
    private static final class Cell {
        android.graphics.Bitmap b;
        int left;
        int top;
        int advance;
    }

    private static final java.util.HashMap<Ttf, java.util.HashMap<Integer, Cell>> CELLS = new java.util.HashMap<>();

    private static Cell cell(Ttf t, int ppem, char ch) {
        java.util.HashMap<Integer, Cell> all = CELLS.get(t);
        if (all == null) CELLS.put(t, all = new java.util.HashMap<>());
        int key = ppem << 16 | ch;
        Cell r = all.get(key);
        if (r != null || all.containsKey(key)) return r;
        int g = t.glyph(ch);
        if (g != 0) {
            r = new Cell();
            r.advance = (int) Math.floor(t.advance(g) * ppem + 0.5);
            fill(r, t.outline(g), ppem);
        }
        all.put(key, r);
        return r;
    }

    /** Un bord qui passe pile par un centre de pixel compte pour la gauche et le bas, comme dans Windows. */
    private static final double EDGE = 1 / 80.0;

    private static void fill(Cell r, ArrayList<double[]> shape, int ppem) {
        double x0 = 1e9, x1 = -1e9, y0 = 1e9, y1 = -1e9;
        for (double[] c : shape) {
            for (int i = 0; i < c.length; i += 2) {
                c[i] = c[i] * ppem - EDGE;
                c[i + 1] = -c[i + 1] * ppem + EDGE / 4;
                x0 = Math.min(x0, c[i]);
                x1 = Math.max(x1, c[i]);
                y0 = Math.min(y0, c[i + 1]);
                y1 = Math.max(y1, c[i + 1]);
            }
        }
        if (x0 > x1) return;
        r.left = (int) Math.floor(x0);
        r.top = (int) Math.floor(y0);
        int w = (int) Math.ceil(x1) - r.left + 1, h = (int) Math.ceil(y1) - r.top + 1;
        int[] turn = new int[w * h];
        for (double[] c : shape) {
            for (int i = 0; i < c.length; i += 2) {
                int j = (i + 2) % c.length;
                double ax = c[i] - r.left, ay = c[i + 1] - r.top, bx = c[j] - r.left, by = c[j + 1] - r.top;
                if (ay == by) continue;
                int d = by > ay ? 1 : -1;
                int last = (int) Math.ceil(Math.max(ay, by) - 0.5);
                for (int y = (int) Math.ceil(Math.min(ay, by) - 0.5); y < last; y++) {
                    int x = (int) Math.ceil(ax + (y + 0.5 - ay) * (bx - ax) / (by - ay) - 0.5);
                    if (x < w) turn[y * w + x] += d;
                }
            }
        }
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0, in = 0; x < w; x++) {
                in += turn[y * w + x];
                if (in != 0) px[y * w + x] = 0xFFFFFFFF;
            }
        }
        r.b = android.graphics.Bitmap.createBitmap(px, w, h, android.graphics.Bitmap.Config.ARGB_8888)
                .extractAlpha();
        r.b.setDensity(android.graphics.Bitmap.DENSITY_NONE);
    }

    private static void cells(Canvas c, String s, int x, int base, Font f, Paint p) {
        int ppem = Math.round(f.px);
        int[] a = arialCells(f);
        p.setFilterBitmap(false);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (f.m.hinted) {
                String t = String.valueOf(ch);
                c.drawText(t, x, base, p);
                x += a != null && ch >= 32 && ch < 256 ? a[ch - 31] : Math.round(p.measureText(t));
                continue;
            }
            Cell k = cell(f.m, ppem, ch);
            if (k == null) {
                // Caractère absent de la police : Arial prend le relais, comme dans Windows.
                p.setTypeface(arialFamily().face);
                String t = String.valueOf(ch);
                c.drawText(t, x, base, p);
                x += Math.round(p.measureText(t));
                p.setTypeface(f.face);
                continue;
            }
            if (k.b != null) c.drawBitmap(k.b, x + k.left, base + k.top, p);
            x += k.advance;
        }
    }

    private static float margin(Font f, Format k) { return k.typo ? 0 : f.px / 6; }

    private static Layout layout(Font f, Format k, String text, float w, float h) {
        Layout r = new Layout();
        r.lineH = (float) (f.m.line * f.px);
        float room = w <= 0 ? Float.MAX_VALUE : w - 2 * margin(f, k);
        text = text.replace("\r\n", "\n").replace('\r', '\n');
        for (String par : text.split("\n", -1)) {
            if ((k.flags & NOWRAP) != 0 || width(f, k, par) <= room) {
                r.lines.add(line(f, k, par));
                continue;
            }
            int start = 0;
            while (start < par.length()) {
                int end = start, cut = -1;
                while (end < par.length() && width(f, k, par.substring(start, end + 1).replaceAll(" +$", "")) <= room) {
                    end++;
                    if (end < par.length() && par.charAt(end) != ' ' && par.charAt(end - 1) == ' ') cut = end;
                }
                if (end < par.length()) {
                    if (cut > start) end = cut;
                    else if (end == start) end = start + 1;
                }
                r.lines.add(line(f, k, par.substring(start, end).replaceAll(" +$", "")));
                start = end;
            }
        }
        if (h > 0) {
            int max = Math.max(1, (int) Math.ceil(h / r.lineH - 1e-3));
            while (r.lines.size() > max) r.lines.remove(r.lines.size() - 1);
        }
        for (Line l : r.lines) {
            r.width = Math.max(r.width, l.w);
            r.chars += l.s.length();
        }
        return r;
    }

    /** Une ligne seule n'a pas d'interligne. */
    private static float height(Font f, Layout l) {
        return l.lines.size() == 1 ? (float) ((f.m.ascent + f.m.descent) * f.px) : l.lineH * l.lines.size();
    }

    private static float get(Object t, int i) { return (float) Rt.d(Mem.dllstructgetdata(t, i)); }

    public static Object _gdiplus_graphicsmeasurestring(Object go, String s, Object fo, Object tl, Object ko) {
        if (!(go instanceof Gdip.Gfx) || !(fo instanceof Font) || !(ko instanceof Format)) return fail(2);
        Font f = (Font) fo;
        Format k = (Format) ko;
        float x = get(tl, 1), y = get(tl, 2), w = get(tl, 3), h = get(tl, 4);
        Layout l = layout(f, k, s, w, h);
        float lw = s.isEmpty() ? 0 : l.width + 2 * margin(f, k), lh = s.isEmpty() ? 0 : height(f, l) + (k.typo ? 0 : f.px / 8);
        if (w > 0) lw = Math.min(lw, w);
        if (h > 0) lh = Math.min(lh, h);
        float ox = k.align == 1 ? x + (w - lw) / 2 : k.align == 2 ? x + w - lw : x;
        float oy = k.lineAlign == 1 ? y + (h - lh) / 2 : k.lineAlign == 2 ? y + h - lh : y;
        Arr r = new Arr(new Object[] {_gdiplus_rectfcreate(ox, oy, lw, lh), l.chars, l.lines.size()});
        ok();
        return r;
    }

    public static Object _gdiplus_graphicsdrawstringex(Object go, String s, Object fo, Object tl, Object ko, Object bo) {
        if (!(go instanceof Gdip.Gfx) || !(fo instanceof Font) || !(ko instanceof Format) || !(bo instanceof Gdip.Brush)) {
            Rt.err = 2;
            return Rt.b(false);
        }
        ok();
        Gdip.Gfx g = (Gdip.Gfx) go;
        Font f = (Font) fo;
        Format k = (Format) ko;
        if (s.isEmpty()) return Rt.b(true);
        float x = get(tl, 1), y = get(tl, 2), w = get(tl, 3), h = get(tl, 4);
        Paint p = paint(f, g.text);
        Layout l = layout(f, k, s, w, h);
        ((Gdip.Brush) bo).to(p);
        Canvas c = g.canvas();
        float m = margin(f, k);
        float top = k.lineAlign == 1 ? y + (h - l.lineH * l.lines.size()) / 2 : k.lineAlign == 2 ? y + h - l.lineH * l.lines.size() : y;
        boolean fit = g.text == 1 || g.text == 3 || g.text == 0;
        float half = g.half() ? 1 : 0.5f;
        boolean cells = g.text == 1 && (!f.m.hinted || arialCells(f) != null) && !f.fakeBold && !f.fakeItalic && g.m.isIdentity();
        for (int i = 0; i < l.lines.size(); i++) {
            Line n = l.lines.get(i);
            float ox = k.align == 1 ? x + (w - n.w) / 2 : k.align == 2 ? x + w - m - n.w : x + m;
            float base = top + l.lineH * i;
            if (!fit) {
                c.drawText(n.s, ox, base + (float) (f.m.ascent * f.px), p);
                continue;
            }
            // GDI+ cale l'origine sur la grille : au plus proche, moitiés vers la gauche.
            ox = (float) Math.ceil(ox - half);
            base = Math.round(base + ascent(f) - half + 0.5f);
            if (!cells) c.drawText(n.s, ox, base, p);
            else cells(c, n.s, (int) ox, (int) base, f, p);
        }
        return Rt.b(true);
    }
}
