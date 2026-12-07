import { apiRequest } from "./client";
import { bearer } from "./auth";
import type { ApiPage } from "../types/api";

export interface PressoirDTO {
  id: string;
  code: string;
  nom: string;
  commune: string;
  capaciteTotaleKg: number;
  capaciteUtiliseeKg: number;
  capaciteDisponibleKg: number;
  statut: "OUVERT" | "SATURE" | "MAINTENANCE" | "FERME";
}

export interface LigneCollecteEligibleDTO {
  recolteId: string;
  reference: string;
  vergerId: string;
  vergerNom: string;
  quantiteEstimeeKg: number | null;
  quantiteDeclareeTerrainKg: number;
}

export interface TourneeEligibleDTO {
  id: string;
  code: string;
  statut: string;
  debut: string;
  fin: string;
  chefEquipeNom: string | null;
  benneIds: string[];
  bennesLabels: string[];
  recoltesCollectees: LigneCollecteEligibleDTO[];
  quantiteDeclareeTotaleKg: number;
  recoltesNonCollecteesIds: string[];
  tourneePartielle: boolean;
}

export interface OrientationPressoirDTO {
  tourneeId: string;
  tourneeCode: string;
  chargeRequiseKg: number;
  recommande: {
    pressoirId: string;
    code: string;
    nom: string;
    commune: string;
    capaciteDisponibleKg: number;
    distanceKm: number;
    capaciteSuffisante: boolean;
    score: number;
  } | null;
}

export interface LigneReceptionDTO {
  recolteId: string;
  recolteReference: string;
  vergerId: string;
  vergerNom: string;
  quantiteEstimeeKg: number | null;
  quantiteDeclareeTerrainKg: number;
  poidsMesurePressoirKg: number | null;
}

export interface ReceptionDTO {
  id: string;
  reference: string;
  pressoirId: string;
  pressoirCode: string;
  pressoirNom: string;
  tourneeId: string;
  tourneeCode: string;
  benneIds: string[];
  lignes: LigneReceptionDTO[];
  quantiteEstimeeTotaleKg: number;
  quantiteDeclareeTotaleKg: number;
  quantiteReserveeKg: number;
  tourneePartielle: boolean;
  recoltesNonCollecteesIds: string[];
  statut: "RECEPTIONNEE" | "PESEE";
  receptionneParNom: string;
  horodatageReception: string;
  observations: string | null;
  version: number;
}

export interface CorrectionPeseeDTO {
  valeurInitialeKg: number;
  nouvelleValeurKg: number;
  unite: string;
  motif: string;
  acteurNom: string;
  horodatage: string;
}

export interface EvaluationQualiteDTO {
  grade: "EXTRA_VIERGE" | "VIERGE" | "COURANTE" | "LAMPANTE";
  tauxAciditePct: number | null;
  tauxHumiditePct: number | null;
  indiceMaturite: number | null;
  rendementHuileEstimePct: number | null;
  observations: string | null;
  acteurNom: string;
  horodatage: string;
}

export interface PeseeDTO {
  id: string;
  reference: string;
  receptionId: string;
  pressoirId: string;
  pressoirCode: string;
  tourneeId: string;
  tourneeCode: string;
  recolteId: string;
  recolteReference: string;
  vergerNom: string;
  unite: string;
  poidsInitialKg: number;
  poidsNetKg: number;
  quantiteEstimeeKg: number | null;
  quantiteDeclareeTerrainKg: number;
  ecartTerrainKg: number;
  ecartTerrainPct: number;
  niveauEcart: "CONFORME" | "ECART_MODERE" | "ECART_CRITIQUE";
  ecartSignificatif: boolean;
  motifEcart: string | null;
  corrigee: boolean;
  corrections: CorrectionPeseeDTO[];
  qualite: EvaluationQualiteDTO | null;
  peseParNom: string;
  horodatagePesee: string;
  version: number;
}

export interface PressoirHistoriqueItemDTO {
  typeOperation: string;
  reference: string;
  pressoirCode: string;
  tourneeCode: string;
  recolteReference: string | null;
  valeurKg: number | null;
  valeurInitialeKg: number | null;
  gradeQualite: string | null;
  motif: string | null;
  acteurNom: string;
  acteurRole: string;
  horodatage: string;
}

export interface AlerteDTO {
  id: string;
  categorie: "MATURITE" | "ECART_POIDS" | "CAPACITE_PRESSOIR";
  severite: "MODEREE" | "ELEVEE" | "URGENTE";
  statut: "OUVERTE" | "TRAITEE";
  titre: string;
  message: string;
  vergerId: string;
  vergerNom: string;
  parcelleId: string;
  parcelleNom: string;
  varieteCode: string;
  indiceMaturite: number;
  seuilMaturite: number;
  horodatageDetection: string;
  traiteeParNom: string | null;
  motifTraitement: string | null;
  horodatageTraitement: string | null;
  version: number;
}

export interface DashboardIndicateursDTO {
  periode: {
    timezone: string;
    dateDebut: string;
    dateFin: string;
  };
  collectesActives: number;
  tonnageDeclareTerrainKg: number;
  tonnagePeseNetKg: number;
  tonnagePeseInitialKg: number;
  nombrePesees: number;
  nombrePeseesCorrigees: number;
  nombreReceptions: number;
  nombreAnomaliesEcart: number;
  alertesMaturiteOuvertes: number;
  tauxRealisationPct: number;
  capacitePressoirsTotaleKg: number;
  capacitePressoirsUtiliseeKg: number;
  tauxOccupationPressoirsPct: number;
  volumesJournaliers: {
    date: string;
    poidsNetKg: number;
    nombrePesees: number;
  }[];
  occupationPressoirs: {
    pressoirId: string;
    code: string;
    nom: string;
    capaciteTotaleKg: number;
    capaciteUtiliseeKg: number;
    capaciteDisponibleKg: number;
    tauxOccupationPct: number;
  }[];
}

export function pressoirRequest<T>(
  token: string,
  path: string,
  init: RequestInit = {},
) {
  return apiRequest<T>(path, {
    ...init,
    headers: {
      ...bearer(token),
      ...(init.headers as Record<string, string> | undefined),
    },
  });
}

export const getDashboardIndicateurs = (token: string) =>
  pressoirRequest<DashboardIndicateursDTO>(token, "/dashboard/indicateurs");

export const getAlertes = (token: string, statut = "", categorie = "") =>
  pressoirRequest<ApiPage<AlerteDTO>>(
    token,
    `/alertes?size=50${statut ? `&statut=${encodeURIComponent(statut)}` : ""}${categorie ? `&categorie=${encodeURIComponent(categorie)}` : ""}`,
  );

export const traiterAlerteApi = (
  token: string,
  id: string,
  version: number,
  motif: string,
) =>
  pressoirRequest<AlerteDTO>(token, `/alertes/${encodeURIComponent(id)}/traiter`, {
    method: "POST",
    body: JSON.stringify({ version, motif }),
  });

export const declencherVerificationMaturiteApi = (token: string) =>
  pressoirRequest<{ alertesCreees: number }>(
    token,
    "/alertes/verifier-maturite",
    { method: "POST" },
  );
