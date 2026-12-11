package br.org.educacao.mobile.features.certificates.presentation

import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.features.certificates.data.Certificate
import br.org.educacao.mobile.features.certificates.data.CertificateRepository
import br.org.educacao.mobile.features.certificates.data.CertificateVerification
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CertificatesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun certificate(shared: Boolean = false) = Certificate(
        id = "cert1",
        userId = "u1",
        courseId = "c1",
        courseTitle = "Kotlin Básico",
        courseSlug = "kotlin-basico",
        code = "ABC123DEF456",
        status = "ACTIVE",
        shared = shared,
        issuedAt = "2026-12-11T12:00:00Z",
    )

    private class FakeRepository(
        var listResult: ApiResult<List<Certificate>> = ApiResult.Success(emptyList()),
        var detailResult: ApiResult<Certificate> = ApiResult.Success(
            Certificate("cert1", "u1", "c1", "Kotlin Básico", "kotlin-basico", "ABC123DEF456", "ACTIVE", false, "2026-12-11T12:00:00Z"),
        ),
        var pdfResult: ApiResult<ByteArray> = ApiResult.Success(ByteArray(128)),
        var verifyResult: ApiResult<CertificateVerification> = ApiResult.Success(
            CertificateVerification("ABC123DEF456", true, "ACTIVE", null, "2026-12-11T12:00:00Z", false),
        ),
    ) : CertificateRepository {
        var lastShared: Boolean? = null

        override suspend fun myCertificates(): ApiResult<List<Certificate>> = listResult
        override suspend fun certificate(certificateId: String): ApiResult<Certificate> = detailResult
        override suspend fun downloadPdf(certificateId: String): ApiResult<ByteArray> = pdfResult
        override suspend fun setShared(certificateId: String, shared: Boolean): ApiResult<Certificate> {
            lastShared = shared
            return ApiResult.Success(
                Certificate("cert1", "u1", "c1", "Kotlin Básico", "kotlin-basico", "ABC123DEF456", "ACTIVE", shared, "2026-12-11T12:00:00Z"),
            )
        }
        override suspend fun verify(code: String): ApiResult<CertificateVerification> = verifyResult
    }

    @Test
    fun listLoadsMyCertificates() = runTest(testDispatcher) {
        val repo = FakeRepository(listResult = ApiResult.Success(listOf(certificate())))
        val viewModel = CertificatesViewModel(repo)
        advanceUntilIdle()
        assertEquals(1, viewModel.state.value.certificates.size)
        assertEquals("ABC123DEF456", viewModel.state.value.certificates.first().code)
    }

    @Test
    fun listWithoutAuthSetsLoginRequired() = runTest(testDispatcher) {
        val repo = FakeRepository(listResult = ApiResult.Failure(ApiError.Unauthorized))
        val viewModel = CertificatesViewModel(repo)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.loginRequired)
    }

    @Test
    fun selectLoadsDetailAndShareTextMentionsCode() = runTest(testDispatcher) {
        val viewModel = CertificatesViewModel(FakeRepository())
        advanceUntilIdle()
        viewModel.select("cert1")
        advanceUntilIdle()
        assertEquals("Kotlin Básico", viewModel.state.value.selected?.courseTitle)
        val text = viewModel.shareText()
        assertTrue(text?.contains("ABC123DEF456") == true)
        assertTrue(text?.contains("Kotlin Básico") == true)
    }

    @Test
    fun setSharedUpdatesDetailAndList() = runTest(testDispatcher) {
        val repo = FakeRepository(listResult = ApiResult.Success(listOf(certificate())))
        val viewModel = CertificatesViewModel(repo)
        advanceUntilIdle()
        viewModel.select("cert1")
        advanceUntilIdle()
        viewModel.setShared("cert1", true)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.selected?.shared == true)
        assertTrue(viewModel.state.value.certificates.first().shared)
        assertEquals(true, repo.lastShared)
    }

    @Test
    fun downloadPdfStoresBytesAndSize() = runTest(testDispatcher) {
        val viewModel = CertificatesViewModel(FakeRepository())
        advanceUntilIdle()
        viewModel.select("cert1")
        advanceUntilIdle()
        viewModel.downloadPdf("cert1")
        advanceUntilIdle()
        assertEquals(128, viewModel.state.value.pdfSizeBytes)
        assertEquals(128, viewModel.downloadedPdf?.size)
    }

    @Test
    fun downloadFailureSurfacesDownloadError() = runTest(testDispatcher) {
        val repo = FakeRepository(pdfResult = ApiResult.Failure(ApiError.Network))
        val viewModel = CertificatesViewModel(repo)
        advanceUntilIdle()
        viewModel.downloadPdf("cert1")
        advanceUntilIdle()
        assertEquals(ApiError.Network, viewModel.state.value.downloadError)
        assertNull(viewModel.state.value.pdfSizeBytes)
    }

    @Test
    fun verifyReturnsPublicVerification() = runTest(testDispatcher) {
        val viewModel = VerifyCertificateViewModel(FakeRepository())
        viewModel.verify("ABC123DEF456")
        advanceUntilIdle()
        val verification = viewModel.state.value.verification
        assertTrue(verification?.valid == true)
        assertEquals("ACTIVE", verification?.status)
        assertNull(verification?.courseTitle)
    }

    @Test
    fun verifyFailureSurfacesError() = runTest(testDispatcher) {
        val repo = FakeRepository(
            verifyResult = ApiResult.Failure(ApiError.Http(404)),
        )
        val viewModel = VerifyCertificateViewModel(repo)
        viewModel.verify("INEXISTENTE")
        advanceUntilIdle()
        assertEquals(ApiError.Http(404), viewModel.state.value.error)
        assertNull(viewModel.state.value.verification)
    }
}
