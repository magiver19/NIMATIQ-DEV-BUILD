package com.example.domain.model

/** Metadata observed in the APK artifact, never inferred from the selected keystore profile. */
data class ApkArtifactSnapshot(
    val applicationId: String,
    val versionName: String,
    val versionCode: Long?,
    val certificateSha256: String,
    val artifactSha256: String,
    /** VALID only when a signature verifier such as apksigner reports success. */
    val signatureStatus: String
)

data class ApkCompatibilityResult(
    val status: String,
    val message: String,
    val warnings: List<String> = emptyList()
)

object ApkCompatibility {
    const val STATUS_COMPATIBLE = "COMPATIBLE"
    const val STATUS_WARNING = "WARNING"
    const val STATUS_NOT_VERIFIED = "NOT_VERIFIED"
    const val STATUS_NO_REFERENCE = "NO_REFERENCE"

    fun compare(reference: ApkArtifactSnapshot?, candidate: ApkArtifactSnapshot): ApkCompatibilityResult {
        if (reference == null) {
            return ApkCompatibilityResult(
                STATUS_NO_REFERENCE,
                "Primeira build registrada para esta base; ainda não há APK anterior para comparar."
            )
        }

        val warnings = mutableListOf<String>()
        if (candidate.applicationId.isBlank()) warnings += "Não foi possível ler o applicationId do APK novo."
        else if (reference.applicationId.isNotBlank() && candidate.applicationId != reference.applicationId) {
            warnings += "O applicationId do APK novo é diferente da referência; o Android pode tratá-lo como outro app."
        }

        if (candidate.signatureStatus == "INVALID" || candidate.signatureStatus == "UNSIGNED") {
            warnings += "A assinatura do APK não passou na verificação criptográfica."
        } else if (candidate.signatureStatus != "VALID") {
            warnings += "A assinatura do APK não pôde ser verificada criptograficamente."
        }
        if (reference.signatureStatus != "VALID") {
            warnings += "A assinatura da referência também não foi verificada criptograficamente; a comparação do certificado é apenas informativa."
        }

        val candidateCert = normalizeFingerprint(candidate.certificateSha256)
        val referenceCert = normalizeFingerprint(reference.certificateSha256)
        if (candidateCert.isBlank()) warnings += "Não foi possível ler o SHA-256 do certificado do APK novo."
        else if (referenceCert.isNotBlank() && candidateCert != referenceCert) {
            warnings += "O certificado de assinatura é diferente da referência; o Android pode recusar a atualização por cima."
        }

        val candidateCode = candidate.versionCode
        val referenceCode = reference.versionCode
        if (candidateCode == null) warnings += "Não foi possível ler o versionCode do APK novo."
        else if (referenceCode != null && referenceCode > 0L && candidateCode <= referenceCode) {
            warnings += "O versionCode não aumentou em relação à referência; o Android normalmente exige um valor maior para atualizar."
        }

        if (warnings.isNotEmpty()) {
            return ApkCompatibilityResult(STATUS_WARNING, warnings.joinToString(" "), warnings)
        }
        if (candidate.applicationId.isBlank() || candidateCert.isBlank() || candidateCode == null || candidate.signatureStatus != "VALID") {
            return ApkCompatibilityResult(STATUS_NOT_VERIFIED, "Os metadados foram lidos, mas não foi possível confirmar a compatibilidade completa.")
        }

        val versionNote = if (reference.versionName.isNotBlank() && candidate.versionName != reference.versionName) {
            " O versionName mudou de ${reference.versionName} para ${candidate.versionName}."
        } else ""
        return ApkCompatibilityResult(
            STATUS_COMPATIBLE,
            "Pacote e certificado coincidem e o versionCode aumentou.$versionNote"
        )
    }

    fun normalizeFingerprint(value: String): String = value
        .filterNot { it == ':' || it.isWhitespace() }
        .lowercase()
}
