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

test("Unauthenticated user: cannot read or write items or movements", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("items").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("items").doc("item_1").set({
      userId: ALICE_UID,
      name: "Kopi Arabika",
      sku: "KP-001",
      quantity: 10,
      minStock: 3,
      price: 125000,
      notes: "",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("movements").get());
});

test("Owner: can create item + initial movement in batch, update details, adjust stock, and list", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  const batch = aliceDb.batch();
  const itemRef = aliceDb.collection("users").doc(ALICE_UID).collection("items").doc("item_1");
  const movRef = aliceDb.collection("users").doc(ALICE_UID).collection("movements").doc("mov_1");
  batch.set(itemRef, {
    userId: ALICE_UID,
    name: "Kopi Arabika Gayo",
    sku: "KP-001",
    quantity: 15,
    minStock: 5,
    price: 145000,
    notes: "Stok batch pertama",
    createdAt: created,
    updatedAt: created,
  });
  batch.set(movRef, {
    userId: ALICE_UID,
    itemId: "item_1",
    itemName: "Kopi Arabika Gayo",
    type: "IN",
    delta: 15,
    previousQty: 0,
    newQty: 15,
    note: "Stok awal barang baru",
    createdAt: created,
  });
  await assertSucceeds(batch.commit());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("items").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("movements").get()
  );

  await assertSucceeds(
    itemRef.update({
      name: "Kopi Arabika Gayo 1kg",
      sku: "KP-001A",
      minStock: 4,
      price: 150000,
      notes: "Kemasan baru",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  const adjBatch = aliceDb.batch();
  adjBatch.update(itemRef, {
    quantity: 12,
    extraKg: 25,
    updatedAt: new Date(Date.now() - 1000),
  });
  const mov2Ref = aliceDb.collection("users").doc(ALICE_UID).collection("movements").doc("mov_2");
  adjBatch.set(mov2Ref, {
    userId: ALICE_UID,
    itemId: "item_1",
    itemName: "Kopi Arabika Gayo 1kg",
    type: "OUT",
    delta: -3,
    previousQty: 15,
    newQty: 12,
    note: "Terjual ke pelanggan",
    createdAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(adjBatch.commit());
});

test("Cross-user isolation: Bob cannot read, list, create, update, or delete Alice's items or movements", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(ALICE_UID).collection("items").doc("item_1").set({
      userId: ALICE_UID,
      name: "Mouse Wireless",
      sku: "EL-100",
      quantity: 20,
      minStock: 5,
      price: 185000,
      notes: "",
      createdAt: new Date(Date.now() - 10000),
      updatedAt: new Date(Date.now() - 10000),
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("items").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("items").doc("item_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("items").doc("item_1").update({
      quantity: 0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("items").doc("item_1").delete()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("movements").doc("mov_hack").set({
      userId: BOB_UID,
      itemId: "item_1",
      itemName: "Mouse Wireless",
      type: "OUT",
      delta: -5,
      previousQty: 20,
      newQty: 15,
      note: "Hack",
      createdAt: new Date(Date.now() - 1000),
    })
  );
});

test("Validation & anti-tamper guards: reject @DocumentId field, ghost fields, removed category/unit fields, negative qty, immutable createdAt, and movement math mismatch", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const itemsCol = aliceDb.collection("users").doc(ALICE_UID).collection("items");
  const movsCol = aliceDb.collection("users").doc(ALICE_UID).collection("movements");

  await assertFails(
    itemsCol.doc("item_bad_id").set({
      id: "item_bad_id",
      userId: ALICE_UID,
      name: "Barang",
      sku: "SKU-1",
      quantity: 5,
      minStock: 1,
      price: 10000,
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(
    itemsCol.doc("item_ghost").set({
      userId: ALICE_UID,
      name: "Barang",
      sku: "SKU-1",
      quantity: 5,
      minStock: 1,
      price: 10000,
      notes: "",
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(
    itemsCol.doc("item_neg_qty").set({
      userId: ALICE_UID,
      name: "Barang",
      sku: "SKU-1",
      quantity: -1,
      minStock: 1,
      price: 10000,
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(
    itemsCol.doc("item_future").set({
      userId: ALICE_UID,
      name: "Barang",
      sku: "SKU-1",
      quantity: 5,
      minStock: 1,
      price: 10000,
      notes: "",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: created,
    })
  );

  await assertFails(
    itemsCol.doc("item_neg_extra_kg").set({
      userId: ALICE_UID,
      name: "Beras",
      sku: "BR-01",
      quantity: 2,
      extraKg: -5,
      minStock: 1,
      price: 10000,
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    itemsCol.doc("item_valid").set({
      userId: ALICE_UID,
      name: "Kertas A4",
      sku: "ATK-01",
      quantity: 10,
      extraKg: 15,
      minStock: 2,
      price: 55000,
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(
    itemsCol.doc("item_valid").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    itemsCol.doc("item_valid").update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    movsCol.doc("mov_orphan").set({
      userId: ALICE_UID,
      itemId: "non_existent_item",
      itemName: "Ghost",
      type: "IN",
      delta: 5,
      previousQty: 0,
      newQty: 5,
      note: "",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    movsCol.doc("mov_bad_math").set({
      userId: ALICE_UID,
      itemId: "item_valid",
      itemName: "Kertas A4",
      type: "IN",
      delta: 5,
      previousQty: 10,
      newQty: 99,
      note: "",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    movsCol.doc("mov_valid").set({
      userId: ALICE_UID,
      itemId: "item_valid",
      itemName: "Kertas A4",
      type: "IN",
      delta: 5,
      previousQty: 10,
      newQty: 15,
      note: "Restok",
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    movsCol.doc("mov_kg_only").set({
      userId: ALICE_UID,
      itemId: "item_valid",
      itemName: "Kertas A4",
      type: "OUT",
      delta: 0,
      previousQty: 15,
      newQty: 15,
      note: "Penjualan Produk (10 kg) [-8 kg bahan baku]",
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    movsCol.doc("mov_valid").update({
      delta: 50,
    })
  );
});

test("Sales records: owner can record & delete sale of existing item, enforces math/item existence, blocks unauthenticated & cross-user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 10000);

  const itemRef = aliceDb.collection("users").doc(ALICE_UID).collection("items").doc("finished_1");
  await assertSucceeds(
    itemRef.set({
      userId: ALICE_UID,
      name: "Tepung Siap Pakai",
      sku: "",
      quantity: 0,
      extraKg: 0,
      minStock: 5,
      price: 25000,
      notes: "Bahan jadi",
      createdAt: now,
      updatedAt: now,
    })
  );

  const aliceSalesCol = aliceDb.collection("users").doc(ALICE_UID).collection("sales");
  await assertSucceeds(
    aliceSalesCol.doc("sale_1").set({
      userId: ALICE_UID,
      itemId: "finished_1",
      itemName: "Tepung Siap Pakai",
      quantity: 4,
      unitPrice: 25000,
      totalPrice: 100000,
      note: "Pak Budi",
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(aliceSalesCol.get());

  // Reject wrong totalPrice math
  await assertFails(
    aliceSalesCol.doc("sale_bad_math").set({
      userId: ALICE_UID,
      itemId: "finished_1",
      itemName: "Tepung Siap Pakai",
      quantity: 4,
      unitPrice: 25000,
      totalPrice: 99999,
      note: "",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Reject non-existent itemId
  await assertFails(
    aliceSalesCol.doc("sale_orphan").set({
      userId: ALICE_UID,
      itemId: "missing_item",
      itemName: "Hantu",
      quantity: 1,
      unitPrice: 10000,
      totalPrice: 10000,
      note: "",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable update
  await assertFails(
    aliceSalesCol.doc("sale_1").update({
      quantity: 10,
      totalPrice: 250000,
    })
  );

  // Reject unauthenticated and cross-user access
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("sales").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("sales").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("sales").doc("sale_1").delete());

  // Owner can delete own sale
  await assertSucceeds(aliceSalesCol.doc("sale_1").delete());
});

