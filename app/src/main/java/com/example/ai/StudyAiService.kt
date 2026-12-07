package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.GeneratedCard
import com.example.model.GeneratedNoteAnalysis
import com.example.model.GeneratedQuestion
import com.example.model.MessageSender
import com.example.model.QuizDifficulty
import com.example.model.StudentProfile
import com.example.model.TutorMessage
import com.example.model.TutorStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "StudyAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class StudyAiService {

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    // --- 1. Multi-turn Multimodal AI Tutor ---

    private fun buildTutorModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemPrompt) }
    )

    suspend fun streamTutorReply(
        profile: StudentProfile?,
        subject: String,
        tutorStyle: TutorStyle,
        history: List<TutorMessage>,
        userPrompt: String,
        attachedBitmap: Bitmap?,
        onDelta: (String) -> Unit
    ): String {
        val studentSummary = buildString {
            append("You are StudyBuddy, a professional academic AI tutor for students. ")
            if (profile != null) {
                append("Student: ${profile.displayName}. ")
                append("Academic level: ${profile.academicLevelEnum().label}. ")
                if (profile.majorOrTrack.isNotBlank()) {
                    append("Major/Track: ${profile.majorOrTrack}. ")
                }
            }
            append("Current subject: $subject. ")
            append("Pedagogy style: ${tutorStyle.label} — ${tutorStyle.promptDirective} ")
            append("Keep formatting clean and readable on mobile (clear headings, numbered steps, concise formulas).")
        }

        val primary = buildTutorModel(PRIMARY_MODEL, ThinkingLevel.LOW, studentSummary)
        val fallback = buildTutorModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, studentSummary)

        val chatHistory: List<Content> = history.takeLast(16).map { msg ->
            val role = if (msg.senderEnum() == MessageSender.USER) "user" else "model"
            content(role) { text(msg.text) }
        }

        val userContent = content("user") {
            if (attachedBitmap != null) {
                image(attachedBitmap)
            }
            text(userPrompt.ifBlank { "Please analyze and explain the attached study problem or notes." })
        }

        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onDelta(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    // --- 2. Smart Note Summarizer & Concept Extractor ---

    private val noteAnalysisSchema = Schema.obj(
        properties = mapOf(
            "suggestedTitle" to Schema.string(description = "A concise, descriptive title for these study notes"),
            "summary" to Schema.string(description = "A clear, structured academic summary covering core thesis, mechanisms, and takeaways"),
            "keyConcepts" to Schema.array(
                items = Schema.string(description = "Key term or concept with a short 1-sentence definition"),
                description = "3 to 7 high-yield concepts or formulas extracted from the notes"
            )
        )
    )

    private fun noteAnalysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = noteAnalysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryNoteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = noteAnalysisConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackNoteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = noteAnalysisConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun summarizeNote(
        subject: String,
        rawNotes: String,
        attachedBitmap: Bitmap? = null
    ): GeneratedNoteAnalysis {
        val prompt = content {
            if (attachedBitmap != null) {
                image(attachedBitmap)
            }
            text(
                "Subject: $subject\n" +
                    "Analyze these student study notes (and any attached whiteboard/notebook photo). " +
                    "Return a clean suggestedTitle, an academic summary, and 3-7 keyConcepts.\n\n" +
                    rawNotes
            )
        }

        val jsonString = runWithFallback(primaryNoteModel, fallbackNoteModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val json = JSONObject(jsonString)
        val title = json.optString("suggestedTitle", "$subject Notes")
        val summary = json.optString("summary", "")
        val conceptsArr = json.optJSONArray("keyConcepts")
        val concepts = if (conceptsArr != null) {
            (0 until conceptsArr.length()).mapNotNull { idx ->
                conceptsArr.optString(idx).takeIf { it.isNotBlank() }
            }
        } else emptyList()

        return GeneratedNoteAnalysis(
            suggestedTitle = title,
            summary = summary,
            keyConcepts = concepts
        )
    }

    // --- 3. Flashcard Deck Generator ---

    private val flashcardSchema = Schema.obj(
        properties = mapOf(
            "cards" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "front" to Schema.string(description = "Question, term, or active-recall prompt"),
                        "back" to Schema.string(description = "Clear, accurate answer or definition"),
                        "hint" to Schema.string(description = "Short memory cue or formula hint")
                    )
                ),
                description = "List of 5 to 10 high-yield active-recall flashcards"
            )
        )
    )

    private fun flashcardConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = flashcardSchema
        maxOutputTokens = 6144
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryFlashcardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = flashcardConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackFlashcardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = flashcardConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun generateFlashcards(
        subject: String,
        topicOrNotes: String,
        cardCount: Int = 6
    ): List<GeneratedCard> {
        val count = cardCount.coerceIn(3, 12)
        val prompt = """
            Create $count active-recall flashcards for a student studying "$subject".
            Source material / topic:
            $topicOrNotes
            Make each front concise and testable, each back thorough yet memorable, and each hint a helpful nudge without giving away the full answer.
        """.trimIndent()

        val jsonString = runWithFallback(primaryFlashcardModel, fallbackFlashcardModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val json = JSONObject(jsonString)
        val cardsArr = json.getJSONArray("cards")
        return (0 until cardsArr.length()).mapNotNull { i ->
            val obj = cardsArr.optJSONObject(i) ?: return@mapNotNull null
            val front = obj.optString("front").trim()
            val back = obj.optString("back").trim()
            val hint = obj.optString("hint").trim()
            if (front.isNotBlank() && back.isNotBlank()) {
                GeneratedCard(front = front, back = back, hint = hint)
            } else null
        }
    }

    // --- 4. Practice Quiz Generator ---

    private val quizSchema = Schema.obj(
        properties = mapOf(
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "prompt" to Schema.string(description = "Clear multiple-choice question"),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "Exactly 4 distinct answer choices"
                        ),
                        "correctIndex" to Schema.integer(description = "0-based index (0 to 3) of the correct option"),
                        "explanation" to Schema.string(description = "Why the correct answer is right and why common distractors are wrong")
                    )
                ),
                description = "List of multiple-choice questions"
            )
        )
    )

    private fun quizConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = quizSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryQuizModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = quizConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackQuizModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = quizConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun generateQuiz(
        subject: String,
        topicOrNotes: String,
        difficulty: QuizDifficulty,
        questionCount: Int = 5
    ): List<GeneratedQuestion> {
        val count = questionCount.coerceIn(3, 10)
        val prompt = """
            Generate a $count-question multiple-choice practice quiz for a student studying "$subject".
            Difficulty level: ${difficulty.label}.
            Topic / Notes:
            $topicOrNotes
            Provide exactly 4 plausible options per question, a valid 0-based correctIndex (0..3), and a clear explanation.
        """.trimIndent()

        val jsonString = runWithFallback(primaryQuizModel, fallbackQuizModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val json = JSONObject(jsonString)
        val qArr = json.getJSONArray("questions")
        return (0 until qArr.length()).mapNotNull { i ->
            val obj = qArr.optJSONObject(i) ?: return@mapNotNull null
            val qPrompt = obj.optString("prompt").trim()
            val optArr = obj.optJSONArray("options") ?: return@mapNotNull null
            val options = (0 until optArr.length()).mapNotNull { j ->
                optArr.optString(j).trim().takeIf { it.isNotBlank() }
            }
            val correctIndex = obj.optInt("correctIndex", 0).coerceIn(0, (options.size - 1).coerceAtLeast(0))
            val explanation = obj.optString("explanation").trim()
            if (qPrompt.isNotBlank() && options.size >= 2) {
                GeneratedQuestion(
                    prompt = qPrompt,
                    options = options,
                    correctIndex = correctIndex,
                    explanation = explanation
                )
            } else null
        }
    }

    // --- 5. Daily AI Study Plan Coach ---

    private val primaryCoachModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    suspend fun generateDailyStudyBrief(profile: StudentProfile): String {
        val subjectsText = profile.subjects.joinToString(", ").ifBlank { "General Studies" }
        val prompt = """
            Give a crisp, motivating 3-bullet daily study strategy (max 85 words total) for ${profile.displayName},
            a ${profile.academicLevelEnum().label} student studying ${profile.majorOrTrack.ifBlank { subjectsText }}.
            Daily goal: ${profile.dailyGoalMinutes} minutes. Subjects: $subjectsText.
            Focus on active recall, spaced repetition, and a Pomodoro block.
        """.trimIndent()

        return withTimeout(20_000L) {
            val buffer = StringBuilder()
            primaryCoachModel.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString().trim()
        }
    }
}
