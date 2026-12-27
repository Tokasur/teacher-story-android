package host;

import android.graphics.Bitmap;
import java.io.BufferedReader;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Consumer;
import rt.Bi;
import rt.Gdip;
import rt.Rt;
import rt.Sql;
import rt.Ui;

/**
 * Joue au hasard, longtemps, pour trouver les erreurs et la mémoire qui monte. À lancer par Droid avec
 * -Djeu.essai=host.Singe et le jeu traduit avec --avec host-android/essai/Singe.au3. L'horloge est simulée : 60 images
 * font une seconde de jeu.
 *
 * <p>Propriétés : jeu.graine ; jeu.manette, « true » pour jouer à la manette au lieu de la souris ; jeu.images, nombre d'images avant l'arrêt ; jeu.fin, « coupure » pour s'arrêter net comme
 * un processus tué, « quitter » pour passer par la fermeture du jeu ; jeu.coupe, numéro de l'écriture dans la sauvegarde
 * juste avant laquelle s'arrêter net, compté depuis la première image s'il est négatif ; jeu.jours, décalage de la date ;
 * jeu.photo, fichier où enregistrer la dernière image ; jeu.appel, fonction du jeu ou de Singe.au3 appelée à l'image 100.
 */
public final class Singe implements Consumer<Bitmap> {
    private final Random random = new Random(Long.getLong("jeu.graine", 1));
    private final int images = Integer.getInteger("jeu.images", 20_000);
    private final boolean cut = System.getProperty("jeu.fin", "quitter").equals("coupure");
    private final ArrayDeque<int[]> events = new ArrayDeque<>();
    private final ArrayDeque<String> trace = new ArrayDeque<>();
    private final TreeMap<String, Integer> screens = new TreeMap<>();
    private int[] cursor = new int[4];
    private final Ui.Pad pad = Boolean.getBoolean("jeu.manette") ? new Ui.Pad() : null;
    private int release;
    private int n;
    private int wait;
    private long calls;
    private int writes;
    private int played;

