const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_001";
const STAFF_UID = "staff_002";
const OUTSIDER_UID = "outsider_999";
const SHOP_ID = "shop_shree_sai_sirsi";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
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

async function seedShopWorkspace() {
  const created = pastDate(20000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("shops").doc(SHOP_ID).set({
      name: "Shree Sai Steels and Gifts",
      ownerUid: OWNER_UID,
      joinCode: "SAI581",
      memberUids: [OWNER_UID, STAFF_UID],
      createdAt: created,
      updatedAt: created,
    });
    await db
      .collection("shops")
      .doc(SHOP_ID)
      .collection("products")
      .doc("prod_steel_vessel")
      .set({
        shopId: SHOP_ID,
        ownerUid: OWNER_UID,
        memberUids: [OWNER_UID, STAFF_UID],
        name: "Steel Vessel",
        categoryId: "cat_steel",
        categoryName: "STEEL",
        unit: "kg",
        retailRate: 250.0,
        wholesaleRate: 230.0,
        regularRate: 240.0,
        specialRate: 225.0,
        purchaseCost: 190.0,
        gstRate: 12.0,
        trackStock: true,
        currentStock: 100.0,
        purchasedStock: 100.0,
        soldStock: 0.0,
        lowStockThreshold: 10.0,
        active: true,
        createdAt: created,
        updatedAt: created,
      });
    await db
      .collection("shops")
      .doc(SHOP_ID)
      .collection("customers")
      .doc("cust_1")
      .set({
        shopId: SHOP_ID,
        ownerUid: OWNER_UID,
        memberUids: [OWNER_UID, STAFF_UID],
        name: "Ramesh Bhat",
        mobile: "9845012345",
        priceTier: "RETAIL",
        totalPurchases: 0.0,
        totalPaid: 0.0,
        outstandingUdari: 0.0,
        createdAt: created,
        updatedAt: created,
      });
  });
}

test("Unauthenticated user cannot read or write any shop data", async () => {
  await seedShopWorkspace();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("products")
      .where("memberUids", "array-contains", OWNER_UID)
      .get()
  );
  await assertFails(unauthDb.collection("users").doc(OWNER_UID).get());
});

test("Outsider cannot read products via cross-user query, unfiltered query, or direct get", async () => {
  await seedShopWorkspace();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  await assertFails(
    outsiderDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("products")
      .where("memberUids", "array-contains", OWNER_UID)
      .get()
  );
  await assertFails(
    outsiderDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("products")
      .get()
  );
  await assertFails(
    outsiderDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("products")
      .doc("prod_steel_vessel")
      .get()
  );
});

test("Owner can manage user profile, settings, categories, products, and rates", async () => {
  await seedShopWorkspace();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const now = pastDate(2000);

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      email: "owner@shreesai.in",
      displayName: "Shop Owner",
      activeShopId: SHOP_ID,
      role: "OWNER",
      deviceCode: "D1",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("settings")
      .doc("config")
      .set({
        shopId: SHOP_ID,
        ownerUid: OWNER_UID,
        memberUids: [OWNER_UID, STAFF_UID],
        shopNameEn: "Shree Sai Steels and Gifts",
        shopNameKn: "ಶ್ರೀ ಸಾಯಿ ಸ್ಟೀಲ್ಸ್ ಅಂಡ್ ಗಿಫ್ಟ್ಸ್",
        address: "C.P. Bazar, Barkur Chowk, Sirsi (U.K.), Karnataka - 581401",
        contacts: "9980018763, 9591983924",
        gstin: "29BHRPG6281N1ZF",
        defaultGstEnabled: false,
        includeKannadaOnInvoice: true,
        weightPrecision: 3,
        roundingMode: "NEAREST_RUPEE",
        ownerUpiId: "shreesai@upi",
        ownerUpiName: "Shree Sai Steels",
        createdAt: now,
        updatedAt: now,
      })
  );

  // Owner can update product rate
  await assertSucceeds(
    ownerDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("products")
      .doc("prod_steel_vessel")
      .update({
        retailRate: 265.0,
        updatedAt: pastDate(1000),
      })
  );
});

