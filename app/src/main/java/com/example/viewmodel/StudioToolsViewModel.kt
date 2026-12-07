package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.StudyAiService
import com.example.core.UiState
import com.example.core.unwrapFirestoreError
import com.example.data.StudentRepository
import com.example.model.FlashcardItem
import com.example.model.FocusMode
import com.example.model.QuizDifficulty
import com.example.model.QuizQuestionItem
import com.example.model.StudyNote
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "StudioToolsVM"

data class FocusTimerState(
    val mode: FocusMode = FocusMode.POMODORO,
    val subject: String = "General Study",
    val taskLabel: String = "Deep Concept Review",
    val totalSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val isRunning: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class StudioToolsViewModel(
    private val repository: StudentRepository,
    private val aiService: StudyAiService,
    private val currentUserId: String
) : ViewModel() {

    // --- Smart Notes AI State ---
    private val _isProcessingNote = MutableStateFlow(false)
    val isProcessingNote: StateFlow<Boolean> = _isProcessingNote.asStateFlow()

    // --- Flashcards State ---
    private val _activeDeckId = MutableStateFlow<String?>(null)
    val activeDeckId: StateFlow<String?> = _activeDeckId.asStateFlow()

    private val _isGeneratingDeck = MutableStateFlow(false)
    val isGeneratingDeck: StateFlow<Boolean> = _isGeneratingDeck.asStateFlow()

    val activeDeckCardsState: StateFlow<UiState<List<FlashcardItem>>> =
        _activeDeckId.flatMapLatest { deckId ->
            if (deckId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeDeckCards(currentUserId, deckId)
                    .map<List<FlashcardItem>, UiState<List<FlashcardItem>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = unwrapFirestoreError(error)
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing flashcards", rootError)
                        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load flashcards"))
                    }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    // --- Quizzes State ---
    private val _activeQuizId = MutableStateFlow<String?>(null)
    val activeQuizId: StateFlow<String?> = _activeQuizId.asStateFlow()

    private val _isGeneratingQuiz = MutableStateFlow(false)
    val isGeneratingQuiz: StateFlow<Boolean> = _isGeneratingQuiz.asStateFlow()

    val activeQuizQuestionsState: StateFlow<UiState<List<QuizQuestionItem>>> =
        _activeQuizId.flatMapLatest { quizId ->
            if (quizId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeQuizQuestions(currentUserId, quizId)
                    .map<List<QuizQuestionItem>, UiState<List<QuizQuestionItem>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = unwrapFirestoreError(error)
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing quiz questions", rootError)
                        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load quiz questions"))
                    }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    // --- Focus Timer State ---
    private val _timerState = MutableStateFlow(FocusTimerState())
    val timerState: StateFlow<FocusTimerState> = _timerState.asStateFlow()
    private var timerJob: Job? = null

    private val _toolBanner = MutableStateFlow<String?>(null)
    val toolBanner: StateFlow<String?> = _toolBanner.asStateFlow()

    // --- Smart Notes Actions ---

    fun analyzeAndSaveNote(
        subject: String,
        titleInput: String,
        rawContent: String,
        attachedBitmap: Bitmap? = null,
        onSaved: () -> Unit = {}
    ) {
        if (_isProcessingNote.value) return
        if (rawContent.isBlank() && attachedBitmap == null) {
            _toolBanner.value = "Enter study notes or attach a photo to summarize."
            return
        }

        viewModelScope.launch {
            _isProcessingNote.value = true
            try {
                val analysis = aiService.summarizeNote(
                    subject = subject.ifBlank { "General" },
                    rawNotes = rawContent.ifBlank { "Extract and organize all study notes from the attached image." },
                    attachedBitmap = attachedBitmap
                )
                val finalTitle = titleInput.trim().ifBlank { analysis.suggestedTitle }
                val finalRaw = rawContent.trim().ifBlank {
                    "Captured from image: ${analysis.suggestedTitle}\n\n${analysis.summary}"
                }
                val saveRes = repository.saveNote(
                    userId = currentUserId,
                    title = finalTitle,
                    subject = subject.ifBlank { "General" },
                    rawContent = finalRaw,
                    aiSummary = analysis.summary,
                    keyConcepts = analysis.keyConcepts
                )
                saveRes.onSuccess {
                    _toolBanner.value = "Note summarized and saved to your cloud library."
                    onSaved()
                }.onFailure { e ->
                    _toolBanner.value = e.localizedMessage ?: "Failed to save note."
                }
            } catch (e: TimeoutCancellationException) {
                _toolBanner.value = "AI note summarization timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to summarize note", e)
                _toolBanner.value = e.localizedMessage ?: "Failed to analyze note."
            } finally {
                _isProcessingNote.value = false
            }
        }
    }

    fun toggleNoteStar(note: StudyNote) {
        viewModelScope.launch {
            repository.toggleNoteStar(currentUserId, note.id, !note.starred)
                .onFailure { e -> _toolBanner.value = e.localizedMessage ?: "Failed to update note." }
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            repository.deleteNote(currentUserId, noteId)
                .onFailure { e -> _toolBanner.value = e.localizedMessage ?: "Failed to delete note." }
        }
    }

    // --- Flashcards Actions ---

    fun openDeck(deckId: String?) {
        _activeDeckId.value = deckId
    }

    fun generateFlashcardDeck(
        subject: String,
        title: String,
        topicOrNotes: String,
        cardCount: Int = 6,
        onCreated: (String) -> Unit = {}
    ) {
        if (_isGeneratingDeck.value) return
        if (topicOrNotes.isBlank()) {
            _toolBanner.value = "Enter a topic or paste notes to build flashcards."
            return
        }

        viewModelScope.launch {
            _isGeneratingDeck.value = true
            try {
                val cards = aiService.generateFlashcards(
                    subject = subject.ifBlank { "General" },
                    topicOrNotes = topicOrNotes,
                    cardCount = cardCount
                )
                if (cards.isEmpty()) {
                    _toolBanner.value = "Could not generate flashcards from that input."
                    _isGeneratingDeck.value = false
                    return@launch
                }
                val res = repository.createDeckWithCards(
                    userId = currentUserId,
                    title = title.trim().ifBlank { "$subject Deck" },
                    subject = subject.ifBlank { "General" },
                    cards = cards
                )
                res.onSuccess { deckId ->
                    _activeDeckId.value = deckId
                    _toolBanner.value = "Generated ${cards.size} active-recall flashcards."
                    onCreated(deckId)
                }.onFailure { e ->
                    _toolBanner.value = e.localizedMessage ?: "Failed to save flashcard deck."
                }
            } catch (e: TimeoutCancellationException) {
                _toolBanner.value = "Flashcard generation timed out. Please retry."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate deck", e)
                _toolBanner.value = e.localizedMessage ?: "Failed to generate flashcards."
            } finally {
                _isGeneratingDeck.value = false
            }
        }
    }

    fun reviewCard(deckId: String, card: FlashcardItem, mastered: Boolean) {
        viewModelScope.launch {
            repository.recordCardReview(currentUserId, deckId, card, mastered)
                .onFailure { e -> _toolBanner.value = e.localizedMessage ?: "Failed to record review." }
        }
    }

    fun deleteDeck(deckId: String) {
        viewModelScope.launch {
            if (_activeDeckId.value == deckId) _activeDeckId.value = null
            repository.deleteDeck(currentUserId, deckId)
                .onFailure { e -> _toolBanner.value = e.localizedMessage ?: "Failed to delete deck." }
        }
    }

    // --- Quizzes Actions ---

    fun openQuiz(quizId: String?) {
        _activeQuizId.value = quizId
    }

    fun generatePracticeQuiz(
        subject: String,
        title: String,
        topicOrNotes: String,
        difficulty: QuizDifficulty,
        questionCount: Int = 5,
        onCreated: (String) -> Unit = {}
    ) {
        if (_isGeneratingQuiz.value) return
        if (topicOrNotes.isBlank()) {
            _toolBanner.value = "Enter a topic or select a note to generate a quiz."
            return
        }

        viewModelScope.launch {
            _isGeneratingQuiz.value = true
            try {
                val questions = aiService.generateQuiz(
                    subject = subject.ifBlank { "General" },
                    topicOrNotes = topicOrNotes,
                    difficulty = difficulty,
                    questionCount = questionCount
                )
                if (questions.isEmpty()) {
                    _toolBanner.value = "Could not generate quiz questions."
                    _isGeneratingQuiz.value = false
                    return@launch
                }
                val res = repository.createQuizWithQuestions(
                    userId = currentUserId,
                    title = title.trim().ifBlank { "$subject Practice Quiz" },
                    subject = subject.ifBlank { "General" },
                    difficulty = difficulty,
                    questions = questions
                )
                res.onSuccess { quizId ->
                    _activeQuizId.value = quizId
                    _toolBanner.value = "Quiz ready (${questions.size} questions)."
                    onCreated(quizId)
                }.onFailure { e ->
                    _toolBanner.value = e.localizedMessage ?: "Failed to save quiz."
                }
            } catch (e: TimeoutCancellationException) {
                _toolBanner.value = "Quiz generation timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate quiz", e)
                _toolBanner.value = e.localizedMessage ?: "Failed to generate quiz."
            } finally {
                _isGeneratingQuiz.value = false
            }
        }
    }

    fun selectAnswer(quizId: String, questionId: String, optionIndex: Int) {
        viewModelScope.launch {
            repository.selectQuizAnswer(currentUserId, quizId, questionId, optionIndex)
                .onFailure { e -> _toolBanner.value = e.localizedMessage ?: "Failed to record answer." }
        }
    }

    fun submitQuiz(quizId: String, questions: List<QuizQuestionItem>) {
        viewModelScope.launch {
            val score = questions.count { it.selectedIndex == it.correctIndex && it.selectedIndex >= 0 }
            repository.submitQuizScore(currentUserId, quizId, score)
                .onSuccess {
                    _toolBanner.value = "Quiz graded: $score / ${questions.size} correct!"
                }
                .onFailure { e ->
                    _toolBanner.value = e.localizedMessage ?: "Failed to submit quiz."
                }
        }
    }

    // --- Focus Timer Actions ---

    fun configureTimer(mode: FocusMode, subject: String, taskLabel: String) {
        timerJob?.cancel()
        val secs = mode.defaultMinutes * 60
        _timerState.value = FocusTimerState(
            mode = mode,
            subject = subject.ifBlank { "General Study" },
            taskLabel = taskLabel.ifBlank { "Focused Study Block" },
            totalSeconds = secs,
            remainingSeconds = secs,
            isRunning = false
        )
    }

    fun toggleTimer() {
        val current = _timerState.value
        if (current.isRunning) {
            timerJob?.cancel()
            _timerState.value = current.copy(isRunning = false)
        } else {
            _timerState.value = current.copy(isRunning = true)
            timerJob?.cancel()
            timerJob = viewModelScope.launch {
                while (_timerState.value.isRunning && _timerState.value.remainingSeconds > 0) {
                    delay(1000L)
                    val next = _timerState.value.remainingSeconds - 1
                    _timerState.value = _timerState.value.copy(remainingSeconds = next)
                    if (next <= 0) {
                        completeFocusSession(autoCompleted = true)
                        break
                    }
                }
            }
        }
    }

    fun resetTimer() {
        timerJob?.cancel()
        val current = _timerState.value
        _timerState.value = current.copy(
            remainingSeconds = current.totalSeconds,
            isRunning = false
        )
    }

    fun completeFocusSession(autoCompleted: Boolean = false) {
        timerJob?.cancel()
        val current = _timerState.value
        val elapsedMinutes = ((current.totalSeconds - current.remainingSeconds) / 60)
            .coerceAtLeast(if (autoCompleted) current.mode.defaultMinutes else 1)

        _timerState.value = current.copy(
            remainingSeconds = current.totalSeconds,
            isRunning = false
        )

        viewModelScope.launch {
            repository.logFocusSession(
                userId = currentUserId,
                subject = current.subject,
                taskLabel = current.taskLabel,
                durationMinutes = elapsedMinutes,
                mode = current.mode
            ).onSuccess {
                _toolBanner.value = "Logged ${elapsedMinutes}m focus session for ${current.subject}."
            }.onFailure { e ->
                _toolBanner.value = e.localizedMessage ?: "Failed to save focus session."
            }
        }
    }

    fun dismissBanner() {
        _toolBanner.value = null
    }
}
