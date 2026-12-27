package fr.tokasur.teacherstory;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.SpannableString;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * Bouton « Menu » : économie d'énergie, exporter ou importer la partie, envoyer un rapport, crédits.
 *
 * <p>Choisir un fichier cache le jeu, qui se ferme donc et enregistre tout ; il est relancé une fois le fichier copié.
 * Android peut couper l'application pendant ce choix : la réponse arrive alors à un nouveau lancement.
 */
final class Menu {
    private static final int EXPORT = 1;
    private static final int IMPORT = 2;
    private static final String NOTICE = "avis";
    /** Le mot sur le code et le lien du dépôt sont la condition de TommyDDR pour partager le portage. */
    private static final String CREDITS = "Ce portage est basé sur le code de Teacher Story par TommyDDR, traduit pour Android avec son accord :\n"
            + "https://github.com/TommyDDR/TeacherStory-source\n\n"
            + "Jeu d'origine, images, sons et textes : Motion Twin, sous licence Creative Commons BY-NC-SA 4.0. Ce portage suit la "
            + "même licence : il est gratuit et ne peut pas être vendu.\n"
            + "https://github.com/motion-twin/WebGamesArchives\n"
            + "https://creativecommons.org/licenses/by-nc-sa/4.0/deed.fr\n\n"
            + "Changements : commandes, aide et mise en page adaptées au téléphone.\n\n"
            + "Police de l'horloge : Quatorze Segments, offerte par TommyDDR. Police Liberation Sans : licence SIL OFL 1.1. "
            + "Icônes de l'aide : Kenney, domaine public.";

    private final Activity activity;
    private final Save save;
    /** Le joueur choisit un fichier. */
    boolean choosing;
    /** Fenêtres ouvertes : la suivante s'affiche avant que la précédente soit fermée. */
    private int windows;

    Menu(Activity activity) {
        this.activity = activity;
        save = Game.save(activity);
        String s = notices().getString(NOTICE, null);
        if (s == null) return;
        notices().edit().remove(NOTICE).apply();
        toast(s);
    }

    private SharedPreferences notices() { return activity.getSharedPreferences("menu", Context.MODE_PRIVATE); }

