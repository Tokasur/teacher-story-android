package rt;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.Shader;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;

/**
 * GDI+ et GDI (les fonctions employées par le jeu) écrits avec le moteur graphique d'Android.
 *
 * <p>Repère : dans Android, un pixel occupe [x, x+1[. C'est la convention de GDI+ quand
 * PixelOffsetMode vaut Half ou HighQuality ; dans les autres modes, le centre du pixel est à x, d'où
 * un décalage d'un demi-pixel (voir {@link Gfx#apply}).
 */
public final class Gdip {
    private Gdip() { }

    public static final int gdip_pxf32argb = 0x0026200A;
    public static final int gdip_pxf32pargb = 0x000E200B;
    private static final int PXF_32RGB = 0x00022009;
    public static final int gdip_ilmread = 1;
    public static final int gdip_ilmwrite = 2;
    public static final int srccopy = 0x00CC0020;
    public static final int stretch_halftone = 4;
    public static final int coloroncolor = 3;
    public static final int __g_hgdipdll = 1;

    private static final int SRCPAINT = 0x00EE0086;
    private static final int BLACKNESS = 0x00000042;

    private static final PorterDuffXfermode SRC = new PorterDuffXfermode(PorterDuff.Mode.SRC);
    private static final PorterDuffXfermode ADD = new PorterDuffXfermode(PorterDuff.Mode.ADD);

    // ------------------------------------------------------------------ objets

    /** Image GDI+ ou bitmap GDI. */
    static final class Img extends Hnd {
        Bitmap b;
        int w;
        int h;
        /** Pas de canal alpha : la surface reste opaque. */
        boolean opaque;
        /** Première ligne en bas (DIB ordinaire). */
        boolean bottomUp;
        /** Taille d'affichage sans dimensions précisées (résolution du fichier rapportée à 96 ppp). */
        double physW;
        double physH;
        Mem.Block bits;

        Img(Bitmap b) { set(b); }

        void set(Bitmap b) {
            this.b = b;
            w = b.getWidth();
            h = b.getHeight();
            physW = w;
            physH = h;
        }
    }

    /** Contexte GDI. */
    static final class Dc extends Hnd {
        Img sel;
    }

    /** État de dessin d'un Graphics. */
    private static final class State extends Hnd {
        Matrix m;
        ArrayList<Clip> clip;
        int interp;
        int offset;
        int smooth;
        int comp;
        int text;
    }

    private static final class Clip {
        Path path;        // en pixels de la surface
        RectF rect;       // idem, quand c'est un simple rectangle
        boolean exclude;
        boolean aa;
    }

    private static final float TIE = -1 / 64f;
    private static final float[] V = new float[9];

    static final class Gfx extends Hnd {
        final Img img;
        final Canvas c;
        Matrix m = new Matrix();
        ArrayList<Clip> clip = new ArrayList<>();
        int interp;
        int offset;
        int smooth;
        int comp;
        int text;
        private boolean dirty = true;
        private float shift;

        Gfx(Img img) {
            this.img = img;
            c = new Canvas(img.b);
            c.setDensity(Bitmap.DENSITY_NONE);
            c.save();
        }

        boolean half() { return offset == 2 || offset == 4; }

        void touch() { dirty = true; }

        /** Surface pour les images et les textes. */
        Canvas canvas() { return canvas(0); }

        /** Surface pour les images sans interpolation : mêmes bords que {@link #shapes()} sans lissage. */
        Canvas sprites() { return canvas(TIE); }

        /** Vrai si la transformation courante n'est qu'un déplacement d'un nombre entier de pixels. */
        boolean whole() {
            m.getValues(V);
            return V[Matrix.MSCALE_X] == 1 && V[Matrix.MSCALE_Y] == 1 && V[Matrix.MSKEW_X] == 0 && V[Matrix.MSKEW_Y] == 0
                    && V[Matrix.MTRANS_X] == Math.rint(V[Matrix.MTRANS_X]) && V[Matrix.MTRANS_Y] == Math.rint(V[Matrix.MTRANS_Y]);
        }

        /**
         * Surface pour les formes. Sans lissage, un bord qui passe pile par le centre d'un pixel compte à gauche et
         * en haut dans GDI+, à droite et en bas dans Android : on décale d'un soixante-quatrième de pixel.
         */
        Canvas shapes() { return canvas(aa(this) ? 0 : TIE); }

        /** Met la transformation et la découpe courantes sur la surface. */
        private Canvas canvas(float shift) {
            if (dirty || shift != this.shift) {
                dirty = false;
                this.shift = shift;
                c.restoreToCount(1);
                c.save();
                for (Clip k : clip) {
                    if (k.rect != null) {
                        if (k.exclude) c.clipOutRect(k.rect);
                        else c.clipRect(k.rect);
                    } else if (k.exclude) c.clipOutPath(k.path);
                    else c.clipPath(k.path);
                }
                Matrix s = new Matrix(m);
                if (!half()) shift += 0.5f;
                s.postTranslate(shift, shift);
                c.setMatrix(s);
            }
            return c;
        }
    }

    abstract static class Brush extends Hnd {
        abstract void to(Paint p);
    }

    static final class Solid extends Brush {
        int argb;

        @Override void to(Paint p) {
            p.setShader(null);
            p.setColor(argb);
        }
    }

    static final class Shaded extends Brush {
        Shader s;
        // dégradé suivant un chemin
        Path path;
        int center = 0xFFFFFFFF;
        int around = 0;
        float focus;

        @Override void to(Paint p) {
            if (s == null) s = pathShader(this);
            p.setColor(0xFF000000);
            p.setShader(s);
        }
    }

    static final class Pen extends Hnd {
        int argb;
        float w;
        boolean inset;
        Paint.Join join = Paint.Join.MITER;
        Paint.Cap cap = Paint.Cap.BUTT;
    }

    static final class Attr extends Hnd {
        float[] matrix;
        ColorMatrixColorFilter filter;
        /** Alpha seul (0..255) quand la matrice ne fait que baisser l'opacité, sinon -1. */
        int alpha = -1;
    }

    static final class PathH extends Hnd {
        final Path p = new Path();
        boolean open;
    }

    static final class MatrixH extends Hnd {
        final Matrix m = new Matrix();
    }

    static final class RegionH extends Hnd {
        final Region r = new Region();
    }

    static final class Blur extends Hnd {
        float radius;
        boolean expand;
    }

    private static final Paint IMG = new Paint();
    private static final Paint FILL = new Paint();
    private static final Paint LINE = new Paint();
    private static final RectF DST = new RectF();
    private static final android.graphics.Rect SRCR = new android.graphics.Rect();

    static {
        LINE.setStyle(Paint.Style.STROKE);
        LINE.setStrokeMiter(10);
    }

    private static int ok() {
        Rt.err = 0;
        Rt.ext = 0;
        return 1;
    }

    private static Object fail(int e) {
        Rt.err = e;
        return Rt.b(false);
    }

    private static Object done() {
        ok();
        return Rt.b(true);
    }

    private static Img img(Object o) { return o instanceof Img ? (Img) o : null; }

    private static Gfx gfx(Object o) { return o instanceof Gfx && ((Gfx) o).img.b != null ? (Gfx) o : null; }

    private static boolean aa(Gfx g) { return g.smooth == 2 || g.smooth == 4 || g.smooth == 5; }

    // ----------------------------------------------------------------- images

