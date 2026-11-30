import { test, expect } from "@playwright/test";
import process from "node:process";

test("parcours complet J08 sur base MongoDB isolée : terrain, réception, pesée, correction, qualité, dashboard et alertes", async ({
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

  const farmerHeaders = await loginApi("ali.benmbarek@sfax.tn");
  const collecteHeaders = await loginApi("collecte@oliveconnect.tn");
  const logHeaders = await loginApi("logistique@oliveconnect.tn");
  const chefHeaders = await loginApi("chef@oliveconnect.tn");
  const pressoirHeaders = await loginApi("pressoir@oliveconnect.tn");

  // 1. Vérifier les refus d'autorisation (401 et 403)
  expect((await request.get(`${api}/pressoir/receptions`)).status()).toBe(401);
  expect(
    (await request.get(`${api}/pressoir/receptions`, { headers: chefHeaders })).status(),
  ).toBe(403);
  expect(
    (await request.get(`${api}/dashboard/indicateurs`)).status(),
  ).toBe(401);

  // 2. Créer une récolte -> valider -> planifier une tournée dédiée T-J08-LIVE
  const vergers = await (
    await request.get(`${api}/vergers`, { headers: farmerHeaders })
  ).json();
  const vergerId = vergers.items[0].id as string;

  const futureDate = "2099-12-15";
  const createRec = await request.post(`${api}/recoltes`, {
    headers: farmerHeaders,
    data: {
      vergerId,
      dateSouhaitee: futureDate,
      quantiteEstimeeKg: 1000,
      urgent: false,
    },
  });
  expect(createRec.status()).toBe(201);
  const recolte = await createRec.json();

  const valRes = await request.post(`${api}/recoltes/${recolte.id}/transitions`, {
    headers: collecteHeaders,
    data: { statutCible: "VALIDEE", version: recolte.version, motif: "OK J08 live" },
  });
  expect(valRes.status()).toBe(200);

  const ressources = await (
    await request.get(`${api}/ressources?size=50`, { headers: logHeaders })
  ).json();
  const ouvrier = ressources.items.find((r: { type: string; statut: string }) => r.type === "OUVRIER" && r.statut === "DISPONIBLE");
  const tracteur = ressources.items.find((r: { type: string; statut: string }) => r.type === "TRACTEUR" && r.statut === "DISPONIBLE");
  const benne = ressources.items.find((r: { type: string; statut: string }) => r.type === "BENNE" && r.statut === "DISPONIBLE");
  const usersMeChef = await (await request.get(`${api}/auth/me`, { headers: chefHeaders })).json();

  const createTour = await request.post(`${api}/tournees`, {
    headers: logHeaders,
    data: {
      code: "T-J08-LIVE",
      debut: "2099-12-15T07:00:00Z",
      fin: "2099-12-15T11:00:00Z",
      recolteIds: [recolte.id],
      chefEquipeId: usersMeChef.id,
      ouvrierIds: [ouvrier.id],
      tracteurIds: [tracteur.id],
      benneIds: [benne.id],
    },
  });
  expect(createTour.status()).toBe(201);
  const tour = await createTour.json();

  const planRes = await request.post(`${api}/tournees/${tour.id}/planifier`, {
    headers: logHeaders,
    data: { version: tour.version },
  });
  expect(planRes.status()).toBe(200);

  // 3. Chef d'équipe : démarrer -> saisir 950 kg -> clôturer
  const tDetail = await (
    await request.get(`${api}/tournees/${tour.id}/terrain`, { headers: chefHeaders })
  ).json();
  const startRes = await request.post(`${api}/tournees/${tour.id}/terrain/transitions`, {
    headers: chefHeaders,
    data: { version: tDetail.version, statut: "EN_COURS" },
  });
  expect(startRes.status()).toBe(200);
  const started = await startRes.json();

  const qtyRes = await request.put(
    `${api}/tournees/${tour.id}/terrain/recoltes/${recolte.id}/quantite`,
    {
      headers: chefHeaders,
      data: { version: started.version, quantiteKg: 950 },
    },
  );
  expect(qtyRes.status()).toBe(200);
  const afterQty = await qtyRes.json();

  const closeRes = await request.post(`${api}/tournees/${tour.id}/terrain/transitions`, {
    headers: chefHeaders,
    data: { version: afterQty.version, statut: "TERMINEE" },
  });
  expect(closeRes.status()).toBe(200);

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
  await expect(page.locator(".module-note[role='status']")).toContainText("950 kg réservés");

  // Relecture API : la récolte est passée à LIVREE
  const recolteAfterRec = await (
    await request.get(`${api}/recoltes/${recolte.id}`, { headers: collecteHeaders })
  ).json();
  expect(recolteAfterRec.statut).toBe("LIVREE");

  // 5. Pesée sur l'UI
  await page.getByRole("button", { name: "Peser ce lot" }).first().click();
  await page.getByLabel("Poids net mesuré (kg)").fill("940");
  await page.getByRole("button", { name: /Enregistrer la pesée/ }).click();
  await expect(page.locator(".module-note[role='status']")).toContainText("940 kg");

  // Relecture API : la récolte est passée à PESEE
  const recolteAfterPesee = await (
    await request.get(`${api}/recoltes/${recolte.id}`, { headers: collecteHeaders })
  ).json();
  expect(recolteAfterPesee.statut).toBe("PESEE");

  // 6. Correction + Qualité via API ou UI puis vérification Dashboard & Alertes
  await page.getByRole("button", { name: "Corriger le poids" }).first().click();
  await page.getByLabel("Nouveau poids net (kg)").fill("960");
  await page.getByLabel("Motif de correction").fill("Ajustement tare benne");
  await page.getByRole("button", { name: "Valider la correction" }).click();
  await expect(page.locator(".module-note[role='status']")).toContainText("940 → 960 kg");

  // Vérification Dashboard réel et Alertes de maturité
  await page.getByRole("navigation").getByRole("link", { name: "Vue générale", exact: true }).click();
  await expect(page.getByText("Tonnage pesé net")).toBeVisible();
  const dashJson = await (
    await request.get(`${api}/dashboard/indicateurs`, { headers: pressoirHeaders })
  ).json();
  expect(dashJson.tonnagePeseNetKg).toBeGreaterThanOrEqual(960);
  expect(dashJson.periode.timezone).toBe("Africa/Tunis");
  expect(dashJson.alertesMaturiteOuvertes).toBeGreaterThanOrEqual(2);

  await page.getByRole("navigation").getByRole("link", { name: "Alertes terrain", exact: true }).click();
  await expect(page.getByText(/Seuil de maturité atteint|Maturité critique/).first()).toBeVisible();
});
