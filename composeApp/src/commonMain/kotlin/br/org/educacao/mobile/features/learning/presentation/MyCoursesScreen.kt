package br.org.educacao.mobile.features.learning.presentation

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.org.educacao.mobile.core.network.userMessage
import br.org.educacao.mobile.features.learning.data.Enrollment
import br.org.educacao.mobile.features.learning.data.EnrollmentRepository

@Composable
fun MyCoursesScreen(
    repository: EnrollmentRepository,
    onResume: (courseId: String, courseSlug: String, lessonId: String) -> Unit,
    onExploreCatalog: () -> Unit,
) {
    val viewModel: MyCoursesViewModel = viewModel(factory = viewModelFactory {
        initializer { MyCoursesViewModel(repository) }
    })
    val state by viewModel.state.collectAsState()
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(text = "Meus cursos", style = MaterialTheme.typography.headlineMedium)
        when {
            state.isLoading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            state.loginRequired -> Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Entre com sua conta para ver suas matrículas.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = "O login chega na fase M02; por enquanto esta tela aguarda a sessão.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Button(onClick = onExploreCatalog, modifier = Modifier.padding(top = 16.dp)) {
                    Text("Explorar o catálogo")
                }
            }

            state.error != null -> Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text = state.error!!.userMessage(), style = MaterialTheme.typography.bodyLarge)
                Button(onClick = viewModel::refresh, modifier = Modifier.padding(top = 12.dp)) {
                    Text("Tentar novamente")
                }
            }

            state.enrollments.isEmpty() -> Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Você ainda não está matriculado em nenhum curso.")
                Button(onClick = onExploreCatalog, modifier = Modifier.padding(top = 12.dp)) {
                    Text("Explorar o catálogo")
                }
            }

            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize().padding(top = 12.dp),
            ) {
                items(state.enrollments, key = { it.courseId }) { enrollment ->
                    EnrollmentCard(
                        enrollment = enrollment,
                        onResume = {
                            enrollment.lastLessonId?.let { lessonId ->
                                onResume(enrollment.courseId, enrollment.courseSlug, lessonId)
                            }
                        },
                        onCancel = { viewModel.cancel(enrollment.courseId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EnrollmentCard(
    enrollment: Enrollment,
    onResume: () -> Unit,
    onCancel: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = enrollment.courseTitle, style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Status: ${enrollment.status}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(
                progress = { (enrollment.progressPercent / 100).toFloat() },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "Progresso: ${enrollment.progressPercent.toInt()}%",
                style = MaterialTheme.typography.bodySmall,
            )
            if (enrollment.lastLessonId != null) {
                Button(onClick = onResume) { Text("Continuar de onde parei") }
            }
            OutlinedButton(onClick = onCancel) { Text("Cancelar matrícula") }
        }
    }
}
