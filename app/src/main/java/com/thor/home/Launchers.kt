package com.thor.home

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

/** Sous quelle forme l'émulateur attend le jeu. */
enum class Pass {
    URI,   // adresse Android « content:// » : fonctionne sans autorisation côté émulateur
    PATH,  // chemin du fichier : l'émulateur doit avoir lui-même accès au stockage
}

/** Comment ouvrir une ROM dans un émulateur : l'application et la façon de lui passer le fichier. */
class RomEmu(
    val pkg: String,                       // nom de paquet (les variantes « pkg.xxx » comptent aussi)
    vararg val cls: String,                // activités à essayer dans l'ordre (%p = nom du paquet installé)
    val action: String = Intent.ACTION_VIEW,
    val extra: String? = null,             // nom de l'extra qui reçoit le jeu ; sinon : « data » de l'intent
    val pass: Pass = Pass.URI,
    val mime: String? = null,
    val restart: Boolean = false,          // relance l'émulateur à neuf pour qu'il charge le nouveau jeu
) {
    fun matches(installed: String) = installed == pkg || installed.startsWith("$pkg.")
}

/**
 * Table des émulateurs par console. Les commandes viennent des configurations publiques de
 * Daijishō et du code des émulateurs (PPSSPP, Azahar, Cemu, Mupen64Plus AE, Flycast).
 * Elles n'ont pas été essayées avec les vrais émulateurs : si une console ne s'ouvre pas,
 * c'est ici qu'il faut ajuster.
 */
object RomLaunchers {
    private const val OCTET = "application/octet-stream"
    private const val ZIP = "application/zip"
    private const val MAIN = Intent.ACTION_MAIN

    private fun ppsspp(pkg: String) =
        RomEmu(pkg, "org.ppsspp.ppsspp.PpssppActivity", mime = OCTET, restart = true)

    private val psp = listOf(
        ppsspp("org.ppsspp.ppsspp"), ppsspp("org.ppsspp.ppssppgold"), ppsspp("org.ppsspp.ppsspplegacy"),
    )

    private const val CITRA = "org.citra.citra_emu.activities.EmulationActivity"
    private fun citra(pkg: String) =
        RomEmu(pkg, CITRA, "%p.activities.EmulationActivity", "org.citra.citra_emu.ui.EmulationActivity", mime = OCTET, restart = true)

    private val n3ds = listOf(
        citra("org.azahar_emu.azahar"),
        citra("io.github.azaharplus.android"),
        citra("io.github.rfandango.azahar"),
        citra("io.github.lime3ds.android"),
        citra("io.github.borked3ds.android"),
        citra("io.github.mandarine3ds.mandarine"),
        citra("org.gamerytb.lemonade"),
        citra("org.citra.citra_emu"),
        RomEmu("org.citra.emu", "org.citra.emu.ui.EmulationActivity", extra = "GamePath", pass = Pass.PATH, restart = true),
    )

    private fun dolphin(pkg: String, action: String = Intent.ACTION_VIEW, pass: Pass = Pass.URI) =
        RomEmu(pkg, "org.dolphinemu.dolphinemu.ui.main.MainActivity", action = action, extra = "AutoStartFile", pass = pass)

    private val dolphin = listOf(
        dolphin("org.dolphinemu.dolphinemu", MAIN),
        dolphin("org.dolphinemu.handheld"),
        dolphin("org.dolphinemu.mmjr"),
        dolphin("org.dolphinemu.mmjr3"),
        dolphin("org.mm.jr", pass = Pass.PATH),
        dolphin("org.mm.j", pass = Pass.PATH),
        dolphin("org.dolphinemu.primehack", MAIN),
        dolphin("org.shiiion.primehack", MAIN),
    )

    private fun aether(pkg: String) =
        RomEmu(pkg, "xyz.aethersx2.android.EmulationActivity", action = MAIN, extra = "bootPath", restart = true)