    public Singe() {
        Bi.clock = () -> 1000 + n * 1000 / 60.0 + ++calls * 1e-4;
        Bi.srandom(Long.getLong("jeu.graine", 1));
        Bi.dayShift = Integer.getInteger("jeu.jours", 0);
        countWrites();
        Ui.host = new Ui.Host() {
            @Override public int[] cursor() { return cursor.clone(); }

            @Override public void resized(int w, int h) { Gdip.resizeWindow(w, h); }

            @Override public void enlarge() { }

            @Override public Ui.Pad pad() { return pad; }
        };
        Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println(writes + " écritures, dont " + played + " en jouant ; dernières actions : " + trace)));
    }

    @Override public void accept(Bitmap b) {
        n++;
        if (n % 10_000 == 0 || n == images) System.out.println(n + " images, " + memory() + ", écrans " + screens);
        if (n >= images) {
            if (n == images) photo(b);
            if (cut) {
                System.out.println("coupure nette ; dernières actions : " + trace);
                Runtime.getRuntime().halt(0);
            }
            if (n == images) Rt.call("Game_Stop");
            return;
        }
        String call = System.getProperty("jeu.appel");
        if (n == 100 && call != null) Rt.call(call);
        if (pad != null && n > 60) {
            pad();
            return;
        }
        int[] e = events.poll();
        if (e != null) cursor = e;
        else if (n > 60 && --wait <= 0) act(b.getWidth(), b.getHeight());
    }

    /** Des boutons au hasard, surtout la croix et valider, tenus quelques images ; parfois un stick ou une gâchette. */
    private void pad() {
        if (--release > 0) return;
        pad.buttons = 0;
        pad.leftX = pad.leftY = pad.rightX = pad.rightY = pad.leftTrigger = pad.rightTrigger = 0;
        release = 2 + random.nextInt(8);
        int dice = random.nextInt(100);
        if (dice < 30) release = 1 + random.nextInt(dice < 3 ? 200 : 20);
        else if (dice < 60) pad.buttons = 1 << random.nextInt(4);
        else if (dice < 82) pad.buttons = Ui.Pad.A;
        else if (dice < 85) pad.rightY = random.nextInt(3) - 1;
        else if (dice < 88) pad.leftX = random.nextInt(3) - 1;
        else if (dice < 91) pad.rightTrigger = 1;
        else if (dice < 93) pad.leftTrigger = 1;
        else pad.buttons = new int[] {Ui.Pad.B, Ui.Pad.X, Ui.Pad.Y, Ui.Pad.LB, Ui.Pad.RB, Ui.Pad.START, Ui.Pad.B}[random.nextInt(7)];
        int err = Rt.err, ext = Rt.ext;
        screens.merge(Rt.s(Rt.call("Singe_Targets")).split("\\|")[0], 1, Integer::sum);
        Rt.err = err;
        Rt.ext = ext;
        trace.add(n + " " + Integer.toHexString(pad.buttons));
        if (trace.size() > 12) trace.poll();
    }

    private void act(int w, int h) {
        wait = random.nextInt(10) == 0 ? 120 : 2 + random.nextInt(25);
        int err = Rt.err, ext = Rt.ext;
        String[] t = Rt.s(Rt.call("Singe_Targets")).split("\\|");
        int dice = random.nextInt(100);
        if (dice < 3) Rt.call("EcranAndroid_Back");
        else if (dice < 6) Rt.call("EcranAndroid_Scroll", Rt.b(random.nextInt(400) - 200));
        Rt.err = err;
        Rt.ext = ext;
        screens.merge(t[0], 1, Integer::sum);
        int x = random.nextInt(w), y = random.nextInt(h);
        String key = "";
        boolean plays = t[0].startsWith("game") || t[0].startsWith("mission");
        if (!plays && dice >= 60 || t.length > 2 && dice < 90) {
            // Hors du jeu, on y revient souvent, sinon le hasard reste dans les menus.
            String[] p = t[!plays && dice >= 60 ? 1 : 2 + random.nextInt(t.length - 2)].split(",", 3);
            x = Integer.parseInt(p[0]);
            y = Integer.parseInt(p[1]);
            key = p[2];
            // Changer de langue réécrit tous les textes dans la base : de temps en temps suffit.
            if (key.startsWith("panel.language") && random.nextInt(10) > 0) return;
        }
        boolean right = random.nextInt(12) == 0;
        events.add(new int[] {x, y, 0, 0});
        events.add(new int[] {x, y, right ? 0 : 1, right ? 1 : 0});
        events.add(new int[] {x, y, 0, 0});
        trace.add(n + " " + t[0] + " " + key + (right ? " (droit) " : " ") + x + "," + y);
        if (trace.size() > 12) trace.poll();
    }

    private void countWrites() {
        int stop = Integer.getInteger("jeu.coupe", 0);
        Sql.Engine engine = Sql.engine;
        Sql.engine = path -> {
            Sql.Db db = engine.open(path);
            return new Sql.Db() {
                @Override public void exec(String sql) throws Exception {
                    writes++;
                    if (n > 0) played++;
                    if (writes == stop || stop < 0 && played == -stop) {
                        System.out.println("coupure avant : " + sql.substring(0, Math.min(100, sql.length())).replaceAll("\\s+", " "));
                        Runtime.getRuntime().halt(0);
                    }
                    db.exec(sql);
                }

                @Override public Sql.Cursor query(String sql) throws Exception { return db.query(sql); }

                @Override public void close() throws Exception { db.close(); }
            };
        };
    }

    private static void photo(Bitmap b) {
        String file = System.getProperty("jeu.photo");
        if (file == null) return;
        try (FileOutputStream out = new FileOutputStream(file)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Tas de Java et mémoire résidente, qui compte aussi les images. */
    private static String memory() {
        System.gc();
        Runtime r = Runtime.getRuntime();
        String s = "tas " + (r.totalMemory() - r.freeMemory() >> 20) + " Mo";
        try (BufferedReader f = new BufferedReader(new FileReader("/proc/self/status"))) {
            for (String l; (l = f.readLine()) != null; ) {
                if (l.startsWith("VmRSS")) s += ", mémoire résidente " + Long.parseLong(l.replaceAll("\\D", "")) / 1024 + " Mo";
            }
        } catch (IOException e) {
            s += ", " + e;
        }
        return s;
    }
}
