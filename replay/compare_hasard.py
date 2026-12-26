#!/usr/bin/env python3
"""Compare la même partie au hasard sur Windows et dans le portage : compare_hasard.py <windows> <java>

Donne la première action et le premier tirage au sort qui diffèrent, puis les variables du jeu différentes à chaque
moment enregistré.
"""
import glob
import os
import re
import sys

# Numéros de fenêtres, de bibliothèques et de mémoire de Windows ; zoom permis par la taille de l'écran ; compteur
# gardé en mémoire, à -1 quand il est à relire dans la sauvegarde.
OTHER = re.compile(r'\$g_h[A-Z]\w*$|\$g_a\w+Proc$|\$g_iWindowZoomMax$|\$g_sOutUiVolumeButtonsKey$|\$g_iCompletedMissionCount$')


def lines(folder, name):
    p = os.path.join(folder, name)
    return open(p, encoding='utf-8-sig').read().split('\n') if os.path.exists(p) else []


def first_gap(title, a, b):
    print('%s : %d lignes sur Windows, %d en Java' % (title, len(a), len(b)))
    for i, (x, y) in enumerate(zip(a, b)):
        if x != y:
            print('  premier écart ligne %d\n    Windows %s\n    Java    %s' % (i + 1, x[:300], y[:300]))
            return


def main():
    win, java = sys.argv[1], sys.argv[2]
    for title, name in (('actions', 'journal.txt'), ('tirages', 'tirages.txt')):
        first_gap(title, lines(win, name), lines(java, name))
    known = set()
    for p in sorted(glob.glob(os.path.join(win, '*_tout.txt'))):
        n = os.path.basename(p)
        a, b = ({l.split('=', 1)[0]: l for l in lines(d, n) if '=' in l} for d in (win, java))
        if not b:
            print(n, 'absent en Java')
            continue
        gaps = [k for k in a if a[k] != b.get(k) and not OTHER.match(k)]
        print('%s : %d variables, %d différentes' % (n[:5], len(a), len(gaps)))
        for k in gaps:
            if k not in known:
                known.add(k)
                show(a[k], b.get(k, '(absente)'))


def show(x, y):
    """Le début de l'écart, avec un peu de ce qui précède."""
    i = next((i for i, (c, d) in enumerate(zip(x, y)) if c != d), min(len(x), len(y)))
    i = max(0, i - 40)
    print('    %s\n      Windows …%s\n      Java    …%s' % (x.split('=', 1)[0], x[i:i + 120], y[i:i + 120]))


if __name__ == '__main__':
    main()
