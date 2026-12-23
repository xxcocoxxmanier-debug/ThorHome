package com.thor.home

import android.app.Activity
import android.app.ActivityManager
import android.view.KeyEvent
import android.view.WindowManager

/*
 * La Thor a deux écrans, donc deux fenêtres : Android n'envoie les boutons qu'à une seule.
 * La vitrine est rendue « non focalisable » pour que la manette aille toujours à l'interface.
 */

fun Activity.setShowcaseWindow(showcase: Boolean) {
    if (showcase) window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
    else window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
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
