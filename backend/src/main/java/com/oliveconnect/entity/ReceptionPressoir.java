package com.oliveconnect.entity;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Réception physique d'une tournée au pressoir.
 */
@Document(collection = "receptions")
public class ReceptionPressoir {

    @Id
    private String id;

    private String reference;

    private String pressoirId;

    private String pressoirCode;

    private String pressoirNom;

    private String tourneeId;

    private String tourneeCode;

    private List<String> benneIds = new ArrayList<>();

    private List<LigneReception> lignes = new ArrayList<>();

    private Double quantiteEstimeeTotaleKg;

    private Double quantiteDeclareeTotaleKg;

    private Double quantiteReserveeKg;

    private boolean tourneePartielle;

    private List<String> recoltesNonCollecteesIds = new ArrayList<>();

    private StatutReception statut = StatutReception.RECEPTIONNEE;

    private String idempotencyKey;

    private String requestHash;

    private String receptionneParId;

    private String receptionneParNom;

    private String receptionneParRole;

    private Instant horodatageReception;

    private String observations;

    @Version
    private Long version;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    public ReceptionPressoir() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getReference() {
        return reference;
    }

    public void setReference(String reference) {
        this.reference = reference;
    }

    public String getPressoirId() {
        return pressoirId;
    }

    public void setPressoirId(String pressoirId) {
        this.pressoirId = pressoirId;
    }

    public String getPressoirCode() {
        return pressoirCode;
    }

    public void setPressoirCode(String pressoirCode) {
        this.pressoirCode = pressoirCode;
    }

    public String getPressoirNom() {
        return pressoirNom;
    }

    public void setPressoirNom(String pressoirNom) {
        this.pressoirNom = pressoirNom;
    }

    public String getTourneeId() {
        return tourneeId;
    }

    public void setTourneeId(String tourneeId) {
        this.tourneeId = tourneeId;
    }

    public String getTourneeCode() {
        return tourneeCode;
    }

    public void setTourneeCode(String tourneeCode) {
        this.tourneeCode = tourneeCode;
    }

    public List<String> getBenneIds() {
        return benneIds;
    }

    public void setBenneIds(List<String> benneIds) {
        this.benneIds = benneIds != null ? new ArrayList<>(benneIds) : new ArrayList<>();
    }

    public List<LigneReception> getLignes() {
        return lignes;
    }

    public void setLignes(List<LigneReception> lignes) {
        this.lignes = lignes != null ? new ArrayList<>(lignes) : new ArrayList<>();
    }

    public Double getQuantiteEstimeeTotaleKg() {
        return quantiteEstimeeTotaleKg;
    }

    public void setQuantiteEstimeeTotaleKg(Double quantiteEstimeeTotaleKg) {
        this.quantiteEstimeeTotaleKg = quantiteEstimeeTotaleKg;
    }

    public Double getQuantiteDeclareeTotaleKg() {
        return quantiteDeclareeTotaleKg;
    }

    public void setQuantiteDeclareeTotaleKg(Double quantiteDeclareeTotaleKg) {
        this.quantiteDeclareeTotaleKg = quantiteDeclareeTotaleKg;
    }

    public Double getQuantiteReserveeKg() {
        return quantiteReserveeKg;
    }

    public void setQuantiteReserveeKg(Double quantiteReserveeKg) {
        this.quantiteReserveeKg = quantiteReserveeKg;
    }

    public boolean isTourneePartielle() {
        return tourneePartielle;
    }

    public void setTourneePartielle(boolean tourneePartielle) {
        this.tourneePartielle = tourneePartielle;
    }

    public List<String> getRecoltesNonCollecteesIds() {
        return recoltesNonCollecteesIds;
    }

    public void setRecoltesNonCollecteesIds(List<String> recoltesNonCollecteesIds) {
        this.recoltesNonCollecteesIds = recoltesNonCollecteesIds != null ? new ArrayList<>(recoltesNonCollecteesIds) : new ArrayList<>();
    }

    public StatutReception getStatut() {
        return statut;
    }

    public void setStatut(StatutReception statut) {
        this.statut = statut;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public void setRequestHash(String requestHash) {
        this.requestHash = requestHash;
    }

    public String getReceptionneParId() {
        return receptionneParId;
    }

    public void setReceptionneParId(String receptionneParId) {
        this.receptionneParId = receptionneParId;
    }

    public String getReceptionneParNom() {
        return receptionneParNom;
    }

    public void setReceptionneParNom(String receptionneParNom) {
        this.receptionneParNom = receptionneParNom;
    }

    public String getReceptionneParRole() {
        return receptionneParRole;
    }

    public void setReceptionneParRole(String receptionneParRole) {
        this.receptionneParRole = receptionneParRole;
    }

    public Instant getHorodatageReception() {
        return horodatageReception;
    }

    public void setHorodatageReception(Instant horodatageReception) {
        this.horodatageReception = horodatageReception;
    }

    public String getObservations() {
        return observations;
    }

    public void setObservations(String observations) {
        this.observations = observations;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
