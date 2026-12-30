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

function validCharityDonationPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    organizationName: "台灣世界展望會",
    kind: "RECURRING",
    frequency: "MONTHLY",
    amount: 700,
    startDate: "2026-01-15",
    deductionDay: 15,
    paymentMethod: "CREDIT_CARD",
    bankName: "玉山銀行",
    status: "ACTIVE",
    pausedSince: "",
    amountHistoryJson: "[]",
    pauseIntervalsJson: "[]",
    reminderEnabled: true,
    notes: "資助兒童計畫",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Owner can CRUD charityDonations with pause/resume and amount adjustments while blocking unauth, invalid payloads, and cross-user access", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charityCol = aliceDb.collection("users").doc(ALICE_UID).collection("charityDonations");

  // Unauthenticated read/write denied
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("charityDonations").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("charityDonations")
      .doc("charity_unauth")
      .set(validCharityDonationPayload(ALICE_UID))
  );

  // Empty list query succeeds
  await assertSucceeds(charityCol.get());

  // Valid recurring donation create matching Kotlin FirestoreCharityDonation payload
  await assertSucceeds(
    charityCol.doc("charity_1").set(validCharityDonationPayload(ALICE_UID))
  );

  // Valid one-time donation create with empty bankName
  await assertSucceeds(
    charityCol.doc("charity_once").set(
      validCharityDonationPayload(ALICE_UID, {
        organizationName: "家扶基金會",
        kind: "ONE_TIME",
        frequency: "ONE_TIME",
        amount: 3000,
        paymentMethod: "OTHER",
        bankName: "",
        status: "COMPLETED",
        reminderEnabled: false,
      })
    )
  );

  // Pause recurring donation
  await assertSucceeds(
    charityCol.doc("charity_1").update({
      status: "PAUSED",
      pausedSince: "2026-06-01",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Resume recurring donation clearing pausedSince to "" and recording pauseIntervalsJson
  await assertSucceeds(
    charityCol.doc("charity_1").update({
      status: "ACTIVE",
      pausedSince: "",
      pauseIntervalsJson: JSON.stringify([
        { pausedFrom: "2026-06-01", resumedAt: "2026-08-01" },
      ]),
      amount: 1000,
      amountHistoryJson: JSON.stringify([
        { effectiveYearMonth: "2026-01", amount: 700, note: "" },
        { effectiveYearMonth: "2026-08", amount: 1000, note: "加碼行善" },
      ]),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid payloads: id leak, ghost field, amount <= 0, invalid enums, blank org, deductionDay bounds, missing pausedSince
  await assertFails(
    charityCol.doc("charity_id").set(validCharityDonationPayload(ALICE_UID, { id: "charity_id" }))
  );
  await assertFails(
    charityCol.doc("charity_ghost").set(validCharityDonationPayload(ALICE_UID, { ghost: true }))
  );
  await assertFails(
    charityCol.doc("charity_zero").set(validCharityDonationPayload(ALICE_UID, { amount: 0 }))
  );
  await assertFails(
    charityCol.doc("charity_bad_kind").set(validCharityDonationPayload(ALICE_UID, { kind: "WEEKLY" }))
  );
  await assertFails(
    charityCol.doc("charity_bad_freq").set(validCharityDonationPayload(ALICE_UID, { frequency: "BIWEEKLY" }))
  );
  await assertFails(
    charityCol.doc("charity_bad_pm").set(validCharityDonationPayload(ALICE_UID, { paymentMethod: "CRYPTO" }))
  );
  await assertFails(
    charityCol.doc("charity_bad_status").set(validCharityDonationPayload(ALICE_UID, { status: "DELETED" }))
  );
  await assertFails(
    charityCol.doc("charity_blank_org").set(validCharityDonationPayload(ALICE_UID, { organizationName: "" }))
  );
  await assertFails(
    charityCol.doc("charity_bad_day").set(validCharityDonationPayload(ALICE_UID, { deductionDay: 32 }))
  );
  const missingPaused = validCharityDonationPayload(ALICE_UID);
  delete missingPaused.pausedSince;
  await assertFails(charityCol.doc("charity_missing_paused").set(missingPaused));

  // Reject immutable userId / createdAt tampering on update
  await assertFails(
    charityCol.doc("charity_1").update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    charityCol.doc("charity_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Cross-user isolation blocks Bob
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("charityDonations").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("charityDonations").doc("charity_1").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("charityDonations")
      .doc("charity_1")
      .update({ amount: 1, updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("charityDonations").doc("charity_1").delete()
  );

  // Owner read & delete succeed
  await assertSucceeds(charityCol.get());
  await assertSucceeds(charityCol.doc("charity_1").delete());
  await assertSucceeds(charityCol.doc("charity_once").delete());
});

function validIncomeRecordPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    title: "本業月薪",
    category: "SALARY",
    kind: "FIXED_MONTHLY",
    amount: 65000,
    receivedDate: "2026-12-05",
    active: true,
    notes: "每月 5 號入帳",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Owner can CRUD incomeRecords with custom categories and bonus kinds while blocking unauth, invalid payloads, and cross-user access", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const incomeCol = aliceDb.collection("users").doc(ALICE_UID).collection("incomeRecords");

  // Unauthenticated access denied
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("incomeRecords").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("incomeRecords")
      .doc("inc_unauth")
      .set(validIncomeRecordPayload(ALICE_UID))
  );

  // Empty list query succeeds
  await assertSucceeds(incomeCol.get());

  // Valid fixed monthly salary create
  await assertSucceeds(
    incomeCol.doc("inc_salary").set(validIncomeRecordPayload(ALICE_UID))
  );

  // Valid one-time bonus with custom category
  await assertSucceeds(
    incomeCol.doc("inc_bonus").set(
      validIncomeRecordPayload(ALICE_UID, {
        title: "週末外送打工",
        category: "外送兼職",
        kind: "ONE_TIME_BONUS",
        amount: 8500,
        receivedDate: "2026-12-12",
        active: true,
        notes: "連假加給",
      })
    )
  );

  // Partial update toggling active state and renaming custom category
  await assertSucceeds(
    incomeCol.doc("inc_salary").update({
      active: false,
      amount: 70000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    incomeCol.doc("inc_bonus").update({
      category: "接案設計",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Reject invalid payloads: id leak, ghost field, amount <= 0, amount > max, invalid kind, blank title, empty/too-long category, non-bool active, future timestamp
  await assertFails(
    incomeCol.doc("inc_id").set(validIncomeRecordPayload(ALICE_UID, { id: "inc_id" }))
  );
  await assertFails(
    incomeCol.doc("inc_ghost").set(validIncomeRecordPayload(ALICE_UID, { isActive: true }))
  );
  await assertFails(
    incomeCol.doc("inc_zero").set(validIncomeRecordPayload(ALICE_UID, { amount: 0 }))
  );
  await assertFails(
    incomeCol.doc("inc_overflow").set(validIncomeRecordPayload(ALICE_UID, { amount: 100000001 }))
  );
  await assertFails(
    incomeCol.doc("inc_bad_kind").set(validIncomeRecordPayload(ALICE_UID, { kind: "WEEKLY" }))
  );
  await assertFails(
    incomeCol.doc("inc_blank_title").set(validIncomeRecordPayload(ALICE_UID, { title: "" }))
  );
  await assertFails(
    incomeCol.doc("inc_empty_cat").set(validIncomeRecordPayload(ALICE_UID, { category: "" }))
  );
  await assertFails(
    incomeCol.doc("inc_long_cat").set(validIncomeRecordPayload(ALICE_UID, { category: "x".repeat(41) }))
  );
  await assertFails(
    incomeCol.doc("inc_bad_active").set(validIncomeRecordPayload(ALICE_UID, { active: "yes" }))
  );
  await assertFails(
    incomeCol.doc("inc_future").set(
      validIncomeRecordPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Reject immutable userId / createdAt tampering on update
  await assertFails(
    incomeCol.doc("inc_salary").update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    incomeCol.doc("inc_salary").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Cross-user isolation blocks Bob
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("incomeRecords").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("incomeRecords").doc("inc_salary").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("incomeRecords")
      .doc("inc_salary")
      .update({ amount: 1, updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("incomeRecords").doc("inc_salary").delete()
  );

  // Owner read & delete succeed
  await assertSucceeds(incomeCol.get());
  await assertSucceeds(incomeCol.doc("inc_salary").delete());
  await assertSucceeds(incomeCol.doc("inc_bonus").delete());
});

function validDailyExpensePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    title: "拿鐵咖啡",
    amount: 145,
    category: "FOOD",
    paymentMethod: "MOBILE_PAY",
    bankName: "",
    expenseDate: "2026-12-18",
    notes: "提神小確幸",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validRecurringExpensePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    title: "溫馨小窩房租",
    amount: 16500,
    category: "HOUSING_BILLS",
    paymentMethod: "BANK_TRANSFER",
    bankName: "",
    dayOfMonth: 5,
    startDate: "2026-01-05",
    active: true,
    notes: "每月 5 號轉帳",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Owner can CRUD dailyExpenses and recurringExpenses while blocking unauth, invalid payloads, and cross-user access", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const dailyCol = aliceDb.collection("users").doc(ALICE_UID).collection("dailyExpenses");
  const recCol = aliceDb.collection("users").doc(ALICE_UID).collection("recurringExpenses");

  // Unauthenticated denied
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("dailyExpenses").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("recurringExpenses").get()
  );

  // Valid creates (cash/mobile pay + credit card with bank + auto-generated recurring fields)
  await assertSucceeds(dailyCol.get());
  await assertSucceeds(dailyCol.doc("dexp_1").set(validDailyExpensePayload(ALICE_UID)));
  await assertSucceeds(
    dailyCol.doc("dexp_cc").set(
      validDailyExpensePayload(ALICE_UID, {
        title: "超市採買",
        category: "毛孩補給",
        paymentMethod: "CREDIT_CARD",
        bankName: "玉山銀行",
        recurringTemplateId: "drec_1",
        generatedCycle: "2026-12",
      })
    )
  );
  await assertSucceeds(
    dailyCol.doc("dexp_rebate").set(
      validDailyExpensePayload(ALICE_UID, {
        title: "ＴＳ＊臺北大眾捷運TAIPEI",
        amount: -96,
        paymentMethod: "CREDIT_CARD",
        bankName: "台新銀行",
        billingCycle: "2026-12",
      })
    )
  );
  await assertSucceeds(recCol.doc("drec_1").set(validRecurringExpensePayload(ALICE_UID)));

  // Valid partial updates
  await assertSucceeds(
    dailyCol.doc("dexp_1").update({
      amount: 160,
      category: "下午茶",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    recCol.doc("drec_1").update({
      lastGeneratedCycle: "2026-12",
      active: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid payloads
  await assertFails(
    dailyCol.doc("dexp_id").set(validDailyExpensePayload(ALICE_UID, { id: "dexp_id" }))
  );
  await assertFails(
    dailyCol.doc("dexp_ghost").set(validDailyExpensePayload(ALICE_UID, { extra: true }))
  );
  await assertFails(
    dailyCol.doc("dexp_bad_pm").set(validDailyExpensePayload(ALICE_UID, { paymentMethod: "BITCOIN" }))
  );
  await assertFails(
    dailyCol.doc("dexp_zero").set(validDailyExpensePayload(ALICE_UID, { amount: 0 }))
  );
  await assertFails(
    dailyCol.doc("dexp_too_neg").set(validDailyExpensePayload(ALICE_UID, { amount: -100000001 }))
  );
  await assertFails(
    recCol.doc("drec_bad_day").set(validRecurringExpensePayload(ALICE_UID, { dayOfMonth: 32 }))
  );
  await assertFails(
    recCol.doc("drec_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Cross-user isolation
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("dailyExpenses").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("recurringExpenses").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("dailyExpenses").doc("dexp_1").delete()
  );

  // Owner deletes succeed
  await assertSucceeds(dailyCol.doc("dexp_1").delete());
  await assertSucceeds(dailyCol.doc("dexp_cc").delete());
  await assertSucceeds(recCol.doc("drec_1").delete());
});

function validBookkeepingAccountPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    name: "國泰活存",
    type: "BANK",
    initialBalance: 50000,
    linkedBankName: "國泰世華",
    includeInNetWorth: true,
    active: true,
    sortOrder: 1,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validAccountTransferPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    fromAccountId: "acc_default_bank",
    toAccountId: "acc_default_credit",
    amount: 12000,
    fee: 15,
    transferDate: "2026-12-20",
    tagsJson: JSON.stringify(["繳卡費"]),
    notes: "十二月帳單繳費",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Owner can CRUD bookkeepingAccounts, accountTransfers, and extended dailyExpense/incomeRecord fields with strict validation", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const acctCol = aliceDb.collection("users").doc(ALICE_UID).collection("bookkeepingAccounts");
  const xferCol = aliceDb.collection("users").doc(ALICE_UID).collection("accountTransfers");
  const dailyCol = aliceDb.collection("users").doc(ALICE_UID).collection("dailyExpenses");
  const incomeCol = aliceDb.collection("users").doc(ALICE_UID).collection("incomeRecords");

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("bookkeepingAccounts").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("accountTransfers").get()
  );

  await assertSucceeds(acctCol.get());
  await assertSucceeds(acctCol.doc("acc_bank_1").set(validBookkeepingAccountPayload(ALICE_UID)));
  await assertSucceeds(
    acctCol.doc("acc_bank_1").update({
      initialBalance: 65000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    acctCol.doc("acc_bad_type").set(validBookkeepingAccountPayload(ALICE_UID, { type: "CRYPTO" }))
  );
  await assertFails(
    acctCol.doc("acc_blank_name").set(validBookkeepingAccountPayload(ALICE_UID, { name: "" }))
  );
  await assertFails(
    acctCol.doc("acc_ghost").set(validBookkeepingAccountPayload(ALICE_UID, { secret: true }))
  );

  await assertSucceeds(xferCol.get());
  await assertSucceeds(xferCol.doc("xfer_1").set(validAccountTransferPayload(ALICE_UID)));
  await assertSucceeds(
    xferCol.doc("xfer_1").update({
      fee: 0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    xferCol.doc("xfer_same").set(
      validAccountTransferPayload(ALICE_UID, {
        fromAccountId: "acc_default_bank",
        toAccountId: "acc_default_bank",
      })
    )
  );
  await assertFails(
    xferCol.doc("xfer_neg_fee").set(validAccountTransferPayload(ALICE_UID, { fee: -5 }))
  );
  await assertFails(
    xferCol.doc("xfer_zero").set(validAccountTransferPayload(ALICE_UID, { amount: 0 }))
  );

  await assertSucceeds(
    dailyCol.doc("dexp_v9").set(
      validDailyExpensePayload(ALICE_UID, {
        accountId: "acc_bank_1",
        subcategory: "早午餐",
        tagsJson: JSON.stringify(["京都旅遊"]),
        invoiceNumber: "AB12345678",
        cardBillSettled: true,
      })
    )
  );
  await assertSucceeds(
    dailyCol.doc("dexp_v14_ext").set(
      validDailyExpensePayload(ALICE_UID, {
        paymentMethod: "BANK_TRANSFER",
        bankName: "玉山銀行",
        accountId: "acc_bank_1",
        transferFee: 15,
        counterpartyName: "房東",
        counterpartyBank: "台新銀行",
      })
    )
  );
  await assertFails(
    dailyCol.doc("dexp_v14_bad_fee_pm").set(
      validDailyExpensePayload(ALICE_UID, {
        paymentMethod: "CASH",
        transferFee: 15,
      })
    )
  );
  await assertFails(
    dailyCol.doc("dexp_v14_bad_fee_neg").set(
      validDailyExpensePayload(ALICE_UID, {
        paymentMethod: "BANK_TRANSFER",
        amount: -500,
        transferFee: 15,
      })
    )
  );
  await assertFails(
    dailyCol.doc("dexp_v10_bad_settled").set(
      validDailyExpensePayload(ALICE_UID, {
        cardBillSettled: "yes",
      })
    )
  );
  await assertSucceeds(
    incomeCol.doc("inc_v9").set(
      validIncomeRecordPayload(ALICE_UID, {
        accountId: "acc_bank_1",
        counterpartyName: "王小明",
        counterpartyBank: "國泰世華",
      })
    )
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("bookkeepingAccounts").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("accountTransfers").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("accountTransfers").doc("xfer_1").delete()
  );

  await assertSucceeds(acctCol.doc("acc_bank_1").delete());
  await assertSucceeds(xferCol.doc("xfer_1").delete());
  await assertSucceeds(dailyCol.doc("dexp_v9").delete());
  await assertSucceeds(incomeCol.doc("inc_v9").delete());
});

test("aiInteractionLogs allows targetRecordType DAILY_EXPENSE", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const logRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("aiInteractionLogs")
    .doc("log_daily_expense_1");

  await assertSucceeds(
    logRef.set({
      userId: ALICE_UID,
      type: "FOLLOW_UP_CHIP_TAPPED",
      triggerType: "DAILY_BUDGET_WARNING",
      targetRecordType: "DAILY_EXPENSE",
      targetRecordId: "dexp_1",
      questionKey: "daily_budget_check",
      selectedOptionKey: "open_daily",
      selectedOptionLabel: "查看日常支出",
      contextMetricsJson: "{}",
      createdAt: now,
    })
  );
  await assertSucceeds(logRef.delete());
});

function validStatementImportRulePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    merchantKey: "pchome24h",
    sampleMerchantName: "PChome 24h購物 01/12期",
    bankKey: "國泰世華",
    sourceLineKind: "INSTALLMENT",
    signatureTotalPeriods: 12,
    signatureAmountPerPeriod: 3000,
    targetDestination: "INSTALLMENT",
    preferredDecision: "UPDATE_EXISTING",
    hasExplicitExistingDecision: true,
    customTitle: "iPhone 16 Pro",
    dailyCategory: "SHOPPING",
    subcategory: "",
    tagsJson: "[]",
    installmentCategory: "ELECTRONICS",
    charityKind: "RECURRING",
    charityFrequency: "MONTHLY",
    charityPaymentMethod: "CREDIT_CARD",
    linkedRecordType: "INSTALLMENT",
    linkedRecordId: "inst_iphone_12",
    hitCount: 2,
    lastUsedAt: Date.now() - 5000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Owner can CRUD statementImportRules while blocking unauth, invalid payloads, and cross-user access", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const rulesCol = aliceDb.collection("users").doc(ALICE_UID).collection("statementImportRules");

  // Unauthenticated denied
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("statementImportRules").get()
  );

  // Empty list + create with installment signature and minimal daily rule (optional fields omitted)
  await assertSucceeds(rulesCol.get());
  await assertSucceeds(rulesCol.doc("rule_inst_1").set(validStatementImportRulePayload(ALICE_UID)));

  const minimalDailyRule = validStatementImportRulePayload(ALICE_UID, {
    merchantKey: "starbucks",
    sampleMerchantName: "STARBUCKS TAIPEI",
    sourceLineKind: "SINGLE",
    targetDestination: "DAILY_EXPENSE",
    preferredDecision: "ADD_NEW",
    hasExplicitExistingDecision: false,
    dailyCategory: "FOOD",
    subcategory: "咖啡飲品",
    tagsJson: JSON.stringify(["上班日"]),
    linkedRecordType: "NONE",
    hitCount: 1,
  });
  delete minimalDailyRule.signatureTotalPeriods;
  delete minimalDailyRule.signatureAmountPerPeriod;
  delete minimalDailyRule.linkedRecordId;
  await assertSucceeds(rulesCol.doc("rule_daily_1").set(minimalDailyRule));

  // Valid update (increment hitCount, change customTitle, keep immutable userId/createdAt)
  await assertSucceeds(
    rulesCol.doc("rule_inst_1").update({
      customTitle: "iPhone 16 Pro Max",
      hitCount: 3,
      lastUsedAt: Date.now() - 1000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid payloads (id in body, unknown field, invalid enum, zero hitCount, immutable createdAt mutation)
  await assertFails(
    rulesCol.doc("rule_with_id").set(validStatementImportRulePayload(ALICE_UID, { id: "rule_with_id" }))
  );
  await assertFails(
    rulesCol.doc("rule_ghost").set(validStatementImportRulePayload(ALICE_UID, { extraFlag: true }))
  );
  await assertFails(
    rulesCol.doc("rule_bad_dest").set(validStatementImportRulePayload(ALICE_UID, { targetDestination: "CRYPTO" }))
  );
  await assertFails(
    rulesCol.doc("rule_bad_periods").set(validStatementImportRulePayload(ALICE_UID, { signatureTotalPeriods: 1 }))
  );
  await assertFails(
    rulesCol.doc("rule_zero_hits").set(validStatementImportRulePayload(ALICE_UID, { hitCount: 0 }))
  );
  await assertFails(
    rulesCol.doc("rule_inst_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Cross-user isolation
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("statementImportRules").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("statementImportRules").doc("rule_inst_1").delete()
  );

  // Owner delete succeeds
  await assertSucceeds(rulesCol.doc("rule_inst_1").delete());
  await assertSucceeds(rulesCol.doc("rule_daily_1").delete());
});




