package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.core.unwrapFirestoreError
import com.example.model.AcademicLevel
import com.example.model.FlashcardDeck
import com.example.model.FlashcardItem
import com.example.model.FocusMode
import com.example.model.FocusSessionRecord
import com.example.model.GeneratedCard
import com.example.model.GeneratedQuestion
import com.example.model.MessageSender
import com.example.model.QuizDifficulty
import com.example.model.QuizQuestionItem
import com.example.model.StudentProfile
import com.example.model.StudyNote
import com.example.model.StudyQuiz
import com.example.model.TutorMessage
import com.example.model.TutorSession
import com.example.model.TutorStyle
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class StudentRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    // --- Profile ---

    fun observeProfile(userId: String): Flow<StudentProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            userDoc(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            StudentProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureInitialProfile(
        userId: String,
        displayName: String,
        email: String,
        photoUrl: String?
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val docRef = userDoc(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = displayName.trim().ifBlank { "Student Scholar" }.take(80)
                val safeEmail = email.trim().take(160)
                val safePhoto = photoUrl?.trim()?.take(500)?.takeIf { it.isNotBlank() }
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to safePhoto,
                    "institution" to "",
                    "majorOrTrack" to "",
                    "academicLevel" to AcademicLevel.UNDERGRADUATE.name,
                    "dailyGoalMinutes" to 60L,
                    "subjects" to listOf("Mathematics", "Computer Science"),
                    "tutorStyle" to TutorStyle.SOCRATIC.name,
                    "onboardingComplete" to false,
                    "totalFocusMinutes" to 0L,
                    "totalQuizzesCompleted" to 0L,
                    "studyStreakDays" to 1L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveStudentProfile(
        userId: String,
        displayName: String,
        institution: String,
        majorOrTrack: String,
        academicLevel: AcademicLevel,
        dailyGoalMinutes: Int,
        subjects: List<String>,
        tutorStyle: TutorStyle,
        onboardingComplete: Boolean = true
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val safeName = displayName.trim().ifBlank { "Student Scholar" }.take(80)
            val safeInstitution = institution.trim().take(120)
            val safeMajor = majorOrTrack.trim().take(120)
            val safeGoal = dailyGoalMinutes.coerceIn(10, 480).toLong()
            val safeSubjects = subjects.map { it.trim().take(50) }.filter { it.isNotBlank() }.distinct().take(12)

            userDoc(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "institution" to safeInstitution,
                    "majorOrTrack" to safeMajor,
                    "academicLevel" to academicLevel.name,
                    "dailyGoalMinutes" to safeGoal,
                    "subjects" to safeSubjects,
                    "tutorStyle" to tutorStyle.name,
                    "onboardingComplete" to onboardingComplete,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Notes ---

    fun observeNotes(userId: String): Flow<List<StudyNote>> = observeUserSubcollection(
        userId = userId,
        subcollection = "notes",
        clazz = StudyNote::class.java
    )

    suspend fun saveNote(
        userId: String,
        title: String,
        subject: String,
        rawContent: String,
        aiSummary: String,
        keyConcepts: List<String>
    ): Result<String> {
        var docPath = "users/$userId/notes"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = userDoc(uid).collection("notes").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifBlank { "Untitled Study Note" }.take(120),
                "subject" to subject.trim().ifBlank { "General" }.take(60),
                "rawContent" to rawContent.trim().ifBlank { "No content" }.take(15000),
                "aiSummary" to aiSummary.trim().take(8000),
                "keyConcepts" to keyConcepts.map { it.trim().take(120) }.filter { it.isNotBlank() }.take(15),
                "starred" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateNoteAnalysis(
        userId: String,
        noteId: String,
        title: String,
        subject: String,
        rawContent: String,
        aiSummary: String,
        keyConcepts: List<String>
    ): Result<Unit> {
        val docPath = "users/$userId/notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(noteId.isNotBlank())
            userDoc(uid).collection("notes").document(noteId).update(
                mapOf(
                    "title" to title.trim().ifBlank { "Untitled Study Note" }.take(120),
                    "subject" to subject.trim().ifBlank { "General" }.take(60),
                    "rawContent" to rawContent.trim().ifBlank { "No content" }.take(15000),
                    "aiSummary" to aiSummary.trim().take(8000),
                    "keyConcepts" to keyConcepts.map { it.trim().take(120) }.filter { it.isNotBlank() }.take(15),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleNoteStar(userId: String, noteId: String, starred: Boolean): Result<Unit> {
        val docPath = "users/$userId/notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("notes").document(noteId).update(
                mapOf(
                    "starred" to starred,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(userId: String, noteId: String): Result<Unit> {
        val docPath = "users/$userId/notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("notes").document(noteId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Flashcards ---

    fun observeDecks(userId: String): Flow<List<FlashcardDeck>> = observeUserSubcollection(
        userId = userId,
        subcollection = "decks",
        clazz = FlashcardDeck::class.java
    )

    fun observeDeckCards(userId: String, deckId: String): Flow<List<FlashcardItem>> = flow {
        require(userId.isNotBlank() && deckId.isNotBlank())
        val path = "users/$userId/decks/$deckId/cards"
        emitAll(
            userDoc(userId).collection("decks").document(deckId).collection("cards")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FlashcardItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createDeckWithCards(
        userId: String,
        title: String,
        subject: String,
        cards: List<GeneratedCard>
    ): Result<String> {
        var path = "users/$userId/decks"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val safeCards = cards.filter { it.front.isNotBlank() && it.back.isNotBlank() }.take(30)
            require(safeCards.isNotEmpty()) { "Deck must contain at least one flashcard." }

            val deckRef = userDoc(uid).collection("decks").document()
            path = deckRef.path
            val batch = db.batch()
            batch.set(
                deckRef,
                mapOf(
                    "userId" to uid,
                    "title" to title.trim().ifBlank { "Study Deck" }.take(120),
                    "subject" to subject.trim().ifBlank { "General" }.take(60),
                    "cardCount" to safeCards.size.toLong(),
                    "masteredCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            safeCards.forEach { card ->
                val cardRef = deckRef.collection("cards").document()
                batch.set(
                    cardRef,
                    mapOf(
                        "userId" to uid,
                        "deckId" to deckRef.id,
                        "front" to card.front.trim().take(500),
                        "back" to card.back.trim().take(1000),
                        "hint" to card.hint.trim().take(300),
                        "mastered" to false,
                        "reviewCount" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(deckRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordCardReview(
        userId: String,
        deckId: String,
        card: FlashcardItem,
        newMastered: Boolean
    ): Result<Unit> {
        val path = "users/$userId/decks/$deckId/cards/${card.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val deckRef = userDoc(uid).collection("decks").document(deckId)
            val cardRef = deckRef.collection("cards").document(card.id)
            val delta = when {
                !card.mastered && newMastered -> 1L
                card.mastered && !newMastered -> -1L
                else -> 0L
            }

            val batch = db.batch()
            batch.update(
                cardRef,
                mapOf(
                    "mastered" to newMastered,
                    "reviewCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (delta != 0L) {
                batch.update(
                    deckRef,
                    mapOf(
                        "masteredCount" to FieldValue.increment(delta),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDeck(userId: String, deckId: String): Result<Unit> {
        val path = "users/$userId/decks/$deckId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val deckRef = userDoc(uid).collection("decks").document(deckId)
            val cardsSnap = deckRef.collection("cards").get().await()
            val batch = db.batch()
            cardsSnap.documents.forEach { batch.delete(it.reference) }
            batch.delete(deckRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- AI Tutor Sessions & Messages ---

    fun observeChatSessions(userId: String): Flow<List<TutorSession>> = observeUserSubcollection(
        userId = userId,
        subcollection = "chatSessions",
        clazz = TutorSession::class.java
    )

    fun observeMessages(userId: String, sessionId: String): Flow<List<TutorMessage>> = flow {
        require(userId.isNotBlank() && sessionId.isNotBlank())
        val path = "users/$userId/chatSessions/$sessionId/messages"
        emitAll(
            userDoc(userId).collection("chatSessions").document(sessionId).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TutorMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createChatSession(
        userId: String,
        title: String,
        subject: String,
        tutorMode: TutorStyle
    ): Result<String> {
        var path = "users/$userId/chatSessions"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val ref = userDoc(uid).collection("chatSessions").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "title" to title.trim().ifBlank { "AI Tutor Session" }.take(120),
                    "subject" to subject.trim().ifBlank { "General" }.take(60),
                    "tutorMode" to tutorMode.name,
                    "messageCount" to 0L,
                    "lastMessagePreview" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun appendTutorTurn(
        userId: String,
        sessionId: String,
        userText: String,
        modelText: String,
        hasAttachment: Boolean,
        attachmentLabel: String
    ): Result<Unit> {
        val path = "users/$userId/chatSessions/$sessionId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val sessionRef = userDoc(uid).collection("chatSessions").document(sessionId)
            val messagesCol = sessionRef.collection("messages")
            val userMsgRef = messagesCol.document()
            val modelMsgRef = messagesCol.document()

            val batch = db.batch()
            batch.set(
                userMsgRef,
                mapOf(
                    "userId" to uid,
                    "sessionId" to sessionId,
                    "sender" to MessageSender.USER.name,
                    "text" to userText.trim().ifBlank { "Image question" }.take(15000),
                    "hasAttachment" to hasAttachment,
                    "attachmentLabel" to attachmentLabel.trim().take(120),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                modelMsgRef,
                mapOf(
                    "userId" to uid,
                    "sessionId" to sessionId,
                    "sender" to MessageSender.MODEL.name,
                    "text" to modelText.trim().ifBlank { "Done." }.take(15000),
                    "hasAttachment" to false,
                    "attachmentLabel" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                sessionRef,
                mapOf(
                    "messageCount" to FieldValue.increment(2L),
                    "lastMessagePreview" to modelText.trim().take(280),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSessionMode(userId: String, sessionId: String, mode: TutorStyle): Result<Unit> {
        val path = "users/$userId/chatSessions/$sessionId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("chatSessions").document(sessionId).update(
                mapOf(
                    "tutorMode" to mode.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Quizzes ---

    fun observeQuizzes(userId: String): Flow<List<StudyQuiz>> = observeUserSubcollection(
        userId = userId,
        subcollection = "quizzes",
        clazz = StudyQuiz::class.java
    )

    fun observeQuizQuestions(userId: String, quizId: String): Flow<List<QuizQuestionItem>> = flow {
        require(userId.isNotBlank() && quizId.isNotBlank())
        val path = "users/$userId/quizzes/$quizId/questions"
        emitAll(
            userDoc(userId).collection("quizzes").document(quizId).collection("questions")
                .orderBy("orderIndex", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        QuizQuestionItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createQuizWithQuestions(
        userId: String,
        title: String,
        subject: String,
        difficulty: QuizDifficulty,
        questions: List<GeneratedQuestion>
    ): Result<String> {
        var path = "users/$userId/quizzes"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val safeQuestions = questions.filter {
                it.prompt.isNotBlank() && it.options.size in 2..6
            }.take(20)
            require(safeQuestions.isNotEmpty()) { "Quiz must include at least one valid question." }

            val quizRef = userDoc(uid).collection("quizzes").document()
            path = quizRef.path
            val batch = db.batch()
            batch.set(
                quizRef,
                mapOf(
                    "userId" to uid,
                    "title" to title.trim().ifBlank { "Practice Quiz" }.take(140),
                    "subject" to subject.trim().ifBlank { "General" }.take(60),
                    "difficulty" to difficulty.name,
                    "questionCount" to safeQuestions.size.toLong(),
                    "score" to 0L,
                    "completed" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            safeQuestions.forEachIndexed { idx, q ->
                val cleanOptions = q.options.map { it.trim().ifBlank { "Option" }.take(300) }.take(6)
                val safeCorrect = q.correctIndex.coerceIn(0, cleanOptions.lastIndex)
                val qRef = quizRef.collection("questions").document()
                batch.set(
                    qRef,
                    mapOf(
                        "userId" to uid,
                        "quizId" to quizRef.id,
                        "prompt" to q.prompt.trim().take(800),
                        "options" to cleanOptions,
                        "correctIndex" to safeCorrect.toLong(),
                        "selectedIndex" to -1L,
                        "explanation" to q.explanation.trim().take(1200),
                        "orderIndex" to idx.toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(quizRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun selectQuizAnswer(
        userId: String,
        quizId: String,
        questionId: String,
        selectedIndex: Int
    ): Result<Unit> {
        val path = "users/$userId/quizzes/$quizId/questions/$questionId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("quizzes").document(quizId)
                .collection("questions").document(questionId)
                .update(
                    mapOf(
                        "selectedIndex" to selectedIndex.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitQuizScore(userId: String, quizId: String, score: Int): Result<Unit> {
        val path = "users/$userId/quizzes/$quizId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("quizzes").document(quizId),
                mapOf(
                    "score" to score.coerceAtLeast(0).toLong(),
                    "completed" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userDoc(uid),
                mapOf(
                    "totalQuizzesCompleted" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Focus Sessions ---

    fun observeFocusSessions(userId: String): Flow<List<FocusSessionRecord>> = observeUserSubcollection(
        userId = userId,
        subcollection = "studySessions",
        clazz = FocusSessionRecord::class.java
    )

    suspend fun logFocusSession(
        userId: String,
        subject: String,
        taskLabel: String,
        durationMinutes: Int,
        mode: FocusMode
    ): Result<Unit> {
        var path = "users/$userId/studySessions"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val safeDuration = durationMinutes.coerceIn(1, 240)
            val sessionRef = userDoc(uid).collection("studySessions").document()
            path = sessionRef.path
            val batch = db.batch()
            batch.set(
                sessionRef,
                mapOf(
                    "userId" to uid,
                    "subject" to subject.trim().ifBlank { "General Study" }.take(60),
                    "taskLabel" to taskLabel.trim().ifBlank { "Focused Study Block" }.take(120),
                    "durationMinutes" to safeDuration.toLong(),
                    "mode" to mode.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userDoc(uid),
                mapOf(
                    "totalFocusMinutes" to FieldValue.increment(safeDuration.toLong()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Shared User-Scoped Subcollection Listener ---

    private fun <T> observeUserSubcollection(
        userId: String,
        subcollection: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/$subcollection"
        emitAll(
            userDoc(userId).collection(subcollection)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        clazz,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }
}
