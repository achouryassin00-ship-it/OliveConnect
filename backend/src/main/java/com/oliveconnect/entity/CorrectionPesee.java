package com.oliveconnect.entity;

import java.time.Instant;

/**
 * Trace immuable d'une correction autorisée de pesée au pressoir.
 */
public class CorrectionPesee {

    private Double valeurInitialeKg;
    private Double nouvelleValeurKg;
    private String unite;
    private String motif;
    private String acteurId;
    private String acteurNom;
    private String acteurRole;
    private Instant horodatage;

    public CorrectionPesee() {
    }

    public CorrectionPesee(Double valeurInitialeKg, Double nouvelleValeurKg, String unite, String motif,
                           String acteurId, String acteurNom, String acteurRole, Instant horodatage) {
        this.valeurInitialeKg = valeurInitialeKg;
        this.nouvelleValeurKg = nouvelleValeurKg;
        this.unite = unite;
        this.motif = motif;
        this.acteurId = acteurId;
        this.acteurNom = acteurNom;
        this.acteurRole = acteurRole;
        this.horodatage = horodatage;
    }

    public Double getValeurInitialeKg() {
        return valeurInitialeKg;
    }

    public void setValeurInitialeKg(Double valeurInitialeKg) {
        this.valeurInitialeKg = valeurInitialeKg;
    }

    public Double getNouvelleValeurKg() {
        return nouvelleValeurKg;
    }

    public void setNouvelleValeurKg(Double nouvelleValeurKg) {
        this.nouvelleValeurKg = nouvelleValeurKg;
    }

    public String getUnite() {
        return unite;
    }

    public void setUnite(String unite) {
        this.unite = unite;
    }

    public String getMotif() {
        return motif;
    }

    public void setMotif(String motif) {
        this.motif = motif;
    }

    public String getActeurId() {
        return acteurId;
    }

    public void setActeurId(String acteurId) {
        this.acteurId = acteurId;
    }

    public String getActeurNom() {
        return acteurNom;
    }

    public void setActeurNom(String acteurNom) {
        this.acteurNom = acteurNom;
    }

    public String getActeurRole() {
        return acteurRole;
    }

    public void setActeurRole(String acteurRole) {
        this.acteurRole = acteurRole;
    }

    public Instant getHorodatage() {
        return horodatage;
    }

    public void setHorodatage(Instant horodatage) {
        this.horodatage = horodatage;
    }
}
