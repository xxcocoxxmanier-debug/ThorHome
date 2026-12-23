package com.thor.home

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import java.lang.ref.WeakReference

/**
 * Thor Home a au plus deux fenêtres : une par écran. Android en exige une par écran, mais il ne
 * doit jamais y en avoir deux empilées sur le même : c'est ce qui est vérifié ici.
 */
object Screens {
    private var main = WeakReference<MainActivity>(null)
    private var top = WeakReference<TopActivity>(null)

    private fun Activity.displayIdOrNull(): Int? = runCatching { display?.displayId }.getOrNull()

    fun register(activity: Activity) {
        if (activity is MainActivity) main = WeakReference(activity)
        if (activity is TopActivity) top = WeakReference(activity)
        removeDuplicate()
    }

    private fun removeDuplicate() {
        val m = main.get()?.takeUnless { it.isDestroyed || it.isFinishing } ?: return
        val t = top.get()?.takeUnless { it.isDestroyed || it.isFinishing } ?: return
        val where = m.displayIdOrNull() ?: return
        if (where != t.displayIdOrNull()) return
        // Les deux sur le même écran : on ferme la seconde et on la rouvre sur l'autre
        t.finish()
        top = WeakReference(null)
        m.window.decorView.postDelayed({ if (!m.isDestroyed) HomeState.startTopScreen(m) }, 500)
    }

    /** Texte d'aide au dépannage : écrans vus par Android et fenêtre affichée sur chacun. */
    fun report(context: Context): String {
        val dm = context.getSystemService(DisplayManager::class.java) ?: return "Écrans illisibles"
        val screens = dm.displays.joinToString(" · ") {
            "n°${it.displayId} ${it.mode.physicalWidth}×${it.mode.physicalHeight}"
        }
        val m = main.get()?.takeUnless { it.isDestroyed }?.displayIdOrNull()
        val t = top.get()?.takeUnless { it.isDestroyed }?.displayIdOrNull()
        return "Écrans : $screens — accueil sur n°${m ?: "?"}, second sur n°${t ?: "aucun"}"
    }
}
