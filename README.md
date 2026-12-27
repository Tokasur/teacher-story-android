# Teacher Story Android

Portage Android fidèle de Teacher Story, **basé sur le code de TommyDDR** et partagé avec son accord :
<https://github.com/TommyDDR/TeacherStory-source>, sa version AutoIt du
[jeu de Motion Twin](https://github.com/motion-twin/WebGamesArchives).

Le code du jeu n'est pas réécrit : il est **traduit automatiquement** depuis le
dépôt d'origine (sous-module `upstream/`). Le code traduit n'est ni modifié à la
main ni versionné. Une correction se fait dans le traducteur ou dans le runtime.

- `translator/` : traducteur AutoIt vers Java
- `runtime/` : comportement d'AutoIt et de Windows, réécrit pour Java et Android
- `android-gfx/` : le dessin de Windows (GDI+) refait avec les outils graphiques d'Android
- `android/` : l'application ; `prepare.py` traduit le jeu et prépare ses fichiers avant l'assemblage ; `sans_envoi.py`
  refuse un APK qui pourrait envoyer un rapport de bug à TommyDDR ou accéder à Internet ;
  `jeu/EcranAndroid.au3` est traduit avec le jeu et indique à l'application où sont ses boutons
- `host/` et `host-android/` : lancement sur PC, sans dessin ou avec le vrai moteur graphique d'Android ;
  `host.Singe` y joue au hasard, longtemps, pour trouver les erreurs et la mémoire qui monte
- `replay/` : même partie jouée sur Windows et en Java, puis comparée image par image
- `.github/demandes/` : les machines GitHub (APK, Windows) ne tournent que si un fichier de ce dossier change, pour ménager le quota gratuit
- `semantics/` : sondes comparées avec le vrai AutoIt
- `ECARTS.md` : différences voulues avec le jeu d'origine
- `upstream/` : code d'origine, à une version fixe

## Configuration

| | Minimum | Conseillé |
|---|---|---|
| Android | 8.0 | 13 ou plus : l'image agrandie est plus nette |
| Mémoire (RAM) | 3 Go (estimation) | 4 Go ou plus (estimation) |
| Stockage libre | 250 Mo (estimation) | |
| Processeur | ARM ou x86, 32 ou 64 bits | |

Ni Internet ni services Google.

- Mesuré : APK de 54 Mo, plus 51 Mo de fichiers décompressés au premier lancement ; 320 à 360 Mo de mémoire en jeu.
- Essayé seulement sur un Google Pixel 9 (Android 17, ARM 64 bits) et un téléphone simulé (Android 14, x86 64 bits, 4 Go).
  Android 8 est la limite fixée dans l'application, contrôlée à l'assemblage mais jamais essayée.

## Licence

Images, sons et textes : © Motion Twin, [CC BY-NC-SA 4.0](http://creativecommons.org/licenses/by-nc-sa/4.0/).
Le jeu est gratuit et ne peut pas être vendu. Ces mentions sont aussi dans l'application : « Menu », « Crédits ».

- Police de l'horloge : Quatorze Segments, créée avec Claude à la demande de TommyDDR, qui l'a offerte au portage.
- Liberation Sans, à la place d'Arial : SIL OFL 1.1.
- Icônes de la fenêtre « Aide » : Kenney, CC0.
