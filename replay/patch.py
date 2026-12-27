#!/usr/bin/env python3
"""Fabrique une copie du jeu qui se rejoue a l'identique (partie rejouee).

Usage : patch.py <upstream> <destination> [--hasard graine images]

Avec --hasard, un joueur au hasard remplace le scenario ; toutes les variables du jeu sont alors ecrites.

La copie est la meme pour le vrai AutoIt (Windows) et pour le Java traduit :
- l'horloge des minuteurs avance d'un pas fixe par image (Replay_Clock) ;
- la date, l'heure et la langue sont fixes, le tirage aleatoire part d'une graine fixe ;
- chaque tirage est note, pour trouver ou deux parties divergent ;
- la souris suit le scenario (scenario.au3) ;
- des images et l'etat du jeu sont enregistres aux moments choisis ;
- le zoom de la fenetre, sans effet sur Android (ECARTS.md), n'en a pas non plus ici ;
- le signalement de bug est retire, comme dans l'application : rien ne part vers le depot de TommyDDR ;
- le bouton de la souris lu comme une touche suit la meme souris.
Rien d'autre n'est change : un ecart entre les deux versions vient du portage.
"""
import os
import re
import shutil
import sys

HERE = os.path.dirname(os.path.abspath(__file__))

DATE = {'YEAR': '"2026"', 'MON': '"12"', 'MDAY': '"15"', 'HOUR': '"10"', 'MIN': '"30"', 'SEC': '"25"', 'MSEC': '"500"'}

# Reponse donnee des l'entree de quelques fonctions.
# Signalement de bug : sa fenetre est remplacee par celle de l'application, qui ne fait rien ; les fichiers qui fabriquent et
# envoient le rapport ne sont pas copies. BugReportCapture.au3 reste : replay.au3 s'en sert pour enregistrer les images.
NO_REPORT = os.path.join(HERE, '..', 'android', 'jeu', 'SansRapport.au3')
REPORT_FILES = ('BugReport.au3', 'BugReportUpload.au3')

ANSWERS = [
    ('WindowZoom.au3', 'Func WindowZoom_SetZoom($iZoom)', 'If True Then Return False'),
    ('WindowZoom.au3', 'Func WindowZoom_IsAvailable()', 'If True Then Return False'),
    ('main.au3', 'Func Input_IsKeyDown($iVirtualKey)', 'If $iVirtualKey = 1 Then Return ($g_iReplayMouseDown <> 0)'),
]


def split_code(line):
    """Decoupe une ligne en morceaux (est_du_code, texte) : chaines et commentaires a part."""
    out, i, start = [], 0, 0
    while i < len(line):
        c = line[i]
        if c in '"\'':
            out.append((True, line[start:i]))
            j = line.find(c, i + 1)
            j = len(line) if j < 0 else j + 1
            out.append((False, line[i:j]))
            i = start = j
        elif c == ';':
            out.append((True, line[start:i]))
            out.append((False, line[i:]))
            return out
        else:
            i += 1
    out.append((True, line[start:]))
    return out


def patch_code(s):
    s = re.sub(r'\bTimerInit\s*\(\s*\)', 'Replay_TimerInit()', s)
    s = re.sub(r'\bTimerDiff\s*\(', 'Replay_TimerDiff(', s)
    s = re.sub(r'\bGUIGetCursorInfo\s*\([^()]*(\[[^\]]*\])?[^()]*\)', 'Replay_Cursor()', s)
    s = re.sub(r'\b_NowCalc\s*\(\s*\)', '"2026/12/15 10:30:25"', s)
    s = re.sub(r'@OSLang\b', '"040C"', s, flags=re.I)
    s = re.sub(r'@(YEAR|MON|MDAY|HOUR|MIN|SEC|MSEC)\b', lambda m: DATE[m.group(1).upper()], s, flags=re.I)
    return s


def trace_draws(s, site):
    """Chaque tirage au sort passe par Replay_Random, qui le note dans tirages.txt avec sa ligne d'origine."""
    s = re.sub(r'(?<![\w$.])Random\s*\(\s*\)', 'Replay_Random("%s")' % site, s, flags=re.I)
    return re.sub(r'(?<![\w$.])Random\s*\(', 'Replay_Random("%s", ' % site, s, flags=re.I)


