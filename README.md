# Thor Home — launcher double écran pour AYN Thor

Launcher Android (Kotlin + Jetpack Compose) pensé pour transformer la AYN Thor en console :

- **Écran du bas** : l'interface (onglets Jeux / Apps / Réglages), entièrement jouable à la manette.
- **Écran du haut** : vitrine du jeu sélectionné + derniers jeux lancés. Les jeux se lancent sur cet écran.

## Nouveautés 7.0

- Un seul onglet **Accueil** : cases par pages avec applis, jeux, consoles et widgets ; barre de raccourcis en haut.
- Avec les styles « rangée » (PlayStation, Switch…), l'accueil devient un volet horizontal.
- **X** sur une case vide : ajouter. **X** sur un élément : déplacer, redimensionner, retirer, paramètres.
- Dossiers de ROMs ajoutés un par un.
- Images gratuites au choix : Libretro, Nintendo, Steam, GOG, Apple, Wikipédia (et SteamGridDB avec une clé).

## Nouveautés 6.1

- **X ou Select** sur un jeu : changer son nom (dans l'appli seulement), sa description, ses images, ou les chercher en ligne.
- **Scraping** : Libretro (sans compte), SteamGridDB (clé gratuite), ScreenScraper ; descriptions depuis Wikipédia.
- **Réglages ▸ Diagnostic des écrans** pour voir quelle fenêtre est sur quel écran.

## Nouveautés 6.0

- **Manette** : l'écran vitrine ne prend plus les boutons, ils vont à l'interface.
- **Onglet Jeux vide au départ** : la tuile ➕ ouvre la liste des applications à afficher.
- **Ajouter une ROM** : tuile ➕ de l'onglet ROMs.
- **Images personnelles** (X ou appui long sur une tuile) : image de tuile, grande image et logo sur l'autre écran.
- **Créer son thème** (Boutique) : image de fond, style de console, couleur. X sur un thème personnel pour le modifier.

## Rôle des écrans

Le **plus petit écran** reçoit l'interface (jeux, apps, boutique, réglages) et le **plus grand** reçoit la vitrine (jeu sélectionné, récents, heure) et les jeux. C'est déterminé par la taille des écrans, donc ça ne dépend pas de l'écran sur lequel Android ouvre le launcher.

## Boutique de thèmes

L'onglet **Boutique** propose 80 thèmes inclus, dont 19 à fond animé (étoiles, bulles, grille rétro, rayures, ondes, alvéoles, confettis, pluie ; Réglages ▸ Fonds animés pour les couper). **A** applique un thème sur les deux écrans, le choix est mémorisé. **L2 / R2** filtrent la boutique : Tous, Animés, Consoles, Clairs, Sombres.

**28 thèmes de couleurs** : Nuit, Océan, Sakura, Forêt, Sunset, Néon, Console, Lave, Mono, Aurore, Or, Papier (clair), Cyberpunk, Menthe, Lavande, Café, Glace (clair), Rubis, Cuivre, Minuit, Bubblegum (clair), Matrix, Crépuscule, Corail, Désert, Galaxie, Citron, Charbon.

**33 styles inspirés de consoles** — ils changent aussi la disposition, les onglets et le fond. Les 12 premiers du tableau sont détaillés ; les autres sont listés juste dessous.

| Thème | Disposition | Ambiance |
|---|---|---|
| Style PS5 | rangée d'icônes (l'icône choisie grossit) | bleu profond, vagues |
| Style XMB | rangée d'icônes, façon PSP / PS3 | sombre, vagues turquoise |
| Style Wii | grandes tuiles rectangulaires « chaînes » | blanc, très arrondi |
| Style Wii U | grille | blanc et cyan, fond à points |
| Style Switch / Switch clair | rangée de cartes carrées | gris foncé + rouge / gris clair + bleu |
| Style Xbox | grille nette | noir et vert, vagues |
| Style 3DS | grille | gris clair, fond à points |
| Style GameCube | rangée de cartes | indigo |
| Style Dreamcast | grandes tuiles | blanc et orange, vagues |
| Style Steam Deck | rangée de cartes | bleu acier |
| Style Game Boy | grille | quatre verts rétro |

