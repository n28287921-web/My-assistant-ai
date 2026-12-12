const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_jarvis_123";
const BOB_UID = "bob_jarvis_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated user cannot read or write profile, messages, or logs", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_1").set({
      userId: ALICE_UID,
      role: "user",
      text: "Hello Jarvis",
      languageCode: "en",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("logs").get()
  );
});

test("Owner can create, update preferredLanguage, and read own profile; ghost fields rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredLanguage: "en",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "hi",
      updatedAt: updated,
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: updated,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "en",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: updated,
      updatedAt: updated,
    })
  );
});

test("Owner can create, list, and delete messages; @DocumentId id field and invalid roles rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Valid Kotlin-aligned create payload without id and without null optional field
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_1").set({
      userId: ALICE_UID,
      role: "user",
      text: "Hey Jarvis, open YouTube",
      languageCode: "en",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid message with optional attachmentLabel
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_2").set({
      userId: ALICE_UID,
      role: "model",
      text: "Here is what I extracted from the screenshot.",
      languageCode: "hi",
      attachmentLabel: "Attached Image (OCR/Vision)",
      createdAt: now,
      updatedAt: now,
    })
  );

  // List matches repository query
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").orderBy("createdAt", "asc").get()
  );

  // Reject @DocumentId 'id' inside map payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_3").set({
      id: "msg_3",
      userId: ALICE_UID,
      role: "user",
      text: "Should fail",
      languageCode: "en",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject invalid role
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_4").set({
      userId: ALICE_UID,
      role: "system",
      text: "Invalid role",
      languageCode: "en",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_1").delete()
  );
});

test("Audit logs are append-only and strictly isolated per user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("logs").doc("log_1").set({
      userId: ALICE_UID,
      category: "SECURITY",
      summary: "Confirmed send via WhatsApp",
      status: "CONFIRMED",
      createdAt: now,
    })
  );

  // Tampering (update) on audit log must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("logs").doc("log_1").update({
      summary: "Tampered",
    })
  );

  // Cross-user read/write must fail
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("logs").doc("log_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("logs").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("messages").get()
  );
});
