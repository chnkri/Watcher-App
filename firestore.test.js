const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validWatchlistPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    titleId: "tm12345",
    title: "Inception",
    mediaType: "MOVIE",
    releaseYear: 2010,
    posterUrl: "https://images.justwatch.com/poster/123/s592/inception.jpg",
    shortDescription: "A thief who steals corporate secrets through dream-sharing technology.",
    imdbScore: 8.8,
    justWatchPath: "/us/movie/inception",
    alertEnabled: true,
    watched: false,
    availableCountryCodes: ["JP", "GB"],
    newlyAvailableCountryCodes: [],
    lastCheckedAt: now,
    createdAt: now,
    updatedAt: now,
    ...overrides,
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

test("Unauthenticated user cannot read or write watchlist items", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watchlist")
      .doc("tm12345")
      .set(validWatchlistPayload(ALICE_UID))
  );
});

test("Authenticated owner can create, list, get, update actions, and delete watchlist item", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const colRef = aliceDb.collection("users").doc(ALICE_UID).collection("watchlist");
  const docRef = colRef.doc("tm12345");

  // Create mirroring Kotlin payload (no @DocumentId `id` key)
  await assertSucceeds(docRef.set(validWatchlistPayload(ALICE_UID)));

  // List & Get mirroring Kotlin observeWatchlist(uid)
  await assertSucceeds(colRef.get());
  await assertSucceeds(docRef.get());

  // Action 1: Toggle alertEnabled
  await assertSucceeds(
    docRef.update({
      alertEnabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action 2: Toggle watched
  await assertSucceeds(
    docRef.update({
      watched: true,
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Action 4: Record availability scan result
  await assertSucceeds(
    docRef.update({
      availableCountryCodes: ["JP", "GB", "US"],
      newlyAvailableCountryCodes: ["US"],
      lastCheckedAt: new Date(Date.now() - 800),
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Action 3: Dismiss new availability badge
  await assertSucceeds(
    docRef.update({
      newlyAvailableCountryCodes: [],
      updatedAt: new Date(Date.now() - 700),
    })
  );

  // Delete
  await assertSucceeds(docRef.delete());
});

test("Cross-user isolation blocks Bob from reading, updating, or deleting Alice's watchlist", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("watchlist")
      .doc("tm12345")
      .set(validWatchlistPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDoc = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("watchlist")
    .doc("tm12345");

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );
  await assertFails(aliceDoc.get());
  await assertFails(
    aliceDoc.update({ watched: true, updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(aliceDoc.delete());
});

test("Shadow fields, @DocumentId id key, invalid enums, future timestamps, and immutable mutations are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const colRef = aliceDb.collection("users").doc(ALICE_UID).collection("watchlist");

  // Extra ghost field
  await assertFails(
    colRef.doc("tm_ghost").set(validWatchlistPayload(ALICE_UID, { isAdmin: true }))
  );

  // Redundant @DocumentId 'id' field
  await assertFails(
    colRef.doc("tm_with_id").set(validWatchlistPayload(ALICE_UID, { id: "tm_with_id" }))
  );

  // Invalid mediaType enum
  await assertFails(
    colRef.doc("tm_bad_type").set(validWatchlistPayload(ALICE_UID, { mediaType: "ANIME" }))
  );

  // Tampered future timestamp
  await assertFails(
    colRef.doc("tm_future").set(
      validWatchlistPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Identity spoofing
  await assertFails(
    colRef.doc("tm_spoof").set(validWatchlistPayload(BOB_UID))
  );

  // Immutable field mutation on update
  await assertSucceeds(colRef.doc("tm_immut").set(validWatchlistPayload(ALICE_UID)));
  await assertFails(
    colRef.doc("tm_immut").update({
      titleId: "tm_changed",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    colRef.doc("tm_immut").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
