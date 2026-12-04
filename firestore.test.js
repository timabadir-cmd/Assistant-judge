const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const JUDGE_NUH_UID = "judge_nuh_uid_01";
const OTHER_UID = "other_user_uid_02";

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

function buildCasePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    caseNumber: "31513",
    ethiopianDate: "16/03/2019 ዓ.ም",
    caseType: "DIRECT_JUDGMENT",
    judges: "ኑህ መሀመድ",
    plaintiffSummary: "የከሳሽ ክስ ማጠቃለያ",
    defendantSummary: "የተከሳሽ መልስ ማጠቃለያ",
    draftContent: "ፍ ር ድ\nመዝገቡ የተቀጠረው ለውሳኔ ሲሆን ተመርምሮ የሚከተለው ተወስኗል።",
    qualityGrade: "EXCELLENT",
    sourceKind: "AI_DRAFTED",
    keywords: ["ውል", "ካሳ", "ፍ/ሥ/ሥ ሕግ"],
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user: cannot read or write judicial cases or companion chats", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${JUDGE_NUH_UID}/cases`).get());
  await assertFails(
    unauthDb.collection(`users/${JUDGE_NUH_UID}/cases`).doc("case_01").set(buildCasePayload(JUDGE_NUH_UID))
  );
  await assertFails(unauthDb.collection(`users/${JUDGE_NUH_UID}/companionChats`).get());
});

test("Authenticated owner: valid create, list, partial update, refinement & companion chat succeed", async () => {
  const db = testEnv.authenticatedContext(JUDGE_NUH_UID).firestore();
  const caseRef = db.collection(`users/${JUDGE_NUH_UID}/cases`).doc("case_31513");

  await assertSucceeds(caseRef.set(buildCasePayload(JUDGE_NUH_UID)));
  await assertSucceeds(db.collection(`users/${JUDGE_NUH_UID}/cases`).get());

  // Partial update on mutable fields (preserving createdAt, userId, sourceKind)
  await assertSucceeds(
    caseRef.update({
      qualityGrade: "GOOD",
      draftContent: "የተሻሻለ ፍርድ ረቂቅ",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Refinement subcollection write (parent case exists)
  await assertSucceeds(
    caseRef.collection("refinements").doc("msg_1").set({
      userId: JUDGE_NUH_UID,
      role: "USER",
      messageText: "የወጪ እና ኪሳራ ትዕዛዝ ጨምርበት",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Companion chat write & list
  await assertSucceeds(
    db.collection(`users/${JUDGE_NUH_UID}/companionChats`).doc("chat_1").set({
      userId: JUDGE_NUH_UID,
      role: "USER",
      messageText: "ወዳጄ Gemini በአንቀጽ 348(2) መሰረት እንመካከር",
      referencedCaseId: "case_31513",
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(db.collection(`users/${JUDGE_NUH_UID}/companionChats`).get());
});

test("Security bounds: rejects cross-user access, ghost fields, immutable mutation, and invalid enums", async () => {
  const judgeDb = testEnv.authenticatedContext(JUDGE_NUH_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();

  const caseRef = judgeDb.collection(`users/${JUDGE_NUH_UID}/cases`).doc("case_31513");
  await assertSucceeds(caseRef.set(buildCasePayload(JUDGE_NUH_UID)));

  // Cross-user read, list, update, delete denied
  await assertFails(otherDb.collection(`users/${JUDGE_NUH_UID}/cases`).get());
  await assertFails(otherDb.collection(`users/${JUDGE_NUH_UID}/cases`).doc("case_31513").get());
  await assertFails(
    otherDb.collection(`users/${JUDGE_NUH_UID}/cases`).doc("case_31513").update({
      qualityGrade: "BAD",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(otherDb.collection(`users/${JUDGE_NUH_UID}/cases`).doc("case_31513").delete());

  // Ghost field & @DocumentId 'id' leakage rejected
  await assertFails(
    judgeDb.collection(`users/${JUDGE_NUH_UID}/cases`).doc("case_ghost").set({
      ...buildCasePayload(JUDGE_NUH_UID),
      id: "case_ghost",
    })
  );
  await assertFails(
    judgeDb.collection(`users/${JUDGE_NUH_UID}/cases`).doc("case_ghost2").set({
      ...buildCasePayload(JUDGE_NUH_UID),
      isAdminOverride: true,
    })
  );

  // Immutable createdAt or sourceKind mutation rejected
  await assertFails(
    caseRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    caseRef.update({
      sourceKind: "IMPORTED_STYLE_REF",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid enum or future timestamp rejected
  await assertFails(
    judgeDb.collection(`users/${JUDGE_NUH_UID}/cases`).doc("case_bad_enum").set(
      buildCasePayload(JUDGE_NUH_UID, { caseType: "CRIMINAL" })
    )
  );
  await assertFails(
    judgeDb.collection(`users/${JUDGE_NUH_UID}/cases`).doc("case_future_ts").set(
      buildCasePayload(JUDGE_NUH_UID, { createdAt: new Date(Date.now() + 60000) })
    )
  );
});
