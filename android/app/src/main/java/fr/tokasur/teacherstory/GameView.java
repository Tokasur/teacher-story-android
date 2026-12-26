package fr.tokasur.teacherstory;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Montre l'image du jeu, centrée, et transmet le doigt. Les bandes libres portent les mesures de vitesse. */
final class GameView extends View {
    private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF place = new RectF();
    private final RectF send = new RectF();
    private final float dp;
    private float scale = 1;
    private boolean sending;

    GameView(Context c) {
        super(c);
        dp = getResources().getDisplayMetrics().density;
        text.setColor(0xFFE0E0E0);
        text.setTextSize(12 * dp);
        setBackgroundColor(0xFF000000);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Game.redraw = this::postInvalidateOnAnimation;
    }

    @Override protected void onDetachedFromWindow() {
        Game.redraw = null;
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas c) {
        String m = Game.message;
        Bitmap b = m == null ? Game.frame() : null;
        if (b == null) {
            lines(c, m == null ? "" : m, 24 * dp, 32 * dp);
            return;
        }
        scale = Math.min(getWidth() / (float) b.getWidth(), getHeight() / (float) b.getHeight());
        float w = b.getWidth() * scale, h = b.getHeight() * scale;
        place.set((getWidth() - w) / 2, (getHeight() - h) / 2, (getWidth() + w) / 2, (getHeight() + h) / 2);
        c.drawBitmap(b, null, place, image);
        String now = Game.meter.now();
        if (now.isEmpty()) return;
        // Dans la bande de gauche s'il y en a une, sinon par-dessus le coin.
        float x = 6 * dp, y = getHeight() - 60 * dp;
        lines(c, now + "\nEnvoyer", x, y);
        send.set(0, y - 20 * dp, Math.max(place.left, 64 * dp), getHeight());
    }

    private void lines(Canvas c, String s, float x, float y) {
        for (String l : s.split("\n")) {
            c.drawText(l, x, y, text);
            y += text.getFontSpacing();
            if (y > getHeight()) return;
        }
    }

    private void share(String s) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s);
        getContext().startActivity(Intent.createChooser(i, "Envoyer"));
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        float ex = e.getX(), ey = e.getY();
        if (Game.crashed) {
            if (a == MotionEvent.ACTION_UP) share(Game.message + "\n" + Journal.report(getContext()));
            return true;
        }
        if (a == MotionEvent.ACTION_DOWN) sending = send.contains(ex, ey);
        if (sending) {
            if (a == MotionEvent.ACTION_UP && send.contains(ex, ey)) share(Game.meter.report(getWidth(), getHeight()) + Journal.report(getContext()));
            return true;
        }
        int press = a == MotionEvent.ACTION_DOWN ? 1 : a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL ? 0 : -1;
        Game.Touch.add(Math.round((ex - place.left) / scale), Math.round((ey - place.top) / scale), press);
        return true;
    }
}
