const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_1";
const BOB_UID = "bob_student_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function tsPast(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write student profile or notes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("notes").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Anon",
      email: "a@b.com",
      institution: "U",
      majorOrTrack: "CS",
      academicLevel: "UNDERGRADUATE",
      dailyGoalMinutes: 60,
      subjects: ["Algorithms"],
      tutorStyle: "SOCRATIC",
      onboardingComplete: true,
      totalFocusMinutes: 0,
      totalQuizzesCompleted: 0,
      studyStreakDays: 0,
      createdAt: tsPast(),
      updatedAt: tsPast(),
    })
  );
});

test("Student profile create, update, shadow field rejection, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = tsPast(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Student",
      email: "alice@university.edu",
      institution: "State University",
      majorOrTrack: "Computer Science",
      academicLevel: "UNDERGRADUATE",
      dailyGoalMinutes: 90,
      subjects: ["Algorithms", "Linear Algebra"],
      tutorStyle: "SOCRATIC",
      onboardingComplete: true,
      totalFocusMinutes: 0,
      totalQuizzesCompleted: 0,
      studyStreakDays: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update on profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyGoalMinutes: 120,
      tutorStyle: "STEP_BY_STEP",
      updatedAt: tsPast(1000),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: tsPast(500),
    })
  );

  // Reject createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: tsPast(200),
      updatedAt: tsPast(200),
    })
  );

  // Cross-user PII isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: tsPast(500),
    })
  );
});

test("StudyNotes create, list, star toggle, and ID poisoning rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = tsPast(10000);

  // Empty collection list succeeds for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").set({
      userId: ALICE_UID,
      title: "Dynamic Programming Memoization",
      subject: "Algorithms",
      rawContent: "Top-down recursion with caching avoids exponential recomputation.",
      aiSummary: "Memoization stores subproblem results in O(1) lookup.",
      keyConcepts: ["Optimal Substructure", "Overlapping Subproblems"],
      starred: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").update({
      starred: true,
      updatedAt: tsPast(1000),
    })
  );

  // Reject `@DocumentId` 'id' field in payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_2").set({
      id: "note_2",
      userId: ALICE_UID,
      title: "Bad Note",
      subject: "Algorithms",
      rawContent: "Content",
      aiSummary: "",
      keyConcepts: [],
      starred: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user list/get denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("notes").get()
  );
});

test("Flashcard deck and card subcollection parent-gate and mastery updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = tsPast(10000);

  // Orphan card without deck fails
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("decks")
      .doc("missing_deck")
      .collection("cards")
      .doc("card_1")
      .set({
        userId: ALICE_UID,
        deckId: "missing_deck",
        front: "What is Big-O of binary search?",
        back: "O(log n)",
        hint: "Halves search space each step",
        mastered: false,
        reviewCount: 0,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Atomic batch creating deck and card succeeds
  const batch = aliceDb.batch();
  const deckRef = aliceDb.collection("users").doc(ALICE_UID).collection("decks").doc("deck_1");
  const cardRef = deckRef.collection("cards").doc("card_1");
  batch.set(deckRef, {
    userId: ALICE_UID,
    title: "Algorithms Essentials",
    subject: "Algorithms",
    cardCount: 1,
    masteredCount: 0,
    createdAt: created,
    updatedAt: created,
  });
  batch.set(cardRef, {
    userId: ALICE_UID,
    deckId: "deck_1",
    front: "What is Big-O of binary search?",
    back: "O(log n)",
    hint: "Halves search space each step",
    mastered: false,
    reviewCount: 0,
    createdAt: created,
    updatedAt: created,
  });
  await assertSucceeds(batch.commit());

  await assertSucceeds(
    cardRef.update({
      mastered: true,
      reviewCount: 1,
      updatedAt: tsPast(1000),
    })
  );
});

test("Practice quiz terminal state locking after completion", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = tsPast(10000);
  const quizRef = aliceDb.collection("users").doc(ALICE_UID).collection("quizzes").doc("quiz_1");
  const qRef = quizRef.collection("questions").doc("q_1");

  const batch = aliceDb.batch();
  batch.set(quizRef, {
    userId: ALICE_UID,
    title: "Calculus Derivatives Check",
    subject: "Calculus",
    difficulty: "INTERMEDIATE",
    questionCount: 1,
    score: 0,
    completed: false,
    createdAt: created,
    updatedAt: created,
  });
  batch.set(qRef, {
    userId: ALICE_UID,
    quizId: "quiz_1",
    prompt: "Derivative of x^2?",
    options: ["x", "2x", "x^2", "2"],
    correctIndex: 1,
    selectedIndex: -1,
    explanation: "Apply power rule: d/dx(x^n) = n*x^(n-1).",
    orderIndex: 0,
    createdAt: created,
    updatedAt: created,
  });
  await assertSucceeds(batch.commit());

  await assertSucceeds(
    qRef.update({
      selectedIndex: 1,
      updatedAt: tsPast(2000),
    })
  );

  await assertSucceeds(
    quizRef.update({
      score: 1,
      completed: true,
      updatedAt: tsPast(1000),
    })
  );

  // Terminal state locked: further quiz or question updates fail
  await assertFails(
    quizRef.update({
      score: 0,
      completed: false,
      updatedAt: tsPast(500),
    })
  );
  await assertFails(
    qRef.update({
      selectedIndex: 0,
      updatedAt: tsPast(500),
    })
  );
});

test("Tutor sessions, messages, and focus logs validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = tsPast(10000);
  const sessionRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chatSessions")
    .doc("sess_1");

  const batch = aliceDb.batch();
  batch.set(sessionRef, {
    userId: ALICE_UID,
    title: "Organic Chemistry Help",
    subject: "Chemistry",
    tutorMode: "SOCRATIC",
    messageCount: 1,
    lastMessagePreview: "Why is SN2 concerted?",
    createdAt: created,
    updatedAt: created,
  });
  batch.set(sessionRef.collection("messages").doc("msg_1"), {
    userId: ALICE_UID,
    sessionId: "sess_1",
    sender: "USER",
    text: "Why is SN2 concerted?",
    hasAttachment: false,
    attachmentLabel: "",
    createdAt: created,
    updatedAt: created,
  });
  await assertSucceeds(batch.commit());

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("studySessions")
      .doc("focus_1")
      .set({
        userId: ALICE_UID,
        subject: "Chemistry",
        taskLabel: "Chapter 5 Mechanisms",
        durationMinutes: 25,
        mode: "POMODORO",
        createdAt: created,
        updatedAt: created,
      })
  );
});
