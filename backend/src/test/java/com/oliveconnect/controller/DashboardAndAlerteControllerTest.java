package com.oliveconnect.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.dto.AlerteResponseDTO;
import com.oliveconnect.dto.AlerteTraitementRequestDTO;
import com.oliveconnect.dto.DashboardIndicateursDTO;
import com.oliveconnect.dto.PageResponse;
import com.oliveconnect.entity.CategorieAlerte;
import com.oliveconnect.entity.SeveriteAlerte;
import com.oliveconnect.entity.StatutAlerte;
import com.oliveconnect.security.CustomUserDetailsService;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.security.SecurityConfig;
import com.oliveconnect.security.SecurityService;
import com.oliveconnect.service.DashboardService;
import com.oliveconnect.service.MaturiteAlertService;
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
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({DashboardController.class, AlerteController.class})
@Import({SecurityConfig.class, SecurityService.class})
class DashboardAndAlerteControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockBean private DashboardService dashboardService;
    @MockBean private MaturiteAlertService maturiteAlertService;
    @MockBean private JwtService jwtService;
    @MockBean private CustomUserDetailsService customUserDetailsService;

    @Test
    @DisplayName("Dashboard et Alertes sans jeton -> 401 UNAUTHORIZED")
    void unauthenticatedReturns401() throws Exception {
        mockMvc.perform(get("/api/dashboard/indicateurs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/alertes"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @WithMockUser(username = "prs-1", roles = {"RESPONSABLE_PRESSOIR"})
    @DisplayName("GET /api/dashboard/indicateurs authentifié -> 200 OK")
    void dashboardAuthorized() throws Exception {
        DashboardIndicateursDTO dto = new DashboardIndicateursDTO(
                new DashboardIndicateursDTO.PeriodeInfo("Africa/Tunis",
                        LocalDate.of(2026, 11, 24), LocalDate.of(2026, 11, 30),
                        Instant.parse("2026-11-23T23:00:00Z"), Instant.parse("2026-11-30T23:00:00Z")),
                2L, 1800.0, 1790.0, 1790.0, 1L, 0L, 1L, 0L, 0.0,
                1L, 50.0, 25000.0, 1790.0, 7.16,
                Map.of(), Map.of(), List.of(), List.of(), Map.of()
        );
        when(dashboardService.getIndicateurs(any(), any())).thenReturn(dto);

        mockMvc.perform(get("/api/dashboard/indicateurs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periode.timezone").value("Africa/Tunis"))
                .andExpect(jsonPath("$.tonnagePeseNetKg").value(1790.0));
    }

    @Test
    @WithMockUser(username = "farmer-1", roles = {"AGRICULTEUR"})
    @DisplayName("Déclenchement manuel alerte réservé staff -> 403 pour AGRICULTEUR ; consultation -> 200 OK")
    void alerteAuthorizationRules() throws Exception {
        when(maturiteAlertService.listAlertes(0, 20, null, null, null, null))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/api/alertes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(post("/api/alertes/verifier-maturite"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        AlerteTraitementRequestDTO treat = new AlerteTraitementRequestDTO();
        treat.setVersion(0L);
        treat.setMotif("Pris en compte");
        when(maturiteAlertService.traiterAlerte(eq("al-1"), any())).thenReturn(
                new AlerteResponseDTO("al-1", CategorieAlerte.MATURITE, SeveriteAlerte.ELEVEE, StatutAlerte.TRAITEE,
                        "Maturité", "Msg", "v1", "Verger", "farmer-1", "p1", "Parcelle", "var1", "CHEMLALI",
                        0.70, 0.65, Instant.now(), "farmer-1", "Ali", "Pris en compte", Instant.now(), 1L)
        );
        mockMvc.perform(post("/api/alertes/al-1/traiter")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(treat)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("TRAITEE"));
    }
}
