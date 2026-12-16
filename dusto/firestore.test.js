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

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("favorites").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("playlists").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("history").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Intruder",
      totalListeningMs: 0,
      tracksPlayedCount: 0,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User profile create, partial update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      preferredGenres: ["Electronic", "House"],
      totalListeningMs: 0,
      tracksPlayedCount: 0,
      equalizerPreset: "Plat",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Partial update preserving createdAt and userId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      totalListeningMs: 180000,
      tracksPlayedCount: 1,
      equalizerPreset: "Basse Boost",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      totalListeningMs: 0,
      tracksPlayedCount: 0,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user read/write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Favorites create, list, delete, and strict validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("track_abc").set({
      userId: ALICE_UID,
      trackId: "track_abc",
      title: "Midnight Pulse",
      artistName: "Artist One",
      artistId: "artist_1",
      artworkUrl: "https://example.com/art.jpg",
      streamUrl: "https://example.com/stream",
      genre: "Electronic",
      durationSec: 215,
      downloadable: true,
      createdAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").get()
  );

  // Reject mismatched trackId or redundant @DocumentId `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("track_xyz").set({
      id: "track_xyz",
      userId: ALICE_UID,
      trackId: "track_xyz",
      title: "Bad Doc",
      artistName: "Artist",
      artistId: "artist_1",
      durationSec: 120,
      downloadable: false,
      createdAt: past,
    })
  );

  // Cross-user denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("favorites").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("favorites").doc("track_abc").delete());

  // Owner delete succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("track_abc").delete()
  );
});

test("Playlists and playlist tracks parent-gate integrity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 3000);

  // Orphan track creation without existing parent playlist must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID)
      .collection("playlists").doc("missing_pl")
      .collection("tracks").doc("item_1").set({
        userId: ALICE_UID,
        playlistId: "missing_pl",
        trackId: "track_1",
        title: "Track One",
        artistName: "Artist",
        artistId: "artist_1",
        durationSec: 180,
        downloadable: true,
        orderIndex: 0,
        createdAt: past,
      })
  );

  // Create playlist
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("playlists").doc("pl_night").set({
      userId: ALICE_UID,
      name: "Night Drive",
      description: "Synth & Deep House",
      trackCount: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Add track to existing playlist
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID)
      .collection("playlists").doc("pl_night")
      .collection("tracks").doc("item_1").set({
        userId: ALICE_UID,
        playlistId: "pl_night",
        trackId: "track_1",
        title: "Track One",
        artistName: "Artist",
        artistId: "artist_1",
        durationSec: 180,
        downloadable: true,
        orderIndex: 0,
        createdAt: past,
      })
  );

  // Update playlist trackCount
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("playlists").doc("pl_night").update({
      trackCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot list or add to Alice's playlist
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("playlists").doc("pl_night").collection("tracks").get()
  );
});

test("Listening history create, list, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("history").doc("hist_1").set({
      userId: ALICE_UID,
      trackId: "track_1",
      title: "Echoes",
      artistName: "Artist Two",
      artistId: "artist_2",
      durationSec: 200,
      downloadable: false,
      playedMs: 45000,
      createdAt: past,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("history").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("history").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("history").doc("hist_1").delete());
});
