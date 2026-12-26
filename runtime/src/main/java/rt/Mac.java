package rt;

import java.util.Calendar;

/** Macros d'AutoIt (@CRLF, @ScriptDir...). Le nom Java est celui de la macro en minuscules. */
public final class Mac {
    private Mac() { }

    /** Dossier du programme (src/ dans le dépôt d'origine), au format Windows (Fs.windows). */
    public static String scriptDir = ".";
    public static String tempDir = Fs.windows(new java.io.File(System.getProperty("java.io.tmpdir")));
    public static String appDataDir = tempDir;

    public static String crlf() { return "\r\n"; }

    public static String lf() { return "\n"; }

    public static String cr() { return "\r"; }

    public static String tab() { return "\t"; }

    public static String scriptdir() { return scriptDir; }

    public static String tempdir() { return tempDir; }

    public static String localappdatadir() { return appDataDir; }

    public static String systemdir() { return "/system"; }

    public static String comspec() { return ""; }

    public static String autoitexe() { return ""; }

    public static String autoitversion() { return "3.3.18.0"; }

    public static int autoitpid() { return 1; }

    public static int autoitx64() { return 1; }

    /** 1 : jeu installé (données dans appDataDir) ; 0 : dossiers du dépôt d'origine. */
    public static int isCompiled = 1;

    public static int compiled() { return isCompiled; }

    public static String oslang() { return "040C"; }

    public static String osversion() { return "ANDROID"; }

    public static String osbuild() { return "0"; }

    public static String osarch() { return "ARM64"; }

    public static int desktopwidth() { return 1920; }

    public static int desktopheight() { return 1080; }

    private static String two(int field) { return String.format("%02d", Bi.now().get(field)); }

    public static String year() { return two(Calendar.YEAR); }

    public static String mon() { return String.format("%02d", Bi.now().get(Calendar.MONTH) + 1); }

    public static String mday() { return two(Calendar.DAY_OF_MONTH); }

    public static String hour() { return two(Calendar.HOUR_OF_DAY); }

    public static String min() { return two(Calendar.MINUTE); }

    public static String sec() { return two(Calendar.SECOND); }

    public static String msec() { return String.format("%03d", Bi.now().get(Calendar.MILLISECOND)); }

    public static int sw_hide() { return 0; }

    public static int sw_show() { return 5; }

    public static int sw_enable() { return 64; }

    public static int sw_disable() { return 65; }

    public static int sw_restore() { return 9; }

    public static int sw_maximize() { return 3; }
}
