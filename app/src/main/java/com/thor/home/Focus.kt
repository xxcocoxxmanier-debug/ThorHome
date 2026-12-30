package com.thor.home

import android.app.Activity
import android.app.ActivityManager
import android.view.KeyEvent

/*
 * La Thor a deux écrans, donc deux fenêtres : Android n'envoie les boutons qu'à une seule.
 * La vitrine ne doit pas être rendue « non focalisable » : quand Android lui donne la manette
 * (bouton Accueil, toucher, retour d'un jeu), les boutons n'arrivaient nulle part et Android
 * déclarait que l'application ne répondait plus. Elle la repasse à l'interface à la place.
 */

/** Sur la vitrine, un bouton de manette ne fait que rendre la manette à l'interface. */
fun Activity.forwardGamepad(event: KeyEvent): Boolean {
    if (HomeState.isInterfaceDisplay(this) || event.keyCode == KeyEvent.KEYCODE_HOME) return false
    val gamepad = KeyEvent.isGamepadButton(event.keyCode) ||
        event.keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_CENTER ||
        event.keyCode == KeyEvent.KEYCODE_BACK
    if (gamepad && event.action == KeyEvent.ACTION_DOWN) Screens.focusInterface(this)
    return gamepad
}

/** Donne la manette à l'écran de l'interface, un instant après son affichage. */
fun Activity.claimGamepad() {
    if (!HomeState.isInterfaceDisplay(this)) return
    window.decorView.postDelayed({
        if (!isFinishing && !isDestroyed) runCatching {
            getSystemService(ActivityManager::class.java)?.appTasks
                ?.firstOrNull { it.taskInfo.taskId == taskId }
                ?.moveToFront()
        }
    }, 700)
}

/** Après un toucher, Android est en « mode tactile » : le premier bouton remet le curseur. */
fun Activity.wakeGamepad(event: KeyEvent) {
    if (event.action != KeyEvent.ACTION_DOWN) return
    val gamepad = KeyEvent.isGamepadButton(event.keyCode) ||
        event.keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_CENTER
    if (gamepad && window.decorView.isInTouchMode) {
        window.decorView.requestFocusFromTouch()
        HomeState.restoreFocus?.invoke()
    }
}
