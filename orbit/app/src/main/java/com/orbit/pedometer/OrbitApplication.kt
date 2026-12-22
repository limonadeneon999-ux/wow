package com.orbit.pedometer

import android.app.Application
import com.orbit.pedometer.core.AppContainer
import com.orbit.pedometer.sensor.TrackingNotifications
import com.orbit.pedometer.ui.map.OsmMapStyle
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil
import com.orbit.pedometer.core.OrbitLog

class OrbitApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        TrackingNotifications.ensureChannels(this)
        initMapEngine()
    }

    /**
     * MapLibre demande un User-Agent identifiant l'application : c'est une
     * exigence de la politique d'usage des tuiles OpenStreetMap.
     */
    private fun initMapEngine() {
        runCatching {
            MapLibre.getInstance(this)
            HttpRequestUtil.setOkHttpClient(
                OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        chain.proceed(
                            chain.request().newBuilder()
                                .header("User-Agent", OsmMapStyle.USER_AGENT)
                                .build(),
                        )
                    }
                    .build(),
            )
        }.onFailure { OrbitLog.w("OrbitApplication", "Carte indisponible", it) }
    }
}
