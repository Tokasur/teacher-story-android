package fr.tokasur.teacherstory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;

/**
 * Le fichier de la partie : l'exporter, ou le remplacer par un fichier importé.
 *
 * <p>Un import n'est posé qu'au lancement suivant, avant que le jeu ouvre sa partie. La partie remplacée est gardée ; elle
 * revient seule si le jeu ne sait pas ouvrir la nouvelle. Une coupure à n'importe quel moment laisse l'une ou l'autre entière.
 */
final class Save {
    /** Raison, à montrer au joueur, pour laquelle un fichier ne peut pas être importé. */
    static final class Refused extends Exception {
        private static final long serialVersionUID = 1;

        Refused(String message) { super(message); }
    }

    private static final byte[] HEADER = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);
    /** Une partie pèse moins de 1 Mo. */
    private static final long MAX_BYTES = 64 << 20;

    private final File current;
    private final File ready;
    private final File before;
    /** Présent tant que le jeu n'a pas encore ouvert une partie importée. */
    private final File trial;

    Save(File folder) {
        current = new File(folder, "savegame.db");
        ready = new File(folder, "savegame.a-importer.db");
        before = new File(folder, "savegame.avant-import.db");
        trial = new File(folder, "savegame.import-en-cours");
    }

    // ------------------------------------------------------------------- export

    /** Copie complète et cohérente de la partie, même si le jeu l'a ouverte. */
    void export(File to) throws IOException { copy(current, to); }

    private static void copy(File from, File to) throws IOException {
        Files.deleteIfExists(to.toPath());
        try (Connection c = open(from); Statement s = c.createStatement()) {
            s.execute("VACUUM INTO '" + to.getPath().replace("'", "''") + "'");
        } catch (SQLException e) {
            throw new IOException("Copie de " + from.getName(), e);
        }
    }

    private static Connection open(File f) throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException(e);
        }
        return DriverManager.getConnection("jdbc:sqlite:" + f.getPath());
    }

    // ------------------------------------------------------------------- import

    static void receive(InputStream in, File to) throws IOException, Refused {
        try (OutputStream out = Files.newOutputStream(to.toPath())) {
            byte[] buffer = new byte[1 << 16];
            long total = 0;
            for (int n; (n = in.read(buffer)) > 0; ) {
                total += n;
                if (total > MAX_BYTES) throw new Refused("Ce fichier n'est pas une partie de Teacher Story.");
                out.write(buffer, 0, n);
            }
        }
    }

    /** Résumé d'un fichier que le jeu saura ouvrir. */
    String check(File f) throws IOException, Refused {
        byte[] head = new byte[HEADER.length];
        try (InputStream in = Files.newInputStream(f.toPath())) {
            int n = 0;
            for (int r; n < head.length && (r = in.read(head, n, head.length - n)) > 0; ) n += r;
        }
        if (!Arrays.equals(head, HEADER)) throw new Refused("Ce fichier n'est pas une partie de Teacher Story.");
        try (Connection c = open(f)) {
            if (!"ok".equals(text(c, "PRAGMA integrity_check"))) throw new Refused("Ce fichier est abîmé.");
            int tables = number(c, "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN ('teacher', 'missions', 'records')");
            int version = number(c, "PRAGMA user_version");
            if (tables != 3 || version < 1) throw new Refused("Ce fichier n'est pas une partie de Teacher Story.");
            if (version > newest()) throw new Refused("Cette partie vient d'une version plus récente du jeu.");
            return summary(c);
        } catch (SQLException e) {
            throw new Refused("Ce fichier est abîmé.");
        }
    }

    /** Le jeu met la partie actuelle à son format le plus récent à chaque lancement. Inconnu si elle est illisible. */
    private int newest() {
        try (Connection c = open(current)) {
            int v = number(c, "PRAGMA user_version");
            return v < 1 ? Integer.MAX_VALUE : v;
        } catch (SQLException e) {
            return Integer.MAX_VALUE;
        }
    }

    String summary() {
        try (Connection c = open(current)) {
            return summary(c);
        } catch (SQLException e) {
            return "illisible";
        }
    }

    private static String summary(Connection c) throws SQLException {
        int level = number(c, "SELECT level FROM teacher"), courses = number(c, "SELECT value FROM records WHERE record_key = 'stat_courses_played'");
        int minutes = number(c, "SELECT value FROM records WHERE record_key = 'stat_play_seconds'") / 60;
        return "niveau " + Math.max(1, level) + ", " + courses + " cours, "
                + (minutes < 60 ? minutes + " min" : minutes / 60 + " h " + minutes % 60 + " min") + " de jeu";
    }

    private static String text(Connection c, String sql) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            return r.next() ? r.getString(1) : null;
        }
    }

    private static int number(Connection c, String sql) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            return r.next() ? r.getInt(1) : 0;
        }
    }

    /** Met un fichier vérifié en attente du prochain lancement. */
    void stage(File f) throws IOException {
        File t = new File(ready.getPath() + ".tmp");
        copy(f, t);
        move(t, ready);
    }

    /** Partie remplacée par le dernier import, ou null. */
    File before() { return before.isFile() ? before : null; }

    /** À appeler avant que le jeu ouvre sa partie. Vrai si une partie importée vient de prendre la place. */
    boolean install() throws IOException {
        if (!ready.isFile()) return false;
        if (current.isFile()) {
            File t = new File(before.getPath() + ".tmp");
            try {
                copy(current, t);
            } catch (IOException e) {
                // Partie actuelle abîmée : gardée telle quelle.
                Files.copy(current.toPath(), t.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            move(t, before);
        }
        replace(ready, true);
        return true;
    }

    /** Le jeu a ouvert sa partie. */
    void opened() { trial.delete(); }

    /** Le jeu s'est arrêté sur une erreur : si la partie importée n'a jamais pu s'ouvrir, celle d'avant revient. */
    boolean giveBack() throws IOException {
        if (!trial.isFile()) return false;
        if (before.isFile()) {
            File t = new File(ready.getPath() + ".tmp");
            Files.copy(before.toPath(), t.toPath(), StandardCopyOption.REPLACE_EXISTING);
            replace(t, false);
        } else {
            journalDeleted();
            Files.deleteIfExists(current.toPath());
        }
        trial.delete();
        return true;
    }

    private void replace(File by, boolean onTrial) throws IOException {
        // Le journal de SQLite appartient à l'ancienne partie.
        journalDeleted();
        if (onTrial) Files.write(trial.toPath(), new byte[0]);
        move(by, current);
    }

    private void journalDeleted() throws IOException {
        for (String s : new String[] {"-wal", "-shm", "-journal"}) Files.deleteIfExists(new File(current.getPath() + s).toPath());
    }

    private static void move(File from, File to) throws IOException {
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }
}
