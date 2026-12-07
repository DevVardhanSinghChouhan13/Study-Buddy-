package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.StudyAiService
import com.example.core.UiState
import com.example.core.configureAppCheck
import com.example.data.StudentRepository
import com.example.data.authStateFlow
import com.example.data.signOutUser
import com.example.model.QuizDifficulty
import com.example.model.StudentProfile
import com.example.ui.components.ErrorBannerCard
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LibraryTab
import com.example.ui.screens.PracticeTab
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.QuizAndFocusScreen
import com.example.ui.screens.StudentOnboardingScreen
import com.example.ui.screens.TutorScreen
import com.example.ui.theme.StudyBuddyTheme
import com.example.viewmodel.StudioToolsViewModel
import com.example.viewmodel.StudyHubViewModel
import com.example.viewmodel.TutorViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class StudyNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME("home", "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    TUTOR("tutor", "AI Tutor", Icons.Filled.Psychology, Icons.Outlined.Psychology, "nav_tutor"),
    LIBRARY("library", "Library", Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook, "nav_library"),
    PRACTICE("practice", "Practice", Icons.Filled.Quiz, Icons.Outlined.Quiz, "nav_practice"),
    PROFILE("profile", "Account", Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure App Check with launch intent before rendering Compose UI or creating ViewModels.
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            StudyBuddyTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    StudyBuddyRoot()
                }
            }
        }
    }
}

@Composable
fun StudyBuddyRoot(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedStudyShell(user = user)
        }
    }
}

@Composable
private fun AuthenticatedStudyShell(user: FirebaseUser) {
    val uid = user.uid
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val hubViewModel: StudyHubViewModel = viewModel(
        key = "hub_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                StudyHubViewModel(StudentRepository(db), StudyAiService(), uid)
            }
        }
    )

    val tutorViewModel: TutorViewModel = viewModel(
        key = "tutor_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                TutorViewModel(StudentRepository(db), StudyAiService(), uid)
            }
        }
    )

    val toolsViewModel: StudioToolsViewModel = viewModel(
        key = "tools_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                StudioToolsViewModel(StudentRepository(db), StudyAiService(), uid)
            }
        }
    )

    LaunchedEffect(uid) {
        hubViewModel.ensureAccountCreated(
            displayName = user.displayName.orEmpty(),
            email = user.email.orEmpty(),
            photoUrl = user.photoUrl?.toString()
        )
    }

    val profileState by hubViewModel.profileState.collectAsStateWithLifecycle()
    val isSavingProfile by hubViewModel.isSavingProfile.collectAsStateWithLifecycle()

    when (val state = profileState) {
        is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                ErrorBannerCard(
                    message = state.message,
                    onRetry = {
                        hubViewModel.ensureAccountCreated(
                            displayName = user.displayName.orEmpty(),
                            email = user.email.orEmpty(),
                            photoUrl = user.photoUrl?.toString()
                        )
                    }
                )
            }
        }

        is UiState.Success -> {
            val profile = state.data
            if (profile == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                return
            }

            var isEditingAccount by remember(uid) { mutableStateOf(false) }

            if (!profile.onboardingComplete || isEditingAccount) {
                StudentOnboardingScreen(
                    initialProfile = profile,
                    isEditingExisting = profile.onboardingComplete && isEditingAccount,
                    isSaving = isSavingProfile,
                    onBack = if (isEditingAccount) {
                        { isEditingAccount = false }
                    } else null,
                    onSave = { name, inst, major, level, goal, subjects, style ->
                        hubViewModel.saveStudentAccount(
                            displayName = name,
                            institution = inst,
                            majorOrTrack = major,
                            academicLevel = level,
                            dailyGoalMinutes = goal,
                            subjects = subjects,
                            tutorStyle = style,
                            onSaved = { isEditingAccount = false }
                        )
                    }
                )
            } else {
                MainStudyNavigation(
                    profile = profile,
                    hubViewModel = hubViewModel,
                    tutorViewModel = tutorViewModel,
                    toolsViewModel = toolsViewModel,
                    onEditProfile = { isEditingAccount = true },
                    onSignOut = {
                        signOutUser(credentialManager = credentialManager, scope = scope)
                    }
                )
            }
        }
    }
}

