import { useCallback, useEffect, useState } from "react";
import { useAuth } from "../../auth/context";
import { LoginForm } from "../../components/LoginForm";
import { Badge, PageHeading, Panel } from "../../components/ui";
import { ApiError } from "../../api/client";
import {
  declencherVerificationMaturiteApi,
  getAlertes,
  traiterAlerteApi,
  type AlerteDTO,
} from "../../api/pressoir";
import { dateTime } from "../../lib/format";
import "../terrain/field.css";

export function AlertsPage() {
  const { session, expire } = useAuth();
  const [alertes, setAlertes] = useState<AlerteDTO[]>([]);
  const [statutFilter, setStatutFilter] = useState<"" | "OUVERTE" | "TRAITEE">("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busyId, setBusyId] = useState<string | null>(null);
  const [reloadTick, setReloadTick] = useState(0);

  const token = session?.token;
  const canTrigger = Boolean(
    session?.user.roles.some((r) => r === "ADMINISTRATEUR" || r === "RESPONSABLE_COLLECTE"),
  );

  const load = useCallback(() => {
    setLoading(true);
    setReloadTick((t) => t + 1);
  }, []);

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    getAlertes(token, statutFilter)
      .then((page) => {
        if (cancelled) return;
        setAlertes(page.items);
        setError("");
      })
      .catch((e) => {
        if (cancelled) return;
        if (e instanceof ApiError && e.status === 401) expire();
        else setError(e instanceof Error ? e.message : "Chargement impossible.");
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [token, statutFilter, reloadTick, expire]);

  if (!token) {
    return (
      <div className="field-page">
        <PageHeading
          eyebrow="ALERTES DE MATURITÉ"
          title="Alertes terrain & maturité"
          description="Connectez-vous pour consulter les alertes persistées."
        />
        <Panel title="Connexion requise">
          <LoginForm />
        </Panel>
      </div>
    );
  }

  async function traiter(a: AlerteDTO) {
    if (!token || busyId) return;
    setBusyId(a.id);
    setError("");
    setNotice("");
    try {
      const updated = await traiterAlerteApi(token, a.id, a.version, "Alerte prise en compte");
      setNotice(`Alerte ${updated.parcelleNom} marquée comme traitée.`);
      await load();
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) expire();
      else setError(e instanceof Error ? e.message : "Action refusée.");
    } finally {
      setBusyId(null);
    }
  }

  async function triggerCheck() {
    if (!token) return;
    setError("");
    setNotice("");
    try {
      const res = await declencherVerificationMaturiteApi(token);
      setNotice(`Vérification terminée : ${res.alertesCreees} nouvelle(s) alerte(s).`);
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Déclenchement impossible.");
    }
  }

  return (
    <div className="field-page">
      <PageHeading
        eyebrow="SURVEILLANCE AGRONOMIQUE"
        title="Alertes automatiques de maturité"
        description="Détection planifiée sur les parcelles dépassant le seuil de maturité de leur variété."
        action={
          <div style={{ display: "flex", gap: "0.5rem", flexWrap: "wrap" }}>
            <select
              aria-label="Filtrer par statut"
              value={statutFilter}
              onChange={(e) => setStatutFilter(e.target.value as "" | "OUVERTE" | "TRAITEE")}
            >
              <option value="">Tous les statuts</option>
              <option value="OUVERTE">Ouvertes</option>
              <option value="TRAITEE">Traitées</option>
            </select>
            {canTrigger && (
              <button type="button" className="button" onClick={() => void triggerCheck()}>
                Vérifier maintenant
              </button>
            )}
          </div>
        }
      />

      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      {notice && (
        <p className="module-note" role="status">
          {notice}
        </p>
      )}

      {loading ? (
        <p role="status">Chargement des alertes…</p>
      ) : alertes.length === 0 ? (
        <Panel title="Aucune alerte">
          <p className="muted">Aucune alerte ne correspond aux filtres sélectionnés.</p>
        </Panel>
      ) : (
        <Panel title={`Alertes (${alertes.length})`}>
          {alertes.map((a) => (
            <article key={a.id} className="list-item" style={{ display: "grid", gap: "0.4rem" }}>
              <div style={{ display: "flex", justifyContent: "space-between", flexWrap: "wrap", gap: "0.5rem" }}>
                <strong>{a.titre}</strong>
                <div style={{ display: "flex", gap: "0.4rem" }}>
                  <Badge tone={a.severite === "URGENTE" ? "red" : "amber"}>{a.severite}</Badge>
                  <Badge tone={a.statut === "OUVERTE" ? "amber" : "green"}>{a.statut}</Badge>
                </div>
              </div>
              <p>{a.message}</p>
              <small className="muted">
                {a.vergerNom} · {a.parcelleNom} ({a.varieteCode}) · Détectée le {dateTime(a.horodatageDetection)}
              </small>
              {a.statut === "OUVERTE" && (
                <button
                  type="button"
                  className="button secondary"
                  disabled={busyId === a.id}
                  onClick={() => void traiter(a)}
                >
                  {busyId === a.id ? "Traitement…" : "Marquer comme traitée"}
                </button>
              )}
              {a.statut === "TRAITEE" && a.traiteeParNom && (
                <small>
                  Traitée par {a.traiteeParNom} le {a.horodatageTraitement ? dateTime(a.horodatageTraitement) : "—"}
                </small>
              )}
            </article>
          ))}
        </Panel>
      )}
    </div>
  );
}
