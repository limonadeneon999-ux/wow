package com.orbit.pedometer.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ApkFingerprintTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `l empreinte correspond au sha-256 connu de abc`() {
        val file = tempFolder.newFile("abc.bin")
        file.writeText("abc")
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            ApkFingerprint.sha256(file),
        )
    }

    @Test
    fun `un fichier absent ou vide ne produit pas d empreinte`() {
        assertNull(ApkFingerprint.sha256(File(tempFolder.root, "absent.bin")))
        assertNull(ApkFingerprint.sha256(tempFolder.newFile("vide.bin")))
    }

    @Test
    fun `la forme courte est lisible par un humain`() {
        val fingerprint = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        assertEquals("BA78 16BF 8F01 CFEA", ApkFingerprint.short(fingerprint))
        assertNull(ApkFingerprint.short(null))
        assertNull(ApkFingerprint.short("abc"))
    }
}
