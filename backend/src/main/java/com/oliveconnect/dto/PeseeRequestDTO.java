package com.oliveconnect.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class PeseeRequestDTO {

    private String recolteId;

    @NotNull(message = "Le poids net est obligatoire.")
    private Double poidsNetKg;

    @NotBlank(message = "L'unité de mesure est obligatoire (KG).")
    private String unite = "KG";

    private Double poidsBrutKg;

    private Double tareKg;

    @Size(max = 500, message = "Le motif d'écart ne doit pas dépasser 500 caractères.")
    private String motifEcart;

    private boolean confirmationEcart;

    public PeseeRequestDTO() {
    }

    public String getRecolteId() {
        return recolteId;
    }

    public void setRecolteId(String recolteId) {
        this.recolteId = recolteId;
    }

    public Double getPoidsNetKg() {
        return poidsNetKg;
    }

    public void setPoidsNetKg(Double poidsNetKg) {
        this.poidsNetKg = poidsNetKg;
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

    public String getMotifEcart() {
        return motifEcart;
    }

    public void setMotifEcart(String motifEcart) {
        this.motifEcart = motifEcart;
    }

    public boolean isConfirmationEcart() {
        return confirmationEcart;
    }

    public void setConfirmationEcart(boolean confirmationEcart) {
        this.confirmationEcart = confirmationEcart;
    }
}
