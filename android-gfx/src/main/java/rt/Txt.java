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
    private static final int TRAILING = 0x800;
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
        if (k.typo) return M.measureText(s) / BIG * f.px;
        // L'espacement s'ajoute lettre par lettre, arrondi à l'unité de la police : sans cela, « chapeau » gagne un pixel.
        float[] each = new float[s.length()];
        M.getTextWidths(s, each);
        long units = 0;
        for (float w : each) units += Math.round(w / BIG * f.m.em * TRACKING);
        return units / (float) f.m.em * f.px;
    }

    private static final double TRACKING = 1.03;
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

    /** Mesures entières d'Arial relevées sur Windows, par graisse et taille : ligne de base, puis marge gauche, chasse et largeur d'encre des caractères 32 à 255. */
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

    /** Du haut de la ligne à la ligne de base quand GDI+ cale le texte sur la grille : nombre entier pour Arial. */
    private static float ascent(Font f) {
        int[] a = arialCells(f);
        return a != null ? a[0] : (float) (f.m.ascent * f.px);
    }

    /** GDI+ ne compte pas les espaces de fin de ligne, sauf si le format le demande. */
    private static String trim(String s, Format k) {
        int n = s.length();
        if ((k.flags & TRAILING) == 0) while (n > 0 && s.charAt(n - 1) == ' ') n--;
        return s.substring(0, n);
    }

    private static Line line(Font f, Format k, String s) {
        Line l = new Line();
        l.s = s;
        l.w = width(f, k, trim(s, k));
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

    /** Dessin d'un caractère calé sur la grille, ou null s'il manque dans la police. */
    private static Cell cell(Font f, char ch) {
        java.util.HashMap<Integer, Cell> all = CELLS.get(f.m);
        if (all == null) CELLS.put(f.m, all = new java.util.HashMap<>());
        int ppem = Math.round(f.px), key = ppem << 16 | ch;
        Cell r = all.get(key);
        if (r != null || all.containsKey(key)) return r;
        int g = f.m.glyph(ch);
        if (g != 0) {
            r = new Cell();
            r.advance = (int) Math.floor(f.m.advance(g) * ppem + 0.5);
            if (f.m.hinted) stamp(r, f, ppem, ch);
            else fill(r, f.m.outline(g), ppem);
        }
        all.put(key, r);
        return r;
    }

    /**
     * Police à instructions de calage : dessin du moteur d'Android, posé où Windows pose la lettre d'Arial et étiré à la
     * largeur qu'elle y a.
     */
    private static void stamp(Cell r, Font f, int ppem, char ch) {
        int o = ppem, w = 4 * ppem + 2, h = 3 * ppem + 2;
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        Paint p = new Paint();
        // Aux petites tailles, Arial gras a des traits de 2 pixels et Liberation Sans gras d'un seul : on épaissit le maigre.
        boolean smear = arialFamily != null && f.m == arialFamily.boldM && ppem >= 10 && ppem <= 13;
        p.setTypeface(smear ? arialFamily.face : f.face);
        p.setTextSize(ppem);
        p.setAntiAlias(false);
        p.setHinting(Paint.HINTING_ON);
        p.setColor(0xFFFFFFFF);
        int[] a = arialCells(f);
        boolean known = a != null && ch >= 32 && ch < 256;
        if (known) r.advance = a[3 * (ch - 32) + 2];
        int want = known ? a[3 * (ch - 32) + 3] : 0;
        int[] px = new int[w * h];
        android.graphics.Rect ink = draw(b, px, p, ch, o, 2 * ppem, smear);
        if (ink == null) return;
        int step = Integer.signum(want - ink.width());
        if (want > 1 && step != 0) {
            for (int i = 1; i <= 12; i++) {
                p.setTextScaleX(1 + step * i * 0.04f);
                android.graphics.Rect n = draw(b, px, p, ch, o, 2 * ppem, smear);
                if (n == null || Integer.signum(want - n.width()) == -step) break;
                ink = n;
                if (n.width() == want) break;
            }
            // Le dernier essai a pu dépasser : on redessine le meilleur.
            if (ink.width() != want) {
                p.setTextScaleX(1);
                ink = draw(b, px, p, ch, o, 2 * ppem, smear);
            }
        }
        r.left = known ? a[3 * (ch - 32) + 1] : ink.left - o;
        r.top = ink.top - 2 * ppem;
        r.b = android.graphics.Bitmap.createBitmap(b, ink.left, ink.top, ink.width(), ink.height()).extractAlpha();
        r.b.setDensity(android.graphics.Bitmap.DENSITY_NONE);
    }

    /** Dessine une lettre seule et rend le cadre de son encre, ou null si elle n'en a pas. */
    private static android.graphics.Rect draw(android.graphics.Bitmap b, int[] px, Paint p, char ch, int x, int y, boolean smear) {
        int w = b.getWidth(), h = b.getHeight();
        b.eraseColor(0);
        new Canvas(b).drawText(String.valueOf(ch), x, y, p);
        b.getPixels(px, 0, w, 0, 0, w, h);
        if (smear) {
            for (int i = px.length - 1; i > 0; i--) px[i] |= px[i - 1];
            b.setPixels(px, 0, w, 0, 0, w, h);
        }
        int x0 = w, x1 = -1, y0 = h, y1 = -1;
        for (int i = 0; i < px.length; i++) {
            if (px[i] == 0) continue;
            x0 = Math.min(x0, i % w);
            x1 = Math.max(x1, i % w);
            y0 = Math.min(y0, i / w);
            y1 = Math.max(y1, i / w);
        }
        return x1 < 0 ? null : new android.graphics.Rect(x0, y0, x1 + 1, y1 + 1);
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

    /** Largeur en pixels entiers d'un texte calé sur la grille. */
    private static int pixels(Font f, Format k, String s) {
        int w = 0;
        for (int a : advances(f, k, s)) w += a;
        return w;
    }

    /**
     * Chasses entières des lettres d'une ligne calée sur la grille. Quand elles donnent une ligne d'Arial plus large que
     * prévu, GDI+ reprend des pixels : d'abord aux espaces, régulièrement, puis aux dernières lettres. Règle déduite de
     * 2240 textes dessinés par Windows (replay/probe_gfx.au3, CharPlaces) : l'encre tombe sur les mêmes colonnes pour 899
     * sur 1120 au format ordinaire et 868 sur 1120 au format typographique, contre 847 et 585 sans elle.
     */
    private static int[] advances(Font f, Format k, String s) {
        int n = s.length(), last = n - 1, spaces = 0, real = 0;
        int[] a = new int[n];
        for (int i = 0; i < n; i++) a[i] = cellOrArial(f, s.charAt(i)).advance;
        if (!f.m.hinted || n < 2) return a;
        double plan = 0;
        for (int i = 0; i < n; i++) {
            int g = f.m.glyph(s.charAt(i));
            double w = f.m.advance(g);
            if (i < last) {
                double kern = f.m.kern(g, f.m.glyph(s.charAt(i + 1)));
                a[i] += (int) Math.floor(kern * Math.round(f.px) + 0.5);
                w += kern;
                if (s.charAt(i) == ' ') spaces++;
            }
            real += a[i];
            plan += w * f.px;
        }
        double over = real - plan * (k.typo ? 1 : TRACKING);
        int cut = (int) Math.ceil(over - (k.typo ? 1.45 : 0.2 * f.px + 0.6));
        if (cut <= 0) return a;
        double most = cellOrArial(f, ' ').advance - f.m.advance(f.m.glyph(' ')) * f.px + (k.typo ? 1.45 : 1);
        int taken = Math.min(cut, (int) (spaces * most));
        spread(a, s, spaces, taken);
        for (cut -= taken; cut > 0 && spaces < last; ) {
            for (int i = last - 1; i >= 0 && cut > 0; i--) {
                if (s.charAt(i) == ' ') continue;
                a[i]--;
                cut--;
            }
        }
        return a;
    }

    /** Reprend des pixels aux espaces d'une ligne, régulièrement. */
    private static void spread(int[] a, String s, int spaces, int pixels) {
        for (int i = 0, j = 0, done = 0; i < a.length - 1 && j < spaces; i++) {
            if (s.charAt(i) != ' ') continue;
            int due = (int) Math.ceil((double) ++j * pixels / spaces - 0.5);
            a[i] -= due - done;
            done = due;
        }
    }

    /** Un caractère absent de la police vient d'Arial, comme GDI+ prend une police de secours. */
    private static Cell cellOrArial(Font f, char ch) {
        Cell k = cell(f, ch);
        if (k != null) return k;
        Font a = new Font();
        a.m = arialFamily().m;
        a.face = arialFamily().face;
        a.px = f.px;
        k = cell(a, ch);
        return k != null ? k : NOTHING;
    }

    private static final Cell NOTHING = new Cell();

    private static void cells(Canvas c, Format k, String s, int x, int base, Font f, Paint p) {
        p.setFilterBitmap(false);
        int[] a = advances(f, k, s);
        for (int i = 0; i < a.length; i++) {
            Cell l = cellOrArial(f, s.charAt(i));
            if (l.b != null) c.drawBitmap(l.b, x + l.left, base + l.top, p);
            x += a[i];
        }
    }

    private static float margin(Font f, Format k) { return k.typo ? 0 : f.px / 6; }

    private static Layout layout(Font f, Format k, String text, float w, float h) {
        Layout r = new Layout();
        r.lineH = (float) (f.m.line * f.px);
        float room = w <= 0 ? Float.MAX_VALUE : w - 2 * margin(f, k);
        text = text.replace("\r\n", "\n").replace('\r', '\n');
        for (String par : text.split("\n", -1)) {
            if ((k.flags & NOWRAP) != 0 || width(f, k, trim(par, k)) <= room) {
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
            // Windows garde une ligne à 56 % visible, pas une ligne à 17 %.
            int max = Math.max(1, Math.round(h / r.lineH));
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
        // GDI+ rend 8,999999 pour une largeur de 9 : le jeu tronque ces nombres, l'écart compte.
        lw = Math.max(0, Math.nextDown(lw));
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
        // GDI+ a deux chemins : un pour une ligne simple, un pour les textes à plusieurs lignes ; ils n'arrondissent pas pareil.
        boolean simple = l.lines.size() == 1 && s.indexOf('\n') < 0 && s.indexOf('\r') < 0;
        float room = h - (k.typo ? 0 : f.px / 8) - (simple ? (float) ((f.m.ascent + f.m.descent) * f.px) : l.lineH * l.lines.size());
        float top = k.lineAlign == 1 ? y + room / 2 : k.lineAlign == 2 ? y + room : y;
        boolean fit = g.text == 1 || g.text == 3 || g.text == 0;
        boolean cells = g.text == 1 && (!f.m.hinted || arialCells(f) != null) && !f.fakeBold && !f.fakeItalic && g.m.isIdentity();
        float half = g.half() ? 0 : 0.5f, part = k.align == 0 ? 0 : k.align == 1 ? 0.5f : 1;
        for (int i = 0; i < l.lines.size(); i++) {
            Line n = l.lines.get(i);
            float ox = k.align == 1 ? x + (w - n.w) / 2 : k.align == 2 ? x + w - m - n.w : x + m;
            float base = top + l.lineH * i;
            if (!fit) {
                c.drawText(n.s, ox, base + (float) (f.m.ascent * f.px), p);
                continue;
            }
            // Calé sur la grille, le texte n'a pas la largeur prévue : l'écart va du côté libre.
            float gap = cells ? n.w - pixels(f, k, trim(n.s, k)) : 0;
            if (simple) {
                ox = (float) Math.floor(ox + Math.round(gap) * part + half - (k.typo ? 0 : 1e-4f));
                base = (float) Math.floor(base + half) + Math.round(ascent(f));
            } else {
                ox = (float) Math.ceil(ox + gap * part + half - 0.5f - 1e-4f);
                base = Math.round(base + (float) (f.m.ascent * f.px) + half);
            }
            if (cells) cells(c, k, trim(n.s, k), (int) ox, (int) base, f, p);
            else c.drawText(n.s, ox, base, p);
        }
        return Rt.b(true);
    }
}
