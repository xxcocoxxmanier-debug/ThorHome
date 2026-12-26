package com.thor.home

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

/** Thor Home est-il l'écran d'accueil choisi dans Android ? */
private fun isDefaultHome(ctx: Context): Boolean {
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val found = ctx.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
    return found?.activityInfo?.packageName == ctx.packageName
}

/** Guide du premier démarrage : les jeux, l'apparence, puis l'écran d'accueil. */
@Composable
fun WelcomeDialog(onPickFolder: () -> Unit, onFolderStyles: () -> Unit, onThemes: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val roms by HomeState.romItems.collectAsStateWithLifecycle()
    // Relu chaque seconde : on revient des réglages Android avec la case cochée
    val access by produceState(Environment.isExternalStorageManager()) {
        while (true) {
            delay(1_000)
            value = Environment.isExternalStorageManager()
        }
    }
    val isHome by produceState(isDefaultHome(ctx)) {
        while (true) {
            delay(1_000)
            value = isDefaultHome(ctx)
        }
    }
    val first = remember { FocusRequester() }
    AutoFocus(first)

    DialogFrame("Bienvenue sur Thor Home", onDismiss) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Tes jeux", color = Accent, fontSize = 13.sp)
            ChoiceRow(
                if (access) "🛰️  Chercher mes jeux partout" else "🔓  Autoriser l'accès aux fichiers",
                focusRequester = first,
                trailing = if (roms.isNotEmpty()) "✓ ${roms.size} jeux" else if (access) "✓ autorisé" else "",
            ) { HomeState.scanStorage() }
            ChoiceRow("📁  Ou choisir mon dossier de ROMs", trailing = "›", onClick = onPickFolder)
            Text("Apparence", color = Accent, fontSize = 13.sp)
            ChoiceRow("🗂️  Style des dossiers de consoles", trailing = "›", onClick = onFolderStyles)
            ChoiceRow("🎨  Choisir un thème", trailing = "›", onClick = onThemes)
            Text("Écran d'accueil", color = Accent, fontSize = 13.sp)
            ChoiceRow("🏠  Mettre Thor Home par défaut", trailing = if (isHome) "✓" else "›") {
                openSettings(ctx, Settings.ACTION_HOME_SETTINGS)
            }
        }
        ChoiceRow("✅  C'est parti", onClick = onDismiss)
        Text("Ce guide reste disponible dans Réglages › Système.", color = Muted, fontSize = 11.sp)
    }
}
