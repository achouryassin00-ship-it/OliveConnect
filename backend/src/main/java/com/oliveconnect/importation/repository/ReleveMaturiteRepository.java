package com.oliveconnect.importation.repository;

import com.oliveconnect.importation.entity.ReleveMaturite;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.Optional;

public interface ReleveMaturiteRepository extends MongoRepository<ReleveMaturite, String> {

    Optional<ReleveMaturite> findByParcelleIdAndHorodatageAndSource(String parcelleId, Instant horodatage, String source);
}
