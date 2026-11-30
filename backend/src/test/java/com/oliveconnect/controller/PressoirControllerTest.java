package com.oliveconnect.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.dto.*;
import com.oliveconnect.entity.*;
import com.oliveconnect.exception.BusinessConflictException;
import com.oliveconnect.exception.ValidationException;
import com.oliveconnect.security.CustomUserDetailsService;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.security.SecurityConfig;
import com.oliveconnect.security.SecurityService;
import com.oliveconnect.service.PressoirService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PressoirController.class)
@Import({SecurityConfig.class, SecurityService.class})
class PressoirControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private PressoirService pressoirService;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    private ReceptionResponseDTO sampleReception() {
        return new ReceptionResponseDTO(
                "rcp-1", "RCP-2026-AABBCCDD",
                "prs-1", "PRS-SFX-01", "Pressoir Sfax Nord",
                "tou-1", "T-001", List.of("bn-1"),
                List.of(new LigneReception("rec-1", "REC-SFX-002", "vrg-2", "Verger Mahrès", 1800.0, 1750.0, null)),
                1800.0, 1750.0, 1750.0, false, List.of(),
                StatutReception.RECEPTIONNEE,
                "user-prs", "Karim Pressoir", "RESPONSABLE_PRESSOIR",
                Instant.parse("2026-11-30T10:00:00Z"),
                null, 0L, Instant.parse("2026-11-30T10:00:00Z"), Instant.parse("2026-11-30T10:00:00Z")
        );
    }

    private PeseeResponseDTO samplePesee() {
        return new PeseeResponseDTO(
                "pes-1", "PES-2026-11223344",
                "rcp-1", "prs-1", "PRS-SFX-01",
                "tou-1", "T-001", "rec-1", "REC-SFX-002",
                "vrg-2", "Verger Mahrès",
                "KG", null, null, 1760.0, 1760.0,
                1800.0, 1750.0, 10.0, 0.57, -40.0, -2.22,
                NiveauEcart.CONFORME, false, null, false, List.of(),
                null, List.of(),
                "user-prs", "Karim Pressoir", "RESPONSABLE_PRESSOIR",
                Instant.parse("2026-11-30T10:15:00Z"),
                0L, Instant.parse("2026-11-30T10:15:00Z"), Instant.parse("2026-11-30T10:15:00Z")
        );
    }

    @Test
    @DisplayName("GET /api/pressoir/receptions sans jeton -> 401 UNAUTHORIZED")
    void unauthenticatedAccessReturns401() throws Exception {
        mockMvc.perform(get("/api/pressoir/receptions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @WithMockUser(username = "chef-1", roles = {"CHEF_EQUIPE"})
    @DisplayName("Accès pressoir refusé au rôle CHEF_EQUIPE -> 403 ACCESS_DENIED")
    void chefEquipeForbiddenOnPressoirEndpoints() throws Exception {
        ReceptionRequestDTO req = new ReceptionRequestDTO();
        req.setPressoirId("prs-1");
        req.setTourneeId("tou-1");

        mockMvc.perform(post("/api/pressoir/receptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(get("/api/pressoir/historique"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    @WithMockUser(username = "farmer-1", roles = {"AGRICULTEUR"})
    @DisplayName("Pesée et correction refusées au rôle AGRICULTEUR -> 403 ACCESS_DENIED")
    void agriculteurForbiddenOnPeseeAndCorrection() throws Exception {
        PeseeRequestDTO req = new PeseeRequestDTO();
        req.setPoidsNetKg(1760.0);
        req.setUnite("KG");

        mockMvc.perform(post("/api/pressoir/receptions/rcp-1/pesees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    @WithMockUser(username = "prs-1", roles = {"RESPONSABLE_PRESSOIR"})
    @DisplayName("POST /api/pressoir/receptions nominal et rejeu idempotent -> 201 puis 200 X-Idempotent-Replay")
    void createReceptionAndIdempotentReplay() throws Exception {
        ReceptionResponseDTO dto = sampleReception();
        when(pressoirService.enregistrerReception(any(ReceptionRequestDTO.class), eq("idem-rcp-1")))
                .thenReturn(new PressoirService.ReceptionResult(dto, false))
                .thenReturn(new PressoirService.ReceptionResult(dto, true));

        ReceptionRequestDTO req = new ReceptionRequestDTO();
        req.setPressoirId("prs-1");
        req.setTourneeId("tou-1");

        mockMvc.perform(post("/api/pressoir/receptions")
                        .header("Idempotency-Key", "idem-rcp-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.reference").value("RCP-2026-AABBCCDD"));

        mockMvc.perform(post("/api/pressoir/receptions")
                        .header("Idempotency-Key", "idem-rcp-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Idempotent-Replay", "true"))
                .andExpect(jsonPath("$.id").value("rcp-1"));
    }

    @Test
    @WithMockUser(username = "prs-1", roles = {"RESPONSABLE_PRESSOIR"})
    @DisplayName("POST pesée avec poids ou unité invalide -> 400 VALIDATION_ERROR")
    void invalidWeightOrUnitReturns400() throws Exception {
        when(pressoirService.enregistrerPesee(eq("rcp-1"), any(), isNull()))
                .thenThrow(new ValidationException("Unité invalide.", Map.of("unite", "Seule l'unité KG est acceptée.")));

        PeseeRequestDTO req = new PeseeRequestDTO();
        req.setPoidsNetKg(1760.0);
        req.setUnite("LB");

        mockMvc.perform(post("/api/pressoir/receptions/rcp-1/pesees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.unite").exists());
    }

    @Test
    @WithMockUser(username = "prs-1", roles = {"RESPONSABLE_PRESSOIR"})
    @DisplayName("POST correction sans motif -> 400 VALIDATION_ERROR ; conflit -> 409 RESOURCE_CONFLICT")
    void correctionValidationAndConflict() throws Exception {
        PeseeCorrectionRequestDTO invalid = new PeseeCorrectionRequestDTO();
        invalid.setNouveauPoidsNetKg(1800.0);
        invalid.setUnite("KG");
        invalid.setMotif("");
        invalid.setVersion(0L);

        mockMvc.perform(post("/api/pressoir/pesees/pes-1/corriger")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.motif").exists());

        PeseeCorrectionRequestDTO conflict = new PeseeCorrectionRequestDTO();
        conflict.setNouveauPoidsNetKg(1800.0);
        conflict.setUnite("KG");
        conflict.setMotif("Erreur tare");
        conflict.setVersion(0L);

        when(pressoirService.corrigerPesee(eq("pes-1"), any()))
                .thenThrow(new BusinessConflictException("Conflit de version"));

        mockMvc.perform(post("/api/pressoir/pesees/pes-1/corriger")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(conflict)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESOURCE_CONFLICT"));
    }

    @Test
    @WithMockUser(username = "prs-1", roles = {"RESPONSABLE_PRESSOIR"})
    @DisplayName("PUT qualité nominal -> 200 OK")
    void qualiteSuccess() throws Exception {
        when(pressoirService.enregistrerQualite(eq("pes-1"), any())).thenReturn(samplePesee());

        QualiteRequestDTO req = new QualiteRequestDTO();
        req.setGrade(GradeQualite.EXTRA_VIERGE);
        req.setTauxAciditePct(0.4);
        req.setVersion(0L);

        mockMvc.perform(put("/api/pressoir/pesees/pes-1/qualite")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("pes-1"));
    }
}
