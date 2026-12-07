const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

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

test("Unauthenticated user cannot read or write profiles, memories, or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      memoryConsent: false,
      preferredLanguage: "AUTO",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("memories").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("messages").get()
  );
});

test("Owner can create and update UserProfile; rejects ghost fields, future timestamps, and cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Mirror Kotlin FirestoreMemoryRepository.ensureProfileInitialized payload
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      memoryConsent: false,
      preferredLanguage: "AUTO",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Mirror Kotlin partial update for memoryConsent
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      memoryConsent: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      memoryConsent: false,
      updatedAt: new Date(Date.now() + 120000),
    })
  );

  // Reject Bob reading or updating Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      memoryConsent: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can create, list, update, and delete Memories; rejects @DocumentId id field and cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Empty subcollection list must succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").get()
  );

  // Mirror Kotlin FirestoreMemoryRepository.addMemory payload (NO `id` field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").set({
      userId: ALICE_UID,
      content: "Loves masala chai in the morning",
      category: "PREFERENCE",
      language: "bilingual",
      source: "conversation",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject @DocumentId `id` field inside body
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_2").set({
      id: "mem_2",
      userId: ALICE_UID,
      content: "Invalid payload with id",
      category: "FACT",
      language: "en",
      source: "manual",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject oversized content (> 500 chars)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_3").set({
      userId: ALICE_UID,
      content: "x".repeat(501),
      category: "FACT",
      language: "en",
      source: "manual",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user read/write denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("memories").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").delete()
  );

  // Owner delete succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").delete()
  );
});

test("Owner can create, list (with orderBy), and delete ChatMessages; updates denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Mirror Kotlin FirestoreChatRepository.addMessage (with optional commandSummary omitted)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_1").set({
      userId: ALICE_UID,
      role: "USER",
      text: "अलार्म लगाओ 7 बजे",
      languageTag: "hi",
      engineUsed: "CLOUD_GEMINI",
      createdAt: created,
    })
  );

  // With commandSummary included
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_2").set({
      userId: ALICE_UID,
      role: "KIARA",
      text: "जी बिल्कुल! मैंने 07:00 के लिए अलार्म सेट कर दिया है।",
      languageTag: "hi",
      engineUsed: "CLOUD_GEMINI",
      commandSummary: "Alarm set for 07:00",
      createdAt: new Date(Date.now() - 2000),
    })
  );

  // Mirror Kotlin observeMessages query
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .orderBy("createdAt", "asc")
      .get()
  );

  // Updates to immutable messages must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_1").update({
      text: "Edited",
    })
  );

  // Cross-user list fails
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("messages").get()
  );
});
