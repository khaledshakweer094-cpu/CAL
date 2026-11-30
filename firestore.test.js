const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const crypto = require("node:crypto");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const ADMIN_UID = "khaled_admin_uid";
const ADMIN_EMAIL = "khaledshakweer094@gmail.com";

// Salted SHA-256 hash matching AdminPasscodeHasher.PRIMARY_ADMIN_HASH
const PRIMARY_ADMIN_HASH =
  "1d057dc08c0e1177ae44ebb4d02e681a3092328d1da2a01af34092930f35a824";
const CO_ADMIN_HASH = crypto
  .createHash("sha256")
  .update("AlSayedaZainabGoldAdmin_v1:co_admin_9876")
  .digest("hex");
const FORGED_HASH = crypto
  .createHash("sha256")
  .update("AlSayedaZainabGoldAdmin_v1:wrong_pass_0000")
  .digest("hex");

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function serverTs(db) {
  return db.app.firebase.firestore.FieldValue.serverTimestamp();
}

function validConfigPayload(updatedBy, updatedAtValue, overrides = {}) {
  return {
    refreshIntervalSeconds: 30,
    dataSource: "AUTO_LIVE",
    localMarginPercent: 0.0,
    localMarginEgpPerGram: 0.0,
    workmanshipPerGramEgp: 0.0,
    buySpreadEgp: 0.0,
    sellSpreadEgp: 0.0,
    visibleKarats: ["24K", "21K", "18K", "14K", "POUND", "OUNCE"],
    managementName: "إدارة / خالد محمد شقوير",
    autoBackupIntervalHours: 6,
    pricesUnavailable: false,
    pricesUnavailableMessage: "لا يوجد أسعار الآن، نرجو المتابعة بعد قليل",
    stylePreset: "EMERALD_GOLD",
    latestAppVersion: "1.0",
    appUpdateUrl: "",
    appUpdateNotes: "",
    forceAppUpdate: false,
    remoteRefreshNonce: 0,
    coAdminEpoch: 1,
    updatedBy,
    updatedAt: updatedAtValue,
    ...overrides,
  };
}

function validLatestPricePayload(uid) {
  return {
    ounceUsd: 2650.5,
    usdToEgp: 49.5,
    ounceEgp: 131199.75,
    gram24kGlobal: 4218.17,
    gram24k: 4218.17,
    gram21k: 3690.9,
    gram18k: 3163.63,
    gram14k: 2460.6,
    pound21k: 29527.2,
    changeAmount24k: 12.5,
    changePercent24k: 0.3,
    ounceChangeUsd: 8.2,
    ounceChangePercent: 0.31,
    sourceName: "السوق المصري المباشر",
    sourceFetchTimeIso: "2026-11-29T10:00:00Z",
    updatedBy: uid,
    updatedAt: new Date(Date.now() - 1000),
  };
}

function validAlertPayload(uid) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    karatCode: "21K",
    alertType: "TARGET_PRICE",
    direction: "ABOVE",
    thresholdValue: 3750.0,
    baselinePrice: 3690.0,
    enabled: true,
    triggered: false,
    createdAt: now,
    updatedAt: now,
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

test("Public users can get app_config/settings and app_stats/global, but cannot list or read sensitive collections", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("app_config")
      .doc("settings")
      .set(validConfigPayload(ADMIN_UID, new Date(Date.now() - 1000)));
    await db
      .collection("app_stats")
      .doc("global")
      .set({
        totalUsers: 12,
        activeUsers: 4,
        updatedAt: new Date(Date.now() - 1000),
      });
    await db
      .collection("admin_auth_proof")
      .doc("latest")
      .set({
        tokenHash: PRIMARY_ADMIN_HASH,
        nonce: "nonce_12345678",
        updatedAt: new Date(Date.now() - 1000),
      });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Allowed public singleton document reads
  await assertSucceeds(unauthDb.collection("app_config").doc("settings").get());
  await assertSucceeds(unauthDb.collection("app_stats").doc("global").get());

  // Denied list queries & sensitive collections
  await assertFails(unauthDb.collection("app_config").get());
  await assertFails(unauthDb.collection("app_stats").get());
  await assertFails(unauthDb.collection("device_presence").get());
  await assertFails(unauthDb.collection("admin_passcodes").get());
  await assertFails(unauthDb.collection("admin_auth_proof").doc("latest").get());
  await assertFails(unauthDb.collection("latest_prices").doc("current").get());
  await assertFails(unauthDb.collection("price_history").get());
  await assertFails(unauthDb.collection("price_backups").get());
});