@Composable
private fun MainStudyNavigation(
    profile: StudentProfile,
    hubViewModel: StudyHubViewModel,
    tutorViewModel: TutorViewModel,
    toolsViewModel: StudioToolsViewModel,
    onEditProfile: () -> Unit,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: StudyNavItem.HOME.route

    var preferredLibraryTab by remember { mutableStateOf(LibraryTab.NOTES) }
    var preferredPracticeTab by remember { mutableStateOf(PracticeTab.QUIZZES) }

    val notesState by hubViewModel.notesState.collectAsStateWithLifecycle()
    val decksState by hubViewModel.decksState.collectAsStateWithLifecycle()
    val sessionsState by hubViewModel.sessionsState.collectAsStateWithLifecycle()
    val quizzesState by hubViewModel.quizzesState.collectAsStateWithLifecycle()
    val focusSessionsState by hubViewModel.focusSessionsState.collectAsStateWithLifecycle()
    val dailyBriefState by hubViewModel.dailyBriefState.collectAsStateWithLifecycle()

    val messagesState by tutorViewModel.messagesState.collectAsStateWithLifecycle()
    val activeSessionId by tutorViewModel.activeSessionId.collectAsStateWithLifecycle()
    val tutorSubject by tutorViewModel.selectedSubject.collectAsStateWithLifecycle()
    val tutorMode by tutorViewModel.selectedMode.collectAsStateWithLifecycle()
    val streamingReply by tutorViewModel.streamingReply.collectAsStateWithLifecycle()
    val isSending by tutorViewModel.isSending.collectAsStateWithLifecycle()
    val tutorError by tutorViewModel.errorMessage.collectAsStateWithLifecycle()

    val activeDeckId by toolsViewModel.activeDeckId.collectAsStateWithLifecycle()
    val activeDeckCardsState by toolsViewModel.activeDeckCardsState.collectAsStateWithLifecycle()
    val activeQuizId by toolsViewModel.activeQuizId.collectAsStateWithLifecycle()
    val activeQuizQuestionsState by toolsViewModel.activeQuizQuestionsState.collectAsStateWithLifecycle()
    val isProcessingNote by toolsViewModel.isProcessingNote.collectAsStateWithLifecycle()
    val isGeneratingDeck by toolsViewModel.isGeneratingDeck.collectAsStateWithLifecycle()
    val isGeneratingQuiz by toolsViewModel.isGeneratingQuiz.collectAsStateWithLifecycle()
    val timerState by toolsViewModel.timerState.collectAsStateWithLifecycle()
    val toolBanner by toolsViewModel.toolBanner.collectAsStateWithLifecycle()

    LaunchedEffect(profile.subjects, profile.tutorStyle) {
        if (profile.subjects.isNotEmpty() && tutorSubject == "General Studies") {
            tutorViewModel.updateSubject(profile.subjects.first())
        }
        if (activeSessionId == null) {
            tutorViewModel.updateMode(profile.tutorStyleEnum())
        }
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(StudyNavItem.HOME.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        StudyNavItem.entries.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        StudyNavItem.entries.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = StudyNavItem.HOME.route,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        composable(StudyNavItem.HOME.route) {
                            DashboardScreen(
                                profile = profile,
                                notesState = notesState,
                                decksState = decksState,
                                quizzesState = quizzesState,
                                focusSessionsState = focusSessionsState,
                                dailyBriefState = dailyBriefState,
                                onLoadBriefIfNeeded = hubViewModel::loadDailyStudyBriefIfNeeded,
                                onRefreshBrief = hubViewModel::refreshDailyStudyBrief,
                                onNavigateToTutor = { navigateToTab(StudyNavItem.TUTOR.route) },
                                onNavigateToNotes = {
                                    preferredLibraryTab = LibraryTab.NOTES
                                    navigateToTab(StudyNavItem.LIBRARY.route)
                                },
                                onNavigateToFlashcards = {
                                    preferredLibraryTab = LibraryTab.FLASHCARDS
                                    navigateToTab(StudyNavItem.LIBRARY.route)
                                },
                                onNavigateToQuiz = {
                                    preferredPracticeTab = PracticeTab.QUIZZES
                                    navigateToTab(StudyNavItem.PRACTICE.route)
                                },
                                onNavigateToFocus = {
                                    preferredPracticeTab = PracticeTab.FOCUS
                                    navigateToTab(StudyNavItem.PRACTICE.route)
                                }
                            )
                        }

                        composable(StudyNavItem.TUTOR.route) {
                            TutorScreen(
                                profile = profile,
                                sessionsState = sessionsState,
                                messagesState = messagesState,
                                activeSessionId = activeSessionId,
                                selectedSubject = tutorSubject,
                                selectedMode = tutorMode,
                                streamingReply = streamingReply,
                                isSending = isSending,
                                errorMessage = tutorError,
                                onSelectSubject = tutorViewModel::updateSubject,
                                onSelectMode = tutorViewModel::updateMode,
                                onSelectSession = { s ->
                                    tutorViewModel.selectSession(s.id, s.subject, s.tutorModeEnum())
                                },
                                onNewSession = {
                                    tutorViewModel.startNewSession(
                                        profile.subjects.firstOrNull() ?: "General Studies",
                                        profile.tutorStyleEnum()
                                    )
                                },
                                onSendMessage = { prompt, bmp, label ->
                                    tutorViewModel.sendMessage(profile, prompt, bmp, label)
                                },
                                onDismissError = tutorViewModel::dismissError
                            )
                        }

                        composable(StudyNavItem.LIBRARY.route) {
                            LibraryScreen(
                                profile = profile,
                                initialTab = preferredLibraryTab,
                                notesState = notesState,
                                decksState = decksState,
                                activeDeckId = activeDeckId,
                                activeDeckCardsState = activeDeckCardsState,
                                isProcessingNote = isProcessingNote,
                                isGeneratingDeck = isGeneratingDeck,
                                bannerMessage = toolBanner,
                                onDismissBanner = toolsViewModel::dismissBanner,
                                onAnalyzeAndSaveNote = toolsViewModel::analyzeAndSaveNote,
                                onToggleStar = toolsViewModel::toggleNoteStar,
                                onDeleteNote = toolsViewModel::deleteNote,
                                onGenerateDeckFromText = { subj, title, topic, onDone ->
                                    toolsViewModel.generateFlashcardDeck(subj, title, topic, 6) {
                                        onDone()
                                    }
                                },
                                onGenerateQuizFromNote = { subj, title, content ->
                                    preferredPracticeTab = PracticeTab.QUIZZES
                                    navigateToTab(StudyNavItem.PRACTICE.route)
                                    toolsViewModel.generatePracticeQuiz(
                                        subject = subj,
                                        title = title,
                                        topicOrNotes = content,
                                        difficulty = QuizDifficulty.INTERMEDIATE,
                                        questionCount = 5
                                    )
                                },
                                onOpenDeck = toolsViewModel::openDeck,
                                onReviewCard = toolsViewModel::reviewCard,
                                onDeleteDeck = toolsViewModel::deleteDeck
                            )
                        }

                        composable(StudyNavItem.PRACTICE.route) {
                            QuizAndFocusScreen(
                                profile = profile,
                                initialTab = preferredPracticeTab,
                                quizzesState = quizzesState,
                                activeQuizId = activeQuizId,
                                activeQuizQuestionsState = activeQuizQuestionsState,
                                isGeneratingQuiz = isGeneratingQuiz,
                                focusSessionsState = focusSessionsState,
                                timerState = timerState,
                                bannerMessage = toolBanner,
                                onDismissBanner = toolsViewModel::dismissBanner,
                                onGenerateQuiz = { subj, title, topic, diff, onDone ->
                                    toolsViewModel.generatePracticeQuiz(subj, title, topic, diff, 5) {
                                        onDone()
                                    }
                                },
                                onOpenQuiz = toolsViewModel::openQuiz,
                                onSelectAnswer = toolsViewModel::selectAnswer,
                                onSubmitQuiz = toolsViewModel::submitQuiz,
                                onConfigureTimer = toolsViewModel::configureTimer,
                                onToggleTimer = toolsViewModel::toggleTimer,
                                onResetTimer = toolsViewModel::resetTimer,
                                onCompleteFocusNow = { toolsViewModel.completeFocusSession(autoCompleted = false) }
                            )
                        }

                        composable(StudyNavItem.PROFILE.route) {
                            ProfileScreen(
                                profile = profile,
                                notesState = notesState,
                                decksState = decksState,
                                onEditProfile = onEditProfile,
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }
        }
    }
}
