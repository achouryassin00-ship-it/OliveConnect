package com.oliveconnect.entity;

/**
 * Ligne de réception rattachée à une demande de récolte, conservant les trois mesures distinctes :
 * estimation J05, déclaration terrain J07 et poids mesuré au pressoir J08.
 */
public class LigneReception {

    private String recolteId;
    private String recolteReference;
    private String vergerId;
    private String vergerNom;
    private Double quantiteEstimeeKg;
    private Double quantiteDeclareeTerrainKg;
    private Double poidsMesurePressoirKg;

    public LigneReception() {
    }

    public LigneReception(String recolteId, String recolteReference, String vergerId, String vergerNom,
                          Double quantiteEstimeeKg, Double quantiteDeclareeTerrainKg, Double poidsMesurePressoirKg) {
        this.recolteId = recolteId;
        this.recolteReference = recolteReference;
        this.vergerId = vergerId;
        this.vergerNom = vergerNom;
        this.quantiteEstimeeKg = quantiteEstimeeKg;
        this.quantiteDeclareeTerrainKg = quantiteDeclareeTerrainKg;
        this.poidsMesurePressoirKg = poidsMesurePressoirKg;
    }

    public String getRecolteId() {
        return recolteId;
    }

    public void setRecolteId(String recolteId) {
        this.recolteId = recolteId;
    }

    public String getRecolteReference() {
        return recolteReference;
    }

    public void setRecolteReference(String recolteReference) {
        this.recolteReference = recolteReference;
    }

    public String getVergerId() {
        return vergerId;
    }

    public void setVergerId(String vergerId) {
        this.vergerId = vergerId;
    }

    public String getVergerNom() {
        return vergerNom;
    }

    public void setVergerNom(String vergerNom) {
        this.vergerNom = vergerNom;
    }

    public Double getQuantiteEstimeeKg() {
        return quantiteEstimeeKg;
    }

    public void setQuantiteEstimeeKg(Double quantiteEstimeeKg) {
        this.quantiteEstimeeKg = quantiteEstimeeKg;
    }

    public Double getQuantiteDeclareeTerrainKg() {
        return quantiteDeclareeTerrainKg;
    }

    public void setQuantiteDeclareeTerrainKg(Double quantiteDeclareeTerrainKg) {
        this.quantiteDeclareeTerrainKg = quantiteDeclareeTerrainKg;
    }

    public Double getPoidsMesurePressoirKg() {
        return poidsMesurePressoirKg;
    }

    public void setPoidsMesurePressoirKg(Double poidsMesurePressoirKg) {
        this.poidsMesurePressoirKg = poidsMesurePressoirKg;
    }
}
