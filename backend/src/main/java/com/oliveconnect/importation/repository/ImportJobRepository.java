package com.oliveconnect.importation.repository;

import com.oliveconnect.importation.entity.ImportJob;
import com.oliveconnect.importation.entity.ImportStatut;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.Optional;

public interface ImportJobRepository extends MongoRepository<ImportJob, String> {

    Optional<ImportJob> findFirstBySha256AndStatutIn(String sha256, Collection<ImportStatut> statuts);

    Page<ImportJob> findAllByOrderByDebutUtcDesc(Pageable pageable);
}
