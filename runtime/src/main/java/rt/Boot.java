package rt;

import java.util.function.IntConsumer;

/** Lance un programme traduit et rend son code de sortie. */
public final class Boot {
    private Boot() { }

    /** Fin du programme ; l'application Android décide elle-même quand arrêter son processus. */
    public static IntConsumer exit = System::exit;

    public static void run(String[] args, Runnable program) {
        int code = 0;
        try {
            program.run();
        } catch (AuError.Exit e) {
            code = e.code;
        }
        System.out.flush();
        exit.accept(code);
    }
}
