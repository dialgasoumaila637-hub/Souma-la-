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
const ADMIN_UID = "admin_999";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

function futureDate(msOffset = 24 * 60 * 60 * 1000) {
  return new Date(Date.now() + msOffset);
}

function aliceProfilePayload() {
  const now = pastDate(5000);
  return {
    userId: ALICE_UID,
    firstName: "Alice",
    lastName: "Dupont",
    displayName: "Alice Dupont",
    username: "alicedupont",
    bio: "Bonjour Kiki",
    privateAccount: false,
    blocked: false,
    role: "user",
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated users cannot read or write any Kiki collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").where("blocked", "==", false).get());
  await assertFails(unauth.collection("posts").where("hiddenByAdmin", "==", false).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).set(aliceProfilePayload()));
});

test("User profiles: valid create/update, shadow-role rejection, and PII isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Valid create
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(aliceProfilePayload()));

  // Filtered list query matches Kotlin repository
  await assertSucceeds(aliceDb.collection("users").where("blocked", "==", false).get());
  // Unfiltered list query denied for non-admin
  await assertFails(aliceDb.collection("users").get());

  // Shadow privilege escalation rejected
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      ...aliceProfilePayload(),
      userId: BOB_UID,
      role: "admin",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: pastDate(1000),
    })
  );

  // Valid partial profile update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "Nouvelle bio Kiki",
      updatedAt: pastDate(1000),
    })
  );

  // Private PII doc isolation
  const now = pastDate(3000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("account").set({
      userId: ALICE_UID,
      email: "alice@example.com",
      darkTheme: true,
      notificationsEnabled: true,
      blockedUserIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("account").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private").doc("account").update({
      darkTheme: false,
      updatedAt: pastDate(1000),
    })
  );
});

test("Posts, likes, comments, views, and query alignment", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("posts").doc("post_1").set({
      authorId: ALICE_UID,
      authorName: "Alice Dupont",
      content: "Première publication sur Kiki !",
      mediaType: "NONE",
      videoDurationMs: 0,
      visibility: "PUBLIC",
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      viewsCount: 0,
      hiddenByAdmin: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered feed query succeeds; unfiltered denied
  await assertSucceeds(bobDb.collection("posts").where("hiddenByAdmin", "==", false).get());
  await assertFails(bobDb.collection("posts").get());

  // Bob can like (+1) and add a like doc, but cannot tamper likesCount by +100
  await assertSucceeds(
    bobDb.collection("posts").doc("post_1").collection("likes").doc(BOB_UID).set({
      userId: BOB_UID,
      postId: "post_1",
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("posts").doc("post_1").update({
      likesCount: 1,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("posts").doc("post_1").update({
      likesCount: 999,
      updatedAt: pastDate(1000),
    })
  );

  // Comments query and creation
  await assertSucceeds(
    bobDb.collection("posts").doc("post_1").collection("comments").doc("c1").set({
      postId: "post_1",
      authorId: BOB_UID,
      authorName: "Bob",
      text: "Super post !",
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("posts").doc("post_1").collection("comments").where("postId", "==", "post_1").get()
  );

  // Bob cannot delete Alice's post
  await assertFails(bobDb.collection("posts").doc("post_1").delete());
});

test("Stories 24h, Friendships, Follows, Conversations & Notifications", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  // Story
  await assertSucceeds(
    aliceDb.collection("stories").doc("story_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      mediaType: "IMAGE",
      mediaData: "data:image/jpeg;base64,AAAA",
      active: true,
      expiresAt: futureDate(),
      createdAt: now,
    })
  );
  await assertSucceeds(bobDb.collection("stories").where("active", "==", true).get());

  // Friendship: Alice requests Bob -> Bob accepts
  const pairId = [ALICE_UID, BOB_UID].sort().join("_");
  await assertSucceeds(
    aliceDb.collection("friendships").doc(pairId).set({
      requesterId: ALICE_UID,
      receiverId: BOB_UID,
      participants: [ALICE_UID, BOB_UID].sort(),
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );
  // Alice cannot self-accept
  await assertFails(
    aliceDb.collection("friendships").doc(pairId).update({
      status: "ACCEPTED",
      updatedAt: pastDate(1000),
    })
  );
  // Bob accepts
  await assertSucceeds(
    bobDb.collection("friendships").doc(pairId).update({
      status: "ACCEPTED",
      updatedAt: pastDate(1000),
    })
  );

  // Follow
  await assertSucceeds(
    aliceDb.collection("follows").doc(`${ALICE_UID}_${BOB_UID}`).set({
      followerId: ALICE_UID,
      followedId: BOB_UID,
      active: true,
      createdAt: now,
    })
  );
  await assertSucceeds(bobDb.collection("follows").where("active", "==", true).get());

  // Conversation & Message
  await assertSucceeds(
    aliceDb.collection("conversations").doc(pairId).set({
      participantIds: [ALICE_UID, BOB_UID].sort(),
      participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      lastMessage: "Salut Bob !",
      lastSenderId: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("conversations").doc(pairId).collection("messages").doc("m1").set({
      conversationId: pairId,
      participantIds: [ALICE_UID, BOB_UID].sort(),
      senderId: ALICE_UID,
      senderName: "Alice",
      text: "Salut Bob !",
      mediaType: "NONE",
      createdAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(pairId).collection("messages")
      .where("participantIds", "array-contains", BOB_UID)
      .get()
  );

  // Notification
  await assertSucceeds(
    aliceDb.collection("notifications").doc("n1").set({
      recipientId: BOB_UID,
      actorId: ALICE_UID,
      actorName: "Alice",
      type: "MESSAGE",
      title: "Nouveau message",
      body: "Salut Bob !",
      targetId: pairId,
      read: false,
      createdAt: now,
    })
  );
  await assertFails(aliceDb.collection("notifications").where("recipientId", "==", BOB_UID).get());
  await assertSucceeds(bobDb.collection("notifications").where("recipientId", "==", BOB_UID).get());
});

test("Admin security: verified admin email succeeds; spoofed unverified email fails", async () => {
  const now = pastDate(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set({
      ...aliceProfilePayload(),
      userId: BOB_UID,
      displayName: "Bob",
      username: "bob",
    });
    await db.collection("posts").doc("bad_post").set({
      authorId: BOB_UID,
      authorName: "Bob",
      content: "Contenu interdit",
      mediaType: "NONE",
      videoDurationMs: 0,
      visibility: "PUBLIC",
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      viewsCount: 0,
      hiddenByAdmin: false,
      createdAt: now,
      updatedAt: now,
    });
  });

  // Email spoofing test: unverified email must FAIL
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: "dialgasoumaila637@gmail.com",
    email_verified: false,
  }).firestore();
  await assertFails(spoofedAdminDb.collection("posts").doc("bad_post").delete());
  await assertFails(
    spoofedAdminDb.collection("users").doc(BOB_UID).update({
      blocked: true,
      updatedAt: pastDate(1000),
    })
  );

  // Verified admin succeeds
  const verifiedAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "dialgasoumaila637@gmail.com",
    email_verified: true,
  }).firestore();
  await assertSucceeds(verifiedAdminDb.collection("users").get());
  await assertSucceeds(
    verifiedAdminDb.collection("users").doc(BOB_UID).update({
      blocked: true,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(verifiedAdminDb.collection("posts").doc("bad_post").delete());
});
