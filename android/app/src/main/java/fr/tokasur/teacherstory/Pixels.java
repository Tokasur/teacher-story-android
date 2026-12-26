package fr.tokasur.teacherstory;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.util.Log;

/** Agrandit des morceaux de l'image du jeu sans la rendre floue : seuls les bords entre deux pixels sont adoucis. */
final class Pixels {
    /** p : position dans l'image du jeu ; s : agrandissement. */
    private static final String SHARP = "uniform shader img; uniform float s;"
            + "half4 main(float2 p) { float2 q = p - 0.5; float2 i = floor(q);"
            + "float2 f = clamp((q - i - 0.5) * s + 0.5, 0.0, 1.0); return img.eval(i + f + 0.5); }";

    private final Paint smooth = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint sharp = new Paint(Paint.FILTER_BITMAP_FLAG);
    private RuntimeShader shader;
    private Bitmap image;

    Pixels() {
        if (Build.VERSION.SDK_INT < 33) return;
        try {
            shader = new RuntimeShader(SHARP);
        } catch (IllegalArgumentException e) {
            Log.w("TeacherStory", "Agrandissement net indisponible", e);
        }
    }

    void image(Bitmap b) {
        image = b;
        // À refaire à chaque image : le contenu de la précédente resterait sinon sur la carte graphique.
        if (shader != null && Build.VERSION.SDK_INT >= 33) {
            BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            s.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
            shader.setInputShader("img", s);
        }
    }

    void draw(Canvas c, Rect src, RectF dst) {
        float s = dst.width() / src.width();
        if (shader == null || Build.VERSION.SDK_INT < 33 || !c.isHardwareAccelerated() || s <= 1) {
            c.drawBitmap(image, src, dst, smooth);
            return;
        }
        shader.setFloatUniform("s", s);
        sharp.setShader(shader);
        c.save();
        c.translate(dst.left, dst.top);
        c.scale(s, dst.height() / src.height());
        c.translate(-src.left, -src.top);
        c.drawRect(src, sharp);
        c.restore();
    }
}
