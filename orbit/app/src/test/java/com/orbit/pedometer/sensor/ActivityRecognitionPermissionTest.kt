package com.orbit.pedometer.sensor

import android.Manifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Ordre des demandes de permission selon la version d'Android. */
class ActivityRecognitionPermissionTest {
    @Test
    fun `avant Android 10 aucune permission de suivi n'est demandee`() {
        assertNull(ActivityRecognitionPermission.firstRequest(sdkInt = 26))
        assertNull(ActivityRecognitionPermission.firstRequest(sdkInt = 28))
    }

    @Test
    fun `depuis Android 10 la reconnaissance d'activite est demandee`() {
        assertEquals(
            Manifest.permission.ACTIVITY_RECOGNITION,
            ActivityRecognitionPermission.firstRequest(sdkInt = 29),
        )
        assertEquals(
            Manifest.permission.ACTIVITY_RECOGNITION,
            ActivityRecognitionPermission.firstRequest(sdkInt = 34),
        )
    }

    @Test
    fun `Android 13 demande la notification apres la reconnaissance d'activite`() {
        assertEquals(
            Manifest.permission.POST_NOTIFICATIONS,
            ActivityRecognitionPermission.followUp(sdkInt = 33, activityGranted = true),
        )
        assertEquals(
            Manifest.permission.POST_NOTIFICATIONS,
            ActivityRecognitionPermission.followUp(sdkInt = 34, activityGranted = true),
        )
    }

    @Test
    fun `la notification n'est pas demandee sans la reconnaissance d'activite`() {
        assertNull(ActivityRecognitionPermission.followUp(sdkInt = 34, activityGranted = false))
    }

    @Test
    fun `avant Android 13 la notification est accordee d'office`() {
        assertNull(ActivityRecognitionPermission.followUp(sdkInt = 32, activityGranted = true))
    }
}
