#!/bin/bash
# Lance l'APK d'essai dans l'émulateur ouvert, laisse le jeu tourner et garde captures et journal dans essai/.
set -u
APK=$1
APP=fr.tokasur.teacherstory.essai
mkdir -p essai
adb install -r "$APK"
adb logcat -c
adb shell am start -W -n $APP/fr.tokasur.teacherstory.MainActivity
sleep 45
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
adb shell dumpsys meminfo $APP | head -60 > essai/memoire.txt
adb logcat -d > essai/journal.txt
grep -E "TeacherStory|AndroidRuntime|System.err" essai/journal.txt | tail -60
adb shell pidof $APP || { echo "Le jeu s'est arrêté"; exit 1; }
