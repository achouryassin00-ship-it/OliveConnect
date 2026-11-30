package com.oliveconnect.controller;

import com.oliveconnect.dto.AlerteResponseDTO;
import com.oliveconnect.dto.AlerteTraitementRequestDTO;
import com.oliveconnect.dto.PageResponse;
import com.oliveconnect.entity.CategorieAlerte;
import com.oliveconnect.entity.SeveriteAlerte;
import com.oliveconnect.entity.StatutAlerte;
import com.oliveconnect.service.MaturiteAlertService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/alertes")
public class AlerteController {

    private final MaturiteAlertService maturiteAlertService;

    public AlerteController(MaturiteAlertService maturiteAlertService) {
        this.maturiteAlertService = maturiteAlertService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<PageResponse<AlerteResponseDTO>> listAlertes(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) StatutAlerte statut,
            @RequestParam(required = false) CategorieAlerte categorie,
            @RequestParam(required = false) SeveriteAlerte severite,
            @RequestParam(required = false) String vergerId) {
        return ResponseEntity.ok(
                maturiteAlertService.listAlertes(page, size, statut, categorie, severite, vergerId)
        );
    }

    @PostMapping("/{id}/traiter")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AlerteResponseDTO> traiterAlerte(
            @PathVariable String id,
            @Valid @RequestBody AlerteTraitementRequestDTO request) {
        return ResponseEntity.ok(maturiteAlertService.traiterAlerte(id, request));
    }

    @PostMapping("/verifier-maturite")
    @PreAuthorize("hasAnyRole('ADMINISTRATEUR', 'RESPONSABLE_COLLECTE')")
    public ResponseEntity<Map<String, Integer>> declencherVerificationMaturite() {
        int created = maturiteAlertService.verifierMaturiteParcelles();
        return ResponseEntity.ok(Map.of("alertesCreees", created));
    }
}
