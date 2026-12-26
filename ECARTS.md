# Différences voulues avec le jeu d'origine

Tout le reste doit être identique à la version de TommyDDR. Chaque différence est notée ici avec sa raison.

| Sujet | Version Windows | Version Android | Raison |
| --- | --- | --- | --- |
| Signaler un bug | formulaire qui crée un rapport dans le dépôt de TommyDDR | bouton sans effet | ces rapports concernent sa version, pas le portage |
| Police Arial | Arial de Windows | Liberation Sans, aux mêmes positions et mêmes largeurs qu'Arial | Arial n'est pas libre ; Liberation Sans l'est (OFL 1.1) |
| Quitter le jeu | la croix de la fenêtre | quitter l'application (accueil, autre application, écran éteint) ferme le jeu par le même chemin, avec la même sauvegarde | Android coupe les applications quittées sans prévenir |
| Fiche de James dans la sauvegarde | écrite à la fermeture et à quelques moments seulement (nouveau cours, achat, compétence) | écrite dès la première partie, et recréée si elle manque | sans elle, une partie coupée pendant le premier cours fait planter le chargement |
| Coordonnées des formes | bords exacts comptés à gauche et en haut par GDI+ | même résultat, obtenu par un décalage de 1/64 de pixel | Android compte ces bords à droite et en bas |

Écart non voulu, mesuré sur 51 images de la partie rejouée : 83 % des pixels sont strictement identiques à Windows et
98,9 % le sont à 3 niveaux près sur 255 (dans la vue de jeu : 39 % et 96,7 %). L'écart le plus courant est de 1 niveau ;
il vient probablement de l'arrondi des mélanges de transparence, différent entre GDI+ et Android.

## Provisoire (application d'essai de l'étape 0)

- pas encore de son ;
- l'écran complet du PC est réduit à la taille du téléphone, sans la vue agrandie prévue ;
- la police `537_DS-Digital.ttf` (horloge de la salle des profs) est un partagiciel : elle sera remplacée par DSEG
  avant toute diffusion.
