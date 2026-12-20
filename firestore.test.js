const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated users cannot read or write profiles, tasks, or sessions", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("tasks").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("sessions").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("t1")
      .set({
        userId: ALICE_UID,
        title: "Unauthorized",
        note: "",
        dueDate: "2026-12-20",
        completed: false,
        createdAtMillis: Date.now() - 5000,
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Owner can create and update user profile; cross-user PII access denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      dailyResetHour: 5,
      totalFocusSeconds: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update allowed fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      totalFocusSeconds: 3600,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Root users list denied
  await assertFails(aliceDb.collection("users").get());
});

test("Owner task create, partial update, toggle, list, and delete mirror Kotlin payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const createdMs = Date.now() - 10000;

  // Empty subcollection list must succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").get()
  );

  // Create without `@DocumentId` id field
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_01")
      .set({
        userId: ALICE_UID,
        title: "Read distributed systems paper",
        note: "Focus on consensus section",
        dueDate: "2026-12-20",
        completed: false,
        createdAtMillis: createdMs,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Partial update: toggle completion + dueDate reschedule
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_01")
      .update({
        completed: true,
        completedAtMillis: Date.now() - 2000,
        completedDate: "2026-12-20",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject extra ghost field / @DocumentId "id" key
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_02")
      .set({
        id: "task_02",
        userId: ALICE_UID,
        title: "Ghost id field",
        note: "",
        dueDate: "2026-12-20",
        completed: false,
        createdAtMillis: createdMs,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_01")
      .update({
        createdAt: new Date(Date.now() - 500),
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_03")
      .set({
        userId: ALICE_UID,
        title: "Future timestamp",
        note: "",
        dueDate: "2026-12-20",
        completed: false,
        createdAtMillis: createdMs,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: created,
      })
  );

  // Cross-user isolation on tasks
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("tasks").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_01")
      .delete()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_01")
      .delete()
  );
});

test("Owner focus session create, timeline edit, and validation bounds succeed/fail properly", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const startMs = Date.now() - 3600000;
  const endMs = startMs + 1800000;

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_01")
      .set({
        userId: ALICE_UID,
        studyDate: "2026-12-20",
        startTimeMillis: startMs,
        endTimeMillis: endMs,
        durationSeconds: 1800,
        label: "Focus session",
        note: "",
        manual: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Edit label & note from Timeline
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_01")
      .update({
        label: "Algorithms practice",
        note: "Dynamic programming problems",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject invalid end <= start
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_bad")
      .set({
        userId: ALICE_UID,
        studyDate: "2026-12-20",
        startTimeMillis: endMs,
        endTimeMillis: startMs,
        durationSeconds: 1800,
        label: "Invalid range",
        note: "",
        manual: true,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject cross-user session read
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sessions").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sessions").get()
  );
});

test("Owner exam D-Day create, update, delete, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const created = new Date(Date.now() - 10000);
  const createdMs = Date.now() - 10000;

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("exams").get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("exams")
      .doc("exam_01")
      .set({
        userId: ALICE_UID,
        title: "Algorithms Final",
        examDate: "2027-01-05",
        createdAtMillis: createdMs,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("exams")
      .doc("exam_01")
      .update({
        title: "Algorithms & Systems Final",
        examDate: "2027-01-08",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject invalid date format
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("exams")
      .doc("exam_bad")
      .set({
        userId: ALICE_UID,
        title: "Bad Date Exam",
        examDate: "01-05-2027",
        createdAtMillis: createdMs,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject cross-user read and delete
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("exams").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("exams")
      .doc("exam_01")
      .delete()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("exams")
      .doc("exam_01")
      .delete()
  );
});
