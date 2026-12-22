package com.orbit.pedometer

import android.app.Application
import com.orbit.pedometer.core.AppContainer
import com.orbit.pedometer.sensor.TrackingNotifications

class OrbitApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        TrackingNotifications.ensureChannels(this)
    }
}
