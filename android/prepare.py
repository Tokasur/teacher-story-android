#!/usr/bin/env python3
"""Prépare ce que Gradle assemble : code du jeu traduit et fichiers du jeu.

Usage : prepare.py [dossier du jeu]    (par défaut : ../upstream)

Écrit android/genere/ : java/ (code traduit), assets/jeu.zip (images, sons, textes, polices de remplacement).
Ce dossier n'est ni versionné ni modifié à la main.
"""
import os
import shutil
import subprocess
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)

# Fichiers du jeu livrés sous le même nom avec un autre contenu (raisons dans ECARTS.md).
SWAPPED = {'assets/fonts/537_DS-Digital.ttf': os.path.join(HERE, 'jeu', 'polices', 'QuatorzeSegments-Regular.ttf')}


def main():
    game = os.path.abspath(sys.argv[1]) if len(sys.argv) > 1 else os.path.join(ROOT, 'upstream')
    out = os.path.join(HERE, 'genere')
    shutil.rmtree(out, ignore_errors=True)
    os.makedirs(os.path.join(out, 'java'))
    os.makedirs(os.path.join(out, 'assets'))
    subprocess.run([sys.executable, os.path.join(ROOT, 'translator', 'au3java.py'), os.path.join(game, 'src', 'main.au3'),
                    'gen.jeu', os.path.join(out, 'java'), '--avec', os.path.join(HERE, 'jeu', 'EcranAndroid.au3'),
                    '--remplace', 'BugReportUi.au3=' + os.path.join(HERE, 'jeu', 'SansRapport.au3'),
                    '--runtime', os.path.join(ROOT, 'runtime', 'src', 'main', 'java'),
                    '--runtime', os.path.join(ROOT, 'android-gfx', 'src', 'main', 'java')], check=True)
    swapped = set()
    with zipfile.ZipFile(os.path.join(out, 'assets', 'jeu.zip'), 'w', zipfile.ZIP_DEFLATED) as z:
        z.writestr('src/', '')
        for top in ('assets', 'lang'):
            for folder, _, files in sorted(os.walk(os.path.join(game, top))):
                for f in sorted(files):
                    p = os.path.join(folder, f)
                    name = os.path.relpath(p, game).replace(os.sep, '/')
                    if name in SWAPPED:
                        p = SWAPPED[name]
                        swapped.add(name)
                    z.write(p, name)
        for f in sorted(os.listdir(os.path.join(HERE, 'polices'))):
            z.write(os.path.join(HERE, 'polices', f), 'polices/' + f)
    if swapped != set(SWAPPED):
        raise SystemExit('fichier à remplacer absent du jeu : ' + ', '.join(sorted(set(SWAPPED) - swapped)))


if __name__ == '__main__':
    main()
