package rt;

/** Objet du système vu par le jeu comme un identifiant (image, pinceau, fenêtre...). */
public class Hnd extends Ptr {
    private static long next = 0x10000;

    public Hnd() { super(next += 16); }
}
