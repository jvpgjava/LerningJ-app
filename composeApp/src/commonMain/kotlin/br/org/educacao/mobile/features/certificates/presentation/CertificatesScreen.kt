package br.org.educacao.mobile.features.certificates.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.org.educacao.mobile.core.network.userMessage
import br.org.educacao.mobile.core.platform.sharePdf
import br.org.educacao.mobile.core.platform.shareText
import br.org.educacao.mobile.features.certificates.data.CertificateRepository

@Composable
fun CertificatesScreen(
    repository: CertificateRepository,
) {
    val viewModel: CertificatesViewModel = viewModel(factory = viewModelFactory {
        initializer { CertificatesViewModel(repository) }
    })
    val state by viewModel.state.collectAsState()
    val selected = state.selected
    if (selected != null) {
        CertificateDetailContent(
            state = state,
            onBack = { viewModel.clearSelection() },
            onToggleShared = { viewModel.setShared(selected.id, !selected.shared) },
            onDownloadPdf = { viewModel.downloadPdf(selected.id) },
            onShareText = { viewModel.shareText()?.let { shareText(it) } },
            onSharePdf = {
                viewModel.downloadedPdf?.let { sharePdf(it, "certificado-${selected.id}.pdf") }
            },
        )
        return
    }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text = "Meus certificados", style = MaterialTheme.typography.headlineSmall)
        if (state.isLoading) {
            CircularProgressIndicator()
            return
        }
        if (state.loginRequired) {
            Text("Faça login para ver seus certificados. O login no app (M02) ainda não está disponível.")
            return
        }
        state.error?.let { error ->
            Text(text = error.userMessage(), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { viewModel.refresh() }) { Text("Tentar novamente") }
        }
        if (state.certificates.isEmpty() && state.error == null) {
            Text("Você ainda não tem certificados.")
            return
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(state.certificates) { certificate ->
                Card(onClick = { viewModel.select(certificate.id) }, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(text = certificate.courseTitle, style = MaterialTheme.typography.titleMedium)
                        Text("Código: ${certificate.code}")
                        Text(
                            text = if (certificate.status == "ACTIVE") "Ativo" else "Revogado",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CertificateDetailContent(
    state: CertificatesUiState,
    onBack: () -> Unit,
    onToggleShared: () -> Unit,
    onDownloadPdf: () -> Unit,
    onShareText: () -> Unit,
    onSharePdf: () -> Unit,
) {
    val certificate = state.selected ?: return
    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Text("Voltar") }
        Text(text = certificate.courseTitle, style = MaterialTheme.typography.headlineSmall)
        Text("Código de verificação: ${certificate.code}")
        Text("Status: ${if (certificate.status == "ACTIVE") "Ativo" else "Revogado"}")
        Text("Emitido em: ${certificate.issuedAt}")
        certificate.revokedAt?.let { Text("Revogado em: $it") }
        Text(
            text = if (certificate.shared) {
                "Compartilhamento ativado: a verificação pública mostra o curso."
            } else {
                "Compartilhamento desativado: a verificação pública omite o curso."
            },
        )
        Button(onClick = onToggleShared, modifier = Modifier.fillMaxWidth()) {
            Text(if (certificate.shared) "Desativar compartilhamento" else "Ativar compartilhamento")
        }
        state.error?.let { error ->
            Text(text = error.userMessage(), color = MaterialTheme.colorScheme.error)
        }
        Button(onClick = onShareText, modifier = Modifier.fillMaxWidth()) {
            Text("Compartilhar código de verificação")
        }
        Button(
            onClick = onDownloadPdf,
            enabled = !state.isDownloading,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (state.isDownloading) "Baixando PDF…" else "Baixar PDF")
        }
        state.pdfSizeBytes?.let { size ->
            Text("PDF baixado: $size bytes.")
            Button(onClick = onSharePdf, modifier = Modifier.fillMaxWidth()) {
                Text("Compartilhar PDF")
            }
        }
        state.downloadError?.let { error ->
            Text(text = error.userMessage(), color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
fun VerifyCertificateScreen(
    repository: CertificateRepository,
) {
    val viewModel: VerifyCertificateViewModel = viewModel(factory = viewModelFactory {
        initializer { VerifyCertificateViewModel(repository) }
    })
    val state by viewModel.state.collectAsState()
    var code by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text = "Verificar certificado", style = MaterialTheme.typography.headlineSmall)
        Text("Verificação pública: informe o código de 12 caracteres do certificado.")
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            label = { Text("Código") },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { viewModel.verify(code) },
            enabled = !state.isLoading,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (state.isLoading) "Verificando…" else "Verificar")
        }
        state.error?.let { error ->
            Text(text = error.userMessage(), color = MaterialTheme.colorScheme.error)
        }
        state.verification?.let { verification ->
            Text(
                text = if (verification.valid) "Certificado válido." else "Certificado inválido.",
                style = MaterialTheme.typography.titleMedium,
            )
            Text("Status: ${verification.status}")
            verification.courseTitle?.let { Text("Curso: $it") }
            verification.issuedAt?.let { Text("Emitido em: $it") }
            if (verification.courseTitle == null && verification.valid) {
                Text("O curso não é exibido porque o compartilhamento não foi ativado.")
            }
        }
    }
}
