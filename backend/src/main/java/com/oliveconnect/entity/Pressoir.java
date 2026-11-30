package com.oliveconnect.entity;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Locale;

/**
 * Unité de trituration (pressoir) de la coopérative recevant les olives récoltées.
 */
@Document(collection = "pressoirs")
public class Pressoir {

    @Id
    private String id;

    private String code;

    private String nom;

    private String commune;

    private GeoJsonPoint localisation;

    private Double capaciteTotaleKg;

    private Double capaciteUtiliseeKg = 0.0;

    private StatutPressoir statut = StatutPressoir.OUVERT;

    private boolean actif = true;

    @Version
    private Long version;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    public Pressoir() {
    }

    public Pressoir(String id, String code, String nom, String commune, GeoJsonPoint localisation,
                    Double capaciteTotaleKg, Double capaciteUtiliseeKg, StatutPressoir statut, boolean actif) {
        this.id = id;
        this.code = code != null ? code.trim().toUpperCase(Locale.ROOT) : null;
        this.nom = nom;
        this.commune = commune;
        this.localisation = localisation;
        this.capaciteTotaleKg = capaciteTotaleKg;
        this.capaciteUtiliseeKg = capaciteUtiliseeKg != null ? capaciteUtiliseeKg : 0.0;
        this.statut = statut != null ? statut : StatutPressoir.OUVERT;
        this.actif = actif;
    }

    public double getCapaciteDisponibleKg() {
        double totale = capaciteTotaleKg != null ? capaciteTotaleKg : 0.0;
        double utilisee = capaciteUtiliseeKg != null ? capaciteUtiliseeKg : 0.0;
        return Math.max(0.0, totale - utilisee);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code != null ? code.trim().toUpperCase(Locale.ROOT) : null;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getCommune() {
        return commune;
    }

    public void setCommune(String commune) {
        this.commune = commune;
    }

    public GeoJsonPoint getLocalisation() {
        return localisation;
    }

    public void setLocalisation(GeoJsonPoint localisation) {
        this.localisation = localisation;
    }

    public Double getCapaciteTotaleKg() {
        return capaciteTotaleKg;
    }

    public void setCapaciteTotaleKg(Double capaciteTotaleKg) {
        this.capaciteTotaleKg = capaciteTotaleKg;
    }

    public Double getCapaciteUtiliseeKg() {
        return capaciteUtiliseeKg;
    }

    public void setCapaciteUtiliseeKg(Double capaciteUtiliseeKg) {
        this.capaciteUtiliseeKg = capaciteUtiliseeKg;
    }

    public StatutPressoir getStatut() {
        return statut;
    }

    public void setStatut(StatutPressoir statut) {
        this.statut = statut;
    }

    public boolean isActif() {
        return actif;
    }

    public void setActif(boolean actif) {
        this.actif = actif;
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
