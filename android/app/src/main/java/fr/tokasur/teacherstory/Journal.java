package fr.tokasur.teacherstory;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import android.util.Log;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Ouvertures, fermetures et plantages, gardés d'un lancement à l'autre pour le bouton « Envoyer ». */
final class Journal {
    private Journal() { }

    private static final int KEPT_LINES = 60;
    private static final int TRACE_LINES = 40;
    private static File file;

    static synchronized void open(Context c) {
        if (file != null) return;
        file = new File(c.getFilesDir(), "journal.txt");
        Thread.UncaughtExceptionHandler before = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            note("Plantage du fil " + t.getName() + " : " + stack(e));
            if (before != null) before.uncaughtException(t, e);
        });
        try {
            List<String> l = file.isFile() ? Files.readAllLines(file.toPath()) : List.of();
            if (l.size() > KEPT_LINES) Files.write(file.toPath(), l.subList(l.size() - KEPT_LINES, l.size()));
        } catch (IOException e) {
            Log.w("TeacherStory", "Journal illisible", e);
        }
        note("Ouverture");
    }

    static String stack(Throwable e) {
        StringWriter s = new StringWriter();
        e.printStackTrace(new PrintWriter(s));
        return s.toString();
    }

    static synchronized void note(String s) {
        Log.i("TeacherStory", s);
        try {
            Files.write(file.toPath(), (date(System.currentTimeMillis()) + " " + s + "\n").getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            Log.w("TeacherStory", "Journal non écrit", e);
        }
    }

    private static String date(long ms) { return new SimpleDateFormat("dd/MM HH:mm:ss", Locale.FRANCE).format(new Date(ms)); }

    static String report(Context c) {
        StringBuilder s = new StringBuilder("Journal :\n");
        try {
            s.append(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
        } catch (IOException e) {
            s.append(e).append('\n');
        }
        if (Build.VERSION.SDK_INT >= 30) {
            s.append("Arrêts notés par Android :\n");
            for (ApplicationExitInfo i : c.getSystemService(ActivityManager.class).getHistoricalProcessExitReasons(null, 0, 8)) exit(s, i);
        }
        return s.toString();
    }

    private static void exit(StringBuilder s, ApplicationExitInfo i) {
        int r = i.getReason();
        s.append(date(i.getTimestamp())).append(' ').append(reason(r)).append(", code ").append(i.getStatus())
                .append(", importance ").append(i.getImportance()).append(", mémoire ").append(i.getRss() >> 10).append(" Mo");
        if (i.getDescription() != null) s.append(", ").append(i.getDescription());
        s.append('\n');
        if (r != ApplicationExitInfo.REASON_ANR && r != ApplicationExitInfo.REASON_CRASH_NATIVE) return;
        try (InputStream in = i.getTraceInputStream()) {
            if (in == null) return;
            // Le détail d'un plantage natif est binaire : seuls ses textes sont gardés.
            BufferedReader b = new BufferedReader(new InputStreamReader(in, StandardCharsets.ISO_8859_1));
            int n = 0;
            for (String l; n < TRACE_LINES && (l = b.readLine()) != null; ) {
                String t = l.replaceAll("[^\\x20-\\x7E]+", " ").trim();
                if (t.length() < 6) continue;
                s.append("    ").append(t, 0, Math.min(t.length(), 300)).append('\n');
                n++;
            }
        } catch (IOException e) {
            s.append("    ").append(e).append('\n');
        }
    }

    /** Dans l'ordre des constantes ApplicationExitInfo.REASON_*. */
    private static final String[] REASONS = {"raison inconnue", "fermé par l'application", "tué par un signal", "mémoire insuffisante",
        "plantage Java", "plantage natif", "ne répondait plus", "démarrage raté", "permission changée", "trop de ressources",
        "arrêté par l'utilisateur", "utilisateur arrêté", "dépendance arrêtée", "autre raison", "gelé par Android", "application modifiée",
        "application mise à jour"};

    private static String reason(int r) { return r >= 0 && r < REASONS.length ? REASONS[r] : "raison " + r; }
}
