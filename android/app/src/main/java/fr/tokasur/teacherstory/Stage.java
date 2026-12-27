package fr.tokasur.teacherstory;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import java.util.ArrayList;

/**
 * Mise en page de l'écran, et ce qui se trouve sous le doigt.
 *
 * <p>Écran agrandi : la zone de jeu prend toute la hauteur ; à côté, la colonne de gauche et les boutons du jeu, découpés
 * dans la même image. Écran complet : l'image entière, qu'on grossit avec deux doigts. Les écrans sans zone de jeu
 * (missions, bilan, forums…) sont toujours montrés en entier.
 */
final class Stage {
    /** Bande minimale à côté de la zone de jeu, et colonne des ronds du menu, en parts de la hauteur de l'écran. */
    private static final float MIN_STRIP = 0.22f;
    private static final float ICONS = 0.11f;
    /** Au-delà de cette part de la hauteur, la caméra est une encoche. */
    private static final float TALL = 0.25f;
    /** Au-delà de cet écart au milieu, en part de la hauteur, la caméra est dans un coin. */
    private static final float CORNER = 0.15f;
    private static final String MENU = "Menu";
    private static final String WHOLE = "Écran complet";
    private static final float MAX_ZOOM = 4;
    private static final int BUTTON = 0xFF0B4F5E;
    private static final int LIGHT = 0xFFE0E0E0;
    /** Jaune du cadre que le jeu dessine autour de la sélection de la manette. */
    private static final int FOCUS = 0xFFFFD35B;

    /** Un morceau de l'image du jeu, sa place à l'écran, et la surface qui réagit au doigt. */
    static final class Part {
        final Rect src;
        final RectF dst;
        final RectF touch;

        Part(Rect src, RectF dst, RectF touch) {
            this.src = src;
            this.dst = dst;
            this.touch = touch;
        }

        int x(float ex) { return clamp(src.left + (ex - dst.left) * src.width() / dst.width(), src.left, src.right); }

        int y(float ey) { return clamp(src.top + (ey - dst.top) * src.height() / dst.height(), src.top, src.bottom); }

        private static int clamp(float v, int from, int to) { return Math.max(from, Math.min(to - 1, (int) Math.floor(v))); }
    }

    enum Action { MENU, ENLARGE, WHOLE }

    /** Bouton de l'application, hors du jeu. */
    static final class Button {
        final String text;
        final RectF place;
        final Action action;

        Button(String text, RectF place, Action action) {
            this.text = text;
            this.place = place;
            this.action = action;
        }
    }

    private final Pixels pixels = new Pixels();
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint frame = new Paint();
    private final float dp;
    private final ArrayList<Part> parts = new ArrayList<>();
    private final ArrayList<Button> buttons = new ArrayList<>();
    /** Trou de la caméra contre un petit côté de l'écran, élargi jusqu'au bord ; vide s'il n'y en a pas. */
    final Rect camera = new Rect();

    /** Choix du joueur ; sans effet sur les écrans sans zone de jeu. */
    boolean enlarged;
    /** Écran agrandi sur la dernière image dessinée. */
    boolean split;
    /** La page affichée défile en hauteur. */
    boolean scrolls;
    /** Zone de jeu dans l'image du jeu ; vide sur les écrans sans zone de jeu. */
    private final Rect game = new Rect();
    /** Écran complet : agrandissement choisi, et déplacement depuis le centre en pixels de l'écran. */
    float zoom = 1;
    float panX;
    float panY;
    /** Écran complet : pixels de l'écran par pixel du jeu. */
    float scale = 1;

    Stage(float dp) {
        this.dp = dp;
        text.setColor(LIGHT);
    }

    /** Dessine une image du jeu sur un écran de cette taille. */
    void draw(Canvas c, Game.Frame f, int w, int h) {
        clear();
        pixels.image(f.image);
        boolean s = enlarged && f.zones.game;
        if (s != split) zoom = 1;
        split = s;
        scrolls = !split && f.zones.scrolls;
        if (f.zones.game) game.set(f.zones.view());
        else game.setEmpty();
        if (split) {
            // Le fond de la page du jeu, pris au coin d'un rond du menu.
            Rect r = f.zones.icon(0);
            boolean in = r.left >= 0 && r.top >= 0 && r.left < f.image.getWidth() && r.top < f.image.getHeight();
            c.drawColor(in ? f.image.getPixel(r.left, r.top) | 0xFF000000 : 0xFF000000);
            drawSplit(c, f.zones, w, h);
        }
        else drawWhole(c, f, w, h);
        for (Button b : buttons) {
            fill.setColor(BUTTON);
            c.drawRoundRect(b.place, 6 * dp, 6 * dp, fill);
            text.setTextSize(12 * dp);
            float tw = text.measureText(b.text), room = b.place.width() - 6 * dp;
            if (tw > room) text.setTextSize(12 * dp * room / tw);
            text.setTextAlign(Paint.Align.CENTER);
            c.drawText(b.text, b.place.centerX(), b.place.centerY() - (text.ascent() + text.descent()) / 2, text);
            text.setTextAlign(Paint.Align.LEFT);
        }
    }

