# Différences voulues avec le jeu d'origine

Tout le reste doit être identique à la version de TommyDDR. Chaque différence est notée ici avec sa raison.

| Sujet | Version Windows | Version Android | Raison |
| --- | --- | --- | --- |
| Signaler un bug | bouton, touche F12 ou Select d'une manette : un formulaire crée un rapport dans le dépôt de TommyDDR | retiré à sa demande (27 décembre 2026) : ni bouton, ni ligne dans la fenêtre « Aide », et le code qui fabrique et envoie le rapport n'est pas dans l'application (`android/jeu/SansRapport.au3`). L'application n'a pas accès à Internet, et `android/sans_envoi.py` arrête la fabrication si l'un des deux revient. Pour un problème du portage : « Menu », « Envoyer un rapport », que le joueur partage lui-même | ces rapports arriveraient chez lui alors qu'ils ne concernent que le portage |
| Police Arial | Arial de Windows | Liberation Sans : chaque lettre à la place et à la largeur de celle d'Arial, resserrée comme le fait Windows quand la ligne est trop longue | Arial n'est pas libre ; Liberation Sans l'est (OFL 1.1) |
| Police de l'horloge (salle des profs, maison) | DS-Digital, partagiciel de Dusit Supasawat, tailles 30 et 20 | Quatorze Segments, proposée par TommyDDR (27 décembre 2026), tailles 28 et 18 pour garder des chiffres de la même grandeur | la licence de DS-Digital ne permet pas de la diffuser avec le jeu |
| Quitter le jeu | la croix de la fenêtre | quitter l'application (accueil, autre application, écran éteint) ferme le jeu par le même chemin, avec la même sauvegarde | Android coupe les applications quittées sans prévenir |
| Fiche de James dans la sauvegarde | écrite à la fermeture et à quelques moments seulement (nouveau cours, achat, compétence) | écrite dès la première partie, et recréée si elle manque | sans elle, une partie coupée pendant le premier cours fait planter le chargement |
| Coordonnées des formes | bords exacts comptés à gauche et en haut par GDI+ | même résultat, obtenu par un décalage de 1/64 de pixel | Android compte ces bords à droite et en bas |
| Écran | fenêtre de PC ; le bouton « Zoom » grossit la fenêtre par 2 ou 3 | écran agrandi : la zone de jeu sur toute la hauteur, et à côté la colonne de gauche et les boutons du jeu, découpés dans la même image ; écran complet : la page du PC, à grossir avec deux doigts ; « Zoom » passe à l'écran agrandi | la zone de jeu serait minuscule sur un téléphone |
| Souris | clic, clic droit, molette, touche Retour arrière | toucher, doigt posé, glissement, bouton Retour d'Android (deux appuis pour quitter) | pas de souris ni de clavier |
| Changer de chapeau | touche C | toucher le chapeau dans « Chez soi » ; les deux textes qui parlent de la touche C le disent | pas de clavier |
| Fichier de la partie | dans le dossier `%LOCALAPPDATA%\TeacherStory` | bouton « Menu » : l'exporter et l'importer, même format que sur PC. Une partie de PC s'importe ; la version PC publiée refuse une partie du téléphone, qui n'a pas sa signature | Android ne laisse pas voir les fichiers d'une application |
| Son | musiques et effets joués par Windows | mêmes fichiers, volumes, décalages et balance ; l'application se tait quand on la quitte ou qu'une autre application joue du son | Windows et Android n'ont pas les mêmes lecteurs |

Écart non voulu, mesuré sur 51 images de la partie rejouée : 83,4 % des pixels sont strictement identiques à Windows et
99,7 % le sont à 3 niveaux près sur 255 (dans la vue de jeu : 40,4 % et 99,75 %). L'écart le plus courant est de 1 niveau :
Windows arrondit exactement les mélanges de transparence, Android au niveau voisin.

## Provisoire (application d'essai)

- la police Quatorze Segments (`android/jeu/polices/`) ne contient ni auteur ni licence : à confirmer auprès de TommyDDR
  avant toute diffusion.
