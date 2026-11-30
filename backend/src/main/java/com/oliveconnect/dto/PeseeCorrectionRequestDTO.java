package com.oliveconnect.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class PeseeCorrectionRequestDTO {

    @NotNull(message = "Le nouveau poids net est obligatoire.")
    private Double nouveauPoidsNetKg;

    @NotBlank(message = "L'unité de mesure est obligatoire (KG).")
    private String unite = "KG";

    @NotBlank(message = "Le motif de correction est obligatoire.")
    @Size(min = 3, max = 500, message = "Le motif doit comporter entre 3 et 500 caractères.")
    private String motif;

    private boolean confirmationEcart;

    @NotNull(message = "La version de la pesée est obligatoire.")
    private Long version;

    public PeseeCorrectionRequestDTO() {
    }

    public Double getNouveauPoidsNetKg() {
        return nouveauPoidsNetKg;
    }

    public void setNouveauPoidsNetKg(Double nouveauPoidsNetKg) {
        this.nouveauPoidsNetKg = nouveauPoidsNetKg;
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

    public boolean isConfirmationEcart() {
        return confirmationEcart;
    }

    public void setConfirmationEcart(boolean confirmationEcart) {
        this.confirmationEcart = confirmationEcart;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }
}
