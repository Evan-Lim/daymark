const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_penang_001";
const OWNER_EMAIL = "penangmapper15@gmail.com";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowPast(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

function makePublicProfile(uid, overrides = {}) {
  const ts = nowPast(5000);
  return {
    uid,
    displayName: "Study Member",
    bio: "Focusing daily.",
    badge: "member",
    visibility: "global",
    banned: false,
    studying: false,
    todayStudyDate: "2026-12-20",
    todayStudySeconds: 3600,
    recentDailySeconds: { "2026-12-20": 3600 },
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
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

// 1. Unauthenticated denial across all collections
test("Unauthenticated user: denied across private and Teams collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("publicProfiles").where("visibility", "==", "global").get());
  await assertFails(unauthDb.collection("teams").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("teamInvites").doc("AB23CD").get());
  await assertFails(unauthDb.collection("admins").where("active", "==", true).get());
});

// 2. Private user data (tasks, sessions, exams, email) strictly owner-only — even Owner/Admin cannot read
test("Private collections: strictly owner-only (tasks, exams, email isolated from teammates & owner)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const ts = nowPast(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      dailyResetHour: 5,
      totalFocusSeconds: 1200,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").set({
      userId: ALICE_UID,
      title: "Private homework",
      note: "",
      dueDate: "2026-12-20",
      completed: false,
      createdAtMillis: Date.now() - 10000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("exams").doc("exam_1").set({
      userId: ALICE_UID,
      title: "Algorithms Final",
      examDate: "2026-12-30",
      createdAtMillis: Date.now() - 10000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Neither Bob nor Owner can read Alice's private profile, tasks, or exams
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("exams").get());
  await assertFails(ownerDb.collection("users").doc(ALICE_UID).get());
  await assertFails(ownerDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(ownerDb.collection("users").doc(ALICE_UID).collection("exams").get());
});

// 3. Public profiles: creation, global query, anti-doxxing, and anti-spoofing
test("PublicProfiles: valid creation & query succeed; badge spoofing, email spoofing, and doxxing fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const spoofOwnerDb = testEnv.authenticatedContext("spoof_uid", { email: OWNER_EMAIL, email_verified: false }).firestore();

  // Regular user creating member profile succeeds
  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).set(makePublicProfile(ALICE_UID, { displayName: "Alice" }))
  );

  // Global query aligned with rules succeeds; unfiltered list fails
  await assertSucceeds(aliceDb.collection("publicProfiles").where("visibility", "==", "global").get());
  await assertFails(aliceDb.collection("publicProfiles").get());

  // Regular user cannot self-assign admin or owner badge
  await assertFails(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).update({
      badge: "admin",
      updatedAt: nowPast(1000),
    })
  );

  // Unverified email spoof of penangmapper15@gmail.com cannot claim owner badge
  await assertFails(
    spoofOwnerDb.collection("publicProfiles").doc("spoof_uid").set(
      makePublicProfile("spoof_uid", { displayName: "FakeOwner", badge: "owner" })
    )
  );

  // Anti-doxxing rule rejects email or URL in bio/displayName
  await assertFails(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).update({
      bio: "contact me at alice@gmail.com",
      updatedAt: nowPast(1000),
    })
  );
  await assertFails(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).update({
      bio: "visit https://spam.example",
      updatedAt: nowPast(1000),
    })
  );
});

// 4. Owner (penangmapper15@gmail.com) & Admin role appointment + moderation boundaries
test("Owner & Admin roles: Owner appoints Admin; Admin moderates members but cannot touch Owner or appoint Admins", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();

  // Owner creates owner profile; Alice & Bob create member profiles
  await assertSucceeds(
    ownerDb.collection("publicProfiles").doc(OWNER_UID).set(
      makePublicProfile(OWNER_UID, { displayName: "Owner", badge: "owner" })
    )
  );
  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).set(makePublicProfile(ALICE_UID, { displayName: "Alice" }))
  );
  await assertSucceeds(
    bobDb.collection("publicProfiles").doc(BOB_UID).set(makePublicProfile(BOB_UID, { displayName: "Bob" }))
  );

  // Alice (non-owner) cannot appoint herself admin
  await assertFails(
    aliceDb.collection("admins").doc(ALICE_UID).set({
      uid: ALICE_UID,
      grantedBy: ALICE_UID,
      active: true,
      createdAt: nowPast(1000),
    })
  );

  // Owner appoints Alice as Admin atomically
  const appointBatch = ownerDb.batch();
  appointBatch.set(ownerDb.collection("admins").doc(ALICE_UID), {
    uid: ALICE_UID,
    grantedBy: OWNER_UID,
    active: true,
    createdAt: nowPast(1000),
  });
  appointBatch.update(ownerDb.collection("publicProfiles").doc(ALICE_UID), {
    badge: "admin",
    updatedAt: nowPast(1000),
  });
  await assertSucceeds(appointBatch.commit());

  // Appointed Admin (Alice) can reset Bob's bio/name and ban Bob
  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(BOB_UID).update({
      displayName: "Member",
      bio: "",
      banned: true,
      visibility: "banned",
      updatedAt: nowPast(500),
    })
  );

  // Banned Bob cannot edit his own profile or unban himself
  await assertFails(
    bobDb.collection("publicProfiles").doc(BOB_UID).update({
      displayName: "BackAgain",
      updatedAt: nowPast(200),
    })
  );
  await assertFails(
    bobDb.collection("publicProfiles").doc(BOB_UID).update({
      banned: false,
      visibility: "global",
      updatedAt: nowPast(200),
    })
  );

  // Appointed Admin (Alice) CANNOT ban/reset Owner and CANNOT appoint Charlie as Admin
  await assertFails(
    aliceDb.collection("publicProfiles").doc(OWNER_UID).update({
      banned: true,
      visibility: "banned",
      updatedAt: nowPast(200),
    })
  );
  await assertFails(
    aliceDb.collection("admins").doc(CHARLIE_UID).set({
      uid: CHARLIE_UID,
      grantedBy: ALICE_UID,
      active: true,
      createdAt: nowPast(200),
    })
  );

  // Admin can list banned users; regular user cannot
  await assertSucceeds(aliceDb.collection("publicProfiles").where("visibility", "==", "banned").get());
  await assertFails(bobDb.collection("publicProfiles").where("visibility", "==", "banned").get());
});