Styles ajoutés ensuite : NES (gris et rouge), Famicom (crème), SNES (lavande), Mega Drive (noir et rouge), N64 (bleu et jaune), PS1 (argent), PS2 (rangée bleue), PS4 (cartes bleues), PSP (gris piano), Vita (bulles rondes), Saturn, Neo Geo (noir et jaune), Atari (bois et orange), Virtual Boy (rouge sur noir), GBA (indigo), DS (grandes tuiles blanches), PC Engine, Xbox 360 (blanc et vert), Arcade (néon), Wii nuit et Switch sombre. Aucun n'utilise de logo ni d'élément officiel.

Ces styles s'inspirent de l'ambiance générale (couleurs, disposition) ; ils n'utilisent aucun logo ni élément officiel.

### Catalogue en ligne (optionnel)

Pour recevoir de nouveaux thèmes sans mettre à jour l'app :

1. Héberge un fichier JSON au format de `themes-example.json` (par exemple dans un dépôt GitHub, via son adresse « raw »).
2. Renseigne son adresse dans `Themes.CATALOG_URL` (fichier `Common.kt`) et recompile.
3. Un tuile « Actualiser le catalogue » apparaît dans la boutique ; le catalogue est aussi rechargé au démarrage et gardé en cache hors ligne.

Chaque thème définit :