    static Img create(int w, int h, boolean opaque) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888, !opaque);
        b.setDensity(Bitmap.DENSITY_NONE);
        Img i = new Img(b);
        i.opaque = opaque;
        if (opaque) b.eraseColor(0xFF000000);
        return i;
    }

    public static int _gdiplus_startup() { return ok(); }

    public static int _gdiplus_shutdown() { return ok(); }

    public static Object _gdiplus_bitmapcreatefromscan0(Object w, Object h) {
        return _gdiplus_bitmapcreatefromscan0(w, h, gdip_pxf32argb, 0, 0);
    }

    public static Object _gdiplus_bitmapcreatefromscan0(Object w, Object h, Object format) {
        return _gdiplus_bitmapcreatefromscan0(w, h, format, 0, 0);
    }

    public static Object _gdiplus_bitmapcreatefromscan0(Object w, Object h, Object format, Object stride, Object scan0) {
        ok();
        int iw = Rt.i(w), ih = Rt.i(h);
        if (iw < 1 || ih < 1) {
            fail(10);
            return Rt.b(0);
        }
        long a = Rt.l(scan0);
        if (a != 0) {
            // Vue sur la mémoire d'une DIB : mêmes pixels.
            Object o = Mem.block(a).owner;
            if (o instanceof Img && ((Img) o).w == iw && ((Img) o).h == ih) {
                Img v = new Img(((Img) o).b);
                v.opaque = true;
                return v;
            }
            throw new UnsupportedOperationException("BitmapCreateFromScan0 sur une mémoire ordinaire");
        }
        return create(iw, ih, Rt.i(format) == PXF_32RGB);
    }

    public static Object _gdiplus_bitmapcreatefromgraphics(Object w, Object h, Object g) {
        if (gfx(g) == null) {
            fail(2);
            return Rt.b(0);
        }
        return _gdiplus_bitmapcreatefromscan0(w, h, gdip_pxf32pargb, 0, 0);
    }

    public static Object _gdiplus_bitmapcreatefromhbitmap(Object h) {
        ok();
        Img i = img(h);
        if (i == null) {
            fail(2);
            return Rt.b(0);
        }
        return new Img(i.b.copy(Bitmap.Config.ARGB_8888, true));
    }

    public static Object _gdiplus_bitmapclonearea(Object h, Object x, Object y, Object w, Object hh) {
        return _gdiplus_bitmapclonearea(h, x, y, w, hh, gdip_pxf32argb);
    }

    public static Object _gdiplus_bitmapclonearea(Object h, Object x, Object y, Object w, Object hh, Object format) {
        ok();
        Img i = img(h);
        int ix = (int) Rt.d(x), iy = (int) Rt.d(y), iw = (int) Rt.d(w), ih = (int) Rt.d(hh);
        if (i == null || i.b == null || iw < 1 || ih < 1 || ix < 0 || iy < 0 || ix + iw > i.w || iy + ih > i.h) {
            fail(i == null ? 2 : 3);
            return Rt.b(0);
        }
        Img r = create(iw, ih, false);
        Canvas c = new Canvas(r.b);
        Paint p = new Paint();
        p.setXfermode(SRC);
        p.setFilterBitmap(false);
        c.drawBitmap(i.b, new android.graphics.Rect(ix, iy, ix + iw, iy + ih), new RectF(0, 0, iw, ih), p);
        return r;
    }

    public static Object _gdiplus_bitmapdispose(Object h) {
        Img i = img(h);
        if (i == null) return fail(2);
        // Pas de recycle() : une DIB et sa vue partagent les mêmes pixels.
        i.b = null;
        return done();
    }

    public static Object _gdiplus_imagedispose(Object h) { return _gdiplus_bitmapdispose(h); }

    public static int _gdiplus_imagegetwidth(Object h) {
        Img i = img(h);
        ok();
        if (i == null) Rt.err = 2;
        return i == null ? -1 : i.w;
    }

    public static int _gdiplus_imagegetheight(Object h) {
        Img i = img(h);
        ok();
        if (i == null) Rt.err = 2;
        return i == null ? -1 : i.h;
    }

    public static Object _gdiplus_imageloadfromfile(String path) {
        ok();
        File f = Fs.file(path);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        o.inScaled = false;
        o.inMutable = true;
        byte[] png = null;
        try {
            if (f.isFile()) png = java.nio.file.Files.readAllBytes(f.toPath());
        } catch (java.io.IOException e) {
            png = null;
        }
        Bitmap b = png == null ? null : BitmapFactory.decodeByteArray(png, 0, png.length, o);
        if (b == null) {
            fail(10);
            return Rt.b(0);
        }
        b.setDensity(Bitmap.DENSITY_NONE);
        b.setHasAlpha(true);
        Img i = new Img(b);
        double[] dpi = pngDpi(png);
        if (dpi != null) {
            i.physW = i.w * 96 / dpi[0];
            i.physH = i.h * 96 / dpi[1];
        }
        return i;
    }

    /** Résolution inscrite dans un PNG ; null si elle vaut (à peu près) 96 ppp ou manque. */
    private static double[] pngDpi(byte[] t) {
        int n = t.length;
        for (int i = 8; i + 21 < n; ) {
            ByteBuffer b = ByteBuffer.wrap(t, i, n - i);
            int len = b.getInt();
            int type = b.getInt();
            if (type == 0x49444154) return null;
            if (type == 0x70485973) {
                double x = b.getInt() * 0.0254, y = b.getInt() * 0.0254;
                if (b.get() != 1 || Math.abs(x - 96) < 0.2 && Math.abs(y - 96) < 0.2) return null;
                return new double[] {x, y};
            }
            i += len + 12;
        }
        return null;
    }

    public static Object _gdiplus_imagesavetofile(Object h, String path) {
        Img i = img(h);
        if (i == null) return fail(2);
        try (FileOutputStream o = new FileOutputStream(Fs.file(path))) {
            i.b.compress(Bitmap.CompressFormat.PNG, 100, o);
        } catch (java.io.IOException e) {
            return fail(10);
        }
        return done();
    }

    public static Object _gdiplus_imagegetgraphicscontext(Object h) {
        ok();
        Img i = img(h);
        if (i == null || i.b == null) {
            fail(2);
            return Rt.b(0);
        }
        return new Gfx(i);
    }

    /** 1..7 : rotation (0, 90, 180, 270) puis miroir horizontal à partir de 4. */
    public static Object _gdiplus_imagerotateflip(Object h, Object type) {
        Img i = img(h);
        if (i == null) return fail(2);
        int t = Rt.i(type) & 7;
        Matrix m = new Matrix();
        m.postRotate(90 * (t & 3));
        if (t >= 4) m.postScale(-1, 1);
        Bitmap b = Bitmap.createBitmap(i.b, 0, 0, i.w, i.h, m, false);
        if (b == i.b) return done();
        if (!b.isMutable()) b = b.copy(Bitmap.Config.ARGB_8888, true);
        b.setHasAlpha(!i.opaque);
        b.setDensity(Bitmap.DENSITY_NONE);
        double pw = i.physW, ph = i.physH;
        i.set(b);
        i.physW = (t & 1) == 0 ? pw : ph;
        i.physH = (t & 1) == 0 ? ph : pw;
        return done();
    }

    public static Object _gdiplus_bitmapgetpixel(Object h, Object x, Object y) {
        ok();
        Img i = img(h);
        int ix = Rt.i(x), iy = Rt.i(y);
        if (i == null || ix < 0 || iy < 0 || ix >= i.w || iy >= i.h) {
            fail(2);
            return Rt.b(0);
        }
        return i.b.getPixel(ix, iy) & 0xFFFFFFFFL;
    }

    // ------------------------------------------------- accès direct aux pixels

    private static final String BITMAPDATA = "uint Width;uint Height;int Stride;int Format;ptr Scan0;uint_ptr Reserved";

    /** Zone verrouillée : copie des pixels, rendue à l'image au déverrouillage si elle a pu changer. */
    private static final class Lock {
        Img img;
        int x;
        int y;
        int w;
        int h;
        int format;
        boolean write;
        Mem.Block block;
    }

    private static final java.util.IdentityHashMap<Object, Lock> LOCKS = new java.util.IdentityHashMap<>();

    public static Object _gdiplus_bitmaplockbits(Object h, Object x, Object y, Object w, Object hh, Object flags, Object format) {
        ok();
        Img i = img(h);
        Lock k = new Lock();
        k.x = Rt.i(x);
        k.y = Rt.i(y);
        k.w = Rt.i(w);
        k.h = Rt.i(hh);
        if (i == null || i.b == null || k.w < 1 || k.h < 1 || k.x < 0 || k.y < 0 || k.x + k.w > i.w || k.y + k.h > i.h) return fail(10);
        k.img = i;
        k.format = Rt.i(format);
        k.write = (Rt.i(flags) & gdip_ilmwrite) != 0;
        k.block = Mem.alloc(k.w * k.h * 4);
        int[] px = new int[k.w * k.h];
        i.b.getPixels(px, 0, k.w, k.x, k.y, k.w, k.h);
        if (k.format == gdip_pxf32pargb) for (int j = 0; j < px.length; j++) px[j] = premul(px[j]);
        k.block.b.asIntBuffer().put(px);
        Object t = Mem.dllstructcreate(BITMAPDATA);
        Mem.dllstructsetdata(t, 1, k.w);
        Mem.dllstructsetdata(t, 2, k.h);
        Mem.dllstructsetdata(t, 3, k.w * 4);
        Mem.dllstructsetdata(t, 4, k.format);
        Mem.dllstructsetdata(t, 5, Mem.ptr(k.block, 0));
        LOCKS.put(t, k);
        ok();
        return t;
    }

    static int premul(int c) {
        int a = c >>> 24;
        if (a == 255) return c;
        return a << 24 | div255((c >> 16 & 255) * a) << 16 | div255((c >> 8 & 255) * a) << 8 | div255((c & 255) * a);
    }

    private static int div255(int v) {
        v += 128;
        return (v + (v >> 8)) >> 8;
    }

    private static int unpremul(int c) {
        int a = c >>> 24;
        if (a == 255 || a == 0) return a == 0 ? 0 : c;
        int r = Math.min(255, ((c >> 16 & 255) * 255 + a / 2) / a);
        int g = Math.min(255, ((c >> 8 & 255) * 255 + a / 2) / a);
        int b = Math.min(255, ((c & 255) * 255 + a / 2) / a);
        return a << 24 | r << 16 | g << 8 | b;
    }

    public static Object _gdiplus_bitmapunlockbits(Object h, Object t) {
        Lock k = LOCKS.remove(t);
        if (k == null) return fail(2);
        if (k.write && k.img.b != null) {
            int[] px = new int[k.w * k.h];
            k.block.b.asIntBuffer().get(px);
            if (k.format == gdip_pxf32pargb) for (int j = 0; j < px.length; j++) px[j] = unpremul(px[j]);
            k.img.b.setPixels(px, 0, k.w, k.x, k.y, k.w, k.h);
        }
        return done();
    }

    // ---------------------------------------------------------------- surface

    public static Object _gdiplus_graphicscreatefromhdc(Object dc) {
        ok();
        if (!(dc instanceof Dc) || ((Dc) dc).sel == null) {
            fail(2);
            return Rt.b(0);
        }
        return new Gfx(((Dc) dc).sel);
    }

    public static Object _gdiplus_graphicsdispose(Object g) { return g instanceof Gfx ? done() : fail(2); }

    public static Object _gdiplus_graphicssetinterpolationmode(Object o, Object v) {
        Gfx g = gfx(o);
        if (g == null) return fail(2);
        g.interp = Rt.i(v);
        return done();
    }

    public static int _gdiplus_graphicsgetinterpolationmode(Object o) {
        Gfx g = gfx(o);
        ok();
        return g == null ? 0 : g.interp;
    }

    public static Object _gdiplus_graphicssetpixeloffsetmode(Object o, Object v) {
        Gfx g = gfx(o);
        if (g == null) return fail(2);
        g.offset = Rt.i(v);
        g.touch();
        return done();
    }

    public static Object _gdiplus_graphicssetsmoothingmode(Object o, Object v) {
        Gfx g = gfx(o);
        if (g == null) return fail(2);
        g.smooth = Rt.i(v);
        return done();
    }

    public static int _gdiplus_graphicsgetsmoothingmode(Object o) {
        Gfx g = gfx(o);
        ok();
        return g == null ? 0 : g.smooth;
    }

    public static Object _gdiplus_graphicssetcompositingmode(Object o, Object v) {
        Gfx g = gfx(o);
        if (g == null) return fail(2);
        g.comp = Rt.i(v);
        return done();
    }

    public static Object _gdiplus_graphicssetcompositingquality(Object o, Object v) { return done(); }

    public static Object _gdiplus_graphicssettextrenderinghint(Object o, Object v) {
        Gfx g = gfx(o);
        if (g == null) return fail(2);
        g.text = Rt.i(v);
        return done();
    }

    // -------------------------------------------------------- transformations

    private static Object moved(Gfx g) {
        g.touch();
        return done();
    }

    public static Object _gdiplus_graphicstranslatetransform(Object o, Object x, Object y) {
        return _gdiplus_graphicstranslatetransform(o, x, y, 0);
    }

    public static Object _gdiplus_graphicstranslatetransform(Object o, Object x, Object y, Object order) {
        Gfx g = gfx(o);
        if (g == null) return fail(2);
        if (Rt.t(order)) g.m.postTranslate((float) Rt.d(x), (float) Rt.d(y));
        else g.m.preTranslate((float) Rt.d(x), (float) Rt.d(y));
        return moved(g);
    }

    public static Object _gdiplus_graphicsscaletransform(Object o, Object x, Object y) {
        Gfx g = gfx(o);
        if (g == null) return fail(2);
        g.m.preScale((float) Rt.d(x), (float) Rt.d(y));
        return moved(g);
    }

    public static Object _gdiplus_graphicsrotatetransform(Object o, Object a) {
        Gfx g = gfx(o);
        if (g == null) return fail(2);
        g.m.preRotate((float) Rt.d(a));
        return moved(g);
    }

    public static Object _gdiplus_graphicsresettransform(Object o) {
        Gfx g = gfx(o);
        if (g == null) return fail(2);
        g.m.reset();
        return moved(g);
    }

    public static Object _gdiplus_graphicssettransform(Object o, Object m) {
        Gfx g = gfx(o);
        if (g == null || !(m instanceof MatrixH)) return fail(2);
        g.m.set(((MatrixH) m).m);
        return moved(g);
    }

    public static Object _gdiplus_matrixcreate() {
        ok();
        return new MatrixH();
    }

    public static Object _gdiplus_matrixtranslate(Object m, Object x, Object y) {
        ((MatrixH) m).m.preTranslate((float) Rt.d(x), (float) Rt.d(y));
        return done();
    }

    public static Object _gdiplus_matrixrotate(Object m, Object a) {
        ((MatrixH) m).m.preRotate((float) Rt.d(a));
        return done();
    }

    public static Object _gdiplus_matrixdispose(Object m) { return done(); }

    // ---------------------------------------------------------------- découpe

    private static Object clip(Gfx g, Clip k, int mode) {
        if (mode == 0) g.clip = new ArrayList<>();
        else if (mode != 1 && mode != 4) throw new UnsupportedOperationException("Découpe en mode " + mode);
        else g.clip = new ArrayList<>(g.clip);
        k.exclude = mode == 4;
        g.clip.add(k);
        g.touch();
        return done();
    }

    public static Object _gdiplus_graphicssetcliprect(Object o, Object x, Object y, Object w, Object h) {
        return _gdiplus_graphicssetcliprect(o, x, y, w, h, 0);
    }

    public static Object _gdiplus_graphicssetcliprect(Object o, Object x, Object y, Object w, Object h, Object mode) {
        Gfx g = gfx(o);
        if (g == null) return fail(2);
        Clip k = new Clip();
        float fx = (float) Rt.d(x), fy = (float) Rt.d(y);
        RectF r = new RectF(fx, fy, fx + (float) Rt.d(w), fy + (float) Rt.d(h));
        if (g.m.rectStaysRect()) {
            g.m.mapRect(r);
            k.rect = r;
        } else {
            k.path = new Path();
            k.path.addRect(r, Path.Direction.CW);
            k.path.transform(g.m);
        }
        return clip(g, k, Rt.i(mode));
    }

    public static Object _gdiplus_graphicssetclippath(Object o, Object p) {
        Gfx g = gfx(o);
        if (g == null || !(p instanceof PathH)) return fail(2);
        Clip k = new Clip();
        k.path = new Path(((PathH) p).p);
        k.path.transform(g.m);
        return clip(g, k, 0);
    }

    public static Object _gdiplus_graphicssetclipregion(Object o, Object r) {
        Gfx g = gfx(o);
        if (g == null || !(r instanceof RegionH)) return fail(2);
        Clip k = new Clip();
        k.path = ((RegionH) r).r.getBoundaryPath();
        k.path.transform(g.m);
        return clip(g, k, 0);
    }

    public static Object _gdiplus_graphicsresetclip(Object o) {
        Gfx g = gfx(o);
        if (g == null) return fail(2);
        g.clip = new ArrayList<>();
        return moved(g);
    }

    public static Object _gdiplus_regioncreatefromrect(Object x, Object y, Object w, Object h) {
        ok();
        RegionH r = new RegionH();
        int ix = Rt.i(x), iy = Rt.i(y);
        r.r.set(ix, iy, ix + Rt.i(w), iy + Rt.i(h));
        return r;
    }

    public static Object _gdiplus_regioncombinerect(Object r, Object x, Object y, Object w, Object h, Object mode) {
        if (Rt.i(mode) != 2) throw new UnsupportedOperationException("RegionCombineRect en mode " + Rt.i(mode));
        int ix = Rt.i(x), iy = Rt.i(y);
        ((RegionH) r).r.op(ix, iy, ix + Rt.i(w), iy + Rt.i(h), Region.Op.UNION);
        return done();
    }

    public static Object _gdiplus_regiondispose(Object r) { return done(); }

    public static Object _gdiplus_graphicssave(Object o) {
        ok();
        Gfx g = gfx(o);
        if (g == null) return fail(2);
        State s = new State();
        s.m = new Matrix(g.m);
        s.clip = g.clip;
        s.interp = g.interp;
        s.offset = g.offset;
        s.smooth = g.smooth;
        s.comp = g.comp;
        s.text = g.text;
        return s;
    }

    public static Object _gdiplus_graphicsrestore(Object o, Object st) {
        Gfx g = gfx(o);
        if (g == null || !(st instanceof State)) return fail(2);
        State s = (State) st;
        g.m.set(s.m);
        g.clip = s.clip;
        g.interp = s.interp;
        g.offset = s.offset;
        g.smooth = s.smooth;
        g.comp = s.comp;
        g.text = s.text;
        return moved(g);
    }

    // ----------------------------------------------------- dessin des images

    public static Object _gdiplus_graphicsclear(Object o) { return _gdiplus_graphicsclear(o, 0xFF000000); }

    public static Object _gdiplus_graphicsclear(Object o, Object argb) {
        Gfx g = gfx(o);
        if (g == null) return fail(2);
        int c = (int) Rt.l(argb);
        if (g.img.opaque) c = premul(c) | 0xFF000000;
        g.canvas().drawColor(c, PorterDuff.Mode.SRC);
        return done();
    }

    private static Paint paint(Gfx g, Attr a, boolean filter) {
        Paint p = IMG;
        p.setXfermode(g.comp == 1 ? SRC : null);
        p.setFilterBitmap(filter);
        p.setAntiAlias(false);
        if (a == null || a.filter == null && a.alpha < 0) {
            p.setColorFilter(null);
            p.setAlpha(255);
        } else if (a.alpha >= 0) {
            p.setColorFilter(null);
            p.setAlpha(a.alpha);
        } else {
            p.setAlpha(255);
            p.setColorFilter(a.filter);
        }
        return p;
    }

    public static Object _gdiplus_graphicsdrawimage(Object o, Object im, Object x, Object y) {
        Img i = img(im);
        if (i == null || i.b == null) return fail(2);
        return draw(o, i, 0, 0, i.w, i.h, Rt.d(x), Rt.d(y), i.physW, i.physH, null);
    }

    public static Object _gdiplus_graphicsdrawimagerect(Object o, Object im, Object x, Object y, Object w, Object h) {
        Img i = img(im);
        if (i == null || i.b == null) return fail(2);
        return draw(o, i, 0, 0, i.w, i.h, Rt.d(x), Rt.d(y), Rt.d(w), Rt.d(h), null);
    }

    public static Object _gdiplus_graphicsdrawimagerectrect(Object o, Object im, Object sx, Object sy, Object sw, Object sh,
            Object x, Object y, Object w, Object h) {
        return draw(o, img(im), Rt.d(sx), Rt.d(sy), Rt.d(sw), Rt.d(sh), Rt.d(x), Rt.d(y), Rt.d(w), Rt.d(h), null);
    }

    public static Object _gdiplus_graphicsdrawimagerectrect(Object o, Object im, Object sx, Object sy, Object sw, Object sh,
            Object x, Object y, Object w, Object h, Object attr) {
        return draw(o, img(im), Rt.d(sx), Rt.d(sy), Rt.d(sw), Rt.d(sh), Rt.d(x), Rt.d(y), Rt.d(w), Rt.d(h),
                attr instanceof Attr ? (Attr) attr : null);
    }

    private static Object draw(Object o, Img i, double sx, double sy, double sw, double sh,
            double x, double y, double w, double h, Attr a) {
        Gfx g = gfx(o);
        if (g == null || i == null || i.b == null) return fail(2);
        if (sw == 0 || sh == 0 || w == 0 || h == 0) return done();
        boolean filter = g.interp != 5, half = g.half();
        Canvas c = g.sprites();
        Paint p = paint(g, a, filter);
        double kx = w / sw, ky = h / sh;
        // Le cas courant : pixels entiers, agrandis d'un facteur entier. Android le dessine le plus vite.
        if (!filter && kx > 0 && ky > 0 && sx == Math.rint(sx) && sy == Math.rint(sy) && sw == Math.rint(sw) && sh == Math.rint(sh)
                && sx >= 0 && sy >= 0 && sx + sw <= i.w && sy + sh <= i.h && x == Math.rint(x) && y == Math.rint(y)
                && (half ? kx == Math.rint(kx) && ky == Math.rint(ky) : kx == 1 && ky == 1 && g.whole())) {
            // Sans changement de taille, les deux repères de GDI+ donnent la même image : on annule le demi-pixel.
            double back = half ? 0 : 0.5;
            SRCR.set((int) sx, (int) sy, (int) (sx + sw), (int) (sy + sh));
            DST.set((float) (x - back), (float) (y - back), (float) (x - back + w), (float) (y - back + h));
            c.drawBitmap(i.b, SRCR, DST, p);
            return done();
        }
        // Cas général. GDI+ n'adoucit pas les bords : un pixel est dessiné si son point est dans le rectangle, et l'image
        // est transparente autour d'elle-même. Sans demi-pixel, le point d'un pixel source est son centre.
        double off = half ? 0 : 0.5, over = filter && DECAL != null ? 1 : 0;
        double l = Math.max(sx, -off - over), t = Math.max(sy, -off - over);
        double r = Math.min(sx + sw, i.w - off + over), b = Math.min(sy + sh, i.h - off + over);
        if (l >= r || t >= b) return done();
        int n = c.save();
        c.translate((float) x, (float) y);
        c.scale((float) kx, (float) ky);
        c.translate((float) -sx, (float) -sy);
        DST.set((float) l, (float) t, (float) r, (float) b);
        BitmapShader s = new BitmapShader(i.b, over > 0 ? DECAL : Shader.TileMode.CLAMP, over > 0 ? DECAL : Shader.TileMode.CLAMP);
        // Annule le décalage des bords ; entre deux pixels source, GDI+ prend le premier avec demi-pixel, le second sans.
        double tie = filter ? -TIE : half ? -2 * TIE : 0;
        Matrix m = new Matrix();
        m.setTranslate((float) (tie / Math.abs(kx) - off), (float) (tie / Math.abs(ky) - off));
        s.setLocalMatrix(m);
        p.setShader(s);
        c.drawRect(DST, p);
        p.setShader(null);
        c.restoreToCount(n);
        return done();
    }

    /** Transparent autour de l'image ; null avant Android 12. */
    private static final Shader.TileMode DECAL = android.os.Build.VERSION.SDK_INT >= 31 ? Shader.TileMode.DECAL : null;

    // -------------------------------------------------- attributs de couleur

    private static final String COLORMATRIX = "float m[25]";

    public static Object _gdiplus_colormatrixcreate() { return _gdiplus_colormatrixcreatescale(1, 1, 1, 1); }

    public static Object _gdiplus_colormatrixcreatescale(Object r, Object g, Object b) {
        return _gdiplus_colormatrixcreatescale(r, g, b, 1);
    }

    public static Object _gdiplus_colormatrixcreatescale(Object r, Object g, Object b, Object a) {
        Object t = Mem.dllstructcreate(COLORMATRIX);
        Object[] v = {r, g, b, a, 1};
        for (int i = 0; i < 5; i++) Mem.dllstructsetdata(t, 1, v[i], 6 * i + 1);
        ok();
        return t;
    }

    public static Object _gdiplus_imageattributescreate() {
        ok();
        return new Attr();
    }

    public static Object _gdiplus_imageattributesdispose(Object a) { return done(); }

    public static Object _gdiplus_imageattributessetcolormatrix(Object ao, Object type, Object enable, Object m) {
        if (!(ao instanceof Attr)) return fail(2);
        Attr a = (Attr) ao;
        a.matrix = null;
        a.filter = null;
        a.alpha = -1;
        if (!Rt.t(enable)) return done();
        long p = m instanceof Mem.Struct ? Rt.l(Mem.dllstructgetptr(m)) : Rt.l(m);
        ByteBuffer b = Mem.block(p).b;
        int o = Mem.off(p);
        // GDI+ : vecteur ligne x matrice[entrée][sortie] ; Android : une ligne par sortie, décalage sur 255.
        float[] v = new float[20];
        boolean onlyAlpha = true;
        for (int in = 0; in < 5; in++) {
            for (int out = 0; out < 4; out++) {
                float f = b.getFloat(o + 4 * (5 * in + out));
                v[out * 5 + in] = in == 4 ? f * 255 : f;
                if (!(in == 3 && out == 3) && f != (in == out ? 1 : 0)) onlyAlpha = false;
            }
        }
        a.matrix = v;
        if (onlyAlpha && v[18] >= 0 && v[18] <= 1) a.alpha = Math.round(v[18] * 255);
        else a.filter = new ColorMatrixColorFilter(v);
        return done();
    }

    // --------------------------------------------------- pinceaux et stylos

    public static Object _gdiplus_brushcreatesolid() { return _gdiplus_brushcreatesolid(0xFF000000); }

    public static Object _gdiplus_brushcreatesolid(Object argb) {
        ok();
        Solid s = new Solid();
        s.argb = (int) Rt.l(argb);
        return s;
    }

    public static Object _gdiplus_brushdispose(Object b) { return b instanceof Brush ? done() : fail(2); }

    public static Object _gdiplus_linebrushcreate(Object x1, Object y1, Object x2, Object y2, Object c1, Object c2, Object wrap) {
        ok();
        Shaded s = new Shaded();
        s.s = new LinearGradient((float) Rt.d(x1), (float) Rt.d(y1), (float) Rt.d(x2), (float) Rt.d(y2),
                (int) Rt.l(c1), (int) Rt.l(c2), Rt.i(wrap) == 0 ? Shader.TileMode.REPEAT : Shader.TileMode.MIRROR);
        return s;
    }

    public static Object _gdiplus_texturecreate(Object im) {
        ok();
        Img i = img(im);
        if (i == null) {
            fail(2);
            return Rt.b(0);
        }
        Shaded s = new Shaded();
        s.s = new BitmapShader(i.b.copy(Bitmap.Config.ARGB_8888, false), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        return s;
    }

    public static Object _gdiplus_pathbrushcreatefrompath(Object p) {
        ok();
        Shaded s = new Shaded();
        s.path = new Path(((PathH) p).p);
        return s;
    }

    public static Object _gdiplus_pathbrushsetcentercolor(Object b, Object argb) {
        ((Shaded) b).center = (int) Rt.l(argb);
        ((Shaded) b).s = null;
        return done();
    }

    public static Object _gdiplus_pathbrushsetsurroundcolor(Object b, Object argb) {
        ((Shaded) b).around = (int) Rt.l(argb);
        ((Shaded) b).s = null;
        return done();
    }

    public static Object _gdiplus_pathbrushsetfocusscales(Object b, Object x, Object y) {
        ((Shaded) b).focus = (float) Rt.d(x);
        ((Shaded) b).s = null;
        return done();
    }

    /** Dégradé d'une ellipse (seule forme employée par le jeu) : du centre vers le bord. */
    private static Shader pathShader(Shaded b) {
        RectF r = new RectF();
        b.path.computeBounds(r, true);
        float f = Math.max(0, Math.min(0.9999f, b.focus));
        android.graphics.RadialGradient g = new android.graphics.RadialGradient(0, 0, 1,
                new int[] {b.center, b.center, b.around}, new float[] {0, f, 1}, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setScale(r.width() / 2, r.height() / 2);
        m.postTranslate(r.centerX(), r.centerY());
        g.setLocalMatrix(m);
        return g;
    }

    public static Object _gdiplus_pencreate(Object argb, Object w) { return _gdiplus_pencreate(argb, w, 2); }

    public static Object _gdiplus_pencreate(Object argb, Object w, Object unit) {
        ok();
        Pen p = new Pen();
        p.argb = (int) Rt.l(argb);
        p.w = (float) Rt.d(w);
        return p;
    }

    public static Object _gdiplus_pendispose(Object p) { return p instanceof Pen ? done() : fail(2); }

    public static Object _gdiplus_pensetalignment(Object p, Object a) {
        ((Pen) p).inset = Rt.i(a) == 1;
        return done();
    }

    public static Object _gdiplus_pensetlinejoin(Object p, Object j) {
        int v = Rt.i(j);
        ((Pen) p).join = v == 1 ? Paint.Join.BEVEL : v == 2 ? Paint.Join.ROUND : Paint.Join.MITER;
        return done();
    }

    public static Object _gdiplus_pensetlinecap(Object p, Object start, Object end, Object dash) {
        int v = Rt.i(start);
        ((Pen) p).cap = v == 1 ? Paint.Cap.SQUARE : v == 2 ? Paint.Cap.ROUND : Paint.Cap.BUTT;
        return done();
    }

    // ----------------------------------------------------------------- formes

    private static Paint fill(Gfx g, Object brush) {
        Paint p = FILL;
        p.setAntiAlias(aa(g));
        p.setXfermode(g.comp == 1 ? SRC : null);
        ((Brush) brush).to(p);
        return p;
    }

    private static Paint line(Gfx g, Pen pen) {
        Paint p = LINE;
        p.setAntiAlias(aa(g));
        p.setXfermode(g.comp == 1 ? SRC : null);
        p.setColor(pen.argb);
        p.setStrokeWidth(pen.w);
        p.setStrokeJoin(pen.join);
        p.setStrokeCap(pen.cap);
        return p;
    }

    private static RectF rect(Object x, Object y, Object w, Object h) {
        float l = (float) Rt.d(x), t = (float) Rt.d(y);
        DST.set(l, t, l + (float) Rt.d(w), t + (float) Rt.d(h));
        return DST;
    }

    public static Object _gdiplus_graphicsfillrect(Object o, Object x, Object y, Object w, Object h, Object b) {
        Gfx g = gfx(o);
        if (g == null || !(b instanceof Brush)) return fail(2);
        rect(x, y, w, h);
        if (DST.right > DST.left && DST.bottom > DST.top) g.shapes().drawRect(DST, fill(g, b));
        return done();
    }

    public static Object _gdiplus_graphicsfillellipse(Object o, Object x, Object y, Object w, Object h, Object b) {
        Gfx g = gfx(o);
        if (g == null || !(b instanceof Brush)) return fail(2);
        g.shapes().drawOval(rect(x, y, w, h), fill(g, b));
        return done();
    }

    public static Object _gdiplus_graphicsfillpath(Object o, Object p, Object b) {
        Gfx g = gfx(o);
        if (g == null || !(b instanceof Brush) || !(p instanceof PathH)) return fail(2);
        g.shapes().drawPath(((PathH) p).p, fill(g, b));
        return done();
    }

    private static Path poly(Object points, boolean close) {
        Arr a = (Arr) points;
        int n = Rt.i(a.get(0, 0));
        Path p = new Path();
        p.setFillType(Path.FillType.EVEN_ODD);
        for (int i = 1; i <= n; i++) {
            float x = (float) Rt.d(a.get(i, 0)), y = (float) Rt.d(a.get(i, 1));
            if (i == 1) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        if (close) p.close();
        return p;
    }

    public static Object _gdiplus_graphicsfillpolygon(Object o, Object pts, Object b) {
        Gfx g = gfx(o);
        if (g == null || !(b instanceof Brush)) return fail(2);
        g.shapes().drawPath(poly(pts, true), fill(g, b));
        return done();
    }

    private static Object stroke(Gfx g, Path p, Pen pen) {
        Canvas c = g.shapes();
        if (pen.inset && pen.w > 1) {
            // Trait à l'intérieur : deux fois plus large, découpé par la forme.
            int n = c.save();
            c.clipPath(p);
            Paint q = line(g, pen);
            q.setStrokeWidth(pen.w * 2);
            c.drawPath(p, q);
            c.restoreToCount(n);
        } else c.drawPath(p, line(g, pen));
        return done();
    }

    public static Object _gdiplus_graphicsdrawpolygon(Object o, Object pts, Object pen) {
        Gfx g = gfx(o);
        if (g == null || !(pen instanceof Pen)) return fail(2);
        return stroke(g, poly(pts, true), (Pen) pen);
    }

    public static Object _gdiplus_graphicsdrawpath(Object o, Object p, Object pen) {
        Gfx g = gfx(o);
        if (g == null || !(pen instanceof Pen) || !(p instanceof PathH)) return fail(2);
        return stroke(g, ((PathH) p).p, (Pen) pen);
    }

    public static Object _gdiplus_graphicsdrawrect(Object o, Object x, Object y, Object w, Object h, Object pen) {
        Gfx g = gfx(o);
        if (g == null || !(pen instanceof Pen)) return fail(2);
        Path p = new Path();
        p.addRect(rect(x, y, w, h), Path.Direction.CW);
        return stroke(g, p, (Pen) pen);
    }

    public static Object _gdiplus_graphicsdrawellipse(Object o, Object x, Object y, Object w, Object h, Object pen) {
        Gfx g = gfx(o);
        if (g == null || !(pen instanceof Pen)) return fail(2);
        Path p = new Path();
        p.addOval(rect(x, y, w, h), Path.Direction.CW);
        return stroke(g, p, (Pen) pen);
    }

    public static Object _gdiplus_graphicsdrawline(Object o, Object x1, Object y1, Object x2, Object y2, Object pen) {
        Gfx g = gfx(o);
        if (g == null || !(pen instanceof Pen)) return fail(2);
        g.shapes().drawLine((float) Rt.d(x1), (float) Rt.d(y1), (float) Rt.d(x2), (float) Rt.d(y2), line(g, (Pen) pen));
        return done();
    }

    // ---------------------------------------------------------------- chemins

    public static Object _gdiplus_pathcreate() { return _gdiplus_pathcreate(0); }

    public static Object _gdiplus_pathcreate(Object mode) {
        ok();
        PathH p = new PathH();
        p.p.setFillType(Rt.i(mode) == 1 ? Path.FillType.WINDING : Path.FillType.EVEN_ODD);
        return p;
    }

    public static Object _gdiplus_pathdispose(Object p) { return p instanceof PathH ? done() : fail(2); }

    public static Object _gdiplus_pathaddpolygon(Object p, Object pts) {
        ((PathH) p).p.addPath(poly(pts, true));
        ((PathH) p).open = false;
        return done();
    }

    public static Object _gdiplus_pathaddrectangle(Object p, Object x, Object y, Object w, Object h) {
        ((PathH) p).p.addRect(rect(x, y, w, h), Path.Direction.CW);
        ((PathH) p).open = false;
        return done();
    }

    public static Object _gdiplus_pathaddellipse(Object p, Object x, Object y, Object w, Object h) {
        ((PathH) p).p.addOval(rect(x, y, w, h), Path.Direction.CW);
        ((PathH) p).open = false;
        return done();
    }

    public static Object _gdiplus_pathaddarc(Object po, Object x, Object y, Object w, Object h, Object start, Object sweep) {
        PathH p = (PathH) po;
        p.p.arcTo(rect(x, y, w, h), (float) Rt.d(start), (float) Rt.d(sweep), !p.open);
        p.open = true;
        return done();
    }

    public static Object _gdiplus_pathclosefigure(Object p) {
        ((PathH) p).p.close();
        ((PathH) p).open = false;
        return done();
    }

    public static Object _gdiplus_pathaddpath(Object p, Object q, Object connect) {
        ((PathH) p).p.addPath(((PathH) q).p);
        return done();
    }

    // ------------------------------------------------------------------- flou

    public static Object _gdiplus_effectcreateblur(Object radius, Object expand) {
        ok();
        Blur b = new Blur();
        b.radius = (float) Rt.d(radius);
        b.expand = Rt.t(expand);
        return b;
    }

    public static Object _gdiplus_effectdispose(Object e) { return done(); }

    public static Object _gdiplus_bitmapapplyeffectex(Object h, Object e) {
        Img i = img(h);
        if (i == null || !(e instanceof Blur)) return fail(2);
        gauss(i.b, ((Blur) e).radius);
        return done();
    }

    private static final int TWO_WAY_BLUR = 20;

    /**
     * Flou de GDI+, mesuré sur Windows : gaussien séparable d'écart-type rayon / 2, bords prolongés, chaque canal flouté tel
     * quel (la couleur d'un pixel à demi transparent n'est pas pondérée par son opacité). Sous 20 pixels de rayon, Windows
     * ne floute que dans le sens de la largeur (constaté sur Windows Server 2022 et 2025).
     */
    private static void gauss(Bitmap b, float radius) {
        int w = b.getWidth(), h = b.getHeight(), r = (int) Math.ceil(radius);
        if (r < 1) return;
        double sigma = radius / 2.0;
        float[] k = new float[2 * r + 1];
        float sum = 0;
        for (int i = -r; i <= r; i++) sum += k[i + r] = (float) Math.exp(-i * i / (2 * sigma * sigma));
        for (int i = 0; i < k.length; i++) k[i] /= sum;
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        int[] out = new int[w * h];
        float[] line = new float[Math.max(w, h) + 2 * r];
        float[] t = new float[w * h];
        for (int j = 0; j < 32; j += 8) {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) line[x + r] = px[y * w + x] >>> j & 255;
                ends(line, w, r);
                for (int x = 0; x < w; x++) t[y * w + x] = at(line, x, k);
            }
            if (radius < TWO_WAY_BLUR) {
                for (int i = 0; i < t.length; i++) out[i] |= Math.min(255, Math.round(t[i])) << j;
                continue;
            }
            for (int x = 0; x < w; x++) {
                for (int y = 0; y < h; y++) line[y + r] = t[y * w + x];
                ends(line, h, r);
                for (int y = 0; y < h; y++) out[y * w + x] |= Math.min(255, Math.round(at(line, y, k))) << j;
            }
        }
        b.setPixels(out, 0, w, 0, 0, w, h);
    }

    private static void ends(float[] line, int n, int r) {
        java.util.Arrays.fill(line, 0, r, line[r]);
        java.util.Arrays.fill(line, r + n, 2 * r + n, line[r + n - 1]);
    }

    private static float at(float[] line, int i, float[] k) {
        float f = 0;
        for (int j = 0; j < k.length; j++) f += line[i + j] * k[j];
        return f;
    }

    // -------------------------------------------------------------------- GDI

    /** Surface de la fenêtre : ce que le joueur voit (taille de la zone cliente). */
    static final Dc WINDOW = new Dc();

    /** Prévenu à chaque image envoyée à la fenêtre, sur le fil du jeu. */
    public interface Screen {
        void shown(Bitmap b);
    }

    public static Screen onScreen;

    /** Image affichée, ou null avant le premier dessin. */
    public static Bitmap screen() { return WINDOW.sel == null ? null : WINDOW.sel.b; }

    public static void resizeWindow(int w, int h) {
        if (WINDOW.sel == null || WINDOW.sel.w != w || WINDOW.sel.h != h) WINDOW.sel = create(Math.max(1, w), Math.max(1, h), true);
    }

    public static Object _winapi_getdc(Object hwnd) {
        ok();
        return WINDOW;
    }

    public static Object _winapi_releasedc(Object hwnd, Object dc) { return done(); }

    public static Object _winapi_createcompatibledc(Object dc) {
        ok();
        Dc d = new Dc();
        d.sel = create(1, 1, true);
        return d;
    }

    public static Object _winapi_deletedc(Object dc) { return done(); }

    private static Img dib(int w, int h) {
        Img i = create(w, Math.abs(h), true);
        i.bottomUp = h > 0;
        i.bits = Mem.wrap(ByteBuffer.allocate(0));
        i.bits.owner = i;
        return i;
    }

    public static Object _winapi_createdib(Object w, Object h) {
        ok();
        Img i = dib(Rt.i(w), Rt.i(h));
        Rt.ext = 0;
        return i;
    }

    public static Object _winapi_selectobject(Object dc, Object o) {
        ok();
        Object old = ((Dc) dc).sel;
        if (o instanceof Img) ((Dc) dc).sel = (Img) o;
        return old;
    }

    public static Object _winapi_deleteobject(Object o) { return done(); }

    public static Object _winapi_createsolidbrush(Object bgr) {
        int c = Rt.i(bgr);
        return _gdiplus_brushcreatesolid(0xFF000000 | (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255);
    }

    public static int _winapi_setstretchbltmode(Object dc, Object mode) {
        ok();
        return coloroncolor;
    }

    public static Object _winapi_bitblt(Object dst, Object x, Object y, Object w, Object h, Object src, Object sx, Object sy, Object rop) {
        return _winapi_stretchblt(dst, x, y, w, h, src, sx, sy, w, h, rop);
    }

    public static Object _winapi_stretchblt(Object dst, Object xo, Object yo, Object wo, Object ho, Object src,
            Object sxo, Object syo, Object swo, Object sho, Object ropo) {
        ok();
        if (!(dst instanceof Dc)) return fail(1);
        Img d = ((Dc) dst).sel;
        int x = Rt.i(xo), y = Rt.i(yo), w = Rt.i(wo), h = Rt.i(ho), rop = Rt.i(ropo);
        Canvas c = new Canvas(d.b);
        if (rop == BLACKNESS) {
            Paint p = new Paint();
            p.setColor(0xFF000000);
            c.drawRect(x, y, x + w, y + h, p);
            return done();
        }
        if (!(src instanceof Dc)) return fail(1);
        Img s = ((Dc) src).sel;
        int sx = Rt.i(sxo), sy = Rt.i(syo), sw = Rt.i(swo), sh = Rt.i(sho);
        Paint p = new Paint();
        p.setXfermode(rop == SRCCOPY_ROP ? SRC : null);
        // Réduction : moyenne des pixels ; agrandissement : pixels répétés.
        p.setFilterBitmap(sw > w || sh > h);
        android.graphics.Rect sr = new android.graphics.Rect(sx, sy, sx + sw, sy + sh);
        RectF dr = new RectF(x, y, x + w, y + h);
        if (rop == SRCCOPY_ROP) {
            c.drawBitmap(s.b, sr, dr, p);
            if (dst == WINDOW && onScreen != null) onScreen.shown(d.b);
            return done();
        }
        if (rop != SRCPAINT) throw new UnsupportedOperationException("Opération raster " + Integer.toHexString(rop));
        Img t = create(w, h, true);
        p.setXfermode(SRC);
        new Canvas(t.b).drawBitmap(s.b, sr, new RectF(0, 0, w, h), p);
        int[] a = new int[w * h], b = new int[w * h];
        t.b.getPixels(a, 0, w, 0, 0, w, h);
        d.b.getPixels(b, 0, w, x, y, w, h);
        for (int i = 0; i < a.length; i++) b[i] |= a[i];
        d.b.setPixels(b, 0, w, x, y, w, h);
        return done();
    }

    private static final int SRCCOPY_ROP = srccopy;

    // ----------------------------------------- appels directs (DllCall) et code

    private static Object zero() { return Rt.b(0); }

    private static ByteBuffer mem(Object p) { return Mem.block(Rt.l(p)).b; }

    private static int[] ints(Bitmap b, int x, int y, int w, int h) {
        int[] v = new int[w * h];
        b.getPixels(v, 0, w, x, y, w, h);
        return v;
    }

    /** Addition ou soustraction saturée d'une image sur une autre (couche des particules). */
    private static Object blend(Object[] a, boolean add) {
        long pd = Rt.l(a[0]), ps = Rt.l(a[1]);
        int rows = Rt.i(a[2]), bytes = Rt.i(a[3]) + 15 & ~15, ds = Rt.i(a[4]), ss = Rt.i(a[5]);
        if (rows <= 0 || bytes <= 0) return zero();
        Mem.Block db = Mem.block(pd), sb = Mem.block(ps);
        int od = Mem.off(pd), os = Mem.off(ps);
        if (db.owner == null && sb.owner == null) {
            for (int y = 0; y < rows; y++) {
                for (int i = 0; i < bytes; i++) {
                    int p = od + y * ds + i, u = db.b.get(p) & 255, v = sb.b.get(os + y * ss + i) & 255;
                    if (!add && (i & 3) == 3) v = 0;
                    db.b.put(p, (byte) (add ? Math.min(255, u + v) : Math.max(0, u - v)));
                }
            }
            return zero();
        }
        Img d = (Img) db.owner, s = (Img) sb.owner;
        int w = bytes / 4;
        int dx = od % (d.w * 4) / 4, dy = od / (d.w * 4), sx = os % (s.w * 4) / 4, sy = os / (s.w * 4);
        if (d.bottomUp) dy = d.h - 1 - dy;
        if (add) {
            Paint p = new Paint();
            p.setXfermode(ADD);
            new Canvas(d.b).drawBitmap(s.b, new android.graphics.Rect(sx, sy, sx + w, sy + rows), new RectF(dx, dy, dx + w, dy + rows), p);
            return zero();
        }
        int[] u = ints(d.b, dx, dy, w, rows), v = ints(s.b, sx, sy, w, rows);
        for (int i = 0; i < u.length; i++) {
            int q = v[i] & 0xFFFFFF;
            if (q == 0) continue;
            int c = u[i];
            u[i] = c & 0xFF000000 | Math.max(0, (c >> 16 & 255) - (q >> 16)) << 16
                    | Math.max(0, (c >> 8 & 255) - (q >> 8 & 255)) << 8 | Math.max(0, (c & 255) - (q & 255));
        }
        d.b.setPixels(u, 0, w, dx, dy, w, rows);
        return zero();
    }

    private static Object glow(Object[] a) {
        ByteBuffer p = mem(a[0]);
        int o = Mem.off(Rt.l(a[0]));
        long src = p.getLong(o), dst = p.getLong(o + 0x14), kern = p.getLong(o + 0x34);
        if (src == 0 || dst == 0 || kern == 0) return zero();
        int ss = p.getInt(o + 8), sw = p.getInt(o + 0xC), sh = p.getInt(o + 0x10), ds = p.getInt(o + 0x1C), dw = p.getInt(o + 0x20),
                dh = p.getInt(o + 0x24), pad = p.getInt(o + 0x28), n = p.getInt(o + 0x2C), min = p.getInt(o + 0x30);
        ByteBuffer s = Mem.block(src).b, d = Mem.block(dst).b, k = Mem.block(kern).b;
        int so = Mem.off(src), dOut = Mem.off(dst), ko = Mem.off(kern);
        int[] kx = new int[n], ky = new int[n], kc = new int[n];
        for (int i = 0; i < n; i++) {
            kx[i] = k.getShort(ko + 8 * i);
            ky[i] = k.getShort(ko + 8 * i + 2);
            kc[i] = k.getInt(ko + 8 * i + 4);
        }
        for (int y = 0; y < sh; y++) {
            for (int x = 0; x < sw; x++) {
                if ((s.get(so + y * ss + 4 * x + 3) & 255) < min) continue;
                for (int i = 0; i < n; i++) {
                    int tx = x + kx[i] + pad, ty = y + ky[i] + pad;
                    if (tx < 0 || ty < 0 || tx >= dw || ty >= dh) continue;
                    int q = dOut + ty * ds + 4 * tx;
                    if ((d.get(q + 3) & 255) < kc[i] >>> 24) d.putInt(q, kc[i]);
                }
            }
        }
        return Rt.b(1);
    }

    private static Object gray(Object[] a) {
        ByteBuffer p = mem(a[0]);
        int o = Mem.off(Rt.l(a[0]));
        long src = p.getLong(o), dst = p.getLong(o + 0xC);
        int ss = p.getInt(o + 8), ds = p.getInt(o + 0x14), w = p.getInt(o + 0x18), h = p.getInt(o + 0x1C);
        ByteBuffer s = Mem.block(src).b, d = Mem.block(dst).b;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = s.getInt(Mem.off(src) + y * ss + 4 * x);
                int v = 77 * (c >> 16 & 255) + 150 * (c >> 8 & 255) + 29 * (c & 255) >> 8;
                d.putInt(Mem.off(dst) + y * ds + 4 * x, c >>> 24 == 0 ? 0 : c & 0xFF000000 | v * 0x10101);
            }
        }
        return Rt.b(1);
    }

    private static Object mask(Object[] a) {
        long pw = Rt.l(a[0]), pm = Rt.l(a[1]);
        int n = Rt.i(a[2]), ch = 3 - Rt.i(a[3]), w = Mem.off(pw) + 3, m = Mem.off(pm) + ch;
        ByteBuffer bw = Mem.block(pw).b, bm = Mem.block(pm).b;
        for (int i = 0; i < n; i++) bw.put(w + 4 * i, (byte) ((bw.get(w + 4 * i) & 255) * (bm.get(m + 4 * i) & 255) / 255));
        return zero();
    }

    private static Object memset(Object[] a) {
        long p = Rt.l(a[0]);
        Mem.Block k = Mem.block(p);
        int o = Mem.off(p), n = (int) Rt.l(a[1]);
        if (k.owner instanceof Img) {
            ((Img) k.owner).b.eraseColor(0xFF000000);
            return zero();
        }
        if (k.b.hasArray()) java.util.Arrays.fill(k.b.array(), o, o + n, (byte) 0);
        else for (int i = 0; i < n; i++) k.b.put(o + i, (byte) 0);
        return zero();
    }

    private static Object code(String what, Object[] a) {
        switch (what) {
            case "add": return blend(a, true);
            case "sub": return blend(a, false);
            case "glow": return glow(a);
            case "gray": return gray(a);
            case "mask": return mask(a);
            default: return memset(a);
        }
    }

    private static void dll(String name, Mem.Native f) { Mem.DLL.put(name.toLowerCase(), f); }

    private static Object status(Object r) { return Rt.b(Rt.t(r) ? 0 : 1); }

    /** Points « float » en mémoire. */
    private static Path points(Object ptr, int n, boolean close) {
        long p = Rt.l(ptr);
        ByteBuffer b = Mem.block(p).b;
        int o = Mem.off(p);
        Path r = new Path();
        r.setFillType(Path.FillType.EVEN_ODD);
        for (int i = 0; i < n; i++) {
            float x = b.getFloat(o + 8 * i), y = b.getFloat(o + 8 * i + 4);
            if (i == 0) r.moveTo(x, y);
            else r.lineTo(x, y);
        }
        if (close) r.close();
        return r;
    }

    /** À appeler avant le programme traduit. */
    public static void install() {
        String[][] codes = {
            {"71:c124129e82b49427", "add"}, {"84:2b76f9ca5f525f34", "sub"}, {"13:7b795932267c3ec4", "memset"},
            {"347:f25e2882aac083dd", "glow"}, {"218:4b370df450ceb635", "gray"}, {"377:24b864d327411f66", "mask"},
        };
        for (String[] c : codes) Mem.CODE.put(c[0], a -> code(c[1], a));
        dll("GdiFlush", a -> Rt.b(1));
        dll("GdipFlush", a -> Rt.b(0));
        dll("SelectObject", a -> _winapi_selectobject(a[0], a[1]));
        dll("DeleteObject", a -> Rt.b(1));
        dll("DeleteDC", a -> Rt.b(1));
        dll("SetStretchBltMode", a -> Rt.b(coloroncolor));
        dll("SetBrushOrgEx", a -> Rt.b(1));
        dll("CreateCompatibleDC", a -> _winapi_createcompatibledc(a[0]));
        dll("CreateDIBSection", a -> {
            Object t = a[1];
            Img i = dib(Rt.i(Mem.dllstructgetdata(t, "biWidth")), Rt.i(Mem.dllstructgetdata(t, "biHeight")));
            a[3] = Mem.ptr(i.bits, 0);
            return i;
        });
        dll("StretchBlt", a -> _winapi_stretchblt(a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7], a[8], a[9], a[10]));
        dll("BitBlt", a -> _winapi_bitblt(a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7], a[8]));
        dll("GetObjectW", a -> {
            if (!(a[0] instanceof Img)) return zero();
            Img i = (Img) a[0];
            Object t = a[2];
            Object[][] v = {{"bmWidth", i.w}, {"bmHeight", i.h}, {"bmWidthBytes", i.w * 4}, {"bmPlanes", 1}, {"bmBitsPixel", 32},
                {"bmBits", Mem.ptr(i.bits, 0)}, {"biWidth", i.w}, {"biHeight", i.bottomUp ? i.h : -i.h}, {"biBitCount", 32}};
            for (Object[] f : v) Mem.dllstructsetdata(t, f[0], f[1]);
            Rt.err = 0;
            return Rt.b(Mem.dllstructgetsize(t));
        });
        dll("GdipSetSolidFillColor", a -> {
            ((Solid) a[0]).argb = (int) Rt.l(a[1]);
            return zero();
        });
        dll("GdipSetPenColor", a -> {
            ((Pen) a[0]).argb = (int) Rt.l(a[1]);
            return zero();
        });
        dll("GdipSetPenWidth", a -> {
            ((Pen) a[0]).w = (float) Rt.d(a[1]);
            return zero();
        });
        dll("GdipScaleWorldTransform", a -> status(_gdiplus_graphicsscaletransform(a[0], a[1], a[2])));
        dll("GdipFillRectangle", a -> status(_gdiplus_graphicsfillrect(a[0], a[2], a[3], a[4], a[5], a[1])));
        dll("GdipFillEllipse", a -> status(_gdiplus_graphicsfillellipse(a[0], a[2], a[3], a[4], a[5], a[1])));
        dll("GdipDrawEllipse", a -> status(_gdiplus_graphicsdrawellipse(a[0], a[2], a[3], a[4], a[5], a[1])));
        dll("GdipFillPolygon", a -> {
            Gfx g = gfx(a[0]);
            g.shapes().drawPath(points(a[2], Rt.i(a[3]), true), fill(g, a[1]));
            return zero();
        });
        dll("GdipDrawLines", a -> {
            Gfx g = gfx(a[0]);
            g.shapes().drawPath(points(a[2], Rt.i(a[3]), false), line(g, (Pen) a[1]));
            return zero();
        });
        dll("GdipFillRectanglesI", a -> {
            Gfx g = gfx(a[0]);
            long p = Rt.l(a[2] instanceof Mem.Struct ? Mem.dllstructgetptr(a[2]) : a[2]);
            ByteBuffer b = Mem.block(p).b;
            int o = Mem.off(p);
            Paint q = fill(g, a[1]);
            Canvas c = g.shapes();
            for (int i = 0; i < Rt.i(a[3]); i++, o += 16) {
                int x = b.getInt(o), y = b.getInt(o + 4);
                c.drawRect(x, y, x + b.getInt(o + 8), y + b.getInt(o + 12), q);
            }
            return zero();
        });
        dll("GdipResetTextureTransform", a -> texture(a[0], m -> m.reset()));
        dll("GdipTranslateTextureTransform", a -> texture(a[0], m -> {
            float x = (float) Rt.d(a[1]), y = (float) Rt.d(a[2]);
            if (Rt.i(a[3]) == APPEND) m.postTranslate(x, y);
            else m.preTranslate(x, y);
        }));
        dll("GdipScaleTextureTransform", a -> texture(a[0], m -> {
            float x = (float) Rt.d(a[1]), y = (float) Rt.d(a[2]);
            if (Rt.i(a[3]) == APPEND) m.postScale(x, y);
            else m.preScale(x, y);
        }));
        dll("FillRect", a -> {
            Img i = ((Dc) a[0]).sel;
            Object t = a[1];
            Paint p = new Paint();
            ((Brush) a[2]).to(p);
            new Canvas(i.b).drawRect(Rt.i(Mem.dllstructgetdata(t, 1)), Rt.i(Mem.dllstructgetdata(t, 2)),
                    Rt.i(Mem.dllstructgetdata(t, 3)), Rt.i(Mem.dllstructgetdata(t, 4)), p);
            return Rt.b(1);
        });
        Txt.install();
    }

    /** Ordre des transformations : la nouvelle après les précédentes. */
    private static final int APPEND = 1;

    private interface MatrixOp {
        void on(Matrix m);
    }

    private static Object texture(Object b, MatrixOp op) {
        Shader s = ((Shaded) b).s;
        Matrix m = new Matrix();
        s.getLocalMatrix(m);
        op.on(m);
        s.setLocalMatrix(m);
        return zero();
    }
}
