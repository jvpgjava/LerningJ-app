package br.org.educacao.mobile.features.creator.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.org.educacao.mobile.core.network.userMessage
import br.org.educacao.mobile.core.platform.openUrl
import br.org.educacao.mobile.features.creator.data.CreatorRepository
import br.org.educacao.mobile.features.creator.data.formatSize

@Composable
fun CreatorCourseScreen(
    repository: CreatorRepository,
    courseId: String,
) {
    val viewModel: CreatorCourseViewModel = viewModel(
        key = courseId,
        factory = viewModelFactory {
            initializer { CreatorCourseViewModel(repository, courseId) }
        },
    )
    val state by viewModel.state.collectAsState()
    // Abre a URL assinada (15 min) no navegador do sistema quando ela chega.
    LaunchedEffect(state.download) {
        state.download?.let {
            openUrl(it.downloadUrl)
            viewModel.consumeDownload()
        }
    }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(text = "Métricas e materiais", style = MaterialTheme.typography.headlineMedium)
        when {
            state.isLoading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            state.error != null && state.metrics == null -> Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text = state.error!!.userMessage(), style = MaterialTheme.typography.bodyLarge)
                Button(onClick = viewModel::refresh, modifier = Modifier.padding(top = 12.dp)) {
                    Text("Tentar novamente")
                }
            }

            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize().padding(top = 12.dp),
            ) {
                state.metrics?.let { metrics ->
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text("Matrículas: ${metrics.enrollments} (${metrics.activeEnrollments} ativas)")
                                Text("Conclusões: ${metrics.completions}")
                                Text("Progresso médio: ${metrics.averageProgressPercent.toInt()}%")
                                Text("Aulas: ${metrics.lessons}")
                                Text("Materiais validados: ${metrics.materialsValidated}")
                                Text("Materiais em quarentena: ${metrics.materialsQuarantined}")
                            }
                        }
                    }
                }
                item {
                    Text(text = "Materiais", style = MaterialTheme.typography.titleLarge)
                }
                if (state.materials.isEmpty()) {
                    item { Text("Nenhum material neste curso.") }
                }
                items(state.materials, key = { it.id }) { material ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(text = material.fileName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${material.mimeType} · ${formatSize(material.sizeBytes)} · ${material.status}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            // Só material VALIDATED tem download (o backend nega o resto).
                            if (material.status == "VALIDATED") {
                                OutlinedButton(
                                    onClick = { viewModel.requestDownload(material.id) },
                                    enabled = state.downloadingMaterialId != material.id,
                                ) {
                                    Text(
                                        if (state.downloadingMaterialId == material.id) {
                                            "Gerando link…"
                                        } else {
                                            "Baixar"
                                        },
                                    )
                                }
                            } else {
                                Text(
                                    text = "Download indisponível enquanto o material não estiver validado.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
                if (state.indexStatus.isNotEmpty()) {
                    item {
                        Text(text = "Status de indexação", style = MaterialTheme.typography.titleLarge)
                    }
                    items(state.indexStatus, key = { it.materialId }) { status ->
                        Text(
                            text = "${status.fileName}: ${status.indexStatus}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
        if (state.error != null && state.metrics != null) {
            Text(
                text = state.error!!.userMessage(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
