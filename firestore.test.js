const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_explorer_1";
const BOB_UID = "bob_explorer_2";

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

test("Unauthenticated user cannot read or write profiles, albums, or forum", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("forum_posts").where("visibility", "==", "public").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("album_photos")
      .get()
  );
});

test("User profile creation, update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Camila Torres",
      planTier: "free",
      unlockedAvatarsCount: 0,
      totalPhotosCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      activeAvatarSpecies: "Chincol",
      activeAvatarUrl: "https://example.org/chincol.jpg",
      unlockedAvatarsCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot read or modify Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      planTier: "pro_trial",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Album photo enforces 5-photo free cap and unlocks up to 50 on pro_trial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Camila Torres",
      planTier: "free",
      unlockedAvatarsCount: 0,
      totalPhotosCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  const basePhoto = {
    userId: ALICE_UID,
    speciesId: "zonotrichia_capensis",
    commonName: "Chincol",
    scientificName: "Zonotrichia capensis",
    zone: "Zona Centro",
    subzone: "Valles",
    biome: "RURAL",
    rarity: "COMUN",
    slotIndex: 5,
    confidence: 94,
    notes: "Cantando sobre un espino",
    thumbnailBase64: "AAAA",
    locationLabel: "Parque La Campana, Valparaíso",
    capturedDate: "28 nov 2026",
    cameraDevice: "Google Pixel 9",
    gearNotes: "Lente 200mm f/4 · Trípode ligero",
    createdAt: now,
    updatedAt: now,
  };

  // Slot 5 succeeds on free plan
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("album_photos")
      .doc("photo_5")
      .set(basePhoto)
  );

  // Slot 6 fails on free plan
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("album_photos")
      .doc("photo_6")
      .set({ ...basePhoto, slotIndex: 6 })
  );

  // Upgrade to pro_trial unlocks slot 6
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      planTier: "pro_trial",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("album_photos")
      .doc("photo_6")
      .set({ ...basePhoto, slotIndex: 6 })
  );

  // Reject extra @DocumentId `id` field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("album_photos")
      .doc("photo_7")
      .set({ ...basePhoto, id: "photo_7", slotIndex: 7 })
  );

  // Bob cannot list Alice's album
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("album_photos").get()
  );
});

test("Forum posts require visibility==public filter, enforce author ownership, and allow likes/comments", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("forum_posts").doc("post_1").set({
      authorId: ALICE_UID,
      authorName: "Camila",
      speciesName: "Chucao",
      zone: "Zona Sur",
      category: "Avistamiento",
      title: "Chucao en Parque Oncol",
      body: "Muy activo temprano en el sendero entre quilas.",
      visibility: "public",
      likesCount: 0,
      commentsCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb.collection("forum_posts").where("visibility", "==", "public").get()
  );
  await assertFails(bobDb.collection("forum_posts").get());

  // Bob can like Alice's post (+1) and add a comment, but cannot edit post body
  await assertSucceeds(
    bobDb.collection("forum_posts").doc("post_1").update({
      likesCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("forum_posts").doc("post_1").update({
      body: "Texto alterado",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    bobDb
      .collection("forum_posts")
      .doc("post_1")
      .collection("comments")
      .doc("c_1")
      .set({
        postId: "post_1",
        authorId: BOB_UID,
        authorName: "Mateo",
        text: "Excelente dato, ¿a qué hora fuiste?",
        visibility: "public",
        createdAt: new Date(Date.now() - 1000),
      })
  );
});

test("Recommended sighting spots enforce safety/public-access flags and allow community verification votes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const validSpot = {
    authorId: ALICE_UID,
    authorName: "Camila",
    name: "Humedal Urbano Parque La Isla",
    zone: "Zona Centro",
    subzone: "Costa",
    regionName: "Valparaíso",
    latitude: -32.91,
    longitude: -71.51,
    description: "Pasarela de madera plana ideal para observar taguas y garzas con familia.",
    targetBirds: "Tagua común, Garza grande, Siete colores",
    accessibilityLevel: "Acceso universal",
    safetyNotes: "Pasarela con barandas, acceso municipal gratuito y buena visibilidad.",
    safetyConfirmed: true,
    isPublicAccess: true,
    hasParking: true,
    hasRestrooms: true,
    visibility: "public",
    votesCount: 0,
    createdAt: now,
    updatedAt: now,
  };

  // Safe + public access spot succeeds
  await assertSucceeds(
    aliceDb.collection("sighting_spots").doc("spot_1").set(validSpot)
  );

  // Unsafe or non-public spots must be rejected
  await assertFails(
    aliceDb
      .collection("sighting_spots")
      .doc("spot_unsafe")
      .set({ ...validSpot, safetyConfirmed: false })
  );
  await assertFails(
    aliceDb
      .collection("sighting_spots")
      .doc("spot_private")
      .set({ ...validSpot, isPublicAccess: false })
  );

  // Bob can read with visibility==public filter and upvote (+1)
  await assertSucceeds(
    bobDb.collection("sighting_spots").where("visibility", "==", "public").get()
  );
  await assertSucceeds(
    bobDb.collection("sighting_spots").doc("spot_1").update({
      votesCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

