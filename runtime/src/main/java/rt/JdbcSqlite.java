package rt;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

/** SQLite par sqlite-jdbc : la même version sur ordinateur (tests) et dans l'application. */
public final class JdbcSqlite implements Sql.Engine {
    @Override public Sql.Db open(String path) throws Exception {
        Class.forName("org.sqlite.JDBC");
        final Connection c = DriverManager.getConnection("jdbc:sqlite:" + path);
        return new Sql.Db() {
            @Override public void exec(String sql) throws Exception {
                try (Statement s = c.createStatement()) {
                    s.executeUpdate(sql);
                }
            }

            @Override public Sql.Cursor query(String sql) throws Exception {
                final Statement s = c.createStatement();
                final ResultSet r = s.executeQuery(sql);
                final int n = r.getMetaData().getColumnCount();
                return new Sql.Cursor() {
                    @Override public String[] names() throws Exception {
                        String[] o = new String[n];
                        for (int i = 0; i < n; i++) o[i] = r.getMetaData().getColumnLabel(i + 1);
                        return o;
                    }

                    @Override public String[] next() throws Exception {
                        if (!r.next()) return null;
                        String[] o = new String[n];
                        for (int i = 0; i < n; i++) o[i] = r.getString(i + 1);
                        return o;
                    }

                    @Override public void close() throws Exception { s.close(); }
                };
            }

            @Override public void close() throws Exception { c.close(); }
        };
    }
}
