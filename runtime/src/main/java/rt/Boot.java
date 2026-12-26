package rt;

/** Lance un programme traduit et rend son code de sortie. */
public final class Boot {
    private Boot() { }

    public static void run(String[] args, Runnable program) {
        int code = 0;
        try {
            program.run();
        } catch (AuError.Exit e) {
            code = e.code;
        }
        System.out.flush();
        System.exit(code);
    }
}
