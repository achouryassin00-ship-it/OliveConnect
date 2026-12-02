package com.oliveconnect.importation.entity;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Données météorologiques dynamiques par zone et horodatage UTC.
 */
@Document(collection = "meteo")
public class MeteoReleve {

    @Id
    private String id;

    private String zone;
    private Instant horodatage;
    private Double temperatureC;
    private Double humiditePct;
    private Double pluieMm;
    private Double ventKmh;

    @CreatedDate
    private Instant createdAt;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getZone() {
        return zone;
    }

    public void setZone(String zone) {
        this.zone = zone;
    }

    public Instant getHorodatage() {
        return horodatage;
    }

    public void setHorodatage(Instant horodatage) {
        this.horodatage = horodatage;
    }

    public Double getTemperatureC() {
        return temperatureC;
    }

    public void setTemperatureC(Double temperatureC) {
        this.temperatureC = temperatureC;
    }

    public Double getHumiditePct() {
        return humiditePct;
    }

    public void setHumiditePct(Double humiditePct) {
        this.humiditePct = humiditePct;
    }

    public Double getPluieMm() {
        return pluieMm;
    }

    public void setPluieMm(Double pluieMm) {
        this.pluieMm = pluieMm;
    }

    public Double getVentKmh() {
        return ventKmh;
    }

    public void setVentKmh(Double ventKmh) {
        this.ventKmh = ventKmh;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
