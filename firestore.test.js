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
const ALICE_EMAIL = "alice@gmail.com";
const BOB_UID = "bob_456";
const BOB_EMAIL = "bob@gmail.com";
const CHARLIE_UID = "charlie_789";
const CHARLIE_EMAIL = "charlie@gmail.com";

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

function validInvitePayload(ownerUid, ownerEmail, memberEmail, created, updated = created) {
  return {
    ownerUid,
    ownerEmail,
    ownerName: "Alice Confeiteira",
    bakeryName: "Doce Sabor",
    memberEmail,
    status: "PENDING",
    createdAt: created,
    updatedAt: updated,
  };
}

function validFinancialEntryPayload(uid, created, overrides = {}) {
  return {
    userId: uid,
    type: "EXPENSE",
    granularity: "DAILY",
    monthKey: "2026-12",
    entryDate: "2026-12-10",
    title: "Compra de chocolates",
    category: "Insumos",
    amount: 145.5,
    notes: "Atacadão",
    createdAt: created,
    updatedAt: created,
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

test("Unauthenticated users cannot read or write any collection including bakery_invites", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("recipes").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("ingredients").get());
  await assertFails(unauthDb.collection("bakery_invites").where("memberEmail", "==", BOB_EMAIL).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_1").set(
      validIngredientPayload(ALICE_UID, now)
    )
  );
  await assertFails(
    unauthDb.collection("bakery_invites").doc("inv_1").set(
      validInvitePayload(ALICE_UID, ALICE_EMAIL, BOB_EMAIL, now)
    )
  );
});

test("Authenticated owner can create, list, update, and delete settings, ingredients, recipes, items, and quotes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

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

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_1").set({
      ...validIngredientPayload(ALICE_UID, created),
      brand: "Moça",
      purchaseLocation: "Atacadão",
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_1").update({
      packagePrice: 8.1,
      brand: "Italac",
      purchaseLocation: "Assaí Atacadista",
      updatedAt: updated,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_bad_brand").set({
      ...validIngredientPayload(ALICE_UID, created),
      brand: "X".repeat(81),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_bad_loc").set({
      ...validIngredientPayload(ALICE_UID, created),
      purchaseLocation: "Y".repeat(101),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").get()
  );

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

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("quote_items").doc("qi_1").delete()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("quotes").doc("q_1").delete()
  );
});

test("Cross-user isolation: uninvited Bob and Charlie cannot read, list, update, or delete Alice's data", async () => {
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

  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true }).firestore();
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

