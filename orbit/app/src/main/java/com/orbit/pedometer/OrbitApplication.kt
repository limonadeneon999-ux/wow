package com.orbit.pedometer

import android.app.Application
import android.os.StrictMode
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
        enableStrictModeInDebug()
        container = AppContainer(this)
        TrackingNotifications.ensureChannels(this)
        initMapEngine()
    }

    /**
     * En debug uniquement : signale dans le journal tout accès disque ou
     * réseau sur le fil principal. Aucune pénalité de plantage, aucune trace
     * en release, aucun coût mesurable pour l'utilisateur.
     */
    private fun enableStrictModeInDebug() {
        if (!BuildConfig.DEBUG) return
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .penaltyLog()
                .build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .penaltyLog()
                .build(),
        )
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
