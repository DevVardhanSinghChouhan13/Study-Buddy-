package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.UiState
import com.example.model.FocusMode
import com.example.model.FocusSessionRecord
import com.example.model.QuizDifficulty
import com.example.model.QuizQuestionItem
import com.example.model.StudentProfile
import com.example.model.StudyQuiz
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.SubjectChipRow
import com.example.viewmodel.FocusTimerState
import java.util.Locale

enum class PracticeTab { QUIZZES, FOCUS }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuizAndFocusScreen(
    profile: StudentProfile,
    initialTab: PracticeTab,
    quizzesState: UiState<List<StudyQuiz>>,
    activeQuizId: String?,
    activeQuizQuestionsState: UiState<List<QuizQuestionItem>>,
    isGeneratingQuiz: Boolean,
    focusSessionsState: UiState<List<FocusSessionRecord>>,
    timerState: FocusTimerState,
    bannerMessage: String?,
    onDismissBanner: () -> Unit,
    onGenerateQuiz: (subject: String, title: String, topic: String, difficulty: QuizDifficulty, onDone: () -> Unit) -> Unit,
    onOpenQuiz: (String?) -> Unit,
    onSelectAnswer: (quizId: String, questionId: String, optionIndex: Int) -> Unit,
    onSubmitQuiz: (quizId: String, questions: List<QuizQuestionItem>) -> Unit,
    onConfigureTimer: (FocusMode, String, String) -> Unit,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit,
    onCompleteFocusNow: () -> Unit
) {
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var showGenerateQuizSheet by remember { mutableStateOf(false) }

    val quizzes = (quizzesState as? UiState.Success)?.data ?: emptyList()
    val openedQuiz = quizzes.firstOrNull { it.id == activeQuizId }

    if (openedQuiz != null) {
        BackHandler { onOpenQuiz(null) }
        QuizRunnerView(
            quiz = openedQuiz,
            questionsState = activeQuizQuestionsState,
            onBack = { onOpenQuiz(null) },
            onSelectAnswer = { qId, optIdx -> onSelectAnswer(openedQuiz.id, qId, optIdx) },
            onSubmit = { qs -> onSubmitQuiz(openedQuiz.id, qs) }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Practice & Focus",
                    style = MaterialTheme.typography.headlineMedium
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedTab == PracticeTab.QUIZZES,
                        onClick = { selectedTab = PracticeTab.QUIZZES },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("tab_quizzes")
                    ) {
                        Text("AI Quizzes")
                    }
                    SegmentedButton(
                        selected = selectedTab == PracticeTab.FOCUS,
                        onClick = { selectedTab = PracticeTab.FOCUS },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("tab_focus")
                    ) {
                        Text("Focus Timer")
                    }
                }
                if (!bannerMessage.isNullOrBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = bannerMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onDismissBanner) { Text("OK") }
                        }
                    }
                }
            }

            when (selectedTab) {
                PracticeTab.QUIZZES -> {
                    when (quizzesState) {
                        is UiState.Loading -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator() }

                        is UiState.Error -> Box(modifier = Modifier.padding(16.dp)) {
                            ErrorBannerCard(message = quizzesState.message)
                        }

                        is UiState.Success -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (quizzes.isEmpty()) {
                                    item {
                                        EmptyStateCard(
                                            icon = Icons.Filled.Quiz,
                                            title = "AI Practice Quiz Lab",
                                            description = "Generate tailored multiple-choice exams for any subject with instant grading and step-by-step explanations.",
                                            actionLabel = "Generate Practice Quiz",
                                            onAction = { showGenerateQuizSheet = true }
                                        )
                                    }
                                } else {
                                    items(quizzes, key = { it.id }) { quiz ->
                                        QuizSummaryCard(
                                            quiz = quiz,
                                            onClick = { onOpenQuiz(quiz.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                PracticeTab.FOCUS -> {
                    FocusTimerStudio(
                        profile = profile,
                        timerState = timerState,
                        focusSessionsState = focusSessionsState,
                        onConfigureTimer = onConfigureTimer,
                        onToggleTimer = onToggleTimer,
                        onResetTimer = onResetTimer,
                        onCompleteNow = onCompleteFocusNow
                    )
                }
            }
        }

        if (selectedTab == PracticeTab.QUIZZES) {
            FloatingActionButton(
                onClick = { showGenerateQuizSheet = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("quiz_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Create AI Practice Quiz")
            }
        }
    }

    if (showGenerateQuizSheet) {
        var subject by remember { mutableStateOf(profile.subjects.firstOrNull() ?: "General Studies") }
        var title by remember { mutableStateOf("") }
        var topic by remember { mutableStateOf("") }
        var difficulty by remember { mutableStateOf(QuizDifficulty.INTERMEDIATE) }

        ModalBottomSheet(onDismissRequest = { if (!isGeneratingQuiz) showGenerateQuizSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Create AI Practice Quiz", style = MaterialTheme.typography.titleLarge)
                SubjectChipRow(
                    subjects = profile.subjects,
                    selectedSubject = subject,
                    onSelectSubject = { subject = it }
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuizDifficulty.entries.forEach { diff ->
                        FilterChip(
                            selected = difficulty == diff,
                            onClick = { difficulty = diff },
                            label = { Text(diff.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(140) },
                    label = { Text("Quiz Title (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it.take(6000) },
                    label = { Text("Topic, chapter, or syllabus focus") },
                    placeholder = { Text("e.g. Eigenvalues, Graph BFS/DFS, Thermodynamics Laws") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quiz_topic_input")
                )
                Button(
                    onClick = {
                        onGenerateQuiz(subject, title, topic, difficulty) {
                            showGenerateQuizSheet = false
                        }
                    },
                    enabled = !isGeneratingQuiz && topic.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("quiz_generate_button")
                ) {
                    if (isGeneratingQuiz) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generating 5 Questions...")
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate & Start Quiz")
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun QuizSummaryCard(
    quiz: StudyQuiz,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${quiz.subject} • ${quiz.difficultyEnum().label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = quiz.title,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${quiz.questionCount} questions",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                color = if (quiz.completed) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = if (quiz.completed) "${quiz.score}/${quiz.questionCount}" else "In Progress",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (quiz.completed) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun QuizRunnerView(
    quiz: StudyQuiz,
    questionsState: UiState<List<QuizQuestionItem>>,
    onBack: () -> Unit,
    onSelectAnswer: (questionId: String, optionIndex: Int) -> Unit,
    onSubmit: (List<QuizQuestionItem>) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to quizzes")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = quiz.title, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = if (quiz.completed) "Completed: ${quiz.score}/${quiz.questionCount}" else "Select the best answer for each question",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when (questionsState) {
            is UiState.Loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }

            is UiState.Error -> Box(modifier = Modifier.padding(16.dp)) {
                ErrorBannerCard(message = questionsState.message)
            }

            is UiState.Success -> {
                val questions = questionsState.data
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(questions, key = { it.id }) { q ->
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Q${q.orderIndex + 1}. ${q.prompt}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                q.options.forEachIndexed { idx, opt ->
                                    val isSelected = q.selectedIndex.toInt() == idx
                                    val isCorrect = q.correctIndex.toInt() == idx
                                    val containerColor = when {
                                        quiz.completed && isCorrect -> MaterialTheme.colorScheme.secondaryContainer
                                        quiz.completed && isSelected && !isCorrect -> MaterialTheme.colorScheme.errorContainer
                                        !quiz.completed && isSelected -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    }

                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.medium)
                                            .clickable(enabled = !quiz.completed) {
                                                onSelectAnswer(q.id, idx)
                                            },
                                        shape = MaterialTheme.shapes.medium,
                                        color = containerColor
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = "${'A' + idx}.",
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                            Text(
                                                text = opt,
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (quiz.completed && isCorrect) {
                                                Icon(
                                                    Icons.Filled.CheckCircle,
                                                    contentDescription = "Correct option",
                                                    tint = MaterialTheme.colorScheme.secondary
                                                )
                                            } else if (quiz.completed && isSelected && !isCorrect) {
                                                Icon(
                                                    Icons.Filled.Cancel,
                                                    contentDescription = "Incorrect option",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }

                                if (quiz.completed && q.explanation.isNotBlank()) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    ) {
                                        Text(
                                            text = "Explanation: ${q.explanation}",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!quiz.completed && questions.isNotEmpty()) {
                        item {
                            val allAnswered = questions.all { it.selectedIndex >= 0L }
                            Button(
                                onClick = { onSubmit(questions) },
                                enabled = allAnswered,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("submit_quiz_button")
                            ) {
                                Text(
                                    if (allAnswered) "Grade & Complete Quiz"
                                    else "Answer All Questions (${questions.count { it.selectedIndex >= 0L }}/${questions.size})"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusTimerStudio(
    profile: StudentProfile,
    timerState: FocusTimerState,
    focusSessionsState: UiState<List<FocusSessionRecord>>,
    onConfigureTimer: (FocusMode, String, String) -> Unit,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit,
    onCompleteNow: () -> Unit
) {
    var taskDraft by remember(timerState.taskLabel) { mutableStateOf(timerState.taskLabel) }
    val sessions = (focusSessionsState as? UiState.Success)?.data ?: emptyList()

    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val activeColor = MaterialTheme.colorScheme.primary
    val progress = if (timerState.totalSeconds > 0) {
        timerState.remainingSeconds.toFloat() / timerState.totalSeconds.toFloat()
    } else 0f

    val mins = timerState.remainingSeconds / 60
    val secs = timerState.remainingSeconds % 60
    val timeText = String.format(Locale.US, "%02d:%02d", mins, secs)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FocusMode.entries.forEach { mode ->
                            FilterChip(
                                selected = timerState.mode == mode,
                                onClick = {
                                    if (!timerState.isRunning) {
                                        onConfigureTimer(mode, timerState.subject, taskDraft)
                                    }
                                },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    SubjectChipRow(
                        subjects = profile.subjects,
                        selectedSubject = timerState.subject,
                        onSelectSubject = { subj ->
                            if (!timerState.isRunning) {
                                onConfigureTimer(timerState.mode, subj, taskDraft)
                            }
                        }
                    )

                    OutlinedTextField(
                        value = taskDraft,
                        onValueChange = {
                            taskDraft = it.take(120)
                            if (!timerState.isRunning) {
                                onConfigureTimer(timerState.mode, timerState.subject, taskDraft)
                            }
                        },
                        label = { Text("Focus Objective") },
                        singleLine = true,
                        enabled = !timerState.isRunning,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Box(
                        modifier = Modifier.size(196.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 14.dp.toPx()
                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = activeColor,
                                startAngle = -90f,
                                sweepAngle = 360f * progress,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = timeText,
                                style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = timerState.subject,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onResetTimer,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Filled.Replay, contentDescription = "Reset timer")
                        }
                        Button(
                            onClick = onToggleTimer,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("focus_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (timerState.isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (timerState.isRunning) "Pause" else "Start Focus")
                        }
                        OutlinedButton(
                            onClick = onCompleteNow,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("focus_log_now_button")
                        ) {
                            Text("Log")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Completed Focus Blocks",
                style = MaterialTheme.typography.titleLarge
            )
        }

        if (sessions.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Timer,
                    title = "No logged sessions yet",
                    description = "Start a Pomodoro or Deep Work timer above and log your progress toward your daily goal."
                )
            }
        } else {
            items(sessions, key = { it.id }) { s ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = s.taskLabel, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${s.subject} • ${s.modeEnum().label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "${s.durationMinutes} min",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
