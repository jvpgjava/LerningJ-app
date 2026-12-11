package br.org.educacao.mobile.features.certificates.data

import kotlinx.serialization.Serializable

/**
 * DTOs de certificados (E08), campo a campo com o education-service
 * (CertificateResponses) e o openapi.yaml. A verificação por código é
 * pública e mínima (sem e-mail ou dados desnecessários); o título do
 * curso só aparece quando há opt-in de compartilhamento.
 */
@Serializable
data class Certificate(
    val id: String,
    val userId: String,
    val courseId: String,
    val courseTitle: String,
    val courseSlug: String,
    val code: String,
    val status: String,
    val shared: Boolean = false,
    val issuedAt: String,
    val revokedAt: String? = null,
)

@Serializable
data class CertificateVerification(
    val code: String,
    val valid: Boolean,
    val status: String,
    val courseTitle: String? = null,
    val issuedAt: String? = null,
    val shared: Boolean = false,
)

@Serializable
data class ShareCertificateRequest(
    val shared: Boolean,
)

/** Texto compartilhado pelo share sheet nativo; não inventa URL pública. */
fun certificateShareText(certificate: Certificate): String =
    "Certificado LearningJ: ${certificate.courseTitle} — código de verificação ${certificate.code}."