    private val ps2 = listOf(
        aether("xyz.aethersx2.android"),
        aether("xyz.aethersx2.custom"),
        aether("xyz.aethersx2.tturnip"),
        aether("xyz.aethersx2.cturnip"),
        RomEmu("come.nanodata.armsx2", "com.armsx2.Main", restart = true),
        RomEmu("com.armsx2", "com.armsx2.Main"),
        RomEmu("com.virtualapplications.play", "com.virtualapplications.play.ExternalLaunchActivity"),
    )
    private val ps1 = listOf(
        RomEmu(
            "com.github.stenzek.duckstation", "com.github.stenzek.duckstation.EmulationActivity",
            action = MAIN, extra = "bootPath", pass = Pass.PATH, restart = true,
        ),
        RomEmu("com.epsxe.ePSXe", "com.epsxe.ePSXe.ePSXe", action = MAIN, extra = "com.epsxe.ePSXe.isoName", pass = Pass.PATH, restart = true),
        RomEmu("com.emulator.fpse64", "com.emulator.fpse64.Main", pass = Pass.PATH, restart = true),
        RomEmu("com.emulator.fpse", "com.emulator.fpse.Main", pass = Pass.PATH, restart = true),
    )
    private val ps3 = listOf(
        RomEmu("aenu.aps3e", "aenu.aps3e.EmulatorActivity", action = "aenu.intent.action.APS3E", extra = "iso_uri"),
    )

    private const val MUPEN = "paulscode.android.mupen64plusae.SplashActivity"
    private val n64 = listOf(
        RomEmu("org.mupen64plusae.v3.fzurita", MUPEN),
        RomEmu("org.mupen64plusae.v3.alpha", MUPEN),
        RomEmu("org.mupen64plusae.turnip.pwnedbygary", MUPEN),
    )

    private fun pizza(pkg: String) =
        RomEmu(pkg, "$pkg.MainActivity", action = MAIN, extra = "rom_uri", restart = true)
    private fun explus(pkg: String, mime: String? = ZIP, pass: Pass = Pass.URI) =
        RomEmu(pkg, "com.imagine.BaseActivity", mime = mime, pass = pass)

    private val gba = listOf(
        pizza("it.dbtecno.pizzaboygbapro"),
        pizza("it.dbtecno.pizzaboygba"),
        RomEmu("com.fastemulator.gba", "com.fastemulator.gba.EmulatorActivity"),
        RomEmu("com.fastemulator.gbafree", "com.fastemulator.gba.EmulatorActivity", pass = Pass.PATH),
        explus("com.explusalpha.GbaEmu"),
    )
    private val gbc = listOf(
        pizza("it.dbtecno.pizzaboypro"),
        pizza("it.dbtecno.pizzaboy"),
        RomEmu("com.fastemulator.gbc", "com.fastemulator.gbc.EmulatorActivity"),
        RomEmu("com.fastemulator.gbcfree", "com.fastemulator.gbcfree.EmulatorActivity", pass = Pass.PATH),
        explus("com.explusalpha.GbcEmu"),
    )
    private val nds = listOf(
        melon("me.magnum.melonds.nightly", "me.magnum.melonds.nightly.LAUNCH_ROM"),
        melon("me.magnum.melonds.dev", "me.magnum.melonds.dev.LAUNCH_ROM"),
        melon("me.magnum.melonds", "me.magnum.melonds.LAUNCH_ROM"),
        RomEmu("com.dsemu.drastic", "com.dsemu.drastic.DraSticActivity", restart = true),
        RomEmu("com.hydra.noods", "com.hydra.noods.FileBrowser", action = MAIN, extra = "LaunchPath", pass = Pass.PATH),
    )

    private fun melon(pkg: String, action: String) =
        RomEmu(pkg, "me.magnum.melonds.ui.emulator.EmulatorActivity", action = action, extra = "uri")

    private fun nfc(pkg: String, activity: String) =
        RomEmu(pkg, activity, action = "android.nfc.action.TECH_DISCOVERED")
    private const val YUZU = "org.yuzu.yuzu_emu.activities.EmulationActivity"
    private val switch = listOf(
        nfc("dev.eden.eden_emulator", YUZU),
        nfc("dev.eden.eden_nightly", YUZU),
        nfc("dev.legacy.eden_emulator", YUZU),
        nfc("org.yuzu.yuzu_emu", YUZU),
        nfc("org.citron.citron_emu", "org.citron.citron_emu.activities.EmulationActivity"),
        nfc("org.sudachi.sudachi_emu", "org.sudachi.sudachi_emu.activities.EmulationActivity"),
        RomEmu("dev.suyu.suyu_emu", "dev.suyu.suyu_emu.activities.EmulationActivity"),
        RomEmu("skyline.emu", "emu.skyline.EmulationActivity"),
        RomEmu("org.stratoemu.strato", "org.stratoemu.strato.EmulationActivity"),
        RomEmu("org.kenjinx.android", "org.kenjinx.android.MainActivity", action = "org.kenjinx.android.LAUNCH_GAME", extra = "bootPath"),
    )

