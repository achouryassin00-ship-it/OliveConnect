import { useAuth } from "../auth/context";
import { LoginForm } from "../components/LoginForm";
import { PageHeading, Panel } from "../components/ui";
import { request } from "../features/coordination/requests";
import { useWorkspace } from "../features/coordination/useWorkspace";
import type { ApiPage } from "../types/api";

interface ImportJob {
  id: string;
  nomFichier: string;
  statut: string;
}
const load = (token: string, signal: AbortSignal) =>
  request<ApiPage<ImportJob>>(
    token,
    "/admin/imports?size=20",
    undefined,
    signal,
  );

function ImportHistory({ token }: { token: string }) {
  const { data, error, reload } = useWorkspace(token, load);
  return (
    <Panel title="Derniers imports">
      <button type="button" onClick={reload}>
        Actualiser
      </button>
      {error ? (
        <p role="alert">{error}</p>
      ) : !data ? (
        <p role="status">Chargement…</p>
      ) : data.items.length ? (
        <ul>
          {data.items.map((job) => (
            <li key={job.id}>
              {job.nomFichier} · {job.statut}
            </li>
          ))}
        </ul>
      ) : (
        <p>Aucun import enregistré.</p>
      )}
    </Panel>
  );
}

export function Administration() {
  const { session } = useAuth();
  return (
    <section className="field-page">
      <PageHeading
        title="Administration"
        description="Compte administrateur et suivi des imports de la coopérative."
      />
      {!session || session.expired ? (
        <Panel title="Connexion requise">
          <LoginForm />
        </Panel>
      ) : !session.user.roles.includes("ADMINISTRATEUR") ? (
        <p role="alert">Accès réservé aux administrateurs.</p>
      ) : (
        <>
          <p>
            Connecté en tant que {session.user.name} · {session.user.email}
          </p>
          <ImportHistory key={session.token} token={session.token} />
        </>
      )}
    </section>
  );
}
