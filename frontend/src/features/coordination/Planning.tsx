import { useCallback, useState, type FormEvent } from "react";
import { useAuth } from "../../auth/context";
import { LoginForm } from "../../components/LoginForm";
import { PageHeading, Panel } from "../../components/ui";
import type { RecolteDTO } from "../../types/api";
import { dateTime } from "../../lib/format";
import { allPages, request } from "./requests";
import { useWorkspace } from "./useWorkspace";

interface Resource {
  id: string;
  type: string;
  code: string;
  libelle: string;
  statut: string;
}
interface Tour {
  id: string;
  code: string;
  statut: string;
  version: number;
  debut: string;
  recolteIds: string[];
}
interface Chef {
  id: string;
  nom: string;
}

export function Planning() {
  const { session } = useAuth();
  if (!session || session.expired)
    return (
      <section>
        <h1>Connexion à la planification</h1>
        <LoginForm />
      </section>
    );
  const manager = session.user.roles.some(
    (r) => r === "ADMINISTRATEUR" || r === "RESPONSABLE_COLLECTE",
  );
  if (!manager && !session.user.roles.includes("RESPONSABLE_LOGISTIQUE"))
    return <p role="alert">La planification est réservée aux responsables.</p>;
  return (
    <PlanningWorkspace
      key={session.token}
      token={session.token}
      manager={manager}
    />
  );
}

