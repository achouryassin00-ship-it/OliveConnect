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
 * Pesée officielle au pressoir pour une récolte réceptionnée, avec historique de corrections et qualité.
 * Aucune suppression physique n'est autorisée.
 */
@Document(collection = "pesees")
public class Pesee {

    @Id
    private String id;

    private String reference;

    private String receptionId;

    private String pressoirId;

    private String pressoirCode;

    private String tourneeId;

    private String tourneeCode;

    private String recolteId;

    private String recolteReference;

    private String vergerId;

    private String vergerNom;

    private String unite = "KG";

    private Double poidsBrutKg;

    private Double tareKg;

    private Double poidsInitialKg;

    private Double poidsNetKg;

    private Double quantiteEstimeeKg;

    private Double quantiteDeclareeTerrainKg;

    private Double ecartTerrainKg;

    private Double ecartTerrainPct;

    private Double ecartEstimationKg;

    private Double ecartEstimationPct;

    private NiveauEcart niveauEcart = NiveauEcart.CONFORME;

    private boolean ecartSignificatif;

    private String motifEcart;

    private boolean corrigee;

    private List<CorrectionPesee> corrections = new ArrayList<>();

    private EvaluationQualite qualite;

    private List<EvaluationQualite> qualiteHistorique = new ArrayList<>();

    private String idempotencyKey;

    private String requestHash;

    private String peseParId;

    private String peseParNom;

    private String peseParRole;

    private Instant horodatagePesee;

    @Version
    private Long version;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    public Pesee() {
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

    public String getReceptionId() {
        return receptionId;
    }

    public void setReceptionId(String receptionId) {
        this.receptionId = receptionId;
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

    public String getUnite() {
        return unite;
    }

    public void setUnite(String unite) {
        this.unite = unite;
    }

    public Double getPoidsBrutKg() {
        return poidsBrutKg;
    }

    public void setPoidsBrutKg(Double poidsBrutKg) {
        this.poidsBrutKg = poidsBrutKg;
    }

    public Double getTareKg() {
        return tareKg;
    }

    public void setTareKg(Double tareKg) {
        this.tareKg = tareKg;
    }

    public Double getPoidsInitialKg() {
        return poidsInitialKg;
    }

    public void setPoidsInitialKg(Double poidsInitialKg) {
        this.poidsInitialKg = poidsInitialKg;
    }

    public Double getPoidsNetKg() {
        return poidsNetKg;
    }

    public void setPoidsNetKg(Double poidsNetKg) {
        this.poidsNetKg = poidsNetKg;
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

    public Double getEcartTerrainKg() {
        return ecartTerrainKg;
    }

    public void setEcartTerrainKg(Double ecartTerrainKg) {
        this.ecartTerrainKg = ecartTerrainKg;
    }

    public Double getEcartTerrainPct() {
        return ecartTerrainPct;
    }

    public void setEcartTerrainPct(Double ecartTerrainPct) {
        this.ecartTerrainPct = ecartTerrainPct;
    }

    public Double getEcartEstimationKg() {
        return ecartEstimationKg;
    }

    public void setEcartEstimationKg(Double ecartEstimationKg) {
        this.ecartEstimationKg = ecartEstimationKg;
    }

    public Double getEcartEstimationPct() {
        return ecartEstimationPct;
    }

    public void setEcartEstimationPct(Double ecartEstimationPct) {
        this.ecartEstimationPct = ecartEstimationPct;
    }

    public NiveauEcart getNiveauEcart() {
        return niveauEcart;
    }

    public void setNiveauEcart(NiveauEcart niveauEcart) {
        this.niveauEcart = niveauEcart;
    }

    public boolean isEcartSignificatif() {
        return ecartSignificatif;
    }

    public void setEcartSignificatif(boolean ecartSignificatif) {
        this.ecartSignificatif = ecartSignificatif;
    }

    public String getMotifEcart() {
        return motifEcart;
    }

    public void setMotifEcart(String motifEcart) {
        this.motifEcart = motifEcart;
    }

    public boolean isCorrigee() {
        return corrigee;
    }

    public void setCorrigee(boolean corrigee) {
        this.corrigee = corrigee;
    }

    public List<CorrectionPesee> getCorrections() {
        return corrections;
    }

    public void setCorrections(List<CorrectionPesee> corrections) {
        this.corrections = corrections != null ? new ArrayList<>(corrections) : new ArrayList<>();
    }

    public EvaluationQualite getQualite() {
        return qualite;
    }

    public void setQualite(EvaluationQualite qualite) {
        this.qualite = qualite;
    }

    public List<EvaluationQualite> getQualiteHistorique() {
        return qualiteHistorique;
    }

    public void setQualiteHistorique(List<EvaluationQualite> qualiteHistorique) {
        this.qualiteHistorique = qualiteHistorique != null ? new ArrayList<>(qualiteHistorique) : new ArrayList<>();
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

    public String getPeseParId() {
        return peseParId;
    }

    public void setPeseParId(String peseParId) {
        this.peseParId = peseParId;
    }

    public String getPeseParNom() {
        return peseParNom;
    }

    public void setPeseParNom(String peseParNom) {
        this.peseParNom = peseParNom;
    }

    public String getPeseParRole() {
        return peseParRole;
    }

    public void setPeseParRole(String peseParRole) {
        this.peseParRole = peseParRole;
    }

    public Instant getHorodatagePesee() {
        return horodatagePesee;
    }

    public void setHorodatagePesee(Instant horodatagePesee) {
        this.horodatagePesee = horodatagePesee;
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
