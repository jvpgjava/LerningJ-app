package br.org.educacao.mobile.features.learning.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import br.org.educacao.mobile.features.catalog.data.CatalogRepository
import br.org.educacao.mobile.features.catalog.presentation.BlockContent
import br.org.educacao.mobile.features.learning.data.LearningRepository
import br.org.educacao.mobile.features.learning.data.MAX_NOTE_LENGTH
import br.org.educacao.mobile.features.learning.data.Note

@Composable
fun LessonScreen(
    catalogRepository: CatalogRepository,
    learningRepository: LearningRepository,
    courseSlug: String,
    lessonId: String,
    onOpenTutor: () -> Unit = {},
) {
    val viewModel: LessonViewModel = viewModel(
        key = lessonId,
        factory = viewModelFactory {
            initializer { LessonViewModel(catalogRepository, learningRepository, courseSlug, lessonId) }
        },
    )
    val state by viewModel.state.collectAsState()
    LaunchedEffect(state.lesson) {
        if (state.lesson != null) viewModel.markOpened()
    }
    when {
        state.isLoading -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) { CircularProgressIndicator() }

        state.error != null && state.lesson == null -> Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = state.error!!.userMessage(), style = MaterialTheme.typography.bodyLarge)
            Button(onClick = viewModel::load, modifier = Modifier.padding(top = 12.dp)) {
                Text("Tentar novamente")
            }
        }

        state.lesson != null -> {
            val lesson = state.lesson!!
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    Text(text = state.courseTitle, style = MaterialTheme.typography.titleMedium)
                    Text(text = lesson.title, style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "Tipo: ${lesson.kind}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.loginRequired) {
                    item {
                        Text(
                            text = "Entre com sua conta para registrar progresso, notas e favoritos (login chega na M02). O conteúdo da aula continua visível.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    Button(onClick = onOpenTutor) {
                        Text("Perguntar ao tutor sobre esta aula")
                    }
                }
                items(lesson.blocks, key = { it.id }) { block ->
                    BlockContent(block = block)
                }
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = viewModel::markCompleted,
                            enabled = state.progress?.completed != true && !state.loginRequired,
                        ) {
                            Text(
                                if (state.progress?.completed == true) {
                                    "Aula concluída"
                                } else {
                                    "Marcar como concluída"
                                },
                            )
                        }
                        OutlinedButton(
                            onClick = viewModel::toggleBookmark,
                            enabled = !state.loginRequired,
                        ) {
                            Text(if (state.isBookmarked) "Remover dos favoritos" else "Favoritar")
                        }
                    }
                }
                item {
                    Text(text = "Minhas notas", style = MaterialTheme.typography.titleLarge)
                }
                item {
                    OutlinedTextField(
                        value = state.noteDraft,
                        onValueChange = viewModel::onNoteDraftChange,
                        label = { Text("Escrever uma nota") },
                        supportingText = {
                            Text("${state.noteDraft.length}/$MAX_NOTE_LENGTH caracteres")
                        },
                        enabled = !state.loginRequired,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = viewModel::saveNote,
                        enabled = state.noteDraft.isNotBlank() && !state.savingNote && !state.loginRequired,
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        Text("Salvar nota")
                    }
                }
                items(state.notes, key = { it.id }) { note ->
                    NoteCard(note = note, onDelete = { viewModel.deleteNote(note.id) })
                }
            }
        }
    }
}

@Composable
private fun NoteCard(note: Note, onDelete: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = note.content,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDelete) {
                Text("Excluir")
            }
        }
    }
}