function PlanningWorkspace({
  token,
  manager,
}: {
  token: string;
  manager: boolean;
}) {
  const load = useCallback(
    async (auth: string, signal: AbortSignal) => {
      const [harvests, resources, tours, chefs] = await Promise.all([
        manager
          ? allPages<RecolteDTO>(auth, "/recoltes", signal)
          : Promise.resolve([]),
        allPages<Resource>(auth, "/ressources?statut=DISPONIBLE", signal),
        allPages<Tour>(auth, "/tournees", signal),
        request<Chef[]>(auth, "/tournees/chefs", undefined, signal),
      ]);
      return { harvests, resources, tours, chefs };
    },
    [manager],
  );
  const { data, busy, error, notice, reload, save } = useWorkspace(token, load);
  const eligible = data?.harvests.filter(
    (h) =>
      h.statut === "VALIDEE" &&
      !data.tours.some(
        (t) =>
          ["BROUILLON", "PLANIFIEE", "EN_COURS"].includes(t.statut) &&
          t.recolteIds.includes(h.id),
      ),
  );
  const [order, setOrder] = useState("urgence");
  const [harvestId, setHarvestId] = useState("");
  const selected = eligible?.find((h) => h.id === harvestId) ?? eligible?.[0];
  const pending =
    data?.harvests
      .filter((h) => h.statut === "DEMANDEE")
      .sort((a, b) => {
        const priority = Number(b.urgent) - Number(a.urgent);
        const date = a.dateSouhaitee.localeCompare(b.dateSouhaitee);
        return (
          (order === "urgence" ? priority || date : date || priority) ||
          a.reference.localeCompare(b.reference)
        );
      }) ?? [];
  function draft(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    const instant = (key: string) =>
      new Date(String(f.get(key)) + ":00+01:00").toISOString();
    const missing = ["OUVRIER", "TRACTEUR", "BENNE"].find(
      (type) => !f.has(type),
    );
    if (missing) {
      const input = e.currentTarget.querySelector<HTMLInputElement>(
        'input[name="' + missing + '"]',
      );
      if (input) {
        input.setCustomValidity(
          "Sélectionnez au moins une ressource de ce type.",
        );
        input.reportValidity();
        input.setCustomValidity("");
      }
      return;
    }
    void save(
      () =>
        request(token, "/tournees", {
          code: f.get("code"),
          debut: instant("debut"),
          fin: instant("fin"),
          chefEquipeId: f.get("chef"),
          recolteIds: [f.get("recolte")],
          ouvrierIds: f.getAll("OUVRIER"),
          tracteurIds: f.getAll("TRACTEUR"),
          benneIds: f.getAll("BENNE"),
        }),
      "Brouillon de tournée enregistré.",
    );
  }
  return (
    <div className="field-page">
      <PageHeading
        title="Planification"
        description="Valider les collectes, affecter une équipe et confirmer les tournées."
      />
      {error && (
        <p role="alert">
          {error}{" "}
          <button type="button" onClick={reload}>
            Recharger
          </button>
        </p>
      )}
      {notice && <p role="status">{notice}</p>}
      {!data && !error && <p role="status">Chargement du planning…</p>}
      {data && (
        <>
          {manager && (
            <Panel title="Demandes à examiner">
              <label>
                Trier les demandes
                <select
                  value={order}
                  onChange={(e) => setOrder(e.target.value)}
                >
                  <option value="urgence">
                    Urgentes en premier, puis date souhaitée
                  </option>
                  <option value="date">
                    Date souhaitée la plus proche, puis urgence
                  </option>
                </select>
              </label>
              {!pending.length && <p>Aucune demande en attente.</p>}
              {pending.map((h) => (
                <div key={h.id}>
                  <p>
                    {h.reference} · {h.vergerNom} · {h.dateSouhaitee} ·{" "}
                    {h.quantiteEstimeeKg ?? "—"} kg estimés ·{" "}
                    {h.urgent ? "Urgente" : "Normale"}
                  </p>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() =>
                      save(
                        () =>
                          request(token, "/recoltes/" + h.id + "/transitions", {
                            statutCible: "VALIDEE",
                            version: h.version,
                          }),
                        "Demande validée.",
                      )
                    }
                  >
                    Approuver {h.reference}
                  </button>
                </div>
              ))}
            </Panel>
          )}
          {manager && (
            <Panel title="Affecter les ressources">
              {selected && eligible ? (
                <form key={selected.id} className="stack-form" onSubmit={draft}>
                  <label>
                    Collecte validée
                    <select
                      name="recolte"
                      value={selected.id}
                      onChange={(e) => setHarvestId(e.target.value)}
                      required
                    >
                      {eligible.map((h) => (
                        <option key={h.id} value={h.id}>
                          {h.reference} · {h.vergerNom}
                        </option>
                      ))}
                    </select>
                  </label>
                  <label>
                    Code de tournée
                    <input
                      defaultValue={("T-" + selected.reference).slice(0, 50)}
                      name="code"
                      minLength={2}
                      maxLength={50}
                      required
                    />
                  </label>
                  <label>
                    Début (heure de Tunis)
                    <input
                      type="datetime-local"
                      name="debut"
                      defaultValue={selected.dateSouhaitee + "T07:00"}
                      required
                    />
                  </label>
                  <label>
                    Fin (heure de Tunis)
                    <input
                      type="datetime-local"
                      name="fin"
                      defaultValue={selected.dateSouhaitee + "T12:00"}
                      required
                    />
                  </label>
                  <label>
                    Chef d’équipe
                    <select name="chef" required>
                      {data.chefs.map((c) => (
                        <option key={c.id} value={c.id}>
                          {c.nom}
                        </option>
                      ))}
                    </select>
                  </label>
                  {(["OUVRIER", "TRACTEUR", "BENNE"] as const).map(
                    (type, i) => (
                      <fieldset key={type}>
                        <legend>
                          {["Ouvriers", "Tracteurs", "Bennes"][i]}
                        </legend>
                        {data.resources
                          .filter((r) => r.type === type)
                          .map((r, index) => (
                            <label key={r.id}>
                              <input
                                type="checkbox"
                                defaultChecked={index === 0}
                                name={type}
                                value={r.id}
                              />{" "}
                              {r.code} · {r.libelle}
                            </label>
                          ))}
                      </fieldset>
                    ),
                  )}
                  <button
                    type="submit"
                    disabled={
                      busy ||
                      !data.chefs.length ||
                      ["OUVRIER", "TRACTEUR", "BENNE"].some(
                        (type) => !data.resources.some((r) => r.type === type),
                      )
                    }
                  >
                    Créer le brouillon
                  </button>
                </form>
              ) : (
                <p>Aucune collecte validée disponible.</p>
              )}
            </Panel>
          )}
          <Panel title="Tournées enregistrées">
            {!data.tours.length && <p>Aucune tournée.</p>}
            {data.tours.map((t) => (
              <div key={t.id}>
                <p>
                  {t.code} · {dateTime(t.debut)} · {t.statut}
                </p>
                {t.statut === "BROUILLON" && (
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() =>
                      save(
                        () =>
                          request(token, "/tournees/" + t.id + "/planifier", {
                            version: t.version,
                          }),
                        "Tournée planifiée.",
                      )
                    }
                  >
                    Planifier {t.code}
                  </button>
                )}
              </div>
            ))}
          </Panel>
        </>
      )}
    </div>
  );
}
