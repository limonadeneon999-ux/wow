package com.carstudio.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProfileTest {

    @Test
    fun profileSavesAppliesAndDeletes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("car_studio_profiles", Context.MODE_PRIVATE).edit().clear().apply()
        val state = CarState(context)

        state.update { it.copy(layout = "focus", weatherCity = "Lyon") }
        assertTrue(state.saveProfile("Bureau"))
        assertEquals(1, state.profiles.size)

        state.update { it.copy(layout = "dock", weatherCity = "Paris") }
        assertTrue(state.applyProfile("Bureau"))
        assertEquals("focus", state.settings.layout)
        assertEquals("Lyon", state.settings.weatherCity)

        state.deleteProfile("Bureau")
        assertTrue(state.profiles.isEmpty())
    }

    @Test
    fun profileSurvivesANewInstance() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("car_studio_profiles", Context.MODE_PRIVATE).edit().clear().apply()
        val first = CarState(context)
        first.update { it.copy(theme = it.theme.copy(preset = "ivoire", scheme = "day")) }
        first.saveProfile("Jour")

        val second = CarState(context)
        assertEquals(1, second.profiles.size)
        second.applyProfile("Jour")
        assertEquals("ivoire", second.settings.theme.preset)
        assertEquals("day", second.settings.theme.scheme)
    }

    @Test
    fun blankNameIsRejected() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val state = CarState(context)
        assertTrue(!state.saveProfile("   "))
    }
}
