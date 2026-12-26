package rt;

/** Erreur fatale qu'AutoIt aurait affichée dans une boîte de dialogue. */
public class AuError extends RuntimeException {
    public AuError(String m) { super(m); }

    /** Instruction Exit. */
    public static final class Exit extends RuntimeException {
        public final int code;

        public Exit(int code) {
            super("Exit " + code, null, false, false);
            this.code = code;
        }
    }
}