    private void drawSplit(Canvas c, Zones z, int w, int h) {
        float m = 6 * dp;
        Rect view = z.view();
        float s = Math.min(h / (float) view.height(), (w - MIN_STRIP * h) / view.width());
        float gw = view.width() * s, gh = view.height() * s;
        // La bande va du côté de la caméra : la zone de jeu n'est jamais cachée.
        boolean right = camera.left > 0;
        float strip = w - gw, gx = right ? 0 : strip, sx = right ? gw : 0;
        part(c, view, new RectF(gx, (h - gh) / 2, gx + gw, (h + gh) / 2), null);

        // À hauteur de la caméra, une rangée de boutons à côté d'elle ; au-dessus et au-dessous, toute la largeur sert.
        // Une encoche trop haute pour cela, ou une caméra dans un coin, garde sa largeur pour elle sur toute la hauteur.
        float bh = 38 * dp, iw = ICONS * h, up = (h - bh) / 2 - m, low = (h + bh) / 2 + m, beside = iw;
        if (camera.height() > h * TALL || !camera.isEmpty() && Math.abs(camera.exactCenterY() - h / 2f) > h * CORNER) iw = beside = Math.max(iw, camera.width());
        else if (!camera.isEmpty()) {
            up = Math.min(camera.top, camera.exactCenterY() - bh / 2 - m);
            low = Math.max(camera.bottom, camera.exactCenterY() + bh / 2 + m);
            beside = Math.max(iw, camera.width());
        }

        // Les ronds du menu contre le bord, deux au-dessus et deux au-dessous.
        float ix = right ? w - iw : 0;
        for (int i = 0; i < 4; i++) {
            float sh = i < 2 ? up / 2 : (h - low) / 2, sy = i < 2 ? i * sh : low + (i - 2) * sh;
            Rect icon = z.icon(i);
            float k = Math.min((iw - m) / icon.width(), (sh - m) / icon.height());
            float hw = icon.width() * k / 2, hh = icon.height() * k / 2, cx = ix + iw / 2, cy = sy + sh / 2;
            RectF place = new RectF(cx - hw, cy - hh, cx + hw, cy + hh);
            part(c, icon, place, new RectF(ix, sy, ix + iw, sy + sh));
            focus(c, z, icon, place);
        }

        // Les boutons de l'application, larges selon leur texte.
        float bx = right ? sx + m : beside + m, bw = strip - beside - 3 * m, by = (up + low - bh) / 2;
        text.setTextSize(12 * dp);
        float menu = text.measureText(MENU) + 2 * m, whole = text.measureText(WHOLE) + 2 * m;
        menu = bw * menu / (menu + whole);
        button(MENU, bx, by, menu, bh, Action.MENU);
        button(WHOLE, bx + menu + m, by, bw - menu, bh, Action.WHOLE);

        // Musique, Sons et Aide au-dessus d'eux.
        float px = right ? sx + m : iw + m / 2, pw = strip - iw - 1.5f * m;
        int sum = 0, high = 0;
        for (int i = 0; i < 3; i++) {
            sum += z.button(i).width();
            high = Math.max(high, z.button(i).height());
        }
        float top = up;
        if (sum > 0) {
            float k = Math.min((pw - 2 * m) / sum, bh / high), x = px + (pw - 2 * m - sum * k) / 2;
            top -= high * k + 2 * m;
            for (int i = 0; i < 3; i++) {
                Rect b = z.button(i);
                float ww = b.width() * k, y = top + m + (high - b.height()) * k / 2;
                RectF place = new RectF(x, y, x + ww, y + b.height() * k);
                part(c, b, place, new RectF(x - m / 2, top, x + ww + m / 2, up));
                focus(c, z, b, place);
                x += ww + m;
            }
        }

        // Le niveau et les objectifs en haut, la classe et les notes en bas, à la même échelle.
        Rect goals = z.goals(), pupils = z.pupils();
        text.setTextSize(10 * dp);
        float line = text.getFontSpacing() + m / 2;
        if (goals.isEmpty()) return;
        float k = Math.min(pw / goals.width(), top / goals.height());
        if (!pupils.isEmpty()) k = Math.min(k, (h - low - line) / pupils.height());
        float cx = px + (pw - goals.width() * k) / 2;
        part(c, goals, new RectF(cx, 0, cx + goals.width() * k, goals.height() * k), null);
        part(c, pupils, new RectF(cx, low, cx + pupils.width() * k, low + pupils.height() * k), null);
        text.setColor(BUTTON);
        c.drawText(Game.meter.now().replace("\n", ", "), px, h - m / 2 - text.descent(), text);
        text.setColor(LIGHT);
    }