test("Quem pode acessar: Alice invites Bob, Bob accepts atomically and collaborates, Charlie is blocked, and Alice can revoke", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true }).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID, { email: CHARLIE_EMAIL, email_verified: true }).firestore();
  const bobUnverifiedDb = testEnv.authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: false }).firestore();

  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // Alice populates settings + ingredient
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("business").set(
      validSettingsPayload(ALICE_UID, created)
    )
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_1").set(
      validIngredientPayload(ALICE_UID, created)
    )
  );

  // Alice cannot invite herself
  await assertFails(
    aliceDb.collection("bakery_invites").doc("inv_self").set(
      validInvitePayload(ALICE_UID, ALICE_EMAIL, ALICE_EMAIL, created)
    )
  );

  // Alice invites Bob
  await assertSucceeds(
    aliceDb.collection("bakery_invites").doc("inv_bob").set(
      validInvitePayload(ALICE_UID, ALICE_EMAIL, BOB_EMAIL, created)
    )
  );

  // Alice can list her outgoing invites; Bob can list his incoming invites; Charlie cannot
  await assertSucceeds(
    aliceDb.collection("bakery_invites").where("ownerUid", "==", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("bakery_invites").where("memberEmail", "==", BOB_EMAIL).get()
  );
  await assertFails(bobDb.collection("bakery_invites").get()); // unfiltered list denied
  await assertFails(charlieDb.collection("bakery_invites").doc("inv_bob").get());
  await assertFails(
    charlieDb.collection("bakery_invites").where("memberEmail", "==", BOB_EMAIL).get()
  );
  await assertFails(
    bobUnverifiedDb.collection("bakery_invites").where("memberEmail", "==", BOB_EMAIL).get()
  );

  // Charlie cannot forge membership in Alice's bakery
  await assertFails(
    charlieDb.collection("users").doc(ALICE_UID).collection("members").doc(CHARLIE_UID).set({
      ownerUid: ALICE_UID,
      memberUid: CHARLIE_UID,
      memberEmail: CHARLIE_EMAIL,
      inviteId: "inv_bob",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob cannot create membership doc alone without atomically marking invite ACCEPTED
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("members").doc(BOB_UID).set({
      ownerUid: ALICE_UID,
      memberUid: BOB_UID,
      memberEmail: BOB_EMAIL,
      inviteId: "inv_bob",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob accepts invite atomically (batch write member + invite update)
  const acceptBatch = bobDb.batch();
  acceptBatch.set(
    bobDb.collection("users").doc(ALICE_UID).collection("members").doc(BOB_UID),
    {
      ownerUid: ALICE_UID,
      memberUid: BOB_UID,
      memberEmail: BOB_EMAIL,
      inviteId: "inv_bob",
      createdAt: updated,
      updatedAt: updated,
    }
  );
  acceptBatch.update(bobDb.collection("bakery_invites").doc("inv_bob"), {
    memberUid: BOB_UID,
    status: "ACCEPTED",
    updatedAt: updated,
  });
  await assertSucceeds(acceptBatch.commit());

  // Now Bob can read, list, create, and update in Alice's bakery (with userId = ALICE_UID)
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("business").get()
  );
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("ingredients").get()
  );
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_bob").set(
      validIngredientPayload(ALICE_UID, updated)
    )
  );
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_bob").set(
      validRecipePayload(ALICE_UID, updated)
    )
  );
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("quotes").doc("q_bob").set(
      validQuotePayload(ALICE_UID, updated)
    )
  );

  // Bob still cannot spoof userId on create or delete Alice's settings document
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_spoof").set(
      validIngredientPayload(BOB_UID, updated)
    )
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("business").delete()
  );

  // Charlie still cannot read Alice's bakery
  await assertFails(
    charlieDb.collection("users").doc(ALICE_UID).collection("ingredients").get()
  );

  // Alice revokes Bob's access -> Bob loses access immediately
  const revokeBatch = aliceDb.batch();
  revokeBatch.delete(aliceDb.collection("bakery_invites").doc("inv_bob"));
  revokeBatch.delete(aliceDb.collection("users").doc(ALICE_UID).collection("members").doc(BOB_UID));
  await assertSucceeds(revokeBatch.commit());

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("ingredients").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_after_revoke").set(
      validIngredientPayload(ALICE_UID, new Date(Date.now() - 500))
    )
  );
});

