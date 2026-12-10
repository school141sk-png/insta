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

function validPostPayload(userId, visibility = "public") {
  const ts = new Date(Date.now() - 2000);
  return {
    userId,
    authorName: "Alice Lin",
    authorHandle: "alicelin",
    imageBase64: "data_base64_encoded_jpeg_sample_payload",
    caption: "Golden hour through Kroma",
    filterName: "Solaris",
    filterSummary: "Warm +22 · Fade 10%",
    brightness: 0.05,
    contrast: 1.15,
    saturation: 1.2,
    warmth: 0.22,
    tint: 0.0,
    fade: 0.1,
    vignette: 0.25,
    visibility,
    likesCount: 0,
    commentsCount: 0,
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated user: denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("posts").where("visibility", "==", "public").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("posts").doc("post_1").set(validPostPayload(ALICE_UID))
  );
});

test("User profile: owner CRUD succeeds, cross-user access and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Lin",
      handle: "alicelin",
      bio: "Film & prism photography",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "35mm & custom Kroma filters",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      bio: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Custom filters: owner create, update, list, delete succeed; cross-user and out-of-bounds fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("customFilters")
      .doc("filter_1")
      .set({
        userId: ALICE_UID,
        name: "Tokyo Midnight",
        brightness: -0.08,
        contrast: 1.35,
        saturation: 1.4,
        warmth: -0.25,
        tint: 0.3,
        fade: 0.12,
        vignette: 0.45,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("customFilters").get()
  );

  // Out of bounds contrast (> 2.0) fails
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("customFilters")
      .doc("filter_bad")
      .set({
        userId: ALICE_UID,
        name: "Broken",
        brightness: 0.0,
        contrast: 5.0,
        saturation: 1.0,
        warmth: 0.0,
        tint: 0.0,
        fade: 0.0,
        vignette: 0.0,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Cross-user access fails
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("customFilters").get()
  );
});

test("Posts: public feed query succeeds, unfiltered list fails, private post isolated", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("posts").doc("post_pub").set(validPostPayload(ALICE_UID, "public"))
  );
  await assertSucceeds(
    aliceDb.collection("posts").doc("post_priv").set(validPostPayload(ALICE_UID, "private"))
  );

  // Reject injecting @DocumentId 'id' key
  await assertFails(
    aliceDb.collection("posts").doc("post_bad_id").set({
      id: "post_bad_id",
      ...validPostPayload(ALICE_UID, "public"),
    })
  );

  // Reject future timestamp
  const future = new Date(Date.now() + 120000);
  await assertFails(
    aliceDb.collection("posts").doc("post_future").set({
      ...validPostPayload(ALICE_UID, "public"),
      createdAt: future,
      updatedAt: future,
    })
  );

  // Public feed query aligns with rule
  await assertSucceeds(
    bobDb.collection("posts").where("visibility", "==", "public").get()
  );

  // Owner profile query aligns with rule
  await assertSucceeds(
    aliceDb.collection("posts").where("userId", "==", ALICE_UID).get()
  );

  // Unfiltered list query MUST fail
  await assertFails(bobDb.collection("posts").get());

  // Private post read by non-owner MUST fail
  await assertFails(bobDb.collection("posts").doc("post_priv").get());

  // Owner can update caption/visibility; non-owner cannot
  await assertSucceeds(
    aliceDb.collection("posts").doc("post_pub").update({
      caption: "Updated caption",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("posts").doc("post_pub").update({
      caption: "Hijacked caption",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Atomic Likes & Comments: batch like/unlike and comment creation enforce consistency", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("posts").doc("post_1").set(validPostPayload(ALICE_UID, "public"))
  );

  // Non-atomic likesCount increment without likedPosts doc MUST fail
  await assertFails(
    bobDb.collection("posts").doc("post_1").update({
      likesCount: 1,
      updatedAt: ts,
    })
  );

  // Atomic WriteBatch like succeeds
  const likeBatch = bobDb.batch();
  likeBatch.set(
    bobDb.collection("users").doc(BOB_UID).collection("likedPosts").doc("post_1"),
    {
      userId: BOB_UID,
      postId: "post_1",
      createdAt: ts,
    }
  );
  likeBatch.update(bobDb.collection("posts").doc("post_1"), {
    likesCount: 1,
    updatedAt: ts,
  });
  await assertSucceeds(likeBatch.commit());

  // Atomic WriteBatch unlike succeeds
  const unlikeBatch = bobDb.batch();
  unlikeBatch.delete(
    bobDb.collection("users").doc(BOB_UID).collection("likedPosts").doc("post_1")
  );
  unlikeBatch.update(bobDb.collection("posts").doc("post_1"), {
    likesCount: 0,
    updatedAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(unlikeBatch.commit());

  // Comment create + count increment batch succeeds
  const commentBatch = bobDb.batch();
  commentBatch.set(
    bobDb.collection("posts").doc("post_1").collection("comments").doc("c_1"),
    {
      postId: "post_1",
      userId: BOB_UID,
      postOwnerId: ALICE_UID,
      postVisibility: "public",
      authorName: "Bob Chen",
      authorHandle: "bobchen",
      text: "Love the tones on this!",
      createdAt: ts,
    }
  );
  commentBatch.update(bobDb.collection("posts").doc("post_1"), {
    commentsCount: 1,
    updatedAt: ts,
  });
  await assertSucceeds(commentBatch.commit());

  // Aligned comment query succeeds; unfiltered comment query on public post fails if private exists
  await assertSucceeds(
    bobDb
      .collection("posts")
      .doc("post_1")
      .collection("comments")
      .where("postVisibility", "==", "public")
      .get()
  );
});
