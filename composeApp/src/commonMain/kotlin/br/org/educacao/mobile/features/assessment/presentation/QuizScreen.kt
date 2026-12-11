package br.org.educacao.mobile.features.assessment.presentation

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.userMessage
import br.org.educacao.mobile.features.assessment.data.AssessmentRepository
import br.org.educacao.mobile.features.assessment.data.Attempt
import br.org.educacao.mobile.features.assessment.data.AttemptTimer

@Composable
fun QuizScreen(
    repository: AssessmentRepository,
    quizId: String,
    attemptId: String? = null,
) {
    val viewModel: QuizViewModel = viewModel(factory = viewModelFactory {
        initializer { QuizViewModel(repository, quizId) }
    })
    val state by viewModel.state.collectAsState()
    QuizContent(
        state = state,
        onStart = { viewModel.start() },
        onResume = { id -> viewModel.resume(id) },
        onSelectOption = { questionId, optionId -> viewModel.selectOption(questionId, optionId) },
        onAnswerText = { questionId, text -> viewModel.setAnswerText(questionId, text) },
        onSubmit = { viewModel.submit() },
        onRetrySummary = { viewModel.loadSummary() },
        attemptId = attemptId,
    )
}

@Composable
private fun QuizContent(
    state: QuizUiState,
    onStart: () -> Unit,
    onResume: (String) -> Unit,
    onSelectOption: (String, String) -> Unit,
    onAnswerText: (String, String) -> Unit,
    onSubmit: () -> Unit,
    onRetrySummary: () -> Unit,
    attemptId: String?,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.isLoading && state.summary == null && state.attempt == null) {
            CircularProgressIndicator()
            return
        }
        if (state.loginRequired) {
            Text("Faça login para continuar. O login no app (M02) ainda não está disponível.")
            return
        }
        state.error?.let { error ->
            Text(text = error.userMessage(), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = onRetrySummary) { Text("Tentar novamente") }
        }
        val summary = state.summary
        if (summary != null && state.attempt == null) {
            Text(text = summary.title, style = MaterialTheme.typography.headlineSmall)
            summary.description?.let { Text(it) }
            Text("Nota mínima: ${summary.passingScore} • Questões: ${summary.questionCount}")
            summary.durationMinutes?.let { Text("Duração: $it minutos") }
            summary.maxAttempts?.let { Text("Tentativas máximas: $it") }
            Button(onClick = onStart) { Text("Iniciar tentativa") }
            if (attemptId != null) {
                TextButton(onClick = { onResume(attemptId) }) { Text("Retomar tentativa em andamento") }
            }
            return
        }
        val attempt = state.attempt ?: return
        when (attempt.status) {
            "IN_PROGRESS" -> AttemptForm(
                state = state,
                attempt = attempt,
                onSelectOption = onSelectOption,
                onAnswerText = onAnswerText,
                onSubmit = onSubmit,
            )
            "SUBMITTED" -> {
                Text("Tentativa enviada.", style = MaterialTheme.typography.headlineSmall)
                if (attempt.manualPending) {
                    Text("Correção manual pendente: algumas questões aguardam correção.")
                } else {
                    Text("Aguardando o resultado.")
                }
                if (attempt.late) Text("Enviada após o prazo.")
            }
            "GRADED" -> AttemptResult(attempt = attempt)
            else -> Text("Status desconhecido: ${attempt.status}")
        }
    }
}

@Composable
private fun AttemptForm(
    state: QuizUiState,
    attempt: Attempt,
    onSelectOption: (String, String) -> Unit,
    onAnswerText: (String, String) -> Unit,
    onSubmit: () -> Unit,
) {
    val remaining = state.remainingMillis
    Text(
        text = "Tentativa ${attempt.attemptNumber}",
        style = MaterialTheme.typography.headlineSmall,
    )
    if (remaining != null) {
        Text(
            text = if (state.expired) "Prazo encerrado — enviando…" else "Tempo restante: ${AttemptTimer.formatRemaining(remaining)}",
            style = MaterialTheme.typography.titleMedium,
            color = if (remaining <= 60_000L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(attempt.questions) { question ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "${question.position + 1}. ${question.statement}")
                    Text(
                        text = "Vale ${question.points} pontos",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (question.type == "ESSAY") {
                        var text by remember(question.questionId) {
                            mutableStateOf(state.drafts[question.questionId]?.answerText ?: "")
                        }
                        OutlinedTextField(
                            value = text,
                            onValueChange = {
                                text = it
                                onAnswerText(question.questionId, it)
                            },
                            label = { Text("Sua resposta") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            question.options.forEach { option ->
                                val selected = state.drafts[question.questionId]
                                    ?.selectedOptionIds?.contains(option.id) == true
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectOption(question.questionId, option.id) },
                                    label = { Text(option.text) },
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            state.submitError?.let { error ->
                Text(text = error.userMessage(), color = MaterialTheme.colorScheme.error)
            }
            Button(
                onClick = onSubmit,
                enabled = !state.isSubmitting && !state.expired,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (state.isSubmitting) "Enviando…" else "Enviar tentativa")
            }
            if (state.submitError is ApiError.Network) {
                Text("Suas respostas estão salvas neste aparelho. Tente enviar novamente.")
            }
        }
    }
}

@Composable
private fun AttemptResult(attempt: Attempt) {
    Text("Resultado", style = MaterialTheme.typography.headlineSmall)
    if (attempt.score != null) {
        Text("Nota: ${attempt.score}")
        attempt.passed?.let { passed ->
            Text(if (passed) "Aprovado" else "Não aprovado")
        }
    } else {
        Text("A nota não foi divulgada para este quiz.")
    }
    if (attempt.late) Text("Enviada após o prazo.")
    val answersByQuestion = attempt.answers.associateBy { it.questionId }
    attempt.questions.forEach { question ->
        val answer = answersByQuestion[question.questionId]
        Card(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = question.statement)
                when (answer?.correct) {
                    true -> Text("Correta", color = MaterialTheme.colorScheme.primary)
                    false -> Text("Incorreta", color = MaterialTheme.colorScheme.error)
                    null -> Unit
                }
                answer?.score?.let { Text("Pontuação: $it") }
                answer?.feedback?.let { Text("Feedback: $it") }
            }
        }
    }
}
