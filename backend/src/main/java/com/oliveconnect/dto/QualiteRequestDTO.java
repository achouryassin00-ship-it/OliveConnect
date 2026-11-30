package com.oliveconnect.dto;

import com.oliveconnect.entity.GradeQualite;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class QualiteRequestDTO {

    @NotNull(message = "Le grade de qualité est obligatoire.")
    private GradeQualite grade;

    private Double tauxAciditePct;

    private Double tauxHumiditePct;

    private Double indiceMaturite;

    private Double rendementHuileEstimePct;

    @Size(max = 500, message = "Les observations ne doivent pas dépasser 500 caractères.")
    private String observations;

    @NotNull(message = "La version de la pesée est obligatoire.")
    private Long version;

    public QualiteRequestDTO() {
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

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }
}