- ses couleurs : `bg`, `bgDeep`, `panel`, `panelFocus`, `accent`, `muted`, `text` (format `#RRGGBB`) ;
- `backdrop` : décor de fond — `none`, `orbs`, `waves` ou `dots` ;
- `layout` : disposition — `grid`, `shelf` (rangée d'icônes), `cards` (rangée de cartes) ou `channels` (grandes tuiles) ;
- `tabs` : style des onglets — `pills` ou `text` ;
- `corner` : arrondi des tuiles en dp ; `desc` : courte description affichée dans la boutique.

Seul `name` est obligatoire, le reste a une valeur par défaut.

## Bibliothèque de ROMs

L'onglet **ROMs** liste tes jeux d'émulation par console, avec les mêmes dispositions, thèmes et jaquettes que le reste.

**Mise en route** (onglet Réglages) :

1. **Dossier de ROMs** : ouvre le sélecteur de dossiers d'Android. Choisis le dossier qui contient tes ROMs (un sous-dossier comme `ROMs`, pas la racine du stockage : Android bloque la racine). Le scan démarre tout seul.
2. Range tes ROMs dans des **sous-dossiers nommés d'après la console** : `psp`, `gba`, `switch`, `ps2`, `gc`, `wii`, `n3ds`, `snes`, `megadrive`, `dreamcast`, `arcade`… (liste dans `Roms.kt`). Les extensions sans ambiguïté (`.gba`, `.nsp`, `.nds`…) sont reconnues même hors d'un dossier nommé.
3. **Scanner les ROMs** : à refaire quand tu ajoutes des jeux. La liste est gardée en mémoire, pas de rescan au démarrage.
4. **Scraper les jaquettes** télécharge aussi celles des ROMs (le nom du fichier est nettoyé : `Super_Mario (USA).gb` → `Super Mario`).

L2 / R2 filtrent par console dans l'onglet ROMs.

**Chercher mes ROMs partout** (Réglages) : fouille toute la mémoire interne et les cartes SD sans choisir de dossier. Android demande d'abord l'autorisation « Accès à tous les fichiers » pour Thor Home : accorde-la, reviens dans le launcher, puis relance la recherche. Les dossiers `Android`, `DCIM`, `Music`… sont ignorés et la profondeur est limitée à 6 niveaux (6000 ROMs maximum). Les ROMs trouvées ainsi sont passées aux émulateurs par leur chemin de fichier, ce qui n'a pas été testé avec chaque émulateur.

**Émulateur par console** (Réglages) : liste les consoles présentes dans ta bibliothèque. A fait défiler « Auto » puis chaque émulateur installé pour cette console (RetroArch compris). Utile quand tu as plusieurs émulateurs pour la même console, par exemple Dolphin et RetroArch pour la GameCube. Le choix est gardé dans les préférences (`emu_<console>`).

**RetroArch** : sert de solution de repli quand aucun émulateur dédié n'est installé, et gère seul les consoles rétro (NES, SNES, N64, GB/GBC/GBA, DS, Mega Drive, Master System, Game Gear, PC Engine, Atari 2600, arcade, Saturn…). Le launcher lui passe le chemin de la ROM et un cœur par console (table `retroCores` dans `Roms.kt`). Il faut donc **avoir déjà téléchargé le cœur** dans RetroArch (Charger un cœur > Télécharger un cœur) et lui avoir donné l'accès à tous les fichiers. Le chemin du fichier est reconstruit depuis le dossier choisi (stockage interne ou carte SD) ; il n'a pas été testé.

**Lancement** : A ouvre la ROM dans l'émulateur installé pour sa console. Les réglages d'ouverture sont dans `RomLaunchers` (`Roms.kt`) : PPSSPP, Dolphin (GameCube/Wii), NetherSX2/AetherSX2, DuckStation, melonDS, Eden/yuzu, Azahar/Lime3DS/Citra, Flycast/Redream. Ils viennent de ce que les émulateurs documentent ou de ce que font d'autres lanceurs et **n'ont pas tous été testés** : si une console ne s'ouvre pas, le message affiché en bas de l'écran dit pourquoi, et c'est dans cette table qu'il faut ajuster. Pas de RetroArch pour l'instant (il exige un chemin de fichier et un « core », pas une adresse Android).

## Catalogue de thèmes en ligne (télécharger des thèmes)

Dans la **Boutique**, la première tuile est « Ajouter un catalogue en ligne » (ou « Actualiser le catalogue » une fois l'adresse saisie ; **X** change l'adresse). Même réglage dans Réglages ▸ « Catalogue de thèmes ».

1. Héberge un fichier JSON de thèmes en https, par exemple sur GitHub. Le fichier **`themes-catalog.json`** du projet contient 15 thèmes prêts à l'emploi : crée un dépôt GitHub public, envoie-y ce fichier, ouvre-le et clique sur « Raw » pour obtenir l'adresse.
2. Colle cette adresse dans le launcher. Les thèmes sont téléchargés (1 Mo maximum, https obligatoire), gardés en mémoire pour un usage hors ligne, et apparaissent dans la boutique après les thèmes inclus.
3. Un thème en ligne qui porte le même nom qu'un thème inclus est ignoré. Le format des champs est décrit plus haut ; `themes-example.json` en donne un autre exemple.

Seules des couleurs et des réglages de disposition sont téléchargés : un fichier de thème ne peut pas exécuter de code.

## Détection automatique des ROMs

- Au démarrage et quand tu reviens à l'accueil (au plus toutes les 10 minutes), le launcher relance le scan du dossier déjà choisi, sans rien afficher s'il n'y a rien de nouveau.
- Si tu as déjà accordé « Accès à tous les fichiers » mais pas choisi de dossier, il cherche tout seul dans toute la mémoire et sur la carte SD.
- Chaque ROM reçoit une **icône aux couleurs de sa console** (sigle PSP, GBA, NES…) avec en badge l'**icône de l'émulateur** qui l'ouvrira. Le badge suit le choix fait dans « Émulateur par console », et se met à jour quand tu installes un émulateur.
- A lance directement la ROM dans cet émulateur.

## Obtenir l'APK sans Android Studio (GitHub)

1. Crée un compte sur github.com puis un dépôt (privé ou public).
2. Envoie-y le **contenu** du dossier `ThorHome` (`app`, `gradle`, `gradlew`, `settings.gradle.kts`…), pas le dossier lui-même.
3. Vérifie que `.github/workflows/build.yml` est présent. Le dossier `.github` est parfois caché et oublié : dans ce cas, fais « Add file > Create new file », tape `.github/workflows/build.yml` comme nom et colle le contenu du fichier.
4. Onglet **Actions** > « Compiler Thor Home ». Quand le voyant est vert, ouvre l'exécution et télécharge `ThorHome-apk` (un zip contenant `app-debug.apk`).
5. Copie l'APK sur la Thor et installe-le.

Quand la compilation réussit, l'APK est aussi publié dans la page **Releases** du dépôt (`ThorHome.apk`) : tu peux le télécharger directement depuis le navigateur de la Thor (connecte-toi à GitHub si le dépôt est privé).

Si le voyant est rouge, copie les lignes qui commencent par `e:` : ce sont les erreurs à corriger. Toutes les compilations sont signées avec la même clé (`app/thorhome.keystore`) : une nouvelle version s'installe par-dessus la précédente en gardant les réglages. Seule une version installée avant la v4.3 doit être désinstallée une fois. Cette clé est publique si ton dépôt l'est : n'installe que des APK venant de **ta** page Releases.

## Dossiers de consoles (onglet ROMs)

Comme dans Cocoon, la bibliothèque est rangée en dossiers : un par console, plus « Favoris » (ROMs marquées avec Select). Deux dossiers automatiques s'ajoutent : « Récents » (20 derniers jeux lancés) et « Les plus joués » (lancés au moins deux fois). Douze styles d’icônes au choix (Boutique ▸ Icônes des dossiers). Le style « Classique » prend la couleur de la console et montre jusqu'à trois jaquettes qui dépassent, le sigle, le nombre de jeux et l'icône de l'émulateur.

- **A** ouvre le dossier (puis lance le jeu), **B** ou Retour revient aux dossiers.
- Dans un dossier, **L2 / R2** passent à la console voisine.
- Le bouton Home ramène à la racine.

## Jaquettes sans ScreenScraper et jeux multi-disques

- À chaque scan, les images déjà présentes sont reprises si elles portent **le même nom que la ROM** : dans `covers/`, `media/covers/`, `boxart/`, `images/` ou à côté du jeu, ainsi que dans `ES-DE/downloaded_media/<console>/covers/`. Il faut avoir accordé « Accès à tous les fichiers ».
- Si une liste `.m3u` existe, les disques qu'elle regroupe (nommés « (Disc 1) », « (Disc 2) »…) sont masqués. Sans liste, chaque disque est affiché avec son numéro.

## Statistiques de jeu

Chaque lancement (appli, jeu ou ROM) est compté. L'écran du haut affiche sous le nom du jeu « Lancé 3 fois · il y a 2 h ». Les ROMs lancées entrent aussi dans les récents, donc Y les relance. Les chiffres sont gardés dans les préférences de l'appli (clé `stats`).

## Scraper de jaquettes (ScreenScraper)

Télécharge une jaquette pour les jeux de l'onglet Jeux et pour les ROMs (grand écran : la jaquette garde ses proportions et sert de fond flouté). Elle remplace l'icône sur les tuiles.

**Mise en route** (onglet Réglages) :

1. **Identifiants ScreenScraper** : saisis `devid` et `devpassword` (identifiants *développeur*, à demander à l'équipe de screenscraper.fr — ils ne sont pas fournis avec l'app). Le compte utilisateur (identifiant + mot de passe) est facultatif mais relève les limites de requêtes. Ils sont enregistrés en clair dans les préférences de l'app.
2. **Scraper les jaquettes (N)** : lance le téléchargement ; A l'arrête. Progression dans l'en-tête et dans le tile.
3. **Supprimer les jaquettes** : efface tout et permet de recommencer.

**Comment ça marche** : recherche du jeu par son nom dans ScreenScraper, et on ne garde un résultat que si son nom correspond vraiment (nom identique, ou commençant par le nôtre). Mieux vaut pas de jaquette qu'une mauvaise. Les jeux introuvables sont mémorisés pour ne pas être redemandés ; changer les identifiants les remet en jeu. Les requêtes sont espacées de 1,2 s (limite de l'API).

