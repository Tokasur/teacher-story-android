# Différences voulues avec le jeu d'origine

Tout le reste doit être identique à la version de TommyDDR. Chaque différence est notée ici avec sa raison.

| Sujet | Version Windows | Version Android | Raison |
| --- | --- | --- | --- |
| Signaler un bug | formulaire qui crée un rapport dans le dépôt de TommyDDR | bouton sans effet | ces rapports concernent sa version, pas le portage |
| Police Arial | Arial de Windows | Liberation Sans, aux mêmes positions et mêmes largeurs qu'Arial | Arial n'est pas libre ; Liberation Sans l'est (OFL 1.1) |
| Coordonnées des formes | bords exacts comptés à gauche et en haut par GDI+ | même résultat, obtenu par un décalage de 1/64 de pixel | Android compte ces bords à droite et en bas |

## Provisoire (application d'essai de l'étape 0)

- pas encore de son ;
- l'écran complet du PC est réduit à la taille du téléphone, sans la vue agrandie prévue ;
- la police `537_DS-Digital.ttf` (horloge de la salle des profs) est un partagiciel : elle sera remplacée par DSEG
  avant toute diffusion.
