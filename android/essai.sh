#!/bin/bash
# Lance l'APK d'essai dans l'émulateur ouvert, laisse le jeu tourner et garde captures et journal dans essai/.
set -u
APK=$1
APP=fr.tokasur.teacherstory.essai
mkdir -p essai
ECHECS=0
panne() { echo "ECHEC : $1"; ECHECS=1; }
# Rouverte aussitôt après l'effacement de ses données, une application n'est parfois jamais lancée par Android 14.
effacer() { adb shell pm clear $APP; sleep 5; }
# Ouvre l'application et attend son premier affichage. Sans réponse au bout d'une minute, note où en est le fil principal.
ouvrir() {
    timeout 60 adb shell am start -W -n $APP/fr.tokasur.teacherstory.MainActivity && return
    panne "l'application ne s'est pas affichée en une minute"
    adb exec-out screencap -p > essai/ouverture-bloquee.png
    adb shell dumpsys activity activities > essai/ouverture-bloquee.txt
    adb shell su 0 kill -3 "$(adb shell pidof $APP | tr -d '\r')"
    sleep 5
    adb shell "su 0 sh -c 'cat /data/anr/*'" > essai/fils.txt
}
adb install -r "$APK"
adb logcat -G 16M
adb logcat -c
# Gardé au fur et à mesure : un essai arrêté en route laisse quand même son journal.
adb logcat > essai/journal.txt &
JOURNAL=$!
# Sans l'aide « plein écran » d'Android, qui recevrait le premier toucher à la place du jeu.
adb shell settings put secure immersive_mode_confirmations confirmed
# Sans les fenêtres « ne répond pas » : celle de l'accueil d'Android, lent dans l'émulateur, recevait aussi ce toucher.
adb shell settings put global hide_error_dialogs 1
# Taille d'écran et trou de caméra du Pixel 9 (celui du Pixel 6, au même endroit).
adb shell wm size 1080x2424
adb shell cmd overlay list | grep -i "emulation" > essai/decoupes.txt
adb shell cmd overlay enable com.android.internal.emulation.pixel_6
sleep 5
ouvrir
sleep 30
adb exec-out screencap -p > essai/1-demarrage.png
read -r W H < <(python3 -c "
import struct
b = open('essai/1-demarrage.png', 'rb').read(32)
print(*struct.unpack('>II', b[16:24]))")
echo "écran $W x $H"
# Bouton « Choisir cette mission » : (961, 382) dans l'image du jeu de 1350 x 754.
read -r X Y < <(python3 -c "
w, h = $W, $H
s = min(w / 1350, h / 754)
print(round((w - 1350 * s) / 2 + 961 * s), round((h - 754 * s) / 2 + 382 * s))")
# Une fenêtre d'Android (« ne répond pas ») peut recevoir ce toucher malgré le réglage : trois essais.
for _ in 1 2 3; do
    adb shell input tap "$X" "$Y"
    sleep 8
    adb logcat -d | grep -q "Zone de jeu affichée" && break
done
for i in 2 3 4 5; do
    sleep 15
    adb exec-out screencap -p > essai/$i.png
done

verifier() { # nom : le jeu doit tourner sans avoir signalé d'arrêt
    adb exec-out screencap -p > "essai/$1.png"
    adb shell pidof $APP > /dev/null || panne "$1 : le jeu ne tourne plus"
    adb logcat -d | grep -q "Le jeu s'est arrêté" && panne "$1 : le jeu a signalé une erreur"
}
texte() { # motif : touche l'élément Android qui porte ce texte
    for _ in 1 2 3 4 5; do
        adb shell uiautomator dump /sdcard/ecran.xml > /dev/null 2>&1
        adb shell cat /sdcard/ecran.xml > essai/ecran.xml
        if P=$(python3 - "$1" << 'FIN'
import re, sys
for n in re.findall(r'<node [^>]*>', open('essai/ecran.xml', encoding='utf-8', errors='replace').read()):
    t = re.search(r' text="([^"]*)"', n).group(1).replace('&apos;', "'")
    if re.search(sys.argv[1], t):
        a, b, c, d = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups())
        print((a + c) // 2, (b + d) // 2)
        break
else:
    sys.exit(1)
FIN
        ); then
            adb shell input tap $P
            sleep 3
            return 0
        fi
        sleep 2
    done
    adb exec-out screencap -p > essai/texte-absent.png
    panne "texte « $1 » introuvable à l'écran"
    return 1
}
note() { adb logcat -d | grep "TeacherStory" | grep -c "$1"; } # combien de fois le journal le dit
menu_complet() { adb shell input tap $((W * 5 / 100)) $((H * 94 / 100)); sleep 2; }
menu_agrandi() { adb shell input tap $((W * 8 / 100)) $((H / 2)); sleep 2; }

adb logcat -d | grep -q "Zone de jeu affichée" || panne "le cours ne s'est pas ouvert : $(adb logcat -d | grep -E "Toucher|Doigt posé" | tail -1)"
verifier 5-cours
adb shell dumpsys meminfo $APP | head -60 > essai/memoire.txt

# Son : les lecteurs ouverts par l'application et leur état.
# Android, lent dans l'émulateur, répond parfois trop tard : trois essais.
for _ in 1 2 3; do
    adb shell dumpsys audio > essai/son-complet.txt
    grep "u/pid:.*/$(adb shell pidof $APP | tr -d '\r')" essai/son-complet.txt > essai/son.txt
    grep -q "MediaPlayer.*state:started" essai/son.txt && break
    sleep 5
done
grep -q "MediaPlayer.*state:started" essai/son.txt || panne "la musique ne joue pas"

# Écran agrandi : passer le tutoriel, ouvrir le classement par son rond, le faire défiler, revenir par le bouton Retour.
for _ in 1 2 3 4 5 6 7 8 9 10; do
    adb shell input tap $((W * 6 / 10)) $((H / 2))
    sleep 1.5
done
verifier 5a-agrandi
adb shell input tap $((H / 18)) $((H * 5 / 8))
sleep 4
verifier 5b-classement
adb shell input swipe $((W / 2)) $((H * 8 / 10)) $((W / 2)) $((H * 3 / 10)) 400
sleep 2
verifier 5c-classement-defile
adb shell input keyevent KEYCODE_BACK
sleep 4
verifier 5d-retour
adb shell pidof $APP > /dev/null || panne "le bouton Retour a quitté le jeu"
# Un seul Retour pendant le cours ne quitte pas.
adb shell input keyevent KEYCODE_BACK
sleep 4
adb shell pidof $APP > /dev/null || panne "un seul Retour a quitté le jeu"
# Doigt posé sur la zone de jeu, puis écran complet.
adb shell input swipe $((W * 6 / 10)) $((H * 4 / 10)) $((W * 6 / 10)) $((H * 4 / 10)) 900
sleep 1
verifier 5e-doigt-pose
adb shell input tap $((W * 17 / 100)) $((H / 2))
sleep 2
verifier 5f-complet
# Ferme la fiche de l'élève ouverte par le doigt posé : le jeu la fermerait d'abord, avant de changer de page.
adb shell input keyevent KEYCODE_BACK
sleep 2

# Une manette Xbox 360, telle que Linux la présente une fois branchée, tant que le tube reste ouvert.
mkfifo /tmp/manette
adb shell uinput - < /tmp/manette > essai/manette.txt 2>&1 &
exec 3> /tmp/manette
python3 - >&3 << 'FIN'
import json
axes = {0: 32767, 1: 32767, 2: 255, 3: 32767, 4: 32767, 5: 255, 16: 1, 17: 1}
print(json.dumps({'id': 1, 'command': 'register', 'name': 'Manette (essai)', 'vid': 0x045E, 'pid': 0x028E, 'bus': 'usb',
                  'configuration': [{'type': 100, 'data': [1, 3]},
                                    {'type': 101, 'data': [304, 305, 307, 308, 310, 311, 314, 315, 316, 317, 318]},
                                    {'type': 103, 'data': list(axes)}],
                  'abs_info': [{'code': c, 'info': {'value': 0, 'minimum': 0 if m == 255 else -m, 'maximum': m, 'fuzz': 0, 'flat': 0,
                                                    'resolution': 0}} for c, m in axes.items()]}))
FIN
sleep 5
evenement() { echo "{\"id\": 1, \"command\": \"inject\", \"events\": [$1, 0, 0, 0]}" >&3; }
bouton() { evenement "1, $1, 1"; sleep 0.1; evenement "1, $1, 0"; sleep 3; } # 304 A, 305 B, 311 RB, 314 Select
croix() { evenement "3, $1, $2"; sleep 0.1; evenement "3, $1, 0"; sleep 1; } # 16 horizontale, 17 verticale
croix 17 1
croix 16 1
verifier 5g-manette
[ "$(note 'Manette : ')" = 1 ] || panne "manette non reconnue"
PAGES=$(note "Page affichée")
bouton 311
[ "$(note 'Page affichée')" -gt "$PAGES" ] || panne "la manette ne change pas de page"
verifier 5h-manette-chez-soi
COURS=$(note "Zone de jeu affichée")
bouton 305
[ "$(note 'Zone de jeu affichée')" -gt "$COURS" ] || panne "la manette ne revient pas en arrière"
# Le même retour avec la touche Retour arrière d'un clavier.
bouton 311
COURS=$(note "Zone de jeu affichée")
adb shell input keyevent KEYCODE_DEL
sleep 3
[ "$(note 'Zone de jeu affichée')" -gt "$COURS" ] || panne "le clavier ne revient pas en arrière"

# Select ouvre le menu : crédits, puis économie d'énergie, qui reste après un nouveau lancement.
bouton 314
adb exec-out screencap -p > essai/5i-menu.png
texte "^Crédits"
adb exec-out screencap -p > essai/5j-credits.png
texte "(?i)^fermer$"
# La première ligne se choisit à la manette : un appui sur la croix la sélectionne, A la valide.
bouton 314
croix 17 1
adb exec-out screencap -p > essai/5k-menu-manette.png
bouton 304
[ "$(note "Économie d'énergie")" = 1 ] || { panne "la manette ne choisit pas dans le menu"; texte "^Économie d.énergie"; }
sleep 7
[ "$(note "Économie d'énergie")" = 1 ] || panne "pas d'économie d'énergie"
verifier 5l-economie
exec 3>&-
rm /tmp/manette

# Quitter puis relancer : la partie doit être enregistrée et reprise.
adb shell input keyevent KEYCODE_HOME
sleep 6
adb shell pidof $APP > /dev/null && panne "le jeu tourne encore après avoir quitté"
adb logcat -d | grep -q "Jeu fermé, partie enregistrée" || panne "partie non enregistrée en quittant"
ouvrir
sleep 20
verifier 6-reprise
[ "$(note "Économie d'énergie")" = 2 ] || panne "l'économie d'énergie n'a pas été gardée"
menu_complet
texte "^Qualité normale"
[ "$(note 'Qualité normale')" = 1 ] || panne "la qualité normale n'est pas revenue"

# Retour dans l'application avant la fin de l'ancien processus.
adb shell input keyevent KEYCODE_HOME
sleep 0.7
adb shell am start -n $APP/fr.tokasur.teacherstory.MainActivity
sleep 20
verifier 7-retour-immediat

# Bouton « Menu » : exporter la partie en cours, puis l'importer dans une application remise à neuf.
menu_complet
adb exec-out screencap -p > essai/9a-menu.png
texte "^Exporter" && adb exec-out screencap -p > essai/9b-exporter.png && texte "(?i)^(save|enregistrer)$"
sleep 15
[ "$(note 'Partie exportée')" = 1 ] || panne "partie non exportée"
verifier 9c-apres-export
adb shell ls -l /sdcard/Download/ /sdcard/Documents/ > essai/exports.txt 2>&1

effacer
ouvrir
sleep 20
COURS=$(note "Zone de jeu affichée")
menu_complet
texte "^Importer" && adb exec-out screencap -p > essai/9d-importer.png && texte "^TeacherStory-.*db$"
adb exec-out screencap -p > essai/9e-remplacer.png
texte "(?i)^remplacer$"
sleep 20
[ "$(note 'Partie importée mise en place')" = 1 ] || panne "partie non importée"
[ "$(note 'Zone de jeu affichée')" -gt "$COURS" ] || panne "le cours importé ne s'est pas ouvert"
verifier 9f-apres-import

# Application coupée par Android pendant le choix du fichier : la réponse arrive à un nouveau lancement.
OUVERTURES=$(note "Ouverture")
FERMETURES=$(note "Jeu fermé, partie enregistrée")
menu_agrandi
texte "^Importer"
# Android ne coupe une application qu'une fois son écran arrêté et noté, quelques secondes après l'ouverture du choix.
for _ in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15; do
    [ "$(note 'Jeu fermé, partie enregistrée')" -gt "$FERMETURES" ] && break
    sleep 1
done
sleep 2
# « am kill » épargne une application dont l'écran attend une réponse : le système de l'émulateur accepte un vrai arrêt.
adb shell su 0 kill -9 "$(adb shell pidof $APP | tr -d '\r')"
sleep 2
adb shell pidof $APP > essai/coupe-pendant-choix.txt
texte "^TeacherStory-.*db$"
sleep 5
adb exec-out screencap -p > essai/9g-choix-apres-coupure.png
[ "$(note 'Ouverture')" -gt "$OUVERTURES" ] || panne "l'application n'a pas été coupée pendant le choix"
texte "(?i)^annuler$"
sleep 10
verifier 9h-import-annule

# Copie automatique d'Android : la partie doit revenir après une désinstallation.
adb shell input keyevent KEYCODE_HOME
sleep 6
adb shell bmgr enable true
adb shell bmgr transport com.android.localtransport/.LocalTransport
adb shell bmgr backupnow $APP | tee essai/copie-android.txt
grep -q "$APP with result: Success" essai/copie-android.txt || panne "Android n'a pas copié la partie"
adb uninstall $APP
adb install "$APK"
sleep 10
COURS=$(note "Zone de jeu affichée")
ouvrir
sleep 25
[ "$(note 'Zone de jeu affichée')" -gt "$COURS" ] || panne "la partie n'est pas revenue après la désinstallation"
verifier 9i-apres-reinstallation

# Coupure brutale pendant le tout premier cours d'une partie neuve.
effacer
ouvrir
sleep 25
adb shell input tap "$X" "$Y"
sleep 10
adb shell am force-stop $APP
ouvrir
sleep 20
verifier 8-apres-coupure

kill $JOURNAL
grep -E "TeacherStory|AndroidRuntime|System.err" essai/journal.txt | tail -60
exit $ECHECS
