package com.orbit.pedometer.sensor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.orbit.pedometer.OrbitApplication
import com.orbit.pedometer.core.OrbitLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Relance le suivi après un redémarrage. Android peut refuser le démarrage d'un
 * service de premier plan depuis BOOT_COMPLETED : dans ce cas le suivi reprend
 * simplement à la prochaine ouverture de l'application, sans perte de données
 * (le capteur est cumulatif depuis le démarrage).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }
        val application = context.applicationContext as? OrbitApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val settings = application.container.settingsRepository.current()
                val allowed =
                    !settings.trackingPaused &&
                        ActivityRecognitionPermission.isGranted(context) &&
                        SensorSupport.hasStepCounter(context)
                if (allowed) StepTrackingService.start(context)
            } catch (error: Exception) {
                OrbitLog.e("OrbitBoot", "Reprise du suivi impossible", error)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
