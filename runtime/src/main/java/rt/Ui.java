package rt;

import java.util.HashMap;

/**
 * Fenêtre du jeu et petites fonctions d'interface de Windows.
 *
 * <p>Il n'y a qu'une fenêtre. Sa taille vient de l'hôte ({@link #screenW}, {@link #screenH}) ; le jeu peut
 * la changer avec WinMove, dans ces limites.
 */
public final class Ui {
    private Ui() { }

    /** Ce que l'hôte fournit : souris et surface. */
    public interface Host {
        /** Position dans la zone cliente et boutons : {x, y, gauche, droit}. */
        int[] cursor();

        /** La zone cliente a changé de taille. */
        void resized(int w, int h);

        /** Bouton « Zoom » du jeu : l'hôte agrandit lui-même la zone de jeu. */
        void enlarge();

        /** Touches enfoncées, en codes de Windows, prises dans {@link #KEYS} ; les autres sont ignorées. */
        default int[] keys() { return NONE; }

        /** Manette en main, ou null. Lue plusieurs fois par image : elle ne change pas pendant une image. */
        default Pad pad() { return null; }

        /** Faux si l'écran ne montre pas ce point de l'image du jeu : la manette n'y va pas. */
        default boolean visible(int x, int y) { return true; }
    }

    /** Touches du jeu publié : Retour arrière, Maj, Échap, C (chapeau), D (images par seconde), Q (qualité). */
    static final int[] KEYS = {0x08, 0x10, 0x1B, 0x43, 0x44, 0x51};
    private static final int[] NONE = {};

    /** État d'une manette, avec les noms de boutons de Xbox. Sticks de -1 à 1, vers la droite et vers le bas ; gâchettes de 0 à 1. */
    public static final class Pad {
        public static final int UP = 0x0001, DOWN = 0x0002, LEFT = 0x0004, RIGHT = 0x0008, START = 0x0010;
        public static final int LB = 0x0100, RB = 0x0200, A = 0x1000, B = 0x2000, X = 0x4000, Y = 0x8000;
        static final int SONY = 0x054C;
        /** Boutons d'une manette PlayStation dans l'ordre de Windows, à partir de 1 : carré, croix, rond, triangle, L1, R1, puis L2, R2, Share, Options. Share sert à l'application. */
        private static final int[] SONY_ORDER = {X, A, B, Y, LB, RB, 0, 0, 0, START};

        public int buttons;
        public float leftX;
        public float leftY;
        public float rightX;
        public float rightY;
        public float leftTrigger;
        public float rightTrigger;
        /** Identifiants USB du fabricant et du modèle : le jeu montre les icônes de la bonne manette. */
        public int vendor;
        public int product;

        boolean sony() { return vendor == SONY; }

        private int sonyButtons() {
            int r = (leftTrigger > 0.12f ? 0x40 : 0) | (rightTrigger > 0.12f ? 0x80 : 0);
            for (int i = 0; i < SONY_ORDER.length; i++) if ((buttons & SONY_ORDER[i]) != 0) r |= 1 << i;
            return r;
        }

        /** Croix en centièmes de degré depuis le haut, dans le sens des aiguilles d'une montre ; 65535 au repos. */
        private int angle() {
            int x = ((buttons & RIGHT) != 0 ? 1 : 0) - ((buttons & LEFT) != 0 ? 1 : 0);
            int y = ((buttons & DOWN) != 0 ? 1 : 0) - ((buttons & UP) != 0 ? 1 : 0);
            return x == 0 && y == 0 ? 0xFFFF : (int) Math.round(Math.toDegrees(Math.atan2(x, -y)) + 360) % 360 * 100;
        }
    }

    /** Comme sur Windows, une manette PlayStation est lue par winmm et toutes les autres par XInput. */
    private static Pad pad(boolean sony) {
        Pad p = host == null ? null : host.pad();
        return p != null && p.sony() == sony ? p : null;
    }

    private static Object xinput(Object[] a) {
        Pad p = Rt.i(a[0]) == 0 ? pad(false) : null;
        if (p == null) return Rt.b(1167);
        Object s = a[1];
        Mem.dllstructsetdata(s, "buttons", Rt.b(p.buttons));
        Mem.dllstructsetdata(s, "lt", Rt.b(Math.round(255 * p.leftTrigger)));
        Mem.dllstructsetdata(s, "rt", Rt.b(Math.round(255 * p.rightTrigger)));
        Mem.dllstructsetdata(s, "lx", Rt.b(Math.round(32767 * p.leftX)));
        Mem.dllstructsetdata(s, "ly", Rt.b(Math.round(-32767 * p.leftY)));
        Mem.dllstructsetdata(s, "rx", Rt.b(Math.round(32767 * p.rightX)));
        Mem.dllstructsetdata(s, "ry", Rt.b(Math.round(-32767 * p.rightY)));
        return Rt.b(0);
    }

