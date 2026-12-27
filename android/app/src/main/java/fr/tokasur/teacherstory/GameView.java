package fr.tokasur.teacherstory;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Build;
import android.util.Log;
import android.view.DisplayCutout;
import android.view.HapticFeedbackConstants;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;

/** Montre le jeu et lui transmet le doigt. */
final class GameView extends View {
    private final Menu menu;
    private final Stage stage;
    private final SharedPreferences settings;
    private final ScaleGestureDetector pinch;
    private final float slop;

    private Stage.Part part;
    private Stage.Button button;
    private float downX;
    private float downY;
    private float lastX;
    private float lastY;
    private float scrollRest;
    private float wheelRest;
    /** Le geste ne finira pas par un clic : le doigt a bougé, est resté posé, ou un second doigt est arrivé. */
    private boolean spent;
    private boolean moved;
    private final Runnable hold = this::held;

    GameView(Context c, Menu menu) {
        super(c);
        this.menu = menu;
        stage = new Stage(getResources().getDisplayMetrics().density);
        settings = c.getSharedPreferences("ecran", Context.MODE_PRIVATE);
        stage.enlarged = Game.enlarged = settings.getBoolean("agrandi", true);
        slop = 1.5f * ViewConfiguration.get(c).getScaledTouchSlop();
        pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            private float fx;
            private float fy;

            @Override public boolean onScaleBegin(ScaleGestureDetector d) {
                fx = d.getFocusX();
                fy = d.getFocusY();
                return !stage.split;
            }

            @Override public boolean onScale(ScaleGestureDetector d) {
                stage.pinch(d.getScaleFactor(), fx, fy, d.getFocusX(), d.getFocusY(), getWidth(), getHeight());
                fx = d.getFocusX();
                fy = d.getFocusY();
                invalidate();
                return true;
            }
        });
        pinch.setQuickScaleEnabled(false);
        setBackgroundColor(0xFF000000);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Game.redraw = this::postInvalidateOnAnimation;
        Game.enlarge = () -> post(() -> enlarge(true));
    }

    @Override protected void onDetachedFromWindow() {
        Game.redraw = null;
        Game.enlarge = null;
        super.onDetachedFromWindow();
    }

    @Override public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        stage.camera.setEmpty();
        DisplayCutout d = Build.VERSION.SDK_INT >= 28 ? insets.getDisplayCutout() : null;
        if (d != null && Build.VERSION.SDK_INT >= 28) {
            for (Rect r : d.getBoundingRects()) {
                if (d.getSafeInsetLeft() > 0 && r.left < getWidth() / 2) stage.camera.set(0, r.top, d.getSafeInsetLeft(), r.bottom);
                if (d.getSafeInsetRight() > 0 && r.right > getWidth() / 2) {
                    stage.camera.set(getWidth() - d.getSafeInsetRight(), r.top, getWidth(), r.bottom);
                }
            }
        }
        invalidate();
        return super.onApplyWindowInsets(insets);
    }

    private void enlarge(boolean on) {
        stage.enlarged = Game.enlarged = on;
        settings.edit().putBoolean("agrandi", on).apply();
        stage.zoom = 1;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        String m = Game.message;
        Game.Frame f = m == null ? Game.frame() : null;
        if (f == null || f.image == null) stage.message(c, m == null ? "" : m);
        else stage.draw(c, f, getWidth(), getHeight());
    }

    /** Bouton « Menu », ou Select d'une manette. */
    void openMenu() {
        if (Game.crashed) menu.open(() -> share(Game.message + "\n" + Journal.report(getContext())));
        else menu.open(this::report);
    }

    private void report() { share(Game.meter.report(getWidth(), getHeight()) + Journal.report(getContext())); }

    private void act(Stage.Action a) {
        if (a == Stage.Action.MENU) openMenu();
        else enlarge(a == Stage.Action.ENLARGE);
    }

    private void share(String s) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s);
        getContext().startActivity(Intent.createChooser(i, "Envoyer"));
    }

    /**
     * Toucher : clic, quand le doigt se lève. Doigt posé sur la zone de jeu : l'infobulle s'affiche comme sous la souris,
     * puis clic droit (fiche d'un élève, abandon d'une action) ; ailleurs, un appui long reste un clic. Doigt qui glisse : la page défile, ou l'image grossie se déplace.
     */
    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        float ex = e.getX(), ey = e.getY();
        if (Game.crashed) {
            if (a == MotionEvent.ACTION_UP) openMenu();
            return true;
        }
        pinch.onTouchEvent(e);
        switch (a) {
            case MotionEvent.ACTION_DOWN:
                down(ex, ey);
                if (e.isFromSource(InputDevice.SOURCE_MOUSE)) {
                    removeCallbacks(hold);
                    if (part != null && e.isButtonPressed(MotionEvent.BUTTON_SECONDARY)) {
                        spent = true;
                        click(true);
                    }
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                spent = true;
                removeCallbacks(hold);
                break;
            case MotionEvent.ACTION_MOVE:
                if (e.getPointerCount() == 1) move(ex, ey);
                break;
            case MotionEvent.ACTION_POINTER_UP:
                // Le doigt qui reste ne doit pas faire sauter l'image.
                int stays = e.getActionIndex() == 0 ? 1 : 0;
                lastX = e.getX(stays);
                lastY = e.getY(stays);
                break;
            case MotionEvent.ACTION_UP:
                removeCallbacks(hold);
                if (button != null && button.place.contains(ex, ey)) act(button.action);
                else if (part != null && !spent) click(false);
                break;
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(hold);
                break;
            default:
                break;
        }
        return true;
    }

    /** Une souris branchée au téléphone : ce qu'elle survole, puis sa molette. */
    @Override public boolean onHoverEvent(MotionEvent e) {
        Stage.Part p = stage.part(e.getX(), e.getY());
        if (p != null) Touch.move(p.x(e.getX()), p.y(e.getY()));
        return true;
    }

    @Override public boolean onGenericMotionEvent(MotionEvent e) {
        if (e.getActionMasked() != MotionEvent.ACTION_SCROLL) return super.onGenericMotionEvent(e);
        wheelRest += e.getAxisValue(MotionEvent.AXIS_VSCROLL);
        int n = (int) wheelRest;
        wheelRest -= n;
        Touch.wheel(n);
        return true;
    }

    private void down(float ex, float ey) {
        downX = lastX = ex;
        downY = lastY = ey;
        spent = moved = false;
        scrollRest = 0;
        button = stage.button(ex, ey);
        part = button == null ? stage.part(ex, ey) : null;
        if (part == null) return;
        Touch.move(part.x(ex), part.y(ey));
        if (stage.inGame(part.x(ex), part.y(ey))) postDelayed(hold, ViewConfiguration.getLongPressTimeout());
    }

    private void click(boolean rightButton) {
        int x = part.x(downX), y = part.y(downY);
        Log.i("TeacherStory", (rightButton ? "Doigt posé " : "Toucher ") + x + ", " + y);
        Touch.click(x, y, rightButton);
    }

    private void move(float ex, float ey) {
        if (part == null) return;
        if (!moved && Math.hypot(ex - downX, ey - downY) < slop) return;
        moved = spent = true;
        removeCallbacks(hold);
        float dx = ex - lastX, dy = ey - lastY;
        lastX = ex;
        lastY = ey;
        if (stage.scrolls) {
            scrollRest -= dy / stage.scale;
            int n = (int) scrollRest;
            scrollRest -= n;
            Touch.scroll(n);
            dy = 0;
        }
        if (!stage.split && stage.zoom > 1) {
            stage.panX += dx;
            stage.panY += dy;
            invalidate();
        } else if (!stage.scrolls) {
            Touch.move(part.x(ex), part.y(ey));
        }
    }

    private void held() {
        spent = true;
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        click(true);
    }
}