    private fun cemu(pkg: String) =
        RomEmu(pkg, "info.cemu.cemu.emulation.EmulationActivity", mime = OCTET, restart = true)
    private val wiiu = listOf(cemu("info.cemu.cemu"), cemu("info.cemu.cemuplus"))

    private val dreamcast = listOf(
        RomEmu("com.flycast.emulator", "com.flycast.emulator.MainActivity"),
        RomEmu("io.recompiled.redream", "io.recompiled.redream.MainActivity"),
    )
    private val saturn = listOf(
        RomEmu(
            "org.devmiyax.yabasanshioro2", "org.uoyabause.android.Yabause",
            extra = "org.uoyabause.android.FileNameUri", pass = Pass.PATH, restart = true,
        ),
        RomEmu("org.uoyabause.android", "org.uoyabause.android.Yabause", extra = "org.uoyabause.android.FileNameEx", pass = Pass.PATH, restart = true),
        explus("com.explusalpha.SaturnEmu", mime = null, pass = Pass.PATH),
    )

    private val md = listOf(explus("com.explusalpha.MdEmu"), pizza("it.dbtecno.pizzaboyscpro"))

    private val table: Map<String, List<RomEmu>> = mapOf(
        "psp" to psp,
        "gc" to dolphin,
        "wii" to dolphin,
        "wiiu" to wiiu,
        "ps1" to ps1,
        "ps2" to ps2,
        "ps3" to ps3,
        "nds" to nds,
        "switch" to switch,
        "n3ds" to n3ds,
        "dc" to dreamcast,
        "saturn" to saturn,
        "n64" to n64,
        "nes" to listOf(explus("com.explusalpha.NesEmu")),
        "snes" to listOf(explus("com.explusalpha.Snes9xPlus")),
        "gba" to gba,
        "gb" to gbc,
        "gbc" to gbc,
        "md" to md,
        "sms" to md,
        "gg" to md,
        "pce" to listOf(explus("com.PceEmu")),
        "a2600" to listOf(explus("com.explusalpha.A2600Emu", mime = null, pass = Pass.PATH)),
        "arcade" to listOf(RomEmu("com.seleuco.mame4droid", "com.seleuco.mame4droid.MAME4droid", restart = true)),
    )

    /** Cœur RetroArch à utiliser pour chaque console (téléchargé depuis RetroArch > Charger un cœur). */
    private val retroCores = mapOf(
        "nes" to "fceumm", "snes" to "snes9x", "n64" to "mupen64plus_next",
        "gb" to "gambatte", "gbc" to "gambatte", "gba" to "mgba", "nds" to "melonds",
        "ps1" to "pcsx_rearmed", "psp" to "ppsspp", "dc" to "flycast", "saturn" to "mednafen_saturn",
        "md" to "genesis_plus_gx", "sms" to "genesis_plus_gx", "gg" to "genesis_plus_gx",
        "pce" to "mednafen_pce_fast", "a2600" to "stella", "arcade" to "fbneo",
        "gc" to "dolphin", "wii" to "dolphin",
    )
    private val retroPkgs = listOf("com.retroarch.aarch64", "com.retroarch", "com.retroarch.ra32")

    /**
     * Le vrai chemin du fichier, reconstruit depuis l'identifiant du document
     * ("primary:Roms/gba/x.gba" -> /storage/emulated/0/Roms/gba/x.gba). Null si on n'y arrive pas.
     */
    fun realPath(uri: Uri): String? {
        if (uri.scheme == "file") return uri.path
        val id = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
        val vol = id.substringBefore(':', "")
        val rel = id.substringAfter(':', "")
        if (vol.isEmpty() || rel.isEmpty()) return null
        if (vol == "raw") return rel // dossier Téléchargements
        return if (vol == "primary") "/storage/emulated/0/$rel" else "/storage/$vol/$rel"
    }

