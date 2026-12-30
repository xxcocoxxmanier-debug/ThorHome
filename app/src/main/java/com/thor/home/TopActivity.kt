package com.thor.home

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent

/** Écran du haut : vitrine du jeu sélectionné + derniers lancés. */
class TopActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemBars()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        setContent { ThorTheme { RoleScreen() } }
    }

    override fun onStart() {
        super.onStart()
        Widgets.start(this)
    }

    override fun onStop() {
        Widgets.stop(this)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        Screens.register(this)
        claimGamepad()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (forwardGamepad(event)) return true
        wakeGamepad(event)
        return super.dispatchKeyEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
            Screens.focusInterface(this)
        }
    }
}
