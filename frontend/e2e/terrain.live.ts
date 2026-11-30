import { test, expect } from "@playwright/test";
import process from "node:process";
import type { FieldDetail, TourList } from "../src/api/terrain";

test("tournée terrain réelle sur mobile, erreurs HTTP et relecture MongoDB", async ({
  page,
  request,
}) => {
  const password = process.env.J05_TEST_PASSWORD;
  if (!password) throw new Error("Lancer scripts/verify-live.py");
  const email = "chef@oliveconnect.tn";
  const api = "http://127.0.0.1:8085/api";
  async function login(account: string) {
    const response = await request.post(api + "/auth/login", {
      data: { email: account, password },
    });
    expect(response.ok()).toBeTruthy();
    return { Authorization: "Bearer " + (await response.json()).token };
  }
  const headers = await login(email);
  const list: TourList = await (
    await request.get(api + "/tournees/terrain", { headers })
  ).json();
  const tour = list.items.find((t) => t.code === "T-001")!;
  const path = api + "/tournees/" + tour.id + "/terrain";
  const transition = path + "/transitions";
  const quantity = path + "/recoltes/" + tour.etapes[0].id + "/quantite";
  const read = async (): Promise<FieldDetail> =>
    (await request.get(path, { headers })).json();
  const start = { version: (await read()).version, statut: "EN_COURS" };
  expect((await request.post(transition, { data: start })).status()).toBe(401);
  expect(
    (
      await request.post(transition, {
        headers: await login("ali.benmbarek@sfax.tn"),
        data: start,
      })
    ).status(),
  ).toBe(403);
  expect(
    (
      await request.get(api + "/tournees/absente/terrain", { headers })
    ).status(),
  ).toBe(404);
  await page.setViewportSize({ width: 360, height: 780 });
  await page.goto("/connexion");
  await page.getByLabel("Adresse e-mail").fill(email);
  await page.getByLabel("Mot de passe").fill(password);
  await page.getByRole("button", { name: "Se connecter" }).click();
  await page.getByRole("link", { name: "Ouvrir T-001" }).click();
  page.on("dialog", (dialog) => dialog.accept());
  await page.getByRole("button", { name: "Démarrer la tournée" }).click();
  const kg = page.getByLabel("Quantité récoltée (kg)");
  await expect(kg).toBeVisible();
  const version = (await read()).version;
  expect(
    (
      await request.post(transition, {
        headers,
        data: { version, statut: "TERMINEE" },
      })
    ).status(),
  ).toBe(409);
  for (const invalid of [0, -1, null, "abc", "NaN"]) {
    expect(
      (
        await request.put(quantity, {
          headers,
          data: { version, quantiteKg: invalid },
        })
      ).status(),
    ).toBe(400);
  }
  await kg.fill("0");
  await page.getByRole("button", { name: "Enregistrer la quantité" }).click();
  await expect(kg).toBeFocused();
  await kg.fill("825.5");
  await page.getByRole("button", { name: "Enregistrer la quantité" }).click();
  await expect(
    page.getByRole("button", { name: "Terminer la tournée" }),
  ).toBeVisible();
  for (const v of [version, (await read()).version]) {
    expect(
      (
        await request.put(quantity, {
          headers,
          data: { version: v, quantiteKg: 825.5 },
        })
      ).status(),
    ).toBe(409);
  }
  await page.getByRole("button", { name: "Terminer la tournée" }).click();
  await expect(page.locator(".field-page > .badge")).toHaveText("Terminée");
  const saved = await read();
  expect(saved.operations).toHaveLength(3);
  expect(saved.operations[1].quantiteKg).toBe(825.5);
  expect(
    (
      await request.post(transition, {
        headers,
        data: { version: saved.version, statut: "TERMINEE" },
      })
    ).status(),
  ).toBe(409);
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= window.innerWidth,
    ),
  ).toBeTruthy();
});