    private void drawWhole(Canvas c, Game.Frame f, int w, int h) {
        int bw = f.image.getWidth(), bh = f.image.getHeight();
        scale = Math.min(w / (float) bw, h / (float) bh);
        float band = (w - bw * scale) / 2;
        scale *= zoom;
        float mx = Math.max(0, bw * scale - w) / 2, my = Math.max(0, bh * scale - h) / 2;
        panX = Math.max(-mx, Math.min(mx, panX));
        panY = Math.max(-my, Math.min(my, panY));
        float x = (w - bw * scale) / 2 + panX, y = (h - bh * scale) / 2 + panY;
        part(c, new Rect(0, 0, bw, bh), new RectF(x, y, x + bw * scale, y + bh * scale), null);

        // Dans la bande libre s'il y en a une, sinon par-dessus le coin.
        float m = 6 * dp, wide = Math.max(band - 2 * m, 64 * dp), high = 38 * dp, by = h - m - high;
        button(MENU, m, by, wide, high, Action.MENU);
        if (f.zones.game) button("Agrandir", m, by -= high + m, wide, high, Action.ENLARGE);
        if (zoom > 1) return;
        text.setTextSize(10 * dp);
        lines(c, Game.meter.now(), m, by - m - text.getFontSpacing());
    }

    private void part(Canvas c, Rect src, RectF dst, RectF touch) {
        if (src.isEmpty() || dst.isEmpty()) return;
        pixels.draw(c, src, dst);
        parts.add(new Part(src, dst, touch == null ? dst : touch));
    }

    /** Les boutons du jeu sont découpés au plus juste : le cadre de la sélection, autour d'eux, est à redessiner. */
    private void focus(Canvas c, Zones z, Rect src, RectF dst) {
        if (z.focus.isEmpty() || !src.contains(z.focus.centerX(), z.focus.centerY())) return;
        frame.setColor(FOCUS);
        frame.setStyle(Paint.Style.STROKE);
        frame.setStrokeWidth(2 * dp);
        c.drawRect(dst.left - dp, dst.top - dp, dst.right + dp, dst.bottom + dp, frame);
    }

    private void button(String s, float x, float y, float w, float h, Action action) {
        buttons.add(new Button(s, new RectF(x, y, x + w, y + h), action));
    }

    private void lines(Canvas c, String s, float x, float y) {
        for (String l : s.split("\n")) {
            c.drawText(l, x, y, text);
            y += text.getFontSpacing();
            if (y > c.getHeight()) return;
        }
    }

    void clear() {
        parts.clear();
        buttons.clear();
    }

    /** Un texte seul, à la place du jeu. */
    void message(Canvas c, String s) {
        clear();
        text.setTextSize(12 * dp);
        lines(c, s, 48 * dp, 32 * dp);
    }

    /** Grossit l'écran complet ; le point (fromX, fromY) de l'écran arrive en (toX, toY), qui reste sous les doigts. */
    void pinch(float factor, float fromX, float fromY, float toX, float toY, int w, int h) {
        float z = Math.max(1, Math.min(MAX_ZOOM, zoom * factor)), k = z / zoom, cx = w / 2f, cy = h / 2f;
        panX = toX - cx - (fromX - cx - panX) * k;
        panY = toY - cy - (fromY - cy - panY) * k;
        zoom = z;
    }

    Part part(float x, float y) {
        for (Part p : parts) if (p.touch.contains(x, y)) return p;
        return null;
    }

    /** Vrai si ce point de l'image du jeu est dans la zone de jeu. */
    boolean inGame(int x, int y) { return game.contains(x, y); }

    Button button(float x, float y) {
        for (Button b : buttons) if (b.place.contains(x, y)) return b;
        return null;
    }
}
