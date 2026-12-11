package br.org.educacao.mobile.features.paths.presentation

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
import br.org.educacao.mobile.features.paths.data.PathRepository

@Composable
fun PathsScreen(
    repository: PathRepository,
    onPathClick: (String) -> Unit,
) {
    val viewModel: PathsViewModel = viewModel(factory = viewModelFactory {
        initializer { PathsViewModel(repository) }
    })
    val state by viewModel.state.collectAsState()
    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text = "Trilhas", style = MaterialTheme.typography.headlineSmall)
        if (state.isLoading) {
            CircularProgressIndicator()
            return
        }
        state.error?.let { error ->
            Text(text = error.userMessage(), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { viewModel.refresh() }) { Text("Tentar novamente") }
        }
        if (state.paths.isEmpty() && state.error == null) {
            Text("Nenhuma trilha publicada.")
            return
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(state.paths) { path ->
                Card(onClick = { onPathClick(path.id) }, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(text = path.title, style = MaterialTheme.typography.titleMedium)
                        path.description?.let { Text(it) }
                    }
                }
            }
        }
    }
}

@Composable
fun PathDetailScreen(
    repository: PathRepository,
    pathId: String,
) {
    val viewModel: PathDetailViewModel = viewModel(factory = viewModelFactory {
        initializer { PathDetailViewModel(repository, pathId) }
    })
    val state by viewModel.state.collectAsState()
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var portfolioUrl by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.isLoading && state.path == null) {
            CircularProgressIndicator()
            return
        }
        if (state.loginRequired) {
            Text("Faça login para ver o detalhe da trilha. O login no app (M02) ainda não está disponível.")
            return
        }
        state.error?.let { error ->
            Text(text = error.userMessage(), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { viewModel.refresh() }) { Text("Tentar novamente") }
        }
        val path = state.path ?: return
        Text(text = path.title, style = MaterialTheme.typography.headlineSmall)
        path.description?.let { Text(it) }
        state.progress?.let { progress ->
            Text("Progresso geral: ${progress.overallPercent}%")
            progress.courses.forEach { course ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(course.courseTitle ?: course.courseId)
                        Text(
                            text = when {
                                course.completed -> "Concluído • ${course.progressPercent}%"
                                course.enrolled -> "Em andamento • ${course.progressPercent}%"
                                else -> "Não matriculado"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        state.courses.forEach { course ->
            course.prerequisiteCourseId?.let { prerequisite ->
                Text(
                    text = "Curso ${course.courseId} exige conclusão de $prerequisite.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Text(text = "Entregar projeto", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Título") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Descrição (opcional)") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = portfolioUrl,
            onValueChange = { portfolioUrl = it },
            label = { Text("URL do portfólio (https://)") },
            modifier = Modifier.fillMaxWidth(),
        )
        state.submitError?.let { error ->
            Text(text = error.userMessage(), color = MaterialTheme.colorScheme.error)
        }
        Button(
            onClick = { viewModel.submitProject(title, description.ifBlank { null }, portfolioUrl) },
            enabled = !state.isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (state.isSubmitting) "Enviando…" else "Entregar projeto")
        }
        state.submission?.let { submission ->
            Text("Projeto entregue: ${submission.status}")
            submission.feedback?.let { Text("Feedback: $it") }
        }
    }
}
