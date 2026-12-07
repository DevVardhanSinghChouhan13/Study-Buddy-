package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.UiState
import com.example.model.FlashcardDeck
import com.example.model.FocusSessionRecord
import com.example.model.StudentProfile
import com.example.model.StudyNote
import com.example.model.StudyQuiz
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.QuickActionTile
import com.example.ui.components.StatMetricTile
import com.example.ui.components.StudyHeroCard
import java.util.Calendar

@Composable
fun DashboardScreen(
    profile: StudentProfile,
    notesState: UiState<List<StudyNote>>,
    decksState: UiState<List<FlashcardDeck>>,
    quizzesState: UiState<List<StudyQuiz>>,
    focusSessionsState: UiState<List<FocusSessionRecord>>,
    dailyBriefState: UiState<String>,
    onLoadBriefIfNeeded: (StudentProfile) -> Unit,
    onRefreshBrief: (StudentProfile) -> Unit,
    onNavigateToTutor: () -> Unit,
    onNavigateToNotes: () -> Unit,
    onNavigateToFlashcards: () -> Unit,
    onNavigateToQuiz: () -> Unit,
    onNavigateToFocus: () -> Unit
) {
    LaunchedEffect(profile.userId, profile.subjects, profile.dailyGoalMinutes) {
        onLoadBriefIfNeeded(profile)
    }

    val notes = (notesState as? UiState.Success)?.data ?: emptyList()
    val decks = (decksState as? UiState.Success)?.data ?: emptyList()
    val quizzes = (quizzesState as? UiState.Success)?.data ?: emptyList()
    val focusSessions = (focusSessionsState as? UiState.Success)?.data ?: emptyList()

    val startOfTodayMillis = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val todayMinutes = focusSessions
        .filter { (it.createdAt?.toDate()?.time ?: Long.MAX_VALUE) >= startOfTodayMillis }
        .sumOf { it.durationMinutes.toInt() }

    val totalMastered = decks.sumOf { it.masteredCount.toInt() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            StudyHeroCard(
                profile = profile,
                todayMinutes = todayMinutes
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatMetricTile(
                    icon = Icons.Filled.Timer,
                    value = "${profile.totalFocusMinutes}m",
                    label = "Focus Logged",
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                StatMetricTile(
                    icon = Icons.Filled.Style,
                    value = "$totalMastered",
                    label = "Cards Mastered",
                    accentColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                StatMetricTile(
                    icon = Icons.Filled.Quiz,
                    value = "${profile.totalQuizzesCompleted}",
                    label = "Quizzes Done",
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Daily AI Study Coach Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "AI Study Coach",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Today's AI Study Plan",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        IconButton(
                            onClick = { onRefreshBrief(profile) }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh AI study plan",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    when (dailyBriefState) {
                        is UiState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "Building your personalized plan...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        is UiState.Success -> {
                            Text(
                                text = dailyBriefState.data,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        is UiState.Error -> {
                            ErrorBannerCard(
                                message = dailyBriefState.message,
                                onRetry = { onRefreshBrief(profile) }
                            )
                        }
                    }
                }
            }
        }

        // Quick Actions 2x2 Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Study Studio",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        title = "AI Tutor",
                        subtitle = "Chat or snap problems",
                        icon = Icons.Filled.Psychology,
                        tint = MaterialTheme.colorScheme.primary,
                        onClick = onNavigateToTutor,
                        testTag = "quick_action_tutor",
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        title = "Smart Notes",
                        subtitle = "Summarize & extract",
                        icon = Icons.Filled.Description,
                        tint = MaterialTheme.colorScheme.secondary,
                        onClick = onNavigateToNotes,
                        testTag = "quick_action_notes",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        title = "Practice Quiz",
                        subtitle = "Test exam readiness",
                        icon = Icons.Filled.Quiz,
                        tint = MaterialTheme.colorScheme.tertiary,
                        onClick = onNavigateToQuiz,
                        testTag = "quick_action_quiz",
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        title = "Focus Timer",
                        subtitle = "Pomodoro & deep work",
                        icon = Icons.Filled.Timer,
                        tint = MaterialTheme.colorScheme.primary,
                        onClick = onNavigateToFocus,
                        testTag = "quick_action_focus",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Recent Notes or Empty State
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Study Notes",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (decks.isNotEmpty()) {
                    Text(
                        text = "${decks.size} decks • ${quizzes.size} quizzes",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (notes.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Description,
                    title = "No study notes yet",
                    description = "Paste lecture notes or upload a notebook photo to generate clean summaries, flashcards, and practice quizzes.",
                    actionLabel = "Create First Smart Note",
                    onAction = onNavigateToNotes
                )
            }
        } else {
            items(notes.take(3), key = { it.id }) { note ->
                Surface(
                    onClick = onNavigateToNotes,
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = note.subject,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = "${note.keyConcepts.size} concepts",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = note.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = note.aiSummary.ifBlank { note.rawContent },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.made_by_credit),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 12.dp)
                    .testTag("creator_credit_dashboard")
            )
        }
    }
}