test("Direct unauthenticated writes to app_config/settings without atomic WriteBatch proof fail", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Direct write without proof
  await assertFails(
    unauthDb
      .collection("app_config")
      .doc("settings")
      .set(validConfigPayload("admin_passcode", serverTs(unauthDb)))
  );

  // Batch with forged tokenHash fails
  const badBatch = unauthDb.batch();
  badBatch.set(unauthDb.collection("admin_auth_proof").doc("latest"), {
    tokenHash: FORGED_HASH,
    nonce: "nonce_forged_1234",
    updatedAt: serverTs(unauthDb),
  });
  badBatch.set(
    unauthDb.collection("app_config").doc("settings"),
    validConfigPayload("admin_passcode", serverTs(unauthDb))
  );
  await assertFails(badBatch.commit());

  // Stale proof written in a separate prior write fails when saving app_config later
  await assertSucceeds(
    unauthDb.collection("admin_auth_proof").doc("latest").set({
      tokenHash: PRIMARY_ADMIN_HASH,
      nonce: "nonce_stale_1234",
      updatedAt: serverTs(unauthDb),
    })
  );
  await assertFails(
    unauthDb
      .collection("app_config")
      .doc("settings")
      .set(validConfigPayload("admin_passcode", serverTs(unauthDb)))
  );
});

