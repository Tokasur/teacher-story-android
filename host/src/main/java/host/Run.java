package host;

import rt.Mac;
import rt.Sql;

/** Lance un programme traduit sur ordinateur : Run classe dossierDuScript. */
public final class Run {
    public static void main(String[] a) throws Exception {
        Sql.engine = new JdbcSqlite();
        Mac.scriptDir = new java.io.File(a[1]).getAbsolutePath();
        Class.forName(a[0]).getMethod("main", String[].class).invoke(null, (Object) new String[0]);
    }
}
