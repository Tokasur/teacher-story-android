package rt;

/**
 * Fonctions du jeu remplacées volontairement (liste dans ECARTS.md). Le traducteur appelle celles-ci à la place
 * des fonctions du même nom du jeu.
 */
public final class Ov {
    private Ov() { }

    /** Le formulaire de bug envoie des rapports dans le dépôt de TommyDDR : rien ne doit y partir depuis Android. */
    public static Object bugreportui_open() {
        Rt.err = 0;
        Rt.ext = 0;
        return Rt.b(0);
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
        if (Ui.host != null && Rt.t(Rt.call("EcranAndroid_Hat"))) return Rt.b(1);
        return Rt.call("ChezSoi_HandleClick", x, y);
    }

    /** Les textes qui parlent de la touche C disent où toucher. */
    public static Object l10n_init(Object locale) {
        Object loaded = Rt.call("L10n_Init", locale);
        if (Ui.host != null) Rt.call("EcranAndroid_Texts");
        Rt.err = 0;
        Rt.ext = 0;
        return loaded;
    }
}