    void open(Runnable report) {
        ArrayList<String> names = new ArrayList<>();
        ArrayList<Runnable> actions = new ArrayList<>();
        boolean saving = !Game.saving;
        names.add(saving ? "Économie d'énergie : 30 images par seconde, moins d'effets" : "Qualité normale : 60 images par seconde");
        actions.add(() -> {
            Game.quality(saving);
            toast(saving ? "Économie d'énergie" : "Qualité normale");
        });
        names.add("Exporter la partie");
        actions.add(() -> choose(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream")
                .putExtra(Intent.EXTRA_TITLE, "TeacherStory-" + new SimpleDateFormat("yyyy-MM-dd-HH'h'mm", Locale.FRANCE).format(new Date()) + ".db"), EXPORT));
        names.add("Importer une partie");
        actions.add(() -> choose(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), IMPORT));
        File before = save.before();
        if (before != null) {
            names.add("Reprendre la partie d'avant l'import");
            actions.add(() -> background(() -> examine(before)));
        }
        names.add("Envoyer un rapport");
        actions.add(report);
        names.add("Crédits");
        actions.add(this::credits);
        show(new AlertDialog.Builder(activity).setTitle("Menu").setItems(names.toArray(new String[0]), (d, i) -> actions.get(i).run()));
    }

    /** Le jeu attend tant que la fenêtre est ouverte. */
    private AlertDialog show(AlertDialog.Builder b) {
        windows++;
        Game.pause(true);
        return b.setOnDismissListener(d -> {
            if (--windows == 0) Game.pause(false);
        }).show();
    }

    private void credits() {
        SpannableString s = new SpannableString(CREDITS);
        Linkify.addLinks(s, Linkify.WEB_URLS);
        TextView t = show(new AlertDialog.Builder(activity).setTitle("Crédits").setMessage(s).setPositiveButton("Fermer", null))
                .findViewById(android.R.id.message);
        t.setMovementMethod(LinkMovementMethod.getInstance());
    }

    private void choose(Intent i, int request) {
        try {
            choosing = true;
            activity.startActivityForResult(i.addCategory(Intent.CATEGORY_OPENABLE), request);
        } catch (ActivityNotFoundException e) {
            choosing = false;
            toast("Android ne propose aucun endroit où ranger un fichier.");
        }
    }

    void chosen(int request, int result, Intent data) {
        if (request != EXPORT && request != IMPORT) return;
        choosing = false;
        Uri uri = result == Activity.RESULT_OK && data != null ? data.getData() : null;
        if (uri == null) end(null, false);
        else background(() -> {
            if (request == EXPORT) export(uri);
            else receive(uri);
        });
    }

    private interface Work {
        void run() throws IOException, Save.Refused;
    }

    /** Un fichier rangé dans un nuage peut être long à venir. */
    private void background(Work w) {
        new Thread(() -> {
            try {
                w.run();
            } catch (Save.Refused e) {
                Journal.note("Fichier refusé : " + e.getMessage());
                activity.runOnUiThread(() -> end(e.getMessage(), false));
            } catch (IOException | RuntimeException e) {
                Journal.note("Copie de la partie : " + Journal.stack(e));
                activity.runOnUiThread(() -> end("La copie a échoué. Ta partie n'a pas changé.", false));
            }
        }, "partie").start();
    }

    private void export(Uri to) throws IOException {
        File f = new File(activity.getCacheDir(), "export.db");
        save.export(f);
        try (OutputStream out = activity.getContentResolver().openOutputStream(to, "wt")) {
            if (out == null) throw new IOException("Fichier inaccessible");
            Files.copy(f.toPath(), out);
        }
        Journal.note("Partie exportée, " + f.length() + " octets");
        activity.runOnUiThread(() -> end("Partie exportée", false));
    }

    private void receive(Uri from) throws IOException, Save.Refused {
        File f = new File(activity.getCacheDir(), "import.db");
        try (InputStream in = activity.getContentResolver().openInputStream(from)) {
            if (in == null) throw new IOException("Fichier inaccessible");
            Save.receive(in, f);
        }
        examine(f);
    }

    private void examine(File f) throws IOException, Save.Refused {
        String theirs = save.check(f), ours = save.summary();
        activity.runOnUiThread(() -> show(new AlertDialog.Builder(activity).setTitle("Remplacer ta partie ?")
                .setMessage("Partie du fichier : " + theirs + ".\nPartie actuelle : " + ours + ".\n\nLa partie actuelle sera gardée : "
                        + "tu pourras la reprendre depuis ce menu, jusqu'au prochain import.")
                .setPositiveButton("Remplacer", (d, i) -> background(() -> {
                    save.stage(f);
                    Journal.note("Partie importée : " + theirs);
                    activity.runOnUiThread(() -> {
                        Game.close();
                        end("Partie importée", true);
                    });
                }))
                .setNegativeButton("Annuler", (d, i) -> end(null, false))
                .setOnCancelListener(d -> end(null, false))));
    }

    /** Dit le résultat, et relance le jeu s'il est fermé ou s'il doit ouvrir une autre partie. */
    private void end(String result, boolean relaunch) {
        if (!relaunch && !Game.closed()) {
            if (result != null) toast(result);
            return;
        }
        if (result != null) notices().edit().putString(NOTICE, result).commit();
        restart(activity);
    }

    /** Le jeu ne sait pas repartir dans le même processus. */
    static void restart(Activity a) {
        a.startActivity(Intent.makeRestartActivityTask(a.getComponentName()));
        Runtime.getRuntime().exit(0);
    }

    private void toast(String s) { Toast.makeText(activity, s, Toast.LENGTH_LONG).show(); }
}
