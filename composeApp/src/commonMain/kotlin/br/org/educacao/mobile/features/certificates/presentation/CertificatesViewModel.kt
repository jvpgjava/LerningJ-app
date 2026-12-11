package br.org.educacao.mobile.features.certificates.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.features.certificates.data.Certificate
import br.org.educacao.mobile.features.certificates.data.CertificateRepository
import br.org.educacao.mobile.features.certificates.data.CertificateVerification
import br.org.educacao.mobile.features.certificates.data.certificateShareText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CertificatesUiState(
    val certificates: List<Certificate> = emptyList(),
    val selected: Certificate? = null,
    val isLoading: Boolean = false,
    val isDownloading: Boolean = false,
    val pdfSizeBytes: Int? = null,
    val error: ApiError? = null,
    val downloadError: ApiError? = null,
    val loginRequired: Boolean = false,
)

class CertificatesViewModel(
    private val repository: CertificateRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(CertificatesUiState(isLoading = true))
    val state: StateFlow<CertificatesUiState> = _state.asStateFlow()

    /** Bytes do último PDF baixado, só em memória, para o share sheet nativo. */
    var downloadedPdf: ByteArray? = null
        private set

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, loginRequired = false) }
            when (val result = repository.myCertificates()) {
                is ApiResult.Success -> _state.update {
                    it.copy(certificates = result.value, isLoading = false)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        isLoading = false,
                        error = result.error,
                        loginRequired = result.error == ApiError.Unauthorized,
                    )
                }
            }
        }
    }

    fun select(certificateId: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, pdfSizeBytes = null) }
            downloadedPdf = null
            when (val result = repository.certificate(certificateId)) {
                is ApiResult.Success -> _state.update {
                    it.copy(selected = result.value, isLoading = false)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        isLoading = false,
                        error = result.error,
                        loginRequired = result.error == ApiError.Unauthorized,
                    )
                }
            }
        }
    }

    fun clearSelection() {
        downloadedPdf = null
        _state.update { it.copy(selected = null, pdfSizeBytes = null, downloadError = null) }
    }

    /** Opt-in/out de compartilhamento; sem ele a verificação pública omite o curso. */
    fun setShared(certificateId: String, shared: Boolean) {
        viewModelScope.launch {
            when (val result = repository.setShared(certificateId, shared)) {
                is ApiResult.Success -> _state.update { state ->
                    state.copy(
                        selected = result.value,
                        certificates = state.certificates.map {
                            if (it.id == certificateId) result.value else it
                        },
                    )
                }
                is ApiResult.Failure -> _state.update { it.copy(error = result.error) }
            }
        }
    }

    fun downloadPdf(certificateId: String) {
        viewModelScope.launch {
            _state.update { it.copy(isDownloading = true, downloadError = null) }
            when (val result = repository.downloadPdf(certificateId)) {
                is ApiResult.Success -> {
                    downloadedPdf = result.value
                    _state.update {
                        it.copy(isDownloading = false, pdfSizeBytes = result.value.size)
                    }
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(isDownloading = false, downloadError = result.error)
                }
            }
        }
    }

    fun shareText(): String? = _state.value.selected?.let { certificateShareText(it) }
}

data class VerifyCertificateUiState(
    val verification: CertificateVerification? = null,
    val isLoading: Boolean = false,
    val error: ApiError? = null,
)

/** Verificação pública por código; não exige login. */
class VerifyCertificateViewModel(
    private val repository: CertificateRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(VerifyCertificateUiState())
    val state: StateFlow<VerifyCertificateUiState> = _state.asStateFlow()

    fun verify(code: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, verification = null) }
            when (val result = repository.verify(code.trim())) {
                is ApiResult.Success -> _state.update {
                    it.copy(verification = result.value, isLoading = false)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(isLoading = false, error = result.error)
                }
            }
        }
    }
}