    private static Object winmm(Object[] a) {
        Pad p = Rt.i(a[0]) == 0 ? pad(true) : null;
        if (p == null) return Rt.b(165);
        Object s = a[1];
        Mem.dllstructsetdata(s, "x", axis(p.leftX));
        Mem.dllstructsetdata(s, "y", axis(p.leftY));
        Mem.dllstructsetdata(s, "z", axis(p.rightX));
        Mem.dllstructsetdata(s, "r", axis(p.rightY));
        Mem.dllstructsetdata(s, "buttons", Rt.b(p.sonyButtons()));
        Mem.dllstructsetdata(s, "pov", Rt.b(p.angle()));
        return Rt.b(0);
    }

    private static Object axis(float v) { return Rt.b(Math.round(65535 * (v + 1) / 2)); }

    /** Seuls les identifiants : le jeu prend de 0 à 65535 pour les axes sans bornes. */
    private static Object winmmCaps(Object[] a) {
        Pad p = Rt.i(a[0]) == 0 ? pad(true) : null;
        if (p == null) return Rt.b(165);
        Mem.dllstructsetdata(a[1], "mid", Rt.b(p.vendor));
        Mem.dllstructsetdata(a[1], "pid", Rt.b(p.product));
        return Rt.b(0);
    }

    public static Host host;
    public static int screenW = 1920;
    public static int screenH = 1080;
    /** Zone de travail, sans la barre des tâches. */
    public static int workH = 1032;
    /** Bordures de la fenêtre de Windows. */
    public static int frameW = 16;
    public static int frameH = 39;

    public static final int gui_event_close = -3;
    public static final String gui_rundefmsg = "GUI_RUNDEFMSG";
    public static final int gui_checked = 1;
    public static final int gui_unchecked = 4;
    public static final int gui_enable = 64;
    public static final int gui_disable = 128;
    public static final int gui_focus = 256;
    public static final int gui_bkcolor_transparent = -2;
    public static final int gui_ss_default_gui = 0x94CA0000;
    public static final int ws_sizebox = 0x00040000;
    public static final int ws_maximizebox = 0x00010000;
    public static final int ws_vscroll = 0x00200000;
    public static final int wm_size = 5;
    public static final int wm_move = 3;
    public static final int wm_erasebkgnd = 0x14;
    public static final int wm_getminmaxinfo = 0x24;
    public static final int wm_mousewheel = 0x20A;
    public static final int stm_setimage = 0x172;
    public static final int image_bitmap = 0;
    public static final int es_multiline = 4;
    public static final int es_wantreturn = 4096;
    public static final int es_autovscroll = 64;
    public static final int bs_defpushbutton = 1;
    public static final int mcid_hand = 0;
    public static final int mcid_arrow = 2;
    public static final int mcid_none = 16;

    private static final Hnd WINDOW = new Hnd();
    private static final HashMap<Integer, Object> HANDLERS = new HashMap<>();
    private static int x;
    private static int y;
    private static int w;
    private static int h;

    private static Object ok(Object r) {
        Rt.err = 0;
        Rt.ext = 0;
        return r;
    }

    public static Object guicreate(Object title, Object cw, Object ch, Object left, Object top, Object style) {
        w = Rt.i(cw) + frameW;
        h = Rt.i(ch) + frameH;
        x = left instanceof Kw ? (screenW - w) / 2 : Rt.i(left);
        y = top instanceof Kw ? (screenH - h) / 2 : Rt.i(top);
        if (host != null) host.resized(w - frameW, h - frameH);
        return ok(WINDOW);
    }

    public static int guidelete(Object win) {
        ok(null);
        return 1;
    }

    /** Envoie un message à la fenêtre, comme Windows. */
    public static void send(int msg, Object wp, Object lp) {
        Object f = HANDLERS.get(msg);
        if (f != null) Rt.call(f, WINDOW, msg, wp, lp);
    }

    public static int guiregistermsg(Object msg, Object f) {
        HANDLERS.put(Rt.i(msg), f);
        ok(null);
        return 1;
    }

    public static Object winmove(Object win, Object text, Object nx, Object ny, Object nw, Object nh) {
        x = Rt.i(nx);
        y = Rt.i(ny);
        int ow = w, oh = h;
        w = Rt.i(nw);
        h = Rt.i(nh);
        if (host != null && (ow != w || oh != h)) host.resized(w - frameW, h - frameH);
        send(wm_move, 0, 0);
        if (ow != w || oh != h) send(wm_size, 0, 0);
        return ok(WINDOW);
    }

    public static Object wingetpos(Object win) { return ok(new Arr(new Object[] {x, y, w, h})); }

    public static Object wingetclientsize(Object win) { return ok(new Arr(new Object[] {w - frameW, h - frameH})); }

    /** Existe, visible, active. */
    public static int wingetstate(Object win) {
        ok(null);
        return 1 | 2 | 4 | 8;
    }

    public static Object winsetstate(Object win, Object text, Object s) { return ok(WINDOW); }

