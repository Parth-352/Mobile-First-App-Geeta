const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_devotee";
const BOB_UID = "bob_partner";
const ADMIN_UID = "owner_admin";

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

// --- 1. BOOKMARKS SUBCOLLECTION TESTS ---

test("Unauthenticated user cannot read or write bookmarks", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("bookmarks").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("ch2_v47").set({
      chapter: 2,
      verse: 47,
      sanskritPreview: "कर्मण्येवाधिकारस्ते मा फलेषु कदाचन",
      marathiSummary: "तुझा अधिकार केवळ कर्मावर आहे.",
      completed: true,
      createdAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 2000),
    })
  );
});

test("Owner can create, list, partially update, and delete own bookmarks; cross-user blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("ch2_v47").set({
      chapter: 2,
      verse: 47,
      sanskritPreview: "कर्मण्येवाधिकारस्ते मा फलेषु कदाचन",
      marathiSummary: "तुझा अधिकार केवळ कर्मावर आहे.",
      completed: false,
      personalNote: "सकाळी वाचन केले.",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").get());

  // Partial update of mutable fields only
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("ch2_v47").update({
      completed: true,
      personalNote: "खूप सुंदर बोधकथा.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable field mutation (createdAt or chapter)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("ch2_v47").update({
      chapter: 3,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / @DocumentId 'id' injection
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("ch2_v48").set({
      id: "ch2_v48",
      chapter: 2,
      verse: 48,
      sanskritPreview: "योगस्थः कुरु कर्माणि",
      marathiSummary: "समत्वाने कर्म कर.",
      completed: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("bookmarks").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("ch2_v47").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("ch2_v47").delete());
});

// --- 2. ASK GITA QUESTIONS SUBCOLLECTION TESTS ---

test("Owner can create and list Ask Gita questions; cross-user and future timestamps rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("questions").doc("q_1").set({
      questionText: "मनातील चिंता कशी कमी करावी?",
      shlokaRef: "अध्याय ६, श्लोक ५",
      sanskritVerse: "उद्धरेदात्मनात्मानं नात्मानमवसादयेत्",
      marathiAnswer: "स्वतःच स्वतःचा उद्धार करावा.",
      seekhSummary: "मन शांत ठेवून सकारात्मक प्रयत्न करत राहा.",
      actionSteps: ["रोज १० मिनिटे ध्यान करा", "नियंत्रणात असलेल्या कामावर लक्ष द्या"],
      createdAt: new Date(Date.now() - 2000),
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("questions").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("questions").get());

  // Future timestamp must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("questions").doc("q_future").set({
      questionText: "मनातील चिंता?",
      shlokaRef: "अध्याय २, श्लोक ४७",
      sanskritVerse: "कर्मण्येवाधिकारस्ते",
      marathiAnswer: "कर्म करत राहा.",
      seekhSummary: "फळाची चिंता नको.",
      actionSteps: ["कर्म करा"],
      createdAt: new Date(Date.now() + 60000),
    })
  );
});

// --- 3. PARTNER PORTAL MODERATION & ISOLATION TESTS ---

test("Partner can submit PENDING_REVIEW request, cannot self-approve, and verified admin can approve", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const spoofAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: "spideylame@gmail.com",
    email_verified: false,
  }).firestore();
  const realAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "spideylame@gmail.com",
    email_verified: true,
  }).firestore();

  const created = new Date(Date.now() - 4000);
  const validPayload = {
    submitterUid: BOB_UID,
    organizationName: "ज्ञानदीप ग्रंथालय पुणे",
    category: "GRANTH_BOOKS",
    headlineMarathi: "मराठी भगवद्गीता ग्रंथ संच",
    descriptionMarathi: "सोप्या मराठी अर्थासह आणि बोधकथांसह भगवद्गीता ग्रंथ संच उपलब्ध.",
    placementType: "COMMUNITY_FEED",
    destinationUrl: "https://example.org/gita-books",
    aiAlignmentScore: 95,
    aiReviewSummary: "सात्त्विक व आध्यात्मिक विषयाशी सुसंगत.",
    status: "PENDING_REVIEW",
    createdAt: created,
    updatedAt: created,
  };

  // Partner cannot create pre-approved listing
  await assertFails(
    bobDb.collection("partner_requests").doc("req_cheat").set({
      ...validPayload,
      status: "APPROVED",
    })
  );

  // Partner cannot use non-HTTPS URL
  await assertFails(
    bobDb.collection("partner_requests").doc("req_http").set({
      ...validPayload,
      destinationUrl: "http://insecure.example.com",
    })
  );

  // Valid PENDING_REVIEW submission succeeds
  await assertSucceeds(bobDb.collection("partner_requests").doc("req_1").set(validPayload));

  // Submitter can query their own requests
  await assertSucceeds(
    bobDb.collection("partner_requests").where("submitterUid", "==", BOB_UID).get()
  );

  // Another regular user CANNOT read pending request or run unfiltered list query
  await assertFails(aliceDb.collection("partner_requests").doc("req_1").get());
  await assertFails(aliceDb.collection("partner_requests").get());

  // Partner CANNOT self-approve via update
  await assertFails(
    bobDb.collection("partner_requests").doc("req_1").update({
      status: "APPROVED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Unverified spoofed admin email CANNOT approve
  await assertFails(
    spoofAdminDb.collection("partner_requests").doc("req_1").update({
      status: "APPROVED",
      reviewerNote: "Spoofed",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Verified owner admin CAN query pending queue and approve
  await assertSucceeds(
    realAdminDb.collection("partner_requests").where("status", "==", "PENDING_REVIEW").get()
  );
  await assertSucceeds(
    realAdminDb.collection("partner_requests").doc("req_1").update({
      status: "APPROVED",
      reviewerNote: "आध्यात्मिक मूल्यांशी सुसंगत.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Once APPROVED, any signed-in user can query APPROVED showcase cards
  await assertSucceeds(
    aliceDb.collection("partner_requests").where("status", "==", "APPROVED").get()
  );
  await assertSucceeds(aliceDb.collection("partner_requests").doc("req_1").get());

  // Terminal state lock: submitter cannot edit after APPROVED
  await assertFails(
    bobDb.collection("partner_requests").doc("req_1").update({
      headlineMarathi: "बदललेले शीर्षक",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
