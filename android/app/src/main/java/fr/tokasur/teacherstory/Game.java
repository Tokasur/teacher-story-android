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
    private static final long FRAME_NS = 16_700_000;
    /** Économie d'énergie : 30 images par seconde, comme le jeu Flash. */
    private static final long SAVING_FRAME_NS = 33_200_000;

    private static boolean started;
    private static boolean paused;
    private static boolean closing;
    private static final CountDownLatch CLOSED = new CountDownLatch(1);
    private static final Object LOCK = new Object();

    /** Texte à montrer à la place du jeu (préparation, erreur), ou null. */
    static volatile String message = "Préparation du jeu…";
    static volatile boolean crashed;
    static volatile Runnable redraw;
    /** Bouton « Zoom » du jeu. */
    static volatile Runnable enlarge;
    /** L'écran est agrandi quand l'image montre la zone de jeu. */
    static volatile boolean enlarged;
    /** Économie d'énergie : la qualité réduite du jeu, enregistrée avec la partie. */
    static volatile boolean saving;
    private static volatile Boolean wanted;
    static final Meter meter = new Meter();
    private static Sound sound;
    private static Save save;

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

    /** Le jeu change de qualité à l'image suivante. */
    static void quality(boolean energy) { wanted = energy; }

    private static File root(Context c) { return new File(c.getFilesDir(), "jeu"); }

    static Save save(Context c) { return new Save(root(c)); }

    private static void run(Context c) {
        try {
            File root = root(c);
            unpack(c, root);
            save = save(c);
            if (save.install()) Journal.note("Partie importée mise en place");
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

                @Override public void enlarge() {
                    Runnable r = enlarge;
                    if (r != null) r.run();
                }

                @Override public int[] keys() { return Pads.keys(); }

                @Override public Ui.Pad pad() { return Pads.pad(); }

                @Override public boolean visible(int x, int y) {
                    Zones z = zones;
                    return !enlarged || z == null || !z.game || z.shows(x, y);
                }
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
            boolean back = giveBack();
            crashed = true;
            CLOSED.countDown();
            message = (back ? "La partie importée n'a pas pu s'ouvrir. Ta partie d'avant est revenue : relance le jeu.\n\n" : "")
                    + "Le jeu s'est arrêté. Touche l'écran pour envoyer le détail, ou reprendre une partie exportée.\n\n" + s;
            refresh();
        }
    }

    private static boolean giveBack() {
        try {
            return save != null && save.giveBack();
        } catch (IOException | RuntimeException e) {
            Journal.note("Retour à la partie d'avant : " + Journal.stack(e));
            return false;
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

    /** Une image du jeu et ce qu'elle montre. */
    static final class Frame {
        Bitmap image;
        Zones zones;
    }

    /** Trois images : celle à l'écran, la prochaine, et celle que le jeu remplit. */
    private static final Frame[] FRAMES = {new Frame(), new Frame(), new Frame()};
    private static int front = 0;
    private static int next = 1;
    private static int back = 2;
    private static boolean fresh;
    private static final Paint COPY = new Paint();
    private static long last;
    private static boolean playing;
    private static boolean loaded;
    /** Celles de la dernière image. */
    private static Zones zones;

    static {
        COPY.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC));
    }

    /** Fin d'une image, sur le fil du jeu. */
    private static void shown(Bitmap b) {
        int err = Rt.err, ext = Rt.ext;
        Frame f = FRAMES[back];
        Bitmap t = f.image;
        if (t == null || t.getWidth() != b.getWidth() || t.getHeight() != b.getHeight()) {
            f.image = t = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
            t.setHasAlpha(false);
        }
        new Canvas(t).drawBitmap(b, 0, 0, COPY);
        f.zones = zones = new Zones();
        if (!loaded && Rt.t(Rt.call("EcranAndroid_Loaded"))) {
            loaded = true;
            save.opened();
        }
        if (f.zones.game != playing) {
            playing = !playing;
            Journal.note(playing ? "Zone de jeu affichée" : "Page affichée");
        }
        Boolean energy = wanted;
        if (loaded && energy != null) {
            wanted = null;
            Rt.call("EcranAndroid_Quality", Rt.b(energy));
        }
        boolean low = Rt.t(Rt.call("Quality_IsLow"));
        if (low != saving) Journal.note(low ? "Économie d'énergie" : "Qualité normale");
        saving = low;
        synchronized (FRAMES) {
            int s = next;
            next = back;
            back = s;
            fresh = true;
        }
        message = null;
        refresh();
        long work = System.nanoTime() - last;
        long frame = saving ? SAVING_FRAME_NS : FRAME_NS;
        for (long left; (left = frame - (System.nanoTime() - last)) > 0; ) LockSupport.parkNanos(left);
        long now = System.nanoTime();
        if (last != 0) meter.add(now - last, work);
        last = now;
        Touch.step();
        Pads.step();
        waitWhilePaused();
        if (closed()) Rt.call("Game_Stop");
        Rt.err = err;
        Rt.ext = ext;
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

    /** Dernière image complète, pour l'écran ; vide avant la première. */
    static Frame frame() {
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
}
