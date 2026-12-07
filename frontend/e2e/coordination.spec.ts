import { expect, test, type Page } from "@playwright/test";

test.use({ baseURL: "http://127.0.0.1:5174" });

async function login(page: Page, role: string, path: string) {
  const user = {
    id: "1",
    name: "Compte test",
    email: "test@example.test",
    active: true,
    roles: [role],
  };
  await page.route("**/api/auth/login", (r) =>
    r.fulfill({ json: { token: "test", user } }),
  );
  await page.route("**/api/auth/me", (r) => r.fulfill({ json: user }));
  await page.goto(path);
  await page.getByLabel("Adresse e-mail").fill(user.email);
  await page.getByLabel("Mot de passe").fill("mot-de-passe");
  await page.getByRole("button", { name: "Se connecter" }).click();
}

test("trie les demandes et prépare le brouillon de la collecte choisie", async ({
  page,
}) => {
  const harvest = (
    id: string,
    day: string,
    urgent: boolean,
    statut: string,
  ) => ({ id, reference: id, dateSouhaitee: day, urgent, statut });
  const items = [
    harvest("A", "2099-01-10", false, "DEMANDEE"),
    harvest("B", "2099-01-11", true, "DEMANDEE"),
    harvest("C", "2099-01-10", false, "VALIDEE"),
    harvest("D", "2099-01-11", false, "VALIDEE"),
  ];
  await page.route("**/api/recoltes?*", (r) =>
    r.fulfill({ json: { items, totalPages: 1 } }),
  );
  await page.route("**/api/ressources?*", (r) =>
    r.fulfill({
      json: {
        items: ["OUVRIER", "TRACTEUR", "BENNE"].map((type) => ({
          id: type,
          type,
          code: type,
        })),
        totalPages: 1,
      },
    }),
  );
  await page.route("**/api/tournees?*", (r) =>
    r.fulfill({ json: { items: [], totalPages: 0 } }),
  );
  await page.route("**/api/tournees/chefs", (r) =>
    r.fulfill({ json: [{ id: "chef", nom: "Chef" }] }),
  );
  await login(page, "RESPONSABLE_COLLECTE", "/planification");
  const approvals = page.getByRole("button", { name: /Approuver/ });
  await expect(approvals.first()).toHaveText("Approuver B");
  await page.getByLabel("Trier les demandes").selectOption("date");
  await expect(approvals.first()).toHaveText("Approuver A");
  await page.getByLabel("Collecte validée").selectOption("D");
  await expect(page.getByLabel("Code de tournée")).toHaveValue("T-D");
  await expect(page.getByLabel("Début (heure de Tunis)")).toHaveValue(
    "2099-01-11T07:00",
  );
  await expect(page.getByRole("checkbox", { name: "BENNE" })).toBeChecked();
});

test("localise un nouveau verger et réserve le journal aux administrateurs", async ({
  page,
}) => {
  await page.route("**/api/vergers?*", (r) =>
    r.fulfill({ json: { items: [], totalPages: 0 } }),
  );
  await page.route("https://tile.openstreetmap.org/**", (r) => r.abort());
  await login(page, "AGRICULTEUR", "/vergers");
  await page
    .getByRole("region", { name: "Position du nouveau verger" })
    .click();
  await expect(page.getByLabel("Latitude", { exact: true })).toHaveValue(
    /^34\./,
  );
  await expect(page.getByLabel("Longitude", { exact: true })).toHaveValue(
    /^10\./,
  );
  await page.getByRole("link", { name: "Administration" }).click();
  await expect(page.getByRole("alert")).toContainText(
    "réservé aux administrateurs",
  );
});

test("charge les imports et envoie le filtre de catégorie à l’API", async ({
  page,
}) => {
  await page.route("**/api/admin/imports?*", (r) =>
    r.fulfill({
      json: {
        items: [{ id: "1", nomFichier: "vergers.csv", statut: "TERMINE" }],
      },
    }),
  );
  await login(page, "ADMINISTRATEUR", "/administration");
  await expect(page.getByText(/vergers\.csv/)).toBeVisible();
  await page.route("**/api/alertes?*", (r) =>
    r.fulfill({ json: { items: [] } }),
  );
  await page.getByRole("link", { name: /Alertes/ }).click();
  const filtered = page.waitForRequest(
    (req) => new URL(req.url()).searchParams.get("categorie") === "ECART_POIDS",
  );
  await page.getByLabel("Filtrer par catégorie").selectOption("ECART_POIDS");
  await filtered;
});
