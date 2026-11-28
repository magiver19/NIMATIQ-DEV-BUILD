package com.example

import com.example.domain.model.ApkArtifactSnapshot
import com.example.domain.model.ApkCompatibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkCompatibilityTest {
    private val reference = ApkArtifactSnapshot(
        applicationId = "com.example.sport",
        versionName = "1.0",
        versionCode = 1,
        certificateSha256 = "AA:BB:CC",
        artifactSha256 = "old-apk-hash",
        signatureStatus = "VALID"
    )

    @Test
    fun `first build has no reference and remains informational`() {
        val result = ApkCompatibility.compare(null, reference)
        assertEquals(ApkCompatibility.STATUS_NO_REFERENCE, result.status)
        assertTrue(result.message.contains("Primeira build"))
    }

    @Test
    fun `same package and certificate with greater version is compatible`() {
        val result = ApkCompatibility.compare(reference, reference.copy(versionName = "1.1", versionCode = 2))
        assertEquals(ApkCompatibility.STATUS_COMPATIBLE, result.status)
        assertTrue(result.message.contains("versionName mudou"))
    }

    @Test
    fun `package mismatch warns rather than failing build`() {
        val result = ApkCompatibility.compare(reference, reference.copy(applicationId = "com.other.sport", versionCode = 2))
        assertEquals(ApkCompatibility.STATUS_WARNING, result.status)
        assertTrue(result.warnings.any { it.contains("applicationId") })
    }

    @Test
    fun `certificate mismatch warns rather than failing build`() {
        val result = ApkCompatibility.compare(reference, reference.copy(certificateSha256 = "11:22:33", versionCode = 2))
        assertEquals(ApkCompatibility.STATUS_WARNING, result.status)
        assertTrue(result.warnings.any { it.contains("certificado") })
    }

    @Test
    fun `same or older version code warns`() {
        for (code in listOf(1L, 0L)) {
            val result = ApkCompatibility.compare(reference, reference.copy(versionCode = code))
            assertEquals(ApkCompatibility.STATUS_WARNING, result.status)
            assertTrue(result.warnings.any { it.contains("versionCode") })
        }
    }

    @Test
    fun `signature not cryptographically verified is not reported compatible`() {
        val result = ApkCompatibility.compare(reference, reference.copy(versionCode = 2, signatureStatus = "UNVERIFIED"))
        assertEquals(ApkCompatibility.STATUS_WARNING, result.status)
        assertTrue(result.warnings.any { it.contains("verificada criptograficamente") })
    }

    @Test
    fun `unverified reference keeps comparison informational`() {
        val result = ApkCompatibility.compare(
            reference.copy(signatureStatus = "UNVERIFIED"),
            reference.copy(versionCode = 2)
        )
        assertEquals(ApkCompatibility.STATUS_WARNING, result.status)
        assertTrue(result.warnings.any { it.contains("assinatura da referência") })
    }
}
