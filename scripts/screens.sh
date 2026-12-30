#!/bin/sh
# Lance Thor Home sur un Android virtuel, le pilote à la « manette » et prend des captures.
mkdir -p shots
shot() { sleep "${2:-3}"; adb exec-out screencap -p > "shots/$1.png"; adb shell dumpsys window | grep -E "mCurrentFocus" > "shots/$1.txt"; }
pad() { for k in "$@"; do adb shell input gamepad keyevent "KEYCODE_$k"; sleep 1; done; }
key() { for k in "$@"; do adb shell input keyevent "KEYCODE_$k"; sleep 1; done; }

adb install -r app/build/outputs/apk/debug/app-debug.apk
for f in "3ds/Pokemon Soleil.3ds" "3ds/Super Mario 3D Land.3ds" "gba/Metroid Fusion.gba" "gba/Golden Sun.gba" \
         "snes/Super Metroid.sfc" "psx/Crash Bandicoot.chd" "n64/Mario Kart 64.z64"; do
  adb shell "mkdir -p '/sdcard/ROMs/${f%/*}' && echo test > '/sdcard/ROMs/$f'"
done
adb shell appops set --uid com.thor.home MANAGE_EXTERNAL_STORAGE allow
adb shell settings put secure immersive_mode_confirmations confirmed

# Taille proche de l'écran du bas de la Thor
adb shell wm size 1240x1080
adb shell wm density 320
adb logcat -c
adb shell am start -W -n com.thor.home/.MainActivity
shot 00-bienvenue 15
key BACK
shot 01-demarrage
pad BUTTON_R1; pad BUTTON_L1
shot 02-accueil
key DPAD_RIGHT DPAD_DOWN
shot 03-curseur
pad BUTTON_X
shot 04-options
key BACK
pad BUTTON_START
shot 05-menu-rapide
key BACK
key DPAD_LEFT DPAD_UP DPAD_LEFT DPAD_UP
pad BUTTON_A
shot 06-ouvrir
key BACK
pad BUTTON_R1
shot 07-boutique 5
pad BUTTON_R1
shot 08-reglages
pad BUTTON_R2
shot 09-reglages-jeux
pad BUTTON_L1 BUTTON_L1
pad BUTTON_R2
shot 10-accueil-page2

# Dossier 3DS, options d'un jeu, recherche d'images en ligne
adb shell am force-stop com.thor.home
adb shell am start -W -n com.thor.home/.MainActivity
sleep 10
key DPAD_DOWN DPAD_RIGHT DPAD_RIGHT DPAD_RIGHT DPAD_RIGHT
pad BUTTON_A
shot 11-dossier 5
pad BUTTON_X
shot 12-options-jeu
key DPAD_DOWN DPAD_DOWN DPAD_DOWN
pad BUTTON_A
shot 13-choix-image
pad BUTTON_A
shot 14-recherche-icones 45

# « Tout trouver » depuis le menu rapide, puis retour dans le dossier
adb shell am force-stop com.thor.home
adb shell am start -W -n com.thor.home/.MainActivity
sleep 10
pad BUTTON_START
key DPAD_DOWN DPAD_RIGHT DPAD_RIGHT
pad BUTTON_A
shot 15-outil-images
pad BUTTON_A
shot 16-tout-trouver 75
key BACK
key DPAD_DOWN DPAD_RIGHT DPAD_RIGHT DPAD_RIGHT DPAD_RIGHT
pad BUTTON_A
shot 17-dossier-avec-images 6
pad BUTTON_R2
shot 17b-console-suivante
pad BUTTON_L2
pad BUTTON_SELECT
shot 17c-tri
pad BUTTON_X
key DPAD_DOWN DPAD_DOWN DPAD_DOWN DPAD_DOWN
pad BUTTON_A
shot 18-choix-image-2