    private fun retroArchPlan(rom: RomItem, installed: Set<String>, label: String, forced: String? = null): Plan {
        val core = retroCores[rom.system] ?: return Plan(message = "Aucun émulateur $label reconnu n'est installé")
        val pkg = (forced?.takeIf { it in installed } ?: retroPkgs.firstOrNull { it in installed })
            ?: return Plan(message = "Aucun émulateur $label trouvé (RetroArch non plus)")
        val path = realPath(Uri.parse(rom.uri)) ?: return Plan(message = "Chemin de la ROM introuvable pour RetroArch")
        val intent = Intent(MAIN).apply {
            setClassName(pkg, "com.retroarch.browser.retroactivity.RetroActivityFuture")
            putExtra("ROM", path)
            putExtra("LIBRETRO", "/data/data/$pkg/cores/${core}_libretro_android.so")
            putExtra("CONFIGFILE", "/storage/emulated/0/Android/data/$pkg/files/retroarch.cfg")
            putExtra("QUITFOCUS", "")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return Plan(listOf(intent))
    }

    /** Résultat : des intents à essayer dans l'ordre, ou un message expliquant pourquoi c'est impossible. */
    class Plan(val intents: List<Intent> = emptyList(), val message: String? = null)

    /**
     * Émulateurs installés qui savent ouvrir cette console (noms de paquet), RetroArch en dernier.
     * Sert au choix « émulateur par console » dans les réglages.
     */
    fun options(system: String, installed: Set<String>): List<String> {
        val out = ArrayList<String>()
        for (emu in table[system].orEmpty()) {
            installed.filter(emu::matches).sorted().forEach { if (it !in out) out.add(it) }
        }
        if (system in retroCores) retroPkgs.firstOrNull { it in installed }?.let { out.add(it) }
        return out
    }

    // Jeux faits de plusieurs fichiers : une adresse « content:// » ne donnerait accès qu'au premier
    private val multiFile = setOf("cue", "gdi", "m3u")

    /**
     * `preferred` : paquet choisi par l'utilisateur pour cette console (vide = automatique).
     * `restart` : faux quand on revient sur le dernier jeu lancé, pour ne pas perdre la partie en cours.
     */
    fun plan(rom: RomItem, installed: Set<String>, preferred: String = "", restart: Boolean = true): Plan {
        val label = RomSystems.byKey[rom.system]?.label ?: rom.system
        if (preferred in retroPkgs) return retroArchPlan(rom, installed, label, preferred)

        // L'émulateur choisi d'abord, sinon le premier installé dans l'ordre de la table
        val found = table[rom.system].orEmpty()
            .flatMap { emu -> installed.filter(emu::matches).sorted().map { emu to it } }
            .distinctBy { it.second }
        val (emu, pkg) = found.firstOrNull { it.second == preferred } ?: found.firstOrNull()
            // Aucun émulateur dédié installé : RetroArch peut dépanner pour les consoles qu'il gère
            ?: return retroArchPlan(rom, installed, label)

        val source = Uri.parse(rom.uri)
        val path = realPath(source)
        val ext = (path ?: rom.uri).substringAfterLast('.').lowercase()
        val asPath = path != null && (emu.pass == Pass.PATH || (ext in multiFile && rom.system == "dc"))
        // Fichier trouvé par « Chercher partout » : Android interdit les adresses « file:// »
        val shared = if (source.scheme == "file") RomProvider.uriFor(source.path.orEmpty()) else source
        val value = if (asPath) path.orEmpty() else shared.toString()

        val intents = emu.cls.map { cls ->
            Intent(emu.action).apply {
                setClassName(pkg, cls.replace("%p", pkg))
                val extra = emu.extra
                if (extra != null) {
                    putExtra(extra, value)
                } else {
                    val data = if (asPath) Uri.parse(path) else shared
                    if (emu.mime != null && !asPath) setDataAndType(data, emu.mime) else setData(data)
                }
                if (emu.action == Intent.ACTION_VIEW) addCategory(Intent.CATEGORY_DEFAULT)
                // Le clipData sert à donner à l'émulateur le droit de lire le jeu
                if (!asPath) clipData = ClipData.newRawUri("rom", shared)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (restart && emu.restart) addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
        }
        return Plan(intents)
    }
}
