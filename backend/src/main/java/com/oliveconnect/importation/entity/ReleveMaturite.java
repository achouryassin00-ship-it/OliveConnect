package com.oliveconnect.importation.entity;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Relevé dynamique d'indice de maturité (0.0 à 1.0) par parcelle, horodatage et source.
 */
@Document(collection = "releves_maturite")
public class ReleveMaturite {

    @Id
    private String id;

    private String parcelleId;
    private String vergerId;
    private Double indiceMaturite;
    private Instant horodatage;
    private String source;

    @CreatedDate
    private Instant createdAt;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getParcelleId() {
        return parcelleId;
    }

    public void setParcelleId(String parcelleId) {
        this.parcelleId = parcelleId;
    }

    public String getVergerId() {
        return vergerId;
    }

    public void setVergerId(String vergerId) {
        this.vergerId = vergerId;
    }

    public Double getIndiceMaturite() {
        return indiceMaturite;
    }

    public void setIndiceMaturite(Double indiceMaturite) {
        this.indiceMaturite = indiceMaturite;
    }

    public Instant getHorodatage() {
        return horodatage;
    }

    public void setHorodatage(Instant horodatage) {
        this.horodatage = horodatage;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
