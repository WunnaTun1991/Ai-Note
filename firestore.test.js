const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";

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

function validNotePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "စာရင်းမှတ်စု",
    content: "ဟိန်းဇာနည် 29D➡️1000+30D➡️1000+1D➡️2000",
    folderId: "folder_finance",
    category: "Finance",
    colorKey: "jade",
    tags: ["ledger", "myanmar"],
    checklistJson: "[]",
    attachmentsJson: "[]",
    calculatedTotal: 4000,
    autoCalcEnabled: true,
    pinned: false,
    favorite: true,
    trashed: false,
    versionNumber: 1,
    clientUpdatedAtMillis: Date.now(),
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write any user collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/notes`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/notes`).doc("note_1").set(validNotePayload(ALICE_UID))
  );
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/noteVersions`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/deletionLogs`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/folders`).get());
});

test("Owner can create, list, partial update, soft-delete, and permanently delete notes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const notesRef = aliceDb.collection(`users/${ALICE_UID}/notes`);

  // Create valid note (no @DocumentId `id` field)
  await assertSucceeds(notesRef.doc("note_1").set(validNotePayload(ALICE_UID)));

  // List own notes
  await assertSucceeds(notesRef.get());

  // Partial update preserving createdAt and userId
  await assertSucceeds(
    notesRef.doc("note_1").update({
      title: "စာရင်းမှတ်စု (Updated)",
      trashed: true,
      trashedAtMillis: Date.now(),
      versionNumber: 2,
      clientUpdatedAtMillis: Date.now(),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field on create
  await assertFails(
    notesRef.doc("note_ghost").set(validNotePayload(ALICE_UID, { id: "note_ghost" }))
  );

  // Reject immutable createdAt mutation
  await assertFails(
    notesRef.doc("note_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    notesRef.doc("note_future").set(
      validNotePayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Permanent delete allowed by owner
  await assertSucceeds(notesRef.doc("note_1").delete());
});

test("Cross-user isolation: Bob cannot read, list, update, or delete Alice's notes", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection(`users/${ALICE_UID}/notes`)
      .doc("alice_note_1")
      .set(validNotePayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/notes`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/notes`).doc("alice_note_1").get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/notes`).doc("alice_note_1").update({ title: "Hijacked" })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/notes`).doc("alice_note_1").delete());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/notes`).doc("bob_spoof").set(validNotePayload(ALICE_UID))
  );
});

test("Version history, deletion logs, folders, and backup meta enforce validation and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1500);

  // Note version create succeeds; update rejected
  const verRef = aliceDb.collection(`users/${ALICE_UID}/noteVersions`).doc("ver_1");
  await assertSucceeds(
    verRef.set({
      userId: ALICE_UID,
      noteId: "note_1",
      title: "v1",
      content: "29D➡️1000+1000",
      checklistJson: "[]",
      calculatedTotal: 2000,
      versionNumber: 1,
      changeSummary: "Initial",
      clientCreatedAtMillis: Date.now(),
      createdAt: now,
    })
  );
  await assertFails(verRef.update({ title: "Tampered" }));

  // Deletion log create succeeds with allowed actionType; invalid actionType rejected
  const logRef = aliceDb.collection(`users/${ALICE_UID}/deletionLogs`).doc("log_1");
  await assertSucceeds(
    logRef.set({
      userId: ALICE_UID,
      noteId: "note_1",
      noteTitle: "v1",
      notePreview: "29D➡️1000+1000",
      actionType: "TRASHED",
      clientTimestampMillis: Date.now(),
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/deletionLogs`).doc("log_bad").set({
      userId: ALICE_UID,
      noteId: "note_1",
      noteTitle: "v1",
      notePreview: "preview",
      actionType: "INVALID_ACTION",
      clientTimestampMillis: Date.now(),
      createdAt: now,
    })
  );

  // Folder create & partial update
  const folderRef = aliceDb.collection(`users/${ALICE_UID}/folders`).doc("folder_1");
  await assertSucceeds(
    folderRef.set({
      userId: ALICE_UID,
      name: "လစဉ်စာရင်း",
      colorKey: "jade",
      iconKey: "folder",
      deleted: false,
      clientUpdatedAtMillis: Date.now(),
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    folderRef.update({
      name: "လစဉ်စာရင်း ၂၀၂၆",
      clientUpdatedAtMillis: Date.now(),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Backup meta create & update
  const metaRef = aliceDb.collection(`users/${ALICE_UID}/meta`).doc("backupStatus");
  await assertSucceeds(
    metaRef.set({
      userId: ALICE_UID,
      totalBackedUpNotes: 5,
      deviceName: "Pixel 9",
      lastBackupAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    metaRef.update({
      totalBackedUpNotes: 6,
      lastBackupAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
