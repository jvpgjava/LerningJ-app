package br.org.educacao.mobile.features.catalog.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.userMessage
import br.org.educacao.mobile.features.catalog.data.CatalogRepository
import br.org.educacao.mobile.features.catalog.data.CourseLevel
import br.org.educacao.mobile.features.catalog.data.CourseSort
import br.org.educacao.mobile.features.catalog.data.CourseSummary

@Composable
fun CatalogScreen(
    repository: CatalogRepository,
    onCourseClick: (String) -> Unit,
) {
    val viewModel: CatalogViewModel = viewModel(factory = viewModelFactory {
        initializer { CatalogViewModel(repository) }
    })
    val state by viewModel.state.collectAsState()
    CatalogContent(state = state, viewModel = viewModel, onCourseClick = onCourseClick)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogContent(
    state: CatalogUiState,
    viewModel: CatalogViewModel,
    onCourseClick: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(text = "Catálogo de cursos", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::onQueryChange,
            label = { Text("Buscar cursos") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { viewModel.search() }),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        ) {
            FilterChip(
                selected = state.selectedCategory == null,
                onClick = { viewModel.selectCategory(null) },
                label = { Text("Todas as categorias") },
            )
            state.categories.forEach { category ->
                FilterChip(
                    selected = state.selectedCategory == category.slug,
                    onClick = { viewModel.selectCategory(category.slug) },
                    label = { Text(category.name) },
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) {
            FilterChip(
                selected = state.selectedLevel == null,
                onClick = { viewModel.selectLevel(null) },
                label = { Text("Todos os níveis") },
            )
            CourseLevel.entries.forEach { level ->
                FilterChip(
                    selected = state.selectedLevel == level,
                    onClick = { viewModel.selectLevel(level) },
                    label = { Text(levelLabel(level)) },
                )
            }
        }
        var sortExpanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(
            expanded = sortExpanded,
            onExpandedChange = { sortExpanded = it },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) {
            OutlinedTextField(
                value = sortLabel(state.sort),
                onValueChange = {},
                readOnly = true,
                label = { Text("Ordenar por") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sortExpanded) },
                modifier = Modifier.menuAnchor(
                    androidx.compose.material3.ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                ).fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                CourseSort.entries.forEach { sort ->
                    DropdownMenuItem(
                        text = { Text(sortLabel(sort)) },
                        onClick = {
                            viewModel.selectSort(sort)
                            sortExpanded = false
                        },
                    )
                }
            }
        }
        when {
            state.isLoading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            state.error != null && state.courses.isEmpty() -> ErrorState(
                error = state.error,
                onRetry = viewModel::refresh,
            )

            state.courses.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { Text("Nenhum curso publicado encontrado.") }

            else -> LazyColumn(
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.courses, key = { it.id }) { course ->
                    CourseCard(course = course, onClick = { onCourseClick(course.slug) })
                }
                if (state.isLoadingMore) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) { CircularProgressIndicator() }
                    }
                } else if (state.hasMore) {
                    item {
                        TextButton(
                            onClick = viewModel::loadMore,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Carregar mais (${state.courses.size} de ${state.total})") }
                    }
                }
            }
        }
        if (state.error != null && state.courses.isNotEmpty()) {
            Text(
                text = state.error.userMessage(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun CourseCard(course: CourseSummary, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = course.title, style = MaterialTheme.typography.titleMedium)
            course.description?.let {
                Text(text = it, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                text = listOfNotNull(
                    course.level?.let { levelLabel(CourseLevel.valueOf(it)) },
                    course.workloadHours?.let { "$it h" },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ErrorState(error: ApiError, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = error.userMessage(), style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onRetry, modifier = Modifier.padding(top = 12.dp)) {
            Text("Tentar novamente")
        }
    }
}

fun levelLabel(level: CourseLevel): String =
    when (level) {
        CourseLevel.BEGINNER -> "Iniciante"
        CourseLevel.INTERMEDIATE -> "Intermediário"
        CourseLevel.ADVANCED -> "Avançado"
        CourseLevel.ALL -> "Todos os níveis"
    }

fun sortLabel(sort: CourseSort): String =
    when (sort) {
        CourseSort.CREATED_AT -> "Mais recentes"
        CourseSort.TITLE -> "Título"
        CourseSort.WORKLOAD_HOURS -> "Carga horária"
    }
