package fr.tokasur.teacherstory;

import java.util.ArrayDeque;
import rt.Rt;

/**
 * Le doigt, ou une souris branchée au téléphone, est la souris du jeu. Le jeu lit la souris une fois par image : chaque changement (arrivée, appui, relâchement)
 * dure donc au moins une image, même pour un toucher très bref.
 */
final class Touch {
    private Touch() { }

    private static final int MOVE = 0;
    private static final int LEFT = 1;
    private static final int RIGHT = 2;
    private static final int RELEASE = 3;

    private static final ArrayDeque<int[]> EVENTS = new ArrayDeque<>();
    private static int x;
    private static int y;
    private static int left;
    private static int right;
    private static int scroll;
    private static int wheel;
    private static Runnable back;

    /** La souris passe à cet endroit de l'image du jeu. */
    static synchronized void move(int px, int py) {
        if (!EVENTS.isEmpty() && EVENTS.peekLast()[2] == MOVE) EVENTS.pollLast();
        EVENTS.add(new int[] {px, py, MOVE});
    }

    static synchronized void click(int px, int py, boolean rightButton) {
        move(px, py);
        EVENTS.add(new int[] {px, py, rightButton ? RIGHT : LEFT});
        EVENTS.add(new int[] {px, py, RELEASE});
    }

    /** Fait défiler la page de ce nombre de pixels du jeu. */
    static synchronized void scroll(int pixels) { scroll += pixels; }

    /** Molette d'une souris : vers le haut si positif. */
    static synchronized void wheel(int notches) { wheel += notches; }

    /** Bouton Retour d'Android ; nothing est appelé si le jeu n'avait rien à fermer. */
    static synchronized void back(Runnable nothing) { back = nothing; }

    /** Une fois par image, sur le fil du jeu. */
    static void step() {
        int pixels, notches;
        Runnable nothing;
        synchronized (Touch.class) {
            pixels = scroll;
            scroll = 0;
            notches = wheel;
            wheel = 0;
            nothing = back;
            back = null;
            int[] e = EVENTS.poll();
            if (e != null) {
                x = e[0];
                y = e[1];
                if (e[2] != MOVE) {
                    left = e[2] == LEFT ? 1 : 0;
                    right = e[2] == RIGHT ? 1 : 0;
                }
            }
        }
        if (pixels != 0) Rt.call("EcranAndroid_Scroll", Rt.b(pixels));
        if (notches != 0) Rt.call("EcranAndroid_Wheel", Rt.b(notches));
        if (nothing != null && !Rt.t(Rt.call("EcranAndroid_Back"))) nothing.run();
    }

    static synchronized int[] cursor() { return new int[] {x, y, left, right}; }
}