def replace_once(text, old, new):
    if text.count(old) != 1:
        raise SystemExit('motif attendu une fois, trouve %d fois : %s' % (text.count(old), old))
    return text.replace(old, new)


def global_names(text):
    """Noms des variables declarees par Global dans un fichier, sans les constantes."""
    names, decl = [], ''
    for line in text.splitlines():
        code = ''.join(t if c else '""' for c, t in split_code(line) if c or t[0] != ';').strip()
        if not decl and not re.match(r'Global\s+\$', code, re.I):
            continue
        decl += ' ' + re.sub(r'(^|\s)_$', ' ', code)
        if re.search(r'(^|\s)_$', code):
            continue
        depth, flat = 0, ''
        for c in decl:
            depth -= c in ')]'
            flat += c if depth == 0 and c not in '()[]' else ''
            depth += c in '(['
        names += re.findall(r'(?:Global\s+|,\s*)(\$\w+)', flat, re.I)
        decl = ''
    return names


def dump_code(names):
    """La fonction qui ecrit toutes les variables du jeu, par morceaux : une ligne d'AutoIt est limitee."""
    out = ['#include-once', '; Fabrique par patch.py.', 'Func Replay_DumpGlobals($sFile)', '    Local $s = ""']
    out += ['    $s &= Replay_GlobalText("%s", %s)' % (n, n) for n in names]
    return '\r\n'.join(out + ['    FileWrite($sFile, $s)', 'EndFunc', ''])


def main():
    up, dst = sys.argv[1], sys.argv[2]
    names = []
    if os.path.exists(dst):
        shutil.rmtree(dst)
    os.makedirs(dst)
    for d in ('assets', 'lang'):
        shutil.copytree(os.path.join(up, d), os.path.join(dst, d))
    for root, _, files in os.walk(os.path.join(up, 'src')):
        rel = os.path.relpath(root, up)
        os.makedirs(os.path.join(dst, rel), exist_ok=True)
        for f in files:
            if f in REPORT_FILES:
                continue
            a, b = os.path.join(root, f), os.path.join(dst, rel, f)
            if f == 'BugReportUi.au3':
                a = NO_REPORT
            if not f.endswith('.au3'):
                shutil.copyfile(a, b)
                continue
            raw = open(a, 'rb').read()
            bom = raw.startswith(b'\xef\xbb\xbf')
            text = raw.decode('utf-8-sig')
            nl = '\r\n' if '\r\n' in text else '\n'
            names += global_names(text)
            text = nl.join(''.join(trace_draws(patch_code(t), '%s:%d' % (f, n)) if code else t for code, t in split_code(l))
                           for n, l in enumerate(text.split(nl), 1))
            for name, func, answer in ANSWERS:
                if name == f:
                    text = replace_once(text, func + nl, func + nl + '    ' + answer + nl)
            if f == 'main.au3':
                m = '$g_tScene = Scene_CreateState()' + nl
                text = replace_once(text, nl + m, nl + 'Replay_Start()' + nl + m)
                i = text.index('#include')
                text = text[:i] + '#include "replay.au3"' + nl + text[i:]
                text = replace_once(text, '        Engine_RefreshWindowActive()' + nl,
                                    '        Replay_BeforeFrame()' + nl + '        Engine_RefreshWindowActive()' + nl)
                text = replace_once(text, '        Perf_OnFrameEnd($hFrameTimer)' + nl, '        Replay_AfterFrame()' + nl)
                text = replace_once(text, '        Game_SyncFrame($hFrameTimer)' + nl, '')
            open(b, 'wb').write((b'\xef\xbb\xbf' if bom else b'') + text.encode('utf-8'))
    for f in ('replay.au3', 'scenario.au3'):
        shutil.copyfile(os.path.join(HERE, f), os.path.join(dst, 'src', f))
    names = sorted({n.lower(): n for n in names}.values(), key=str.lower)
    open(os.path.join(dst, 'src', 'etat.au3'), 'w', newline='').write(dump_code(names))
    if sys.argv[3:4] == ['--hasard']:
        open(os.path.join(dst, 'hasard.txt'), 'w').write('%d %d' % (int(sys.argv[4]), int(sys.argv[5])))


if __name__ == '__main__':
    main()
