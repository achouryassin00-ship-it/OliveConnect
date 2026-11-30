import { test, expect } from "@playwright/test";

test.use({
  baseURL: "http://127.0.0.1:5174",
  viewport: { width: 360, height: 780 },
});

test("chargement, panne réseau et reprise sur une liste vide", async ({
  page,
}) => {
  const user = {
    id: "chef",
    name: "Chef test",
    roles: ["CHEF_EQUIPE"],
    active: true,
    email: "chef@example.test",
  };
  await page.route("**/api/auth/login", (route) =>
    route.fulfill({ json: { token: "test", user } }),
  );
  await page.route("**/api/auth/me", (route) => route.fulfill({ json: user }));
  let release!: () => void;
  const pending = new Promise<void>((resolve) => {
    release = resolve;
  });
  let online = false;
  await page.route("**/api/tournees/terrain?*", async (route) => {
    if (!online) {
      await pending;

      await route.abort("failed");
    } else await route.fulfill({ json: { items: [], totalPages: 0 } });
  });
  await page.goto("/tournees");
  await page.getByLabel("Adresse e-mail").fill(user.email);
  await page.getByLabel("Mot de passe").fill("test");
  await page.getByRole("button", { name: "Se connecter" }).click();
  await expect(page.getByText("Chargement des tournées…")).toBeVisible();
  release();
  await expect(page.getByRole("alert")).toContainText("Impossible de joindre");
  online = true;
  await page.getByRole("button", { name: "Réessayer" }).click();
  await expect(
    page.getByText("Aucune tournée affectée sur cette page."),
  ).toBeVisible();
});
