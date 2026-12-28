# Teacher Story Android

Portage Android fidèle et gratuit de Teacher Story, le jeu de Motion Twin, fait par des fans.

**Ce portage est basé sur le code de TommyDDR et partagé avec son accord :
<https://github.com/TommyDDR/TeacherStory-source>.**

![Un cours de Teacher Story sur un téléphone](docs/capture.png)

## Crédits

- **[Motion Twin](https://github.com/motion-twin/WebGamesArchives)** : le jeu d'origine, ses images, ses sons et ses textes.
- **[TommyDDR](https://github.com/TommyDDR/TeacherStory-source)** : la version Windows (AutoIt), dont le code est traduit ici pour Android.

Ce portage n'est pas une version officielle : pour un problème sur Android, ne contactez ni Motion Twin ni TommyDDR.

## Installer

1. Télécharger le fichier `.apk` de la [dernière version](https://github.com/Tokasur/teacher-story-android/releases/latest) sur le téléphone.
2. L'ouvrir, et autoriser l'installation depuis cette source quand Android le demande.

Une nouvelle version s'installe par-dessus l'ancienne et garde la partie. « Menu », « Exporter la partie » en fait une copie.
Une partie de la version Windows s'importe aussi (`%LOCALAPPDATA%\TeacherStory\savegame.db`), mais pas l'inverse.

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

## Comment c'est fait

Le code du jeu n'est pas réécrit : il est **traduit automatiquement** depuis le
dépôt de TommyDDR (sous-module `upstream/`). Le code traduit n'est ni modifié à la
main ni versionné. Une correction se fait dans le traducteur ou dans le runtime.
Les différences voulues avec le jeu d'origine sont dans [ECARTS.md](ECARTS.md).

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
- `upstream/` : code d'origine, à une version fixe

## Compiler

Il faut Python 3, Java 21, Gradle 9.6 et le SDK Android 36.

```
git clone --recurse-submodules https://github.com/Tokasur/teacher-story-android
cd teacher-story-android
python3 android/prepare.py
gradle -p android :app:assembleRelease
```

L'APK arrive dans `android/app/build/outputs/apk/release/`. Le numéro de version est lu au début de `.github/demandes/apk.txt`.

Sans clé, l'APK sort non signé et Android refuse de l'installer. Pour le signer, créer `android/cle.properties`, que git ignore :

```
fichier=teacherstory.keystore
motDePasse=...
alias=teacherstory
```

`fichier` est le chemin de la clé, à partir du dossier `android/`. Android n'installe une mise à jour que si elle est signée
avec la même clé que la version déjà installée : celle des versions publiées ici n'est pas dans le dépôt.

## Licence

Images, sons et textes : © Motion Twin, [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/deed.fr).
Le jeu est gratuit et ne peut pas être vendu. Ces mentions sont aussi dans l'application : « Menu », « Crédits ».

- Police de l'horloge : Quatorze Segments, créée avec Claude à la demande de TommyDDR, qui l'a offerte au portage.
- Liberation Sans, à la place d'Arial : SIL OFL 1.1.
- Icônes de la fenêtre « Aide » : Kenney, CC0.
