package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AcademicLevel(val label: String, val subtitle: String) {
    HIGH_SCHOOL("High School", "AP, IB & Exam Prep"),
    UNDERGRADUATE("Undergraduate", "Bachelor's & University"),
    GRADUATE("Graduate", "Master's, PhD & Research"),
    SELF_LEARNER("Independent", "Certifications & Upskilling");

    companion object {
        fun fromRaw(raw: String?): AcademicLevel =
            entries.firstOrNull { it.name == raw } ?: UNDERGRADUATE
    }
}

enum class TutorStyle(val label: String, val promptDirective: String) {
    SOCRATIC(
        "Socratic Coach",
        "Guide the student with probing questions and intuition builders before revealing the full answer."
    ),
    CONCISE(
        "Direct & Concise",
        "Deliver crisp, high-signal explanations using structured bullet points and clear takeaways."
    ),
    STEP_BY_STEP(
        "Step-by-Step",
        "Break every solution into numbered logical steps, highlighting formulas, definitions, and edge cases."
    ),
    EXAM_PREP(
        "Exam Drill",
        "Explain concepts with exam-style rigor, common pitfalls to avoid, and quick self-check questions."
    );

    companion object {
        fun fromRaw(raw: String?): TutorStyle =
            entries.firstOrNull { it.name == raw } ?: SOCRATIC
    }
}

enum class QuizDifficulty(val label: String) {
    FOUNDATIONAL("Foundational"),
    INTERMEDIATE("Intermediate"),
    EXAM_READY("Exam Ready");

    companion object {
        fun fromRaw(raw: String?): QuizDifficulty =
            entries.firstOrNull { it.name == raw } ?: INTERMEDIATE
    }
}

enum class FocusMode(val label: String, val defaultMinutes: Int) {
    POMODORO("Pomodoro 25m", 25),
    DEEP_WORK("Deep Work 50m", 50),
    QUICK_REVIEW("Quick Sprint 15m", 15);

    companion object {
        fun fromRaw(raw: String?): FocusMode =
            entries.firstOrNull { it.name == raw } ?: POMODORO
    }
}

enum class MessageSender {
    USER,
    MODEL;

    companion object {
        fun fromRaw(raw: String?): MessageSender =
            entries.firstOrNull { it.name == raw } ?: USER
    }
}

@Keep
@IgnoreExtraProperties
data class StudentProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val institution: String = "",
    val majorOrTrack: String = "",
    val academicLevel: String = AcademicLevel.UNDERGRADUATE.name,
    val dailyGoalMinutes: Long = 60L,
    val subjects: List<String> = emptyList(),
    val tutorStyle: String = TutorStyle.SOCRATIC.name,
    val onboardingComplete: Boolean = false,
    val totalFocusMinutes: Long = 0L,
    val totalQuizzesCompleted: Long = 0L,
    val studyStreakDays: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun academicLevelEnum(): AcademicLevel = AcademicLevel.fromRaw(academicLevel)
    fun tutorStyleEnum(): TutorStyle = TutorStyle.fromRaw(tutorStyle)
}

@Keep
@IgnoreExtraProperties
data class StudyNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "",
    val rawContent: String = "",
    val aiSummary: String = "",
    val keyConcepts: List<String> = emptyList(),
    val starred: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FlashcardDeck(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "",
    val cardCount: Long = 0L,
    val masteredCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FlashcardItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deckId: String = "",
    val front: String = "",
    val back: String = "",
    val hint: String = "",
    val mastered: Boolean = false,
    val reviewCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TutorSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "",
    val tutorMode: String = TutorStyle.SOCRATIC.name,
    val messageCount: Long = 0L,
    val lastMessagePreview: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun tutorModeEnum(): TutorStyle = TutorStyle.fromRaw(tutorMode)
}

@Keep
@IgnoreExtraProperties
data class TutorMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val sender: String = MessageSender.USER.name,
    val text: String = "",
    val hasAttachment: Boolean = false,
    val attachmentLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun senderEnum(): MessageSender = MessageSender.fromRaw(sender)
}

@Keep
@IgnoreExtraProperties
data class StudyQuiz(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "",
    val difficulty: String = QuizDifficulty.INTERMEDIATE.name,
    val questionCount: Long = 0L,
    val score: Long = 0L,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun difficultyEnum(): QuizDifficulty = QuizDifficulty.fromRaw(difficulty)
}

@Keep
@IgnoreExtraProperties
data class QuizQuestionItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val quizId: String = "",
    val prompt: String = "",
    val options: List<String> = emptyList(),
    val correctIndex: Long = 0L,
    val selectedIndex: Long = -1L,
    val explanation: String = "",
    val orderIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FocusSessionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subject: String = "",
    val taskLabel: String = "",
    val durationMinutes: Long = 25L,
    val mode: String = FocusMode.POMODORO.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun modeEnum(): FocusMode = FocusMode.fromRaw(mode)
}

// Structured AI output models (not stored directly as Firestore docs)
data class GeneratedNoteAnalysis(
    val suggestedTitle: String,
    val summary: String,
    val keyConcepts: List<String>
)

data class GeneratedCard(
    val front: String,
    val back: String,
    val hint: String
)

data class GeneratedQuestion(
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)
