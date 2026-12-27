package rt;

/**
 * Fonctions du jeu remplacées volontairement (liste dans ECARTS.md). Le traducteur appelle celles-ci à la place
 * des fonctions du même nom du jeu.
 */
public final class Ov {
    private Ov() { }

    /** Le jeu est traduit pour l'application, et non pour ses tests ou pour une comparaison avec Windows. */
    private static boolean app() {
        return Rt.has("EcranAndroid_Zones");
    }

    /**
     * Pas de bouton « Signaler un bug » sur Android (voir android/jeu/SansRapport.au3). Le jeu retire 8 pixels à la
     * valeur rendue pour placer le bouton « Zoom » : il prend la place libre, à la même distance de « Musique ».
     */
    public static Object renderoutgameui_drawreportbugbutton(Object graphics, Object right, Object y, Object height) {
        if (!app()) return Rt.call("RenderOutGameUi_DrawReportBugButton", graphics, right, y, height);
        Rt.err = 0;
        Rt.ext = 0;
        return Rt.add(right, Rt.b(8));
    }

    /** La fenêtre « Aide » ne parle plus du signalement de bug : c'est la dernière ligne du clavier. */
    public static Object controlshelprules_getkeyboardrows() {
        Object rows = Rt.call("ControlsHelpRules_GetKeyboardRows");
        return app() ? Rt.call("EcranAndroid_NoBugRow", rows) : rows;
    }

    /** La fenêtre « Aide » a trois pages, choisies par des onglets : tactile, manette, clavier et souris. */
    public static Object controlshelp_open() {
        if (app()) Rt.call("EcranAndroid_HelpOpen");
        return Rt.call("ControlsHelp_Open");
    }

    public static Object controlshelp_getpanelbitmap(Object width, Object height) {
        return Rt.call(app() ? "EcranAndroid_HelpPanel" : "ControlsHelp_GetPanelBitmap", width, height);
    }

    public static Object controlshelp_handleclick(Object inGameView, Object x, Object y) {
        Object tab = app() && Rt.t(inGameView) ? Rt.call("EcranAndroid_HelpTabAt", x, y) : Rt.b(-1);
        if (Rt.i(tab) < 0) return Rt.call("ControlsHelp_HandleClick", inGameView, x, y);
        Rt.call("EcranAndroid_HelpSetPage", tab);
        return Rt.b(true);
    }

    public static Object __padtargets_addcontrolshelp() {
        Object r = Rt.call("__PadTargets_AddControlsHelp");
        if (app()) Rt.call("EcranAndroid_HelpTargets");
        return r;
    }

    public static Object padfocus_stepsubpage(Object delta) {
        return Rt.call(app() && Rt.t(Rt.call("ControlsHelp_IsOpen")) ? "EcranAndroid_HelpStep" : "PadFocus_StepSubPage", delta);
    }

    /** La manette ne va que sur ce que l'écran montre : l'écran agrandi laisse de côté une partie de la page. */
    public static Object padtargets_add(Object key, Object x, Object y, Object w, Object h) {
        return shown(x, y, w, h) ? Rt.call("PadTargets_Add", key, x, y, w, h) : Rt.b(false);
    }

    public static Object padtargets_add(Object key, Object x, Object y, Object w, Object h, Object clickX, Object clickY) {
        return shown(x, y, w, h) ? Rt.call("PadTargets_Add", key, x, y, w, h, clickX, clickY) : Rt.b(false);
    }

    private static boolean shown(Object x, Object y, Object w, Object h) {
        return Ui.host == null || Ui.host.visible(Rt.i(x) + Rt.i(w) / 2, Rt.i(y) + Rt.i(h) / 2);
    }

    /**
     * Le jeu n'enregistre la fiche de James qu'à quelques moments et à la fermeture de la fenêtre. Android peut couper
     * l'application avant : il reste une classe sans James, et le jeu plante au chargement suivant. Ici, une sauvegarde
     * sans James reçoit tout de suite sa fiche de départ, puis elle est relue si une classe l'attendait.
     */
    public static Object save_loadgame() {
        Object loaded = Rt.call("Save_LoadGame");
        if (!Rt.t(loaded) && !Rt.t(Rt.call("Save_LoadTeacherState"))) {
            Rt.call("Save_SaveTeacherState");
            if (Rt.t(Rt.call("Save_LoadClassroomState"))) loaded = Rt.call("Save_LoadGame");
        }
        Rt.err = 0;
        Rt.ext = 0;
        return loaded;
    }

    /**
     * Le zoom du jeu grossit la fenêtre par 2 ou 3, ce qu'un écran de téléphone ne loge pas. L'hôte agrandit lui-même la
     * zone de jeu à la taille de l'écran : le jeu reste en taille 1.
     */
    public static Object windowzoom_setzoom(Object zoom) {
        if (Ui.host == null) return Rt.call("WindowZoom_SetZoom", zoom);
        Ui.host.enlarge();
        Rt.err = 0;
        Rt.ext = 0;
        return Rt.b(0);
    }

    /** Une partie quittée avec le zoom du jeu reprend en taille 1, pour la même raison. */
    public static Object windowzoom_init() {
        if (Ui.host != null && !Rt.eq(Rt.call("Save_GetSetting", "window_zoom", Rt.b(1)), Rt.b(1))) {
            Rt.call("Save_SetSetting", "window_zoom", Rt.b(1));
        }
        return Rt.call("WindowZoom_Init");
    }

    /** Pas de touche C sur un téléphone : dans « Chez soi », toucher un chapeau le met ou l'enlève. */
    public static Object chezsoi_handleclick(Object x, Object y) {
        if (app() && Rt.t(Rt.call("EcranAndroid_Hat"))) return Rt.b(1);
        return Rt.call("ChezSoi_HandleClick", x, y);
    }

    /**
     * L'horloge de la salle des profs et de la maison : à taille égale, les chiffres de Quatorze Segments sont 8 % plus
     * grands que ceux de DS-Digital, et sortiraient de l'écran de l'horloge. Tailles 30 et 20 dans le jeu.
     */
    public static Object render_ensureroomchronotextcache(Object time, Object width, Object height, Object main, Object small) {
        return app() ? Rt.call("Render_EnsureRoomChronoTextCache", time, width, height, Rt.b(28), Rt.b(18))
                : Rt.call("Render_EnsureRoomChronoTextCache", time, width, height, main, small);
    }

    /** Les textes qui parlent de la touche C disent où toucher ; ceux de l'aide tactile s'ajoutent. */
    public static Object l10n_init(Object locale) {
        Object loaded = Rt.call("L10n_Init", locale);
        if (app()) Rt.call("EcranAndroid_Texts");
        Rt.err = 0;
        Rt.ext = 0;
        return loaded;
    }
}
