package com.oliveconnect.importation.controller;

import com.oliveconnect.dto.PageResponse;
import com.oliveconnect.exception.ValidationException;
import com.oliveconnect.importation.entity.ImportJob;
import com.oliveconnect.importation.service.ImportService;
import com.oliveconnect.security.SecurityService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/admin/imports")
@PreAuthorize("hasRole('ADMINISTRATEUR')")
public class ImportController {

    private final ImportService importService;
    private final SecurityService securityService;

    public ImportController(ImportService importService, SecurityService securityService) {
        this.importService = importService;
        this.securityService = securityService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportJob> uploadImport(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "type", required = false) String type) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException("Le fichier d'import est obligatoire.");
        }
        try {
            String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "import.csv";
            ImportJob job = importService.executeImport(
                    filename,
                    type,
                    file.getBytes(),
                    "MANUEL",
                    securityService.getCurrentUserId()
            );
            HttpStatus status = switch (job.getStatut()) {
                case ECHEC -> HttpStatus.UNPROCESSABLE_ENTITY;
                case DOUBLON_IGNORE -> HttpStatus.OK;
                default -> HttpStatus.CREATED;
            };
            return ResponseEntity.status(status).body(job);
        } catch (IOException ex) {
            throw new ValidationException("Impossible de lire le fichier téléversé.");
        }
    }

    @GetMapping
    public ResponseEntity<PageResponse<ImportJob>> listImports(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        Page<ImportJob> result = importService.listJobs(PageRequest.of(safePage, safeSize));
        return ResponseEntity.ok(new PageResponse<>(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ImportJob> getImport(@PathVariable String id) {
        return ResponseEntity.ok(importService.getJob(id));
    }
}
