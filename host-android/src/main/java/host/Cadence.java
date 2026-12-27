package host;

import android.graphics.Bitmap;
import java.util.function.Consumer;
import rt.Bi;
import rt.Gdip;
import rt.Rt;
import rt.Ui;

/**
 * Mesure la durée de chaque action, en temps du jeu, à une cadence donnée : le jeu doit aller aussi vite à 30 images par
 * seconde (économie d'énergie) qu'à 60. À lancer par Droid avec -Djeu.essai=host.Cadence, le jeu traduit avec
 * --avec host-android/essai/Singe.au3, et une sauvegarde où un cours est en cours.
 *
 * <p>Les tirages au sort repartent du même point à chaque action. Propriétés : jeu.graine ; jeu.pas, durée d'une image en millisecondes ;
 * jeu.actions, nombre d'actions ; jeu.reduite, « true » pour la qualité réduite.
 */
public final class Cadence implements Consumer<Bitmap> {
    private final double step = Double.parseDouble(System.getProperty("jeu.pas", "16.7"));
    private final int actions = Integer.getInteger("jeu.actions", 20);
    private final int seed = Integer.getInteger("jeu.graine", 1);
    private int[] cursor = new int[4];
    private int n;
    private long calls;
    private int done;
    private int tries;
    private int phase;
    private double since;
    private double start;
    private boolean locked;

    public Cadence() {
        Bi.clock = () -> 1000 + n * step + ++calls * 1e-6;
        Ui.host = new Ui.Host() {
            @Override public int[] cursor() { return cursor.clone(); }

            @Override public void resized(int w, int h) { Gdip.resizeWindow(w, h); }

            @Override public void enlarge() { }
        };
    }

    @Override public void accept(Bitmap b) {
        n++;
        int err = Rt.err, ext = Rt.ext;
        if (n * step > 6000) play();
        else if (n == 30) Rt.call("Quality_Set", Rt.b(Boolean.getBoolean("jeu.reduite")));
        Rt.err = err;
        Rt.ext = ext;
    }

    /** Une compétence, un élève, puis la fin de tout ce qui suit ; les étapes durent un temps fixe, pas un nombre d'images. */
    private void play() {
        double t = n * step;
        boolean on = Rt.t(Rt.call("ActionLock_IsOn"));
        cursor[2] = cursor[3] = 0;
        if (phase == 2) {
            if (on) locked = true;
            if (on || !locked && t - start < 1500) {
                since = t;
                return;
            }
            phase = 0;
            tries++;
            // Action refusée : cible impossible, plus rien à dépenser.
            if (!locked) return;
            System.out.printf("action %d : %.0f ms, %s%n", done, t - start, Rt.s(Rt.call("Singe_State")));
            if (++done == actions) Runtime.getRuntime().halt(0);
        }
        if (on || t - since < 1000) return;
        since = t;
        String[] targets = Rt.s(Rt.call("Singe_Targets")).split("\\|");
        if (phase == 0) {
            // Un message à fermer d'un clic, puis une cible refusée à abandonner d'un clic droit.
            boolean message = targets.length == 2;
            if (message || targets[0].endsWith(".target")) {
                cursor = new int[] {800, 300, message ? 1 : 0, message ? 0 : 1};
                return;
            }
            if (click(targets, "raisehand.row.0") || click(targets, "class.tip") || !click(targets, "hud.skill." + tries % 3)) return;
            phase = 1;
            return;
        }
        Bi.srandom(seed * 1000 + tries);
        locked = false;
        start = t;
        phase = 2;
        for (int i = 0; i < 12 && !click(targets, "class.student." + (tries * 5 + i) % 12); i++) { }
    }

    private boolean click(String[] targets, String key) {
        for (String s : targets) {
            if (!s.endsWith("," + key)) continue;
            String[] p = s.split(",", 3);
            cursor = new int[] {Integer.parseInt(p[0]), Integer.parseInt(p[1]), 1, 0};
            return true;
        }
        return false;
    }
}
