package com.oliveconnect.entity;

import java.time.Instant;

/**
 * Évaluation qualité saisie au pressoir pour un lot pesé.
 */
public class EvaluationQualite {

    private GradeQualite grade;
    private Double tauxAciditePct;
    private Double tauxHumiditePct;
    private Double indiceMaturite;
    private Double rendementHuileEstimePct;
    private String observations;
    private String acteurId;
    private String acteurNom;
    private String acteurRole;
    private Instant horodatage;

    public EvaluationQualite() {
    }

    public EvaluationQualite(GradeQualite grade, Double tauxAciditePct, Double tauxHumiditePct,
                             Double indiceMaturite, Double rendementHuileEstimePct, String observations,
                             String acteurId, String acteurNom, String acteurRole, Instant horodatage) {
        this.grade = grade;
        this.tauxAciditePct = tauxAciditePct;
        this.tauxHumiditePct = tauxHumiditePct;
        this.indiceMaturite = indiceMaturite;
        this.rendementHuileEstimePct = rendementHuileEstimePct;
        this.observations = observations;
        this.acteurId = acteurId;
        this.acteurNom = acteurNom;
        this.acteurRole = acteurRole;
        this.horodatage = horodatage;
    }

    public GradeQualite getGrade() {
        return grade;
    }

    public void setGrade(GradeQualite grade) {
        this.grade = grade;
    }

    public Double getTauxAciditePct() {
        return tauxAciditePct;
    }

    public void setTauxAciditePct(Double tauxAciditePct) {
        this.tauxAciditePct = tauxAciditePct;
    }

    public Double getTauxHumiditePct() {
        return tauxHumiditePct;
    }

    public void setTauxHumiditePct(Double tauxHumiditePct) {
        this.tauxHumiditePct = tauxHumiditePct;
    }

    public Double getIndiceMaturite() {
        return indiceMaturite;
    }

    public void setIndiceMaturite(Double indiceMaturite) {
        this.indiceMaturite = indiceMaturite;
    }

    public Double getRendementHuileEstimePct() {
        return rendementHuileEstimePct;
    }

    public void setRendementHuileEstimePct(Double rendementHuileEstimePct) {
        this.rendementHuileEstimePct = rendementHuileEstimePct;
    }

    public String getObservations() {
        return observations;
    }

    public void setObservations(String observations) {
        this.observations = observations;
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
