package com.oliveconnect.controller;

import com.oliveconnect.dto.*;
import com.oliveconnect.entity.StatutReception;
import com.oliveconnect.service.PressoirService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/pressoir")
public class PressoirController {

    private final PressoirService pressoirService;

    public PressoirController(PressoirService pressoirService) {
        this.pressoirService = pressoirService;
    }

    @GetMapping("/pressoirs")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR', 'RESPONSABLE_COLLECTE', 'RESPONSABLE_LOGISTIQUE', 'ADMINISTRATEUR')")
    public ResponseEntity<List<PressoirResponseDTO>> listPressoirs() {
        return ResponseEntity.ok(pressoirService.listPressoirs());
    }

    @GetMapping("/tournees-eligibles")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR')")
    public ResponseEntity<List<TourneeEligibleDTO>> listTourneesEligibles() {
        return ResponseEntity.ok(pressoirService.listTourneesEligibles());
    }

    @GetMapping("/orientation")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR', 'RESPONSABLE_COLLECTE', 'RESPONSABLE_LOGISTIQUE', 'ADMINISTRATEUR')")
    public ResponseEntity<OrientationPressoirDTO> recommanderPressoir(@RequestParam String tourneeId) {
        return ResponseEntity.ok(pressoirService.recommanderPressoir(tourneeId));
    }

    @PostMapping("/receptions")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR')")
    public ResponseEntity<ReceptionResponseDTO> enregistrerReception(
            @Valid @RequestBody ReceptionRequestDTO request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        PressoirService.ReceptionResult result = pressoirService.enregistrerReception(request, idempotencyKey);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(result.reception().id())
                .toUri();
        if (result.idempotentReplay()) {
            return ResponseEntity.ok()
                    .location(location)
                    .header("X-Idempotent-Replay", "true")
                    .body(result.reception());
        }
        return ResponseEntity.created(location).body(result.reception());
    }

    @GetMapping("/receptions")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR')")
    public ResponseEntity<PageResponse<ReceptionResponseDTO>> listReceptions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String pressoirId,
            @RequestParam(required = false) String tourneeId,
            @RequestParam(required = false) StatutReception statut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateDebut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFin) {
        return ResponseEntity.ok(
                pressoirService.listReceptions(page, size, pressoirId, tourneeId, statut, dateDebut, dateFin)
        );
    }

    @GetMapping("/receptions/{id}")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR')")
    public ResponseEntity<ReceptionResponseDTO> getReception(@PathVariable String id) {
        return ResponseEntity.ok(pressoirService.getReception(id));
    }

    @PostMapping("/receptions/{receptionId}/pesees")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR')")
    public ResponseEntity<PeseeResponseDTO> enregistrerPesee(
            @PathVariable String receptionId,
            @Valid @RequestBody PeseeRequestDTO request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        PressoirService.PeseeResult result = pressoirService.enregistrerPesee(receptionId, request, idempotencyKey);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/pressoir/pesees/{id}")
                .buildAndExpand(result.pesee().id())
                .toUri();
        if (result.idempotentReplay()) {
            return ResponseEntity.ok()
                    .location(location)
                    .header("X-Idempotent-Replay", "true")
                    .body(result.pesee());
        }
        return ResponseEntity.created(location).body(result.pesee());
    }

    @GetMapping("/pesees")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR')")
    public ResponseEntity<PageResponse<PeseeResponseDTO>> listPesees(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String pressoirId,
            @RequestParam(required = false) String recolteId,
            @RequestParam(required = false) String tourneeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateDebut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFin) {
        return ResponseEntity.ok(
                pressoirService.listPesees(page, size, pressoirId, recolteId, tourneeId, dateDebut, dateFin)
        );
    }

    @GetMapping("/pesees/{id}")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR')")
    public ResponseEntity<PeseeResponseDTO> getPesee(@PathVariable String id) {
        return ResponseEntity.ok(pressoirService.getPesee(id));
    }

    @PostMapping("/pesees/{id}/corriger")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR')")
    public ResponseEntity<PeseeResponseDTO> corrigerPesee(
            @PathVariable String id,
            @Valid @RequestBody PeseeCorrectionRequestDTO request) {
        return ResponseEntity.ok(pressoirService.corrigerPesee(id, request));
    }

    @PutMapping("/pesees/{id}/qualite")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR')")
    public ResponseEntity<PeseeResponseDTO> enregistrerQualite(
            @PathVariable String id,
            @Valid @RequestBody QualiteRequestDTO request) {
        return ResponseEntity.ok(pressoirService.enregistrerQualite(id, request));
    }

    @GetMapping("/historique")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR')")
    public ResponseEntity<PageResponse<PressoirHistoriqueItemDTO>> getHistorique(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String pressoirId,
            @RequestParam(required = false) String recolteId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateDebut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFin) {
        return ResponseEntity.ok(
                pressoirService.getHistorique(page, size, pressoirId, recolteId, dateDebut, dateFin)
        );
    }
}
