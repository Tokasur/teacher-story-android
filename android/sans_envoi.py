#!/usr/bin/env python3
"""Refuse un APK qui pourrait envoyer quelque chose, en particulier un rapport de bug dans le dépôt de TommyDDR.

Usage : sans_envoi.py <fichier.apk>...

Le signalement de bug du jeu est retiré à la traduction (jeu/SansRapport.au3). Ce contrôle échoue s'il revient, par
exemple avec une nouvelle version du jeu, ou si l'application demande l'accès à Internet.
"""
import re
import sys
import zipfile

# Dans le code et les fichiers du jeu : l'adresse du serveur de TommyDDR et les noms de son module d'envoi.
REPORTS = re.compile(rb'teacherstory-reports|workers\.dev|WinHttp|bugreportupload|bugreport_create', re.I)
# Dans le manifeste compilé, les textes sont en UTF-8 ou en UTF-16.
INTERNET = 'android.permission.INTERNET'


def found(name, data):
    if name == 'AndroidManifest.xml':
        return [t.decode('latin1') for t in (INTERNET.encode(), INTERNET.encode('utf-16-le')) if t in data]
    return sorted({m.group().decode('latin1') for m in REPORTS.finditer(data)})


def scan(apk):
    out = []
    with zipfile.ZipFile(apk) as z:
        names = z.namelist()
        if 'AndroidManifest.xml' not in names or 'classes.dex' not in names:
            raise SystemExit('%s : pas un APK' % apk)
        for name in names:
            with z.open(name) as f:
                if name.endswith('.zip'):
                    with zipfile.ZipFile(f) as inner:
                        parts = [(name + '/' + n, inner.read(n)) for n in inner.namelist()]
                else:
                    parts = [(name, f.read())]
            out += ['%s : %s' % (n, ', '.join(w)) for n, d in parts for w in [found(n, d)] if w]
    return out


def main():
    bad = False
    for apk in sys.argv[1:]:
        lines = scan(apk)
        print('%s : %s' % (apk, 'peut envoyer un rapport' if lines else 'rien ne peut partir'))
        for line in lines:
            print('  ' + line)
        bad = bad or bool(lines)
    sys.exit(1 if bad or not sys.argv[1:] else 0)


if __name__ == '__main__':
    main()