test("Primary Admin passcode WriteBatch manages app_config, live style, maintenance screen, app updates, and co-admins", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // 1. Primary Admin updates stylePreset, pricesUnavailable, and latestAppVersion in one batch
  const batch1 = unauthDb.batch();
  batch1.set(unauthDb.collection("admin_auth_proof").doc("latest"), {
    tokenHash: PRIMARY_ADMIN_HASH,
    nonce: "nonce_primary_001",
    updatedAt: serverTs(unauthDb),
  });
  batch1.set(
    unauthDb.collection("app_config").doc("settings"),
    validConfigPayload("admin_passcode", serverTs(unauthDb), {
      pricesUnavailable: true,
      stylePreset: "PEARL_LIGHT",
      latestAppVersion: "1.2",
      remoteRefreshNonce: 1,
    })
  );
  await assertSucceeds(batch1.commit());

  // 2. Primary Admin creates a co-admin passcode entry
  const createCoBatch = unauthDb.batch();
  createCoBatch.set(unauthDb.collection("admin_auth_proof").doc("latest"), {
    tokenHash: PRIMARY_ADMIN_HASH,
    nonce: "nonce_primary_002",
    updatedAt: serverTs(unauthDb),
  });
  createCoBatch.set(unauthDb.collection("admin_passcodes").doc(CO_ADMIN_HASH), {
    label: "مشرف الفرع",
    active: true,
    epoch: 1,
    addedByLabel: "المشرف الرئيسي",
    createdAt: serverTs(unauthDb),
  });
  await assertSucceeds(createCoBatch.commit());

  // 3. Co-Admin can look up own passcode hash and update app_config/settings
  await assertSucceeds(unauthDb.collection("admin_passcodes").doc(CO_ADMIN_HASH).get());
  const coConfigBatch = unauthDb.batch();
  coConfigBatch.set(unauthDb.collection("admin_auth_proof").doc("latest"), {
    tokenHash: CO_ADMIN_HASH,
    nonce: "nonce_coadmin_001",
    updatedAt: serverTs(unauthDb),
  });
  coConfigBatch.set(
    unauthDb.collection("app_config").doc("settings"),
    validConfigPayload("admin_passcode", serverTs(unauthDb), {
      pricesUnavailable: false,
      stylePreset: "ROYAL_NAVY",
      remoteRefreshNonce: 2,
      coAdminEpoch: 1,
    })
  );
  await assertSucceeds(coConfigBatch.commit());

  // 4. Co-Admin CANNOT create another co-admin (privilege escalation denied)
  const OTHER_HASH = crypto
    .createHash("sha256")
    .update("AlSayedaZainabGoldAdmin_v1:rogue_admin")
    .digest("hex");
  const coCreateBatch = unauthDb.batch();
  coCreateBatch.set(unauthDb.collection("admin_auth_proof").doc("latest"), {
    tokenHash: CO_ADMIN_HASH,
    nonce: "nonce_coadmin_002",
    updatedAt: serverTs(unauthDb),
  });
  coCreateBatch.set(unauthDb.collection("admin_passcodes").doc(OTHER_HASH), {
    label: "غير مصرح",
    active: true,
    epoch: 1,
    addedByLabel: "المشرف الرئيسي",
    createdAt: serverTs(unauthDb),
  });
  await assertFails(coCreateBatch.commit());

  // 5. Co-Admin CANNOT bump coAdminEpoch
  const coEpochBatch = unauthDb.batch();
  coEpochBatch.set(unauthDb.collection("admin_auth_proof").doc("latest"), {
    tokenHash: CO_ADMIN_HASH,
    nonce: "nonce_coadmin_003",
    updatedAt: serverTs(unauthDb),
  });
  coEpochBatch.set(
    unauthDb.collection("app_config").doc("settings"),
    validConfigPayload("admin_passcode", serverTs(unauthDb), {
      coAdminEpoch: 2,
    })
  );
  await assertFails(coEpochBatch.commit());

  // 6. Primary Admin bumps coAdminEpoch -> Co-Admin is immediately blocked
  const bumpBatch = unauthDb.batch();
  bumpBatch.set(unauthDb.collection("admin_auth_proof").doc("latest"), {
    tokenHash: PRIMARY_ADMIN_HASH,
    nonce: "nonce_primary_003",
    updatedAt: serverTs(unauthDb),
  });
  bumpBatch.set(
    unauthDb.collection("app_config").doc("settings"),
    validConfigPayload("admin_passcode", serverTs(unauthDb), {
      coAdminEpoch: 2,
    })
  );
  await assertSucceeds(bumpBatch.commit());

  const blockedCoBatch = unauthDb.batch();
  blockedCoBatch.set(unauthDb.collection("admin_auth_proof").doc("latest"), {
    tokenHash: CO_ADMIN_HASH,
    nonce: "nonce_coadmin_004",
    updatedAt: serverTs(unauthDb),
  });
  blockedCoBatch.set(
    unauthDb.collection("app_config").doc("settings"),
    validConfigPayload("admin_passcode", serverTs(unauthDb), {
      coAdminEpoch: 2,
    })
  );
  await assertFails(blockedCoBatch.commit());

  // 7. Primary Admin can individually deactivate a co-admin passcode
  const revokeBatch = unauthDb.batch();
  revokeBatch.set(unauthDb.collection("admin_auth_proof").doc("latest"), {
    tokenHash: PRIMARY_ADMIN_HASH,
    nonce: "nonce_primary_004",
    updatedAt: serverTs(unauthDb),
  });
  revokeBatch.update(unauthDb.collection("admin_passcodes").doc(CO_ADMIN_HASH), {
    active: false,
  });
  await assertSucceeds(revokeBatch.commit());
});

