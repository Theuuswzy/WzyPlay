package com.wzyplay.store.platform

import org.junit.Assert.assertEquals
import org.junit.Test

class ApkInspectionReportTest {

    private fun report(
        sensitive: List<String> = emptyList(),
        signatureMatch: Boolean? = null,
    ) = ApkInspectionReport(
        packageName = "com.example.app",
        versionName = "1.0",
        versionCode = 1L,
        minSdk = 23,
        targetSdk = 35,
        abis = listOf("arm64-v8a"),
        permissions = sensitive,
        sensitivePermissions = sensitive,
        certSha256 = "AA:BB",
        signatureMatchesInstalled = signatureMatch,
    )

    @Test
    fun signatureMismatchHasHighestPriority() {
        val result = report(
            sensitive = listOf("android.permission.CAMERA"),
            signatureMatch = false,
        )
        assertEquals("Assinatura divergente", result.securityLabel)
        assertEquals(
            "A assinatura difere da versão instalada. O Android pode impedir a atualização.",
            result.securityExplanation,
        )
    }

    @Test
    fun sensitivePermissionsRequireReviewButAreNotDeclaredMalware() {
        val result = report(sensitive = listOf("android.permission.CAMERA"))
        assertEquals("Requer revisão", result.securityLabel)
        assert(result.securityExplanation.contains("Confira se fazem sentido"))
    }

    @Test
    fun noLocalFindingsDoesNotClaimThePackageIsSafe() {
        val result = report()
        assertEquals("Sem alertas locais", result.securityLabel)
        assert(result.securityExplanation.contains("não substitui uma análise antivírus"))
    }
}
