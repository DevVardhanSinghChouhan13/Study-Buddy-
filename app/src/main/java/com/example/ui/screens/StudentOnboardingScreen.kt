package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AcademicLevel
import com.example.model.StudentProfile
import com.example.model.TutorStyle
import kotlin.math.roundToInt

private val SUGGESTED_SUBJECTS = listOf(
    "Mathematics", "Computer Science", "Physics", "Biology",
    "Chemistry", "Economics", "History", "Literature", "Psychology"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentOnboardingScreen(
    initialProfile: StudentProfile,
    isEditingExisting: Boolean,
    isSaving: Boolean,
    onBack: (() -> Unit)? = null,
    onSave: (
        displayName: String,
        institution: String,
        majorOrTrack: String,
        academicLevel: AcademicLevel,
        dailyGoalMinutes: Int,
        subjects: List<String>,
        tutorStyle: TutorStyle
    ) -> Unit
) {
    if (isEditingExisting && onBack != null) {
        BackHandler { onBack() }
    }

    var displayName by remember(initialProfile.userId) {
        mutableStateOf(initialProfile.displayName)
    }
    var institution by remember(initialProfile.userId) {
        mutableStateOf(initialProfile.institution)
    }
    var majorOrTrack by remember(initialProfile.userId) {
        mutableStateOf(initialProfile.majorOrTrack)
    }
    var selectedLevel by remember(initialProfile.userId) {
        mutableStateOf(initialProfile.academicLevelEnum())
    }
    var selectedStyle by remember(initialProfile.userId) {
        mutableStateOf(initialProfile.tutorStyleEnum())
    }
    var goalMinutes by remember(initialProfile.userId) {
        mutableFloatStateOf(initialProfile.dailyGoalMinutes.toFloat().coerceIn(15f, 240f))
    }
    val subjects = remember(initialProfile.userId) {
        mutableStateListOf<String>().apply {
            addAll(initialProfile.subjects.ifEmpty { listOf("Mathematics", "Computer Science") })
        }
    }
    var customSubjectInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isEditingExisting && onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Filled.School,
                        contentDescription = "Student Account Setup",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Column {
                    Text(
                        text = if (isEditingExisting) "Edit Student Profile" else "Complete Your Student Account",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Personalize your AI tutor, courses, and daily study target.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Academic Identity",
                        style = MaterialTheme.typography.titleMedium
                    )
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(80) },
                        label = { Text("Full or Preferred Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_name_input")
                    )
                    OutlinedTextField(
                        value = institution,
                        onValueChange = { institution = it.take(120) },
                        label = { Text("University / School") },
                        placeholder = { Text("e.g. Stanford University, Lincoln High") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_institution_input")
                    )
                    OutlinedTextField(
                        value = majorOrTrack,
                        onValueChange = { majorOrTrack = it.take(120) },
                        label = { Text("Major, Degree, or Exam Track") },
                        placeholder = { Text("e.g. Computer Science, Pre-Med, AP STEM") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_major_input")
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Academic Level",
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AcademicLevel.entries.forEach { level ->
                            FilterChip(
                                selected = selectedLevel == level,
                                onClick = { selectedLevel = level },
                                label = { Text(level.label) },
                                leadingIcon = if (selectedLevel == level) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null
                            )
                        }
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Your Courses & Subjects (${subjects.size}/12)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        subjects.forEach { subj ->
                            InputChip(
                                selected = true,
                                onClick = {
                                    if (subjects.size > 1) subjects.remove(subj)
                                },
                                label = { Text(subj) },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remove $subj",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customSubjectInput,
                            onValueChange = { customSubjectInput = it.take(50) },
                            label = { Text("Add a course") },
                            placeholder = { Text("e.g. Organic Chemistry") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val cleaned = customSubjectInput.trim()
                                if (cleaned.isNotBlank() && subjects.size < 12 && !subjects.contains(cleaned)) {
                                    subjects.add(cleaned)
                                    customSubjectInput = ""
                                }
                            },
                            enabled = customSubjectInput.isNotBlank() && subjects.size < 12
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add subject")
                        }
                    }

                    Text(
                        text = "Quick add:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SUGGESTED_SUBJECTS.filterNot { subjects.contains(it) }.take(6).forEach { suggestion ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    if (subjects.size < 12) subjects.add(suggestion)
                                },
                                label = { Text("+ $suggestion") }
                            )
                        }
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "AI Tutor Style",
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TutorStyle.entries.forEach { style ->
                            FilterChip(
                                selected = selectedStyle == style,
                                onClick = { selectedStyle = style },
                                label = { Text(style.label) }
                            )
                        }
                    }
                    Text(
                        text = selectedStyle.promptDirective,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Daily Study Goal",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${goalMinutes.roundToInt()} min/day",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = goalMinutes,
                        onValueChange = { goalMinutes = it },
                        valueRange = 15f..240f,
                        steps = 14
                    )
                }
            }

            Button(
                onClick = {
                    onSave(
                        displayName.ifBlank { "Student Scholar" },
                        institution,
                        majorOrTrack,
                        selectedLevel,
                        goalMinutes.roundToInt(),
                        subjects.toList(),
                        selectedStyle
                    )
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_student_account_button"),
                shape = MaterialTheme.shapes.large
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Saving Student Profile...")
                } else {
                    Text(if (isEditingExisting) "Save Changes" else "Launch StudyBuddy Studio")
                }
            }
        }
    }
}