test("Schema hardening: rejects ghost fields, id field in payload, immutable createdAt changes, future timestamps, and invalid units", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const created = new Date(Date.now() - 10000);
  const future = new Date(Date.now() + 60000);

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_bad1").set({
      ...validIngredientPayload(ALICE_UID, created),
      isAdmin: true,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_bad2").set({
      id: "ing_bad2",
      ...validIngredientPayload(ALICE_UID, created),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_bad3").set(
      validIngredientPayload(ALICE_UID, future)
    )
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_bad4").set({
      ...validIngredientPayload(ALICE_UID, created),
      packageUnit: "tonelada",
    })
  );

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

  // Valid subdivided recipe with BOTH oven + stove gas and section items
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_subdiv").set({
      ...validRecipePayload(ALICE_UID, created),
      gasUsageMode: "BOTH",
      stoveGasMinutes: 25,
      stoveGramsPer30Min: 100.0,
      massaMultiplier: 1.0,
      recheioMultiplier: 2.0,
      coberturaMultiplier: 1.5,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipe_items").doc("ri_subdiv").set({
      ...validRecipeItemPayload(ALICE_UID, "rec_subdiv", "ing_1", created),
      section: "RECHEIO",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipe_items").doc("ri_bad_sec").set({
      ...validRecipeItemPayload(ALICE_UID, "rec_subdiv", "ing_1", created),
      section: "INEXISTENTE",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_bad_gas").set({
      ...validRecipePayload(ALICE_UID, created),
      gasUsageMode: "CHURRASQUEIRA",
    })
  );

  // Cloud photo Data URI (within 260,000 bytes) succeeds; oversized photoPath (> 260,000 bytes) fails
  const validCloudPhoto = "data:image/jpeg;base64," + "A".repeat(40000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_photo_ok").set({
      ...validRecipePayload(ALICE_UID, created),
      photoPath: validCloudPhoto,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_photo_ok").update({
      photoPath: "data:image/jpeg;base64," + "B".repeat(120000),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_photo_too_big").set({
      ...validRecipePayload(ALICE_UID, created),
      photoPath: "data:image/jpeg;base64," + "C".repeat(260001),
    })
  );
});

test("Financial entries (Caixa): owner and shared member CRUD, validation rules, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true }).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID, { email: CHARLIE_EMAIL, email_verified: true }).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // Valid daily expense
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("financial_entries").doc("fin_exp_1").set(
      validFinancialEntryPayload(ALICE_UID, created)
    )
  );

  // Valid monthly income without notes field
  const monthlyIncome = validFinancialEntryPayload(ALICE_UID, created, {
    type: "INCOME",
    granularity: "MONTHLY",
    monthKey: "2026-12",
    entryDate: "2026-12-01",
    title: "Faturamento Encomendas",
    category: "Encomendas",
    amount: 4850.0,
  });
  delete monthlyIncome.notes;
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("financial_entries").doc("fin_inc_1").set(monthlyIncome)
  );

  // Owner updates expense to monthly
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("financial_entries").doc("fin_exp_1").update({
      granularity: "MONTHLY",
      entryDate: "2026-12-01",
      amount: 320.0,
      updatedAt: updated,
    })
  );

  // Validation rejections: amount <= 0, invalid type/granularity, mismatched monthKey/entryDate, immutable createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("financial_entries").doc("fin_bad_amt").set(
      validFinancialEntryPayload(ALICE_UID, created, { amount: 0 })
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("financial_entries").doc("fin_bad_type").set(
      validFinancialEntryPayload(ALICE_UID, created, { type: "TRANSFER" })
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("financial_entries").doc("fin_bad_date").set(
      validFinancialEntryPayload(ALICE_UID, created, { monthKey: "2026-12", entryDate: "2026-11-10" })
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("financial_entries").doc("fin_exp_1").update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Uninvited Bob & Charlie are blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("financial_entries").get());
  await assertFails(charlieDb.collection("users").doc(ALICE_UID).collection("financial_entries").doc("fin_exp_1").delete());

  // Shared member Bob gets access after accepting invite
  await assertSucceeds(
    aliceDb.collection("bakery_invites").doc("inv_bob_fin").set(
      validInvitePayload(ALICE_UID, ALICE_EMAIL, BOB_EMAIL, created)
    )
  );
  const acceptBatch = bobDb.batch();
  acceptBatch.set(bobDb.collection("users").doc(ALICE_UID).collection("members").doc(BOB_UID), {
    ownerUid: ALICE_UID,
    memberUid: BOB_UID,
    memberEmail: BOB_EMAIL,
    inviteId: "inv_bob_fin",
    createdAt: updated,
    updatedAt: updated,
  });
  acceptBatch.update(bobDb.collection("bakery_invites").doc("inv_bob_fin"), {
    memberUid: BOB_UID,
    status: "ACCEPTED",
    updatedAt: updated,
  });
  await assertSucceeds(acceptBatch.commit());

  await assertSucceeds(bobDb.collection("users").doc(ALICE_UID).collection("financial_entries").get());
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("financial_entries").doc("fin_bob_1").set(
      validFinancialEntryPayload(ALICE_UID, updated, {
        title: "Embalagens Bob",
        category: "Embalagens",
        ingredientId: "ing_1",
        purchasedQuantity: 5,
        packageQuantity: 395.0,
        packageUnit: "g",
        brand: "Moça",
        purchaseLocation: "Atacadão",
      })
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("financial_entries").doc("fin_bad_qty").set(
      validFinancialEntryPayload(ALICE_UID, created, {
        purchasedQuantity: 0,
      })
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("financial_entries").doc("fin_bad_unit").set(
      validFinancialEntryPayload(ALICE_UID, created, {
        packageUnit: "caixote",
      })
    )
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("financial_entries").doc("fin_exp_1").delete()
  );
});

