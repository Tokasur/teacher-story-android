package fr.tokasur.teacherstory;

import android.graphics.Rect;
import rt.Rt;

/** Où se trouvent, dans une image du jeu, les parties que l'écran agrandi montre séparément (android/jeu/EcranAndroid.au3). */
final class Zones {
    /** L'image montre la zone de jeu : cours, salle des profs ou maison. Sinon : missions, bilan, forums… */
    final boolean game;
    /** La page affichée défile en hauteur. */
    final boolean scrolls;
    private final Rect[] zones = new Rect[10];
    /** Sélection de la manette ; vide sans manette en main. */
    final Rect focus;

    /** À créer sur le fil du jeu, entre deux images. */
    Zones() {
        int err = Rt.err, ext = Rt.ext;
        Object z = Rt.call("EcranAndroid_Zones");
        game = Rt.i(Rt.get(z, 0)) == 1;
        scrolls = Rt.i(Rt.get(z, 1)) == 1;
        for (int i = 0; i < zones.length; i++) zones[i] = rect(z, i);
        focus = rect(z, zones.length);
        Rt.err = err;
        Rt.ext = ext;
    }

    private static Rect rect(Object z, int i) {
        int x = Rt.i(Rt.get(z, 2 + 4 * i)), y = Rt.i(Rt.get(z, 3 + 4 * i));
        return new Rect(x, y, x + Rt.i(Rt.get(z, 4 + 4 * i)), y + Rt.i(Rt.get(z, 5 + 4 * i)));
    }

    /** Vrai si l'écran agrandi montre ce point de l'image du jeu. */
    boolean shows(int x, int y) {
        for (Rect r : zones) if (r.contains(x, y)) return true;
        return false;
    }

    /** Cours, salle des profs ou maison. */
    Rect view() { return zones[0]; }

    /** Haut de la colonne de gauche : niveau, objectifs. */
    Rect goals() { return zones[1]; }

    /** Bas de la colonne de gauche : classe, élèves et notes ; vide hors mission. */
    Rect pupils() { return zones[2]; }

    /** 0 à 3 : Jouer, Chez soi, Classement, Forums. */
    Rect icon(int i) { return zones[3 + i]; }

    /** 0 à 2 : Musique, Sons, Aide. */
    Rect button(int i) { return zones[7 + i]; }
}
