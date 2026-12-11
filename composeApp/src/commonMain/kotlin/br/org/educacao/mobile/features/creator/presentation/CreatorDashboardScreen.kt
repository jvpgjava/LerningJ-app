package br.org.educacao.mobile.features.creator.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import br.org.educacao.mobile.features.creator.data.Dashboard

@Composable
fun CreatorDashboardScreen(
    repository: CreatorRepository,
    onCourseClick: (String) -> Unit,
) {
    val viewModel: CreatorDashboardViewModel = viewModel(factory = viewModelFactory {
        initializer { CreatorDashboardViewModel(repository) }
    })
    val state by viewModel.state.collectAsState()
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(text = "Creator Studio", style = MaterialTheme.typography.headlineMedium)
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
                    text = "Entre com sua conta para ver o Creator Studio.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = "O login chega na fase M02; por enquanto esta tela aguarda a sessão.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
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

            state.dashboard != null -> DashboardContent(
                dashboard = state.dashboard!!,
                onCourseClick = onCourseClick,
            )
        }
    }
}

@Composable
private fun DashboardContent(dashboard: Dashboard, onCourseClick: (String) -> Unit) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(top = 12.dp),
    ) {
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CountChip("Rascunhos", dashboard.draft)
                CountChip("Em revisão", dashboard.inReview)
                CountChip("Aprovados", dashboard.approved)
                CountChip("Publicados", dashboard.published)
                CountChip("Arquivados", dashboard.archived)
                CountChip("Revisões pendentes", dashboard.pendingReviews)
                CountChip("Matrículas", dashboard.totalEnrollments)
                CountChip("Conclusões", dashboard.totalCompletions)
            }
        }
        item {
            Text(text = "Cursos recentes", style = MaterialTheme.typography.titleLarge)
        }
        if (dashboard.recentCourses.isEmpty()) {
            item { Text("Nenhum curso ainda. A criação de cursos é feita pela web.") }
        }
        items(dashboard.recentCourses, key = { it.id }) { course ->
            Card(
                onClick = { onCourseClick(course.id) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(text = course.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Status: ${course.status}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CountChip(label: String, value: Long) {
    Card {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = value.toString(), style = MaterialTheme.typography.titleMedium)
            Text(text = label, style = MaterialTheme.typography.bodySmall)
        }
    }
}
