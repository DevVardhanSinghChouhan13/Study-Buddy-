package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.StudyAiService
import com.example.core.UiState
import com.example.core.unwrapFirestoreError
import com.example.data.StudentRepository
import com.example.model.AcademicLevel
import com.example.model.FlashcardDeck
import com.example.model.FocusSessionRecord
import com.example.model.StudentProfile
import com.example.model.StudyNote
import com.example.model.StudyQuiz
import com.example.model.TutorSession
import com.example.model.TutorStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "StudyHubVM"
private const val STOP_TIMEOUT_MS = 5000L

class StudyHubViewModel(
    private val repository: StudentRepository,
    private val aiService: StudyAiService,
    private val currentUserId: String
) : ViewModel() {

    private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<StudentProfile?>> =
        repository.observeProfile(currentUserId).toUiState("profile")

    val notesState: StateFlow<UiState<List<StudyNote>>> =
        repository.observeNotes(currentUserId).toUiState("notes")

    val decksState: StateFlow<UiState<List<FlashcardDeck>>> =
        repository.observeDecks(currentUserId).toUiState("flashcard decks")

    val sessionsState: StateFlow<UiState<List<TutorSession>>> =
        repository.observeChatSessions(currentUserId).toUiState("tutor sessions")

    val quizzesState: StateFlow<UiState<List<StudyQuiz>>> =
        repository.observeQuizzes(currentUserId).toUiState("quizzes")

    val focusSessionsState: StateFlow<UiState<List<FocusSessionRecord>>> =
        repository.observeFocusSessions(currentUserId).toUiState("focus sessions")

    private val _dailyBriefState = MutableStateFlow<UiState<String>>(UiState.Loading)
    val dailyBriefState: StateFlow<UiState<String>> = _dailyBriefState.asStateFlow()

    private val _isSavingProfile = MutableStateFlow(false)
    val isSavingProfile: StateFlow<Boolean> = _isSavingProfile.asStateFlow()

    private val _profileFeedback = MutableStateFlow<String?>(null)
    val profileFeedback: StateFlow<String?> = _profileFeedback.asStateFlow()

    private var hasAttemptedEnsure = false
    private var hasLoadedBrief = false

    fun ensureAccountCreated(displayName: String, email: String, photoUrl: String?) {
        if (hasAttemptedEnsure) return
        hasAttemptedEnsure = true
        viewModelScope.launch {
            repository.ensureInitialProfile(
                userId = currentUserId,
                displayName = displayName,
                email = email,
                photoUrl = photoUrl
            ).onFailure { e ->
                _profileFeedback.value = e.localizedMessage ?: "Failed to initialize student account."
            }
        }
    }

    fun saveStudentAccount(
        displayName: String,
        institution: String,
        majorOrTrack: String,
        academicLevel: AcademicLevel,
        dailyGoalMinutes: Int,
        subjects: List<String>,
        tutorStyle: TutorStyle,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSavingProfile.value = true
            val result = repository.saveStudentProfile(
                userId = currentUserId,
                displayName = displayName,
                institution = institution,
                majorOrTrack = majorOrTrack,
                academicLevel = academicLevel,
                dailyGoalMinutes = dailyGoalMinutes,
                subjects = subjects,
                tutorStyle = tutorStyle,
                onboardingComplete = true
            )
            _isSavingProfile.value = false
            result.onSuccess {
                _profileFeedback.value = "Student profile saved"
                hasLoadedBrief = false
                onSaved()
            }.onFailure { e ->
                _profileFeedback.value = e.localizedMessage ?: "Could not save profile."
            }
        }
    }

    fun loadDailyStudyBriefIfNeeded(profile: StudentProfile) {
        if (hasLoadedBrief) return
        hasLoadedBrief = true
        refreshDailyStudyBrief(profile)
    }

    fun refreshDailyStudyBrief(profile: StudentProfile) {
        viewModelScope.launch {
            _dailyBriefState.value = UiState.Loading
            try {
                val brief = aiService.generateDailyStudyBrief(profile)
                if (brief.isNotBlank()) {
                    _dailyBriefState.value = UiState.Success(brief)
                } else {
                    _dailyBriefState.value = UiState.Error("AI Coach returned an empty study brief.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "Study brief timed out", e)
                _dailyBriefState.value = UiState.Error("Study coach request timed out. Tap refresh to retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate daily study brief", e)
                _dailyBriefState.value = UiState.Error(
                    e.localizedMessage ?: "Could not generate AI study plan."
                )
            }
        }
    }

    fun clearFeedback() {
        _profileFeedback.value = null
    }
}
