const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_diya_01";
const BOB_UID = "bob_diya_02";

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

test("Unauthenticated user cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("memories").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("macros").doc("m1").set({
      userId: ALICE_UID,
      name: "Test",
      intent: "Test intent",
      triggerPhrase: "test",
      stepsJson: "[]",
      builtin: false,
      enabled: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and partially update UserProfile; listing users or shadow fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Shivam",
      personaVoice: "maya_Sulafat",
      aiRouteMode: "HYBRID",
      customServerUrl: "https://api.example.com",
      customServerPath: "/v1/chat",
      customServerFormat: "GENERIC",
      ttsEngine: "POCKET_TTS",
      preferredLanguage: "Hinglish",
      wakeWordEnabled: true,
      bargeInEnabled: true,
      turnDetectionEnabled: true,
      autoReadNotifications: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      customServerUrl: "https://my-diya-server.example.com",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot list /users (PII isolation)
  await assertFails(aliceDb.collection("users").get());

  // Cross-user read/write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Shadow field or immutable createdAt change denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can CRUD memories, macros, reminders, and conversations; cross-user and invalid payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 4000);

  // Memories
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").set({
      userId: ALICE_UID,
      title: "Favourite Color",
      content: "User prefers cyan and dark theme",
      category: "Preference",
      importance: 4,
      source: "VOICE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").update({
      importance: 5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Macros
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("macros").doc("macro_1").set({
      userId: ALICE_UID,
      name: "gemini se poochho",
      intent: "Gemini app me sawaal poochho",
      triggerPhrase: "gemini se poochho",
      stepsJson: "[{\"tool\":\"open_app_by_name\"}]",
      paramsCsv: "sawaal",
      builtin: true,
      enabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("macros").doc("macro_1").update({
      enabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reminders
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_1").set({
      userId: ALICE_UID,
      title: "Morning call",
      dueAtMillis: Date.now() + 60000,
      repeatType: "DAILY",
      completed: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_1").update({
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Conversations
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("msg_1").set({
      userId: ALICE_UID,
      role: "USER",
      text: "Hey Diya, turn on flashlight",
      engineUsed: "HunterSttNative",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user isolation
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("memories").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("macros").doc("macro_1").delete()
  );

  // Reject @DocumentId `id` field injection & future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_bad").set({
      id: "mem_bad",
      userId: ALICE_UID,
      title: "Bad",
      content: "Includes id field",
      category: "Personal",
      importance: 3,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_future").set({
      userId: ALICE_UID,
      title: "Tampered",
      dueAtMillis: 1000,
      repeatType: "ONCE",
      completed: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