function validStockMovementPayload(userId, ts, overrides = {}) {
  return {
    userId,
    ingredientId: "ing_stock_1",
    ingredientName: "Leite Condensado",
    brand: "Moça",
    movementType: "IN",
    unitsCount: 3,
    unitQuantity: 395,
    totalQuantity: 1185,
    unit: "g",
    source: "AI_PHOTO",
    notes: "Foto pela câmera",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

test("ingredients stock fields and stock_movements enforce schema, immutability, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true }).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // Valid ingredient with stockQuantity & minStockAlert
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_stock_1").set({
      userId: ALICE_UID,
      name: "Leite Condensado",
      category: "Laticínios",
      brand: "Moça",
      packageQuantity: 395,
      packageUnit: "g",
      packagePrice: 7.5,
      stockQuantity: 1185,
      minStockAlert: 790,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject negative stockQuantity
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_stock_neg").set({
      userId: ALICE_UID,
      name: "Açúcar",
      category: "Secos",
      packageQuantity: 1000,
      packageUnit: "g",
      packagePrice: 5.0,
      stockQuantity: -10,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject negative minStockAlert on update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ingredients").doc("ing_stock_1").update({
      minStockAlert: -5,
      updatedAt: updated,
    })
  );

  // Valid stock movement IN and OUT
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("stock_movements").doc("mov_in_1").set(
      validStockMovementPayload(ALICE_UID, created)
    )
  );
  const manualOut = validStockMovementPayload(ALICE_UID, updated, {
    movementType: "OUT",
    unitsCount: 1,
    unitQuantity: 395,
    totalQuantity: 395,
    source: "MANUAL",
  });
  delete manualOut.brand;
  delete manualOut.notes;
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("stock_movements").doc("mov_out_1").set(manualOut)
  );

  // Reject updates (immutable ledger)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("stock_movements").doc("mov_in_1").update({
      unitsCount: 99,
      updatedAt: updated,
    })
  );

  // Reject invalid movementType, unitsCount <= 0, invalid source, invalid unit
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("stock_movements").doc("mov_bad_type").set(
      validStockMovementPayload(ALICE_UID, created, { movementType: "ADJUST" })
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("stock_movements").doc("mov_bad_units").set(
      validStockMovementPayload(ALICE_UID, created, { unitsCount: 0 })
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("stock_movements").doc("mov_bad_src").set(
      validStockMovementPayload(ALICE_UID, created, { source: "CSV" })
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("stock_movements").doc("mov_bad_unit").set(
      validStockMovementPayload(ALICE_UID, created, { unit: "lata" })
    )
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("stock_movements").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("stock_movements").doc("mov_bob_hack").set(
      validStockMovementPayload(ALICE_UID, created)
    )
  );

  // Owner can delete movement
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("stock_movements").doc("mov_out_1").delete()
  );
});

