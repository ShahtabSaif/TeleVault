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

test("Unauthenticated user cannot read or write folders or files", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("folders").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("files").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("folders").doc("folder_1").set({
      userId: ALICE_UID,
      name: "Secret",
      colorHex: "#3B82F6",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner can create, rename, and delete a folder", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("folders").doc("folder_arch").set({
      userId: ALICE_UID,
      name: "Architecture",
      colorHex: "#3B82F6",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("folders").doc("folder_arch").update({
      name: "System Architecture",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("folders").get()
  );

  // Reject ghost field on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("folders").doc("folder_bad").set({
      id: "folder_bad",
      userId: ALICE_UID,
      name: "Bad",
      colorHex: "#3B82F6",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("folders").doc("folder_arch").delete()
  );
});

test("Authenticated owner can create, update metadata, star, trash, move, and delete files", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("files").doc("file_1").set({
      userId: ALICE_UID,
      name: "design-spec.pdf",
      size: 2450120,
      mimeType: "application/pdf",
      category: "DOCUMENTS",
      folderId: "folder_arch",
      tags: ["spec", "v2"],
      starred: false,
      trashed: false,
      telegramFileId: "BQACAgIAAxkBAAIB",
      telegramMessageId: 42,
      note: "Initial draft",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Star action
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("files").doc("file_1").update({
      starred: true,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Trash action
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("files").doc("file_1").update({
      trashed: true,
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Metadata edit action
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("files").doc("file_1").update({
      name: "design-spec-final.pdf",
      tags: ["spec", "final"],
      note: "Approved",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable telegramMessageId tamper
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("files").doc("file_1").update({
      telegramMessageId: 999,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("files").doc("file_2").set({
      userId: ALICE_UID,
      name: "future.txt",
      size: 12,
      mimeType: "text/plain",
      category: "DOCUMENTS",
      tags: [],
      starred: false,
      trashed: false,
      telegramFileId: "BQAC",
      telegramMessageId: 43,
      note: "",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("files").doc("file_1").delete()
  );
});

test("Cross-user access is strictly denied", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(BOB_UID).collection("files").doc("bob_file").set({
      userId: BOB_UID,
      name: "private.zip",
      size: 1024,
      mimeType: "application/zip",
      category: "ARCHIVES",
      tags: [],
      starred: false,
      trashed: false,
      telegramFileId: "BQAC_BOB",
      telegramMessageId: 100,
      note: "",
      createdAt: created,
      updatedAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("files").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("files").doc("bob_file").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("files").doc("bob_file").update({
      starred: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("files").doc("bob_file").delete());
});
