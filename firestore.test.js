const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_member_01";
const BOB_UID = "bob_member_02";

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

function sampleCooperative(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    name: "Koperasi Eco-Tembakau Tingwe",
    memberNumber: "KOP-TW-2023-0148",
    memberName: "Budi Santoso",
    branchOrLocation: "Unit Temanggung Selatan",
    themeColorKey: "LEAF_GREEN",
    simpananPokok: 500000,
    simpananWajib: 1200000,
    tabunganSukarela: 2850000,
    totalBalance: 4550000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function sampleTransaction(uid, coopId, overrides = {}) {
  const now = new Date(Date.now() - 3000);
  return {
    userId: uid,
    cooperativeId: coopId,
    cooperativeName: "Koperasi Eco-Tembakau Tingwe",
    transactionDateEpochMs: Date.now() - 86400000,
    dateLabel: "29/11/26",
    sandiCode: "STR",
    description: "Setoran Tabungan Panen Daun Tembakau",
    savingsType: "TABUNGAN_SUKARELA",
    direction: "KREDIT",
    amount: 350000,
    runningBalance: 4900000,
    verified: true,
    source: "SCAN_STRUK",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write cooperatives or transactions", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("cooperatives").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cooperatives")
      .doc("coop_1")
      .set(sampleCooperative(ALICE_UID))
  );
});

test("Owner can create, list, and partially update cooperative and atomic batch transaction", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const coopRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("cooperatives")
    .doc("coop_tingwe");
  const txRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions")
    .doc("tx_01");

  const batch = aliceDb.batch();
  batch.set(coopRef, sampleCooperative(ALICE_UID));
  batch.set(txRef, sampleTransaction(ALICE_UID, "coop_tingwe"));
  await assertSucceeds(batch.commit());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cooperatives").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );

  // Update metadata
  await assertSucceeds(
    coopRef.update({
      branchOrLocation: "Unit Temanggung Barat",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Update balances consistently
  await assertSucceeds(
    coopRef.update({
      simpananPokok: 500000,
      simpananWajib: 1200000,
      tabunganSukarela: 3200000,
      totalBalance: 4900000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Toggle passbook paraf verification
  await assertSucceeds(
    txRef.update({
      verified: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Rejects ghost fields, @DocumentId id field, inconsistent totalBalance, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const coopCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("cooperatives");

  // Ghost field
  await assertFails(
    coopCol.doc("coop_ghost").set(sampleCooperative(ALICE_UID, { isAdmin: true }))
  );

  // Extra id field
  await assertFails(
    coopCol.doc("coop_id").set(sampleCooperative(ALICE_UID, { id: "coop_id" }))
  );

  // Mismatched totalBalance
  await assertFails(
    coopCol.doc("coop_bad_sum").set(sampleCooperative(ALICE_UID, { totalBalance: 999 }))
  );

  // Future timestamp
  await assertFails(
    coopCol.doc("coop_future").set(
      sampleCooperative(ALICE_UID, {
        createdAt: new Date(Date.now() + 120000),
        updatedAt: new Date(Date.now() + 120000),
      })
    )
  );
});

test("Rejects orphaned transaction when cooperative does not exist", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_orphan")
      .set(sampleTransaction(ALICE_UID, "nonexistent_coop"))
  );
});

test("Cross-user isolation: Bob cannot read or mutate Alice data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("cooperatives")
      .doc("coop_alice")
      .set(sampleCooperative(ALICE_UID));
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_alice")
      .set(sampleTransaction(ALICE_UID, "coop_alice"));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("cooperatives").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cooperatives")
      .doc("coop_alice")
      .update({ name: "Hijacked", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_alice")
      .delete()
  );
});

test("Owner can edit transaction fields, sync cooperativeName, and store 120-char address", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const coopRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("cooperatives")
    .doc("coop_personal");
  const txRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions")
    .doc("tx_edit_01");

  const longAddress =
    "Jl. Jenderal Ahmad Yani No. 124, RT 03/RW 05, Kelurahan Kertosari, Kecamatan Temanggung, Jawa Tengah 56217 - Gedung Baru";
  const batch = aliceDb.batch();
  batch.set(
    coopRef,
    sampleCooperative(ALICE_UID, {
      branchOrLocation: longAddress,
      simpananPokok: 0,
      simpananWajib: 0,
      tabunganSukarela: 500000,
      totalBalance: 500000,
    })
  );
  batch.set(txRef, sampleTransaction(ALICE_UID, "coop_personal", { amount: 500000, runningBalance: 500000 }));
  await assertSucceeds(batch.commit());

  await assertSucceeds(
    txRef.update({
      description: "Koreksi nominal setoran",
      direction: "DEBET",
      sandiCode: "TRK",
      amount: 150000,
      runningBalance: 0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    txRef.update({
      cooperativeName: "Bank BRI Unit Kota",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

