const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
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

test("Unauthenticated user: cannot read or write members or app_stats", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("app_stats").doc("members").get());
  await assertFails(unauthDb.collection("app_stats").get());
  await assertFails(unauthDb.collection("members").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("members").get());
  await assertFails(
    unauthDb.collection("members").doc(ALICE_UID).set({
      userId: ALICE_UID,
      joinedAt: past,
      lastSeenAt: past,
    })
  );
  await assertFails(
    unauthDb.collection("app_stats").doc("members").set({
      totalMembers: 1,
      updatedAt: past,
    })
  );
});

test("First and second unique members: atomic create & increment succeed and preserve exact count", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past1 = new Date(Date.now() - 5000);
  const past2 = new Date(Date.now() - 2000);

  // Alice enters first (app_stats/members does not exist yet -> create with 1)
  const batchAlice = aliceDb.batch();
  batchAlice.set(aliceDb.collection("members").doc(ALICE_UID), {
    userId: ALICE_UID,
    joinedAt: past1,
    lastSeenAt: past1,
  });
  batchAlice.set(aliceDb.collection("app_stats").doc("members"), {
    totalMembers: 1,
    updatedAt: past1,
  });
  await assertSucceeds(batchAlice.commit());

  // Bob enters second (app_stats/members exists with 1 -> update to 2)
  const batchBob = bobDb.batch();
  batchBob.set(bobDb.collection("members").doc(BOB_UID), {
    userId: BOB_UID,
    joinedAt: past2,
    lastSeenAt: past2,
  });
  batchBob.update(bobDb.collection("app_stats").doc("members"), {
    totalMembers: 2,
    updatedAt: past2,
  });
  await assertSucceeds(batchBob.commit());

  // Both authenticated users can read app_stats/members, and count equals 2
  const statsSnap = await assertSucceeds(
    aliceDb.collection("app_stats").doc("members").get()
  );
  assert.equal(statsSnap.data().totalMembers, 2);

  // Returning member (Alice) updates lastSeenAt only, preserving joinedAt & userId
  await assertSucceeds(
    aliceDb.collection("members").doc(ALICE_UID).update({
      lastSeenAt: new Date(Date.now() - 500),
    })
  );
});

test("Returning member cannot double-increment totalMembers or modify immutable joinedAt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  const batchAlice = aliceDb.batch();
  batchAlice.set(aliceDb.collection("members").doc(ALICE_UID), {
    userId: ALICE_UID,
    joinedAt: past,
    lastSeenAt: past,
  });
  batchAlice.set(aliceDb.collection("app_stats").doc("members"), {
    totalMembers: 1,
    updatedAt: past,
  });
  await assertSucceeds(batchAlice.commit());

  // Alice already exists in /members/ALICE_UID -> cannot increment app_stats/members again
  await assertFails(
    aliceDb.collection("app_stats").doc("members").update({
      totalMembers: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice cannot change immutable joinedAt or userId
  await assertFails(
    aliceDb.collection("members").doc(ALICE_UID).update({
      joinedAt: new Date(Date.now() - 500),
      lastSeenAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("members").doc(ALICE_UID).update({
      userId: BOB_UID,
      lastSeenAt: new Date(Date.now() - 500),
    })
  );
});

test("Anti-tampering: standalone counter inflation, ghost fields, future timestamps, and collection listing fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 2000);
  const future = new Date(Date.now() + 60000);

  // Cannot create app_stats/members without creating members/{uid}
  await assertFails(
    aliceDb.collection("app_stats").doc("members").set({
      totalMembers: 99,
      updatedAt: past,
    })
  );

  // Cannot create app_stats/members with totalMembers != 1
  const badInitialBatch = aliceDb.batch();
  badInitialBatch.set(aliceDb.collection("members").doc(ALICE_UID), {
    userId: ALICE_UID,
    joinedAt: past,
    lastSeenAt: past,
  });
  badInitialBatch.set(aliceDb.collection("app_stats").doc("members"), {
    totalMembers: 50,
    updatedAt: past,
  });
  await assertFails(badInitialBatch.commit());

  // Cannot inject extra ghost fields or @DocumentId 'id'
  const ghostBatch = aliceDb.batch();
  ghostBatch.set(aliceDb.collection("members").doc(ALICE_UID), {
    id: ALICE_UID,
    userId: ALICE_UID,
    joinedAt: past,
    lastSeenAt: past,
  });
  ghostBatch.set(aliceDb.collection("app_stats").doc("members"), {
    totalMembers: 1,
    updatedAt: past,
  });
  await assertFails(ghostBatch.commit());

  // Future timestamps rejected
  const futureBatch = aliceDb.batch();
  futureBatch.set(aliceDb.collection("members").doc(ALICE_UID), {
    userId: ALICE_UID,
    joinedAt: future,
    lastSeenAt: future,
  });
  futureBatch.set(aliceDb.collection("app_stats").doc("members"), {
    totalMembers: 1,
    updatedAt: future,
  });
  await assertFails(futureBatch.commit());

  // Valid Alice registration
  const validBatch = aliceDb.batch();
  validBatch.set(aliceDb.collection("members").doc(ALICE_UID), {
    userId: ALICE_UID,
    joinedAt: past,
    lastSeenAt: past,
  });
  validBatch.set(aliceDb.collection("app_stats").doc("members"), {
    totalMembers: 1,
    updatedAt: past,
  });
  await assertSucceeds(validBatch.commit());

  // Cross-user read/write on /members/{uid} denied
  await assertFails(bobDb.collection("members").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("members").doc(ALICE_UID).update({
      lastSeenAt: new Date(Date.now() - 500),
    })
  );

  // Collection listing denied on both /members and /app_stats
  await assertFails(aliceDb.collection("members").get());
  await assertFails(aliceDb.collection("app_stats").get());

  // Deletes denied
  await assertFails(aliceDb.collection("members").doc(ALICE_UID).delete());
  await assertFails(aliceDb.collection("app_stats").doc("members").delete());
});