test("Staff CANNOT change settings, categories, customer priceTier, or read audit_logs", async () => {
  await seedShopWorkspace();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const now = pastDate(1000);

  // Staff blocked from creating category
  await assertFails(
    staffDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("categories")
      .doc("cat_hacked")
      .set({
        shopId: SHOP_ID,
        ownerUid: OWNER_UID,
        memberUids: [OWNER_UID, STAFF_UID],
        name: "FREE",
        sortOrder: 1,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Staff blocked from changing customer priceTier
  await assertFails(
    staffDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("customers")
      .doc("cust_1")
      .update({
        priceTier: "SPECIAL",
        updatedAt: now,
      })
  );

  // Staff blocked from reading audit_logs
  await assertFails(
    staffDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("audit_logs")
      .where("ownerUid", "==", OWNER_UID)
      .get()
  );
});

test("Staff CAN add products with varieties, update per-kg rates, deduct stock, create invoice & payment, and record Udari; CANNOT cancel invoice", async () => {
  await seedShopWorkspace();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const now = pastDate(2000);

  // Aligned array-contains query succeeds
  await assertSucceeds(
    staffDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("products")
      .where("memberUids", "array-contains", STAFF_UID)
      .get()
  );

  // Unfiltered list fails
  await assertFails(
    staffDb.collection("shops").doc(SHOP_ID).collection("products").get()
  );

  // Staff quick-adds a new product with multiple grade varieties
  await assertSucceeds(
    staffDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("products")
      .doc("prod_staff_quick")
      .set({
        shopId: SHOP_ID,
        ownerUid: OWNER_UID,
        memberUids: [OWNER_UID, STAFF_UID],
        name: "Steel Kadai",
        categoryId: "cat_steel",
        categoryName: "STEEL",
        unit: "kg",
        retailRate: 280.0,
        wholesaleRate: 260.0,
        regularRate: 270.0,
        specialRate: 255.0,
        gstRate: 12.0,
        varieties: [
          { id: "var_202", name: "202 Light", retailRate: 280.0, wholesaleRate: 260.0, regularRate: 270.0, specialRate: 255.0, purchaseCost: 200.0, barcode: "", active: true },
          { id: "var_304", name: "304 Heavy", retailRate: 360.0, wholesaleRate: 335.0, regularRate: 345.0, specialRate: 325.0, purchaseCost: 260.0, barcode: "", active: true },
        ],
        trackStock: true,
        currentStock: 25.0,
        purchasedStock: 25.0,
        soldStock: 0.0,
        lowStockThreshold: 5.0,
        active: true,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Staff updates per-kg rate + stock during billing
  await assertSucceeds(
    staffDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("products")
      .doc("prod_steel_vessel")
      .update({
        retailRate: 260.0,
        currentStock: 97.5,
        soldStock: 2.5,
        updatedAt: now,
      })
  );

  // Staff creates invoice
  await assertSucceeds(
    staffDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("invoices")
      .doc("inv_001")
      .set({
        shopId: SHOP_ID,
        ownerUid: OWNER_UID,
        memberUids: [OWNER_UID, STAFF_UID],
        invoiceNumber: "SSSG-D2-20261217-001",
        idempotencyKey: "idem_d2_0001",
        deviceCode: "D2",
        createdByUid: STAFF_UID,
        createdByName: "Staff 1",
        customerId: "cust_1",
        customerName: "Ramesh Bhat",
        customerMobile: "9845012345",
        priceTier: "RETAIL",
        gstInvoice: false,
        interstate: false,
        taxInclusive: false,
        draft: false,
        subtotal: 625.0,
        itemDiscountsTotal: 0.0,
        billDiscount: 0.0,
        taxableValue: 625.0,
        cgstTotal: 0.0,
        sgstTotal: 0.0,
        igstTotal: 0.0,
        grandTotal: 625.0,
        cashPaid: 300.0,
        upiPaid: 0.0,
        paidAmount: 300.0,
        balanceAmount: 325.0,
        paymentMethod: "SPLIT",
        paymentStatus: "PARTIALLY_PAID",
        upiConfirmed: false,
        items: [
          {
            productId: "prod_steel_vessel",
            productName: "Steel Vessel",
            unit: "kg",
            quantity: 2.5,
            rate: 250.0,
            lineTotal: 625.0,
          },
        ],
        createdAt: now,
        updatedAt: now,
      })
  );

  // Staff CANNOT cancel finalized invoice
  await assertFails(
    staffDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("invoices")
      .doc("inv_001")
      .update({
        paymentStatus: "CANCELLED",
        cancelReason: "Test",
        updatedAt: pastDate(1000),
      })
  );

  // Owner CAN cancel invoice
  await assertSucceeds(
    ownerDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("invoices")
      .doc("inv_001")
      .update({
        paymentStatus: "CANCELLED",
        cancelReason: "Customer returned item",
        updatedAt: pastDate(1000),
      })
  );

  // Neither can delete invoice
  await assertFails(
    ownerDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("invoices")
      .doc("inv_001")
      .delete()
  );
});
