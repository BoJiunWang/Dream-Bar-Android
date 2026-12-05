const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validInstallmentPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    itemName: "MacBook Pro 14",
    bankName: "玉山銀行",
    totalAmount: 59900,
    totalPeriods: 12,
    remainingPeriods: 8,
    amountPerPeriod: 4992,
    billingDay: 15,
    purchaseDate: "2026-08-10",
    category: "ELECTRONICS",
    notes: "零利率分期",
    reminderEnabled: true,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validBankPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    bankName: "玉山銀行",
    statementClosingDay: 12,
    paymentDueDay: 27,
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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("installments").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("installments")
      .doc("inst_1")
      .set(validInstallmentPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("bankSettings").get()
  );
});

test("Owner can create, list, partial update, and delete installments", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("installments");

  // Empty list query succeeds (no resource.data reference in allow list)
  await assertSucceeds(col.get());

  // Valid create matching Kotlin payload (no id field)
  await assertSucceeds(col.doc("inst_1").set(validInstallmentPayload(ALICE_UID)));

  // Valid partial update preserving createdAt
  await assertSucceeds(
    col.doc("inst_1").update({
      remainingPeriods: 7,
      lastAutoSettledCycle: "2026-12",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // List succeeds
  await assertSucceeds(col.get());

  // Delete succeeds
  await assertSucceeds(col.doc("inst_1").delete());
});

test("Installment validation rejects ghost fields, id field, invalid bounds, and immutable mutation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("installments");

  // Reject @DocumentId "id" key inside payload
  await assertFails(
    col.doc("inst_id_leak").set(validInstallmentPayload(ALICE_UID, { id: "inst_id_leak" }))
  );

  // Reject ghost field
  await assertFails(
    col.doc("inst_ghost").set(validInstallmentPayload(ALICE_UID, { isAdmin: true }))
  );

  // Reject remainingPeriods > totalPeriods
  await assertFails(
    col.doc("inst_bad_period").set(validInstallmentPayload(ALICE_UID, { remainingPeriods: 15 }))
  );

  // Reject invalid billingDay
  await assertFails(
    col.doc("inst_bad_day").set(validInstallmentPayload(ALICE_UID, { billingDay: 35 }))
  );

  // Reject future timestamp
  await assertFails(
    col.doc("inst_future").set(
      validInstallmentPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Accept user-defined custom category (1..40 chars)
  await assertSucceeds(
    col.doc("inst_custom_cat").set(validInstallmentPayload(ALICE_UID, { category: "寵物用品" }))
  );
  await assertSucceeds(
    col.doc("inst_custom_cat").update({
      category: "Car Maintenance",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject empty or overly long category (>40 chars)
  await assertFails(
    col.doc("inst_empty_cat").set(validInstallmentPayload(ALICE_UID, { category: "" }))
  );
  await assertFails(
    col.doc("inst_long_cat").set(validInstallmentPayload(ALICE_UID, { category: "a".repeat(41) }))
  );

  // Reject createdAt mutation on update
  await assertSucceeds(col.doc("inst_immut").set(validInstallmentPayload(ALICE_UID)));
  await assertFails(
    col.doc("inst_immut").update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation blocks Bob from accessing Alice's installments and bank settings", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("installments")
      .doc("inst_a")
      .set(validInstallmentPayload(ALICE_UID));
    await adminDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("bankSettings")
      .doc("bank_a")
      .set(validBankPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("installments").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("installments").doc("inst_a").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("installments")
      .doc("inst_a")
      .update({ remainingPeriods: 0, updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("bankSettings").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("bankSettings")
      .doc("bank_b")
      .set(validBankPayload(ALICE_UID))
  );
});

test("Owner can CRUD bankSettings and profile while enforcing day bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bankCol = aliceDb.collection("users").doc(ALICE_UID).collection("bankSettings");

  await assertSucceeds(bankCol.get());
  await assertSucceeds(bankCol.doc("bank_1").set(validBankPayload(ALICE_UID)));
  await assertSucceeds(
    bankCol.doc("bank_1").update({
      paymentDueDay: 25,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bankCol.doc("bank_bad").set(validBankPayload(ALICE_UID, { statementClosingDay: 0 }))
  );
  await assertSucceeds(bankCol.doc("bank_1").delete());

  const userDoc = aliceDb.collection("users").doc(ALICE_UID);
  const now = new Date(Date.now() - 5000);
  await assertSucceeds(
    userDoc.set({
      userId: ALICE_UID,
      globalReminderEnabled: true,
      themeMode: "SYSTEM",
      languageTag: "zh-TW",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("users").get());
});
