const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_rotacarga_123";
const BOB_UID = "bob_rotacarga_456";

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

const CREATOR_UID = "creator_admin_001";
const CREATOR_EMAIL = "adevairn576@gmail.com";

function validUserPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    fullName: "Carlos Eduardo",
    email: "carlos@rotacarga.com.br",
    role: "DRIVER",
    companyOrVehicleName: "Volvo FH 540 • Placa RCG-4A21",
    documentId: "ANTT-8841209 / CNH E",
    preferredCorridor: "São Paulo ↔ Curitiba ↔ Porto Alegre",
    subscriptionPlanId: "FREE_TRIAL",
    subscriptionStatus: "TRIAL",
    twoFactorEnabled: true,
    totpSecret: "RCARGATOTPSECRET",
    backupCode: "RC-1234-5678",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validTruckPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    plate: "RCG-4A21",
    model: "Volvo FH 540 6x4",
    driverName: "Carlos Eduardo",
    currentCity: "Curitiba - PR",
    destinationCity: "Aguardando Carga",
    lat: -25.4284,
    lng: -49.2733,
    speedKmh: 0,
    fuelLevelPct: 78,
    fuelEfficiencyKmL: 2.7,
    capacityTons: 32.0,
    usedCapacityTons: 0.0,
    odometerKm: 184220,
    status: "AVAILABLE_EMPTY",
    aiOptimized: false,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validLoadPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    title: "Retorno Industrial Automotivo",
    clientCompany: "Bosch & Cia Logística",
    originCity: "Curitiba - PR",
    destinationCity: "São Bernardo do Campo - SP",
    originLat: -25.4284,
    originLng: -49.2733,
    distanceKm: 408,
    weightTons: 24.5,
    freightValueBrl: 7850.0,
    cargoType: "Autopeças Paletizadas",
    aiMatchScore: 97,
    status: "OPEN",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validHistoryPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    truckPlate: "BRC-9K14",
    driverName: "Roberto Almeida",
    originCity: "São Paulo - SP",
    destinationCity: "Curitiba - PR",
    distanceKm: 412,
    durationHours: 6.2,
    fuelUsedLiters: 132.0,
    fuelSavedLiters: 21.4,
    fuelCostSavedBrl: 132.25,
    revenueBrl: 7950.0,
    optimizedByAi: true,
    waypointsSummary: "Régis Bittencourt • Parada Registro km 190",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validLeadPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    targetType: "COMPANY",
    companyName: "AgroNorte Grãos S.A.",
    sector: "Agronegócio",
    contactName: "Fernanda Tavares",
    fleetOrTruckInfo: "Demanda ~18 carretas/mês",
    corridor: "GO ↔ MT ↔ SP",
    estimatedMonthlyBrl: 48500.0,
    aiPriorityScore: 95,
    stage: "PROSPECTING",
    lastPitchSummary: "Prospect adicionado para prospecção automática.",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validSubscriptionPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    subscriberName: "Carlos Eduardo",
    subscriberEmail: "carlos@rotacarga.com.br",
    subscriberRole: "DRIVER",
    planId: "DRIVER_PRO",
    planName: "Motorista Pro",
    monthlyPriceBrl: 79.9,
    creatorSharePct: 100.0,
    status: "ACTIVE",
    billingCycle: "MONTHLY",
    autoRenew: true,
    paymentMethodSummary: "PIX Recorrente / Cartão",
    nextBillingDateLabel: "28/12/2026",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validNegotiationPayload(creatorUid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    creatorUid,
    companyUserId: creatorUid,
    driverUserId: "OPEN_MARKET",
    participantUids: [creatorUid],
    openMarketplace: true,
    loadTitle: "Autopeças Paletizadas SP",
    cargoType: "Carga Geral Paletizada",
    originCity: "Curitiba - PR",
    destinationCity: "São Paulo - SP",
    distanceKm: 408,
    weightTons: 22.0,
    companyName: "TransLog Sul Ltda",
    driverName: "Aguardando motorista",
    truckPlate: "A definir",
    pickupWindow: "Amanhã • 08:00 às 10:00",
    deliveryDeadline: "48h após coleta",
    loadingToleranceHours: 2,
    proposedFreightBrl: 7850.0,
    advancePaymentPct: 50,
    paymentTerms: "50% coleta + 50% entrega",
    tollIncluded: true,
    tollValueBrl: 420.0,
    unloadingFeeBrl: 350.0,
    detentionHourlyRateBrl: 85.0,
    insuranceAndTaxPct: 4.5,
    lastProposerUid: creatorUid,
    lastProposerRole: "COMPANY",
    roundCount: 1,
    status: "OPEN_OFFER",
    agreedByCompany: true,
    agreedByDriver: false,
    lastNotes: "Proposta inicial aberta para negociação direta.",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validProposalPayload(proposerUid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    proposerUid,
    proposerName: "Carlos Eduardo",
    proposerRole: "COMPANY",
    roundNumber: 1,
    pickupWindow: "Amanhã • 08:00 às 10:00",
    deliveryDeadline: "48h após coleta",
    loadingToleranceHours: 2,
    proposedFreightBrl: 7850.0,
    advancePaymentPct: 50,
    paymentTerms: "50% coleta + 50% entrega",
    tollIncluded: true,
    tollValueBrl: 420.0,
    unloadingFeeBrl: 350.0,
    detentionHourlyRateBrl: 85.0,
    insuranceAndTaxPct: 4.5,
    notes: "Proposta inicial aberta para negociação direta.",
    createdAt: ts,
    ...overrides,
  };
}

function validAlertPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    title: "2 Caminhões Sem Carga Detectados",
    message: "RCG-4A21 está ocioso em Curitiba.",
    severity: "URGENT",
    read: false,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

test("Unauthenticated users cannot read, list, or write any collection or user document", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("trucks").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("trucks")
      .doc("truck_1")
      .set(validTruckPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("loads").get()
  );
});

test("Cross-user isolation: Alice cannot read, list, create, update, or delete Bob's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set(validUserPayload(BOB_UID));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("trucks")
      .doc("bob_truck")
      .set(validTruckPayload(BOB_UID));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("alerts")
      .doc("bob_alert")
      .set(validAlertPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertFails(aliceDb.collection("users").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      fullName: "Hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("trucks").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("trucks")
      .doc("bob_truck")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("trucks")
      .doc("bob_truck")
      .delete()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("alerts")
      .doc("bob_alert")
      .update({ read: true, updatedAt: new Date(Date.now() - 1000) })
  );
});

test("User profile create, partial update, immutable guards, and role validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(profileRef.set(validUserPayload(ALICE_UID)));
  await assertSucceeds(profileRef.get());

  // Valid partial update (mirrors FleetRepository.updateProfile)
  await assertSucceeds(
    profileRef.update({
      fullName: "Carlos E. Silva",
      role: "COMPANY",
      companyOrVehicleName: "TransLog Sul Ltda",
      documentId: "CNPJ 18.422.901/0001-44",
      preferredCorridor: "Sul ↔ Sudeste",
      twoFactorEnabled: false,
      avatarUri: "content://media/picker/123",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject modifying immutable userId or totpSecret or createdAt
  await assertFails(
    profileRef.update({
      totpSecret: "HACKEDSECRET1234",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    profileRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject tampered future timestamp & extra @DocumentId 'id' field on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc("other_uid_not_owned")
      .set(validUserPayload("other_uid_not_owned"))
  );
});

test("Trucks: Kotlin create, dispatch/GPS/optimization partial updates, queries, and rule bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const trucksCol = aliceDb.collection("users").doc(ALICE_UID).collection("trucks");
  const truckRef = trucksCol.doc("truck_1");

  await assertSucceeds(truckRef.set(validTruckPayload(ALICE_UID)));

  // Reject including @DocumentId 'id' field or future timestamp
  await assertFails(
    trucksCol.doc("truck_bad_id").set({
      ...validTruckPayload(ALICE_UID),
      id: "truck_bad_id",
    })
  );
  await assertFails(
    trucksCol.doc("truck_future_ts").set(
      validTruckPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 120000),
        updatedAt: new Date(Date.now() + 120000),
      })
    )
  );
  // Reject usedCapacityTons > capacityTons
  await assertFails(
    trucksCol.doc("truck_overload").set(
      validTruckPayload(ALICE_UID, {
        capacityTons: 20.0,
        usedCapacityTons: 25.0,
      })
    )
  );

  // Mirrors FleetRepository.assignCargoToTruck update
  await assertSucceeds(
    truckRef.update({
      status: "IN_TRANSIT",
      destinationCity: "São Bernardo do Campo - SP",
      speedKmh: 76,
      usedCapacityTons: 24.5,
      aiOptimized: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Mirrors FleetRepository.updateTruckGpsPosition update
  await assertSucceeds(
    truckRef.update({
      lat: -23.5505,
      lng: -46.6333,
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Mirrors FleetRepository.observeTrucks query
  await assertSucceeds(trucksCol.orderBy("plate", "asc").get());
});

test("Loads: create with/without assignedTruckPlate, update, and DELIVERED terminal lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const loadsCol = aliceDb.collection("users").doc(ALICE_UID).collection("loads");
  const loadRef = loadsCol.doc("load_1");

  await assertSucceeds(loadRef.set(validLoadPayload(ALICE_UID)));

  // Assign load to truck
  await assertSucceeds(
    loadRef.update({
      status: "IN_PROGRESS",
      assignedTruckPlate: "RCG-4A21",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Deliver load
  await assertSucceeds(
    loadRef.update({
      status: "DELIVERED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal state guard: cannot mutate once DELIVERED
  await assertFails(
    loadRef.update({
      status: "OPEN",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Mirrors FleetRepository.observeLoads query
  await assertSucceeds(loadsCol.orderBy("createdAt", "desc").get());
});

test("Route history: create and list succeed; updates are denied (append-only audit)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const historyCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("route_history");
  const histRef = historyCol.doc("hist_1");

  await assertSucceeds(histRef.set(validHistoryPayload(ALICE_UID)));
  await assertSucceeds(historyCol.orderBy("createdAt", "desc").get());

  // Immutable once logged
  await assertFails(
    histRef.update({
      revenueBrl: 99999.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Sales leads and Alerts: create, stage/read updates, and Kotlin queries succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const leadsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("sales_leads");
  const alertsCol = aliceDb.collection("users").doc(ALICE_UID).collection("alerts");

  const leadRef = leadsCol.doc("lead_1");
  await assertSucceeds(leadRef.set(validLeadPayload(ALICE_UID)));
  await assertSucceeds(
    leadRef.update({
      stage: "PITCH_SENT",
      lastPitchSummary: "Proposta enviada via Gemini IA",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(leadsCol.orderBy("aiPriorityScore", "desc").get());

  const alertRef = alertsCol.doc("alert_1");
  await assertSucceeds(alertRef.set(validAlertPayload(ALICE_UID)));
  await assertSucceeds(
    alertRef.update({
      read: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Mirrors FleetRepository.markAllAlertsRead query and observeAlerts query
  await assertSucceeds(alertsCol.where("read", "==", false).get());
  await assertSucceeds(alertsCol.orderBy("createdAt", "desc").get());

  // Also test DRIVER targetType lead
  const driverLeadRef = leadsCol.doc("lead_driver_1");
  await assertSucceeds(
    driverLeadRef.set(
      validLeadPayload(ALICE_UID, {
        targetType: "DRIVER",
        companyName: "Autônomo Rodoviário • Rogério Dias",
        fleetOrTruckInfo: "Scania R 450 • Carreta 32t",
        contactName: "Rogério Dias",
      })
    )
  );
});

test("Subscriptions & Creator Admin zero-trust guards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@rotacarga.com.br",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@rotacarga.com.br",
    email_verified: true,
  }).firestore();
  const creatorDb = testEnv.authenticatedContext(CREATOR_UID, {
    email: CREATOR_EMAIL,
    email_verified: true,
  }).firestore();
  const unverifiedCreatorDb = testEnv.authenticatedContext("fake_creator", {
    email: CREATOR_EMAIL,
    email_verified: false,
  }).firestore();

  // Non-creator cannot create ADMIN profile or CREATOR_OWNER plan
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID, { role: "ADMIN" }))
  );
  await assertFails(
    unverifiedCreatorDb
      .collection("users")
      .doc("fake_creator")
      .set(validUserPayload("fake_creator", { role: "ADMIN", email: CREATOR_EMAIL }))
  );
  await assertFails(
    aliceDb
      .collection("platform_subscriptions")
      .doc(ALICE_UID)
      .set(validSubscriptionPayload(ALICE_UID, { planId: "CREATOR_OWNER" }))
  );

  // Alice and Bob can subscribe to valid plans and query only their own subscriptions
  await assertSucceeds(
    aliceDb
      .collection("platform_subscriptions")
      .doc(ALICE_UID)
      .set(validSubscriptionPayload(ALICE_UID))
  );
  await assertSucceeds(
    bobDb
      .collection("platform_subscriptions")
      .doc(BOB_UID)
      .set(
        validSubscriptionPayload(BOB_UID, {
          subscriberRole: "COMPANY",
          planId: "COMPANY_FLEET",
          planName: "Empresa Frota",
          monthlyPriceBrl: 299.9,
        })
      )
  );
  await assertSucceeds(
    aliceDb.collection("platform_subscriptions").where("userId", "==", ALICE_UID).get()
  );

  // Non-creator cannot list all subscriptions or read/modify Bob's subscription
  await assertFails(aliceDb.collection("platform_subscriptions").get());
  await assertFails(aliceDb.collection("platform_subscriptions").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("platform_subscriptions").doc(BOB_UID).update({
      status: "CANCELED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Creator admin (verified adevairn576@gmail.com) can create ADMIN profile, list all subs, and update status
  await assertSucceeds(
    creatorDb
      .collection("users")
      .doc(CREATOR_UID)
      .set(
        validUserPayload(CREATOR_UID, {
          email: CREATOR_EMAIL,
          role: "ADMIN",
          subscriptionPlanId: "CREATOR_OWNER",
          subscriptionStatus: "ACTIVE",
        })
      )
  );
  await assertSucceeds(
    creatorDb
      .collection("platform_subscriptions")
      .orderBy("updatedAt", "desc")
      .get()
  );
  await assertSucceeds(
    creatorDb.collection("platform_subscriptions").doc(BOB_UID).update({
      status: "PAST_DUE",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Bilateral freight negotiations & immutable proposal rounds", async () => {
  const companyDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const driverDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const negRef = companyDb.collection("freight_negotiations").doc("neg_1");

  // Company creates open marketplace negotiation + round 1 proposal
  await assertSucceeds(negRef.set(validNegotiationPayload(ALICE_UID)));
  await assertSucceeds(
    negRef.collection("proposals").doc("prop_1").set(validProposalPayload(ALICE_UID))
  );

  // Mirrors SubscriptionNegotiationRepository.observeNegotiations queries
  await assertSucceeds(
    driverDb.collection("freight_negotiations").where("openMarketplace", "==", true).get()
  );
  await assertSucceeds(
    driverDb
      .collection("freight_negotiations")
      .where("participantUids", "array-contains", BOB_UID)
      .get()
  );
  // Unfiltered list fails
  await assertFails(driverDb.collection("freight_negotiations").get());

  // Driver submits counter-proposal adjusting schedule, freight, toll, unloading fee, detention rate
  const driverNegRef = driverDb.collection("freight_negotiations").doc("neg_1");
  await assertSucceeds(
    driverNegRef.update({
      driverUserId: BOB_UID,
      driverName: "Roberto Motorista",
      participantUids: [ALICE_UID, BOB_UID],
      pickupWindow: "Amanhã • 06:30 às 08:00",
      deliveryDeadline: "36h após coleta",
      loadingToleranceHours: 3,
      proposedFreightBrl: 8400.0,
      advancePaymentPct: 60,
      paymentTerms: "60% coleta + 40% entrega",
      tollIncluded: true,
      tollValueBrl: 480.0,
      unloadingFeeBrl: 420.0,
      detentionHourlyRateBrl: 110.0,
      insuranceAndTaxPct: 4.5,
      lastProposerUid: BOB_UID,
      lastProposerRole: "DRIVER",
      roundCount: 2,
      status: "COUNTER_PROPOSAL",
      agreedByCompany: false,
      agreedByDriver: true,
      lastNotes: "Aceito coleta às 06h30 com diária parada de R$ 110/h.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    driverNegRef.collection("proposals").doc("prop_2").set(
      validProposalPayload(BOB_UID, {
        proposerName: "Roberto Motorista",
        proposerRole: "DRIVER",
        roundNumber: 2,
        proposedFreightBrl: 8400.0,
        tollValueBrl: 480.0,
        unloadingFeeBrl: 420.0,
        detentionHourlyRateBrl: 110.0,
      })
    )
  );

  // Proposal history is immutable
  await assertFails(
    driverNegRef.collection("proposals").doc("prop_2").update({ proposedFreightBrl: 9999.0 })
  );
  await assertFails(driverNegRef.collection("proposals").doc("prop_2").delete());

  // Company accepts negotiation (sets AGREED & closes openMarketplace)
  await assertSucceeds(
    negRef.update({
      lastProposerUid: ALICE_UID,
      lastProposerRole: "COMPANY",
      status: "AGREED",
      agreedByCompany: true,
      agreedByDriver: true,
      openMarketplace: false,
      lastNotes: "Acordo fechado entre empresa e motorista.",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal guard: no further updates allowed after AGREED
  await assertFails(
    driverNegRef.update({
      lastProposerUid: BOB_UID,
      proposedFreightBrl: 9000.0,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