test("Device install & foreground active counters increment/decrement cleanly and reject counter inflation", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const device1 = "dev_abcdef1234567890";
  const device2 = "dev_1122334455667788";

  // Device 1 installs & opens (1 total, 1 active)
  await assertSucceeds(
    unauthDb.runTransaction(async (tx) => {
      const statsRef = unauthDb.collection("app_stats").doc("global");
      const presRef = unauthDb.collection("device_presence").doc(device1);
      await tx.get(statsRef);
      await tx.get(presRef);
      tx.set(presRef, {
        deviceId: device1,
        registered: true,
        active: true,
        lastSeenAt: serverTs(unauthDb),
      });
      tx.set(statsRef, {
        totalUsers: 1,
        activeUsers: 1,
        updatedAt: serverTs(unauthDb),
      });
    })
  );

  // Device 2 installs & opens (2 total, 2 active)
  await assertSucceeds(
    unauthDb.runTransaction(async (tx) => {
      const statsRef = unauthDb.collection("app_stats").doc("global");
      const presRef = unauthDb.collection("device_presence").doc(device2);
      const s = await tx.get(statsRef);
      await tx.get(presRef);
      tx.set(presRef, {
        deviceId: device2,
        registered: true,
        active: true,
        lastSeenAt: serverTs(unauthDb),
      });
      tx.set(statsRef, {
        totalUsers: s.data().totalUsers + 1,
        activeUsers: s.data().activeUsers + 1,
        updatedAt: serverTs(unauthDb),
      });
    })
  );

  // Device 1 goes background (2 total, 1 active)
  await assertSucceeds(
    unauthDb.runTransaction(async (tx) => {
      const statsRef = unauthDb.collection("app_stats").doc("global");
      const presRef = unauthDb.collection("device_presence").doc(device1);
      const s = await tx.get(statsRef);
      await tx.get(presRef);
      tx.set(presRef, {
        deviceId: device1,
        registered: true,
        active: false,
        lastSeenAt: serverTs(unauthDb),
      });
      tx.set(statsRef, {
        totalUsers: s.data().totalUsers,
        activeUsers: s.data().activeUsers - 1,
        updatedAt: serverTs(unauthDb),
      });
    })
  );

  // Reject jumping totalUsers by +5
  await assertFails(
    unauthDb.collection("app_stats").doc("global").set({
      totalUsers: 100,
      activeUsers: 50,
      updatedAt: serverTs(unauthDb),
    })
  );
});

test("Email spoofing test: unverified Google admin email is rejected", async () => {
  const spoofDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();

  await assertFails(
    spoofDb
      .collection("app_config")
      .doc("settings")
      .set(validConfigPayload("spoof_uid", new Date(Date.now() - 1000)))
  );
  await assertFails(
    spoofDb
      .collection("latest_prices")
      .doc("current")
      .set(validLatestPricePayload("spoof_uid"))
  );
});

