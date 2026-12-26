package fr.tokasur.teacherstory;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import rt.Boot;
import rt.Fs;
import rt.Gdip;
import rt.JdbcSqlite;
import rt.Mac;
import rt.Rt;
import rt.Snd;
import rt.Sql;
import rt.Txt;
import rt.Ui;

/** Le jeu traduit, qui tourne dans son propre fil, et ce qu'il échange avec l'écran. */
final class Game {
    private Game() { }

    private static final String TAG = "TeacherStory";
    /** Au plus 60 images par seconde : le jeu d'origine en calcule jusqu'à 500. */
    private static final long FRAME_NS = 16_600_000;

    private static boolean started;
    private static boolean paused;
    private static boolean closing;
    private static final CountDownLatch CLOSED = new CountDownLatch(1);
    private static final Object LOCK = new Object();

    /** Texte à montrer à la place du jeu (préparation, erreur), ou null. */
    static volatile String message = "Préparation du jeu…";
    static volatile boolean crashed;
    static volatile Runnable redraw;
    static final Meter meter = new Meter();
    private static Sound sound;

    static synchronized void start(Context c) {
        if (started) return;
        started = true;
        sound = new Sound(c);
        new Thread(null, () -> run(c), "jeu", 64 << 20).start();
    }

    static void pause(boolean on) {
        synchronized (LOCK) {
            paused = on;
            LOCK.notifyAll();
        }
        sound.visible(!on);
    }

    /**
     * Quitter l'application ferme le jeu comme la croix de sa fenêtre sur Windows : il termine l'action en cours et
     * enregistre tout. Android peut en effet couper une application quittée à tout moment, sans prévenir.
     * Rend la main quand la partie est enregistrée, ou au bout de quelques secondes.
     */
    static void close() {
        synchronized (LOCK) {
            closing = true;
            LOCK.notifyAll();
        }
        try {
            if (!crashed && !CLOSED.await(5, TimeUnit.SECONDS)) Journal.note("Fermeture trop longue");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Vrai si le jeu est fermé, ou va l'être : il faut un nouveau processus pour rejouer. */
    static boolean closed() {
        synchronized (LOCK) {
            return closing;
        }
    }

    private static void run(Context c) {
        try {
            File root = new File(c.getFilesDir(), "jeu");
            unpack(c, root);
            Sql.engine = new JdbcSqlite();
            Mac.scriptDir = Fs.windows(new File(root, "src"));
            Mac.isCompiled = 0;
            Txt.arial = new File(root, "polices/LiberationSans-Regular.ttf");
            Txt.arialBold = new File(root, "polices/LiberationSans-Bold.ttf");
            Gdip.install();
            Ui.install();
            Ui.host = new Ui.Host() {
                @Override public int[] cursor() { return Touch.cursor(); }

                @Override public void resized(int w, int h) { Gdip.resizeWindow(w, h); }
            };
            Gdip.onScreen = Game::shown;
            Snd.out = sound;
            Boot.exit = code -> Journal.note("Jeu fermé, partie enregistrée");
            gen.jeu.Start.main(new String[0]);
            CLOSED.countDown();
        } catch (Throwable e) {
            Log.e(TAG, "Le jeu s'est arrêté", e);
            String s = Journal.stack(e);
            Journal.note("Erreur du jeu : " + s);
            crashed = true;
            CLOSED.countDown();
            message = "Le jeu s'est arrêté. Touche l'écran pour envoyer le détail.\n\n" + s;
            refresh();
        }
    }

    /** Copie les fichiers du jeu au premier lancement de chaque version. Les sauvegardes ne sont pas touchées. */
    private static void unpack(Context c, File root) throws IOException {
        File stamp = new File(root, "version.txt");
        String version = String.valueOf(new File(c.getPackageCodePath()).lastModified());
        if (stamp.isFile() && new String(Files.readAllBytes(stamp.toPath()), StandardCharsets.UTF_8).equals(version)) return;
        byte[] buffer = new byte[1 << 16];
        try (InputStream in = c.getAssets().open("jeu.zip"); ZipInputStream z = new ZipInputStream(in)) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                File f = new File(root, e.getName());
                if (e.isDirectory()) {
                    f.mkdirs();
                    continue;
                }
                f.getParentFile().mkdirs();
                try (FileOutputStream out = new FileOutputStream(f)) {
                    for (int n; (n = z.read(buffer)) > 0; ) out.write(buffer, 0, n);
                }
            }
        }
        Files.write(stamp.toPath(), version.getBytes(StandardCharsets.UTF_8));
    }

    // -------------------------------------------------------------------- image

    /** Trois images : celle à l'écran, la prochaine, et celle que le jeu remplit. */
    private static final Bitmap[] FRAMES = new Bitmap[3];
    private static int front = 0;
    private static int next = 1;
    private static int back = 2;
    private static boolean fresh;
    private static final Paint COPY = new Paint();
    private static long last;

    static {
        COPY.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC));
    }

    /** Fin d'une image, sur le fil du jeu. */
    private static void shown(Bitmap b) {
        Bitmap t = FRAMES[back];
        if (t == null || t.getWidth() != b.getWidth() || t.getHeight() != b.getHeight()) {
            FRAMES[back] = t = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
            t.setHasAlpha(false);
        }
        new Canvas(t).drawBitmap(b, 0, 0, COPY);
        synchronized (FRAMES) {
            int s = next;
            next = back;
            back = s;
            fresh = true;
        }
        message = null;
        refresh();
        long work = System.nanoTime() - last;
        for (long left; (left = FRAME_NS - (System.nanoTime() - last)) > 0; ) LockSupport.parkNanos(left);
        long now = System.nanoTime();
        if (last != 0) meter.add(now - last, work);
        last = now;
        Touch.step();
        waitWhilePaused();
        if (closed()) Rt.call("Game_Stop");
    }

    private static void waitWhilePaused() {
        synchronized (LOCK) {
            if (!paused) return;
            while (paused && !closing) {
                try {
                    LOCK.wait();
                } catch (InterruptedException e) {
                    return;
                }
            }
            last = 0;
        }
    }

    /** Dernière image complète, pour l'écran ; null avant la première. */
    static Bitmap frame() {
        synchronized (FRAMES) {
            if (fresh) {
                int s = front;
                front = next;
                next = s;
                fresh = false;
            }
            return FRAMES[front];
        }
    }

    private static void refresh() {
        Runnable r = redraw;
        if (r != null) r.run();
    }

    // ------------------------------------------------------------------- toucher

    /**
     * Le doigt remplace la souris. Le jeu lit la souris une fois par image : chaque changement (arrivée, appui,
     * relâchement) dure donc au moins une image, même pour un toucher très bref.
     */
    static final class Touch {
        private Touch() { }

        private static final ArrayDeque<int[]> EVENTS = new ArrayDeque<>();
        private static int x;
        private static int y;
        private static int down;

        /** Position dans l'image du jeu ; press : 1 appui, 0 relâchement, -1 déplacement. */
        static synchronized void add(int px, int py, int press) {
            if (press == 1) EVENTS.add(new int[] {px, py, -1});
            if (press == -1 && !EVENTS.isEmpty() && EVENTS.peekLast()[2] == -1) EVENTS.pollLast();
            EVENTS.add(new int[] {px, py, press});
        }

        static synchronized void step() {
            int[] e = EVENTS.poll();
            if (e == null) return;
            x = e[0];
            y = e[1];
            if (e[2] >= 0) down = e[2];
        }

        static synchronized int[] cursor() { return new int[] {x, y, down, 0}; }
    }
}
