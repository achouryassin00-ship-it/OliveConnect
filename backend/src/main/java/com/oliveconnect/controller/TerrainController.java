package com.oliveconnect.controller;

import com.oliveconnect.entity.StatutTournee;
import com.oliveconnect.service.TerrainService;
import com.oliveconnect.service.TerrainService.Detail;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tournees")
@PreAuthorize("hasRole('CHEF_EQUIPE')")
public class TerrainController {
    private final TerrainService service;

    public TerrainController(TerrainService service) {
        this.service = service;
    }

    public record Transition(@NotNull @PositiveOrZero Long version, @NotNull StatutTournee statut) {}
    public record Quantite(@NotNull @PositiveOrZero Long version, @NotNull Double quantiteKg) {}

    @GetMapping("/terrain")
    public com.oliveconnect.dto.PageResponse<Detail> list(@RequestParam(defaultValue = "0") int page) {
        return service.list(page);
    }

    @GetMapping("/{id}/terrain")
    public Detail detail(@PathVariable String id) {
        return service.detail(id);
    }

    @PostMapping("/{id}/terrain/transitions")
    public Detail transition(@PathVariable String id, @Valid @RequestBody Transition request) {
        return service.transition(id, request.version(), request.statut());
    }

    @PutMapping("/{id}/terrain/recoltes/{recolteId}/quantite")
    public Detail quantity(@PathVariable String id, @PathVariable String recolteId, @Valid @RequestBody Quantite request) {
        return service.quantity(id, recolteId, request.version(), request.quantiteKg());
    }
}