test("Verified Google admin can manage config, latest prices, history, backups, and admins", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();

  await assertSucceeds(
    adminDb
      .collection("app_config")
      .doc("settings")
      .set(validConfigPayload(ADMIN_UID, new Date(Date.now() - 1000)))
  );

  await assertSucceeds(
    adminDb
      .collection("latest_prices")
      .doc("current")
      .set(validLatestPricePayload(ADMIN_UID))
  );

  await assertSucceeds(
    adminDb.collection("price_history").doc("hist_1").set({
      ounceUsd: 2650.5,
      usdToEgp: 49.5,
      gram24k: 4218.17,
      gram21k: 3690.9,
      gram18k: 3163.63,
      gram14k: 2460.6,
      pound21k: 29527.2,
      sourceName: "السوق المصري المباشر",
      recordedAtMillis: Date.now() - 1000,
      createdBy: ADMIN_UID,
      createdAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    adminDb.collection("price_backups").doc("bak_1").set({
      label: "نسخة تلقائية",
      backupType: "AUTO",
      ounceUsd: 2650.5,
      usdToEgp: 49.5,
      gram24k: 4218.17,
      gram21k: 3690.9,
      gram18k: 3163.63,
      gram14k: 2460.6,
      pound21k: 29527.2,
      refreshIntervalSeconds: 30,
      dataSource: "AUTO_LIVE",
      localMarginPercent: 0.0,
      localMarginEgpPerGram: 0.0,
      workmanshipPerGramEgp: 0.0,
      buySpreadEgp: 0.0,
      sellSpreadEgp: 0.0,
      managementName: "إدارة / خالد محمد شقوير",
      createdBy: ADMIN_UID,
      createdAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    adminDb.collection("admins").doc(BOB_UID).set({
      uid: BOB_UID,
      email: "bob@example.com",
      addedBy: ADMIN_UID,
      createdAt: new Date(Date.now() - 1000),
    })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertSucceeds(
    bobDb
      .collection("app_config")
      .doc("settings")
      .update({
        refreshIntervalSeconds: 60,
        updatedBy: BOB_UID,
        updatedAt: new Date(Date.now() - 500),
      })
  );
});

test("User-scoped alerts & user price history enforce strict ownership and schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("alerts")
      .doc("alert_1")
      .set(validAlertPayload(ALICE_UID))
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alerts").get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("alerts")
      .doc("alert_1")
      .update({
        enabled: false,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("alerts")
      .doc("alert_2")
      .set({
        ...validAlertPayload(ALICE_UID),
        id: "alert_2",
      })
  );

  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("alerts")
      .doc("alert_1")
      .get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("price_history")
      .doc("tick_1")
      .set({
        userId: ALICE_UID,
        ounceUsd: 2650.5,
        usdToEgp: 49.5,
        gram24k: 4218.17,
        gram21k: 3690.9,
        gram18k: 3163.63,
        gram14k: 2460.6,
        pound21k: 29527.2,
        sourceName: "السوق المصري المباشر",
        recordedAtMillis: Date.now() - 1000,
        createdBy: ALICE_UID,
        createdAt: new Date(Date.now() - 1000),
      })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("price_history")
      .get()
  );
});

test("app_config/settings enforces HTTPS-only public domain appUpdateUrl and rejects cleartext or local IPs", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Valid HTTPS Play Store URL succeeds
  const validBatch = unauthDb.batch();
  validBatch.set(unauthDb.collection("admin_auth_proof").doc("latest"), {
    tokenHash: PRIMARY_ADMIN_HASH,
    nonce: "nonce_url_valid_01",
    updatedAt: serverTs(unauthDb),
  });
  validBatch.set(
    unauthDb.collection("app_config").doc("settings"),
    validConfigPayload("admin_passcode", serverTs(unauthDb), {
      latestAppVersion: "1.3",
      appUpdateUrl:
        "https://play.google.com/store/apps/details?id=com.aistudio.livegold.kshqwr",
    })
  );
  await assertSucceeds(validBatch.commit());

  // Rejected unsafe URLs (cleartext HTTP, script scheme, raw IPv4)
  const unsafeUrls = [
    "http://evil.example.com/app.apk",
    "javascript:alert(1)",
    "https://192.168.1.1/app.apk",
  ];
  for (let i = 0; i < unsafeUrls.length; i++) {
    const badBatch = unauthDb.batch();
    badBatch.set(unauthDb.collection("admin_auth_proof").doc("latest"), {
      tokenHash: PRIMARY_ADMIN_HASH,
      nonce: `nonce_url_bad_0${i + 1}`,
      updatedAt: serverTs(unauthDb),
    });
    badBatch.set(
      unauthDb.collection("app_config").doc("settings"),
      validConfigPayload("admin_passcode", serverTs(unauthDb), {
        latestAppVersion: "1.3",
        appUpdateUrl: unsafeUrls[i],
      })
    );
    await assertFails(badBatch.commit());
  }
});