**À savoir** :
- ScreenScraper est une base orientée rétro et consoles : les jeux Android récents peuvent être absents, tout dépend du jeu.
- Les émulateurs (Cemu, Dolphin…) ne sont pas scrapés : une jaquette de jeu sur l'icône d'un émulateur n'aurait pas de sens.
- Les jaquettes sont stockées dans le dossier privé de l'app (`files/covers`).

## Compiler l'APK

1. Installe **Android Studio** (version récente) et ouvre le dossier `ThorHome`.
2. Laisse la synchronisation Gradle se terminer (télécharge les dépendances).
3. Menu **Build ▸ Build Bundle(s) / APK(s) ▸ Build APK(s)**.
4. L'APK est dans `app/build/outputs/apk/debug/app-debug.apk`.

En ligne de commande (le wrapper Gradle est inclus ; il faut le SDK Android installé) :

```
./gradlew assembleDebug       # APK dans app/build/outputs/apk/debug/
./gradlew assembleRelease     # APK dans app/build/outputs/apk/release/
```

L'APK release est signé avec la clé debug, il s'installe donc directement.

## Installer sur la Thor

- Copie l'APK sur la console et installe-le (autoriser les sources inconnues), ou : `adb install app-debug.apk`
- Appuie sur **Home** → choisis **Thor Home** → **Toujours**.
  Sinon : onglet **Réglages ▸ Launcher par défaut**.

