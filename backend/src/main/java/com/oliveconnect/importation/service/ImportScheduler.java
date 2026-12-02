package com.oliveconnect.importation.service;

import com.oliveconnect.exception.BusinessConflictException;
import com.oliveconnect.importation.entity.ImportJob;
import com.oliveconnect.importation.entity.ImportStatut;
import com.oliveconnect.importation.entity.ImportType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * Tâche planifiée scrutant le répertoire d'entrée des imports (IMP-08, IMP-09).
 */
@Component
public class ImportScheduler {

    private static final Logger log = LoggerFactory.getLogger(ImportScheduler.class);
    private static final int ALERT_THRESHOLD = 3;

    private final ImportService importService;
    private final Path inboxDir;
    private final boolean enabled;
    private final AtomicInteger consecutiveFailures = new AtomicInteger(0);

    public ImportScheduler(
            ImportService importService,
            @Value("${oliveconnect.import.inbox-dir:./imports/inbox}") String inboxDir,
            @Value("${oliveconnect.import.enabled:true}") boolean enabled) {
        this.importService = importService;
        this.inboxDir = Path.of(inboxDir);
        this.enabled = enabled;
    }

    @Scheduled(cron = "${oliveconnect.import.cron:0 */5 * * * *}", zone = "Africa/Tunis")
    public void pollInbox() {
        if (!enabled) {
            return;
        }
        processInboxOnce();
    }

    public void processInboxOnce() {
        if (!Files.exists(inboxDir) || !Files.isDirectory(inboxDir)) {
            log.debug("Répertoire d'import absent : {} (IMP-09)", inboxDir);
            return;
        }

        List<Path> files;
        try (Stream<Path> stream = Files.list(inboxDir)) {
            files = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> {
                        String n = p.getFileName().toString().toLowerCase();
                        return n.endsWith(".csv") || n.endsWith(".json");
                    })
                    .sorted(Comparator.comparingInt(this::dependencyOrder)
                            .thenComparing(p -> p.getFileName().toString()))
                    .toList();
        } catch (IOException ex) {
            int count = consecutiveFailures.incrementAndGet();
            log.warn("Impossible de lister le répertoire d'import {} (échec #{}) : {}", inboxDir, count, ex.getMessage());
            if (count >= ALERT_THRESHOLD) {
                log.error("ALERTE ADMIN (IMP-09) : {} échecs consécutifs d'accès au répertoire d'import {}", count, inboxDir);
            }
            return;
        }

        for (Path file : files) {
            String filename = file.getFileName().toString();
            try {
                byte[] content = Files.readAllBytes(file);
                ImportJob job = importService.executeImport(filename, null, content, "PLANIFIE", "SYSTEM");
                boolean ok = job.getStatut() == ImportStatut.SUCCES
                        || job.getStatut() == ImportStatut.PARTIEL
                        || job.getStatut() == ImportStatut.DOUBLON_IGNORE;
                if (ok) {
                    consecutiveFailures.set(0);
                    moveFile(file, inboxDir.resolve("processed"));
                } else {
                    handleFailure(filename);
                    moveFile(file, inboxDir.resolve("rejected"));
                }
            } catch (BusinessConflictException ex) {
                log.info("Import planifié ignoré (verrou occupé) pour {}", filename);
                break;
            } catch (Exception ex) {
                handleFailure(filename);
                log.warn("Échec traitement fichier planifié {} : {}", filename, ex.getMessage());
                moveFile(file, inboxDir.resolve("rejected"));
            }
        }
    }

    private void handleFailure(String filename) {
        int count = consecutiveFailures.incrementAndGet();
        if (count >= ALERT_THRESHOLD) {
            log.error("ALERTE ADMIN (IMP-09) : {} échecs consécutifs d'import (dernier fichier : {})", count, filename);
        }
    }

    private int dependencyOrder(Path path) {
        ImportType type = ImportType.fromStringOrFilename(null, path.getFileName().toString());
        if (type == null) {
            return Integer.MAX_VALUE;
        }
        return type.ordinal();
    }

    private void moveFile(Path source, Path targetDir) {
        try {
            Files.createDirectories(targetDir);
            Files.move(source, targetDir.resolve(source.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            log.warn("Impossible de déplacer {} vers {} : {}", source, targetDir, ex.getMessage());
        }
    }
}
