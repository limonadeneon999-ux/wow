package dev.cellguard.app

import android.app.Application
import dev.cellguard.app.di.AppContainer

class CellGuardApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.start()
    }
}
