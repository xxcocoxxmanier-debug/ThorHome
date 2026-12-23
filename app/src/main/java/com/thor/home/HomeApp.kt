package com.thor.home

import android.app.Application
import android.os.StrictMode

class HomeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Les ROMs trouvées dans tout le stockage sont passées aux émulateurs par adresse file://.
        // Android refuse par défaut d'envoyer une telle adresse à une autre appli : on lève ce garde-fou.
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().build())
        HomeState.init(this)
    }
}