    public static Object winactivate(Object win) { return ok(WINDOW); }

    public static Object winsettitle(Object win, Object text, Object title) { return ok(WINDOW); }

    public static Object winlist(Object title) {
        Arr r = new Arr(1, 2);
        r.set(0, 0, 0);
        return ok(r);
    }

    public static int guisetstate(Object s, Object win) {
        if (Rt.i(s) == 5) {
            send(wm_size, 0, 0);
            send(wm_move, 0, 0);
        }
        ok(null);
        return 1;
    }

    public static int guisetbkcolor(Object c, Object win) {
        ok(null);
        return 1;
    }

    public static int guisetonevent(Object id, Object f, Object win) {
        ok(null);
        return 1;
    }

    public static int guisetcursor(Object c, Object o, Object win) {
        ok(null);
        return 1;
    }

    public static Object guigetcursorinfo(Object win) {
        int[] c = host == null ? new int[4] : host.cursor();
        return ok(new Arr(new Object[] {c[0], c[1], c[2], c[3], 0}));
    }

    public static Object _winapi_getforegroundwindow() { return ok(WINDOW); }

    public static int ishwnd(Object o) {
        ok(null);
        return o == WINDOW ? 1 : 0;
    }

    /** Message de démarrage : journalisé, réponse « Oui » jamais supposée. */
    public static int msgbox(Object flag, Object title, Object text) {
        System.err.println("[MsgBox] " + Rt.s(title) + " : " + Rt.s(text));
        ok(null);
        return 1;
    }

    /** Faux pour rejouer une partie sans attendre : l'horloge du jeu est alors simulée. */
    public static boolean realSleep = true;

    /** Attente en unités de 100 ns, négative quand elle est relative (NtDelayExecution). */
    private static Object delay(Object t) {
        long at = Mem.address(t);
        long d = -Mem.block(at).b.getLong(Mem.off(at));
        if (realSleep && d > 0) java.util.concurrent.locks.LockSupport.parkNanos(d * 100);
        return Rt.b(0);
    }

    private static Object pointer(Object[] a) {
        int[] c = host == null ? new int[2] : host.cursor();
        Mem.dllstructsetdata(a[0], 1, c[0]);
        Mem.dllstructsetdata(a[0], 2, c[1]);
        return Rt.b(1);
    }

    /** À appeler avant de lancer le jeu : enregistre les fonctions de fenêtre appelées par DllCall. */
    public static void install() {
        Mem.DLL.put("ntdelayexecution", a -> delay(a[1]));
        Mem.DLL.put("zwdelayexecution", a -> delay(a[1]));
        Mem.DLL.put("getcursorpos", Ui::pointer);
        Mem.DLL.put("screentoclient", a -> Rt.b(1));
        Mem.DLL.put("peekmessagew", a -> Rt.b(0));
        Mem.DLL.put("monitorfromwindow", a -> WINDOW);
        Mem.DLL.put("monitorfromrect", a -> WINDOW);
        Mem.DLL.put("getmonitorinfow", a -> {
            int[] r = {0, 0, screenW, workH};
            for (int i = 0; i < 4; i++) {
                Mem.dllstructsetdata(a[1], "rcWork", r[i], i + 1);
                Mem.dllstructsetdata(a[1], "rcMonitor", i == 3 ? screenH : r[i], i + 1);
            }
            return Rt.b(1);
        });
        Mem.DLL.put("setwindowplacement", a -> Rt.b(0));
        Mem.DLL.put("getwindowplacement", a -> Rt.b(0));
        // Les boutons de la souris en font partie : le billet de retard n'attend que cet état.
        Mem.DLL.put("getkeyboardstate", a -> {
            for (int k : KEYS) Mem.dllstructsetdata(a[0], Rt.b(1), Rt.b(0), Rt.b(k + 1));
            if (host != null) for (int k : host.keys()) {
                if (java.util.Arrays.binarySearch(KEYS, k) >= 0) Mem.dllstructsetdata(a[0], Rt.b(1), Rt.b(0x80), Rt.b(k + 1));
            }
            int[] c = host == null ? new int[4] : host.cursor();
            Mem.dllstructsetdata(a[0], Rt.b(1), Rt.b(c[2] != 0 ? 0x80 : 0), Rt.b(2));
            Mem.dllstructsetdata(a[0], Rt.b(1), Rt.b(c[3] != 0 ? 0x80 : 0), Rt.b(3));
            return Rt.b(1);
        });
        Mem.DLL.put("xinputgetstate", Ui::xinput);
        Mem.DLL.put("joygetnumdevs", a -> Rt.b(pad(true) == null ? 0 : 1));
        Mem.DLL.put("joygetposex", Ui::winmm);
        Mem.DLL.put("joygetdevcapsw", Ui::winmmCaps);
        Mem.DLL.put("timebeginperiod", a -> Rt.b(0));
        Mem.DLL.put("timeendperiod", a -> Rt.b(0));
        Snd.install();
    }
}
