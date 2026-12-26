#!/bin/bash
# Lance l'APK d'essai dans l'émulateur ouvert, laisse le jeu tourner et garde captures et journal dans essai/.
set -u
APK=$1
APP=fr.tokasur.teacherstory.essai
mkdir -p essai
adb install -r "$APK"
adb logcat -c
# Sans l'aide « plein écran » d'Android, qui recevrait le premier toucher à la place du jeu.
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell am start -W -n $APP/fr.tokasur.teacherstory.MainActivity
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
adb shell input tap "$X" "$Y"
for i in 2 3 4 5; do
    sleep 15
    adb exec-out screencap -p > essai/$i.png
done

panne() { echo "ECHEC : $1"; ECHECS=1; }
verifier() { # nom : le jeu doit tourner sans avoir signalé d'arrêt
    adb exec-out screencap -p > "essai/$1.png"
    adb shell pidof $APP > /dev/null || panne "$1 : le jeu ne tourne plus"
    adb logcat -d | grep -q "Le jeu s'est arrêté" && panne "$1 : le jeu a signalé une erreur"
}
ECHECS=0
verifier 5-cours
adb shell dumpsys meminfo $APP | head -60 > essai/memoire.txt

# Quitter puis relancer : la partie doit être enregistrée et reprise.
adb shell input keyevent KEYCODE_HOME
sleep 6
adb shell pidof $APP > /dev/null && panne "le jeu tourne encore après avoir quitté"
adb logcat -d | grep -q "Jeu fermé, partie enregistrée" || panne "partie non enregistrée en quittant"
adb shell am start -W -n $APP/fr.tokasur.teacherstory.MainActivity
sleep 20
verifier 6-reprise

# Retour dans l'application avant la fin de l'ancien processus.
adb shell input keyevent KEYCODE_HOME
sleep 0.7
adb shell am start -n $APP/fr.tokasur.teacherstory.MainActivity
sleep 20
verifier 7-retour-immediat

# Coupure brutale pendant le tout premier cours d'une partie neuve.
adb shell pm clear $APP
adb shell am start -W -n $APP/fr.tokasur.teacherstory.MainActivity
sleep 25
adb shell input tap "$X" "$Y"
sleep 10
adb shell am force-stop $APP
adb shell am start -W -n $APP/fr.tokasur.teacherstory.MainActivity
sleep 20
verifier 8-apres-coupure

adb logcat -d > essai/journal.txt
grep -E "TeacherStory|AndroidRuntime|System.err" essai/journal.txt | tail -60
exit $ECHECS
