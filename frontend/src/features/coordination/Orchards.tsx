import type { FormEvent } from "react";
import { useAuth } from "../../auth/context";
import { LoginForm } from "../../components/LoginForm";
import { Panel, PageHeading } from "../../components/ui";
import { allPages, request } from "./requests";
import { useWorkspace } from "./useWorkspace";
import type { VergerDTO } from "../../types/api";
const load = (token: string, signal: AbortSignal) =>
  allPages<VergerDTO>(token, "/vergers", signal);
export function Orchards() {
  const { session } = useAuth();
  if (!session || session.expired)
    return (
      <section>
        <h1>Connexion aux vergers</h1>
        <LoginForm />
      </section>
    );
  return (
    <OrchardList
      key={session.token}
      token={session.token}
      farmer={session.user.roles.includes("AGRICULTEUR")}
    />
  );
}
function OrchardList({ token, farmer }: { token: string; farmer: boolean }) {
  const { data, busy, notice, error, reload, save } = useWorkspace(token, load);
  function create(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    void save(
      () =>
        request(token, "/vergers", {
          code: f.get("code"),
          nom: f.get("nom"),
          surfaceHa: Number(f.get("surface")),
          latitude: Number(f.get("latitude")),
          longitude: Number(f.get("longitude")),
          sourcePosition: "MANUEL",
        }),
      "Verger enregistré.",
    );
  }
  return (
    <div className="field-page">
      <PageHeading
        title="Vergers"
        description="Vergers enregistrés auprès de la coopérative."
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
      {!data && !error && <p role="status">Chargement des vergers…</p>}
      {data && (
        <>
          <Panel title="Vergers accessibles">
            {!data.length && <p>Aucun verger enregistré.</p>}
            {data.map((v) => (
              <p key={v.id}>
                {v.code} · {v.nom} · {v.surfaceHa} ha
              </p>
            ))}
          </Panel>
          {farmer && (
            <Panel title="Nouveau verger">
              <form className="stack-form" onSubmit={create}>
                <label>
                  Code du verger
                  <input name="code" required minLength={2} maxLength={50} />
                </label>
                <label>
                  Nom du verger
                  <input name="nom" required minLength={2} maxLength={150} />
                </label>
                <label>
                  Surface (ha)
                  <input
                    name="surface"
                    type="number"
                    step="any"
                    min="0"
                    required
                  />
                </label>
                <label>
                  Latitude
                  <input
                    name="latitude"
                    type="number"
                    step="any"
                    min="34.3"
                    max="35.4"
                    required
                  />
                </label>
                <label>
                  Longitude
                  <input
                    name="longitude"
                    type="number"
                    step="any"
                    min="9.8"
                    max="11.2"
                    required
                  />
                </label>
                <button type="submit" disabled={busy}>
                  Enregistrer le verger
                </button>
              </form>
            </Panel>
          )}
        </>
      )}
    </div>
  );
}
