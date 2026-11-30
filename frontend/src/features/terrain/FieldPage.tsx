import { useEffect, useRef, useState, type FormEvent } from "react";
import { Link, useParams } from "react-router-dom";
import { useAuth } from "../../auth/context";
import { LoginForm } from "../../components/LoginForm";
import { Badge, PageHeading, Panel } from "../../components/ui";
import { ApiError } from "../../api/client";
import {
  fieldRequest,
  tourLabels,
  type TourList,
  type FieldDetail,
  type TourStatus,
} from "../../api/terrain";
import { dateTime, number } from "../../lib/format";
import "./field.css";

function useFieldData<T>(token: string, path: string) {
  const { expire } = useAuth();
  const [result, setResult] = useState<{
    path: string;
    data?: T;
    error?: string;
  }>();
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    const controller = new AbortController();

    fieldRequest<T>(token, path, { signal: controller.signal })
      .then((value) => {
        if (!controller.signal.aborted) setResult({ path, data: value });
      })
      .catch((e) => {
        if (controller.signal.aborted) return;
        if (e instanceof ApiError && e.status === 401) expire();
        else setResult({ path, error: e.message });
      });
    return () => controller.abort();
  }, [path, token, attempt, expire]);
  const current = result?.path === path ? result : undefined;
  return {
    data: current?.data,
    error: current?.error ?? "",
    setData: (data: T) => setResult({ path, data }),
    reload: () => {
      setResult(undefined);
      setAttempt((n) => n + 1);
    },
  };
}

function ReadState({ error, retry }: { error: string; retry: () => void }) {
  return error ? (
    <div role="alert">
      {error} <button onClick={retry}>Réessayer</button>
    </div>
  ) : (
    <p role="status">Chargement des tournées…</p>
  );
}

function Tours({ token }: { token: string }) {
  const [page, setPage] = useState(0);
  const { data, error, reload } = useFieldData<TourList>(
    token,
    "/tournees/terrain?page=" + page,
  );
  const items = data?.items;
  return (
    <>
      <PageHeading
        eyebrow="ESPACE TERRAIN"
        title="Mes tournées"
        description="Interventions affectées à votre équipe, en heure de Tunis."
      />
      {!data ? (
        <ReadState error={error} retry={reload} />
      ) : (
        <>
          {!items?.length && <p>Aucune tournée affectée sur cette page.</p>}
          {items?.map((t) => (
            <Panel
              key={t.id}
              title={t.code}
              action={<Badge>{tourLabels[t.statut]}</Badge>}
            >
              <p>
                {dateTime(t.debut)} – {dateTime(t.fin)}
              </p>
              <p>
                {t.etapes
                  .map((e) => e.verger + " · " + e.reference)
                  .join(", ") || "Aucune collecte prévue"}
              </p>
              <p>
                {[...t.tracteurs, ...t.bennes, ...t.equipe].join(", ") ||
                  "Aucune ressource affectée"}
              </p>
              <Link
                className="button"
                to={"/tournees/" + encodeURIComponent(t.id)}
              >
                Ouvrir {t.code}
              </Link>
            </Panel>
          ))}
          {data.totalPages > 1 && (
            <nav aria-label="Pages de tournées">
              <button disabled={!page} onClick={() => setPage(page - 1)}>
                Précédente
              </button>{" "}
              {page + 1} / {data.totalPages}{" "}
              <button
                disabled={page + 1 >= data.totalPages}
                onClick={() => setPage(page + 1)}
              >
                Suivante
              </button>
            </nav>
          )}
        </>
      )}
    </>
  );
}

