const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_architect_123";
const BOB_UID = "bob_designer_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validFloorPlanPayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    name: "Modern Courtyard Loft",
    unitSystem: "METRIC",
    wallHeightMeters: 2.8,
    wallThicknessMeters: 0.18,
    floorThicknessMeters: 0.15,
    gridSpacingMeters: 0.5,
    walls: [
      {
        itemId: "w1",
        startX: 0.0,
        startY: 0.0,
        endX: 8.0,
        endY: 0.0,
        thickness: 0.18,
        height: 2.8,
      },
    ],
    openings: [
      {
        itemId: "o1",
        wallId: "w1",
        kind: "DOOR",
        offsetRatio: 0.5,
        width: 0.9,
        height: 2.1,
        sillHeight: 0.0,
        flipSwing: false,
      },
    ],
    furniture: [
      {
        itemId: "f1",
        kind: "SOFA",
        label: "Sofa",
        x: 3.0,
        y: 2.5,
        width: 2.2,
        depth: 0.95,
        height: 0.85,
        rotationDeg: 0.0,
      },
    ],
    rooms: [
      {
        itemId: "r1",
        name: "Living Studio",
        x: 0.0,
        y: 0.0,
        width: 8.0,
        depth: 6.0,
        floorStyle: "OAK",
      },
    ],
    createdAt: timestamp,
    updatedAt: timestamp,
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

test("Unauthenticated user cannot list, read, or create floor plans", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("floor_plans").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("floor_plans")
      .doc("plan_1")
      .set(validFloorPlanPayload(ALICE_UID))
  );
});

test("Authenticated owner can create, list, rename, update, and delete own floor plan", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("floor_plans");

  // Empty list query matches Kotlin repository observeFloorPlans()
  await assertSucceeds(col.get());

  // Create matching Kotlin repository createFloorPlan() payload
  const created = new Date(Date.now() - 5000);
  await assertSucceeds(col.doc("plan_loft").set(validFloorPlanPayload(ALICE_UID, created)));

  // List populated collection
  await assertSucceeds(col.get());

  // Action 1: Quick rename partial update
  await assertSucceeds(
    col.doc("plan_loft").update({
      name: "Courtyard Loft Rev B",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action 2: Full canvas save partial update (preserves createdAt and userId)
  await assertSucceeds(
    col.doc("plan_loft").update({
      name: "Courtyard Loft Final",
      unitSystem: "IMPERIAL",
      wallHeightMeters: 3.1,
      wallThicknessMeters: 0.2,
      floorThicknessMeters: 0.18,
      gridSpacingMeters: 0.5,
      walls: [],
      openings: [],
      furniture: [],
      rooms: [],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Delete own floor plan
  await assertSucceeds(col.doc("plan_loft").delete());
});

test("Cross-user access to another user's floor plans is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("floor_plans")
      .doc("bob_plan")
      .set(validFloorPlanPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobCol = aliceDb
    .collection("users")
    .doc(BOB_UID)
    .collection("floor_plans");

  await assertFails(bobCol.get());
  await assertFails(bobCol.doc("bob_plan").get());
  await assertFails(
    bobCol.doc("bob_plan").update({
      name: "Hijacked Plan",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobCol.doc("bob_plan").delete());
});

test("Validation rejects shadow fields, @DocumentId 'id', immutable createdAt mutation, and out-of-bounds values", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("floor_plans");

  // Reject unexpected @DocumentId `id` field on create
  await assertFails(
    col.doc("plan_bad_id").set({
      ...validFloorPlanPayload(ALICE_UID),
      id: "plan_bad_id",
    })
  );

  // Reject shadow/ghost field on create
  await assertFails(
    col.doc("plan_ghost").set({
      ...validFloorPlanPayload(ALICE_UID),
      isAdmin: true,
    })
  );

  // Reject out-of-bounds wallHeightMeters
  await assertFails(
    col.doc("plan_tall").set({
      ...validFloorPlanPayload(ALICE_UID),
      wallHeightMeters: 15.0,
    })
  );

  // Reject future timestamp tampering
  await assertFails(
    col.doc("plan_future").set(
      validFloorPlanPayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  // Create valid doc, then test immutable createdAt & shadow field rejection on update
  await assertSucceeds(col.doc("plan_ok").set(validFloorPlanPayload(ALICE_UID)));

  await assertFails(
    col.doc("plan_ok").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    col.doc("plan_ok").update({
      name: "Injected",
      ghostField: "bad",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
