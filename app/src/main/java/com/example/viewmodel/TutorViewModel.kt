package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.StudyAiService
import com.example.core.UiState
import com.example.core.unwrapFirestoreError
import com.example.data.StudentRepository
import com.example.model.StudentProfile
import com.example.model.TutorMessage
import com.example.model.TutorStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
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

private const val TAG = "TutorVM"

@OptIn(ExperimentalCoroutinesApi::class)
class TutorViewModel(
    private val repository: StudentRepository,
    private val aiService: StudyAiService,
    private val currentUserId: String
) : ViewModel() {

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    private val _selectedSubject = MutableStateFlow("General Studies")
    val selectedSubject: StateFlow<String> = _selectedSubject.asStateFlow()

    private val _selectedMode = MutableStateFlow(TutorStyle.SOCRATIC)
    val selectedMode: StateFlow<TutorStyle> = _selectedMode.asStateFlow()

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    val messagesState: StateFlow<UiState<List<TutorMessage>>> =
        _activeSessionId.flatMapLatest { sessionId ->
            if (sessionId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(currentUserId, sessionId)
                    .map<List<TutorMessage>, UiState<List<TutorMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = unwrapFirestoreError(error)
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing chat messages", rootError)
                        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load messages"))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Success(emptyList())
        )

    fun selectSession(sessionId: String?, subject: String, mode: TutorStyle) {
        _activeSessionId.value = sessionId
        _selectedSubject.value = subject
        _selectedMode.value = mode
        _errorMessage.value = null
    }

    fun startNewSession(subject: String, mode: TutorStyle) {
        _activeSessionId.value = null
        _selectedSubject.value = subject
        _selectedMode.value = mode
        _streamingReply.value = null
        _errorMessage.value = null
    }

    fun updateSubject(subject: String) {
        _selectedSubject.value = subject
    }

    fun updateMode(mode: TutorStyle) {
        _selectedMode.value = mode
        val sid = _activeSessionId.value ?: return
        viewModelScope.launch {
            repository.updateSessionMode(currentUserId, sid, mode)
        }
    }

    fun sendMessage(
        profile: StudentProfile?,
        userPrompt: String,
        attachedBitmap: Bitmap?,
        attachmentLabel: String
    ) {
        if (_isSending.value) return
        val cleanPrompt = userPrompt.trim()
        if (cleanPrompt.isBlank() && attachedBitmap == null) return

        val historySnapshot = (messagesState.value as? UiState.Success)?.data ?: emptyList()

        viewModelScope.launch {
            _isSending.value = true
            _errorMessage.value = null
            _streamingReply.value = ""

            try {
                val sid = _activeSessionId.value ?: run {
                    val title = cleanPrompt.ifBlank { "Visual Study Help" }.take(60)
                    val createResult = repository.createChatSession(
                        userId = currentUserId,
                        title = title,
                        subject = _selectedSubject.value,
                        tutorMode = _selectedMode.value
                    )
                    val newId = createResult.getOrElse { e ->
                        _isSending.value = false
                        _streamingReply.value = null
                        _errorMessage.value = e.localizedMessage ?: "Could not start tutor session."
                        return@launch
                    }
                    _activeSessionId.value = newId
                    newId
                }

                val fullReply = aiService.streamTutorReply(
                    profile = profile,
                    subject = _selectedSubject.value,
                    tutorStyle = _selectedMode.value,
                    history = historySnapshot,
                    userPrompt = cleanPrompt,
                    attachedBitmap = attachedBitmap,
                    onDelta = { accumulated ->
                        _streamingReply.value = accumulated
                    }
                )

                if (fullReply.isBlank()) {
                    _errorMessage.value = "AI Tutor returned an empty response. Please try again."
                    _streamingReply.value = null
                    _isSending.value = false
                    return@launch
                }

                val persistResult = repository.appendTutorTurn(
                    userId = currentUserId,
                    sessionId = sid,
                    userText = cleanPrompt.ifBlank { "Analyze attached study image" },
                    modelText = fullReply,
                    hasAttachment = attachedBitmap != null,
                    attachmentLabel = attachmentLabel
                )
                persistResult.onFailure { e ->
                    _errorMessage.value = e.localizedMessage ?: "Failed to save chat turn."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Tutor stream timed out", e)
                _errorMessage.value = "AI Tutor timed out. Please try a shorter prompt or retry."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Tutor generation failed", e)
                _errorMessage.value = e.localizedMessage ?: "AI Tutor request failed."
            } finally {
                _streamingReply.value = null
                _isSending.value = false
            }
        }
    }

    fun dismissError() {
        _errorMessage.value = null
    }
}
