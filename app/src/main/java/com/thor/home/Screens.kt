package com.thor.home

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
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

    /**
     * Appelé par la fenêtre qui a la manette : si c'est la vitrine, on la repasse à l'interface.
     * Rien n'est fait si l'interface n'est pas affichée (un jeu ou une appli la recouvre).
     */
    fun focusInterface(from: Activity) {
        val other = shownInterface(from) ?: return
        from.window.decorView.postDelayed({
            if (other.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) runCatching {
                other.getSystemService(ActivityManager::class.java)?.appTasks
                    ?.firstOrNull { it.taskInfo.taskId == other.taskId }
                    ?.moveToFront()
            }
        }, 150)
    }

    /** L'interface affichée sur l'autre écran, vue depuis la vitrine ; null sinon. */
    fun shownInterface(from: Activity): ComponentActivity? {
        if (HomeState.isInterfaceDisplay(from)) return null
        return listOfNotNull<ComponentActivity>(main.get(), top.get()).firstOrNull {
            it !== from && !it.isDestroyed && !it.isFinishing && HomeState.isInterfaceDisplay(it) &&
                it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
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
