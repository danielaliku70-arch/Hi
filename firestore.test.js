const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_1";
const BOB_UID = "bob_user_2";
const SUPER_ADMIN_UID = "super_admin_uid";
const SUPER_ADMIN_EMAIL = "irenajons75@gmail.com";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("profiles").doc(ALICE_UID).get());
  await assertFails(db.collection("devices").where("userId", "==", ALICE_UID).get());
  await assertFails(db.collection("notifications").where("userId", "==", ALICE_UID).get());
  await assertFails(db.collection("admin_audit_logs").get());
});

test("Ordinary user can create own user profile but cannot self-promote to super_admin", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      role: "user",
      status: "active",
      mfaRequired: false,
      consentGranted: false,
      createdAt: ts,
      updatedAt: ts,
      lastActiveAt: ts,
    })
  );

  // Self-promotion blocked on create and update
  await assertFails(
    aliceDb.collection("profiles").doc("bad_profile").set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Fake Admin",
      role: "super_admin",
      status: "active",
      mfaRequired: false,
      consentGranted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(
    aliceDb.collection("profiles").doc(ALICE_UID).update({
      role: "super_admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Spoofed unverified super admin email blocked
  const spoofDb = testEnv.authenticatedContext("spoof_uid", { email: SUPER_ADMIN_EMAIL, email_verified: false }).firestore();
  await assertFails(
    spoofDb.collection("user_roles").doc("spoof_uid").set({
      userId: "spoof_uid",
      email: SUPER_ADMIN_EMAIL,
      role: "super_admin",
      assignedBy: SUPER_ADMIN_EMAIL,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Verified initial Super Admin can bootstrap role and inspect platform data", async () => {
  const saDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { email: SUPER_ADMIN_EMAIL, email_verified: true }).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    saDb.collection("user_roles").doc(SUPER_ADMIN_UID).set({
      userId: SUPER_ADMIN_UID,
      email: SUPER_ADMIN_EMAIL,
      role: "super_admin",
      assignedBy: SUPER_ADMIN_EMAIL,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    saDb.collection("platform_settings").doc("global").set({
      maintenanceMode: false,
      mfaPolicyEnabled: true,
      retentionDays: 30,
      deviceLimitPerUser: 5,
      rateLimitPerMinute: 60,
      passwordPolicyMinLength: 12,
      securityAlertsEnabled: true,
      updatedBy: SUPER_ADMIN_EMAIL,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    saDb.collection("admin_audit_logs").doc("audit_1").set({
      actorUid: SUPER_ADMIN_UID,
      actorEmail: SUPER_ADMIN_EMAIL,
      action: "bootstrap",
      targetType: "user_role",
      targetId: SUPER_ADMIN_UID,
      detail: "Initial super admin verified.",
      createdAt: ts,
    })
  );
});

test("Consent enforcement: Admin can ONLY read notifications where sharedWithAdmin is true", async () => {
  const ts = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminBypass = ctx.firestore();
    await adminBypass.collection("notifications").doc("priv_1").set({
      userId: ALICE_UID,
      deviceId: "dev_1",
      deviceName: "Pixel 9",
      sourceApp: "WhatsApp",
      title: "Private",
      content: "Not shared",
      syncStatus: "synced",
      sharedWithAdmin: false,
      deliveryStatus: "delivered",
      createdAt: ts,
      updatedAt: ts,
    });
    await adminBypass.collection("notifications").doc("pub_1").set({
      userId: ALICE_UID,
      deviceId: "dev_1",
      deviceName: "Pixel 9",
      sourceApp: "WhatsApp",
      title: "Shared",
      content: "Explicitly consented",
      syncStatus: "synced",
      sharedWithAdmin: true,
      deliveryStatus: "delivered",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const saDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { email: SUPER_ADMIN_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();

  // Admin cannot read private notification
  await assertFails(saDb.collection("notifications").doc("priv_1").get());
  // Admin CAN read shared notification
  await assertSucceeds(saDb.collection("notifications").doc("pub_1").get());
  // Admin filtered list succeeds, unfiltered list fails
  await assertSucceeds(saDb.collection("notifications").where("sharedWithAdmin", "==", true).get());
  await assertFails(saDb.collection("notifications").get());

  // Cross-user Bob denied
  await assertFails(bobDb.collection("notifications").doc("pub_1").get());
  await assertFails(bobDb.collection("notifications").where("userId", "==", ALICE_UID).get());

  // Alice revokes sharing => admin immediately blocked
  await assertSucceeds(
    aliceDb.collection("notifications").doc("pub_1").update({
      sharedWithAdmin: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(saDb.collection("notifications").doc("pub_1").get());
});

test("Device registration, pairing, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("devices").doc("dev_1").set({
      userId: ALICE_UID,
      deviceName: "Work Phone",
      model: "Pixel 9",
      manufacturer: "Google",
      androidVersion: "Android 15",
      status: "active",
      syncMode: "share_sheet",
      permissionGranted: true,
      sharingApproved: false,
      duplicateFlag: false,
      lastSyncAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject future timestamp & ghost field
  await assertFails(
    aliceDb.collection("devices").doc("dev_bad").set({
      userId: ALICE_UID,
      deviceName: "Bad",
      model: "X",
      androidVersion: "Android 15",
      status: "active",
      syncMode: "share_sheet",
      permissionGranted: true,
      sharingApproved: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: ts,
    })
  );

  await assertFails(bobDb.collection("devices").doc("dev_1").get());
  await assertFails(bobDb.collection("devices").doc("dev_1").delete());
});

test("Super Admin role is protected from deletion and downgrade; email logs require admin role", async () => {
  const ts = new Date(Date.now() - 2000);
  const saDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { email: SUPER_ADMIN_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  await assertSucceeds(
    saDb.collection("user_roles").doc(SUPER_ADMIN_UID).set({
      userId: SUPER_ADMIN_UID,
      email: SUPER_ADMIN_EMAIL,
      role: "super_admin",
      assignedBy: SUPER_ADMIN_EMAIL,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Even super_admin cannot delete or downgrade protected super_admin role record
  await assertFails(saDb.collection("user_roles").doc(SUPER_ADMIN_UID).delete());
  await assertFails(
    saDb.collection("user_roles").doc(SUPER_ADMIN_UID).update({
      role: "user",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ordinary user cannot write or read email logs
  await assertFails(
    aliceDb.collection("email_logs").doc("em_1").set({
      userId: ALICE_UID,
      senderName: "Hacker",
      senderEmail: "x@example.com",
      recipientEmail: "y@example.com",
      subject: "Test",
      body: "Body",
      status: "sent",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin can create and delete email draft/log
  await assertSucceeds(
    saDb.collection("email_logs").doc("em_2").set({
      userId: SUPER_ADMIN_UID,
      senderName: "Notification Hub",
      senderEmail: "alerts@example.com",
      recipientEmail: "target@gmail.com",
      subject: "Draft",
      body: "Hello",
      status: "draft",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(saDb.collection("email_logs").doc("em_2").delete());
});

test("Ordinary user first-time bootstrap succeeds via userId-scoped session query", async () => {
  const uid = "oZKfvD8T9GUqeGgrvc9tGYky86z1";
  const email = "alikudaniel787@gmail.com";
  const userDb = testEnv.authenticatedContext(uid, { email, email_verified: true }).firestore();
  const ts = new Date(Date.now() - 2000);
  const sessionId = `android_${uid.slice(0, 12)}`;

  // Profile get on non-existent doc + create
  await assertSucceeds(userDb.collection("profiles").doc(uid).get());
  await assertSucceeds(
    userDb.collection("profiles").doc(uid).set({
      userId: uid,
      email,
      displayName: "Daniel",
      role: "user",
      status: "active",
      mfaRequired: false,
      consentGranted: false,
      createdAt: ts,
      updatedAt: ts,
      lastActiveAt: ts,
    })
  );

  // Confirm direct get() on non-existent session doc is denied (why client must query by userId)
  await assertFails(userDb.collection("user_sessions").doc(sessionId).get());

  // UserId-scoped query succeeds when empty, then create & update session succeeds
  await assertSucceeds(userDb.collection("user_sessions").where("userId", "==", uid).get());
  await assertSucceeds(
    userDb.collection("user_sessions").doc(sessionId).set({
      userId: uid,
      deviceLabel: "Google Pixel 9",
      platform: "Android 15",
      status: "active",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    userDb.collection("user_sessions").doc(sessionId).update({
      status: "active",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Sign-in security log succeeds
  await assertSucceeds(
    userDb.collection("security_logs").doc("login_1").set({
      userId: uid,
      actorEmail: email,
      eventType: "user_login",
      severity: "info",
      detail: "Authenticated via Google Sign-In on Google Pixel 9",
      createdAt: ts,
    })
  );
});