## Commandes manette

| Bouton | Action |
|---|---|
| D-pad / stick | Naviguer |
| **A** | Lancer |
| **X** | Marquer l'app comme jeu / app (retient le choix) |
| **L1 / R1** | Changer d'onglet |
| **L2 / R2** | Filtrer les jeux par console (onglet Jeux) |
| **Y** | Relancer le dernier jeu |
| **Select** | Ajouter / retirer des favoris (★, affichés en premier) |
| **Start** | Masquer l'app sélectionnée (réaffichage : Réglages ▸ Apps masquées) |
| **Home** | Retour à l'onglet Jeux |

## Réglages (onglet Réglages)

- **Jeux écran haut** : ON = les jeux s'ouvrent sur l'écran du haut, OFF = sur l'écran du bas.
- **Home → écran haut** : ON = le bouton Home remet aussi la vitrine sur l'écran du haut (par défaut OFF, pour ne pas masquer un jeu en cours).

- **Inverser les écrans** : échange les rôles (interface ↔ vitrine) si la détection automatique ne convient pas.
- **Apps masquées** : affiche le nombre d'apps masquées avec Start ; A les réaffiche toutes.
- **Sons** : bruitages de navigation et de validation (sons système Android ; ils dépendent du réglage « Sons au toucher » d'Android).
- **Taille des tuiles** : 96 / 120 / 150 — plus petit = plus de colonnes.

## Détection des jeux

Une app est classée « jeu » si Android la déclare comme jeu, ou si elle est reconnue comme émulateur / app de jeu par `Emulators.kt` :

- **Reconnaissance par nom de paquet** (RetroArch, Lemuroid, PPSSPP, Dolphin, Cemu, AetherSX2/NetherSX2/ARMSX2, aPS3e, DuckStation, ePSXe, Vita3K, Citra/Lime3DS/Azahar, melonDS, DraStic, NooDS, mGBA, My Boy!, Pizza Boy, Mupen64Plus, Flycast, Redream, Yabasanshiro, MAME4droid, yuzu/Eden/Sudachi/Citron/Skyline, Winlator, GameNative, GameHub, ScummVM, DOSBox, Moonlight, Steam Link, GeForce Now, Xbox Cloud, séries .emu…).
- **Reconnaissance par nom d'appli** (mots-clés) pour attraper les forks et variantes dont le paquet est inconnu, et un filtre générique pour les noms contenant « emulator », « émulateur » ou « .emu ».
- Le système émulé s'affiche sur l'écran du haut (ex. « Émulateur Switch »).

Pour ajouter un émulateur : ajoute son préfixe de paquet ou un mot-clé dans `Emulators.kt`. Tu peux aussi corriger à la main avec **X**.

## Structure

```
app/src/main/java/com/thor/home/
  HomeState.kt     état partagé, liste des apps, lancement, gestion des 2 écrans
  MainActivity.kt  écran du bas (launcher / Home)
  BottomScreen.kt  interface : onglets, grille, réglages
  TopActivity.kt   écran du haut
  TopScreen.kt     vitrine : jeu sélectionné + récents
  Common.kt        thème, couleurs, mode immersif
```

## Personnaliser

- Couleurs : `Common.kt` (Bg, BgDeep, Panel, Accent…).
- Émulateurs reconnus : `gamePrefixes` dans `HomeState.kt`.
- Taille des tuiles : `GridCells.Adaptive(120.dp)` dans `BottomScreen.kt`.
