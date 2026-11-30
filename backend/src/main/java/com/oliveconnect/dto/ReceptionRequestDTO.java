package com.oliveconnect.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public class ReceptionRequestDTO {

    @NotBlank(message = "L'identifiant du pressoir est obligatoire.")
    private String pressoirId;

    @NotBlank(message = "L'identifiant de la tournée est obligatoire.")
    private String tourneeId;

    private List<String> benneIds;

    private List<String> recolteIds;

    @Size(max = 500, message = "Les observations ne doivent pas dépasser 500 caractères.")
    private String observations;

    public ReceptionRequestDTO() {
    }

    public String getPressoirId() {
        return pressoirId;
    }

    public void setPressoirId(String pressoirId) {
        this.pressoirId = pressoirId;
    }

    public String getTourneeId() {
        return tourneeId;
    }

    public void setTourneeId(String tourneeId) {
        this.tourneeId = tourneeId;
    }

    public List<String> getBenneIds() {
        return benneIds;
    }

    public void setBenneIds(List<String> benneIds) {
        this.benneIds = benneIds;
    }

    public List<String> getRecolteIds() {
        return recolteIds;
    }

    public void setRecolteIds(List<String> recolteIds) {
        this.recolteIds = recolteIds;
    }

    public String getObservations() {
        return observations;
    }

    public void setObservations(String observations) {
        this.observations = observations;
    }
}
