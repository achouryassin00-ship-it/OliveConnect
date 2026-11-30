package com.oliveconnect.entity;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Alerte métier persistée (notamment alerte automatique de maturité par parcelle).
 */
@Document(collection = "alertes")
public class Alerte {

    @Id
    private String id;

    private CategorieAlerte categorie = CategorieAlerte.MATURITE;

    private SeveriteAlerte severite = SeveriteAlerte.ELEVEE;

    private StatutAlerte statut = StatutAlerte.OUVERTE;

    private String titre;

    private String message;

    private String vergerId;

    private String vergerNom;

    private String proprietaireId;

    private String parcelleId;

    private String parcelleNom;

    private String varieteId;

    private String varieteCode;

    private Double indiceMaturite;

    private Double seuilMaturite;

    private String cleDeduplication;

    private Instant horodatageDetection;

    private String traiteeParId;

    private String traiteeParNom;

    private String motifTraitement;

    private Instant horodatageTraitement;

    @Version
    private Long version;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    public Alerte() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public CategorieAlerte getCategorie() {
        return categorie;
    }

    public void setCategorie(CategorieAlerte categorie) {
        this.categorie = categorie;
    }

    public SeveriteAlerte getSeverite() {
        return severite;
    }

    public void setSeverite(SeveriteAlerte severite) {
        this.severite = severite;
    }

    public StatutAlerte getStatut() {
        return statut;
    }

    public void setStatut(StatutAlerte statut) {
        this.statut = statut;
    }

    public String getTitre() {
        return titre;
    }

    public void setTitre(String titre) {
        this.titre = titre;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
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

    public String getProprietaireId() {
        return proprietaireId;
    }

    public void setProprietaireId(String proprietaireId) {
        this.proprietaireId = proprietaireId;
    }

    public String getParcelleId() {
        return parcelleId;
    }

    public void setParcelleId(String parcelleId) {
        this.parcelleId = parcelleId;
    }

    public String getParcelleNom() {
        return parcelleNom;
    }

    public void setParcelleNom(String parcelleNom) {
        this.parcelleNom = parcelleNom;
    }

    public String getVarieteId() {
        return varieteId;
    }

    public void setVarieteId(String varieteId) {
        this.varieteId = varieteId;
    }

    public String getVarieteCode() {
        return varieteCode;
    }

    public void setVarieteCode(String varieteCode) {
        this.varieteCode = varieteCode;
    }

    public Double getIndiceMaturite() {
        return indiceMaturite;
    }

    public void setIndiceMaturite(Double indiceMaturite) {
        this.indiceMaturite = indiceMaturite;
    }

    public Double getSeuilMaturite() {
        return seuilMaturite;
    }

    public void setSeuilMaturite(Double seuilMaturite) {
        this.seuilMaturite = seuilMaturite;
    }

    public String getCleDeduplication() {
        return cleDeduplication;
    }

    public void setCleDeduplication(String cleDeduplication) {
        this.cleDeduplication = cleDeduplication;
    }

    public Instant getHorodatageDetection() {
        return horodatageDetection;
    }

    public void setHorodatageDetection(Instant horodatageDetection) {
        this.horodatageDetection = horodatageDetection;
    }

    public String getTraiteeParId() {
        return traiteeParId;
    }

    public void setTraiteeParId(String traiteeParId) {
        this.traiteeParId = traiteeParId;
    }

    public String getTraiteeParNom() {
        return traiteeParNom;
    }

    public void setTraiteeParNom(String traiteeParNom) {
        this.traiteeParNom = traiteeParNom;
    }

    public String getMotifTraitement() {
        return motifTraitement;
    }

    public void setMotifTraitement(String motifTraitement) {
        this.motifTraitement = motifTraitement;
    }

    public Instant getHorodatageTraitement() {
        return horodatageTraitement;
    }

    public void setHorodatageTraitement(Instant horodatageTraitement) {
        this.horodatageTraitement = horodatageTraitement;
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
