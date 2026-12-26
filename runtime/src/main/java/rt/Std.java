package rt;

/** Constantes des fichiers #include standard d'AutoIt employées par le jeu. */
public final class Std {
    private Std() { }

    // SQLite.au3
    public static final int sqlite_ok = 0;
    public static final int sqlite_error = 1;
    // Crypt.au3
    public static final int calg_sha_256 = 0x800C;
    // StringConstants.au3
    public static final int str_nocount = 2;

    /** Arguments de la ligne de commande : le premier élément est leur nombre. */
    public static Object cmdline = new Arr(new Object[] {0});
}
