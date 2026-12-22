package com.orbit.pedometer.sensor

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SensorJournalTest {

    private val context: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `le journal de debug enregistre et exporte les lignes`() {
        SensorJournal.clear(context)
        SensorJournal.record(context, "counter value=42")
        SensorJournal.record(context, "detector count=1")
        val out = ByteArrayOutputStream()
        val lines = SensorJournal.export(context, out)
        assertEquals(2, lines)
        assertTrue(out.toString().contains("counter value=42"))
    }

    @Test
    fun `le journal se nettoie`() {
        SensorJournal.record(context, "ligne")
        SensorJournal.clear(context)
        assertTrue(!SensorJournal.file(context).exists())
        assertEquals(0, SensorJournal.export(context, ByteArrayOutputStream()))
    }
}
