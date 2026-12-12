package br.org.educacao.mobile.features.catalog.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.org.educacao.mobile.core.network.userMessage
import br.org.educacao.mobile.core.platform.openUrl
import br.org.educacao.mobile.features.catalog.data.CatalogRepository
import br.org.educacao.mobile.features.catalog.data.CourseBlock
import br.org.educacao.mobile.features.catalog.data.CourseDetail
import br.org.educacao.mobile.features.catalog.data.CourseLesson
import br.org.educacao.mobile.features.catalog.data.CourseLevel
import br.org.educacao.mobile.features.catalog.data.CourseModule

@Composable
fun CourseDetailScreen(
    repository: CatalogRepository,
    slug: String,
    onOpenTutor: (courseId: String, title: String) -> Unit = { _, _ -> },
) {
    val viewModel: CourseDetailViewModel = viewModel(
        key = slug,
        factory = viewModelFactory {
            initializer { CourseDetailViewModel(repository, slug) }
        },
    )
    val state by viewModel.state.collectAsState()
    when {
        state.isLoading -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) { CircularProgressIndicator() }

        state.error != null -> Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = state.error!!.userMessage(), style = MaterialTheme.typography.bodyLarge)
            Button(onClick = viewModel::refresh, modifier = Modifier.padding(top = 12.dp)) {
                Text("Tentar novamente")
            }
        }

        state.detail != null -> CourseDetailContent(detail = state.detail!!, onOpenTutor = onOpenTutor)
    }
}

@Composable
private fun CourseDetailContent(
    detail: CourseDetail,
    onOpenTutor: (courseId: String, title: String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = detail.title, style = MaterialTheme.typography.headlineMedium)
                detail.description?.let {
                    Text(text = it, style = MaterialTheme.typography.bodyLarge)
                }
                Text(
                    text = listOfNotNull(
                        detail.level?.let { levelLabel(CourseLevel.valueOf(it)) },
                        detail.workloadHours?.let { "$it h" },
                        detail.categorySlug?.let { "Categoria: $it" },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (detail.tags.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        detail.tags.forEach { tag ->
                            AssistChip(onClick = {}, label = { Text(tag.name) })
                        }
                    }
                }
            }
        }
        if (detail.objectives.isNotEmpty()) {
            item {
                SectionTitle("O que você vai aprender")
                detail.objectives.forEach { objective ->
                    Text(text = "• $objective", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (detail.prerequisites.isNotEmpty()) {
            item {
                SectionTitle("Pré-requisitos")
                Text(
                    text = detail.prerequisites.joinToString(", "),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        item {
            Button(onClick = { onOpenTutor(detail.id, detail.title) }) {
                Text("Perguntar ao tutor")
            }
        }
        item { SectionTitle("Conteúdo do curso") }
        items(detail.modules, key = { it.id }) { module ->
            ModuleCard(module = module)
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun ModuleCard(module: CourseModule) {
    var expanded by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = module.title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = "${module.lessons.size} aulas",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Ocultar aulas" else "Ver aulas")
            }
            if (expanded) {
                module.lessons.forEach { lesson ->
                    LessonRow(lesson = lesson)
                }
            }
        }
    }
}

@Composable
private fun LessonRow(lesson: CourseLesson) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TextButton(onClick = { expanded = !expanded }) {
            Text(text = lesson.title, style = MaterialTheme.typography.bodyMedium)
        }
        if (expanded) {
            lesson.blocks.forEach { block ->
                BlockContent(block = block)
            }
            if (lesson.blocks.isEmpty()) {
                Text(
                    text = "Aula sem conteúdo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun BlockContent(block: CourseBlock) {
    when (block.kind) {
        "CODE" -> Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = block.content,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(12.dp),
            )
        }
        "VIDEO" -> {
            Text(text = "Vídeo", style = MaterialTheme.typography.labelLarge)
            if (block.content.startsWith("http://") || block.content.startsWith("https://")) {
                TextButton(onClick = { openUrl(block.content) }) {
                    Text("Abrir vídeo")
                }
            } else {
                Text(text = block.content, style = MaterialTheme.typography.bodyMedium)
            }
        }
        else -> Text(text = block.content, style = MaterialTheme.typography.bodyMedium)
    }
}
