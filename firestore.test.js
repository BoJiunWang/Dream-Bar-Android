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

function validMortgagePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    loanName: "夢想城堡一號（新青安）",
    bankName: "臺灣銀行",
    principalAmount: 10000000,
    totalMonths: 480,
    gracePeriodMonths: 60,
    repaymentMethod: "EQUAL_TOTAL_PAYMENT",
    startDate: "2026-01-15",
    paymentDay: 15,
    initialAnnualRate: 1.775,
    rateSegmentsJson: "[]",
    prepaymentsJson: "[]",
    paymentOverridesJson: "[]",
    bankActualMonthlyPayment: 0,
    notes: "40年期築巢計畫",
    reminderEnabled: true,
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

test("Owner can CRUD 40-year mortgages while enforcing bounds and cross-user isolation", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("mortgages").get()
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const mortgageCol = aliceDb.collection("users").doc(ALICE_UID).collection("mortgages");

  await assertSucceeds(mortgageCol.get());
  await assertSucceeds(mortgageCol.doc("mort_1").set(validMortgagePayload(ALICE_UID)));

  // Partial update adding bankActualMonthlyPayment & rate segments preserving createdAt
  await assertSucceeds(
    mortgageCol.doc("mort_1").update({
      bankActualMonthlyPayment: 31250,
      rateSegmentsJson: JSON.stringify([
        { id: "r1", effectiveFromPeriod: 37, annualRatePercent: 2.275, label: "第4年起回復機動" },
      ]),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject > 480 months (> 40 years)
  await assertFails(
    mortgageCol.doc("mort_too_long").set(validMortgagePayload(ALICE_UID, { totalMonths: 481 }))
  );

  // Reject gracePeriodMonths >= totalMonths
  await assertFails(
    mortgageCol
      .doc("mort_bad_grace")
      .set(validMortgagePayload(ALICE_UID, { totalMonths: 36, gracePeriodMonths: 36 }))
  );

  // Reject invalid repaymentMethod
  await assertFails(
    mortgageCol
      .doc("mort_bad_method")
      .set(validMortgagePayload(ALICE_UID, { repaymentMethod: "BALLOON" }))
  );

  // Reject id leak & ghost fields
  await assertFails(
    mortgageCol.doc("mort_id").set(validMortgagePayload(ALICE_UID, { id: "mort_id" }))
  );
  await assertFails(
    mortgageCol.doc("mort_ghost").set(validMortgagePayload(ALICE_UID, { hack: 1 }))
  );

  // Reject cross-user access by Bob
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("mortgages").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("mortgages")
      .doc("mort_1")
      .update({ loanName: "Stolen", updatedAt: new Date(Date.now() - 1000) })
  );

  await assertSucceeds(mortgageCol.doc("mort_1").delete());
});

test("Optional Phase 3 fields on installments and mortgages validate properly", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const instCol = aliceDb.collection("users").doc(ALICE_UID).collection("installments");
  const mortCol = aliceDb.collection("users").doc(ALICE_UID).collection("mortgages");

  await assertSucceeds(
    instCol.doc("inst_zero_apr").set(
      validInstallmentPayload(ALICE_UID, {
        trueZeroAprConfirmed: true,
        handlingFeeAmount: 0,
      })
    )
  );
  await assertSucceeds(
    instCol.doc("inst_zero_apr").update({
      trueZeroAprConfirmed: false,
      handlingFeeAmount: 1200,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    instCol.doc("inst_bad_fee").set(
      validInstallmentPayload(ALICE_UID, { handlingFeeAmount: -50 })
    )
  );

  await assertSucceeds(
    mortCol.doc("mort_lock").set(
      validMortgagePayload(ALICE_UID, {
        lockInPeriodMonths: 36,
        earlyPrepaymentPenaltyRate: 1.0,
        lockInConfirmed: true,
      })
    )
  );
  await assertFails(
    mortCol.doc("mort_bad_penalty").set(
      validMortgagePayload(ALICE_UID, { earlyPrepaymentPenaltyRate: 15.0 })
    )
  );
});

test("Owner can CRUD AI interaction logs & coach profile and reset them, while blocking cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const logsCol = aliceDb.collection("users").doc(ALICE_UID).collection("aiInteractionLogs");
  const profileDoc = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("aiCoachProfile")
    .doc("default");
  const now = new Date(Date.now() - 5000);

  // Create immutable AI interaction log
  await assertSucceeds(
    logsCol.doc("log_1").set({
      userId: ALICE_UID,
      type: "MICRO_DECISION",
      triggerType: "INSTALLMENT_GRADUATING_SOON",
      targetRecordType: "INSTALLMENT",
      targetRecordId: "inst_1",
      questionKey: "freed_cashflow_choice",
      selectedOptionKey: "emergency_fund",
      selectedOptionLabel: "先存緊急預備金",
      contextMetricsJson: "{\"freedMonthly\":4992}",
      createdAt: now,
    })
  );

  // Log updates are forbidden (immutable append-only history)
  await assertFails(logsCol.doc("log_1").update({ selectedOptionKey: "tampered" }));

  // Create & update distilled coach profile
  await assertSucceeds(
    profileDoc.set({
      userId: ALICE_UID,
      totalInteractions: 1,
      preferEmergencyFundCount: 1,
      preferPrepayMortgageCount: 0,
      preferClearInstallmentCount: 0,
      preferTreatSelfCount: 0,
      preferShortenTermCount: 0,
      preferReducePaymentCount: 0,
      preferredVoiceStyle: "SHARP_REALIST",
      recentDecisionBulletsJson: JSON.stringify(["優先存預備金"]),
      learningVersion: 1,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    profileDoc.update({
      totalInteractions: 2,
      preferPrepayMortgageCount: 1,
      learningVersion: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid voice style
  await assertFails(
    profileDoc.update({
      preferredVoiceStyle: "UNKNOWN_STYLE",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user isolation
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("aiInteractionLogs").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("aiCoachProfile").doc("default").get()
  );

  // Reset AI learning deletes logs and profile cleanly
  await assertSucceeds(logsCol.doc("log_1").delete());
  await assertSucceeds(profileDoc.delete());
});
