package com.orbit.pedometer.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class StorageInfoTest {

    @Test
    fun `la taille totale additionne base et brouillons`() {
        val info = StorageInfo(days = 42, databaseBytes = 12_000L, draftBytes = 3_000L)
        assertEquals(15_000L, info.totalBytes)
        assertEquals(0L, StorageInfo.EMPTY.totalBytes)
        assertEquals(0, StorageInfo.EMPTY.days)
    }

    @Test
    fun `les tailles sont formatees en francais`() {
        assertEquals("0 o", formatFileSize(0L))
        assertEquals("512 o", formatFileSize(512L))
        assertEquals("1,0 Ko", formatFileSize(1_024L))
        assertEquals("1,5 Mo", formatFileSize(1_572_864L))
    }
}
