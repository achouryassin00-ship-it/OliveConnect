import { useCallback, useEffect, useState, type FormEvent } from "react";
import { useAuth } from "../../auth/context";
import { LoginForm } from "../../components/LoginForm";
import { Badge, PageHeading, Panel } from "../../components/ui";
import { ApiError } from "../../api/client";
import {
  pressoirRequest,
  type OrientationPressoirDTO,
  type PeseeDTO,
  type PressoirDTO,
  type PressoirHistoriqueItemDTO,
  type ReceptionDTO,
  type TourneeEligibleDTO,
} from "../../api/pressoir";
import type { ApiPage } from "../../types/api";
import { dateTime, number } from "../../lib/format";
import "../terrain/field.css";

function newIdempotencyKey() {
  if (typeof crypto.randomUUID === "function") return crypto.randomUUID();
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  return Array.from(bytes, (byte) => byte.toString(16).padStart(2, "0")).join("");
}

export function PressoirPage() {
  const { session, expire } = useAuth();
  const [pressoirs, setPressoirs] = useState<PressoirDTO[]>([]);
  const [eligibles, setEligibles] = useState<TourneeEligibleDTO[]>([]);
  const [receptions, setReceptions] = useState<ReceptionDTO[]>([]);
  const [pesees, setPesees] = useState<PeseeDTO[]>([]);
  const [historique, setHistorique] = useState<PressoirHistoriqueItemDTO[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busy, setBusy] = useState(false);

  // Formulaire réception
  const [selectedTourneeId, setSelectedTourneeId] = useState("");
  const [selectedPressoirId, setSelectedPressoirId] = useState("");
  const [observationsRec, setObservationsRec] = useState("");
  const [orientation, setOrientation] = useState<OrientationPressoirDTO | null>(null);
  const [recIdemKey, setRecIdemKey] = useState(() => newIdempotencyKey());

  // Formulaire pesée
  const [weighReceptionId, setWeighReceptionId] = useState("");
  const [weighRecolteId, setWeighRecolteId] = useState("");
  const [poidsNetKg, setPoidsNetKg] = useState("");
  const [motifEcart, setMotifEcart] = useState("");
  const [confirmEcart, setConfirmEcart] = useState(false);
  const [pesIdemKey, setPesIdemKey] = useState(() => newIdempotencyKey());

  // Formulaire correction
  const [corrPeseeId, setCorrPeseeId] = useState("");
  const [corrPoidsKg, setCorrPoidsKg] = useState("");
  const [corrMotif, setCorrMotif] = useState("");

  // Formulaire qualité
  const [qualPeseeId, setQualPeseeId] = useState("");
  const [qualGrade, setQualGrade] = useState<"EXTRA_VIERGE" | "VIERGE" | "COURANTE" | "LAMPANTE">("EXTRA_VIERGE");
  const [qualAcidite, setQualAcidite] = useState("0.4");
  const [qualHumidite, setQualHumidite] = useState("44");
  const [qualMaturite, setQualMaturite] = useState("0.72");
  const [qualRendement, setQualRendement] = useState("21.0");
  const [qualObs, setQualObs] = useState("");
  const [reloadTick, setReloadTick] = useState(0);

  const token = session?.token;

  const loadAll = useCallback(() => {
    setLoading(true);
    setReloadTick((t) => t + 1);
  }, []);

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    Promise.all([
      pressoirRequest<PressoirDTO[]>(token, "/pressoir/pressoirs"),
      pressoirRequest<TourneeEligibleDTO[]>(token, "/pressoir/tournees-eligibles"),
      pressoirRequest<ApiPage<ReceptionDTO>>(token, "/pressoir/receptions?size=20"),
      pressoirRequest<ApiPage<PeseeDTO>>(token, "/pressoir/pesees?size=20"),
      pressoirRequest<ApiPage<PressoirHistoriqueItemDTO>>(token, "/pressoir/historique?size=30"),
    ])
      .then(([prs, eli, rcpPage, pesPage, histPage]) => {
        if (cancelled) return;
        setPressoirs(prs);
        setEligibles(eli);
        setReceptions(rcpPage.items);
        setPesees(pesPage.items);
        setHistorique(histPage.items);
        setError("");
        setSelectedPressoirId((prev) => prev || (prs[0]?.id ?? ""));
        setSelectedTourneeId((prev) => prev || (eli[0]?.id ?? ""));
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
  }, [token, reloadTick, expire]);

  if (!token) {
    return (
      <div className="field-page">
        <PageHeading
          eyebrow="ESPACE PRESSOIR"
          title="Réception et pesée au pressoir"
          description="Connectez-vous avec votre compte Responsable Pressoir."
        />
        <Panel title="Connexion requise">
          <LoginForm />
        </Panel>
      </div>
    );
  }

  async function suggestPressoir() {
    if (!token || !selectedTourneeId) return;
    setError("");
    try {
      const res = await pressoirRequest<OrientationPressoirDTO>(
        token,
        `/pressoir/orientation?tourneeId=${encodeURIComponent(selectedTourneeId)}`,
      );
      setOrientation(res);
      if (res.recommande) {
        setSelectedPressoirId(res.recommande.pressoirId);
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : "Orientation impossible.");
    }
  }

  async function submitReception(e: FormEvent) {
    e.preventDefault();
    if (!token || busy || !selectedPressoirId || !selectedTourneeId) return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const created = await pressoirRequest<ReceptionDTO>(token, "/pressoir/receptions", {
        method: "POST",
        headers: { "Idempotency-Key": recIdemKey },
        body: JSON.stringify({
          pressoirId: selectedPressoirId,
          tourneeId: selectedTourneeId,
          observations: observationsRec || null,
        }),
      });
      setNotice(`Réception ${created.reference} enregistrée (${created.quantiteDeclareeTotaleKg} kg réservés).`);
      setObservationsRec("");
      setOrientation(null);
      setSelectedTourneeId("");
      setRecIdemKey(newIdempotencyKey());
      await loadAll();
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) expire();
      else setError(err instanceof Error ? err.message : "Réception refusée.");
    } finally {
      setBusy(false);
    }
  }

  async function submitPesee(e: FormEvent) {
    e.preventDefault();
    if (!token || busy || !weighReceptionId) return;
    const net = Number(poidsNetKg.replace(",", "."));
    if (!Number.isFinite(net) || net <= 0) {
      setError("Indiquez un poids net positif en kilogrammes.");
      return;
    }
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const created = await pressoirRequest<PeseeDTO>(
        token,
        `/pressoir/receptions/${encodeURIComponent(weighReceptionId)}/pesees`,
        {
          method: "POST",
          headers: { "Idempotency-Key": pesIdemKey },
          body: JSON.stringify({
            recolteId: weighRecolteId || null,
            poidsNetKg: net,
            unite: "KG",
            motifEcart: motifEcart || null,
            confirmationEcart: confirmEcart,
          }),
        },
      );
      setNotice(`Pesée ${created.reference} enregistrée : ${created.poidsNetKg} kg (${created.niveauEcart}).`);
      setWeighReceptionId("");
      setWeighRecolteId("");
      setPoidsNetKg("");
      setMotifEcart("");
      setConfirmEcart(false);
      setPesIdemKey(newIdempotencyKey());
      await loadAll();
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) expire();
      else setError(err instanceof Error ? err.message : "Pesée refusée.");
    } finally {
      setBusy(false);
    }
  }

  async function submitCorrection(e: FormEvent) {
    e.preventDefault();
    if (!token || busy || !corrPeseeId) return;
    const pesee = pesees.find((p) => p.id === corrPeseeId);
    if (!pesee) return;
    const nouveau = Number(corrPoidsKg.replace(",", "."));
    if (!Number.isFinite(nouveau) || nouveau <= 0) {
      setError("Indiquez un nouveau poids net positif.");
      return;
    }
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const updated = await pressoirRequest<PeseeDTO>(
        token,
        `/pressoir/pesees/${encodeURIComponent(corrPeseeId)}/corriger`,
        {
          method: "POST",
          body: JSON.stringify({
            nouveauPoidsNetKg: nouveau,
            unite: "KG",
            motif: corrMotif,
            confirmationEcart: true,
            version: pesee.version,
          }),
        },
      );
      setNotice(`Correction tracée sur ${updated.reference} : ${updated.poidsInitialKg} → ${updated.poidsNetKg} kg.`);
      setCorrPeseeId("");
      setCorrPoidsKg("");
      setCorrMotif("");
      await loadAll();
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) expire();
      else setError(err instanceof Error ? err.message : "Correction refusée.");
    } finally {
      setBusy(false);
    }
  }

  async function submitQualite(e: FormEvent) {
    e.preventDefault();
    if (!token || busy || !qualPeseeId) return;
    const pesee = pesees.find((p) => p.id === qualPeseeId);
    if (!pesee) return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const updated = await pressoirRequest<PeseeDTO>(
        token,
        `/pressoir/pesees/${encodeURIComponent(qualPeseeId)}/qualite`,
        {
          method: "PUT",
          body: JSON.stringify({
            grade: qualGrade,
            tauxAciditePct: qualAcidite ? Number(qualAcidite) : null,
            tauxHumiditePct: qualHumidite ? Number(qualHumidite) : null,
            indiceMaturite: qualMaturite ? Number(qualMaturite) : null,
            rendementHuileEstimePct: qualRendement ? Number(qualRendement) : null,
            observations: qualObs || null,
            version: pesee.version,
          }),
        },
      );
      setNotice(`Qualité ${updated.qualite?.grade} enregistrée sur ${updated.reference}.`);
      setQualPeseeId("");
      setQualObs("");
      await loadAll();
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) expire();
      else setError(err instanceof Error ? err.message : "Saisie qualité refusée.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="field-page">
      <PageHeading
        eyebrow="ESPACE PRESSOIR · JOUR 8"
        title="Réception, pesée & qualité"
        description="Contrôle atomique des capacités, traçabilité des écarts et historique complet."
        action={
          <button className="button secondary" type="button" onClick={() => void loadAll()} disabled={loading}>
            Actualiser
          </button>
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
        <p role="status">Chargement des données pressoir…</p>
      ) : (
        <>
          <Panel title="Capacités des pressoirs">
            <div className="card-grid">
              {pressoirs.map((p) => (
                <article key={p.id} className="metric">
                  <div className="metric-top">
                    <span>{p.code}</span>
                    <Badge tone={p.statut === "OUVERT" ? "green" : "amber"}>{p.statut}</Badge>
                  </div>
                  <strong>{number(p.capaciteDisponibleKg)} kg libres</strong>
                  <small>
                    {p.nom} · utilisé {number(p.capaciteUtiliseeKg)} / {number(p.capaciteTotaleKg)} kg
                  </small>
                </article>
              ))}
            </div>
          </Panel>

          <Panel title="Nouvelle réception de tournée">
            {eligibles.length === 0 ? (
              <p className="muted">Aucune tournée terminée ou interrompue en attente de réception.</p>
            ) : (
              <form className="stack-form" onSubmit={submitReception}>
                <label>
                  Tournée éligible
                  <select value={selectedTourneeId} onChange={(e) => setSelectedTourneeId(e.target.value)} required>
                    <option value="">Sélectionner…</option>
                    {eligibles.map((t) => (
                      <option key={t.id} value={t.id}>
                        {t.code} ({t.statut}) · {number(t.quantiteDeclareeTotaleKg)} kg déclarés
                        {t.tourneePartielle ? " · Partielle" : ""}
                      </option>
                    ))}
                  </select>
                </label>

                <div style={{ display: "flex", gap: "0.5rem", flexWrap: "wrap" }}>
                  <button type="button" className="button secondary" onClick={() => void suggestPressoir()}>
                    Recommander le meilleur pressoir
                  </button>
                </div>

                {orientation?.recommande && (
                  <p className="muted">
                    Recommandé : <strong>{orientation.recommande.code}</strong> ({orientation.recommande.nom},
                    {" "}{orientation.recommande.distanceKm} km, {number(orientation.recommande.capaciteDisponibleKg)} kg dispo)
                  </p>
                )}

                <label>
                  Pressoir destinataire
                  <select value={selectedPressoirId} onChange={(e) => setSelectedPressoirId(e.target.value)} required>
                    {pressoirs.map((p) => (
                      <option key={p.id} value={p.id}>
                        {p.code} · {p.nom} ({number(p.capaciteDisponibleKg)} kg dispo)
                      </option>
                    ))}
                  </select>
                </label>

                <label>
                  Observations
                  <input
                    value={observationsRec}
                    onChange={(e) => setObservationsRec(e.target.value)}
                    placeholder="Contrôle visuel à l’arrivée…"
                    maxLength={500}
                  />
                </label>

                <button type="submit" disabled={busy}>
                  {busy ? "Enregistrement…" : "Confirmer la réception (passage à LIVREE)"}
                </button>
              </form>
            )}
          </Panel>

          <Panel title="Réceptions enregistrées & comparaison des 3 mesures">
            {receptions.length === 0 ? (
              <p className="muted">Aucune réception enregistrée.</p>
            ) : (
              receptions.map((r) => (
                <article key={r.id} className="list-item" style={{ display: "grid", gap: "0.5rem" }}>
                  <div style={{ display: "flex", justifyContent: "space-between", flexWrap: "wrap", gap: "0.5rem" }}>
                    <strong>
                      {r.reference} · {r.tourneeCode} → {r.pressoirCode}
                    </strong>
                    <Badge tone={r.statut === "PESEE" ? "green" : "amber"}>
                      {r.statut} {r.tourneePartielle ? "· Partielle" : ""}
                    </Badge>
                  </div>
                  <small className="muted">
                    Réceptionné par {r.receptionneParNom} le {dateTime(r.horodatageReception)}
                  </small>
                  <ul>
                    {r.lignes.map((l) => (
                      <li key={l.recolteId}>
                        <strong>{l.recolteReference}</strong> ({l.vergerNom}) — Estimée :{" "}
                        {l.quantiteEstimeeKg != null ? `${number(l.quantiteEstimeeKg)} kg` : "—"} · Déclarée terrain :{" "}
                        {number(l.quantiteDeclareeTerrainKg)} kg · Mesurée pressoir :{" "}
                        {l.poidsMesurePressoirKg != null ? `${number(l.poidsMesurePressoirKg)} kg` : "En attente"}
                        {l.poidsMesurePressoirKg == null && (
                          <button
                            type="button"
                            className="button secondary"
                            style={{ marginLeft: "0.5rem" }}
                            onClick={() => {
                              setWeighReceptionId(r.id);
                              setWeighRecolteId(l.recolteId);
                              setPoidsNetKg(String(l.quantiteDeclareeTerrainKg));
                              setPesIdemKey(newIdempotencyKey());
                            }}
                          >
                            Peser ce lot
                          </button>
                        )}
                      </li>
                    ))}
                  </ul>
                </article>
              ))
            )}
          </Panel>

          {weighReceptionId && (
            <Panel title="Enregistrer une pesée officielle (KG)">
              <form className="stack-form" onSubmit={submitPesee}>
                <label>
                  Poids net mesuré (kg)
                  <input
                    type="number"
                    step="0.001"
                    min="0.001"
                    required
                    value={poidsNetKg}
                    onChange={(e) => setPoidsNetKg(e.target.value)}
                  />
                </label>
                <label>
                  Motif d’écart (obligatoire si écart &gt; 10 %)
                  <input
                    value={motifEcart}
                    onChange={(e) => setMotifEcart(e.target.value)}
                    placeholder="Ex. humidité, perte transport…"
                  />
                </label>
                <label style={{ display: "flex", alignItems: "center", gap: "0.5rem" }}>
                  <input
                    type="checkbox"
                    checked={confirmEcart}
                    onChange={(e) => setConfirmEcart(e.target.checked)}
                    style={{ minHeight: "auto" }}
                  />
                  Confirmer si écart critique (&gt; 50 %)
                </label>
                <button type="submit" disabled={busy}>
                  Enregistrer la pesée (passage à PESEE)
                </button>
              </form>
            </Panel>
          )}

          <Panel title="Pesées officielles, corrections & qualité">
            {pesees.length === 0 ? (
              <p className="muted">Aucune pesée enregistrée.</p>
            ) : (
              pesees.map((p) => (
                <article key={p.id} className="list-item" style={{ display: "grid", gap: "0.4rem" }}>
                  <div style={{ display: "flex", justifyContent: "space-between", flexWrap: "wrap", gap: "0.5rem" }}>
                    <strong>
                      {p.reference} · {p.recolteReference} ({p.vergerNom})
                    </strong>
                    <Badge tone={p.ecartSignificatif ? "amber" : "green"}>
                      {number(p.poidsNetKg)} {p.unite} · {p.niveauEcart} ({p.ecartTerrainPct} %)
                    </Badge>
                  </div>
                  <small className="muted">
                    Initial : {number(p.poidsInitialKg)} kg · Terrain : {number(p.quantiteDeclareeTerrainKg)} kg · Pesé par{" "}
                    {p.peseParNom} le {dateTime(p.horodatagePesee)}
                  </small>
                  {p.corrigee && (
                    <small>
                      Corrigée ({p.corrections.length}x) — dernier motif : {p.corrections[p.corrections.length - 1]?.motif}
                    </small>
                  )}
                  {p.qualite && (
                    <small>
                      Qualité : <strong>{p.qualite.grade}</strong> (acidité {p.qualite.tauxAciditePct ?? "—"} %, rendement{" "}
                      {p.qualite.rendementHuileEstimePct ?? "—"} %)
                    </small>
                  )}
                  <div style={{ display: "flex", gap: "0.5rem", flexWrap: "wrap" }}>
                    <button
                      type="button"
                      className="button secondary"
                      onClick={() => {
                        setCorrPeseeId(p.id);
                        setCorrPoidsKg(String(p.poidsNetKg));
                      }}
                    >
                      Corriger le poids
                    </button>
                    <button
                      type="button"
                      className="button secondary"
                      onClick={() => setQualPeseeId(p.id)}
                    >
                      Saisir qualité
                    </button>
                  </div>
                </article>
              ))
            )}
          </Panel>

          {corrPeseeId && (
            <Panel title="Correction autorisée de pesée (traçabilité obligatoire)">
              <form className="stack-form" onSubmit={submitCorrection}>
                <label>
                  Nouveau poids net (kg)
                  <input
                    type="number"
                    step="0.001"
                    min="0.001"
                    required
                    value={corrPoidsKg}
                    onChange={(e) => setCorrPoidsKg(e.target.value)}
                  />
                </label>
                <label>
                  Motif de correction
                  <input
                    required
                    minLength={3}
                    value={corrMotif}
                    onChange={(e) => setCorrMotif(e.target.value)}
                    placeholder="Ex. tare benne recalculée"
                  />
                </label>
                <button type="submit" disabled={busy}>
                  Valider la correction
                </button>
              </form>
            </Panel>
          )}

          {qualPeseeId && (
            <Panel title="Saisie de la qualité du lot">
              <form className="stack-form" onSubmit={submitQualite}>
                <label>
                  Grade qualité
                  <select
                    value={qualGrade}
                    onChange={(e) =>
                      setQualGrade(e.target.value as "EXTRA_VIERGE" | "VIERGE" | "COURANTE" | "LAMPANTE")
                    }
                  >
                    <option value="EXTRA_VIERGE">Extra Vierge (A)</option>
                    <option value="VIERGE">Vierge (B)</option>
                    <option value="COURANTE">Courante (C)</option>
                    <option value="LAMPANTE">Lampante (D)</option>
                  </select>
                </label>
                <label>
                  Acidité (%)
                  <input type="number" step="0.01" value={qualAcidite} onChange={(e) => setQualAcidite(e.target.value)} />
                </label>
                <label>
                  Humidité (%)
                  <input type="number" step="0.1" value={qualHumidite} onChange={(e) => setQualHumidite(e.target.value)} />
                </label>
                <label>
                  Indice maturité (0..1)
                  <input type="number" step="0.01" value={qualMaturite} onChange={(e) => setQualMaturite(e.target.value)} />
                </label>
                <label>
                  Rendement huile estimé (%)
                  <input type="number" step="0.1" value={qualRendement} onChange={(e) => setQualRendement(e.target.value)} />
                </label>
                <label>
                  Observations
                  <input value={qualObs} onChange={(e) => setQualObs(e.target.value)} />
                </label>
                <button type="submit" disabled={busy}>
                  Enregistrer l’évaluation qualité
                </button>
              </form>
            </Panel>
          )}

          <Panel title="Historique des opérations pressoir">
            {historique.length === 0 ? (
              <p className="muted">Aucune opération tracée.</p>
            ) : (
              <ul>
                {historique.map((h, idx) => (
                  <li key={`${h.reference}-${h.typeOperation}-${idx}`}>
                    <strong>{h.typeOperation}</strong> · {h.reference} ({h.pressoirCode})
                    {h.recolteReference ? ` · ${h.recolteReference}` : ""}
                    {h.valeurKg != null ? ` · ${number(h.valeurKg)} kg` : ""}
                    {h.valeurInitialeKg != null ? ` (avant : ${number(h.valeurInitialeKg)} kg)` : ""}
                    {h.gradeQualite ? ` · ${h.gradeQualite}` : ""}
                    {h.motif ? ` — ${h.motif}` : ""} · <em>{h.acteurNom}</em> ({dateTime(h.horodatage)})
                  </li>
                ))}
              </ul>
            )}
          </Panel>
        </>
      )}
    </div>
  );
}
