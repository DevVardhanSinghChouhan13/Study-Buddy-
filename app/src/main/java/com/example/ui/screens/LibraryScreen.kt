package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.UiState
import com.example.model.FlashcardDeck
import com.example.model.FlashcardItem
import com.example.model.QuizDifficulty
import com.example.model.StudentProfile
import com.example.model.StudyNote
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.SubjectChipRow
import com.example.ui.components.decodeScaledBitmapFromUri

enum class LibraryTab { NOTES, FLASHCARDS }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    profile: StudentProfile,
    initialTab: LibraryTab,
    notesState: UiState<List<StudyNote>>,
    decksState: UiState<List<FlashcardDeck>>,
    activeDeckId: String?,
    activeDeckCardsState: UiState<List<FlashcardItem>>,
    isProcessingNote: Boolean,
    isGeneratingDeck: Boolean,
    bannerMessage: String?,
    onDismissBanner: () -> Unit,
    onAnalyzeAndSaveNote: (subject: String, title: String, raw: String, bitmap: Bitmap?, onDone: () -> Unit) -> Unit,
    onToggleStar: (StudyNote) -> Unit,
    onDeleteNote: (String) -> Unit,
    onGenerateDeckFromText: (subject: String, title: String, topicOrNotes: String, onDone: () -> Unit) -> Unit,
    onGenerateQuizFromNote: (subject: String, title: String, content: String) -> Unit,
    onOpenDeck: (String?) -> Unit,
    onReviewCard: (deckId: String, card: FlashcardItem, mastered: Boolean) -> Unit,
    onDeleteDeck: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var showCreateNoteSheet by remember { mutableStateOf(false) }
    var showCreateDeckSheet by remember { mutableStateOf(false) }
    var inspectedNote by remember { mutableStateOf<StudyNote?>(null) }

    val decks = (decksState as? UiState.Success)?.data ?: emptyList()
    val openedDeck = decks.firstOrNull { it.id == activeDeckId }

    if (openedDeck != null) {
        BackHandler { onOpenDeck(null) }
        FlashcardStudyPlayer(
            deck = openedDeck,
            cardsState = activeDeckCardsState,
            onBack = { onOpenDeck(null) },
            onReviewCard = { card, mastered -> onReviewCard(openedDeck.id, card, mastered) }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Switcher
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Study Library",
                    style = MaterialTheme.typography.headlineMedium
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedTab == LibraryTab.NOTES,
                        onClick = { selectedTab = LibraryTab.NOTES },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("tab_notes")
                    ) {
                        Text("Smart Notes")
                    }
                    SegmentedButton(
                        selected = selectedTab == LibraryTab.FLASHCARDS,
                        onClick = { selectedTab = LibraryTab.FLASHCARDS },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("tab_flashcards")
                    ) {
                        Text("Flashcard Decks")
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
                            TextButton(onClick = onDismissBanner) {
                                Text("OK")
                            }
                        }
                    }
                }
            }

            when (selectedTab) {
                LibraryTab.NOTES -> {
                    when (notesState) {
                        is UiState.Loading -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator() }

                        is UiState.Error -> Box(modifier = Modifier.padding(16.dp)) {
                            ErrorBannerCard(message = notesState.message)
                        }

                        is UiState.Success -> {
                            val notes = notesState.data
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (notes.isEmpty()) {
                                    item {
                                        EmptyStateCard(
                                            icon = Icons.Filled.Description,
                                            title = "Your Smart Notes Vault",
                                            description = "Paste lecture notes or pick a whiteboard photo. StudyBuddy summarizes key takeaways and builds flashcards in one tap.",
                                            actionLabel = "Summarize New Note",
                                            onAction = { showCreateNoteSheet = true }
                                        )
                                    }
                                } else {
                                    items(notes, key = { it.id }) { note ->
                                        StudyNoteCard(
                                            note = note,
                                            onClick = { inspectedNote = note },
                                            onToggleStar = { onToggleStar(note) },
                                            onDelete = { onDeleteNote(note.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                LibraryTab.FLASHCARDS -> {
                    when (decksState) {
                        is UiState.Loading -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator() }

                        is UiState.Error -> Box(modifier = Modifier.padding(16.dp)) {
                            ErrorBannerCard(message = decksState.message)
                        }

                        is UiState.Success -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (decks.isEmpty()) {
                                    item {
                                        EmptyStateCard(
                                            icon = Icons.Filled.Style,
                                            title = "Active-Recall Flashcards",
                                            description = "Generate crisp study decks from any topic or syllabus and track your mastery.",
                                            actionLabel = "Generate AI Deck",
                                            onAction = { showCreateDeckSheet = true }
                                        )
                                    }
                                } else {
                                    items(decks, key = { it.id }) { deck ->
                                        FlashcardDeckCard(
                                            deck = deck,
                                            onOpen = { onOpenDeck(deck.id) },
                                            onDelete = { onDeleteDeck(deck.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                if (selectedTab == LibraryTab.NOTES) showCreateNoteSheet = true
                else showCreateDeckSheet = true
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("library_fab")
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = if (selectedTab == LibraryTab.NOTES) "Create Smart Note" else "Create Flashcard Deck"
            )
        }
    }

    // Create Smart Note Sheet
    if (showCreateNoteSheet) {
        var subject by remember { mutableStateOf(profile.subjects.firstOrNull() ?: "General Studies") }
        var title by remember { mutableStateOf("") }
        var rawNotes by remember { mutableStateOf("") }
        var noteBitmap by remember { mutableStateOf<Bitmap?>(null) }
        val picker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) noteBitmap = decodeScaledBitmapFromUri(context, uri, maxDim = 1024)
        }

        ModalBottomSheet(onDismissRequest = { if (!isProcessingNote) showCreateNoteSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("New AI Smart Note", style = MaterialTheme.typography.titleLarge)
                SubjectChipRow(
                    subjects = profile.subjects,
                    selectedSubject = subject,
                    onSelectSubject = { subject = it }
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(120) },
                    label = { Text("Title (optional — AI can suggest)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = rawNotes,
                    onValueChange = { rawNotes = it.take(15000) },
                    label = { Text("Paste lecture notes, textbook excerpt, or key points") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_raw_input")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (noteBitmap == null) "Attach Photo" else "Change Photo")
                    }
                    if (noteBitmap != null) {
                        Image(
                            bitmap = noteBitmap!!.asImageBitmap(),
                            contentDescription = "Note photo",
                            modifier = Modifier
                                .size(44.dp)
                                .clip(MaterialTheme.shapes.small),
                            contentScale = ContentScale.Crop
                        )
                        IconButton(onClick = { noteBitmap = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear photo")
                        }
                    }
                }

                Button(
                    onClick = {
                        onAnalyzeAndSaveNote(subject, title, rawNotes, noteBitmap) {
                            showCreateNoteSheet = false
                        }
                    },
                    enabled = !isProcessingNote && (rawNotes.isNotBlank() || noteBitmap != null),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("note_summarize_save_button")
                ) {
                    if (isProcessingNote) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Summarizing with AI...")
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Summarize & Save")
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Create Flashcard Deck Sheet
    if (showCreateDeckSheet) {
        var subject by remember { mutableStateOf(profile.subjects.firstOrNull() ?: "General Studies") }
        var title by remember { mutableStateOf("") }
        var topic by remember { mutableStateOf("") }

        ModalBottomSheet(onDismissRequest = { if (!isGeneratingDeck) showCreateDeckSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Generate AI Flashcard Deck", style = MaterialTheme.typography.titleLarge)
                SubjectChipRow(
                    subjects = profile.subjects,
                    selectedSubject = subject,
                    onSelectSubject = { subject = it }
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(120) },
                    label = { Text("Deck Title") },
                    placeholder = { Text("e.g. Cellular Respiration Key Pathways") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it.take(6000) },
                    label = { Text("Topic or source notes") },
                    minLines = 3,
                    maxLines = 7,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("deck_topic_input")
                )
                Button(
                    onClick = {
                        onGenerateDeckFromText(subject, title, topic) {
                            showCreateDeckSheet = false
                        }
                    },
                    enabled = !isGeneratingDeck && topic.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("deck_generate_button")
                ) {
                    if (isGeneratingDeck) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Building 6 Flashcards...")
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate Deck")
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Note Detail Sheet (with 1-tap Deck & Quiz generation!)
    inspectedNote?.let { note ->
        ModalBottomSheet(onDismissRequest = { inspectedNote = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(note.subject, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                Text(note.title, style = MaterialTheme.typography.headlineMedium)

                if (note.aiSummary.isNotBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("AI Summary", style = MaterialTheme.typography.titleMedium)
                            Text(note.aiSummary, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                if (note.keyConcepts.isNotEmpty()) {
                    Text("Key Concepts", style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        note.keyConcepts.forEach { concept ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = concept,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                Text("Original Notes", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = note.rawContent,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onGenerateDeckFromText(note.subject, "${note.title} Deck", note.rawContent) {
                                inspectedNote = null
                                selectedTab = LibraryTab.FLASHCARDS
                            }
                        },
                        enabled = !isGeneratingDeck,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Style, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Make Deck")
                    }
                    Button(
                        onClick = {
                            onGenerateQuizFromNote(note.subject, "${note.title} Quiz", note.rawContent)
                            inspectedNote = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Quiz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Quiz Me")
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun StudyNoteCard(
    note: StudyNote,
    onClick: () -> Unit,
    onToggleStar: () -> Unit,
    onDelete: () -> Unit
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
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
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
                Row {
                    IconButton(onClick = onToggleStar) {
                        Icon(
                            imageVector = if (note.starred) Icons.Filled.Star else Icons.Filled.StarBorder,
                            contentDescription = "Bookmark note",
                            tint = if (note.starred) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete note",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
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
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FlashcardDeckCard(
    deck: FlashcardDeck,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val progress = if (deck.cardCount > 0L) {
        (deck.masteredCount.toFloat() / deck.cardCount.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onOpen),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = deck.subject,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Delete flashcard deck",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(text = deck.title, style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${deck.masteredCount} of ${deck.cardCount} mastered",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = MaterialTheme.colorScheme.secondary,
                strokeCap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun FlashcardStudyPlayer(
    deck: FlashcardDeck,
    cardsState: UiState<List<FlashcardItem>>,
    onBack: () -> Unit,
    onReviewCard: (FlashcardItem, Boolean) -> Unit
) {
    var currentIndex by remember(deck.id) { mutableIntStateOf(0) }
    var isFlipped by remember(deck.id) { mutableStateOf(false) }
    var showHint by remember(deck.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to decks")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = deck.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${deck.masteredCount}/${deck.cardCount} mastered",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        when (cardsState) {
            is UiState.Loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }

            is UiState.Error -> ErrorBannerCard(message = cardsState.message)

            is UiState.Success -> {
                val cards = cardsState.data
                if (cards.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Filled.Style,
                        title = "No cards in this deck",
                        description = "Return to Flashcards and generate a fresh deck."
                    )
                } else {
                    val safeIdx = currentIndex.coerceIn(0, cards.lastIndex)
                    val card = cards[safeIdx]

                    LinearProgressIndicator(
                        progress = { (safeIdx + 1).toFloat() / cards.size.toFloat() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                        strokeCap = StrokeCap.Round
                    )
                    Text(
                        text = "Card ${safeIdx + 1} of ${cards.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(MaterialTheme.shapes.extraLarge)
                            .clickable { isFlipped = !isFlipped }
                            .testTag("flashcard_flip_surface"),
                        shape = MaterialTheme.shapes.extraLarge,
                        color = if (isFlipped) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isFlipped) "ANSWER" else "PROMPT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isFlipped) MaterialTheme.colorScheme.secondary
                                    else MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = Icons.Filled.Flip,
                                    contentDescription = "Tap to flip card",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Text(
                                text = if (isFlipped) card.back else card.front,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!isFlipped && card.hint.isNotBlank()) {
                                    AssistChip(
                                        onClick = { showHint = !showHint },
                                        label = { Text(if (showHint) card.hint else "Show Hint") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Filled.Lightbulb,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    )
                                }
                                Text(
                                    text = "Tap card to flip",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onReviewCard(card, false)
                                isFlipped = false
                                showHint = false
                                currentIndex = (safeIdx + 1) % cards.size
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Review Again")
                        }
                        Button(
                            onClick = {
                                onReviewCard(card, true)
                                isFlipped = false
                                showHint = false
                                currentIndex = (safeIdx + 1) % cards.size
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mastered")
                        }
                    }
                }
            }
        }
    }
}
