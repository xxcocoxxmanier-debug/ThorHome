package com.thor.home

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.OnBackPressedCallback
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

/** Écran du bas : le launcher (bouton Home). */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemBars()

        // Sur un launcher, "Retour" ne doit rien faire
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        setContent { ThorTheme { RoleScreen() } }

        if (savedInstanceState == null) HomeState.startTopScreen(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Bouton Home pressé : retour à l'onglet Jeux
        HomeState.goHome()
        if (HomeState.homeBringsTop.value) HomeState.startTopScreen(this)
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