// 5. Custom Teams & Invite Links: atomic creation, exact-code join, membership isolation, admin deletion
test("Custom Teams & Invites: atomic create, exact-key join, non-member isolation, leave & admin delete", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID, { email: "charlie@example.com", email_verified: true }).firestore();
  const ts = nowPast(4000);

  // Seed public profiles
  await assertSucceeds(aliceDb.collection("publicProfiles").doc(ALICE_UID).set(makePublicProfile(ALICE_UID, { displayName: "Alice" })));
  await assertSucceeds(bobDb.collection("publicProfiles").doc(BOB_UID).set(makePublicProfile(BOB_UID, { displayName: "Bob" })));

  // Alice atomically creates team + invite
  const createBatch = aliceDb.batch();
  createBatch.set(aliceDb.collection("teams").doc("team_cs101"), {
    name: "CS Finals Squad",
    description: "Quiet 5 AM sessions",
    inviteCode: "CS2026",
    creatorUid: ALICE_UID,
    memberUids: [ALICE_UID],
    createdAt: ts,
    updatedAt: ts,
  });
  createBatch.set(aliceDb.collection("teamInvites").doc("CS2026"), {
    code: "CS2026",
    teamId: "team_cs101",
    teamName: "CS Finals Squad",
    creatorUid: ALICE_UID,
    createdAt: ts,
  });
  await assertSucceeds(createBatch.commit());

  // Non-members cannot scrape teamInvites or read private teams
  await assertFails(bobDb.collection("teamInvites").get());
  await assertFails(bobDb.collection("teams").doc("team_cs101").get());
  await assertFails(charlieDb.collection("teams").get());

  // Bob looks up exact invite code & joins team
  await assertSucceeds(bobDb.collection("teamInvites").doc("CS2026").get());
  await assertSucceeds(
    bobDb.collection("teams").doc("team_cs101").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: nowPast(1000),
    })
  );

  // Bob can now list his teams using whereArrayContains
  await assertSucceeds(bobDb.collection("teams").where("memberUids", "array-contains", BOB_UID).get());

  // Alice (creator) can edit her team's name and description; Bob (non-creator member) cannot
  await assertSucceeds(
    aliceDb.collection("teams").doc("team_cs101").update({
      name: "CS Finals Group",
      description: "Daily 5 AM accountability",
      updatedAt: nowPast(800),
    })
  );
  await assertFails(
    bobDb.collection("teams").doc("team_cs101").update({
      name: "Hijacked Team",
      description: "Nope",
      updatedAt: nowPast(700),
    })
  );

  // Bob cannot kick Alice or delete Alice's team
  await assertFails(bobDb.collection("teams").doc("team_cs101").delete());

  // Bob can leave the team cleanly
  await assertSucceeds(
    bobDb.collection("teams").doc("team_cs101").update({
      memberUids: [ALICE_UID],
      updatedAt: nowPast(500),
    })
  );

  // Owner/Admin can delete spam teams + their invite
  const delBatch = ownerDb.batch();
  delBatch.delete(ownerDb.collection("teams").doc("team_cs101"));
  delBatch.delete(ownerDb.collection("teamInvites").doc("CS2026"));
  await assertSucceeds(delBatch.commit());
});

// 6. Rolling 35-day study map bound (supports Weekly + Monthly leaderboards, rejects >35 keys)
test("PublicProfiles: recentDailySeconds allows 35 daily entries and rejects 36", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).set(makePublicProfile(ALICE_UID, { displayName: "Alice" }))
  );

  const map35 = {};
  for (let i = 1; i <= 35; i++) {
    map35[`2026-11-${String(i).padStart(2, "0")}`] = 1800;
  }
  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).update({
      recentDailySeconds: map35,
      updatedAt: nowPast(500),
    })
  );

  const map36 = { ...map35, "2026-12-36": 1800 };
  await assertFails(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).update({
      recentDailySeconds: map36,
      updatedAt: nowPast(300),
    })
  );
});
