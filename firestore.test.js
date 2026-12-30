const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const ADMIN_EMAIL = "taintunde@gmail.com";
const MGMT_ADMIN_EMAIL = "jaysungzofficial@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users are denied across marketplace collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("services").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("bookings").where("customerId", "==", ALICE_UID).get());
});

test("User PII isolation and role escalation prevention", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Okafor",
      email: "alice@example.com",
      phone: "+2348031234567",
      location: "Wuse II",
      role: "CUSTOMER",
      roles: ["CUSTOMER"],
      photoUrl: "",
      emailVerifiedFlag: true,
      phoneVerifiedFlag: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read Alice's private PII doc
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  // Alice cannot self-escalate to ADMIN
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      role: "ADMIN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Alice can update her own allowed profile fields
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      displayName: "Alice M. Okafor",
      phone: "+2348031234568",
      location: "Gwarinpa",
      role: "PROVIDER",
      roles: ["CUSTOMER", "PROVIDER"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Services, Jobs, Proposals, and Bookings lifecycle", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  // Bob publishes a service
  await assertSucceeds(
    bob.collection("services").doc("svc_1").set({
      providerId: BOB_UID,
      providerName: "Bob Electrical",
      title: "Ceiling Fan Repair",
      category: "Home Services",
      subcategory: "Electrical repairs",
      description: "Fast repair in Gwarinpa",
      pricingMethod: "FIXED",
      priceNgn: 15000,
      location: "Gwarinpa",
      availability: "Mon-Sat",
      rating: 0,
      reviewCount: 0,
      verificationStatus: "UNVERIFIED",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice cannot delete Bob's service
  await assertFails(alice.collection("services").doc("svc_1").delete());

  // Alice posts a job
  await assertSucceeds(
    alice.collection("jobRequests").doc("job_1").set({
      customerId: ALICE_UID,
      customerName: "Alice",
      title: "Repair ceiling fan",
      description: "Bedroom fan not spinning",
      category: "Home Services",
      location: "Gwarinpa",
      budgetMinNgn: 10000,
      budgetMaxNgn: 25000,
      preferredDate: "Tomorrow",
      preferredTime: "10:00 AM",
      requirements: "Bring ladder",
      status: "OPEN",
      proposalCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Aligned queries pass; unfiltered jobRequests fails
  await assertSucceeds(bob.collection("jobRequests").where("status", "in", ["OPEN", "RECEIVING_OFFERS"]).get());
  await assertSucceeds(alice.collection("jobRequests").where("customerId", "==", ALICE_UID).get());
  await assertFails(bob.collection("jobRequests").get());

  // Bob submits proposal and increments job proposalCount
  await assertSucceeds(
    bob.collection("proposals").doc("prop_1").set({
      jobId: "job_1",
      customerId: ALICE_UID,
      providerId: BOB_UID,
      providerName: "Bob Electrical",
      proposedPriceNgn: 14000,
      estimatedTime: "2 hours",
      solutionDescription: "Replace capacitor and test",
      rating: 0,
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice books Bob's service with Sandbox payment
  await assertSucceeds(
    alice.collection("bookings").doc("bk_1").set({
      customerId: ALICE_UID,
      customerName: "Alice",
      providerId: BOB_UID,
      providerName: "Bob Electrical",
      serviceId: "svc_1",
      serviceTitle: "Ceiling Fan Repair",
      pricingMethod: "FIXED",
      amountNgn: 15000,
      commissionNgn: 1800,
      location: "Gwarinpa",
      scheduledDate: "Tomorrow",
      scheduledTime: "10:00 AM",
      bookingType: "SCHEDULED",
      notes: "Gate code 1234",
      status: "PENDING",
      paymentStatus: "SANDBOX_PAID",
      paymentRef: "SBX-PA-12345678",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unrelated user cannot write LIVE verified payment
  await assertFails(
    alice.collection("payments").doc("pay_spoof").set({
      userId: ALICE_UID,
      payeeId: BOB_UID,
      orderType: "BOOKING",
      referenceId: "bk_1",
      transactionRef: "LIVE-FAKE-1",
      gateway: "PAYSTACK",
      amountNgn: 15000,
      commissionNgn: 1800,
      netAmountNgn: 13200,
      currency: "NGN",
      mode: "LIVE",
      status: "VERIFIED",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Admin checks enforce email_verified == true", async () => {
  const spoofAdmin = testEnv.authenticatedContext("spoof_1", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  const realAdmin = testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(
    spoofAdmin.collection("platformSettings").doc("global").set({
      brandName: "Hacked",
      city: "Abuja",
      commissionPercent: 0,
      proPlanNgn: 0,
      businessPlanNgn: 0,
      paymentMode: "SANDBOX",
      updatedAt: now,
    })
  );

  await assertSucceeds(
    realAdmin.collection("platformSettings").doc("global").set({
      brandName: "Service Marketplace",
      city: "Abuja, Nigeria",
      commissionPercent: 12,
      proPlanNgn: 8500,
      businessPlanNgn: 25000,
      paymentMode: "SANDBOX",
      supportEmail: "support@servicemarketplace.ng",
      updatedAt: now,
    })
  );

  // Management admin email check (requires verified email claim)
  const spoofMgmt = testEnv.authenticatedContext("spoof_mgmt", { email: MGMT_ADMIN_EMAIL, email_verified: false }).firestore();
  const realMgmt = testEnv.authenticatedContext("mgmt_1", { email: MGMT_ADMIN_EMAIL, email_verified: true }).firestore();

  await assertFails(spoofMgmt.collection("users").get());
  await assertSucceeds(realMgmt.collection("users").get());
  await assertSucceeds(realMgmt.collection("platformSettings").doc("global").get());
});
