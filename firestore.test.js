const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_folio_01";
const BOB_UID = "bob_folio_02";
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

function sampleDocPayload(uid, created) {
  return {
    userId: uid,
    title: "Architecture Spec",
    fileName: "architecture_spec.md",
    format: "MD",
    mimeType: "text/markdown",
    sizeBytes: 4200,
    pageCount: 1,
    sectionCount: 6,
    wordCount: 650,
    localFileName: "doc_123.md",
    readingProgressPct: 0,
    lastSectionIndex: 0,
    lastPageIndex: 0,
    favorite: false,
    encrypted: false,
    excerpt: "Universal document reader blueprint.",
    createdAt: created,
    updatedAt: created,
  };
}

test("Unauthenticated users cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("documents").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_1").set(sampleDocPayload(ALICE_UID, now))
  );
});

test("Owner can create, update progress, update summary, list, and delete documents", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const docRef = aliceDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_1");

  await assertSucceeds(docRef.set(sampleDocPayload(ALICE_UID, created)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("documents").get());

  // Progress update action
  await assertSucceeds(
    docRef.update({
      readingProgressPct: 45,
      lastSectionIndex: 3,
      lastPageIndex: 0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Summary / favorite update action
  await assertSucceeds(
    docRef.update({
      favorite: true,
      summaryShort: "Concise overview of Folio.",
      extractedEntities: ["Folio", "Gemini", "Firestore"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    docRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    docRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject `@DocumentId` field `id` written into body
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_2").set({
      ...sampleDocPayload(ALICE_UID, created),
      id: "doc_2",
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_3").set(
      sampleDocPayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  await assertSucceeds(docRef.delete());
});

test("Cross-user access to documents and annotations is strictly denied", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const bobDoc = ctx.firestore().collection("users").doc(BOB_UID).collection("documents").doc("bob_doc");
    await bobDoc.set(sampleDocPayload(BOB_UID, created));
    await bobDoc.collection("annotations").doc("ann_1").set({
      userId: BOB_UID,
      docId: "bob_doc",
      kind: "HIGHLIGHT",
      selectedText: "Confidential passage",
      colorHex: "#FDE68A",
      sectionIndex: 0,
      pageNumber: 1,
      createdAt: created,
      updatedAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDoc = aliceDb.collection("users").doc(BOB_UID).collection("documents").doc("bob_doc");
  await assertFails(bobDoc.get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("documents").get());
  await assertFails(bobDoc.update({ favorite: true, updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(bobDoc.collection("annotations").get());
});

test("Annotations, QA messages, versions, and user preferences enforce schema bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Preferences
  const prefRef = aliceDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(
    prefRef.set({
      userId: ALICE_UID,
      displayName: "Alice",
      readingTheme: "EDITORIAL",
      readerFont: "DYSLEXIA",
      fontSizeSp: 17,
      lineSpacingPct: 160,
      ttsSpeedPct: 100,
      ttsLanguage: "en-US",
      cloudAiConsent: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(prefRef.update({ readingTheme: "INVALID_THEME", updatedAt: new Date(Date.now() - 1000) }));

  // Annotation
  const annRef = prefRef.collection("documents").doc("doc_1").collection("annotations").doc("ann_1");
  await assertSucceeds(
    annRef.set({
      userId: ALICE_UID,
      docId: "doc_1",
      kind: "NOTE",
      selectedText: "Important line",
      noteText: "Review this section",
      colorHex: "#FCD34D",
      sectionIndex: 2,
      pageNumber: 1,
      authorName: "Alice",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(annRef.update({ noteText: "Updated note", updatedAt: new Date(Date.now() - 1000) }));

  // QA message (immutable after create)
  const msgRef = prefRef.collection("documents").doc("doc_1").collection("qa_messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      docId: "doc_1",
      role: "ASSISTANT",
      content: "The architecture uses layered parsing.",
      citations: ["Section 2"],
      createdAt: created,
    })
  );
  await assertFails(msgRef.update({ content: "Tampered answer" }));

  // Version snapshot
  const verRef = prefRef.collection("documents").doc("doc_1").collection("versions").doc("ver_1");
  await assertSucceeds(
    verRef.set({
      userId: ALICE_UID,
      docId: "doc_1",
      label: "Short Summary v1",
      snapshotKind: "SUMMARY",
      previewText: "Summary preview text",
      createdAt: created,
    })
  );
  await assertSucceeds(prefRef.collection("documents").doc("doc_1").collection("versions").get());
});
