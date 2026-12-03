import { test, expect } from "@playwright/test";
import process from "node:process";

test("J10 : de l’inscription à la pesée, aux indicateurs et au traitement de l’alerte sur MongoDB", async ({
  page,
  request,
}) => {
  const password = process.env.J05_TEST_PASSWORD;
  if (!password) throw new Error("Lancer scripts/verify-live.py");
  const api = "http://127.0.0.1:8085/api";

  async function loginApi(email: string) {
    const res = await request.post(`${api}/auth/login`, {
      data: { email, password },
    });
    expect(res.ok()).toBeTruthy();
    return { Authorization: "Bearer " + (await res.json()).token };
  }

  test.setTimeout(60000);
  const collecteHeaders = await loginApi("collecte@oliveconnect.tn");

  const chefHeaders = await loginApi("chef@oliveconnect.tn");
  const pressoirHeaders = await loginApi("pressoir@oliveconnect.tn");

  // 1. Vérifier les refus d'autorisation (401 et 403)
  expect((await request.get(`${api}/pressoir/receptions`)).status()).toBe(401);
  expect(
    (
      await request.get(`${api}/pressoir/receptions`, { headers: chefHeaders })
    ).status(),
  ).toBe(403);
  expect((await request.get(`${api}/dashboard/indicateurs`)).status()).toBe(
    401,
  );

  // Chaque écriture du parcours est déclenchée par un formulaire réel.
  const login = async (email: string) => {
    await page.goto("/connexion");
    await page.getByLabel("Adresse e-mail").fill(email);
    await page.getByLabel("Mot de passe").fill(password);
    await page.getByRole("button", { name: "Se connecter" }).click();
  };
  const nav = (name: string) =>
    page.getByRole("navigation").getByRole("link", { name, exact: true });
  const farmer = "demo-j10@example.test";
  await page.goto("/inscription");
  await page.getByLabel("Nom complet").fill("Agriculteur J10");
  await page.getByLabel("Adresse e-mail").fill(farmer);
  await page.getByLabel("Mot de passe").fill(password);
  await page
    .getByRole("button", { name: "Créer mon compte agriculteur" })
    .click();
  await expect(page.getByRole("status")).toContainText(
    "Compte agriculteur créé",
  );
  await login(farmer);
  await nav("Vergers").click();
  await page.getByLabel("Code du verger").fill("J10-VERGER");
  await page.getByLabel("Nom du verger").fill("Verger de démonstration J10");
  await page.getByLabel("Surface (ha)").fill("4");
  await page.getByLabel("Latitude").fill("34.8");
  await page.getByLabel("Longitude").fill("10.7");
  await page.getByRole("button", { name: "Enregistrer le verger" }).click();
  await expect(
    page.getByText("Verger enregistré.", { exact: true }),
  ).toBeVisible();
  await nav("Collectes").click();
  await page.getByRole("link", { name: "Nouvelle demande" }).click();
  await page.getByLabel("Votre verger").selectOption({ index: 1 });
  await page.getByLabel("Date souhaitée").fill("2099-12-15");
  await page.getByLabel("Quantité estimée").fill("1000");
  const created = page.waitForResponse(
    (r) => r.url().endsWith("/api/recoltes") && r.request().method() === "POST",
  );
  await page.getByRole("button", { name: "Envoyer la demande" }).click();
  const response = await created;
  expect(response.status()).toBe(201);
  const recolte = await response.json();

  await login("collecte@oliveconnect.tn");
  await page
    .getByRole("button", { name: "Approuver " + recolte.reference })
    .click();
  await page.getByLabel("Collecte validée").selectOption(recolte.id);
  await page.getByLabel("Code de tournée").fill("T-J10-LIVE");
  await page.getByLabel("Début (heure de Tunis)").fill("2099-12-15T08:00");
  await page.getByLabel("Fin (heure de Tunis)").fill("2099-12-15T12:00");
  for (const group of ["Ouvriers", "Tracteurs", "Bennes"]) {
    await page
      .getByRole("group", { name: group })
      .getByRole("checkbox")
      .first()
      .check();
  }
  const drafted = page.waitForResponse(
    (r) => r.url().endsWith("/api/tournees") && r.request().method() === "POST",
  );
  await page.getByRole("button", { name: "Créer le brouillon" }).click();
  const draft = await drafted;
  expect(draft.status()).toBe(201);
  const tour = await draft.json();
  await page.getByRole("button", { name: "Planifier T-J10-LIVE" }).click();
  await expect(
    page.getByText("Tournée planifiée.", { exact: true }),
  ).toBeVisible();
  await login("chef@oliveconnect.tn");
  await page.getByRole("link", { name: "Ouvrir T-J10-LIVE" }).click();
  page.on("dialog", (dialog) => dialog.accept());
  await page.getByRole("button", { name: "Démarrer la tournée" }).click();
  await page.getByLabel("Quantité récoltée (kg)").fill("950");
  await page.getByRole("button", { name: "Enregistrer la quantité" }).click();
  await page.getByRole("button", { name: "Terminer la tournée" }).click();
  await expect(page.locator(".field-page > .badge")).toHaveText("Terminée");
  await page.setViewportSize({width:360,height:780});
  expect(await page.evaluate(()=>document.documentElement.scrollWidth <= innerWidth)).toBeTruthy();
  await page.locator(".field-page").screenshot({path:"../tmp/j10-terrain.png"});

  // 4. Parcours UI Responsable Pressoir sur /connexion -> /pressoir
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto("/connexion");
  await page.getByLabel("Adresse e-mail").fill("pressoir@oliveconnect.tn");
  await page.getByLabel("Mot de passe").fill(password);
  await page.getByRole("button", { name: "Se connecter" }).click();
  await expect(page).toHaveURL(/\/pressoir$/);

  await expect(page.getByText("PRS-SFX-01", { exact: true })).toBeVisible();
  await page.getByLabel("Tournée éligible").selectOption(tour.id);
  await page.getByRole("button", { name: /Confirmer la réception/ }).click();
  await expect(page.locator(".module-note[role='status']")).toContainText(
    "950 kg réservés",
  );

  // Relecture API : la récolte est passée à LIVREE
  const recolteAfterRec = await (
    await request.get(`${api}/recoltes/${recolte.id}`, {
      headers: collecteHeaders,
    })
  ).json();
  expect(recolteAfterRec.statut).toBe("LIVREE");

  // 5. Pesée sur l'UI
  await page.getByRole("button", { name: "Peser ce lot" }).first().click();
  await page.getByLabel("Poids net mesuré (kg)").fill("940");
  await page.getByRole("button", { name: /Enregistrer la pesée/ }).click();
  await expect(page.locator(".module-note[role='status']")).toContainText(
    "940 kg",
  );

  // Relecture API : la récolte est passée à PESEE
  const recolteAfterPesee = await (
    await request.get(`${api}/recoltes/${recolte.id}`, {
      headers: collecteHeaders,
    })
  ).json();
  expect(recolteAfterPesee.statut).toBe("PESEE");

  // 6. Correction + Qualité via API ou UI puis vérification Dashboard & Alertes
  await page.getByRole("button", { name: "Corriger le poids" }).first().click();
  await page.getByLabel("Nouveau poids net (kg)").fill("960");
  await page.getByLabel("Motif de correction").fill("Ajustement tare benne");
  await page.getByRole("button", { name: "Valider la correction" }).click();
  await expect(page.locator(".module-note[role='status']")).toContainText(
    "940 → 960 kg",
  );

  await page.getByRole("button", { name: "Saisir qualité" }).first().click();
  await page.getByLabel("Grade qualité").selectOption("VIERGE");
  await page.getByLabel("Acidité (%)").fill("0.8");
  await page
    .getByRole("button", { name: "Enregistrer l’évaluation qualité" })
    .click();
  await expect(page.locator(".module-note[role='status']")).toContainText(
    "Qualité VIERGE enregistrée",
  );

  // Vérification Dashboard réel et Alertes de maturité
  await page
    .getByRole("navigation")
    .getByRole("link", { name: "Vue générale", exact: true })
    .click();
  await expect(page.getByText("Tonnage pesé net")).toBeVisible();
  const dashJson = await (
    await request.get(`${api}/dashboard/indicateurs`, {
      headers: pressoirHeaders,
    })
  ).json();
  expect(dashJson.tonnagePeseNetKg).toBeGreaterThanOrEqual(960);
  expect(dashJson.periode.timezone).toBe("Africa/Tunis");
  await expect(page.locator(".metric").filter({hasText:"Tonnage pesé net"})).toContainText("960 kg");
  await page.screenshot({path:"../tmp/j10-dashboard.png"});
  expect(dashJson.alertesMaturiteOuvertes).toBeGreaterThanOrEqual(2);

  await page
    .getByRole("navigation")
    .getByRole("link", { name: "Alertes terrain", exact: true })
    .click();
  await expect(
    page.getByText(/Seuil de maturité atteint|Maturité critique/).first(),
  ).toBeVisible();
  await page
    .getByRole("button", { name: "Marquer comme traitée" })
    .first()
    .click();
  await expect(
    page.getByRole("status").filter({ hasText: "marquée comme traitée" }),
  ).toBeVisible();
});
