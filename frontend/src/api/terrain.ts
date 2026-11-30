import { apiRequest } from "./client";
import { bearer } from "./auth";

export type TourStatus =
  | "BROUILLON"
  | "PLANIFIEE"
  | "EN_COURS"
  | "TERMINEE"
  | "INTERROMPUE"
  | "ANNULEE";
export interface Tour {
  id: string;
  code: string;
  debut: string;
  fin: string;
  statut: TourStatus;
}
export interface TourList {
  items: FieldDetail[];
  totalPages: number;
}
export interface FieldDetail extends Tour {
  version: number;
  chef: string;
  equipe: string[];
  tracteurs: string[];
  bennes: string[];
  etapes: {
    id: string;
    reference: string;
    verger: string;
    estimationKg: number;
  }[];
  operations: {
    statut: TourStatus;
    recolteId: string | null;
    quantiteKg: number | null;
    acteur: string;
    horodatage: string;
  }[];
}
export const tourLabels: Record<TourStatus, string> = {
  BROUILLON: "Brouillon",
  PLANIFIEE: "Planifiée",
  EN_COURS: "En cours",
  TERMINEE: "Terminée",
  INTERROMPUE: "Interrompue",
  ANNULEE: "Annulée",
};
export function fieldRequest<T>(
  token: string,
  path: string,
  init: RequestInit = {},
) {
  return apiRequest<T>(path, {
    ...init,
    headers: bearer(token),
  });
}
