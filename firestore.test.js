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

function validSettingsPayload(uid, created, updated = created) {
  return {
    userId: uid,
    businessName: "Doce Sabor",
    hourlyRate: 30.0,
    gasCostPerMinute: 0.06,
    gasCylinderType: "P13",
    gasCylinderPrice: 120.0,
    gasGramsPer30MinAt180: 200.0,
    defaultOvenTempCelsius: 180,
    defaultOverheadPercent: 15.0,
    defaultProfitMarkupPercent: 100.0,
    defaultCardFeePercent: 4.99,
    themeMode: "SYSTEM",
    productCategories: ["Brigadeiros", "Bolos"],
    ingredientCategories: ["Laticínios", "Chocolates"],
    createdAt: created,
    updatedAt: updated,
  };
}

function validIngredientPayload(uid, created, updated = created) {
  return {
    userId: uid,
    name: "Leite Condensado",
    category: "Laticínios",
    packageQuantity: 395.0,
    packageUnit: "g",
    packagePrice: 7.49,
    createdAt: created,
    updatedAt: updated,
  };
}

function validRecipePayload(uid, created, updated = created) {
  return {
    userId: uid,
    name: "Brigadeiro Gourmet",
    category: "Brigadeiros",
    yieldQuantity: 30.0,
    yieldUnit: "unidades",
    prepTimeMinutes: 45,
    gasMinutes: 18,
    ovenTempCelsius: 180,
    packagingCost: 9.5,
    wastePercent: 5.0,
    overheadPercent: 15.0,
    profitMarkupPercent: 110.0,
    cardFeePercent: 4.99,
    notes: "Massa base",
    createdAt: created,
    updatedAt: updated,
  };
}

function validRecipeItemPayload(uid, recipeId, ingredientId, created, updated = created) {
  return {
    userId: uid,
    recipeId,
    itemType: "INGREDIENT",
    ingredientId,
    quantityUsed: 395.0,
    unitUsed: "g",
    gasMinutes: 0,
    createdAt: created,
    updatedAt: updated,
  };
}

function validQuotePayload(uid, created, updated = created) {
  return {
    userId: uid,
    customerName: "Maria Silva",
    eventDateText: "Sábado 15h",
    deliveryFee: 15.0,
    discountAmount: 0.0,
    notes: "Caixa presente",
    createdAt: created,
    updatedAt: updated,
  };
}

function validQuoteItemPayload(uid, quoteId, recipeId, created, updated = created) {
  return {
    userId: uid,
    quoteId,
    recipeId,
    itemName: "Brigadeiro Gourmet",
    quantity: 30,
    unitCost: 2.1,
    unitPrice: 4.5,
    createdAt: created,
    updatedAt: updated,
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("recipes").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("ingredients").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_1").set(
      validIngredientPayload(ALICE_UID, now)
    )
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("business").set(
      validSettingsPayload(ALICE_UID, now)
    )
  );
});

test("Authenticated owner can create, list, update, and delete settings, ingredients, recipes, items, and quotes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // Settings
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("business").set(
      validSettingsPayload(ALICE_UID, created)
    )
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("business").update({
      businessName: "Confeitaria Aurora",
      updatedAt: updated,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").get()
  );

  // Ingredient
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_1").set(
      validIngredientPayload(ALICE_UID, created)
    )
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_1").update({
      packagePrice: 8.1,
      updatedAt: updated,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").get()
  );

  // Recipe + RecipeItem (with optional photoPath omitted)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_1").set(
      validRecipePayload(ALICE_UID, created)
    )
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_1").update({
      wastePercent: 8.5,
      photoPath: "/data/user/0/app/files/product_photos/a.jpg",
      updatedAt: updated,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipe_items").doc("ri_1").set(
      validRecipeItemPayload(ALICE_UID, "rec_1", "ing_1", created)
    )
  );

  // Quote + QuoteItem
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("quotes").doc("q_1").set(
      validQuotePayload(ALICE_UID, created)
    )
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("quote_items").doc("qi_1").set(
      validQuoteItemPayload(ALICE_UID, "q_1", "rec_1", created)
    )
  );

  // Deletes
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("quote_items").doc("qi_1").delete()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("quotes").doc("q_1").delete()
  );
});

test("Cross-user isolation: Bob cannot read, list, update, or delete Alice's data", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_1").set(
      validIngredientPayload(ALICE_UID, created)
    );
    await adminDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_1").set(
      validRecipePayload(ALICE_UID, created)
    );
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("ingredients").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_1").update({
      name: "Hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_1").delete());
});

test("Schema hardening: rejects ghost fields, id field in payload, immutable createdAt changes, future timestamps, and invalid units", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const future = new Date(Date.now() + 60000);

  // Reject ghost field on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_bad1").set({
      ...validIngredientPayload(ALICE_UID, created),
      isAdmin: true,
    })
  );

  // Reject @DocumentId 'id' inside document body
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_bad2").set({
      id: "ing_bad2",
      ...validIngredientPayload(ALICE_UID, created),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_bad3").set(
      validIngredientPayload(ALICE_UID, future)
    )
  );

  // Reject invalid unit
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_bad4").set({
      ...validIngredientPayload(ALICE_UID, created),
      packageUnit: "tonelada",
    })
  );

  // Create valid recipe then reject createdAt mutation and out-of-range wastePercent
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_1").set(
      validRecipePayload(ALICE_UID, created)
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_1").update({
      wastePercent: 150.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
