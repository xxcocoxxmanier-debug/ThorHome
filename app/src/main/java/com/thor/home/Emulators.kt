package com.thor.home

/**
 * Base de détection des émulateurs et apps de jeu Android.
 * Chaque règle associe des préfixes de nom de paquet et des mots-clés de nom d'appli
 * à une description du système émulé. Pour ajouter un émulateur : ajoute une ligne ici.
 *
 * Ordre : les préfixes de paquet sont testés d'abord (très fiables), puis les mots-clés du nom
 * affiché. Les règles les plus précises doivent donc passer avant les plus générales.
 */
object Emulators {

    private class Rule(val subtitle: String, val packages: List<String>, val labels: List<String>) {
        val labelRegexes = labels.map { Regex("\\b${Regex.escape(it)}\\b") }
    }

    private val rules = listOf(
        Rule(
            "Émulateur multi-systèmes",
            listOf(
                "com.retroarch", "org.libretro", "com.libretro", "com.swordfish.lemuroid",
                "com.explusalpha", "com.johnemulators", "com.portableandroid.classicboy",
            ),
            listOf(
                "retroarch", "retro arch", "lemuroid", "classicboy", "mednafen",
                "johnnes", "johnsnes", "johngba", "johngbc",
            ),
        ),
        Rule(
            "Émulateur Switch",
            listOf(
                "org.yuzu", "dev.eden", "org.sudachi", "org.citron", "org.uzuy",
                "dev.suyu", "skyline.emu", "org.stratoemu", "org.ryujinx", "dev.legacy.yuzu", "org.kenjinx",
            ),
            listOf("yuzu", "eden", "sudachi", "citron", "skyline", "suyu", "strato", "uzuy", "ryujinx", "kenjinx", "kenji-nx"),
        ),
        Rule(
            "Émulateur GameCube / Wii",
            listOf("org.dolphinemu", "org.shiiion.primehack"),
            // "dolphin" seul est évité : il matcherait Dolphin Browser
            listOf("dolphin emulator", "dolphin mmjr", "mmjr"),
        ),
        Rule(
            "Émulateur Wii U",
            listOf("info.cemu"),
            listOf("cemu"),
        ),
        Rule(
            "Émulateur Xbox / Xbox 360",
            listOf("jp.xemu", "aenu.xenia", "org.xenia"),
            listOf("xemu", "xenia", "xbox emulator"),
        ),
        Rule(
            "Émulateur PS2",
            listOf("xyz.aethersx2", "com.virtualapplications.play", "com.armsx2", "come.nanodata.armsx2"),
            listOf("aethersx2", "nethersx2", "armsx2", "pcsx2", "play! ps2", "ps2"),
        ),
        Rule(
            "Émulateur PS3",
            listOf("aenu.aps3e", "org.rpcs3"),
            listOf("aps3e", "rpcs3", "ps3"),
        ),
        Rule(
            "Émulateur PS4",
            listOf("org.shadps4", "com.shadps4"),
            listOf("shadps4", "ps4"),
        ),
        Rule(
            "Émulateur PS1",
            listOf("com.github.stenzek.duckstation", "com.epsxe", "com.emulator.fpse", "org.mednafen.psx"),
            listOf("duckstation", "epsxe", "fpse", "pcsx", "psx", "ps1"),
        ),
        Rule(
            "Émulateur PSP",
            listOf("org.ppsspp"),
            listOf("ppsspp", "psp"),
        ),
        Rule(
            "Émulateur PS Vita",
            listOf("org.vita3k"),
            listOf("vita3k", "ps vita", "psvita"),
        ),
        Rule(
            "Émulateur 3DS",
            listOf("org.citra", "io.github.lime3ds", "org.azahar_emu", "io.github.mandarine3ds", "com.panda3ds", "org.mandarine", "io.github.borked3ds"),
            listOf("citra", "lime3ds", "azahar", "mandarine", "panda3ds", "borked3ds", "3ds"),
        ),
        Rule(
            "Émulateur Nintendo DS",
            listOf("me.magnum.melonds", "com.dsemu.drastic", "com.hydra.noods", "com.opendoorstudios.ds4droid"),
            listOf("melonds", "drastic", "noods", "nds", "nds4droid", "desmume", "ds4droid"),
        ),
        Rule(
            "Émulateur Game Boy / GBA",
            listOf("io.mgba", "com.fastemulator", "it.dbtecno", "com.mgba", "com.explusalpha.gbaemu"),
            listOf("mgba", "my boy", "pizza boy", "gba", "gbc", "game boy", "gameboy", "visualboyadvance", "vba"),
        ),
        Rule(
            "Émulateur Nintendo 64",
            listOf("org.mupen64plusae", "paulscode.android.mupen64plusae", "emu.project64"),
            listOf("mupen64plus", "mupen", "m64plus", "project64", "n64"),
        ),
        Rule(
            "Émulateur NES / Super Nintendo",
            listOf("com.snes9x", "com.androidemu.snes", "com.androidemu.nes", "com.nostalgiaemulators"),
            listOf("snes9x", "snes", "super nintendo", "nes", "famicom", "fceux", "supafaust", "bsnes"),
        ),
        Rule(
            "Émulateur Sega (Mega Drive, Master System…)",
            listOf("com.explusalpha.mdemu", "com.explusalpha.mdemu2"),
            listOf("sega genesis", "mega drive", "megadrive", "gensplus", "genesis plus", "md.emu", "master system", "game gear", "sega cd", "kega"),
        ),
        Rule(
            "Émulateur Dreamcast",
            listOf("com.flycast", "com.reicast", "io.recompiled.redream"),
            listOf("flycast", "redream", "reicast", "dreamcast"),
        ),
        Rule(
            "Émulateur Saturn",
            listOf("org.devmiyax", "org.uoyabause", "org.yabause"),
            listOf("yabasanshiro", "yabause", "saturn.emu", "sega saturn"),
        ),
        Rule(
            "Émulateur PC Engine",
            listOf("com.explusalpha.pceemu"),
            listOf("pce.emu", "pc engine", "turbografx", "tg16"),
        ),
        Rule(
            "Émulateur arcade / Neo Geo",
            listOf("com.seleuco", "com.explusalpha.neoemu"),
            listOf("mame4droid", "mame4all", "mame", "fbneo", "final burn", "fba", "neogeo", "neo geo", "neo.emu", "kawaks"),
        ),
        Rule(
            "Émulateur consoles portables rétro",
            listOf("com.explusalpha.ngpemu", "com.explusalpha.lynxemu", "com.explusalpha.swanemu"),
            listOf("ngp.emu", "neo geo pocket", "atari lynx", "lynx.emu", "wonderswan", "swan.emu", "virtual boy", "red viper", "game & watch"),
        ),
        Rule(
            "Émulateur Atari / micro-ordinateurs",
            listOf("com.explusalpha.a2600emu", "com.explusalpha.c64emu", "com.explusalpha.msxemu", "com.cloanto"),
            listOf(
                "2600.emu", "stella emulator", "atari", "c64", "commodore", "amiga", "uae4arm", "uae4all", "winuae",
                "msx", "zx spectrum", "amstrad", "coleco", "intellivision",
            ),
        ),
        Rule(
            "Émulateur 3DO",
            listOf("com.fourdo", "org.fourdo"),
            listOf("4do", "3do"),
        ),
        Rule(
            "Émulateur PC-98 / X68000 / FM Towns",
            listOf("com.github.np2kai", "com.sashka.np2", "com.github.kuroyuki.px68k", "org.px68k"),
            listOf("np2kai", "np2", "neko project", "px68k", "x68000", "pc-98", "pc98", "fm towns"),
        ),
        Rule(
            "Émulateur Apple / Macintosh",
            listOf("com.apple2emu"),
            listOf("apple ii", "apple2", "basilisk", "sheepshaver", "minivmac", "mini vmac"),
        ),
        Rule(
            "Émulateur N-Gage / Symbian / Java ME",
            listOf("com.github.eka2l1", "ru.playsoftware.j2meloader", "org.recompile.freej2me"),
            listOf("eka2l1", "n-gage", "ngage", "j2me", "freej2me", "jl-mod"),
        ),
        Rule(
            "Console fantôme (PICO-8, TIC-80…)",
            listOf("com.nesbox.tic", "com.lexaloffle"),
            listOf("pico-8", "pico8", "tic-80", "voxatron", "love2d", "lövr"),
        ),
        Rule(
            "Émulateur Famicom Disk / Sharp / autres consoles japonaises",
            listOf("com.emulator.famicomdisk"),
            listOf("famicom disk", "sharp x1", "sg-1000", "sg1000", "colecovision"),
        ),
        Rule(
            "PC / Windows sur Android",
            listOf("com.winlator", "app.gamenative", "com.xj.winemu", "com.antutu.ABenchMark.gamehub"),
            listOf("winlator", "gamenative", "gamehub", "gamehub lite", "bannerhub", "mobox", "exagear", "box64"),
        ),
        Rule(
            "DOS / jeux point & click",
            listOf("org.scummvm", "com.fishstix.dosbox", "bruenor.magicbox"),
            listOf("scummvm", "dosbox", "magic dosbox"),
        ),
        Rule(
            "Streaming de jeux",
            listOf("com.limelight", "com.valvesoftware.steamlink", "com.nvidia.geforcenow", "com.microsoft.xcloud", "com.moonlight_stream", "com.playstation.remoteplay"),
            listOf("moonlight", "artemis", "steam link", "geforce now", "greenlight", "remote play", "xbox cloud"),
        ),
    )

    // Nom générique d'émulateur : "GBA.emu", "Emu", "Emulator", "Émulateur"…
    private val genericLabel = Regex("(\\.emu\\b|\\bemu\\b|emulat|émulat)")

    // Nom de paquet qui contient un segment "emu" ou "emulation" (ex. com.truc.emu.app)
    private val genericPkg = Regex("(^|[._])(emu|emulation|emulator)([._]|$)")

    /**
     * Renvoie une description du type "Émulateur Switch" si l'application est reconnue
     * comme émulateur ou app de jeu, sinon null.
     */
    fun detect(pkg: String, label: String): String? {
        val lower = label.lowercase()
        for (rule in rules) {
            if (rule.packages.any { pkg.startsWith(it) }) return rule.subtitle
        }
        for (rule in rules) {
            if (rule.labelRegexes.any { it.containsMatchIn(lower) }) return rule.subtitle
        }
        if (genericLabel.containsMatchIn(lower) || pkg.contains("emulator") || genericPkg.containsMatchIn(pkg)) {
            return "Émulateur"
        }
        return null
    }
}