# Autres écrans : recherche, hasard, thème, réglages
relance() { adb shell am force-stop com.thor.home; adb shell am start -W -n com.thor.home/.MainActivity; sleep 10; }
relance
pad BUTTON_START
key DPAD_DOWN DPAD_LEFT
pad BUTTON_A
shot 21-recherche
adb shell input text met
shot 22-recherche-texte
relance
pad BUTTON_START
key DPAD_DOWN
pad BUTTON_A
shot 23-au-hasard
relance
pad BUTTON_R1
key DPAD_DOWN DPAD_RIGHT
pad BUTTON_A
shot 24-theme-applique
pad BUTTON_L1
shot 25-accueil-theme
pad BUTTON_R1 BUTTON_R1 BUTTON_R2 BUTTON_R2
shot 26-reglages-images
pad BUTTON_R2 BUTTON_R2
shot 27-reglages-systeme

# Lancement des jeux, avec de faux émulateurs qui affichent ce qu'ils reçoivent
for f in azahar ppsspp n64; do adb install -r scripts/probe/build/outputs/apk/$f/debug/probe-$f-debug.apk; done
adb shell "mkdir -p /sdcard/ROMs/psp && echo test > '/sdcard/ROMs/psp/Test Portable.iso'"
adb logcat -c
lance() { # nom-recherché capture
  relance
  pad BUTTON_START
  key DPAD_DOWN DPAD_LEFT
  pad BUTTON_A
  sleep 2
  adb shell input text "$1"
  sleep 3
  adb shell input tap 580 326
  shot "$2" 6
}
lance Soleil 30-lance-3ds
lance Kart 31-lance-n64
lance Portable 32-lance-psp
adb logcat -d -s PROBE > shots/lancement.txt

# Vitrine en grand : écran principal 1920x1080, interface sur un second écran plus petit
adb shell wm size 1920x1080
adb shell settings put global overlay_display_devices 1240x1080/320
sleep 5
adb shell am force-stop com.thor.home
adb shell am start -W -n com.thor.home/.MainActivity
sleep 12
key DPAD_DOWN DPAD_RIGHT DPAD_RIGHT DPAD_RIGHT DPAD_RIGHT
shot 19-vitrine-dossier 5
pad BUTTON_A
shot 20-vitrine-jeu 5
# Animation d'ouverture : filmée, car une capture isolée arrive trop tôt ou trop tard
adb shell am force-stop com.thor.home
adb shell "screenrecord --time-limit 7 /sdcard/ouverture.mp4" &
sleep 1
adb shell am start -n com.thor.home/.MainActivity
wait
adb pull /sdcard/ouverture.mp4 shots/39-ouverture.mp4

# La vitrine sur le grand écran : rôles inversés dans les préférences
adb root; sleep 3
adb shell am force-stop com.thor.home
adb shell "sed -i '/swap_screens/d; s#</map>#<boolean name=\"swap_screens\" value=\"true\" /></map>#' /data/data/com.thor.home/shared_prefs/home.xml"
# Comme sur la Thor : Thor Home est l'accueil du téléphone
adb shell cmd package set-home-activity com.thor.home/.MainActivity
adb shell input keyevent KEYCODE_HOME
sleep 12
key DPAD_DOWN DPAD_RIGHT DPAD_RIGHT DPAD_RIGHT DPAD_RIGHT
shot 40-vitrine-seule 6
# Après Accueil, les boutons doivent encore atteindre l'interface
adb shell input keyevent KEYCODE_HOME
sleep 3
key DPAD_DOWN DPAD_LEFT
shot 41-apres-accueil 6
adb shell dumpsys window | grep -E "mTopFocusedDisplayId|mCurrentFocus" >> shots/activites.txt
adb logcat -d -s ActivityManager:E | grep -A12 "ANR in" | head -60 > shots/anr.txt
adb shell dumpsys activity activities | grep -E "Display #|ResumedActivity|thor.home" > shots/activites.txt
adb logcat -d AndroidRuntime:E ThorHome:V '*:S' > shots/erreurs.txt
exit 0
