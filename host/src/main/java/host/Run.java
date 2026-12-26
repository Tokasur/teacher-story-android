package host;

import rt.JdbcSqlite;
import rt.Mac;
import rt.Sql;

/** Lance un programme traduit sur ordinateur : Run classe dossierDuScript. */
public final class Run {
    public static void main(String[] a) throws Exception {
        Sql.engine = new JdbcSqlite();
        Mac.scriptDir = rt.Fs.windows(new java.io.File(a[1]));
        Mac.isCompiled = 0;
        Class.forName(a[0]).getMethod("main", String[].class).invoke(null, (Object) new String[0]);
    }
}