function TourDetails({ token, id }: { token: string; id: string }) {
  const path = "/tournees/" + encodeURIComponent(id) + "/terrain";
  const { data, setData, error, reload } = useFieldData<FieldDetail>(
    token,
    path,
  );
  const { expire } = useAuth();
  const lock = useRef(false);
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState("");
  const [notice, setNotice] = useState("");
  async function save(
    suffix: string,
    method: string,
    body: object,
    confirmation: string,
  ) {
    if (!data || lock.current || !window.confirm(confirmation)) return;
    lock.current = true;
    setBusy(true);
    setFailure("");
    setNotice("");
    try {
      const updated = await fieldRequest<FieldDetail>(token, path + suffix, {
        method,
        body: JSON.stringify({ ...body, version: data.version }),
      });
      setData(updated);
      setNotice("Opération enregistrée.");
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) expire();
      else if (e instanceof ApiError && "capaciteKg" in e.fieldErrors)
        setFailure(
          "La quantité totale dépasse la capacité des bennes affectées.",
        );
      else
        setFailure(
          e instanceof Error ? e.message : "Enregistrement impossible.",
        );
    } finally {
      lock.current = false;
      setBusy(false);
    }
  }
  function change(statut: TourStatus, label: string) {
    return (
      <button
        disabled={busy || !!failure}
        onClick={() => save("/transitions", "POST", { statut }, label + " ?")}
      >
        {label}
      </button>
    );
  }
  function submit(e: FormEvent<HTMLFormElement>, recolteId: string) {
    e.preventDefault();
    const kg = Number(new FormData(e.currentTarget).get("kg"));
    if (Number.isFinite(kg) && kg > 0)
      void save(
        "/recoltes/" + encodeURIComponent(recolteId) + "/quantite",
        "PUT",
        { quantiteKg: kg },
        "Confirmer le total récolté de " + number(kg) + " kg ?",
      );
  }
  const completed = data?.operations.filter((op) => op.recolteId).length ?? 0;
  return (
    <>
      <Link className="button" to="/tournees">
        Mes tournées
      </Link>
      {!data ? (
        <ReadState error={error} retry={reload} />
      ) : (
        <>
          <PageHeading
            eyebrow="TOURNÉE TERRAIN"
            title={data.code}
            description={
              dateTime(data.debut) + " – " + dateTime(data.fin) + " · Tunis"
            }
          />
          <Badge>{tourLabels[data.statut]}</Badge>
          <Panel title="Équipe et matériel">
            <p>Chef d’équipe · {data.chef}</p>
            <p>Ouvriers · {data.equipe.join(", ") || "Aucun"}</p>
            <p>Tracteurs · {data.tracteurs.join(", ") || "Aucun"}</p>
            <p>Bennes · {data.bennes.join(", ") || "Aucune"}</p>
          </Panel>
          <Panel title="Avancement">
            <p>
              {completed} / {data.etapes.length} collectes renseignées
            </p>
            {data.statut === "PLANIFIEE" &&
              change("EN_COURS", "Démarrer la tournée")}
            {data.statut === "EN_COURS" && (
              <>
                {completed === data.etapes.length &&
                  change("TERMINEE", "Terminer la tournée")}{" "}
                {change("INTERROMPUE", "Interrompre la tournée")}
              </>
            )}
            <p role="status">{notice}</p>
            {failure && (
              <div role="alert">
                {failure}{" "}
                <button
                  onClick={() => {
                    setFailure("");
                    reload();
                  }}
                >
                  Recharger la tournée
                </button>
              </div>
            )}
          </Panel>
          {!data.etapes.length && <p>Aucune récolte affectée.</p>}
          {data.etapes.map((etape) => {
            const op = data.operations.find((o) => o.recolteId === etape.id);
            return (
              <Panel title={etape.verger} key={etape.id}>
                <p>
                  {etape.reference} · {number(etape.estimationKg)} kg estimés
                </p>
                {op?.quantiteKg != null ? (
                  <strong>{number(op.quantiteKg)} kg récoltés</strong>
                ) : data.statut === "EN_COURS" ? (
                  <form
                    className="stack-form"
                    onSubmit={(e) => submit(e, etape.id)}
                  >
                    <label>
                      Quantité récoltée (kg)
                      <input
                        type="number"
                        name="kg"
                        inputMode="decimal"
                        required
                        min="0"
                        step="any"
                        onInput={(e) =>
                          e.currentTarget.setCustomValidity(
                            e.currentTarget.valueAsNumber > 0
                              ? ""
                              : "Saisissez une quantité positive.",
                          )
                        }
                      />
                    </label>
                    <button type="submit" disabled={busy || !!failure}>
                      Enregistrer la quantité
                    </button>
                  </form>
                ) : (
                  <p>Quantité à renseigner</p>
                )}
              </Panel>
            );
          })}
          <Panel title="Historique terrain">
            {!data.operations.length ? (
              <p>Aucune opération enregistrée.</p>
            ) : (
              <ol>
                {data.operations.map((o, i) => (
                  <li key={i}>
                    {dateTime(o.horodatage)} · {o.acteur} ·{" "}
                    {o.quantiteKg == null
                      ? tourLabels[o.statut]
                      : number(o.quantiteKg) +
                        " kg récoltés · " +
                        (data.etapes.find((e) => e.id === o.recolteId)
                          ?.reference ?? o.recolteId)}
                  </li>
                ))}
              </ol>
            )}
          </Panel>
        </>
      )}
    </>
  );
}

export function FieldPage() {
  const { session } = useAuth();
  const { id } = useParams();
  if (!session || session.expired)
    return (
      <section>
        <h1>Connexion terrain</h1>
        <LoginForm />
      </section>
    );
  if (!session.user.roles.includes("CHEF_EQUIPE"))
    return <p role="alert">Cet espace est réservé aux chefs d’équipe.</p>;
  return (
    <div className="field-page" key={session.token}>
      {id ? (
        <TourDetails key={id} token={session.token} id={id} />
      ) : (
        <Tours token={session.token} />
      )}
    </div>
  );
}
