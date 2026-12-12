package br.org.educacao.mobile.features.tutor.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import br.org.educacao.mobile.features.tutor.data.MAX_TUTOR_CONTENT_LENGTH
import br.org.educacao.mobile.features.tutor.data.TutorAction
import br.org.educacao.mobile.features.tutor.data.TutorCitation
import br.org.educacao.mobile.features.tutor.data.TutorConversation
import br.org.educacao.mobile.features.tutor.data.TutorMessage
import br.org.educacao.mobile.features.tutor.data.TutorRepository
import br.org.educacao.mobile.features.tutor.data.TutorUsage
import br.org.educacao.mobile.features.tutor.data.tutorProviderLabel

@Composable
fun TutorConversationsScreen(
    repository: TutorRepository,
    onConversationClick: (String) -> Unit,
) {
    val viewModel: TutorConversationsViewModel = viewModel(
        factory = viewModelFactory { initializer { TutorConversationsViewModel(repository) } },
    )
    val state by viewModel.state.collectAsState()
    when {
        state.isLoading -> LoadingBox()
        state.loginRequired -> LoginRequiredBox()
        state.error != null && state.conversations.isEmpty() -> ErrorBox(
            message = state.error!!.userMessage(),
            onRetry = viewModel::refresh,
        )
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Tutor", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Conversas com o tutor contextual dos seus cursos, com fontes citadas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.usage?.let { usage -> item { UsageCard(usage) } }
            state.error?.let { error ->
                item { Text(error.userMessage(), color = MaterialTheme.colorScheme.error) }
            }
            if (state.conversations.isEmpty()) {
                item {
                    Text(
                        "Nenhuma conversa ainda. Abra um curso ou uma aula e toque em " +
                            "\"Perguntar ao tutor\".",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            items(state.conversations, key = { it.id }) { conversation ->
                ConversationCard(
                    conversation = conversation,
                    onClick = { onConversationClick(conversation.id) },
                    onDelete = { viewModel.delete(conversation.id) },
                )
            }
        }
    }
}

@Composable
fun TutorChatScreen(
    repository: TutorRepository,
    conversationId: String? = null,
    courseId: String? = null,
    lessonId: String? = null,
    title: String? = null,
) {
    val viewModel: TutorChatViewModel = viewModel(
        key = conversationId ?: "novo-$courseId-$lessonId",
        factory = viewModelFactory {
            initializer {
                TutorChatViewModel(repository, conversationId, courseId, lessonId, title)
            }
        },
    )
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()
    LaunchedEffect(state.messages.size, state.messages.lastOrNull()?.content?.length) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }
    when {
        state.isLoading -> LoadingBox()
        state.loginRequired && state.messages.isEmpty() -> LoginRequiredBox()
        else -> Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Text(
                text = title ?: "Tutor",
                style = MaterialTheme.typography.headlineSmall,
            )
            state.providerLabel?.let { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.usage?.let { usage ->
                Text(
                    text = "Uso de hoje: ${usage.requestsUsed}/${usage.requestBudget} pedidos · " +
                        "${usage.tokensUsed}/${usage.tokenBudget} tokens",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.nextCursor != null) {
                TextButton(
                    onClick = viewModel::loadMore,
                    enabled = !state.isLoadingMore,
                ) {
                    Text(if (state.isLoadingMore) "Carregando…" else "Carregar mensagens anteriores")
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.messages.isEmpty()) {
                    item {
                        Text(
                            "Pergunte sobre o conteúdo do curso. As respostas citam as " +
                                "fontes do material; sem evidência, o tutor avisa.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(state.messages, key = { it.id }) { message ->
                    MessageCard(message)
                }
                if (state.sourceCount == 0 && state.isStreaming) {
                    item { NoEvidenceText() }
                }
                if (state.replayed) {
                    item {
                        Text(
                            "Resposta recuperada do histórico (sem nova cobrança de quota).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (state.cancelled) {
                    item {
                        Text(
                            "Resposta interrompida. O trecho parcial ficou marcado como incompleto.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                state.error?.let { error ->
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(error.userMessage(), color = MaterialTheme.colorScheme.error)
                            if (state.canRetry && !state.isStreaming) {
                                OutlinedButton(onClick = viewModel::retry) {
                                    Text("Tentar novamente")
                                }
                            }
                        }
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TutorAction.entries.forEach { action ->
                    FilterChip(
                        selected = state.action == action,
                        onClick = { viewModel.onActionChange(action) },
                        enabled = !state.isStreaming,
                        label = { Text(actionLabel(action)) },
                    )
                }
            }
            OutlinedTextField(
                value = state.draft,
                onValueChange = viewModel::onDraftChange,
                label = { Text("Sua pergunta") },
                supportingText = {
                    Text("${state.draft.length}/$MAX_TUTOR_CONTENT_LENGTH caracteres")
                },
                enabled = !state.isStreaming,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.isStreaming) {
                    CircularProgressIndicator()
                    OutlinedButton(onClick = viewModel::stop) {
                        Text("Parar")
                    }
                } else {
                    Button(
                        onClick = viewModel::send,
                        enabled = state.draft.isNotBlank() &&
                            state.draft.length <= MAX_TUTOR_CONTENT_LENGTH,
                    ) {
                        Text("Enviar")
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageCard(message: TutorMessage) {
    val isUser = message.role == "USER"
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (isUser) "Você" else "Tutor",
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = when {
                    message.content.isNotEmpty() -> message.content
                    message.status == "STREAMING" -> "Respondendo…"
                    else -> "Sem conteúdo."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!isUser) {
                tutorProviderLabel(
                    message.provider,
                    message.model,
                    fallback = message.provider == "offline-extractive",
                )?.let { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when (message.status) {
                    "INCOMPLETE" -> Text(
                        "Resposta incompleta (interrompida).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    "FAILED" -> Text(
                        "A resposta falhou.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (message.status == "COMPLETED" && message.citations.isEmpty()) {
                    NoEvidenceText()
                }
                if (message.citations.isNotEmpty()) {
                    Text("Fontes", style = MaterialTheme.typography.labelLarge)
                    message.citations.forEach { citation -> CitationRow(citation) }
                }
            }
        }
    }
}

@Composable
private fun CitationRow(citation: TutorCitation) {
    Column {
        Text(
            text = "Material ${citation.materialId} · revisão ${citation.revision} · " +
                citation.locator,
            style = MaterialTheme.typography.bodySmall,
        )
        if (citation.revoked) {
            Text(
                text = "Fonte revogada — não use como evidência atual.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun NoEvidenceText() {
    Text(
        text = "Sem fontes citadas: resposta sem evidência no material do curso.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ConversationCard(
    conversation: TutorConversation,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = conversation.title ?: "Conversa do tutor",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Curso ${conversation.courseId}" +
                    (conversation.lessonId?.let { " · aula $it" } ?: "") +
                    " · atualizada em ${conversation.updatedAt}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onClick) { Text("Continuar") }
                OutlinedButton(onClick = onDelete) { Text("Excluir") }
            }
        }
    }
}

@Composable
private fun UsageCard(usage: TutorUsage) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Uso de IA de hoje", style = MaterialTheme.typography.titleMedium)
            Text(
                "Pedidos: ${usage.requestsUsed}/${usage.requestBudget} · " +
                    "Tokens: ${usage.tokensUsed}/${usage.tokenBudget}",
                style = MaterialTheme.typography.bodyMedium,
            )
            tutorProviderLabel(usage.provider, usage.model, usage.fallback)?.let { label ->
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LoadingBox() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun LoginRequiredBox() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Tutor", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Login necessário para usar o tutor (o login chega na M02). " +
                "Nenhuma chamada foi feita sem a sua sessão.",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@Composable
private fun ErrorBox(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onRetry, modifier = Modifier.padding(top = 12.dp)) {
            Text("Tentar novamente")
        }
    }
}

private fun actionLabel(action: TutorAction): String =
    when (action) {
        TutorAction.ASK -> "Perguntar"
        TutorAction.EXPLAIN -> "Explicar"
        TutorAction.SUMMARIZE -> "Resumir"
        TutorAction.EXAMPLE -> "Exemplo"
    }
