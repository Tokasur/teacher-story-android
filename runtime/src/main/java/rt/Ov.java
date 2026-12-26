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
}
